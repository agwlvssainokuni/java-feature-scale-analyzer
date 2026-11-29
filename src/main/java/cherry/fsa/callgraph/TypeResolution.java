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
import cherry.fsa.structure.StructureResult;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.cache.Cache;
import com.github.javaparser.resolution.cache.CacheStats;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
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
 * <p>解決は {@link JavaParserFacade#get(TypeSolver)} を直接使い、u2 の構文木に {@code JavaSymbolSolver.inject} はしない。使い終わったら {@link #close()}
 * で部品ごとの静的な表を手放す。この部品は構文解析の専用スレッドの上だけで使う（NFR9.8）。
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

    private TypeResolution(
            SourceTypeSolver sourceTypes,
            CombinedTypeSolver root,
            JavaParserFacade facade,
            List<Diagnostic> diagnostics) {
        this.sourceTypes = sourceTypes;
        this.root = root;
        this.facade = facade;
        this.diagnostics = diagnostics;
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
        return new TypeResolution(sourceTypes, root, JavaParserFacade.get(root), diagnostics);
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
        // 解決の入口ごとの静的な表を手放す（同じ JVM で2回目の解析をしても結果が混ざらない。security-design.md 1 の 5）
        JavaParserFacade.clearInstances();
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
