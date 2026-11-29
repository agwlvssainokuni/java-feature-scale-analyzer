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

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * JDK の型の解決（{@code ReflectionTypeSolver}）に渡す述語。実行中の JDK のシステムのモジュールの型だけを通す（NFR5.4、security-design.md 1 の 2）。
 *
 * <p>起動時のモジュールの層（{@link ModuleLayer#boot()}）のうち、名前が {@code java.} か {@code jdk.} で始まるモジュールのパッケージを、クラスを読み込まずに
 * {@link Module#getPackages()} で集める。型の名前は末尾から1つずつ削ってパッケージの候補を作り（{@code java.util.Map.Entry} → {@code java.util.Map} →
 * {@code java.util}）、どれかがそのパッケージなら通す。{@code ReflectionTypeSolver} は入れ子の型でも最初に完全な名前でこの述語を呼び、false なら入れ子を探さないため。ツール自身のクラスパスにある型（無名のモジュールの
 * {@code javax.*}、Spring・Jackson・Guava など）は通らない。モジュールの名前そのもの（{@code tryToSolveTypeInModule} から渡る）は、JDK のモジュールなら通す。
 */
final class JdkModulePredicate implements Predicate<String> {

    private final Set<String> modules = new HashSet<>();
    private final Set<String> packages = new HashSet<>();

    JdkModulePredicate() {
        for (Module module : ModuleLayer.boot().modules()) {
            String name = module.getName();
            if (name.startsWith("java.") || name.startsWith("jdk.")) {
                modules.add(name);
                packages.addAll(module.getPackages());
            }
        }
    }

    @Override
    public boolean test(String name) {
        if (modules.contains(name)) {
            return true;
        }
        String candidate = name;
        int dot = candidate.lastIndexOf('.');
        while (dot > 0) {
            candidate = candidate.substring(0, dot);
            if (packages.contains(candidate)) {
                return true;
            }
            dot = candidate.lastIndexOf('.');
        }
        return false;
    }
}
