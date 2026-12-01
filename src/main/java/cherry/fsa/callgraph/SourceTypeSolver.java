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

import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.PackageDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 構造の解析が作った構文木から型を引く型の解決の部品（security-design.md 1 の 1、BR1.1・BR1.3）。
 *
 * <p>JavaParser の {@code JavaParserTypeSolver} はディレクトリのソースを読み直すため使わない（構文木を作り直さない。NFR1.3）。名前は JavaParser の形（入れ子の型も {@code .}
 * 区切り）で受け取る。同じ FQCN の型がソースに複数あるときは、{@link #beginExpression(String)} で知らせた呼び出し元のモジュールのものを選び、そのモジュールにもなければ、またはそのモジュールにも複数あれば「見つからない」を返して
 * {@link #ambiguousHit()} を立てる（呼び出し元が AMBIGUOUS にする）。この部品は構文解析の専用スレッドの上だけで使う。
 */
final class SourceTypeSolver implements TypeSolver {

    /** ソースのモジュールの根を見分ける形（{@code src/<ソースセット>/java} で終わるディレクトリ）。 */
    private static final Pattern SOURCE_SET_ROOT = Pattern.compile("(^|/)src/[^/]+/java$");

    /**
     * ソースの型。
     *
     * @param fqcn 構造の解析の FQCN（入れ子は {@code $}、重なったものは {@code @<path>:<line>} つき）
     * @param declaration 型の宣言
     * @param module 型を宣言したファイルのモジュール（{@link #moduleOf} で決めたもの）
     */
    record SourceType(String fqcn, TypeDeclaration<?> declaration, String module) {
        SourceType {
            Objects.requireNonNull(fqcn, "fqcn");
            Objects.requireNonNull(declaration, "declaration");
            Objects.requireNonNull(module, "module");
        }
    }

    private final Map<String, List<SourceType>> byName;
    private final IdentityHashMap<TypeDeclaration<?>, ResolvedReferenceTypeDeclaration> resolved =
            new IdentityHashMap<>();
    /** 親（setParent で後から入る。入る前は null）。 */
    private @Nullable TypeSolver parent;

    private String callerModule = "";
    private boolean ambiguousHit;

    private SourceTypeSolver(Map<String, List<SourceType>> byName) {
        this.byName = byName;
    }

    /**
     * 構造の解析の結果から作る。
     *
     * @param structure 構造の解析の結果
     * @return 型の解決の部品
     */
    static SourceTypeSolver of(StructureResult structure) {
        ParsedSources parsed = structure.parsed();
        Map<String, List<SourceType>> byName = new TreeMap<>();
        for (TypeUnit unit : structure.types()) {
            if (unit.kind() == TypeUnit.Kind.ENUM_CONSTANT_BODY) {
                continue; // enum 定数の本体は型の名前で引かれない
            }
            Optional<TypeDeclaration<?>> declaration = parsed.typeDeclaration(unit.fqcn());
            if (declaration.isEmpty()) {
                continue;
            }
            String packageName = declaration
                    .get()
                    .findCompilationUnit()
                    .flatMap(CompilationUnit::getPackageDeclaration)
                    .map(PackageDeclaration::getNameAsString)
                    .orElse("");
            byName.computeIfAbsent(dottedName(unit.fqcn()), k -> new ArrayList<>())
                    .add(new SourceType(unit.fqcn(), declaration.get(), moduleOf(unit.relativePath(), packageName)));
        }
        return new SourceTypeSolver(byName);
    }

    /**
     * 構造の解析の FQCN を JavaParser の形にする（区別の印 {@code @...} を除き、{@code $} を {@code .} にする）。
     *
     * @param fqcn 構造の解析の FQCN
     * @return JavaParser の形の名前
     */
    static String dottedName(String fqcn) {
        int at = fqcn.indexOf('@');
        String base = at < 0 ? fqcn : fqcn.substring(0, at);
        return base.replace('$', '.');
    }

    /**
     * ファイルのモジュールを、ファイルのパスとパッケージから決める（BR1.3）。
     *
     * <p>構造の解析の結果はモジュールを持たないため、パッケージのディレクトリを除いたソースの根から、末尾の {@code src/<ソースセット>/java} を除いたものをモジュールとする（例：{@code
     * web/api/src/main/java/com/example/A.java} は {@code web/api}）。ソースの根が対象ルートなら {@code .}。
     *
     * @param relativePath ファイルの相対パス（{@code /} 区切り）
     * @param packageName パッケージ（なければ空）
     * @return モジュール
     */
    static String moduleOf(String relativePath, String packageName) {
        int slash = relativePath.lastIndexOf('/');
        String directory = slash < 0 ? "" : relativePath.substring(0, slash);
        String packagePath = packageName.replace('.', '/');
        String root = directory;
        if (!packagePath.isEmpty() && (directory.equals(packagePath) || directory.endsWith("/" + packagePath))) {
            root = directory.substring(0, directory.length() - packagePath.length());
            if (root.endsWith("/")) {
                root = root.substring(0, root.length() - 1);
            }
        }
        root = SOURCE_SET_ROOT.matcher(root).replaceFirst("");
        return root.isEmpty() ? "." : root;
    }

    /**
     * 1つの呼び出しの式の解決を始める（呼び出し元のモジュールを知らせ、重なりの印を消す）。
     *
     * @param module 呼び出し元のファイルのモジュール
     */
    void beginExpression(String module) {
        this.callerModule = Objects.requireNonNull(module, "module");
        this.ambiguousHit = false;
    }

    /**
     * 直前の {@link #beginExpression(String)} の後で、同じ FQCN の型が決められなかったか。
     *
     * @return 決められなかった名前があれば true
     */
    boolean ambiguousHit() {
        return ambiguousHit;
    }

    /**
     * ソースに複数ある型の名前（JavaParser の形）。呼び出し元のモジュールで結果が変わるため、型の名前の結果の表に貯めない。
     *
     * @return 名前の集合
     */
    Set<String> duplicatedNames() {
        Set<String> names = new TreeSet<>();
        byName.forEach((name, types) -> {
            if (types.size() > 1) {
                names.add(name);
            }
        });
        return names;
    }

    @Override
    public @Nullable TypeSolver getParent() {
        return parent;
    }

    @Override
    public void setParent(TypeSolver parent) {
        Objects.requireNonNull(parent, "parent");
        if (this.parent != null) {
            throw new IllegalStateException("This TypeSolver already has a parent.");
        }
        if (parent == this) {
            throw new IllegalStateException("The parent of this TypeSolver cannot be itself.");
        }
        this.parent = parent;
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveType(String name) {
        List<SourceType> candidates = byName.get(name);
        if (candidates == null) {
            return SymbolReference.unsolved();
        }
        SourceType chosen = null;
        if (candidates.size() == 1) {
            chosen = candidates.getFirst();
        } else {
            // BR1.3：同じ FQCN は、呼び出し元と同じモジュールのものを選ぶ
            List<SourceType> sameModule = candidates.stream()
                    .filter(c -> c.module().equals(callerModule))
                    .toList();
            if (sameModule.size() == 1) {
                chosen = sameModule.getFirst();
            }
        }
        if (chosen == null) {
            ambiguousHit = true;
            return SymbolReference.unsolved();
        }
        TypeDeclaration<?> declaration = chosen.declaration();
        ResolvedReferenceTypeDeclaration type = resolved.get(declaration);
        if (type == null) {
            type = JavaParserFacade.get(getRoot()).getTypeDeclaration(declaration);
            resolved.put(declaration, type);
        }
        return SymbolReference.solved(type);
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        // 解析対象のソースの module-info は使わない（モジュールの境界は呼び出しの解決に関わらない）
        return SymbolReference.unsolved();
    }
}
