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
package cherry.fsa.cloc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

import cherry.fsa.core.LineCounts;
import cherry.fsa.linecount.LineClassifier;
import cherry.fsa.scan.SourceFile;
import cherry.fsa.testing.ByteFixtures;
import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * cloc との比較（BR7.1・BR7.2、NFR2.1〜NFR2.3、functional-spec.md WF3）。
 *
 * <p>境界の場合のフィクスチャ（{@code fixtures/measurement/} のファイルと、{@link ByteFixtures#clocCases()} のバイト列）を LineClassifier
 * で数え、保存した cloc の結果（{@code cloc/expected.csv}）と比べる。違いは既知の違いの一覧（{@code cloc/known-differences.csv}）にあれば通す。
 *
 * <p>cloc がパスにあれば実物とも比べる。環境変数 {@code FSA_REQUIRE_CLOC=true} のときは、cloc が見つからない・実行できない・版が保存した結果と違えば失敗にする（CI の
 * Linux のジョブ）。{@code FSA_CLOC_LIVE=false} のときは実物との比較を飛ばす（別の版の cloc が入っている macOS・Windows のジョブ）。
 */
class ClocComparisonTest {

    private static final String FIXTURE_ROOT = "fixtures/measurement";
    private static final String VERSION_KEY = "cloc-version";
    private static final List<String> EXPECTED_HEADER = List.of("path", "code", "comment", "blank");
    private static final List<String> KNOWN_HEADER = List.of("path", "bucket", "reason");

    /** 区分（KnownClocDifference の bucket）。 */
    enum Bucket {
        CODE,
        COMMENT,
        BLANK;

        long of(LineCounts counts) {
            return switch (this) {
                case CODE -> counts.code();
                case COMMENT -> counts.comment();
                case BLANK -> counts.blank();
            };
        }
    }

    /** 既知の違いの1行（KnownClocDifference）。 */
    record KnownDifference(String relativePath, Bucket bucket, String reason) {}

    private static String expectedVersion;
    private static Map<String, LineCounts> expected;
    private static List<KnownDifference> known;
    private static Map<String, byte[]> fixtures;

    @BeforeAll
    static void load() throws IOException, URISyntaxException {
        List<String> lines = resourceLines("/cloc/expected.csv");
        List<String> first = cells(lines.get(0));
        assertThat(first).hasSize(2).first().isEqualTo(VERSION_KEY);
        expectedVersion = first.get(1);
        assertThat(cells(lines.get(1))).isEqualTo(EXPECTED_HEADER);
        expected = new TreeMap<>();
        for (String line : lines.subList(2, lines.size())) {
            List<String> c = cells(line);
            assertThat(c).as(line).hasSize(4);
            LineCounts counts =
                    new LineCounts(Long.parseLong(c.get(1)), Long.parseLong(c.get(2)), Long.parseLong(c.get(3)));
            assertThat(expected.put(c.get(0), counts))
                    .as("duplicate row " + c.get(0))
                    .isNull();
        }

        List<String> knownLines = resourceLines("/cloc/known-differences.csv");
        assertThat(cells(knownLines.get(0))).isEqualTo(KNOWN_HEADER);
        known = new ArrayList<>();
        for (String line : knownLines.subList(1, knownLines.size())) {
            // 理由（最後の列）はカンマを含んでよい
            List<String> c = List.of(line.split(",", 3));
            assertThat(c).as(line).hasSizeBetween(2, 3);
            known.add(new KnownDifference(
                    c.get(0), Bucket.valueOf(c.get(1).toUpperCase(Locale.ROOT)), c.size() == 3 ? c.get(2) : ""));
        }

        fixtures = new TreeMap<>();
        Path root = Path.of(Objects.requireNonNull(ClocComparisonTest.class.getResource("/" + FIXTURE_ROOT))
                .toURI());
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path file : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                String relative =
                        FIXTURE_ROOT + "/" + root.relativize(file).toString().replace('\\', '/');
                fixtures.put(relative, Files.readAllBytes(file));
            }
        }
        fixtures.putAll(ByteFixtures.clocCases());
    }

    @Test
    void everyFixtureHasASavedClocResult() {
        assertThat(expected.keySet()).containsExactlyInAnyOrderElementsOf(fixtures.keySet());
        assertThat(expectedVersion).isNotBlank();
    }

    @Test
    void savedClocResultsMatchExceptKnownDifferences() {
        assertThat(differences(expected)).as("cloc の保存した結果と違い、既知の違いの一覧にないもの").isEmpty();
    }

    @Test
    void knownDifferencesAreWellFormedAndStillNeeded() {
        Map<String, LineCounts> ours = ours();
        for (KnownDifference difference : known) {
            assertThat(difference.reason()).as("理由がない: " + difference).isNotBlank();
            assertThat(expected).as("保存した結果にないファイル: " + difference).containsKey(difference.relativePath());
            LineCounts saved = expected.get(difference.relativePath());
            LineCounts mine = ours.get(difference.relativePath());
            assertThat(difference.bucket().of(mine))
                    .as("実際には違いがない（不要になった）行: " + difference)
                    .isNotEqualTo(difference.bucket().of(saved));
        }
    }

    @Test
    void liveClocMatchesExceptKnownDifferences(@TempDir Path temp) throws IOException, InterruptedException {
        boolean require = "true".equalsIgnoreCase(System.getenv("FSA_REQUIRE_CLOC"));
        if ("false".equalsIgnoreCase(System.getenv("FSA_CLOC_LIVE")) && !require) {
            Assumptions.abort("FSA_CLOC_LIVE=false のため、実物の cloc との比較を飛ばす");
        }
        Optional<String> version = clocVersion();
        if (version.isEmpty()) {
            if (require) {
                fail("FSA_REQUIRE_CLOC=true なのに cloc が見つからないか実行できない");
            }
            Assumptions.abort("cloc がパスにないため、実物の cloc との比較を飛ばす");
        }
        requireSameVersion(require, version.get(), expectedVersion);

        for (Map.Entry<String, byte[]> fixture : fixtures.entrySet()) {
            ByteFixtures.write(temp, fixture.getKey(), fixture.getValue());
        }
        Map<String, LineCounts> live = runCloc(temp);
        StringBuilder record = new StringBuilder("cloc " + version.get() + " の結果（path,code,comment,blank）:\n");
        live.forEach((path, counts) -> record.append(path)
                .append(',')
                .append(counts.code())
                .append(',')
                .append(counts.comment())
                .append(',')
                .append(counts.blank())
                .append('\n'));
        System.out.println(record);

        assertThat(live.keySet()).containsExactlyInAnyOrderElementsOf(fixtures.keySet());
        assertThat(differences(live)).as("実物の cloc と違い、既知の違いの一覧にないもの").isEmpty();
    }

    /**
     * 実物の cloc の版を、保存した結果の版と比べる。{@code FSA_REQUIRE_CLOC=true}（CI の Linux のジョブ）なら、版が違えば失敗にする（保存した結果を作った版で比べることを保証するため。規模計測の
     * コードのレビューの申し送り）。そうでなければ違いを書き出すだけ。
     *
     * @param require 実物の cloc を必須にするか
     * @param actual 実物の版
     * @param saved 保存した結果の版
     */
    static void requireSameVersion(boolean require, String actual, String saved) {
        if (actual.equals(saved)) {
            return;
        }
        String message = "cloc の版が保存した結果と違う：実物 " + actual + "、保存 " + saved;
        if (require) {
            fail(message + "（FSA_REQUIRE_CLOC=true のときは、cloc/expected.csv を作った版の cloc で比べる）");
        }
        System.out.println(message);
    }

    @Test
    void differentClocVersionFailsOnlyWhenClocIsRequired() {
        assertThatThrownBy(() -> requireSameVersion(true, "2.08", "2.06"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("実物 2.08、保存 2.06");
        assertThatCode(() -> requireSameVersion(false, "2.08", "2.06")).doesNotThrowAnyException();
        assertThatCode(() -> requireSameVersion(true, "2.06", "2.06")).doesNotThrowAnyException();
    }

    /** このツールの数え方（LineClassifier）。 */
    private static Map<String, LineCounts> ours() {
        LineClassifier classifier = LineClassifier.create();
        Map<String, LineCounts> result = new TreeMap<>();
        for (Map.Entry<String, byte[]> fixture : fixtures.entrySet()) {
            SourceFile file = new SourceFile(fixture.getKey(), ".", false, Path.of(fixture.getKey()));
            result.put(
                    fixture.getKey(),
                    classifier.classify(file, fixture.getValue()).totals());
        }
        return result;
    }

    /** cloc の結果と違い、既知の違いの一覧にないもの。 */
    private static List<String> differences(Map<String, LineCounts> cloc) {
        Map<String, LineCounts> ours = ours();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, LineCounts> entry : cloc.entrySet()) {
            LineCounts mine = ours.get(entry.getKey());
            if (mine == null) {
                problems.add(entry.getKey() + ": no fixture");
                continue;
            }
            for (Bucket bucket : Bucket.values()) {
                long theirs = bucket.of(entry.getValue());
                long mineValue = bucket.of(mine);
                boolean listed =
                        known.stream().anyMatch(k -> k.relativePath().equals(entry.getKey()) && k.bucket() == bucket);
                if (theirs != mineValue && !listed) {
                    problems.add(entry.getKey() + " " + bucket + ": cloc " + theirs + ", fsa " + mineValue);
                }
            }
        }
        return problems;
    }

    /** cloc の版（cloc がない・実行できなければ空）。 */
    private static Optional<String> clocVersion() throws InterruptedException {
        try {
            List<String> output = run(List.of("cloc", "--version"));
            return output.isEmpty()
                    ? Optional.empty()
                    : Optional.of(output.getLast().strip());
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static Map<String, LineCounts> runCloc(Path directory) throws IOException, InterruptedException {
        List<String> output =
                run(List.of("cloc", "--by-file", "--csv", "--quiet", "--skip-uniqueness", directory.toString()));
        String prefix = directory.toString().replace('\\', '/') + "/";
        Map<String, LineCounts> result = new LinkedHashMap<>();
        for (String line : output) {
            // language,filename,blank,comment,code
            List<String> c = cells(line);
            if (c.size() < 5 || !c.get(0).equals("Java")) {
                continue;
            }
            String path = c.get(1).replace('\\', '/');
            if (path.startsWith(prefix)) {
                path = path.substring(prefix.length());
            }
            result.put(
                    path, new LineCounts(Long.parseLong(c.get(4)), Long.parseLong(c.get(3)), Long.parseLong(c.get(2))));
        }
        return new TreeMap<>(result);
    }

    private static List<String> run(List<String> command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        byte[] bytes;
        try (InputStream in = process.getInputStream()) {
            bytes = in.readAllBytes();
        }
        if (!process.waitFor(120, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("cloc did not finish in time: " + command);
        }
        if (process.exitValue() != 0) {
            throw new IOException(
                    "cloc failed (" + process.exitValue() + "): " + new String(bytes, StandardCharsets.UTF_8));
        }
        return new String(bytes, StandardCharsets.UTF_8).lines().toList();
    }

    private static List<String> resourceLines(String name) throws IOException {
        try (InputStream in = ClocComparisonTest.class.getResourceAsStream(name)) {
            return new String(Objects.requireNonNull(in, name).readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .filter(line -> !line.isBlank())
                    .toList();
        }
    }

    /** 1行を、カンマで区切る。 */
    private static List<String> cells(String line) {
        return List.of(line.split(",", -1));
    }
}
