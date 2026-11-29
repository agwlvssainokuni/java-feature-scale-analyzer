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

import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import java.util.HashMap;
import java.util.Map;

/** 内側の型の解決の部品が、同じ型の名前で呼ばれた回数を数える包み（NFR1.3 のテスト）。 */
final class CountingTypeSolver implements TypeSolver {

    /** 部品と型の名前ごとの回数。 */
    static final class Counts {

        private final Map<String, Integer> counts = new HashMap<>();

        void add(TypeSolver solver, String name) {
            counts.merge(
                    System.identityHashCode(solver) + "|" + solver.getClass().getName() + "|" + name, 1, Integer::sum);
        }

        int maxPerSolverAndName() {
            return counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        }

        int total() {
            return counts.values().stream().mapToInt(Integer::intValue).sum();
        }
    }

    private final TypeSolver inner;
    private final Counts counts;
    private TypeSolver parent;

    CountingTypeSolver(TypeSolver inner, Counts counts) {
        this.inner = inner;
        this.counts = counts;
    }

    @Override
    public TypeSolver getParent() {
        return parent;
    }

    @Override
    public void setParent(TypeSolver parent) {
        this.parent = parent;
        inner.setParent(this);
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveType(String name) {
        counts.add(inner, name);
        return inner.tryToSolveType(name);
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        return inner.tryToSolveTypeInModule(qualifiedModuleName, simpleTypeName);
    }
}
