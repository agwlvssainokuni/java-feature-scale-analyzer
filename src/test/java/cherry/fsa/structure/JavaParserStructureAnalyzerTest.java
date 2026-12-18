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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    /** {@code src/test/resources/fixtures/measurement/} のフィクスチャを、同じ相対パスで加える。 */
    private void fixture(String relativePath) throws IOException {
        try (InputStream in =
                JavaParserStructureAnalyzerTest.class.getResourceAsStream("/fixtures/measurement/" + relativePath)) {
            bytes(relativePath, Objects.requireNonNull(in, relativePath).readAllBytes());
        }
    }

    private StructureResult analyze(Set<MethodSelector> entrypoints) {
        return analyzer.analyze(files, profiles, entrypoints);
    }

    private static MethodUnit methodOf(StructureResult result, String text) {
        return result.methods().stream()
                .filter(m -> m.signature().text().equals(text))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no method " + text + " in "
                        + result.methods().stream()
                                .map(m -> m.signature().text())
                                .toList()));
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

    // ---- Step 5：メソッドの範囲・重なり・6区分（BR2.1〜BR2.5、FR2.3） ----

    private static final String P = "fixture.measurement.";

    @Test
    void annotationsDeclarationBodyAndClosingBraceAreSevenMethodCodeLines() throws IOException {
        // FR2.3 の受け入れ基準：アノテーション2行＋宣言1行＋本体3行＋閉じ括弧1行＝7行
        fixture("AnnotatedMethod.java");

        StructureResult result = analyze(Set.of());

        MethodUnit compute = methodOf(result, P + "AnnotatedMethod#compute(int)");
        assertThat(compute.inMethod()).isEqualTo(new LineCounts(7, 0, 0));
        assertThat(compute.startLine()).isEqualTo(19);
        assertThat(compute.endLine()).isEqualTo(25);
        assertThat(compute.kind()).isEqualTo(MethodUnit.Kind.METHOD);
        assertThat(compute.hasBody()).isTrue();
        assertThat(compute.isStatic()).isFalse();
    }

    @Test
    void everyKindOfDeclarationIsOneMethod() throws IOException {
        fixture("MethodKinds.java");

        StructureResult result = analyze(Set.of());

        assertThat(result.methods())
                .extracting(
                        m -> m.signature().text() + " " + m.kind() + " body=" + m.hasBody() + " static=" + m.isStatic())
                .containsExactly(
                        P + "MethodKinds#abstractMethod() METHOD body=false static=false",
                        P + "MethodKinds#nativeMethod() METHOD body=false static=false",
                        P + "MethodKindsAnnotation#order() ANNOTATION_ELEMENT body=false static=false",
                        P + "MethodKindsAnnotation#value() ANNOTATION_ELEMENT body=false static=false",
                        P + "MethodKindsApi#abstractInInterface() METHOD body=false static=false",
                        P + "MethodKindsApi#defaultMethod() METHOD body=true static=false",
                        P + "MethodKindsApi#privateMethod() METHOD body=true static=false",
                        P + "MethodKindsApi#staticMethod() METHOD body=true static=true",
                        P + "MethodKindsOp#apply(int,int) METHOD body=true static=false",
                        P + "MethodKindsOp$PLUS#apply(int,int) METHOD body=true static=false",
                        P
                                + "MethodKindsRecord#<init>(java.lang.String,int) COMPACT_CONSTRUCTOR body=true static=false");
        // コンパクトコンストラクタは 41〜45 行、enum 定数の本体のメソッドは 50〜53 行
        assertThat(methodOf(result, P + "MethodKindsRecord#<init>(java.lang.String,int)")
                        .inMethod())
                .isEqualTo(new LineCounts(5, 0, 0));
        MethodUnit plus = methodOf(result, P + "MethodKindsOp$PLUS#apply(int,int)");
        assertThat(plus.startLine()).isEqualTo(50);
        assertThat(plus.inMethod()).isEqualTo(new LineCounts(4, 0, 0));
        assertThat(plus.declaringType()).isEqualTo(P + "MethodKindsOp$PLUS");
        // 本体のない宣言は ; の行まで。前の空行はその宣言に属する
        assertThat(methodOf(result, P + "MethodKinds#nativeMethod()").inMethod())
                .isEqualTo(new LineCounts(1, 0, 1));
        assertThat(methodOf(result, P + "MethodKindsAnnotation#value()").inMethod())
                .isEqualTo(new LineCounts(1, 0, 0));
        // record の成分の並び（40 行）・enum の定数の並び（49・54・55 行）・型の宣言と閉じ括弧はメソッド外
        // code：package・型の宣言 5・閉じ括弧 5・PLUS { ・}, ・MINUS; ＝ 14。blank：型の宣言の前の空行 5
        assertThat(file(result, "MethodKinds.java").sixBucketCounts().outsideMethod())
                .isEqualTo(new LineCounts(14, 15, 5));
    }

    @Test
    void twoMethodsOnOneLineBelongToTheEarlierOne() throws IOException {
        // BR2.3：行は先に始まるメソッド。後のメソッドは startLine ≦ endLine のまま inMethod が 0
        fixture("TwoMethodsOneLine.java");

        StructureResult result = analyze(Set.of());

        MethodUnit first = methodOf(result, P + "TwoMethodsOneLine#first()");
        MethodUnit second = methodOf(result, P + "TwoMethodsOneLine#second()");
        assertThat(first.inMethod()).isEqualTo(new LineCounts(1, 0, 0));
        assertThat(second.inMethod()).isEqualTo(LineCounts.ZERO);
        assertThat(List.of(first.startLine(), first.endLine(), second.startLine(), second.endLine()))
                .containsOnly(19);
    }

    @Test
    void lambdasAnonymousAndLocalClassesInsideAMethodBelongToIt() throws IOException {
        fixture("LambdaAnonymousLocal.java");

        StructureResult result = analyze(Set.of());

        assertThat(result.methods()).singleElement().satisfies(m -> {
            assertThat(m.signature().text()).isEqualTo(P + "LambdaAnonymousLocal#run(java.util.List)");
            assertThat(m.startLine()).isEqualTo(21);
            assertThat(m.endLine()).isEqualTo(38);
            assertThat(m.inMethod()).isEqualTo(new LineCounts(18, 0, 0));
        });
    }

    @Test
    void localEnumIsParsedAndItsLinesBelongToTheEnclosingMethod() throws IOException {
        // ローカルの enum（メソッドの中で宣言した enum）も、ローカルのクラス・record と同じく、型としてもメソッドとしても記録せず、囲むメソッドの行とする
        source("a/A.java", """
                package a;
                public class A {
                    void m() {
                        enum Color {
                            RED(1) {
                                int weight() { return 2; }
                            },
                            GREEN(3);
                            private final int code;
                            Color(int code) { this.code = code; }
                            int weight() { return code; }
                        }
                        System.out.println(Color.RED.weight());
                    }
                }
                """);

        StructureResult result = analyze(Set.of());

        FileMeasurement measurement = file(result, "a/A.java");
        assertThat(measurement.parseStatus()).isEqualTo(ParseStatus.PARSED);
        assertThat(measurement.parseFailureReason()).isNull();
        assertThat(result.types()).extracting(TypeUnit::fqcn).containsExactly("a.A");
        assertThat(result.methods()).singleElement().satisfies(m -> {
            assertThat(m.signature().text()).isEqualTo("a.A#m()");
            assertThat(m.startLine()).isEqualTo(3);
            assertThat(m.endLine()).isEqualTo(14);
            assertThat(m.inMethod()).isEqualTo(new LineCounts(12, 0, 0));
        });
    }

    @Test
    void anonymousClassInFieldInitializerAndInitializerBlockAreOutside() throws IOException {
        fixture("FieldInitializerAnonymous.java");

        StructureResult result = analyze(Set.of());

        assertThat(result.methods()).isEmpty();
        FileMeasurement measurement = file(result, "FieldInitializerAnonymous.java");
        assertThat(measurement.sixBucketCounts().outsideMethod()).isEqualTo(new LineCounts(13, 15, 2));
        assertThat(measurement.sixBucketCounts().inMethod()).isEqualTo(LineCounts.ZERO);
    }

    @Test
    void methodsOfMemberClassesAreSeparateMethods() throws IOException {
        fixture("MemberClass.java");

        StructureResult result = analyze(Set.of());

        assertThat(result.methods())
                .extracting(m -> m.signature().text())
                .containsExactly(P + "MemberClass$Inner#<init>(int)", P + "MemberClass$Nested#value()");
        assertThat(methodOf(result, P + "MemberClass$Nested#value()").inMethod())
                .isEqualTo(new LineCounts(3, 0, 0));
    }

    @Test
    void sixBucketsPlusUnattributedEqualTotalsForEveryFixture() throws IOException {
        for (String name : List.of(
                "AnnotatedMethod.java",
                "Attribution.java",
                "CharLiteral.java",
                "CommentMarkersInString.java",
                "CustomStereotype.java",
                "FieldInitializerAnonymous.java",
                "LambdaAnonymousLocal.java",
                "MemberClass.java",
                "MethodKinds.java",
                "Roles.java",
                "SyntaxError.java",
                "TextBlock.java",
                "TwoMethodsOneLine.java",
                "TypeNames.java")) {
            fixture(name);
        }

        StructureResult result = analyze(Set.of());

        assertThat(result.files()).hasSize(14);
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
                    .as(measurement.relativePath())
                    .isEqualTo(profiles.get(measurement.relativePath()).totals());
            assertThat(measurement.parseStatus())
                    .as(measurement.relativePath())
                    .isEqualTo(
                            measurement.relativePath().equals("SyntaxError.java")
                                    ? ParseStatus.UNPARSED
                                    : ParseStatus.PARSED);
        }
    }

    // ---- Step 6：コメント・空行の帰属（BR3.1〜BR3.3、FR2.4） ----

    @Test
    void attributionFollowsTheAcceptanceCriteria() throws IOException {
        // FR2.4 の受け入れ基準：
        // 1. メソッド A の後の空行2・Javadoc 3・アノテーション1・メソッド B → 空行と Javadoc は B
        // 2. 最後の閉じ括弧の後の空行とコメント → 未帰属
        // 3. フィールドの前のコメント → メソッド外
        fixture("Attribution.java");

        StructureResult result = analyze(Set.of());

        assertThat(methodOf(result, P + "Attribution#a()").inMethod()).isEqualTo(new LineCounts(3, 0, 0));
        MethodUnit b = methodOf(result, P + "Attribution#b()");
        assertThat(b.inMethod()).isEqualTo(new LineCounts(4, 3, 2));
        assertThat(b.startLine()).isEqualTo(27);
        FileMeasurement measurement = file(result, "Attribution.java");
        // ライセンスヘッダーのコメント 15 行は、直後の package の行の持ち主（メソッド外）
        assertThat(measurement.sixBucketCounts().outsideMethod()).isEqualTo(new LineCounts(4, 16, 2));
        assertThat(measurement.unattributed()).isEqualTo(new LineCounts(0, 1, 1));
    }

    @Test
    void commentsAndBlanksInsideTheRangeBelongToTheMethod() throws IOException {
        // BR3.3：範囲の中の行は、分類にかかわらずそのメソッド
        source("a/A.java", """
                package a;
                class A {
                    void m() {
                        // 中のコメント

                        int x = 1; /* 後ろのコメント */
                    }
                }
                """);

        StructureResult result = analyze(Set.of());

        assertThat(methodOf(result, "a.A#m()").inMethod()).isEqualTo(new LineCounts(3, 1, 1));
    }

    @Test
    void methodWithoutOwnedLinesReceivesNoComments() throws IOException {
        // BR2.3・BR3.1：持ち主の行がないメソッドには、コメント・空行は帰属しない（同じ行の先のメソッドに属する）
        source("a/A.java", """
                package a;
                class A {
                    // 2つのメソッドの説明

                    void first() { } void second() { }
                }
                """);

        StructureResult result = analyze(Set.of());

        assertThat(methodOf(result, "a.A#first()").inMethod()).isEqualTo(new LineCounts(1, 1, 1));
        assertThat(methodOf(result, "a.A#second()").inMethod()).isEqualTo(LineCounts.ZERO);
    }

    @Test
    void fileWithOnlyCommentsIsAllUnattributed() throws IOException {
        source("a/package-info.java", "// パッケージの説明\n\n/* 終わり */\n");

        StructureResult result = analyze(Set.of());

        FileMeasurement measurement = file(result, "a/package-info.java");
        assertThat(measurement.unattributed()).isEqualTo(new LineCounts(0, 2, 1));
        assertThat(measurement.sixBucketCounts().outsideMethod()).isEqualTo(LineCounts.ZERO);
    }

    // ---- Step 7：シグネチャ・型の名前の解決・型の情報・一意化（BR6.1〜BR6.5、FR1.7） ----

    @Test
    void signaturesUseTheCanonicalForm() throws IOException {
        // 限定名・完全修飾名・基本型・可変長・総称型・型変数・入れ子の型
        fixture("TypeNames.java");

        StructureResult result = analyze(Set.of());

        assertThat(result.methods())
                .extracting(m -> m.signature().text())
                .containsExactly(
                        P + "TypeNames#fullyQualified(java.util.Set,java.io.File)",
                        P + "TypeNames#generics(java.util.List,java.lang.Comparable,java.lang.Object[]," + P
                                + "TypeNames$Inner,java.lang.String[])",
                        P + "TypeNames#primitives(int,long[],char,boolean[])",
                        P + "TypeNames#qualified(java.util.Map$Entry)");
    }

    @Test
    void namesResolveInTheBr62Order() throws IOException {
        source("b/Thing.java", "package b;\npublic class Thing {}\n");
        source("a/One.java", """
                package a;
                import org.example.*;
                import java.util.Map.Entry;
                class One {
                    void m(Widget w, String s, Entry e, lower x) {}
                }
                """);
        source("a/Two.java", """
                package a;
                import org.example.*;
                import b.*;
                class Two {
                    void m(Widget w, Thing t) {}
                }
                """);

        StructureResult result = analyze(Set.of());

        // (7) オンデマンドの import が1つだけならそのパッケージ。(5) java.lang は (7) より先。小文字の名前には (7) を当てはめない
        assertThat(methodOf(result, "a.One#m(org.example.Widget,java.lang.String,java.util.Map$Entry,lower)"))
                .isNotNull();
        // (6) オンデマンドの import のうちソースにある型。2つ以上のオンデマンドで決まらなければ書かれたまま
        assertThat(methodOf(result, "a.Two#m(Widget,b.Thing)")).isNotNull();
    }

    @Test
    void enumConstantBodyIsATypeNamedAfterTheConstant() throws IOException {
        fixture("MethodKinds.java");

        StructureResult result = analyze(Set.of());

        assertThat(result.types())
                .filteredOn(t -> t.fqcn().equals(P + "MethodKindsOp$PLUS"))
                .singleElement()
                .satisfies(t -> {
                    assertThat(t.kind()).isEqualTo(TypeUnit.Kind.ENUM_CONSTANT_BODY);
                    assertThat(t.enclosingType()).isEqualTo(P + "MethodKindsOp");
                    assertThat(t.supertypes()).containsExactly(P + "MethodKindsOp");
                    assertThat(t.relativePath()).isEqualTo("MethodKinds.java");
                });
        assertThat(result.types())
                .extracting(t -> t.fqcn() + " " + t.kind() + " " + t.isInterface())
                .containsExactly(
                        P + "MethodKinds CLASS false",
                        P + "MethodKindsAnnotation ANNOTATION true",
                        P + "MethodKindsApi INTERFACE true",
                        P + "MethodKindsOp ENUM false",
                        P + "MethodKindsOp$PLUS ENUM_CONSTANT_BODY false",
                        P + "MethodKindsRecord RECORD false");
    }

    @Test
    void typeInformationHasAnnotationsSupertypesKindAndEnclosingType() throws IOException {
        source("a/Outer.java", """
                package a;
                import java.io.Serializable;
                import java.util.function.Supplier;
                @Deprecated
                public class Outer<T> extends Base implements Serializable, Supplier<T> {
                    interface Api {}
                    enum Color implements Api { RED }
                    record Point(int x) implements Api {}
                    @interface Mark {}
                    public T get() { return null; }
                    void local() {
                        class Local {}
                        Runnable r = new Runnable() { public void run() {} };
                    }
                }
                class Base {}
                """);

        StructureResult result = analyze(Set.of());

        // ローカルクラスと無名クラスは型として記録しない
        assertThat(result.types())
                .extracting(TypeUnit::fqcn)
                .containsExactly("a.Base", "a.Outer", "a.Outer$Api", "a.Outer$Color", "a.Outer$Mark", "a.Outer$Point");
        TypeUnit outer = result.types().get(1);
        assertThat(outer.annotations()).containsExactly("java.lang.Deprecated");
        assertThat(outer.supertypes()).containsExactly("a.Base", "java.io.Serializable", "java.util.function.Supplier");
        assertThat(outer.enclosingType()).isNull();
        assertThat(outer.isSpringComponent()).isFalse();
        assertThat(result.types().get(3).supertypes()).containsExactly("a.Outer$Api");
        assertThat(result.types().get(3).enclosingType()).isEqualTo("a.Outer");
        assertThat(result.types().get(4).isInterface()).isTrue();
        assertThat(result.types().get(5).kind()).isEqualTo(TypeUnit.Kind.RECORD);
    }

    @Test
    void sameFqcnInTwoFilesIsDistinguishedWithADiagnostic() throws IOException {
        // BR6.5：relativePath・startLine の順で最初のものはそのまま、後のものに @<relativePath>:<startLine> を付ける
        fixture("duplicate1/SameName.java");
        fixture("duplicate2/SameName.java");

        StructureResult result = analyze(Set.of(MethodSelector.parse("fixture.measurement.dup.SameName#run")));

        String later = "fixture.measurement.dup.SameName@duplicate2/SameName.java:18";
        assertThat(result.types())
                .extracting(TypeUnit::fqcn)
                .containsExactly("fixture.measurement.dup.SameName", later);
        assertThat(result.methods())
                .extracting(m -> m.signature().text() + " " + m.implicitRole())
                .containsExactly(
                        "fixture.measurement.dup.SameName#run() ENTRY_POINT",
                        later + "#run() NORMAL",
                        later + "#stop() NORMAL");
        assertThat(methodOf(result, later + "#run()").declaringType()).isEqualTo(later);
        assertThat(methodOf(result, later + "#run()").relativePath()).isEqualTo("duplicate2/SameName.java");
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.DUPLICATE_SIGNATURE);
            assertThat(d.relativePath()).isEqualTo("duplicate2/SameName.java");
            assertThat(d.line()).isEqualTo(18);
        });
        assertThat(result.parsed().typeDeclaration(later)).isPresent();
    }

    @Test
    void sameSignatureInOneTypeIsDistinguishedWithADiagnostic() throws IOException {
        // 型引数を消すと同じになる2つのメソッド（コンパイルはできないが構文は正しい）
        source("my dir/A.java", """
                package a;
                import java.util.List;
                class A {
                    void m(List<String> a) {}
                    void m(List<Integer> b) {}
                }
                """);

        StructureResult result = analyze(Set.of(MethodSelector.parse("a.A#m")));

        // パスの空白は %20 にする（シグネチャは空白を持てない）
        assertThat(result.methods())
                .extracting(m -> m.signature().text() + " " + m.implicitRole())
                .containsExactly("a.A#m(java.util.List) ENTRY_POINT", "a.A@my%20dir/A.java:5#m(java.util.List) NORMAL");
        assertThat(result.diagnostics())
                .singleElement()
                .satisfies(d -> assertThat(d.kind()).isEqualTo(DiagnosticKind.DUPLICATE_SIGNATURE));
    }

    // ---- Step 8：implicitRole（BR4.1〜BR4.4・BR6.3、FR2.5） ----

    @Test
    void implicitRolesFollowTheAcceptanceCriteria() throws IOException {
        // FR2.5 の受け入れ基準：単純な getter・ログを含む getter・@Service の引数つきコンストラクタ・起点に指定した getter
        fixture("Roles.java");

        StructureResult result = analyze(Set.of(MethodSelector.parse(P + "RolesService#getEntry()")));

        assertThat(result.methods())
                .extracting(m -> m.signature().text() + " " + m.implicitRole())
                .containsExactly(
                        P + "RolesPlain#<init>(int) INJECT_CONSTRUCTOR",
                        P + "RolesPlain#<init>(java.lang.String) NORMAL",
                        P + "RolesPlain#getSize() GETTER_SETTER",
                        P + "RolesPlain#setSize(int) GETTER_SETTER",
                        P + "RolesService#<init>(java.lang.String) INJECT_CONSTRUCTOR",
                        P + "RolesService#getDefaultName() NORMAL",
                        P + "RolesService#getEntry() ENTRY_POINT",
                        P + "RolesService#getName() GETTER_SETTER",
                        P + "RolesService#getNameWithLog() NORMAL",
                        P + "RolesService#isActive() GETTER_SETTER",
                        P + "RolesService#isLabel() NORMAL",
                        P + "RolesService#setActive(boolean) NORMAL",
                        P + "RolesService#setLabel(java.lang.String) GETTER_SETTER");
        assertThat(result.types())
                .extracting(t -> t.fqcn() + " " + t.isSpringComponent())
                .containsExactly(P + "RolesPlain false", P + "RolesService true");
        assertThat(methodOf(result, P + "RolesPlain#<init>(int)").annotations())
                .containsExactly("org.springframework.beans.factory.annotation.Autowired");
    }

    @Test
    void customStereotypesMarkComponentsTransitively() throws IOException {
        // BR6.3：ソースの中のアノテーション型に印が付いていれば、それも印（推移的に）
        fixture("CustomStereotype.java");

        StructureResult result = analyze(Set.of());

        assertThat(result.types())
                .extracting(t -> t.fqcn() + " " + t.isSpringComponent())
                .containsExactly(
                        P + "ApplicationUseCase true",
                        P + "CancelOrderUseCase true",
                        P + "NotAComponent false",
                        P + "PlaceOrderUseCase true",
                        P + "UseCase true");
        assertThat(result.methods())
                .extracting(m -> m.signature().text() + " " + m.implicitRole())
                .containsExactly(
                        P + "CancelOrderUseCase#<init>(java.lang.String) INJECT_CONSTRUCTOR",
                        P + "NotAComponent#<init>(java.lang.String) NORMAL",
                        P + "PlaceOrderUseCase#<init>(java.lang.String) INJECT_CONSTRUCTOR");
    }

    @Test
    void recordComponentsCountAsParametersAndNoArgConstructorsAreNormal() throws IOException {
        source("a/Config.java", """
                package a;
                import org.springframework.context.annotation.Configuration;
                import org.springframework.stereotype.*;
                @Configuration
                record Config(String name) {
                    Config {
                    }
                }
                @Repository
                class Store {
                    Store() {
                    }
                    String getName() {
                        return Config.class.getName();
                    }
                }
                """);

        StructureResult result = analyze(Set.of());

        // @Repository は オンデマンドの import 1つ（BR6.2 の (7)）で org.springframework.stereotype.Repository に決まる
        assertThat(result.methods())
                .extracting(m -> m.signature().text() + " " + m.implicitRole())
                .containsExactly(
                        "a.Config#<init>(java.lang.String) INJECT_CONSTRUCTOR",
                        "a.Store#<init>() NORMAL",
                        "a.Store#getName() NORMAL");
    }

    @Test
    void entryPointWinsOverOtherRoles() throws IOException {
        // BR4.1：ENTRY_POINT ＞ INJECT_CONSTRUCTOR ＞ GETTER_SETTER
        fixture("Roles.java");

        StructureResult result = analyze(Set.of(
                MethodSelector.parse(P + "RolesService#<init>"), MethodSelector.parse(P + "RolesService#getName")));

        assertThat(methodOf(result, P + "RolesService#<init>(java.lang.String)").implicitRole())
                .isEqualTo(ImplicitRole.ENTRY_POINT);
        assertThat(methodOf(result, P + "RolesService#getName()").implicitRole())
                .isEqualTo(ImplicitRole.ENTRY_POINT);
    }
}
