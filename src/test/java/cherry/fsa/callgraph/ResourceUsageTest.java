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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.testing.TestJars;
import com.sun.management.UnixOperatingSystemMXBean;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 開いたファイルの数と、型の解決の回数（Step 11、NFR1.2・NFR1.3、cicd-pipeline.md 2・3）。時間でなく回数で見る（共有ランナーの速さに左右されない）。
 */
class ResourceUsageTest {

    private static final int JARS = 300;

    @TempDir
    Path temp;

    @Test
    void manyJarsDoNotKeepFilesOpen() throws IOException {
        // 300 本の小さな JAR（それぞれクラス1つ）を作り、ソースから全部のクラスのメソッドを呼ぶ
        Map<String, String> sources = new LinkedHashMap<>();
        for (int i = 0; i < JARS; i++) {
            sources.put(
                    "lib" + i + "/C" + i + ".java",
                    "package lib" + i + ";\npublic class C" + i + " { public static int value() { return " + i
                            + "; } }\n");
        }
        Map<String, byte[]> classes = TestJars.compile(temp.resolve("work"), sources);
        List<Path> jars = new ArrayList<>();
        for (int i = 0; i < JARS; i++) {
            String entry = "lib" + i + "/C" + i + ".class";
            jars.add(TestJars.write(temp.resolve("jars/c" + i + ".jar"), Map.of(entry, classes.get(entry)), null));
        }
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < JARS; i++) {
            body.append("        total += lib").append(i).append(".C").append(i).append(".value();\n");
        }
        StructureResult structure = new Sources(temp.resolve("p"))
                .add(
                        "app/All.java",
                        "package app;\npublic class All {\n    int sum() {\n        int total = 0;\n" + body
                                + "        return total;\n    }\n}\n")
                .analyze();
        OperatingSystemMXBean os = ManagementFactory.getOperatingSystemMXBean();
        long before = os instanceof UnixOperatingSystemMXBean unix ? unix.getOpenFileDescriptorCount() : -1;

        CallGraph graph = CallGraphBuilder.create(List.of()).build(structure, new ClasspathSpec(jars));

        // 解決が通ること（すべて外部の呼び出し）は、どの OS でも確かめる
        assertThat(graph.externalCallCount()).isEqualTo(JARS);
        assertThat(graph.unresolved()).isEmpty();
        // 開いたファイルの数は Linux と macOS だけで取れる（Windows ではこの数の確かめだけを飛ばす）
        if (os instanceof UnixOperatingSystemMXBean unix) {
            long after = unix.getOpenFileDescriptorCount();
            assertThat(after - before)
                    .as("open file descriptors before %d, after %d", before, after)
                    .isLessThanOrEqualTo(20);
        }
    }

    @Test
    void resolutionCountsStayWithinTheNumberOfTypesAndDeclarations() throws IOException {
        // 数千行の生成したソース：40 個のクラス × 25 個のメソッド。各メソッドが、ほかのクラスのメソッドと JDK のメソッドを呼ぶ
        int types = 40;
        int methods = 25;
        Sources sources = new Sources(temp.resolve("gen"));
        sources.add("gen/Api.java", "package gen;\npublic interface Api {\n    int call(int n);\n}\n");
        for (int t = 0; t < types; t++) {
            StringBuilder text =
                    new StringBuilder("package gen;\n\nimport java.util.ArrayList;\nimport java.util.List;\n\n");
            text.append("public class T").append(t).append(" implements Api {\n\n");
            text.append("    private final T").append((t + 1) % types).append(" next = null;\n");
            text.append("    private final List<String> names = new ArrayList<>();\n\n");
            text.append("    @Override\n    public int call(int n) {\n        return n;\n    }\n\n");
            for (int m = 0; m < methods; m++) {
                text.append("    public int m").append(m).append("(Api api) {\n");
                text.append("        int value = api.call(").append(m).append(");\n");
                text.append("        names.add(String.valueOf(value));\n");
                text.append("        if (next != null) {\n");
                text.append("            value += next.m")
                        .append((m + 1) % methods)
                        .append("(this);\n");
                text.append("        }\n");
                text.append("        return value + names.size();\n");
                text.append("    }\n\n");
            }
            text.append("}\n");
            sources.add("gen/T" + t + ".java", text.toString());
        }
        StructureResult structure = sources.analyze();
        CountingTypeSolver.Counts counts = new CountingTypeSolver.Counts();
        ResolutionCache cache = new ResolutionCache();
        SymbolSolverCallGraphBuilder builder = new SymbolSolverCallGraphBuilder(
                List.of(), new JarInspector(), inner -> new CountingTypeSolver(inner, counts), () -> cache);

        CallGraph graph = builder.build(structure, ClasspathSpec.empty());

        long declarations =
                structure.methods().stream().map(MethodUnit::signature).count();
        // 呼び出しは 1 メソッドに 2 つ（api.call と next.m）のソースのもの。api.call は 40 個の実装へ広がる
        assertThat(graph.callSites()).hasSizeGreaterThan(types * methods * 2);
        assertThat(graph.unresolved()).isEmpty();
        // NFR1.3：同じ型の名前で内側の部品が呼ばれるのは1回だけ。上書きの一覧・子の型の一覧は、宣言と型の数を超えない
        assertThat(counts.maxPerSolverAndName()).isEqualTo(1);
        assertThat(cache.targetComputations()).isLessThanOrEqualTo((int) declarations);
        assertThat(cache.subtypeComputations())
                .isLessThanOrEqualTo(structure.types().size());
    }
}
