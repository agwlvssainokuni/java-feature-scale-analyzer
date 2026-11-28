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
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureResult;
import com.github.javaparser.Position;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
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
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import com.github.javaparser.ast.expr.TextBlockLiteralExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.stmt.ExplicitConstructorInvocationStmt;
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalRecordDeclarationStmt;
import com.github.javaparser.ast.type.Type;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 同じモジュールのソースだけで呼び出し先を決める実装（BR6.1・BR6.2）。
 *
 * <p>受け手の型は、this・自分の型の静的呼び出し・宣言された型を持つフィールド・引数・ローカル変数（{@code var} は {@code new} かキャストで初期化したもの）から決める。名前と引数の数で候補を絞り、複数あれば引数の型で1つに決める。ラムダ・無名クラス・ローカルクラス・メソッド参照の中は u3 で扱う。
 */
final class SourceOnlyCallGraphBuilder implements CallGraphBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(SourceOnlyCallGraphBuilder.class);

    private static final Comparator<int[]> POSITION =
            Comparator.<int[]>comparingInt(p -> p[0]).thenComparingInt(p -> p[1]);

    /** 受け手の型を決めた結果。fqcn が null なら reason が理由。 */
    private record Receiver(String fqcn, Reason reason) {
        static Receiver of(String fqcn) {
            return new Receiver(fqcn, null);
        }

        static Receiver unresolved(Reason reason) {
            return new Receiver(null, reason);
        }
    }

    @Override
    public CallGraph build(StructureResult structure, ClasspathSpec classpath) {
        if (!classpath.entries().isEmpty()) {
            LOG.debug("classpath entries are ignored in u1: {}", classpath.entries());
        }
        ParsedSources parsed = structure.parsed();
        Map<String, List<MethodUnit>> methodsByType = new TreeMap<>();
        for (MethodUnit method : structure.methods()) {
            methodsByType
                    .computeIfAbsent(method.declaringType(), k -> new ArrayList<>())
                    .add(method);
        }

        Collector collector = new Collector(parsed, methodsByType);
        for (String path : parsed.relativePaths()) {
            CompilationUnit unit = parsed.compilationUnit(path).orElseThrow();
            for (CallableDeclaration<?> callable : unit.findAll(CallableDeclaration.class)) {
                Optional<MethodSignature> caller = parsed.signatureOf(callable);
                if (caller.isPresent()) {
                    collector.visitCallable(path, callable, caller.get());
                }
            }
        }
        collector.callSites.sort(Comparator.comparing(CallSite::relativePath)
                .thenComparingInt(CallSite::line)
                .thenComparingInt(CallSite::column));
        collector.unresolved.sort(Comparator.comparing(UnresolvedCall::relativePath)
                .thenComparingInt(UnresolvedCall::line)
                .thenComparing(UnresolvedCall::callSiteId));
        List<Diagnostic> diagnostics = new ArrayList<>();
        for (UnresolvedCall call : collector.unresolved) {
            // 式はソースの断片（信頼できない入力）なので、診断の文に入れる前に加工する（u4 の NFR10.7）
            String message = call.reason() + ": " + DisplayText.quote(call.expressionText());
            diagnostics.add(
                    call.reason() == Reason.NOT_IN_SOURCE
                            ? Diagnostic.info(DiagnosticKind.CALL_UNRESOLVED, call.relativePath(), call.line(), message)
                            : Diagnostic.warning(
                                    DiagnosticKind.CALL_UNRESOLVED, call.relativePath(), call.line(), message));
        }
        LOG.debug("call graph: {} call sites, {} unresolved", collector.callSites.size(), collector.unresolved.size());
        return new CallGraph(collector.callSites, collector.unresolved, diagnostics);
    }

    private static final class Collector {

        private final ParsedSources parsed;
        private final Map<String, List<MethodUnit>> methodsByType;
        private final List<CallSite> callSites = new ArrayList<>();
        private final List<UnresolvedCall> unresolved = new ArrayList<>();
        private final Set<String> ids = new HashSet<>();

        private String path;
        private CallableDeclaration<?> callable;
        private MethodSignature caller;

        Collector(ParsedSources parsed, Map<String, List<MethodUnit>> methodsByType) {
            this.parsed = parsed;
            this.methodsByType = methodsByType;
        }

        void visitCallable(String path, CallableDeclaration<?> callable, MethodSignature caller) {
            this.path = path;
            this.callable = callable;
            this.caller = caller;
            for (Node child : callable.getChildNodes()) {
                if (!(child instanceof Parameter)) {
                    visit(child, false);
                }
            }
        }

        private void visit(Node node, boolean unsupported) {
            boolean inner = unsupported
                    || node instanceof LambdaExpr
                    || node instanceof LocalClassDeclarationStmt
                    || node instanceof LocalRecordDeclarationStmt;
            if (node instanceof MethodReferenceExpr reference) {
                record(reference, reference.getBegin(), Reason.NOT_SUPPORTED_YET, null);
                inner = true;
            } else if (node instanceof MethodCallExpr call) {
                handleMethodCall(call, inner);
            } else if (node instanceof ObjectCreationExpr creation) {
                handleCreation(creation, inner);
                for (Node child : creation.getChildNodes()) {
                    // 無名クラスの本体の中は u3
                    visit(child, inner || child instanceof BodyDeclaration<?>);
                }
                return;
            } else if (node instanceof ExplicitConstructorInvocationStmt invocation) {
                handleExplicitConstructorInvocation(invocation, inner);
            }
            for (Node child : node.getChildNodes()) {
                visit(child, inner);
            }
        }

        private void handleMethodCall(MethodCallExpr call, boolean unsupported) {
            Optional<Position> position = call.getName().getBegin();
            if (unsupported) {
                record(call, position, Reason.NOT_SUPPORTED_YET, null);
                return;
            }
            Receiver receiver = receiverOf(call);
            if (receiver.fqcn() == null) {
                record(call, position, receiver.reason(), null);
                return;
            }
            resolveAndRecord(call, position, receiver.fqcn(), call.getNameAsString(), call.getArguments(), false);
        }

        private void handleCreation(ObjectCreationExpr creation, boolean unsupported) {
            Optional<Position> position = creation.getBegin();
            if (unsupported) {
                record(creation, position, Reason.NOT_SUPPORTED_YET, null);
                return;
            }
            String fqcn = parsed.resolveType(creation, creation.getType());
            resolveAndRecord(creation, position, fqcn, MethodSignature.CONSTRUCTOR_NAME, creation.getArguments(), true);
        }

        private void handleExplicitConstructorInvocation(ExplicitConstructorInvocationStmt stmt, boolean unsupported) {
            Optional<Position> position = stmt.getBegin();
            if (unsupported || !stmt.isThis()) {
                // super(...) は親クラス経由のため u3
                record(stmt, position, Reason.NOT_SUPPORTED_YET, null);
                return;
            }
            resolveAndRecord(
                    stmt,
                    position,
                    caller.declaringType(),
                    MethodSignature.CONSTRUCTOR_NAME,
                    stmt.getArguments(),
                    true);
        }

        private Receiver receiverOf(MethodCallExpr call) {
            Optional<Expression> scope = call.getScope();
            if (scope.isEmpty()) {
                return Receiver.of(caller.declaringType());
            }
            Expression expression = scope.get();
            if (expression instanceof ThisExpr thisExpr
                    && thisExpr.getTypeName().isEmpty()) {
                return Receiver.of(caller.declaringType());
            }
            if (expression instanceof NameExpr name) {
                String identifier = name.getNameAsString();
                Optional<Optional<String>> variable = variableType(call, identifier);
                if (variable.isPresent()) {
                    return variable.get()
                            .map(Receiver::of)
                            .orElseGet(() -> Receiver.unresolved(Reason.NOT_SUPPORTED_YET));
                }
                Optional<String> field = fieldType(identifier);
                if (field.isPresent()) {
                    return Receiver.of(field.get());
                }
                Optional<String> type = parsed.resolveTypeName(call, identifier);
                if (type.isPresent()) {
                    return Receiver.of(type.get());
                }
                // 型の名前らしければソースの外の型、そうでなければ親クラスのフィールドなど（u3）
                return Receiver.unresolved(
                        Character.isUpperCase(identifier.charAt(0)) ? Reason.NOT_IN_SOURCE : Reason.NOT_SUPPORTED_YET);
            }
            if (expression instanceof FieldAccessExpr access
                    && access.getScope() instanceof ThisExpr thisExpr
                    && thisExpr.getTypeName().isEmpty()) {
                return fieldType(access.getNameAsString())
                        .map(Receiver::of)
                        .orElseGet(() -> Receiver.unresolved(Reason.NOT_SUPPORTED_YET));
            }
            return Receiver.unresolved(Reason.NOT_SUPPORTED_YET);
        }

        private void resolveAndRecord(
                Node expression,
                Optional<Position> position,
                String fqcn,
                String name,
                NodeList<Expression> arguments,
                boolean constructor) {
            if (fqcn.endsWith("[]") || !parsed.isSourceType(fqcn)) {
                record(expression, position, Reason.NOT_IN_SOURCE, null);
                return;
            }
            List<MethodUnit> candidates = methodsByType.getOrDefault(fqcn, List.of()).stream()
                    .filter(m -> m.signature().name().equals(name))
                    .filter(m -> m.signature().parameterTypes().size() == arguments.size())
                    .toList();
            if (candidates.isEmpty()) {
                record(expression, position, noCandidateReason(fqcn, constructor), null);
                return;
            }
            if (candidates.size() > 1) {
                List<Optional<String>> argumentTypes = new ArrayList<>();
                for (Expression argument : arguments) {
                    argumentTypes.add(argumentType(argument));
                }
                candidates = candidates.stream()
                        .filter(m -> matches(m.signature().parameterTypes(), argumentTypes))
                        .toList();
                if (candidates.size() != 1) {
                    record(expression, position, Reason.AMBIGUOUS, null);
                    return;
                }
            }
            record(expression, position, null, candidates.getFirst().signature());
        }

        private Reason noCandidateReason(String fqcn, boolean constructor) {
            if (fqcn.contains("$")) {
                return Reason.NOT_SUPPORTED_YET; // 入れ子の型のメソッドは u2
            }
            if (!constructor) {
                Optional<TypeDeclaration<?>> type = parsed.typeDeclaration(fqcn);
                if (type.isPresent()
                        && type.get() instanceof ClassOrInterfaceDeclaration c
                        && (c.isInterface() || !c.getExtendedTypes().isEmpty())) {
                    return Reason.NOT_SUPPORTED_YET; // インターフェースや親クラス経由は u3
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

        private Optional<String> argumentType(Expression argument) {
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
                return Optional.of(
                        d.getValue().toLowerCase(java.util.Locale.ROOT).endsWith("f") ? "float" : "double");
            }
            if (argument instanceof ObjectCreationExpr creation) {
                return Optional.of(parsed.resolveType(creation, creation.getType()));
            }
            if (argument instanceof CastExpr cast) {
                return Optional.of(parsed.resolveType(cast, cast.getType()));
            }
            if (argument instanceof NameExpr name) {
                return variableType(argument, name.getNameAsString())
                        .orElseGet(() -> fieldType(name.getNameAsString()));
            }
            return Optional.empty();
        }

        /**
         * 呼び出しより前に宣言された引数・ローカル変数・パターンの変数の型。
         *
         * @return 変数がなければ空。変数はあるが型を決められなければ「空の Optional」を包んだもの
         */
        private Optional<Optional<String>> variableType(Node use, String identifier) {
            int[] usePosition = positionOf(use);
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

        private Optional<String> fieldType(String identifier) {
            Optional<TypeDeclaration<?>> owner = parsed.typeDeclaration(caller.declaringType());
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

        private void record(Node expression, Optional<Position> position, Reason reason, MethodSignature callee) {
            Position at = position.or(expression::getBegin).orElse(Position.HOME);
            String id = CallSite.idOf(path, at.line, at.column);
            if (!ids.add(id)) {
                LOG.debug("duplicate call site id ignored: {}", id);
                return;
            }
            if (callee != null) {
                callSites.add(new CallSite(id, caller, callee, path, at.line, at.column, 1));
            } else {
                String text = expression.toString().replaceAll("\\s+", " ");
                unresolved.add(new UnresolvedCall(id, caller, text, reason, path, at.line));
            }
        }
    }
}
