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

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.DisplayText;
import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureResult;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.resolution.SymbolResolver;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.cache.Cache;
import com.github.javaparser.resolution.cache.CacheStats;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import com.github.javaparser.symbolsolver.JavaSymbolSolver;
import com.github.javaparser.symbolsolver.cache.DefaultCacheStats;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import com.github.javaparser.symbolsolver.resolution.typesolvers.CombinedTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.JarTypeSolver;
import com.github.javaparser.symbolsolver.resolution.typesolvers.ReflectionTypeSolver;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import javassist.ClassPool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1回の実行で1つだけ作る型の解決の部品の組み立て（security-design.md 1、BR1.1・BR10.1）。
 *
 * <p>{@code CombinedTypeSolver} に、ソースの型（{@link SourceTypeSolver}）→ JDK の型（{@link JdkModulePredicate} で絞った {@code
 * ReflectionTypeSolver}）→ 依存 JAR ごとの {@code JarTypeSolver}（{@link SafeJarTypeSolver} で包む）の順に入れる。依存 JAR はクラスファイルのバイト列として
 * javassist で読むだけで、クラスローダーには読み込まない（NFR5.3）。マニフェストの Class-Path は辿らない（{@code JarTypeSolver} は辿らない。NFR5.5）。
 *
 * <p>呼び出しの式の解決は {@link JavaParserFacade#get(TypeSolver)} を直接使う。あわせて、組み立てから {@link #close()} までのあいだだけ、構造の解析の構文木（すべての
 * CompilationUnit）に、同じ根の部品を使う {@link JavaSymbolSolver} を SymbolResolver として付ける（{@link Node#SYMBOL_RESOLVER_KEY} の data）。
 * JavaParser の symbol solver の一部（record の暗黙の読み出しと正準コンストラクタ、record の成分のフィールド、{@code RecordDeclarationContext}、
 * ラムダ・メソッド参照を引数にする呼び出しの型の推論、{@code TypeExtractor}、{@code JavaParserTypeAdapter#containerType()} など）は、渡した TypeSolver を使わず、構文木の
 * {@code Node#getSymbolResolver()} を経て解決するため、付けないと {@code IllegalStateException: Symbol resolution not configured} で失敗し、record・ラムダ・
 * 入れ子の型を含む呼び出しが RESOLVER_ERROR になって辺が欠けていた（symbol-resolver-fix FR1.1・FR1.3）。付ける部品は解決の部品の根と同じもの（ソース → JDK →
 * 依存 JAR。どれもクラスを読み込まず、通信もしない）で、読むものは変わらない（NFR3）。{@link #close()} で外すので、構文木を後で使う部品にも、同じ JVM の次の解析にも残らない
 * （FR2.3）。構文木に SymbolResolver を付けてよいのはこの部品だけ（{@code ArchitectureRulesTest}）。使い終わったら {@link #close()} で部品ごとの静的な表も手放す。この部品は
 * 構文解析の専用スレッドの上だけで使う（NFR9.8）。
 */
final class TypeResolution implements AutoCloseable {

    private static final Logger LOG = LoggerFactory.getLogger(TypeResolution.class);

    static {
        // javassist は既定で、クラスファイルを読んだ JAR を共有の表に開いたまま持ち続ける（ClassPool.cacheOpenedJarFile は static で既定は
        // true）。依存 JAR が多いと開いたままのファイルの数が増え、OS の上限（macOS の既定は 256）に触れるため、この部品を初めて作るときに1回だけ
        // false にし、クラスファイルを読むたびに JAR を開いて閉じる（security-design.md 1 の 4）。この設定は処理全体に効くが、ツールの中で javassist
        // を使うのは型の解決だけなので、ほかへの影響はない。JarTypeSolver には閉じる手段がないため、閉じる処理はこの設定に任せる。
        ClassPool.cacheOpenedJarFile = false;
    }

    private final SourceTypeSolver sourceTypes;
    private final CombinedTypeSolver root;
    private final JavaParserFacade facade;
    private final List<Diagnostic> diagnostics;
    private final List<CompilationUnit> attached;

    private TypeResolution(
            SourceTypeSolver sourceTypes,
            CombinedTypeSolver root,
            JavaParserFacade facade,
            List<Diagnostic> diagnostics,
            List<CompilationUnit> attached) {
        this.sourceTypes = sourceTypes;
        this.root = root;
        this.facade = facade;
        this.diagnostics = diagnostics;
        this.attached = attached;
    }

    /**
     * 型の解決の部品を組み立てる。
     *
     * @param structure 構造の解析の結果（ソースの型）
     * @param jars 事前の確かめを通した依存 JAR（{@code --classpath} の並びの順）
     * @param inner 内側の部品を包む関数（本番はそのまま。テストで呼ばれる回数を数えるために差し替える）
     * @return 型の解決の部品
     */
    static TypeResolution create(StructureResult structure, List<Path> jars, UnaryOperator<TypeSolver> inner) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        SourceTypeSolver sourceTypes = SourceTypeSolver.of(structure);
        List<TypeSolver> elements = new ArrayList<>();
        elements.add(inner.apply(sourceTypes));
        elements.add(inner.apply(new ReflectionTypeSolver(new JdkModulePredicate())));
        for (Path jar : jars) {
            Optional<TypeSolver> solver = jarSolver(jar, diagnostics);
            solver.ifPresent(s -> elements.add(inner.apply(new SafeJarTypeSolver(s, jar, diagnostics::add))));
        }
        // 型の名前の解決の結果（失敗を含む）は CombinedTypeSolver の表に貯める（NFR1.3）。ソースに複数ある名前は呼び出し元のモジュールで結果が変わるため貯めない
        CombinedTypeSolver root = new CombinedTypeSolver(
                CombinedTypeSolver.ExceptionHandlers.IGNORE_NONE,
                elements,
                new TypeNameCache(sourceTypes.duplicatedNames()));
        LOG.debug(
                "type resolution: {} type solvers, {} duplicated source type names",
                elements.size(),
                sourceTypes.duplicatedNames().size());
        JavaParserFacade facade = JavaParserFacade.get(root);
        List<CompilationUnit> attached;
        try {
            attached = attach(structure.parsed(), new JavaSymbolSolver(root));
        } catch (RuntimeException e) {
            JavaParserFacade.clearInstances();
            throw e;
        }
        return new TypeResolution(sourceTypes, root, facade, diagnostics, attached);
    }

    /**
     * すべての構文木に SymbolResolver を付ける（FR1.1）。ほかの SymbolResolver がすでに付いている構文木は、前の解析の後始末の漏れなので、内部の誤りとして止める。
     *
     * @param parsed 構文木
     * @param resolver 付ける SymbolResolver
     * @return 付けた構文木（{@link #close()} で外す）
     */
    private static List<CompilationUnit> attach(ParsedSources parsed, SymbolResolver resolver) {
        List<CompilationUnit> units = new ArrayList<>();
        for (String path : parsed.relativePaths()) {
            Optional<CompilationUnit> unit = parsed.compilationUnit(path);
            if (unit.isEmpty()) {
                continue;
            }
            if (unit.get().containsData(Node.SYMBOL_RESOLVER_KEY)) {
                detach(units);
                throw new IllegalStateException("a symbol resolver is already attached: " + path);
            }
            unit.get().setData(Node.SYMBOL_RESOLVER_KEY, resolver);
            units.add(unit.get());
        }
        LOG.debug("symbol resolver attached to {} compilation units", units.size());
        return List.copyOf(units);
    }

    private static void detach(List<CompilationUnit> units) {
        for (CompilationUnit unit : units) {
            unit.removeData(Node.SYMBOL_RESOLVER_KEY);
        }
    }

    private static Optional<TypeSolver> jarSolver(Path jar, List<Diagnostic> diagnostics) {
        try {
            return Optional.of(new JarTypeSolver(jar));
        } catch (IOException | RuntimeException e) {
            diagnostics.add(Diagnostic.warning(
                    DiagnosticKind.CLASSPATH_ENTRY_SKIPPED,
                    null,
                    null,
                    "classpath entry " + DisplayText.quote(jar.toString()) + " cannot be read and was not used: "
                            + e.getClass().getName()));
            return Optional.empty();
        }
    }

    /**
     * ソースの型の部品（呼び出し元のモジュールの知らせと、重なりの印に使う）。
     *
     * @return ソースの型の部品
     */
    SourceTypeSolver sourceTypes() {
        return sourceTypes;
    }

    /**
     * 型の解決の部品の根。
     *
     * @return 根
     */
    TypeSolver root() {
        return root;
    }

    /**
     * 呼び出しの式の解決に使う入口。
     *
     * @return JavaParser の解決の入口
     */
    JavaParserFacade facade() {
        return facade;
    }

    /**
     * 組み立てと解決の途中で記録した警告（CLASSPATH_ENTRY_SKIPPED）。
     *
     * @return 警告の並び（記録した順）
     */
    List<Diagnostic> diagnostics() {
        return List.copyOf(diagnostics);
    }

    @Override
    public void close() {
        try {
            // 構文木に付けた SymbolResolver を外す（後の部品と、同じ JVM の次の解析に残さない。FR1.1・FR2.3）
            detach(attached);
        } finally {
            // 解決の入口ごとの静的な表を手放す（同じ JVM で2回目の解析をしても結果が混ざらない。security-design.md 1 の 5）
            JavaParserFacade.clearInstances();
        }
    }

    /**
     * 型の名前の解決の結果の表。強い参照で持ち（JavaParser の InMemoryCache は WeakHashMap で、消えると同じ名前を解決し直すため）、ソースに複数ある名前は貯めない。
     */
    private static final class TypeNameCache
            implements Cache<String, SymbolReference<ResolvedReferenceTypeDeclaration>> {

        private final Map<String, SymbolReference<ResolvedReferenceTypeDeclaration>> values = new HashMap<>();
        private final Set<String> uncached;

        TypeNameCache(Set<String> uncached) {
            this.uncached = Set.copyOf(uncached);
        }

        @Override
        public void put(String key, SymbolReference<ResolvedReferenceTypeDeclaration> value) {
            if (!uncached.contains(key)) {
                values.put(key, value);
            }
        }

        @Override
        public Optional<SymbolReference<ResolvedReferenceTypeDeclaration>> get(String key) {
            return Optional.ofNullable(values.get(key));
        }

        @Override
        public void remove(String key) {
            values.remove(key);
        }

        @Override
        public void removeAll() {
            values.clear();
        }

        @Override
        public boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override
        public long size() {
            return values.size();
        }

        @Override
        public boolean isEmpty() {
            return values.isEmpty();
        }

        @Override
        public CacheStats stats() {
            return new DefaultCacheStats();
        }
    }
}
