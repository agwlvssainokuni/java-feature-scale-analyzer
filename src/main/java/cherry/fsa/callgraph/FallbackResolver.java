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
package cherry.fsa.callgraph;

import cherry.fsa.callgraph.UnresolvedCall.Reason;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import com.github.javaparser.Position;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.BooleanLiteralExpr;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.CharLiteralExpr;
import com.github.javaparser.ast.expr.DoubleLiteralExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.IntegerLiteralExpr;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.LongLiteralExpr;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.stmt.ExplicitConstructorInvocationStmt;
import com.github.javaparser.ast.type.Type;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * u1 の自前の解決（BR1.1 の戻り先）。型の解決の部品で決まらなかった式だけに使う。
 *
 * <p>受け手の型は、this・自分の型の静的呼び出し・宣言された型を持つフィールド・引数・ローカル変数（{@code var} は {@code new} かキャストで初期化したもの）から決める。名前と引数の数で候補を絞り、複数あれば引数の型で1つに決める。受け手の型が分からなければ決めない（名前だけで推測しない。Q4）。
 */
final class FallbackResolver {

    private static final Comparator<int[]> POSITION =
            Comparator.<int[]>comparingInt(p -> p[0]).thenComparingInt(p -> p[1]);

    /**
     * 自前の解決の結果。
     *
     * @param callee 決まった呼び出し先（決まらなければ null）
     * @param reason 決まらなかった理由（u1 の理由）
     * @param receiverKnown 受け手の型は決まったか
     */
    record Outcome(MethodSignature callee, Reason reason, boolean receiverKnown) {

        static Outcome resolved(MethodSignature callee) {
            return new Outcome(callee, null, true);
        }

        static Outcome unresolved(Reason reason, boolean receiverKnown) {
            return new Outcome(null, reason, receiverKnown);
        }
    }

    /** 受け手の型を決めた結果。fqcn が null なら reason が理由。 */
    private record Receiver(String fqcn, Reason reason) {
        static Receiver of(String fqcn) {
            return new Receiver(fqcn, null);
        }

        static Receiver unresolved(Reason reason) {
            return new Receiver(null, reason);
        }
    }

    private final ParsedSources parsed;
    private final Map<String, List<MethodUnit>> methodsByType;

    FallbackResolver(ParsedSources parsed, Map<String, List<MethodUnit>> methodsByType) {
        this.parsed = parsed;
        this.methodsByType = methodsByType;
    }

    /**
     * メソッドの呼び出しを解決する。
     *
     * @param call 呼び出し
     * @param ownerType 呼び出しを持つ名前のある型
     * @return 結果
     */
    Outcome methodCall(MethodCallExpr call, String ownerType) {
        Receiver receiver = receiverOf(call, ownerType);
        if (receiver.fqcn() == null) {
            return Outcome.unresolved(receiver.reason(), false);
        }
        return resolve(receiver.fqcn(), call.getNameAsString(), call.getArguments(), false, ownerType);
    }

    /**
     * {@code new X(...)} を解決する。
     *
     * @param creation 式
     * @param ownerType 式を持つ名前のある型
     * @return 結果
     */
    Outcome creation(ObjectCreationExpr creation, String ownerType) {
        String fqcn = parsed.resolveType(creation, creation.getType());
        return resolve(fqcn, MethodSignature.CONSTRUCTOR_NAME, creation.getArguments(), true, ownerType);
    }

    /**
     * {@code this(...)}・{@code super(...)} を解決する（{@code super(...)} は、書かれた型の extends の型を親のクラスとする）。
     *
     * @param invocation 文
     * @param ownerType 文を持つ型
     * @return 結果
     */
    Outcome explicitConstructor(ExplicitConstructorInvocationStmt invocation, String ownerType) {
        String target = ownerType;
        if (!invocation.isThis()) {
            Optional<String> parent = parsed.typeDeclaration(ownerType)
                    .filter(t -> t instanceof ClassOrInterfaceDeclaration)
                    .map(t -> (ClassOrInterfaceDeclaration) t)
                    .flatMap(c -> c.getExtendedTypes().getFirst().map(e -> parsed.resolveType(c, e)));
            if (parent.isEmpty()) {
                return Outcome.unresolved(Reason.NOT_IN_SOURCE, true); // 親は Object
            }
            target = parent.get();
        }
        return resolve(target, MethodSignature.CONSTRUCTOR_NAME, invocation.getArguments(), true, ownerType);
    }

    private Receiver receiverOf(MethodCallExpr call, String ownerType) {
        Optional<Expression> scope = call.getScope();
        if (scope.isEmpty()) {
            return Receiver.of(ownerType);
        }
        Expression expression = scope.get();
        if (expression instanceof ThisExpr thisExpr && thisExpr.getTypeName().isEmpty()) {
            return Receiver.of(ownerType);
        }
        if (expression instanceof NameExpr name) {
            String identifier = name.getNameAsString();
            Optional<Optional<String>> variable = variableType(call, identifier);
            if (variable.isPresent()) {
                return variable.get().map(Receiver::of).orElseGet(() -> Receiver.unresolved(Reason.NOT_SUPPORTED_YET));
            }
            Optional<String> field = fieldType(ownerType, identifier);
            if (field.isPresent()) {
                return Receiver.of(field.get());
            }
            Optional<String> type = parsed.resolveTypeName(call, identifier);
            if (type.isPresent()) {
                return Receiver.of(type.get());
            }
            // 型の名前らしければソースの外の型、そうでなければ親クラスのフィールドなど
            return Receiver.unresolved(
                    Character.isUpperCase(identifier.charAt(0)) ? Reason.NOT_IN_SOURCE : Reason.NOT_SUPPORTED_YET);
        }
        if (expression instanceof FieldAccessExpr access
                && access.getScope() instanceof ThisExpr thisExpr
                && thisExpr.getTypeName().isEmpty()) {
            return fieldType(ownerType, access.getNameAsString())
                    .map(Receiver::of)
                    .orElseGet(() -> Receiver.unresolved(Reason.NOT_SUPPORTED_YET));
        }
        return Receiver.unresolved(Reason.NOT_SUPPORTED_YET);
    }

    private Outcome resolve(
            String fqcn, String name, NodeList<Expression> arguments, boolean constructor, String ownerType) {
        if (fqcn.endsWith("[]") || !parsed.isSourceType(fqcn)) {
            return Outcome.unresolved(Reason.NOT_IN_SOURCE, true);
        }
        List<MethodUnit> candidates = methodsByType.getOrDefault(fqcn, List.of()).stream()
                .filter(m -> m.signature().name().equals(name))
                .filter(m -> m.signature().parameterTypes().size() == arguments.size())
                .toList();
        if (candidates.isEmpty()) {
            return Outcome.unresolved(noCandidateReason(fqcn, constructor), true);
        }
        if (candidates.size() > 1) {
            List<Optional<String>> argumentTypes = new ArrayList<>();
            for (Expression argument : arguments) {
                argumentTypes.add(argumentType(argument, ownerType));
            }
            candidates = candidates.stream()
                    .filter(m -> matches(m.signature().parameterTypes(), argumentTypes))
                    .toList();
            if (candidates.size() != 1) {
                return Outcome.unresolved(Reason.AMBIGUOUS, true);
            }
        }
        return Outcome.resolved(candidates.getFirst().signature());
    }

    private Reason noCandidateReason(String fqcn, boolean constructor) {
        if (!constructor) {
            Optional<TypeDeclaration<?>> type = parsed.typeDeclaration(fqcn);
            if (type.isPresent()
                    && type.get() instanceof ClassOrInterfaceDeclaration c
                    && (c.isInterface() || !c.getExtendedTypes().isEmpty())) {
                return Reason.NOT_SUPPORTED_YET; // インターフェースや親クラス経由（型の解決の部品が扱う）
            }
        }
        return Reason.NOT_IN_SOURCE; // 暗黙のコンストラクタ・record の部品の読み出しなど
    }

    private static boolean matches(List<String> parameterTypes, List<Optional<String>> argumentTypes) {
        for (int i = 0; i < parameterTypes.size(); i++) {
            Optional<String> argument = argumentTypes.get(i);
            if (argument.isPresent() && !argument.get().equals(parameterTypes.get(i))) {
                return false;
            }
        }
        return true;
    }

    private Optional<String> argumentType(Expression argument, String ownerType) {
        if (argument instanceof StringLiteralExpr || argument instanceof TextBlockLiteralExpr) {
            return Optional.of("java.lang.String");
        }
        if (argument instanceof IntegerLiteralExpr) {
            return Optional.of("int");
        }
        if (argument instanceof LongLiteralExpr) {
            return Optional.of("long");
        }
        if (argument instanceof BooleanLiteralExpr) {
            return Optional.of("boolean");
        }
        if (argument instanceof CharLiteralExpr) {
            return Optional.of("char");
        }
        if (argument instanceof DoubleLiteralExpr d) {
            return Optional.of(d.getValue().toLowerCase(Locale.ROOT).endsWith("f") ? "float" : "double");
        }
        if (argument instanceof ObjectCreationExpr creation) {
            return Optional.of(parsed.resolveType(creation, creation.getType()));
        }
        if (argument instanceof CastExpr cast) {
            return Optional.of(parsed.resolveType(cast, cast.getType()));
        }
        if (argument instanceof NameExpr name) {
            return variableType(argument, name.getNameAsString())
                    .orElseGet(() -> fieldType(ownerType, name.getNameAsString()));
        }
        return Optional.empty();
    }

    /**
     * 使う場所より前に宣言された、囲むメソッド・ラムダの引数・ローカル変数・パターンの変数の型（内側の宣言を優先する）。
     *
     * @return 変数がなければ空。変数はあるが型を決められなければ「空の Optional」を包んだもの
     */
    private Optional<Optional<String>> variableType(Node use, String identifier) {
        int[] usePosition = positionOf(use);
        Node node = use.getParentNode().orElse(null);
        while (node != null) {
            if (node instanceof LambdaExpr lambda) {
                for (Parameter parameter : lambda.getParameters()) {
                    if (parameter.getNameAsString().equals(identifier)) {
                        return Optional.of(
                                parameter.getType().isUnknownType()
                                        ? Optional.empty()
                                        : Optional.of(parsed.resolveType(parameter, parameter.getType())));
                    }
                }
            }
            if (node instanceof CallableDeclaration<?> callable) {
                Optional<Optional<String>> found = declaredIn(callable, identifier, usePosition);
                if (found.isPresent()) {
                    return found;
                }
            }
            if (node instanceof TypeDeclaration<?>) {
                return Optional.empty(); // 名前のある型の外の変数は見えない（フィールドは fieldType で探す）
            }
            node = node.getParentNode().orElse(null);
        }
        return Optional.empty();
    }

    private Optional<Optional<String>> declaredIn(
            CallableDeclaration<?> callable, String identifier, int[] usePosition) {
        Optional<Optional<String>> found = Optional.empty();
        int[] foundPosition = null;
        for (Parameter parameter : callable.getParameters()) {
            if (parameter.getNameAsString().equals(identifier)) {
                String type = parsed.resolveType(parameter, parameter.getType());
                found = Optional.of(Optional.of(parameter.isVarArgs() ? type + "[]" : type));
                foundPosition = positionOf(parameter);
            }
        }
        for (VariableDeclarator variable : callable.findAll(VariableDeclarator.class)) {
            if (variable.getNameAsString().equals(identifier)
                    && variable.getParentNode()
                            .filter(p -> p instanceof FieldDeclaration)
                            .isEmpty()
                    && isBefore(variable, usePosition, foundPosition)) {
                found = Optional.of(declaredType(variable));
                foundPosition = positionOf(variable);
            }
        }
        for (TypePatternExpr pattern : callable.findAll(TypePatternExpr.class)) {
            if (pattern.getNameAsString().equals(identifier) && isBefore(pattern, usePosition, foundPosition)) {
                found = Optional.of(Optional.of(parsed.resolveType(pattern, pattern.getType())));
                foundPosition = positionOf(pattern);
            }
        }
        return found;
    }

    private Optional<String> declaredType(VariableDeclarator variable) {
        Type type = variable.getType();
        if (!type.isVarType()) {
            return Optional.of(parsed.resolveType(variable, type));
        }
        Optional<Expression> initializer = variable.getInitializer();
        if (initializer.isPresent() && initializer.get() instanceof ObjectCreationExpr creation) {
            return Optional.of(parsed.resolveType(creation, creation.getType()));
        }
        if (initializer.isPresent() && initializer.get() instanceof CastExpr cast) {
            return Optional.of(parsed.resolveType(cast, cast.getType()));
        }
        return Optional.empty();
    }

    private Optional<String> fieldType(String ownerType, String identifier) {
        Optional<TypeDeclaration<?>> owner = parsed.typeDeclaration(ownerType);
        if (owner.isEmpty()) {
            return Optional.empty();
        }
        for (FieldDeclaration field : owner.get().getFields()) {
            for (VariableDeclarator variable : field.getVariables()) {
                if (variable.getNameAsString().equals(identifier)) {
                    return Optional.of(parsed.resolveType(variable, variable.getType()));
                }
            }
        }
        if (owner.get() instanceof RecordDeclaration record) {
            for (Parameter component : record.getParameters()) {
                if (component.getNameAsString().equals(identifier)) {
                    return Optional.of(parsed.resolveType(component, component.getType()));
                }
            }
        }
        return Optional.empty();
    }

    private static int[] positionOf(Node node) {
        Position position = node.getBegin().orElse(Position.HOME);
        return new int[] {position.line, position.column};
    }

    private static boolean isBefore(Node declaration, int[] usePosition, int[] currentBest) {
        int[] position = positionOf(declaration);
        return POSITION.compare(position, usePosition) < 0
                && (currentBest == null || POSITION.compare(position, currentBest) > 0);
    }
}
