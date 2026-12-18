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

import cherry.fsa.callgraph.CallSiteCollector.Found;
import cherry.fsa.callgraph.CallSiteCollector.Kind;
import cherry.fsa.callgraph.FallbackResolver.ArgumentType;
import cherry.fsa.callgraph.FallbackResolver.Outcome;
import cherry.fsa.callgraph.UnresolvedCall.Reason;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import com.github.javaparser.JavaToken;
import com.github.javaparser.ast.AccessSpecifier;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.CastExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.expr.SuperExpr;
import com.github.javaparser.ast.expr.ThisExpr;
import com.github.javaparser.ast.expr.TypeExpr;
import com.github.javaparser.ast.expr.VariableDeclarationExpr;
import com.github.javaparser.ast.stmt.ExplicitConstructorInvocationStmt;
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalEnumDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalRecordDeclarationStmt;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.UnsolvedSymbolException;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedMethodLikeDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.logic.FunctionalInterfaceLogic;
import com.github.javaparser.resolution.logic.MethodResolutionLogic;
import com.github.javaparser.resolution.model.SymbolReference;
import com.github.javaparser.resolution.types.ResolvedReferenceType;
import com.github.javaparser.resolution.types.ResolvedType;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 型の解決の部品（ソース → JDK → 依存 JAR）で呼び出し先を決める C3 の実装（BR1〜BR6・BR9・BR10、functional-spec.md WF1・ST1）。
 *
 * <p>型の解決の部品で決まらない式は、自前の解決（{@link FallbackResolver}）に任せる。グラフ作り（構文木の走査・型の解決・上書きの判定）は、すべて
 * 構文解析の専用スレッド（スタック 64 MB）の上で行う。各呼び出しの式は1回だけ解決する。名前と引数の数だけで推測して当てることはしない（Q4）。
 */
final class SymbolSolverCallGraphBuilder implements CallGraphBuilder {

    private static final Logger LOG = LoggerFactory.getLogger(SymbolSolverCallGraphBuilder.class);

    /** ソースの外に解決できても未解決（DYNAMIC）にする呼び出し（BR6.2。ルールのバージョンとともに固定する）。 */
    static final Set<String> DYNAMIC_METHODS = Set.of(
            "java.lang.reflect.Method#invoke",
            "java.lang.reflect.Constructor#newInstance",
            "java.lang.Class#newInstance",
            "java.lang.Class#forName",
            "java.lang.invoke.MethodHandle#invoke",
            "java.lang.invoke.MethodHandle#invokeExact",
            "java.lang.invoke.MethodHandle#invokeWithArguments");

    /** すべての型の親の型。受け手の宣言の型がこれなら、ソースの上書きへ広げない（BR1.2）。 */
    private static final String JAVA_LANG_OBJECT = "java.lang.Object";

    /**
     * ソースの型のコンストラクタに解決されたのに、ソースのシグネチャ（合成のものを含む）に結び付けられない呼び出しの、診断のメッセージの括弧の中の印（後ろに型の FQCN が続く。record-ctor-edges FR2.1）。
     */
    static final String UNMAPPED_SOURCE_CONSTRUCTOR = "unmapped source constructor ";

    /** 未解決の式の文として、構文木の字句から作る長さの目安（DisplayText がさらに 200 文字で切る）。 */
    private static final int EXPRESSION_TEXT_LIMIT = 1000;

    private final List<CallEdgeContributor> contributors;
    private final JarInspector inspector;
    private final UnaryOperator<TypeSolver> innerSolvers;
    private final Supplier<ResolutionCache> caches;

    /**
     * 本番の構成で作る。
     *
     * @param contributors 呼び出しを補う差し込み口（登録した順に呼ぶ）
     */
    SymbolSolverCallGraphBuilder(List<CallEdgeContributor> contributors) {
        this(contributors, new JarInspector(), UnaryOperator.identity(), ResolutionCache::new);
    }

    /**
     * 部品を指定して作る（テストで、内側の型の解決の部品を数える包みと、結果を貯める表を差し替える）。
     *
     * @param contributors 呼び出しを補う差し込み口
     * @param inspector 依存 JAR の事前の確かめ
     * @param innerSolvers 内側の型の解決の部品を包む関数
     * @param caches 結果を貯める表を作る関数
     */
    SymbolSolverCallGraphBuilder(
            List<CallEdgeContributor> contributors,
            JarInspector inspector,
            UnaryOperator<TypeSolver> innerSolvers,
            Supplier<ResolutionCache> caches) {
        this.contributors = List.copyOf(contributors);
        this.inspector = Objects.requireNonNull(inspector, "inspector");
        this.innerSolvers = Objects.requireNonNull(innerSolvers, "innerSolvers");
        this.caches = Objects.requireNonNull(caches, "caches");
    }

    @Override
    public CallGraph build(StructureResult structure, ClasspathSpec classpath) {
        // NFR9.8：構文木の走査と型の解決は、深い式でも止まらないよう専用のスレッドの上で行う
        return structure.parsed().onParserThread(() -> buildOnParserThread(structure, classpath));
    }

    private CallGraph buildOnParserThread(StructureResult structure, ClasspathSpec classpath) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        List<Path> jars = inspector.select(classpath.entries(), diagnostics);
        ResolutionCache cache = caches.get();
        TypeHierarchy hierarchy = TypeHierarchy.of(structure, cache);
        SyntheticMethods synthetic = SyntheticMethods.of(structure, hierarchy);
        List<Found> expressions = CallSiteCollector.collect(structure, hierarchy, synthetic);
        Builder builder;
        try (TypeResolution resolution = TypeResolution.create(structure, jars, innerSolvers)) {
            builder = new Builder(structure, hierarchy, synthetic, resolution);
            for (Found found : expressions) {
                builder.handle(found);
            }
            diagnostics.addAll(resolution.diagnostics());
        }
        CallGraph graph = builder.graph(diagnostics);
        graph = contribute(structure, graph, synthetic);
        LOG.debug(
                "call graph: {} expressions, {} call sites, {} unresolved, {} external calls, {} synthetic methods",
                expressions.size(),
                graph.callSites().size(),
                graph.unresolved().size(),
                graph.externalCallCount(),
                graph.syntheticMethods().size());
        return graph;
    }

    /** BR5.1：差し込んだ部品の呼び出し箇所を、登録した順に足す。 */
    private CallGraph contribute(StructureResult structure, CallGraph graph, SyntheticMethods synthetic) {
        if (contributors.isEmpty()) {
            return graph;
        }
        Set<MethodSignature> known = new HashSet<>(synthetic.all());
        for (MethodUnit method : structure.methods()) {
            known.add(method.signature());
        }
        CallGraph current = graph;
        for (CallEdgeContributor contributor : contributors) {
            List<CallSite> sites = new ArrayList<>(current.callSites());
            Set<String> keys = new HashSet<>();
            for (CallSite site : sites) {
                keys.add(keyOf(site));
            }
            List<Diagnostic> diagnostics = new ArrayList<>(current.diagnostics());
            for (CallSite site : contributor.contribute(structure, current)) {
                String problem = null;
                if (!known.contains(site.caller())) {
                    problem = "caller is not a source method";
                } else if (!known.contains(site.callee())) {
                    problem = "callee is not a source method";
                } else if (!keys.add(keyOf(site))) {
                    problem = "call site already exists";
                }
                if (problem == null) {
                    sites.add(site);
                } else {
                    diagnostics.add(Diagnostic.info(
                            DiagnosticKind.CONTRIBUTION_IGNORED,
                            site.relativePath(),
                            site.line(),
                            "contributed call " + DisplayText.quote(site.callSiteId()) + " "
                                    + DisplayText.quote(site.caller().text()) + " -> "
                                    + DisplayText.quote(site.callee().text()) + " was ignored: " + problem));
                }
            }
            sites.sort(CALL_SITE_ORDER);
            current = new CallGraph(
                    sites, current.unresolved(), current.syntheticMethods(), current.externalCallCount(), diagnostics);
        }
        return current;
    }

    private static String keyOf(CallSite site) {
        return site.callSiteId() + "|" + site.caller().text() + "|"
                + site.callee().text();
    }

    /** BR9.1：CallSite は relativePath・line・column・callee（同じなら caller）の順。 */
    static final Comparator<CallSite> CALL_SITE_ORDER = Comparator.comparing(CallSite::relativePath)
            .thenComparingInt(CallSite::line)
            .thenComparingInt(CallSite::column)
            .thenComparing(CallSite::callee)
            .thenComparing(CallSite::caller);

    /** 1回のグラフ作りの途中の状態。 */
    private static final class Builder {

        private final ParsedSources parsed;
        private final TypeHierarchy hierarchy;
        private final SyntheticMethods synthetic;
        private final TypeResolution resolution;
        private final JavaParserFacade facade;
        private final SolverArgumentTypes argumentTypes;
        private final FallbackResolver fallback;
        private final IdentityHashMap<Node, String> sourceTypeNames = new IdentityHashMap<>();
        private final Map<String, String> modules = new TreeMap<>();
        private final Map<String, CallSite> callSites = new LinkedHashMap<>();
        private final Map<String, UnresolvedCall> unresolved = new LinkedHashMap<>();
        private final Map<String, Integer> unresolvedColumns = new LinkedHashMap<>();
        /**
         * 診断のメッセージで理由の後ろに括弧で付ける文（RESOLVER_ERROR の原因になった例外のクラスの単純名と、結び付けられないソースのコンストラクタの印。診断のメッセージにだけ出す。出力の項目は増やさない）。
         */
        private final Map<String, String> unresolvedDetails = new HashMap<>();

        private final Map<String, List<MethodSignature>> externalTargets = new HashMap<>();
        private final Map<String, Set<String>> externalAncestors = new HashMap<>();
        private final Map<String, List<ResolvedReferenceType>> sourceAncestors = new HashMap<>();
        private int externalCalls;

        Builder(
                StructureResult structure,
                TypeHierarchy hierarchy,
                SyntheticMethods synthetic,
                TypeResolution resolution) {
            this.parsed = structure.parsed();
            this.hierarchy = hierarchy;
            this.synthetic = synthetic;
            this.resolution = resolution;
            this.facade = resolution.facade();
            Map<String, List<MethodUnit>> methodsByType = new TreeMap<>();
            for (MethodUnit method : structure.methods()) {
                methodsByType
                        .computeIfAbsent(method.declaringType(), k -> new ArrayList<>())
                        .add(method);
            }
            this.argumentTypes = new SolverArgumentTypes();
            this.fallback = new FallbackResolver(parsed, methodsByType, argumentTypes);
            for (TypeUnit unit : structure.types()) {
                parsed.typeDeclaration(unit.fqcn()).ifPresent(d -> sourceTypeNames.put(d, unit.fqcn()));
            }
        }

        /** 1つの呼び出しの式を扱う（functional-spec.md ST1）。 */
        void handle(Found found) {
            switch (found.kind()) {
                case IMPLICIT_SUPER -> record(found, List.of(found.callee()));
                case ENUM_CONSTANT -> enumConstant(found);
                case IMPLICIT_CLOSE -> implicitClose(found);
                default -> resolveExpression(found);
            }
        }

        /**
         * try-with-resources の資源が暗黙に呼ぶ {@code close()}（implicit-close-abstract FR1）。資源の静的な型（宣言の型。{@code var} なら初期化の式の型、{@code
         * try (r)} なら式の型。型変数なら範囲の型）の、引数のない {@code close()} を型の解決の部品で決め、書かれた {@code r.close()} と同じ規則で扱う（ソースの宣言なら上書きへ広げ、ソースの外の宣言なら
         * ソースの子の型の上書きか外部の呼び出し）。型が見つからなければ未解決にする。
         */
        private void implicitClose(Found found) {
            resolution.sourceTypes().beginExpression(moduleOf(found.relativePath()));
            ResolvedMethodDeclaration close;
            try {
                Optional<ResolvedReferenceTypeDeclaration> type = resourceTypeDeclaration(found.node());
                if (type.isEmpty()) {
                    unresolved(found, Reason.RECEIVER_UNKNOWN);
                    return;
                }
                SymbolReference<ResolvedMethodDeclaration> reference =
                        MethodResolutionLogic.solveMethodInType(type.get(), "close", List.of());
                if (!reference.isSolved()) {
                    unresolved(found, Reason.NOT_IN_SOURCE);
                    return;
                }
                close = reference.getCorrespondingDeclaration();
            } catch (StackOverflowError e) {
                LOG.debug("stack overflow while resolving {}", found.callSiteId());
                unresolved(found, Reason.RESOLVER_ERROR, e);
                return;
            } catch (UnsolvedSymbolException e) {
                // 資源の型（またはその親の型）が、ソースにも JDK にも依存 JAR にもない
                LOG.debug("resource type not found at {}: {}", found.callSiteId(), e.toString());
                unresolved(found, resolution.sourceTypes().ambiguousHit() ? Reason.AMBIGUOUS : Reason.NOT_IN_SOURCE);
                return;
            } catch (RuntimeException e) {
                LOG.debug("resource type resolution failed at {}: {}", found.callSiteId(), e.toString());
                unresolved(found, Reason.RESOLVER_ERROR, e);
                return;
            }
            try {
                resolved(found, close);
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("type resolution failed after solving {}: {}", found.callSiteId(), e.toString());
                unresolved(found, Reason.RESOLVER_ERROR, e);
            }
        }

        /** try-with-resources の資源の静的な型の宣言（型変数は範囲の型。参照の型でなければ空）。 */
        private Optional<ResolvedReferenceTypeDeclaration> resourceTypeDeclaration(Node resource) {
            ResolvedType type = resourceType(resource);
            if (type.isTypeVariable()) {
                // 型変数は型を消したもの（範囲があればその型、なければ java.lang.Object）
                type = type.erasure();
            }
            return type.isReferenceType() ? type.asReferenceType().getTypeDeclaration() : Optional.empty();
        }

        /** try-with-resources の資源の静的な型：宣言の形は宣言の型（{@code var} なら初期化の式の型）、{@code try (r)}・{@code try (this.f)} は式の型。 */
        private ResolvedType resourceType(Node resource) {
            if (resource instanceof VariableDeclarationExpr declaration) {
                VariableDeclarator variable = declaration.getVariable(0);
                if (variable.getType().isVarType()) {
                    return facade.getType(variable.getInitializer().orElseThrow());
                }
                return facade.convertToUsage(variable.getType());
            }
            return facade.getType((Expression) resource);
        }

        /** enum 定数の作成：引数の数が合う enum のコンストラクタが1つなら、それを呼ぶ（書かれていなければ合成の既定のコンストラクタ）。 */
        private void enumConstant(Found found) {
            EnumConstantDeclaration constant = (EnumConstantDeclaration) found.node();
            int arguments = constant.getArguments().size();
            List<MethodSignature> constructors = hierarchy.methodsOf(found.ownerType()).stream()
                    .filter(m -> m.kind() == MethodUnit.Kind.CONSTRUCTOR)
                    .map(MethodUnit::signature)
                    .toList();
            if (constructors.isEmpty()) {
                Optional<MethodSignature> implicit = synthetic.defaultConstructor(found.ownerType());
                if (implicit.isPresent() && arguments == 0) {
                    record(found, List.of(implicit.get()));
                }
                return;
            }
            List<MethodSignature> matching = constructors.stream()
                    .filter(c -> c.parameterTypes().size() == arguments)
                    .toList();
            if (matching.size() == 1) {
                record(found, matching);
            } else {
                unresolved(found, Reason.AMBIGUOUS);
            }
        }

        private void resolveExpression(Found found) {
            resolution.sourceTypes().beginExpression(moduleOf(found.relativePath()));
            if (found.node() instanceof MethodReferenceExpr reference
                    && reference.getIdentifier().equals("new")) {
                constructorReference(found, reference);
                return;
            }
            if (found.node() instanceof ExplicitConstructorInvocationStmt invocation
                    && enclosingType(invocation)
                            .filter(t -> t instanceof RecordDeclaration && isLocal(t))
                            .isPresent()) {
                // record-ctor-edges（レビューの指摘 R-02）：ローカルの record の中の this(...) は、そのローカルの record のコンストラクタへの呼び出し。
                // ローカルのクラスのメンバーと同じく、その行と呼び出しは囲むメソッドのものとしてすでに辿られる（BR3.1）ので、辺を作らない。
                // 自前の解決に任せると、囲む名前のある型（Found#ownerType）のコンストラクタに誤って当ててしまう
                LOG.debug("call to a local or anonymous class member ignored at {}", found.callSiteId());
                return;
            }
            Optional<? extends ResolvedMethodLikeDeclaration> declaration;
            RuntimeException failure = null;
            try {
                declaration = solve(found.node());
            } catch (StackOverflowError e) {
                // BR6.1：部品の中の深い再帰は、その式を RESOLVER_ERROR にして続ける（OutOfMemoryError などは捕まえない）
                LOG.debug("stack overflow while resolving {}", found.callSiteId());
                unresolved(found, Reason.RESOLVER_ERROR, e);
                return;
            } catch (RuntimeException e) {
                // UnsolvedSymbolException・UnsupportedOperationException・IllegalStateException など。式ごとに自前の解決へ進む
                LOG.debug("type resolution failed at {}: {}", found.callSiteId(), e.toString());
                declaration = Optional.empty();
                failure = e;
            }
            if (declaration.isPresent()) {
                try {
                    resolved(found, declaration.get());
                } catch (RuntimeException | StackOverflowError e) {
                    // FR1.4（symbol-resolver-fix）：呼び出し先が決まった後（宣言した型・名前を求めるところ）で部品が失敗しても、内部エラーにせず
                    // その式を RESOLVER_ERROR にして続ける（BR6.1）。本当の不具合を見分けられるよう、例外のクラスの名前を診断に残す
                    LOG.debug("type resolution failed after solving {}: {}", found.callSiteId(), e.toString());
                    unresolved(found, Reason.RESOLVER_ERROR, e);
                }
                return;
            }
            boolean ambiguous = resolution.sourceTypes().ambiguousHit();
            if (found.kind() == Kind.METHOD_REFERENCE) {
                // BR3.2：メソッド参照は受け取る関数型から1つに決める。決まらなければ未解決（名前だけで推測しない）
                unresolved(
                        found, ambiguous || referenceReceiverKnown(found) ? Reason.AMBIGUOUS : Reason.RECEIVER_UNKNOWN);
                return;
            }
            if (ambiguous) {
                // BR1.3：同じ FQCN の型を呼び出し元のモジュールで1つに決められなかった。自前の解決は FQCN だけで引くので使わない
                unresolved(found, Reason.AMBIGUOUS);
                return;
            }
            Optional<MethodSignature> implicit = implicitConstructor(found);
            if (implicit.isPresent()) {
                record(found, List.of(implicit.get()));
                return;
            }
            Outcome outcome = fallback(found);
            if (outcome.callee() != null) {
                sourceCallee(found, outcome.callee(), null);
                return;
            }
            unresolved(found, knownReceiverReason(found, reasonOf(outcome, failure, ambiguous)), failure);
        }

        /**
         * BR6.1：自前の解決で受け手の型が分からなくても、型の解決の部品では受け手の型が分かる（JDK の連鎖の途中でつまずいたなど）ときは RECEIVER_UNKNOWN にしない。引数の型が見つからなければ
         * NOT_IN_SOURCE、そうでなければ部品の失敗（RESOLVER_ERROR）。
         */
        private Reason knownReceiverReason(Found found, Reason reason) {
            if (reason != Reason.RECEIVER_UNKNOWN
                    || !(found.node() instanceof MethodCallExpr call)
                    || call.getScope().isEmpty()) {
                return reason;
            }
            if (!receiverTypeKnown(call.getScope().get())) {
                return reason; // 受け手の型は本当に分からない
            }
            for (Expression argument : call.getArguments()) {
                if (argumentTypes.typeOf(argument).missing()) {
                    return Reason.NOT_IN_SOURCE;
                }
            }
            return Reason.RESOLVER_ERROR;
        }

        /**
         * 受け手の式の型が型の解決の部品で分かるか。式の型を求められなくても、式がメソッドの呼び出しで、その宣言が決まれば、宣言の戻り値の型（例：{@code Stream#map} の {@code
         * Stream}）が受け手の型なので、分かるものとする（型引数の推論だけが失敗した場合）。
         */
        private boolean receiverTypeKnown(Expression scope) {
            try {
                facade.getType(scope);
                return true;
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("receiver type unknown: {}", e.toString());
            }
            if (!(scope instanceof MethodCallExpr inner)) {
                return false;
            }
            try {
                return facade.solve(inner).isSolved();
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("receiver call unresolved: {}", e.toString());
                return false;
            }
        }

        /**
         * {@code new X(...)} で、X がソースの型で、書かれていない既定のコンストラクタ（record の正準コンストラクタを含む）と引数の数が合い、同じ数の引数の書かれたコンストラクタがないとき、その合成のコンストラクタ（BR3.4・BR3.5）。
         */
        private Optional<MethodSignature> implicitConstructor(Found found) {
            if (!(found.node() instanceof ObjectCreationExpr creation)) {
                return Optional.empty();
            }
            String type = parsed.resolveType(creation, creation.getType());
            int arguments = creation.getArguments().size();
            return synthetic
                    .defaultConstructor(type)
                    .filter(c -> c.parameterTypes().size() == arguments)
                    .filter(c -> hierarchy.methodsOf(type).stream()
                            .noneMatch(m -> m.signature().isConstructor()
                                    && m.signature().parameterTypes().size() == arguments));
        }

        /**
         * {@code Type::new}（BR3.2）：{@code Type#<init>(...)} への呼び出し。型は型の解決の部品で決め、ソースの型なら、受け取る関数型のメソッドの引数（数と型）に合うコンストラクタ（書かれていなければ BR3.4
         * の合成のコンストラクタ）を1つ選ぶ。関数型が分からないときは、コンストラクタが1つだけの型に限ってそれを選ぶ。決まらなければ AMBIGUOUS。JDK・依存 JAR の型なら外部の呼び出し。配列の作成（{@code
         * T[]::new}）は {@code new T[n]} と同じく呼び出しではない。
         */
        private void constructorReference(Found found, MethodReferenceExpr reference) {
            if (!(reference.getScope() instanceof TypeExpr typeExpr)) {
                unresolved(found, Reason.RECEIVER_UNKNOWN);
                return;
            }
            if (typeExpr.getType() instanceof ArrayType) {
                LOG.debug("array constructor reference ignored at {}", found.callSiteId());
                return;
            }
            Optional<String> sourceType;
            try {
                ResolvedType type = facade.convertToUsage(typeExpr.getType());
                Optional<ResolvedReferenceTypeDeclaration> declaration =
                        type.isReferenceType() ? type.asReferenceType().getTypeDeclaration() : Optional.empty();
                if (declaration.isEmpty()) {
                    unresolved(found, Reason.RECEIVER_UNKNOWN);
                    return;
                }
                sourceType = sourceTypeOf(declaration.get());
            } catch (StackOverflowError e) {
                LOG.debug("stack overflow while resolving {}", found.callSiteId());
                unresolved(found, Reason.RESOLVER_ERROR, e);
                return;
            } catch (UnsolvedSymbolException e) {
                LOG.debug("constructor reference type not found at {}: {}", found.callSiteId(), e.toString());
                unresolved(found, resolution.sourceTypes().ambiguousHit() ? Reason.AMBIGUOUS : Reason.NOT_IN_SOURCE);
                return;
            } catch (RuntimeException e) {
                LOG.debug("constructor reference type resolution failed at {}: {}", found.callSiteId(), e.toString());
                unresolved(found, Reason.RESOLVER_ERROR, e);
                return;
            }
            if (sourceType.isEmpty()) {
                if (resolution.sourceTypes().ambiguousHit()) {
                    unresolved(found, Reason.AMBIGUOUS);
                } else {
                    // JDK・依存 JAR の型のコンストラクタ（BR1.2）
                    externalCalls++;
                }
                return;
            }
            Optional<MethodSignature> constructor =
                    selectConstructor(constructorsOf(sourceType.get()), functionalParameters(reference));
            if (constructor.isPresent()) {
                record(found, List.of(constructor.get()));
            } else {
                unresolved(found, Reason.AMBIGUOUS);
            }
        }

        /** 型のコンストラクタ（書かれたものと、BR3.4 の合成のもの）。 */
        private List<MethodSignature> constructorsOf(String type) {
            Set<MethodSignature> constructors = new TreeSet<>();
            for (MethodUnit method : hierarchy.methodsOf(type)) {
                if (method.kind() == MethodUnit.Kind.CONSTRUCTOR
                        || method.kind() == MethodUnit.Kind.COMPACT_CONSTRUCTOR) {
                    constructors.add(method.signature());
                }
            }
            synthetic.defaultConstructor(type).ifPresent(constructors::add);
            return List.copyOf(constructors);
        }

        /**
         * メソッド参照が受け取る関数型のメソッドの引数の型（型引数を当てはめて消したもの。分からない引数は空）。関数型が分からなければ空。
         */
        private Optional<List<Optional<String>>> functionalParameters(MethodReferenceExpr reference) {
            Optional<ResolvedType> functional = functionalTypeOf(reference);
            if (functional.isEmpty() || !functional.get().isReferenceType()) {
                return Optional.empty();
            }
            try {
                ResolvedReferenceType type = functional.get().asReferenceType();
                Optional<MethodUsage> method = FunctionalInterfaceLogic.getFunctionalMethod(type);
                if (method.isEmpty()) {
                    return Optional.empty();
                }
                List<Optional<String>> parameters = new ArrayList<>();
                for (ResolvedType parameter : method.get().getParamTypes()) {
                    parameters.add(erasedName(type.useThisTypeParametersOnTheGivenType(parameter)));
                }
                return Optional.of(parameters);
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("functional method unknown for {}: {}", reference, e.toString());
                return Optional.empty();
            }
        }

        /** メソッド参照の関数型。型の解決の部品で求め、だめなら書かれた型（変数の宣言・キャスト）から求める。 */
        private Optional<ResolvedType> functionalTypeOf(MethodReferenceExpr reference) {
            try {
                return Optional.of(facade.getType(reference));
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("method reference type unknown: {}", e.toString());
            }
            Optional<Type> written = reference.getParentNode().flatMap(parent -> switch (parent) {
                case VariableDeclarator variable
                when !variable.getType().isVarType() -> Optional.of(variable.getType());
                case CastExpr cast -> Optional.of(cast.getType());
                default -> Optional.empty();
            });
            if (written.isEmpty()) {
                return Optional.empty();
            }
            try {
                return Optional.of(facade.convertToUsage(written.get()));
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("declared functional type unknown: {}", e.toString());
                return Optional.empty();
            }
        }

        /**
         * コンストラクタを1つ選ぶ：引数の数が合うものが1つならそれ、複数なら引数の型が同じもの、なければボクシングで合うものが1つのとき。関数型が分からなければ、コンストラクタが1つだけのときに限る。
         */
        private static Optional<MethodSignature> selectConstructor(
                List<MethodSignature> constructors, Optional<List<Optional<String>>> parameters) {
            if (parameters.isEmpty()) {
                return constructors.size() == 1 ? Optional.of(constructors.getFirst()) : Optional.empty();
            }
            List<Optional<String>> types = parameters.get();
            List<MethodSignature> arity = constructors.stream()
                    .filter(c -> c.parameterTypes().size() == types.size())
                    .toList();
            if (arity.size() <= 1) {
                return arity.stream().findFirst();
            }
            for (boolean boxing : new boolean[] {false, true}) {
                List<MethodSignature> matching = arity.stream()
                        .filter(c -> sameTypes(c.parameterTypes(), types, boxing))
                        .toList();
                if (matching.size() == 1) {
                    return Optional.of(matching.getFirst());
                }
            }
            return Optional.empty();
        }

        private static boolean sameTypes(List<String> parameters, List<Optional<String>> types, boolean boxing) {
            for (int i = 0; i < parameters.size(); i++) {
                Optional<String> type = types.get(i);
                if (type.isPresent()
                        && !type.get().equals(parameters.get(i))
                        && !(boxing && boxed(type.get()).equals(boxed(parameters.get(i))))) {
                    return false;
                }
            }
            return true;
        }

        private static String boxed(String type) {
            return switch (type) {
                case "boolean" -> "java.lang.Boolean";
                case "byte" -> "java.lang.Byte";
                case "char" -> "java.lang.Character";
                case "short" -> "java.lang.Short";
                case "int" -> "java.lang.Integer";
                case "long" -> "java.lang.Long";
                case "float" -> "java.lang.Float";
                case "double" -> "java.lang.Double";
                default -> type;
            };
        }

        /** 型を消した名前（構造の解析のシグネチャの引数の書き方）。型変数・ワイルドカードなど決まらないものは空。 */
        static Optional<String> erasedName(ResolvedType type) {
            if (type.isPrimitive()) {
                return Optional.of(type.asPrimitive().describe());
            }
            if (type.isArray()) {
                return erasedName(type.asArrayType().getComponentType()).map(c -> c + "[]");
            }
            if (type.isReferenceType()) {
                return Optional.of(type.asReferenceType().getQualifiedName());
            }
            if (type.isWildcard() && type.asWildcard().isBounded()) {
                // ? super Integer・? extends Shape（ストリームの map などの引数の関数型）
                return erasedName(type.asWildcard().getBoundedType());
            }
            return Optional.empty();
        }

        private static Reason reasonOf(Outcome outcome, @Nullable RuntimeException failure, boolean ambiguous) {
            if (ambiguous) {
                return Reason.AMBIGUOUS;
            }
            if (failure != null && !(failure instanceof UnsolvedSymbolException)) {
                return Reason.RESOLVER_ERROR;
            }
            return switch (outcome.reason()) {
                case NOT_SUPPORTED_YET -> outcome.receiverKnown() ? Reason.NOT_IN_SOURCE : Reason.RECEIVER_UNKNOWN;
                case null -> Reason.RECEIVER_UNKNOWN;
                default -> outcome.reason();
            };
        }

        private Optional<? extends ResolvedMethodLikeDeclaration> solve(Node node) {
            SymbolReference<? extends ResolvedMethodLikeDeclaration> reference = switch (node) {
                case MethodCallExpr call -> facade.solve(call);
                case ObjectCreationExpr creation -> facade.solve(creation);
                // record-ctor-edges FR3.1：JavaParser は this(...) の呼び出し先を、囲むクラス（ClassOrInterfaceDeclaration）の
                // コンストラクタから探すため、クラスの中に入れ子になった record の this(...) を外側のクラスのコンストラクタに解決してしまう。
                // record の中では部品を使わず、自前の解決（その record のコンストラクタ）に任せる。
                // 入れ子でない record では、部品は今までも「解決できない」を返し、自前の解決に進んでいた。
                // enum-ctor-cleanup FR1.1：enum の中でも同じく外側のクラスのコンストラクタに解決してしまうため、いちばん近くで囲む型の宣言が
                // クラス（ClassOrInterfaceDeclaration）でない（record か enum）ときは、部品を使わず自前の解決（その型のコンストラクタ）に任せる
                case ExplicitConstructorInvocationStmt invocation
                when !insideClass(invocation) -> SymbolReference.unsolved();
                case ExplicitConstructorInvocationStmt invocation -> facade.solve(invocation);
                case MethodReferenceExpr reference2 -> facade.solve(reference2);
                default -> throw new IllegalArgumentException("not a call expression: " + node.getClass());
            };
            return reference.isSolved() ? Optional.of(reference.getCorrespondingDeclaration()) : Optional.empty();
        }

        /** 文をいちばん近くで囲む型の宣言がクラス（{@link ClassOrInterfaceDeclaration}）か。record・enum のときは偽。 */
        private static boolean insideClass(Node node) {
            return enclosingType(node)
                    .filter(t -> t instanceof ClassOrInterfaceDeclaration)
                    .isPresent();
        }

        /** 節をいちばん近くで囲む型の宣言。 */
        private static Optional<TypeDeclaration<?>> enclosingType(Node node) {
            Optional<Node> parent = node.getParentNode();
            while (parent.isPresent()) {
                if (parent.get() instanceof TypeDeclaration<?> type) {
                    return Optional.of(type);
                }
                parent = parent.get().getParentNode();
            }
            return Optional.empty();
        }

        /**
         * ローカルの型（メソッドの中で宣言する型と、その中に入れ子になった型）か。構造の解析は、ローカルの型をソースの型として持たない（{@link #sourceTypeNames}
         * にない）。名前のある型は、ローカルの型の宣言の文を囲まないので、ここでは真にならない。
         */
        private boolean isLocal(TypeDeclaration<?> type) {
            if (sourceTypeNames.containsKey(type)) {
                return false;
            }
            Optional<Node> node = Optional.of(type);
            while (node.isPresent()) {
                if (node.get() instanceof LocalRecordDeclarationStmt
                        || node.get() instanceof LocalClassDeclarationStmt
                        || node.get() instanceof LocalEnumDeclarationStmt) {
                    return true;
                }
                node = node.get().getParentNode();
            }
            return false;
        }

        /** 宣言する型が、ソースの中のローカルの型か。 */
        private boolean declaredInLocalType(ResolvedMethodLikeDeclaration declaration) {
            return declaration
                    .declaringType()
                    .toAst()
                    .filter(n -> n instanceof TypeDeclaration<?>)
                    .map(n -> (TypeDeclaration<?>) n)
                    .filter(this::isLocal)
                    .isPresent();
        }

        private Outcome fallback(Found found) {
            return switch (found.node()) {
                case MethodCallExpr call -> fallback.methodCall(call, found.ownerType());
                case ObjectCreationExpr creation -> fallback.creation(creation, found.ownerType());
                case ExplicitConstructorInvocationStmt invocation ->
                    fallback.explicitConstructor(invocation, found.ownerType());
                default -> Outcome.unresolved(Reason.RECEIVER_UNKNOWN, false);
            };
        }

        private boolean referenceReceiverKnown(Found found) {
            MethodReferenceExpr reference = (MethodReferenceExpr) found.node();
            Expression scope = reference.getScope();
            if (scope instanceof ThisExpr || scope instanceof SuperExpr || scope instanceof TypeExpr) {
                return true;
            }
            return scope instanceof NameExpr name
                    && parsed.resolveTypeName(reference, name.getNameAsString())
                            .filter(parsed::isSourceType)
                            .isPresent();
        }

        /** 型の解決の部品で呼び出し先が決まったとき（BR1.2・BR6.2）。 */
        private void resolved(Found found, ResolvedMethodLikeDeclaration declaration) {
            Optional<Node> ast = declaration.toAst();
            if (ast.isPresent() && ast.get() instanceof BodyDeclaration<?> body) {
                Optional<MethodSignature> signature = parsed.signatureOf(body);
                if (signature.isPresent()) {
                    sourceCallee(found, signature.get(), receiverTypeOf(found));
                } else {
                    // 無名クラス・ローカルクラスのメソッド：その行と呼び出しは、囲むメソッドのものとしてすでに辿られる（BR3.1）
                    LOG.debug("call to a local or anonymous class member ignored at {}", found.callSiteId());
                }
                return;
            }
            if (declaredInLocalType(declaration)) {
                // record-ctor-edges（レビューの指摘 R-02）：ローカルの型の宣言の位置のないメンバー（ローカルの record の正準コンストラクタなど）。
                // 書かれたメンバーと同じく、囲むメソッドのものとしてすでに辿られる（BR3.1）ので、外部の呼び出しにも未解決にも数えない
                LOG.debug("call to a local or anonymous class member ignored at {}", found.callSiteId());
                return;
            }
            Optional<String> sourceType = sourceTypeOf(declaration.declaringType());
            if (sourceType.isPresent() && declaration instanceof ResolvedConstructorDeclaration) {
                // 書かれていない既定のコンストラクタ（BR3.4）
                Optional<MethodSignature> implicit = synthetic.defaultConstructor(sourceType.get());
                if (implicit.isPresent()) {
                    record(found, List.of(implicit.get()));
                    return;
                }
                // record-ctor-edges FR1.1・FR1.2：JavaParser は compact constructor をコンストラクタとして持たず、宣言の位置のない正準コンストラクタ
                // （CanonicalRecordConstructor）を返す。その record の compact constructor（構造の解析と同じシグネチャ）を呼び出し先にする（仮想の呼び出しではない）
                Optional<MethodSignature> compact = compactConstructor(sourceType.get())
                        .filter(c -> c.parameterTypes().size() == declaration.getNumberOfParams());
                if (compact.isPresent()) {
                    record(found, List.of(compact.get()));
                    return;
                }
                // record-ctor-edges FR2.1：ソースの型のコンストラクタなのに、ソースのシグネチャに結び付けられない。外部の呼び出しに数えず、見える形で残す
                unresolved(found, Reason.NOT_IN_SOURCE, UNMAPPED_SOURCE_CONSTRUCTOR + sourceType.get());
                return;
            }
            String qualified = declaration.declaringType().getQualifiedName() + "#" + declaration.getName();
            if (DYNAMIC_METHODS.contains(qualified)) {
                unresolved(found, Reason.DYNAMIC);
                return;
            }
            if (declaration instanceof ResolvedMethodDeclaration method && isExternalVirtualCall(found, method)) {
                // FR3.4・BR4.1：JDK・依存 JAR の型のメソッドでも、ソースの子の型が上書きしていれば、そのすべてを呼び出し先にする
                List<MethodSignature> targets = externalDispatchTargets(found, method);
                if (!targets.isEmpty()) {
                    record(found, targets);
                    return;
                }
            }
            // ソースの外（JDK・依存 JAR）と、ソースの型の暗黙のメンバー（enum の values()・record の読み出しなど）で、ソースの中に実装がないもの：到達には使わず数えるだけ。
            // ソースの型のコンストラクタはここに来ない（上で辺か未解決にする。record-ctor-edges FR2.1）
            externalCalls++;
        }

        /** ソースの record の compact constructor のシグネチャ（構造の解析が記録した名前。record でないか、compact constructor がなければ空）。 */
        private Optional<MethodSignature> compactConstructor(String type) {
            return parsed.typeDeclaration(type)
                    .filter(d -> d instanceof RecordDeclaration)
                    .flatMap(d -> ((RecordDeclaration) d)
                            .getCompactConstructors().stream().findFirst())
                    .flatMap(parsed::signatureOf);
        }

        /** BR4.2：static・private のメソッドと super.m() は広げない（ソースの外のメソッド）。 */
        private static boolean isExternalVirtualCall(Found found, ResolvedMethodDeclaration method) {
            if (method.isStatic() || method.accessSpecifier() == AccessSpecifier.PRIVATE) {
                return false;
            }
            return switch (found.node()) {
                case MethodCallExpr call ->
                    call.getScope().filter(s -> s instanceof SuperExpr).isEmpty();
                case MethodReferenceExpr reference -> !(reference.getScope() instanceof SuperExpr);
                default -> found.kind() == Kind.IMPLICIT_CLOSE;
            };
        }

        /**
         * ソースの外の型のメソッドへの呼び出しの、ソースの中の呼び出し先（BR4.1）。受け手の宣言の型がソースの型なら、その型と子の型。ソースの外の型（受け手の型が分からなければメソッドを宣言した型）なら、その型を継承・実装する（親の型をソースの外でたどった先で当たるものを含む）ソースの型。
         */
        private List<MethodSignature> externalDispatchTargets(Found found, ResolvedMethodDeclaration method) {
            try {
                String declaring = method.declaringType().getQualifiedName();
                Receiver receiver = receiverOfExternalCall(found);
                String start = receiver.sourceType();
                String external = start == null ? Objects.requireNonNullElse(receiver.externalType(), declaring) : null;
                if (JAVA_LANG_OBJECT.equals(external)) {
                    // BR1.2：受け手の宣言の型が java.lang.Object（範囲のない型変数を含む）なら、ソースの上書きへ広げず外部の呼び出しにする
                    return List.of();
                }
                String key = start + "|" + external + "|" + method.getQualifiedSignature();
                List<MethodSignature> cached = externalTargets.get(key);
                if (cached != null) {
                    return cached;
                }
                Set<String> instanceTypes = new TreeSet<>();
                if (start != null) {
                    instanceTypes.add(start);
                    instanceTypes.addAll(hierarchy.subtypes(start));
                } else {
                    // start が null のときは external に宣言した型か受け手の型を入れてある
                    instanceTypes.addAll(sourceSubtypesOf(Objects.requireNonNull(external)));
                }
                List<MethodSignature> targets = instanceTypes.isEmpty()
                        ? List.of()
                        : hierarchy.externalDispatchTargets(
                                start, instanceTypes, candidate -> overridesExternal(candidate, method));
                externalTargets.put(key, targets);
                return targets;
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("dispatch of an external method failed at {}: {}", found.callSiteId(), e.toString());
                return List.of();
            }
        }

        /**
         * 受け手の宣言の型。ソースの型なら sourceType（構造の解析の FQCN）、ソースの外の型なら externalType。分からなければ両方 null。
         *
         * @param sourceType ソースの型
         * @param externalType ソースの外の型の FQCN
         */
        private record Receiver(
                @Nullable String sourceType, @Nullable String externalType) {}

        private Receiver receiverOfExternalCall(Found found) {
            ResolvedType type;
            try {
                switch (found.node()) {
                    case MethodCallExpr call -> {
                        Optional<Expression> scope = call.getScope();
                        if (scope.isEmpty()
                                || (scope.get() instanceof ThisExpr thisExpr
                                        && thisExpr.getTypeName().isEmpty())) {
                            return new Receiver(found.ownerType(), null);
                        }
                        type = facade.getType(scope.get());
                    }
                    case MethodReferenceExpr reference -> {
                        Expression scope = reference.getScope();
                        if (scope instanceof ThisExpr thisExpr
                                && thisExpr.getTypeName().isEmpty()) {
                            return new Receiver(found.ownerType(), null);
                        }
                        type = scope instanceof TypeExpr typeExpr
                                ? facade.convertToUsage(typeExpr.getType())
                                : facade.getType(scope);
                    }
                    case Node resource when found.kind() == Kind.IMPLICIT_CLOSE -> type = resourceType(resource);
                    default -> {
                        return new Receiver(null, null);
                    }
                }
            } catch (RuntimeException | StackOverflowError e) {
                LOG.debug("receiver type unknown at {}: {}", found.callSiteId(), e.toString());
                return new Receiver(null, null);
            }
            if (type.isTypeVariable()) {
                // 型変数は型を消したもの（範囲があればその型、なければ java.lang.Object）
                type = type.erasure();
            }
            if (!type.isReferenceType()) {
                return new Receiver(null, null); // そのほか：メソッドを宣言した型を使う
            }
            Optional<ResolvedReferenceTypeDeclaration> declaration =
                    type.asReferenceType().getTypeDeclaration();
            if (declaration.isEmpty()) {
                return new Receiver(null, null);
            }
            Optional<String> source = sourceTypeOf(declaration.get());
            return source.isPresent()
                    ? new Receiver(source.get(), null)
                    : new Receiver(null, declaration.get().getQualifiedName());
        }

        /** ソースの外の型 type を継承・実装するソースの型（直接・間接）。 */
        private Set<String> sourceSubtypesOf(String type) {
            Set<String> result = new TreeSet<>();
            for (String external : hierarchy.externalSupertypes()) {
                if (external.equals(type) || externalAncestors(external).contains(type)) {
                    result.addAll(hierarchy.subtypes(external));
                }
            }
            return result;
        }

        /** ソースの外の型の、すべての親の型の FQCN（型の解決の部品で求める。求められなければ空）。 */
        private Set<String> externalAncestors(String type) {
            return externalAncestors.computeIfAbsent(type, t -> {
                try {
                    SymbolReference<ResolvedReferenceTypeDeclaration> reference =
                            resolution.root().tryToSolveType(t);
                    if (!reference.isSolved()) {
                        return Set.of();
                    }
                    Set<String> names = new HashSet<>();
                    for (ResolvedReferenceType ancestor :
                            reference.getCorrespondingDeclaration().getAllAncestors()) {
                        names.add(ancestor.getQualifiedName());
                    }
                    return names;
                } catch (RuntimeException | StackOverflowError e) {
                    LOG.debug("ancestors of {} unknown: {}", t, e.toString());
                    return Set.of();
                }
            });
        }

        /**
         * ソースのメソッドが、ソースの外のメソッドを上書きするか：同じ名前・同じ引数の数で、各引数の型が、ソースのメソッドを宣言した型から見た（型引数を当てはめて消した）ソースの外のメソッドの引数の型と同じ。型変数のままの引数はどの型とも一致するものとする（BR4.1
         * の判定）。
         */
        private boolean overridesExternal(MethodUnit candidate, ResolvedMethodDeclaration method) {
            MethodSignature signature = candidate.signature();
            if (!signature.name().equals(method.getName())
                    || signature.parameterTypes().size() != method.getNumberOfParams()) {
                return false;
            }
            String declaring = method.declaringType().getQualifiedName();
            Optional<ResolvedReferenceType> view = sourceAncestors(candidate.declaringType()).stream()
                    .filter(a -> a.getQualifiedName().equals(declaring))
                    .findFirst();
            for (int i = 0; i < method.getNumberOfParams(); i++) {
                ResolvedType parameter = method.getParam(i).getType();
                if (view.isPresent()) {
                    parameter = view.get().useThisTypeParametersOnTheGivenType(parameter);
                }
                Optional<String> erased = erasedName(parameter);
                if (erased.isPresent()
                        && !erased.get().equals(signature.parameterTypes().get(i))) {
                    return false;
                }
            }
            return true;
        }

        /** 自前の解決で決まらない引数の型を、型の解決の部品で求める（BR1.1・BR6.1）。 */
        private final class SolverArgumentTypes implements FallbackResolver.ArgumentTypes {

            @Override
            public ArgumentType typeOf(Expression argument) {
                try {
                    ResolvedType type = facade.getType(argument);
                    if (type.isReferenceType()) {
                        Optional<ResolvedReferenceTypeDeclaration> declaration =
                                type.asReferenceType().getTypeDeclaration();
                        if (declaration.isPresent()) {
                            Optional<String> source = sourceTypeOf(declaration.get());
                            if (source.isPresent()) {
                                return ArgumentType.of(source.get());
                            }
                        }
                    }
                    return erasedName(type).map(ArgumentType::of).orElse(ArgumentType.UNKNOWN);
                } catch (UnsolvedSymbolException e) {
                    // 引数の型（またはその式の中の型）がソースにも JDK にも依存 JAR にもない
                    LOG.debug("argument type not found: {}", e.toString());
                    return ArgumentType.MISSING;
                } catch (RuntimeException | StackOverflowError e) {
                    LOG.debug("argument type unknown: {}", e.toString());
                    return ArgumentType.UNKNOWN;
                }
            }

            @Override
            public boolean isAssignable(String argumentType, String parameterType) {
                if (boxed(argumentType).equals(boxed(parameterType))) {
                    return true;
                }
                if (parameterType.equals("java.lang.Object")) {
                    return true; // 参照の型はそのまま、基本の型はボクシングで渡せる
                }
                if (hierarchy.isSourceType(argumentType)) {
                    return hierarchy.allBindings(argumentType).containsKey(parameterType)
                            || sourceAncestors(argumentType).stream()
                                    .anyMatch(a -> a.getQualifiedName().equals(parameterType));
                }
                return externalAncestors(argumentType).contains(parameterType);
            }
        }

        /** ソースの型の、すべての親の型（型引数を当てはめたもの）。enum 定数の本体は enum のもの。 */
        private List<ResolvedReferenceType> sourceAncestors(String type) {
            List<ResolvedReferenceType> cached = sourceAncestors.get(type);
            if (cached != null) {
                return cached;
            }
            List<ResolvedReferenceType> ancestors = List.of();
            Optional<TypeDeclaration<?>> declaration = parsed.typeDeclaration(type);
            if (declaration.isPresent()) {
                try {
                    ancestors = List.copyOf(
                            facade.getTypeDeclaration(declaration.get()).getAllAncestors());
                } catch (RuntimeException | StackOverflowError e) {
                    LOG.debug("ancestors of {} unknown: {}", type, e.toString());
                }
            } else {
                Optional<String> parent = hierarchy.superclass(type);
                if (parent.isPresent()) {
                    ancestors = sourceAncestors(parent.get());
                }
            }
            sourceAncestors.put(type, ancestors);
            return ancestors;
        }

        /**
         * ソースのメソッドが呼び出し先のとき。上書きできるものは子の型の上書きへ広げる（BR4）。静的に決まった呼び出し先が本体のないソースのメソッド（抽象メソッド）なら、その宣言も呼び出し先に加える
         * （implicit-close-abstract FR2.1・FR2.2。dispatchTargetCount は宣言を含めた数）。
         */
        private void sourceCallee(Found found, MethodSignature callee, @Nullable String receiverType) {
            if (!isVirtualCall(found, callee)) {
                record(found, List.of(callee));
                return;
            }
            String start = receiverType;
            if (start == null || !hierarchy.allBindings(start).containsKey(callee.declaringType())) {
                start = callee.declaringType();
            }
            List<MethodSignature> targets = hierarchy.dispatchTargets(start, callee);
            if (hierarchy.isAbstract(callee)) {
                Set<MethodSignature> callees = new TreeSet<>(targets);
                callees.add(callee);
                record(found, List.copyOf(callees));
            } else if (!targets.isEmpty()) {
                record(found, targets);
            }
            if (!targets.isEmpty()) {
                return;
            }
            if (hierarchy.mayBeImplementedAnonymously(start)
                    || hierarchy.mayBeImplementedAnonymously(callee.declaringType())) {
                // BR4.3 のただし書き：実装がラムダ・無名クラス・ローカルクラスだけなら、作った場所の囲むメソッドから辿られるので未解決にしない
                // （抽象メソッドなら、上で宣言への辺だけを作った。FR2.3）
                LOG.debug("only anonymous implementations for {} at {}", callee, found.callSiteId());
                return;
            }
            // 本体のある実装がソースにない：宣言への辺（抽象メソッドのとき）に加えて、未解決にも残す（FR2.3。同じ呼び出し箇所が辺と未解決の両方に出る）
            unresolved(found, Reason.NO_IMPLEMENTATION);
        }

        /** BR4.2：static・private・final・final のクラス・コンストラクタ・super.m() は広げない。 */
        private boolean isVirtualCall(Found found, MethodSignature callee) {
            if (hierarchy.isNonVirtual(callee)) {
                return false;
            }
            if (found.node() instanceof MethodCallExpr call) {
                return call.getScope().filter(s -> s instanceof SuperExpr).isEmpty();
            }
            if (found.node() instanceof MethodReferenceExpr reference) {
                return !(reference.getScope() instanceof SuperExpr);
            }
            // try-with-resources の暗黙の close() は、資源を受け手にした仮想の呼び出し
            return found.kind() == Kind.IMPLICIT_CLOSE;
        }

        /** 受け手の宣言の型（ソースの型なら構造の解析の FQCN）。 */
        private @Nullable String receiverTypeOf(Found found) {
            if (found.kind() == Kind.IMPLICIT_CLOSE) {
                try {
                    return resourceTypeDeclaration(found.node())
                            .flatMap(this::sourceTypeOf)
                            .orElse(null);
                } catch (RuntimeException e) {
                    LOG.debug("resource type unknown at {}: {}", found.callSiteId(), e.toString());
                    return null;
                }
            }
            if (!(found.node() instanceof MethodCallExpr call)) {
                return null;
            }
            Optional<Expression> scope = call.getScope();
            if (scope.isEmpty() || scope.get() instanceof ThisExpr) {
                return found.ownerType();
            }
            try {
                ResolvedType type = facade.getType(scope.get());
                if (type.isReferenceType()) {
                    return type.asReferenceType()
                            .getTypeDeclaration()
                            .flatMap(this::sourceTypeOf)
                            .orElse(null);
                }
            } catch (RuntimeException e) {
                LOG.debug("receiver type unknown at {}: {}", found.callSiteId(), e.toString());
            }
            return null;
        }

        private Optional<String> sourceTypeOf(ResolvedReferenceTypeDeclaration type) {
            return type.toAst().filter(n -> n instanceof TypeDeclaration<?>).map(sourceTypeNames::get);
        }

        private String moduleOf(String relativePath) {
            return modules.computeIfAbsent(relativePath, path -> {
                String packageName = parsed.compilationUnit(path)
                        .flatMap(u -> u.getPackageDeclaration())
                        .map(p -> p.getNameAsString())
                        .orElse("");
                return SourceTypeSolver.moduleOf(path, packageName);
            });
        }

        private void record(Found found, List<MethodSignature> callees) {
            for (MethodSignature caller : found.callers()) {
                for (MethodSignature callee : callees) {
                    CallSite site = new CallSite(
                            found.callSiteId(),
                            caller,
                            callee,
                            found.relativePath(),
                            found.line(),
                            found.column(),
                            callees.size());
                    callSites.putIfAbsent(keyOf(site), site);
                }
            }
        }

        private void unresolved(Found found, Reason reason) {
            unresolved(found, reason, (String) null);
        }

        /**
         * 未解決の呼び出しを記録する。理由が RESOLVER_ERROR で原因の例外が分かるときは、そのクラスの単純名を覚えておき、診断のメッセージに {@code RESOLVER_ERROR(IllegalStateException): 式}
         * の形で出す（レビューの指摘 R-01：部品の失敗と、このツールの不具合による例外を見分けられるようにする。終了コードは変えない）。
         */
        private void unresolved(Found found, Reason reason, @Nullable Throwable cause) {
            unresolved(found, reason, reason == Reason.RESOLVER_ERROR && cause != null ? causeName(cause) : null);
        }

        /**
         * 未解決の呼び出しを記録する。detail があれば、診断のメッセージで理由の後ろに括弧で付ける（{@code 理由(detail): 式}。出力の項目は増やさない）。
         *
         * @param detail 括弧に入れる文（なければ null）。RESOLVER_ERROR の原因の例外のクラスの単純名（R-01）か、結び付けられないソースのコンストラクタの印
         *     （{@link #UNMAPPED_SOURCE_CONSTRUCTOR} と型の FQCN。record-ctor-edges FR2.1）
         */
        private void unresolved(Found found, Reason reason, @Nullable String detail) {
            String text = DisplayText.quote(expressionText(found.node()));
            for (MethodSignature caller : found.callers()) {
                String key = found.callSiteId() + "|" + caller.text();
                if (!unresolved.containsKey(key)) {
                    unresolved.put(
                            key,
                            new UnresolvedCall(
                                    found.callSiteId(), caller, text, reason, found.relativePath(), found.line()));
                    unresolvedColumns.put(key, found.column());
                    if (detail != null) {
                        unresolvedDetails.put(key, detail);
                    }
                }
            }
        }

        /** 例外のクラスの単純名（無名のクラスなどで単純名が空なら完全な名前）。 */
        private static String causeName(Throwable cause) {
            String name = cause.getClass().getSimpleName();
            return name.isEmpty() ? cause.getClass().getName() : name;
        }

        /** 式の文（構文木の字句から作る。深い式でも再帰の印字を使わない。空白は1つにまとめる）。 */
        private static String expressionText(Node node) {
            StringBuilder text = new StringBuilder();
            Optional<com.github.javaparser.TokenRange> range = node.getTokenRange();
            if (range.isEmpty()) {
                return node.getClass().getSimpleName();
            }
            for (JavaToken token : range.get()) {
                String part = token.getCategory().isWhitespaceOrComment() ? " " : token.getText();
                if (part.equals(" ") && (text.isEmpty() || text.charAt(text.length() - 1) == ' ')) {
                    continue;
                }
                text.append(part);
                if (text.length() > EXPRESSION_TEXT_LIMIT) {
                    break;
                }
            }
            return text.toString().strip();
        }

        CallGraph graph(List<Diagnostic> diagnostics) {
            List<CallSite> sites = new ArrayList<>(callSites.values());
            sites.sort(CALL_SITE_ORDER);
            // keys は unresolved のキーそのものなので、unresolved.get(k) は必ず値を返す
            List<String> keys = new ArrayList<>(unresolved.keySet());
            keys.sort(Comparator.comparing((String k) ->
                            Objects.requireNonNull(unresolved.get(k)).relativePath())
                    .thenComparingInt(
                            k -> Objects.requireNonNull(unresolved.get(k)).line())
                    .thenComparingInt(unresolvedColumns::get)
                    .thenComparing(
                            k -> Objects.requireNonNull(unresolved.get(k)).caller()));
            List<UnresolvedCall> calls = new ArrayList<>();
            List<Diagnostic> all = new ArrayList<>(diagnostics);
            for (String key : keys) {
                UnresolvedCall call = Objects.requireNonNull(unresolved.get(key));
                calls.add(call);
                // 式はソースの断片（信頼できない入力）で、記録の時点で DisplayText で加工してある（NFR10.7）
                // RESOLVER_ERROR で原因の例外が分かるときは、理由の後ろにそのクラスの単純名を括弧で付ける（R-01。項目は増やさない）。
                // 結び付けられないソースのコンストラクタは NOT_IN_SOURCE(unmapped source constructor 型の FQCN) にする（record-ctor-edges FR2.1）
                String detail = unresolvedDetails.get(key);
                String message =
                        call.reason() + (detail == null ? "" : "(" + detail + ")") + ": " + call.expressionText();
                all.add(
                        call.reason() == Reason.NOT_IN_SOURCE
                                ? Diagnostic.info(
                                        DiagnosticKind.CALL_UNRESOLVED, call.relativePath(), call.line(), message)
                                : Diagnostic.warning(
                                        DiagnosticKind.CALL_UNRESOLVED, call.relativePath(), call.line(), message));
            }
            return new CallGraph(sites, calls, synthetic.all(), externalCalls, all);
        }
    }
}
