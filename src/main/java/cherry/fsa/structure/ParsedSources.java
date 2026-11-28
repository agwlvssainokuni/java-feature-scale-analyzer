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

import cherry.fsa.core.MethodSignature;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.type.Type;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Supplier;

/**
 * JavaParser の構文木を包む型（C2 の {@code parsed}）。
 *
 * <p>CallGraphBuilder と EntrypointSuggester だけが使う。構文木と、StructureAnalyzer が決めたシグネチャ・型の名前の解決を同じ規則で渡す。
 */
public final class ParsedSources {

    private final Map<String, CompilationUnit> units;
    private final Map<BodyDeclaration<?>, MethodSignature> signatures;
    private final Map<String, TypeDeclaration<?>> typeDeclarations;
    private final TypeNameResolver resolver;

    ParsedSources(
            Map<String, CompilationUnit> units,
            IdentityHashMap<BodyDeclaration<?>, MethodSignature> signatures,
            Map<String, TypeDeclaration<?>> typeDeclarations,
            TypeNameResolver resolver) {
        this.units = Collections.unmodifiableMap(new TreeMap<>(units));
        this.signatures = Collections.unmodifiableMap(new IdentityHashMap<>(signatures));
        this.typeDeclarations = Collections.unmodifiableMap(new TreeMap<>(typeDeclarations));
        this.resolver = resolver;
    }

    /** 何も解析していない空の結果（テストの偽物などに使う）。 */
    public static ParsedSources empty() {
        return new ParsedSources(Map.of(), new IdentityHashMap<>(), Map.of(), new TypeNameResolver(java.util.Set.of()));
    }

    /**
     * 構文木を走査する仕事を、StructureAnalyzer と同じスタック 64 MB の専用のスレッドの上で動かす（NFR9.3、security-design.md 1）。
     *
     * <p>深い構文木を再帰で辿る部品（CallGraphBuilder など）が使う。仕事の中で起きた例外と {@link Error}（{@link StackOverflowError} を含む）は、そのまま呼び出し元へ投げ直す。
     *
     * @param <T> 結果の型
     * @param task 仕事
     * @return 仕事の結果
     */
    public <T> T onParserThread(Supplier<T> task) {
        return ParserThread.call(task);
    }

    /**
     * 解析できたファイルの相対パス（辞書順）。
     *
     * @return 相対パスの並び
     */
    public List<String> relativePaths() {
        return List.copyOf(units.keySet());
    }

    /**
     * ファイルの構文木。
     *
     * @param relativePath 相対パス
     * @return 解析できたファイルなら構文木
     */
    public Optional<CompilationUnit> compilationUnit(String relativePath) {
        return Optional.ofNullable(units.get(relativePath));
    }

    /**
     * 記録したメソッドの宣言（メソッド・コンストラクタ・コンパクトコンストラクタ・アノテーション型の要素）のシグネチャ。
     *
     * @param declaration 宣言（構文木の中の同じもの）
     * @return 記録したメソッドならそのシグネチャ（一意化した後のもの）。メソッドとしない宣言（メソッドの中の無名クラス・ローカルクラスのメソッドなど）は空
     */
    public Optional<MethodSignature> signatureOf(BodyDeclaration<?> declaration) {
        return Optional.ofNullable(signatures.get(declaration));
    }

    /**
     * ソースの中の型の宣言。
     *
     * @param fqcn FQCN（{@code $} 区切り）
     * @return 宣言
     */
    public Optional<TypeDeclaration<?>> typeDeclaration(String fqcn) {
        return Optional.ofNullable(typeDeclarations.get(fqcn));
    }

    /**
     * 型を、StructureAnalyzer と同じ規則で、型引数を消した FQCN にする。
     *
     * @param context 型が書かれた場所の節
     * @param type 型
     * @return FQCN（解決できなければ書かれたままの名前）
     */
    public String resolveType(Node context, Type type) {
        return resolver.resolveType(context, type);
    }

    /**
     * 書かれた型の名前を FQCN にする。
     *
     * @param context 名前が書かれた場所の節
     * @param name 書かれた名前
     * @return ソースか JDK に見つかれば FQCN
     */
    public Optional<String> resolveTypeName(Node context, String name) {
        return resolver.resolveName(context, name);
    }

    /**
     * 節を囲む、いちばん内側の型の FQCN。
     *
     * @param node 節
     * @return FQCN
     */
    public Optional<String> enclosingTypeName(Node node) {
        List<String> names = resolver.enclosingTypeNames(node);
        return names.isEmpty() ? Optional.empty() : Optional.of(names.getFirst());
    }

    /**
     * ソースの中の型かどうか。
     *
     * @param fqcn FQCN
     * @return ソースの中なら true
     */
    public boolean isSourceType(String fqcn) {
        return resolver.isSourceType(fqcn);
    }
}
