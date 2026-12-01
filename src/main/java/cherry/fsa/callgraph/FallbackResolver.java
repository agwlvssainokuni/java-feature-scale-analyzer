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
import com.github.javaparser.ast.expr.NullLiteralExpr;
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
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 自前の解決（BR1.1 の戻り先）。型の解決の部品で決まらなかった式だけに使う。
 *
 * <p>受け手の型は、this・自分の型の静的呼び出し・宣言された型を持つフィールド・引数・ローカル変数（{@code var} は {@code new} かキャストで初期化したもの）から決める。名前と引数の数で候補を絞り、すべての引数の型が分かって型が合う候補が1つのときだけ決める（候補が1つでも、名前と引数の数だけでは決めない。BR6.1・Q4）。引数の型は、リテラル・宣言の型から決め、決まらなければ型の解決の部品に聞く（{@link ArgumentTypes}）。受け手の型が分からなければ決めない。
 */
final class FallbackResolver {

    private static final Comparator<int[]> POSITION =
            Comparator.<int[]>comparingInt(p -> p[0]).thenComparingInt(p -> p[1]);

    /**
     * 自前の解決の結果。
     *
     * @param callee 決まった呼び出し先（決まらなければ null）
     * @param reason 決まらなかった理由（NOT_SUPPORTED_YET は途中の値で、呼び出し側が読み替える）
     * @param receiverKnown 受け手の型は決まったか
     */
    record Outcome(
            @Nullable MethodSignature callee, @Nullable Reason reason, boolean receiverKnown) {

        static Outcome resolved(MethodSignature callee) {
            return new Outcome(callee, null, true);
        }

        static Outcome unresolved(Reason reason, boolean receiverKnown) {
            return new Outcome(null, reason, receiverKnown);
        }
    }

    /** 受け手の型を決めた結果。fqcn が null なら reason が理由。 */
    private record Receiver(@Nullable String fqcn, @Nullable Reason reason) {
        static Receiver of(String fqcn) {
            return new Receiver(fqcn, null);
        }

        static Receiver unresolved(Reason reason) {
            return new Receiver(null, reason);
        }
    }

    /**
     * 自前の解決で決まらない引数の型を、型の解決の部品で求める（呼び出し側が与える）。
     */
    interface ArgumentTypes {

        /**
         * 引数の式の型。
         *
         * @param argument 引数の式
         * @return 型を消した FQCN（分からなければ {@link ArgumentType#UNKNOWN}、型がソースにも JDK にも依存 JAR にもなければ {@link
         *     ArgumentType#MISSING}）
         */
        ArgumentType typeOf(Expression argument);

        /**
         * 引数の型の値を、引数の型に渡せるか。
         *
         * @param argumentType 引数の式の型
         * @param parameterType メソッドの引数の型
         * @return 渡せるなら true（分からなければ false）
         */
        boolean isAssignable(String argumentType, String parameterType);
    }

    /**
     * 引数の式の型。
     *
     * @param fqcn 型を消した FQCN（決まらなければ null）
     * @param missing 型がソースにも JDK にも依存 JAR にもない
     */
    record ArgumentType(@Nullable String fqcn, boolean missing) {

        /** 分からない型。 */
        static final ArgumentType UNKNOWN = new ArgumentType(null, false);

        /** 見つからない型。 */
        static final ArgumentType MISSING = new ArgumentType(null, true);

        static ArgumentType of(String fqcn) {
            return new ArgumentType(fqcn, false);
        }
    }

    /** null のリテラルの型（参照の型ならどれにでも渡せる）。 */
    static final String NULL_TYPE = "null";

    private final ParsedSources parsed;
    private final Map<String, List<MethodUnit>> methodsByType;
    private final ArgumentTypes argumentTypes;

    FallbackResolver(ParsedSources parsed, Map<String, List<MethodUnit>> methodsByType, ArgumentTypes argumentTypes) {
        this.parsed = parsed;
        this.methodsByType = methodsByType;
        this.argumentTypes = argumentTypes;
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
            // 受け手の型が決まらなかった結果は必ず理由を持つ（Receiver.unresolved）
            return Outcome.unresolved(Objects.requireNonNull(receiver.reason()), false);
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
        // BR6.1・Q4：候補が1つでも、名前と引数の数だけでは決めない。すべての引数の型が分かり、その型が合うときだけ採用する
        // （候補が1つでも、ソースの外の親の型から受け継ぐ同じ名前のメソッドが本当の呼び出し先でありうる）
        List<String> types = new ArrayList<>();
        boolean missing = false;
        boolean unknown = false;
        for (Expression argument : arguments) {
            Optional<String> type = argumentType(argument, ownerType);
            if (type.isEmpty()) {
                ArgumentType solved = argumentTypes.typeOf(argument);
                missing |= solved.missing();
                unknown |= solved.fqcn() == null;
                type = Optional.ofNullable(solved.fqcn());
            }
            types.add(type.orElse(null));
        }
        if (missing) {
            return Outcome.unresolved(Reason.NOT_IN_SOURCE, true);
        }
        if (unknown) {
            return Outcome.unresolved(Reason.AMBIGUOUS, true);
        }
        List<MethodUnit> exact = candidates.stream()
                .filter(m -> m.signature().parameterTypes().equals(types))
                .toList();
        if (exact.size() == 1) {
            return Outcome.resolved(exact.getFirst().signature());
        }
        List<MethodUnit> assignable = candidates.stream()
                .filter(m -> assignable(types, m.signature().parameterTypes()))
                .toList();
        if (exact.isEmpty() && assignable.size() == 1) {
            return Outcome.resolved(assignable.getFirst().signature());
        }
        return Outcome.unresolved(Reason.AMBIGUOUS, true);
    }

    private boolean assignable(List<String> arguments, List<String> parameters) {
        for (int i = 0; i < parameters.size(); i++) {
            String argument = arguments.get(i);
            String parameter = parameters.get(i);
            boolean ok = argument.equals(parameter)
                    || (argument.equals(NULL_TYPE) && !isPrimitive(parameter))
                    || argumentTypes.isAssignable(argument, parameter);
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static boolean isPrimitive(String type) {
        return switch (type) {
            case "boolean", "byte", "char", "short", "int", "long", "float", "double" -> true;
            default -> false;
        };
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

    private Optional<String> argumentType(Expression argument, String ownerType) {
        if (argument instanceof NullLiteralExpr) {
            return Optional.of(NULL_TYPE);
        }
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

    private static boolean isBefore(Node declaration, int[] usePosition, int @Nullable [] currentBest) {
        int[] position = positionOf(declaration);
        return POSITION.compare(position, usePosition) < 0
                && (currentBest == null || POSITION.compare(position, currentBest) > 0);
    }
}
