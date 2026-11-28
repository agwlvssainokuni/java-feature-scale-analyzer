/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.fsa.structure;

import cherry.fsa.core.ImplicitRole;
import cherry.fsa.structure.MethodCollector.Declared;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.AssignExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ExpressionStmt;
import com.github.javaparser.ast.stmt.ReturnStmt;
import com.github.javaparser.ast.stmt.Statement;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 暗黙の役割（implicitRole）を決める（BR4.1〜BR4.4）。
 *
 * <p>ENTRY_POINT ＞ INJECT_CONSTRUCTOR ＞ GETTER_SETTER ＞ NORMAL の順で、最初に当てはまったものを付ける。
 */
final class ImplicitRoles {

    /** {@code @Autowired} の FQCN。 */
    static final String AUTOWIRED = "org.springframework.beans.factory.annotation.Autowired";

    private ImplicitRoles() {}

    /**
     * 暗黙の役割を決める。
     *
     * @param declared メソッドとして扱う宣言
     * @param annotations 宣言のアノテーションの FQCN
     * @param isEntryPoint エントリポイントの指定に当てはまるか（BR4.2。区別したメソッドは false）
     * @param ownerIsSpringComponent 宣言した型が Spring のコンポーネントか（BR6.3）
     * @param resolver 型の名前の解決
     * @return 暗黙の役割
     */
    static ImplicitRole of(
            Declared declared,
            List<String> annotations,
            boolean isEntryPoint,
            boolean ownerIsSpringComponent,
            TypeNameResolver resolver) {
        if (isEntryPoint) {
            return ImplicitRole.ENTRY_POINT;
        }
        if (isInjectConstructor(declared, annotations, ownerIsSpringComponent)) {
            return ImplicitRole.INJECT_CONSTRUCTOR;
        }
        if (declared.declaration() instanceof MethodDeclaration method
                && declared.kind() == MethodUnit.Kind.METHOD
                && !declared.isStatic()
                && (isGetter(method, declared.owner(), resolver) || isSetter(method, declared.owner()))) {
            return ImplicitRole.GETTER_SETTER;
        }
        return ImplicitRole.NORMAL;
    }

    /** BR4.3：コンポーネントの型の引数を持つコンストラクタ、または @Autowired が付いたコンストラクタ。 */
    private static boolean isInjectConstructor(
            Declared declared, List<String> annotations, boolean ownerIsSpringComponent) {
        if (declared.kind() != MethodUnit.Kind.CONSTRUCTOR && declared.kind() != MethodUnit.Kind.COMPACT_CONSTRUCTOR) {
            return false;
        }
        // コンパクトコンストラクタの引数は record の成分（MethodCollector がシグネチャに入れたもの）
        boolean hasParameters = !declared.signature().parameterTypes().isEmpty();
        return (ownerIsSpringComponent && hasParameters) || annotations.contains(AUTOWIRED);
    }

    /** BR4.4：get に大文字（または is に大文字で boolean を返す）、引数なし、本体が {@code return x;} か {@code return this.x;} だけ。 */
    private static boolean isGetter(MethodDeclaration method, Node owner, TypeNameResolver resolver) {
        String name = method.getNameAsString();
        boolean get = startsWithPrefix(name, "get");
        boolean is = startsWithPrefix(name, "is") && isBoolean(resolver.resolveType(method, method.getType()));
        if (!(get || is)
                || !method.getParameters().isEmpty()
                || method.getType().isVoidType()) {
            return false;
        }
        Optional<Statement> only = onlyStatement(method);
        if (only.isEmpty() || !(only.get() instanceof ReturnStmt returnStmt)) {
            return false;
        }
        Optional<String> field = returnStmt.getExpression().flatMap(ImplicitRoles::fieldName);
        return field.isPresent() && fieldsOf(owner).contains(field.get());
    }

    /** BR4.4：set に大文字、引数1つ、void、本体が {@code this.x = p;} か {@code x = p;} だけ。 */
    private static boolean isSetter(MethodDeclaration method, Node owner) {
        String name = method.getNameAsString();
        if (!startsWithPrefix(name, "set")
                || method.getParameters().size() != 1
                || !method.getType().isVoidType()) {
            return false;
        }
        Optional<Statement> only = onlyStatement(method);
        if (only.isEmpty()
                || !(only.get() instanceof ExpressionStmt statement)
                || !(statement.getExpression() instanceof AssignExpr assign)
                || assign.getOperator() != AssignExpr.Operator.ASSIGN) {
            return false;
        }
        String parameter = method.getParameter(0).getNameAsString();
        if (!(assign.getValue() instanceof NameExpr value)
                || !value.getNameAsString().equals(parameter)) {
            return false;
        }
        Expression target = assign.getTarget();
        Optional<String> field = fieldName(target);
        if (field.isEmpty() || !fieldsOf(owner).contains(field.get())) {
            return false;
        }
        // x = p; の x が引数そのものなら、フィールドへの代入ではない
        return !(target instanceof NameExpr && field.get().equals(parameter));
    }

    private static boolean startsWithPrefix(String name, String prefix) {
        return name.length() > prefix.length()
                && name.startsWith(prefix)
                && Character.isUpperCase(name.charAt(prefix.length()));
    }

    private static boolean isBoolean(String type) {
        return type.equals("boolean") || type.equals("java.lang.Boolean");
    }

    private static Optional<Statement> onlyStatement(MethodDeclaration method) {
        Optional<BlockStmt> body = method.getBody();
        if (body.isEmpty() || body.get().getStatements().size() != 1) {
            return Optional.empty();
        }
        return Optional.of(body.get().getStatement(0));
    }

    /** {@code x} か {@code this.x} なら x。 */
    private static Optional<String> fieldName(Expression expression) {
        if (expression instanceof NameExpr name) {
            return Optional.of(name.getNameAsString());
        }
        if (expression instanceof FieldAccessExpr access
                && access.getScope() instanceof ThisExpr thisExpr
                && thisExpr.getTypeName().isEmpty()) {
            return Optional.of(access.getNameAsString());
        }
        return Optional.empty();
    }

    /** 宣言する型のフィールドの名前（record の成分を含む）。 */
    private static Set<String> fieldsOf(Node owner) {
        Set<String> names = new HashSet<>();
        NodeList<BodyDeclaration<?>> members;
        if (owner instanceof TypeDeclaration<?> type) {
            members = type.getMembers();
            if (type instanceof RecordDeclaration record) {
                for (Parameter component : record.getParameters()) {
                    names.add(component.getNameAsString());
                }
            }
        } else if (owner instanceof EnumConstantDeclaration constant) {
            members = constant.getClassBody();
        } else {
            return names;
        }
        for (BodyDeclaration<?> member : members) {
            if (member instanceof FieldDeclaration field) {
                for (VariableDeclarator variable : field.getVariables()) {
                    names.add(variable.getNameAsString());
                }
            }
        }
        return names;
    }
}
