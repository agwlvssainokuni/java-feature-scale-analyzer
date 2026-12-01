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

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.AnnotationDeclaration;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 1つのファイルから型の情報を集める（BR6.4）。
 *
 * <p>最上位の型・名前付きの入れ子の型（enum 定数の本体の中のものを含む）と、enum 定数の本体を集める。ローカルクラスと無名クラスは集めない。
 */
final class TypeCollector {

    /**
     * 集めた型（Spring の印と一意化の前）。
     *
     * @param node 構文木の節（TypeDeclaration か、enum 定数の本体を持つ EnumConstantDeclaration）
     * @param fqcn FQCN
     * @param kind 種類
     * @param annotations アノテーションの FQCN
     * @param supertypes 親の型の FQCN
     * @param enclosing 外側の型の節（最上位なら null）。一意化した後の名前を引くのに使う
     * @param startLine 宣言の最初の行
     */
    record Collected(
            Node node,
            String fqcn,
            TypeUnit.Kind kind,
            List<String> annotations,
            List<String> supertypes,
            @Nullable Node enclosing,
            int startLine) {

        Collected {
            Objects.requireNonNull(node, "node");
            Objects.requireNonNull(fqcn, "fqcn");
            Objects.requireNonNull(kind, "kind");
            annotations = List.copyOf(annotations);
            supertypes = List.copyOf(supertypes);
        }
    }

    private final TypeNameResolver resolver;
    private final List<Collected> result = new ArrayList<>();

    private TypeCollector(TypeNameResolver resolver) {
        this.resolver = resolver;
    }

    /**
     * ファイルの中の型を、出てくる順に集める。
     *
     * @param unit 構文木
     * @param resolver 型の名前の解決
     * @return 型の並び
     */
    static List<Collected> collect(CompilationUnit unit, TypeNameResolver resolver) {
        TypeCollector collector = new TypeCollector(resolver);
        for (TypeDeclaration<?> type : unit.getTypes()) {
            collector.collectType(type, null);
        }
        return List.copyOf(collector.result);
    }

    private void collectType(TypeDeclaration<?> type, @Nullable Node enclosing) {
        String fqcn = TypeNameResolver.fqcnOf(type);
        List<String> supertypes = new ArrayList<>();
        TypeUnit.Kind kind = switch (type) {
            case ClassOrInterfaceDeclaration c -> {
                addTypes(type, c.getExtendedTypes(), supertypes);
                addTypes(type, c.getImplementedTypes(), supertypes);
                yield c.isInterface() ? TypeUnit.Kind.INTERFACE : TypeUnit.Kind.CLASS;
            }
            case EnumDeclaration e -> {
                addTypes(type, e.getImplementedTypes(), supertypes);
                yield TypeUnit.Kind.ENUM;
            }
            case RecordDeclaration r -> {
                addTypes(type, r.getImplementedTypes(), supertypes);
                yield TypeUnit.Kind.RECORD;
            }
            case AnnotationDeclaration a -> TypeUnit.Kind.ANNOTATION;
            default -> TypeUnit.Kind.CLASS;
        };
        result.add(new Collected(
                type,
                fqcn,
                kind,
                annotations(type),
                supertypes,
                enclosing,
                type.getBegin().orElseThrow().line));
        collectMembers(type.getMembers(), type);
        if (type instanceof EnumDeclaration enumeration) {
            for (EnumConstantDeclaration constant : enumeration.getEntries()) {
                if (!constant.getClassBody().isEmpty()) {
                    result.add(new Collected(
                            constant,
                            MethodCollector.constantBodyName(fqcn, constant),
                            TypeUnit.Kind.ENUM_CONSTANT_BODY,
                            annotations(constant),
                            List.of(fqcn),
                            type,
                            constant.getBegin().orElseThrow().line));
                    collectMembers(constant.getClassBody(), type);
                }
            }
        }
    }

    private void collectMembers(NodeList<BodyDeclaration<?>> members, Node enclosing) {
        for (BodyDeclaration<?> member : members) {
            if (member instanceof TypeDeclaration<?> nested) {
                collectType(nested, enclosing);
            }
        }
    }

    private List<String> annotations(BodyDeclaration<?> declaration) {
        List<String> names = new ArrayList<>();
        for (AnnotationExpr annotation : declaration.getAnnotations()) {
            String written = annotation.getNameAsString();
            names.add(resolver.resolveName(annotation, written).orElse(written));
        }
        return names;
    }

    private void addTypes(Node context, NodeList<ClassOrInterfaceType> types, List<String> into) {
        for (ClassOrInterfaceType type : types) {
            into.add(resolver.resolveType(context, type));
        }
    }
}
