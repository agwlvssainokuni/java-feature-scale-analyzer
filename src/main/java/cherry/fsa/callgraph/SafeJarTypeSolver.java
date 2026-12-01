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
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/**
 * 依存 JAR の型の解決の部品（{@code JarTypeSolver}）を包み、中で起きた実行時の例外を「見つからない」に変える（security-design.md 1 の 3、NFR9.6）。
 *
 * <p>壊れたクラスファイルや読めなくなった JAR で内側の部品が例外を投げると、{@code CombinedTypeSolver}（既定の例外の扱いは投げ直す）が後ろの JAR を探さなくなる。この包みが「見つからない」を返すので、後ろの JAR を探し続け、結果は
 * {@code CombinedTypeSolver} の表に貯まる（二度試さない。NFR1.3）。その JAR とクラスの名前は、1回だけ CLASSPATH_ENTRY_SKIPPED の警告にする。{@link Error} は捕まえない。
 */
final class SafeJarTypeSolver implements TypeSolver {

    private final TypeSolver inner;
    private final Path jar;
    private final Consumer<Diagnostic> warnings;
    private final Set<String> reported = new HashSet<>();
    /** 親（setParent で後から入る。入る前は null）。 */
    private @Nullable TypeSolver parent;

    /**
     * 包みを作る。
     *
     * @param inner 内側の部品（{@code JarTypeSolver}）
     * @param jar 依存 JAR の場所（警告の文に使う）
     * @param warnings 警告の受け取り手
     */
    SafeJarTypeSolver(TypeSolver inner, Path jar, Consumer<Diagnostic> warnings) {
        this.inner = Objects.requireNonNull(inner, "inner");
        this.jar = Objects.requireNonNull(jar, "jar");
        this.warnings = Objects.requireNonNull(warnings, "warnings");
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
        // 内側の部品が作る型の宣言は、根（CombinedTypeSolver）で親の型を解決する
        inner.setParent(this);
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveType(String name) {
        try {
            return inner.tryToSolveType(name);
        } catch (RuntimeException e) {
            report(name, e);
            return SymbolReference.unsolved();
        }
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        try {
            return inner.tryToSolveTypeInModule(qualifiedModuleName, simpleTypeName);
        } catch (RuntimeException e) {
            report(qualifiedModuleName + "/" + simpleTypeName, e);
            return SymbolReference.unsolved();
        }
    }

    private void report(String name, RuntimeException e) {
        if (reported.add(name)) {
            // JAR のパスとクラスの名前は利用者の入力から来るので、診断の文に入れる前に加工する（NFR10.7）
            warnings.accept(Diagnostic.warning(
                    DiagnosticKind.CLASSPATH_ENTRY_SKIPPED,
                    null,
                    null,
                    "class " + DisplayText.quote(name) + " in " + DisplayText.quote(jar.toString())
                            + " cannot be read and was treated as not found: "
                            + e.getClass().getName()));
        }
    }
}
