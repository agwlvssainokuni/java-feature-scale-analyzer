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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSelector;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.linecount.FileLineProfile;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.testing.ByteFixtures;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JavaParserStructureAnalyzerTest {

    private final StructureAnalyzer analyzer = new JavaParserStructureAnalyzer();
    private final LineClassifier classifier = LineClassifier.create();

    @TempDir
    Path temp;

    private final List<SourceFile> files = new ArrayList<>();
    private final Map<String, FileLineProfile> profiles = new HashMap<>();

    private void source(String relativePath, String content) throws IOException {
        bytes(relativePath, content.getBytes(StandardCharsets.UTF_8));
    }

    private void bytes(String relativePath, byte[] content) throws IOException {
        Path file = ByteFixtures.write(temp, relativePath, content);
        SourceFile sourceFile = new SourceFile(relativePath, ".", false, file);
        files.add(sourceFile);
        profiles.put(relativePath, classifier.classify(sourceFile, Files.readAllBytes(file)));
    }

    private StructureResult analyze(Set<MethodSelector> entrypoints) {
        return analyzer.analyze(files, profiles, entrypoints);
    }

    private static MethodUnit method(StructureResult result, String name) {
        return result.methods().stream()
                .filter(m -> m.signature().name().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private static FileMeasurement file(StructureResult result, String path) {
        return result.files().stream()
                .filter(f -> f.relativePath().equals(path))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void methodRangeStartsAtFirstAnnotationLine() throws IOException {
        source("a/A.java", """
                package a;

                public class A {
                    @Deprecated
                    @SuppressWarnings("unused")
                    public int m(int x) {
                        int y = x;
                        y++;
                        return y;
                    }
                }
                """);

        StructureResult result = analyze(Set.of());

        MethodUnit m = method(result, "m");
        assertThat(m.inMethod()).isEqualTo(new LineCounts(7, 0, 0));
        assertThat(m.startLine()).isEqualTo(4);
        assertThat(m.endLine()).isEqualTo(10);
        assertThat(m.annotations()).containsExactly("java.lang.Deprecated", "java.lang.SuppressWarnings");
        FileMeasurement measurement = file(result, "a/A.java");
        assertThat(measurement.sixBucketCounts().outsideMethod()).isEqualTo(new LineCounts(3, 0, 1));
        assertThat(measurement.parseStatus()).isEqualTo(ParseStatus.PARSED);
    }

    @Test
    void javadocAndBlankBeforeMethodBelongToTheMethod() throws IOException {
        source("a/A.java", """
                package a;
                public class A {
                    /**
                     * 説明。
                     */

                    void m() {
                    }
                }
                """);

        StructureResult result = analyze(Set.of());

        assertThat(method(result, "m").inMethod()).isEqualTo(new LineCounts(2, 3, 1));
    }

    @Test
    void commentBeforeFieldIsOutsideAndTrailingCommentIsUnattributed() throws IOException {
        source("a/A.java", """
                package a;
                public class A {
                    // フィールドの説明
                    private int count;
                }
                // ファイルの末尾のコメント

                """);

        StructureResult result = analyze(Set.of());

        FileMeasurement measurement = file(result, "a/A.java");
        assertThat(measurement.sixBucketCounts().outsideMethod()).isEqualTo(new LineCounts(4, 1, 0));
        assertThat(measurement.unattributed()).isEqualTo(new LineCounts(0, 1, 1));
        assertThat(result.methods()).isEmpty();
    }

    @Test
    void lambdaLinesBelongToTheEnclosingMethod() throws IOException {
        source("a/A.java", """
                package a;
                import java.util.List;
                public class A {
                    void m(List<String> items) {
                        items.forEach(item -> {
                            System.out.println(item);
                        });
                    }
                }
                """);

        StructureResult result = analyze(Set.of());

        MethodUnit m = method(result, "m");
        assertThat(m.inMethod()).isEqualTo(new LineCounts(5, 0, 0));
        assertThat(m.signature().parameterTypes()).containsExactly("java.util.List");
    }

    @Test
    void sixBucketsPlusUnattributedEqualFileTotals() throws IOException {
        source("a/A.java", """
                package a;

                /** 型の説明。 */
                public class A {
                    private final B b;

                    // コンストラクタ
                    public A(B b) {
                        this.b = b;
                    }

                    public void run(String... args) {
                        b.go(); // 呼び出し
                    }
                }
                // 末尾
                """);
        source("a/B.java", "package a;\npublic class B {\n    void go() {}\n}\n");

        StructureResult result = analyze(Set.of());

        for (FileMeasurement measurement : result.files()) {
            LineCounts methods = result.methods().stream()
                    .filter(m -> m.relativePath().equals(measurement.relativePath()))
                    .map(MethodUnit::inMethod)
                    .reduce(LineCounts.ZERO, LineCounts::plus);
            assertThat(methods)
                    .as(measurement.relativePath())
                    .isEqualTo(measurement.sixBucketCounts().inMethod());
            assertThat(methods.plus(measurement.sixBucketCounts().outsideMethod())
                            .plus(measurement.unattributed()))
                    .isEqualTo(profiles.get(measurement.relativePath()).totals());
        }
        assertThat(result.methods())
                .extracting(m -> m.signature().text())
                .containsExactly("a.A#<init>(a.B)", "a.A#run(java.lang.String[])", "a.B#go()");
        assertThat(result.types()).extracting(TypeUnit::fqcn).containsExactly("a.A", "a.B");
    }

    @Test
    void methodsMatchingEntrypointSelectorsAreEntryPoints() throws IOException {
        source("a/C.java", """
                package a;
                public class C {
                    public void place(String id) {}
                    public void cancel(String id) {}
                    public void cancel(int id) {}
                    public void other() {}
                }
                """);

        StructureResult result = analyze(
                Set.of(MethodSelector.parse("a.C#place(java.lang.String)"), MethodSelector.parse("a.C#cancel")));

        assertThat(result.methods())
                .filteredOn(m -> m.implicitRole() == ImplicitRole.ENTRY_POINT)
                .extracting(m -> m.signature().text())
                .containsExactly("a.C#cancel(int)", "a.C#cancel(java.lang.String)", "a.C#place(java.lang.String)");
        assertThat(method(result, "other").implicitRole()).isEqualTo(ImplicitRole.NORMAL);
        assertThat(result.parsed().compilationUnit("a/C.java")).isPresent();
    }

    @Test
    void syntaxErrorMakesFileUnparsedWithAllLinesOutside() throws IOException {
        source("a/Broken.java", "package a;\nclass Broken {\n  void m( {\n}\n");
        source("a/Ok.java", "package a;\nclass Ok {\n  void m() {}\n}\n");

        StructureResult result = analyze(Set.of());

        FileMeasurement broken = file(result, "a/Broken.java");
        assertThat(broken.parseStatus()).isEqualTo(ParseStatus.UNPARSED);
        assertThat(broken.parseFailureReason()).isNotBlank();
        assertThat(broken.sixBucketCounts().outsideMethod()).isEqualTo(new LineCounts(4, 0, 0));
        assertThat(broken.sixBucketCounts().inMethod()).isEqualTo(LineCounts.ZERO);
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.PARSE_FAILED);
            assertThat(d.relativePath()).isEqualTo("a/Broken.java");
        });
        assertThat(result.methods())
                .extracting(MethodUnit::signature)
                .containsExactly(new MethodSignature("a.Ok", "m", List.of()));
        assertThat(result.parsed().compilationUnit("a/Broken.java")).isEmpty();
    }

    @Test
    void unreadableFileBecomesUnparsedWithZeroTotalsAndTheReason() throws IOException {
        source("a/Ok.java", "package a;\nclass Ok {\n  void m() {}\n}\n");
        SourceFile gone = new SourceFile("a/Gone.java", ".", false, temp.resolve("a/Gone.java"));
        files.add(gone);
        profiles.put("a/Gone.java", FileLineProfile.unreadable("a/Gone.java", "cannot read file: NoSuchFileException"));

        StructureResult result = analyze(Set.of());

        FileMeasurement measurement = file(result, "a/Gone.java");
        assertThat(measurement.parseStatus()).isEqualTo(ParseStatus.UNPARSED);
        assertThat(measurement.parseFailureReason()).isEqualTo("cannot read file: NoSuchFileException");
        assertThat(measurement.sixBucketCounts().outsideMethod()).isEqualTo(LineCounts.ZERO);
        assertThat(measurement.unattributed()).isEqualTo(LineCounts.ZERO);
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.PARSE_FAILED);
            assertThat(d.relativePath()).isEqualTo("a/Gone.java");
        });
        assertThat(file(result, "a/Ok.java").parseStatus()).isEqualTo(ParseStatus.PARSED);
    }

    @Test
    void tooDeepNestingMakesOnlyThatFileUnparsed() throws IOException {
        // NFR9.3：入れ子が上限（1000 段）を超えるファイルは構文解析せずに UNPARSED、ほかのファイルは変わらない
        bytes("a/Deep.java", ByteFixtures.deepNesting(2_000));
        source("a/Ok.java", "package a;\nclass Ok {\n  void m() {}\n}\n");

        StructureResult result = analyze(Set.of());

        FileMeasurement deep = file(result, "a/Deep.java");
        assertThat(deep.parseStatus()).isEqualTo(ParseStatus.UNPARSED);
        // class の { と、式の 2,000 段の (
        assertThat(deep.parseFailureReason()).startsWith("nesting too deep: 2001 levels");
        assertThat(deep.sixBucketCounts().outsideMethod()).isEqualTo(new LineCounts(4, 0, 0));
        assertThat(result.diagnostics())
                .singleElement()
                .satisfies(d -> assertThat(d.kind()).isEqualTo(DiagnosticKind.PARSE_FAILED));
        assertThat(file(result, "a/Ok.java").parseStatus()).isEqualTo(ParseStatus.PARSED);
        assertThat(result.methods()).extracting(m -> m.signature().text()).containsExactly("a.Ok#m()");
    }

    @Test
    void nestingWithinTheLimitIsParsedNormally() throws IOException {
        bytes("a/Deep.java", ByteFixtures.deepNesting(500));

        StructureResult result = analyze(Set.of());

        assertThat(file(result, "a/Deep.java").parseStatus()).isEqualTo(ParseStatus.PARSED);
        assertThat(result.diagnostics()).isEmpty();
        assertThat(JavaParserStructureAnalyzer.MAX_NESTING_DEPTH).isEqualTo(1000);
    }

    @Test
    void nestedTypesAndGenericsAreErasedAndNamedWithDollar() throws IOException {
        source("a/Outer.java", """
                package a;
                import java.util.Map;
                public class Outer<T extends Number> {
                    static class Inner {}
                    <K> void put(Map<K, T> map, Inner inner, K key, T value) {}
                }
                """);

        StructureResult result = analyze(Set.of());

        assertThat(method(result, "put").signature().text())
                .isEqualTo("a.Outer#put(java.util.Map,a.Outer$Inner,java.lang.Object,java.lang.Number)");
        assertThat(result.types()).extracting(TypeUnit::fqcn).containsExactly("a.Outer", "a.Outer$Inner");
    }
}
