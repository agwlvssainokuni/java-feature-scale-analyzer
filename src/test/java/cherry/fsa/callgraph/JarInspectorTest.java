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

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.testing.RawZip;
import cherry.fsa.testing.TestJars;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 依存 JAR の事前の確かめ（Step 3、NFR9.6・NFR9.7、security-design.md 2）。 */
class JarInspectorTest {

    @TempDir
    Path temp;

    /** 小さな上限（1つの項目 1,000 バイト・項目 5 つ・合計 3,000 バイト）。 */
    private final JarInspector small = new JarInspector(new JarInspector.Limits(1_000, 5, 3_000));

    private Path jar(String name, Map<String, byte[]> entries) throws IOException {
        return TestJars.write(temp.resolve(name), entries, null);
    }

    private static byte[] bytes(int size) {
        return new byte[size];
    }

    @Test
    void ordinaryJarIsUsedWithTheRequiredLimits() throws IOException {
        Path jar = jar("ok.jar", Map.of("p/A.class", bytes(500)));

        assertThat(new JarInspector().inspect(jar)).isEmpty();
        assertThat(small.inspect(jar)).isEmpty();
    }

    @Test
    void brokenZipAndNonJarFilesAreNotUsed() throws IOException {
        Path broken = Files.write(temp.resolve("broken.jar"), "PK\u0003\u0004garbage".getBytes(StandardCharsets.UTF_8));
        Path text = Files.write(temp.resolve("text.jar"), "hello".getBytes(StandardCharsets.UTF_8));

        assertThat(small.inspect(broken)).hasValueSatisfying(r -> assertThat(r).startsWith("cannot be read"));
        assertThat(small.inspect(text)).hasValueSatisfying(r -> assertThat(r).startsWith("cannot be read"));
    }

    @Test
    void entryOverTheLimitIsNotUsed() throws IOException {
        Path jar = jar("big.jar", Map.of("p/A.class", bytes(1_001)));

        assertThat(small.inspect(jar)).hasValueSatisfying(r -> assertThat(r).contains("an entry expands"));
    }

    @Test
    void tooManyEntriesAreNotUsed() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int i = 0; i < 6; i++) {
            entries.put("p/C" + i + ".class", bytes(1));
        }
        // マニフェストの項目を含めて 8 項目
        Path jar = jar("many.jar", entries);

        assertThat(small.inspect(jar)).hasValueSatisfying(r -> assertThat(r).contains("too many entries"));
    }

    @Test
    void totalOverTheLimitIsNotUsed() throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        for (int i = 0; i < 4; i++) {
            entries.put("p/C" + i + ".class", bytes(900));
        }
        Path jar = jar("total.jar", entries);

        assertThat(small.inspect(jar)).hasValueSatisfying(r -> assertThat(r).contains("in total"));
    }

    @Test
    void overlappingZipBombStopsAtTheTotalLimit() throws IOException {
        // 1 つの 900 バイトの展開データを、中央ディレクトリの 4 つの項目から指す（項目の数・各項目は上限の内、合計は 3,600 バイト）
        Path bomb = RawZip.overlapping(temp.resolve("overlap.jar"), bytes(900), 4);

        assertThat(small.inspect(bomb)).hasValueSatisfying(r -> assertThat(r).contains("in total"));
    }

    @Test
    void understatedSizeInTheCentralDirectoryIsNotTrusted() throws IOException {
        // 中央ディレクトリには 10 バイトと書き、実際は 5,000 バイトに展開される
        Path bomb = RawZip.understated(temp.resolve("fake.jar"), bytes(5_000), 10);

        assertThat(small.inspect(bomb)).isPresent();
    }

    @Test
    void unreadableJarIsNotUsed() throws IOException {
        Assumptions.assumeFalse(
                System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win"),
                "Windows では POSIX の権限で読めなくできないため飛ばす");
        Path jar = jar("secret.jar", Map.of("p/A.class", bytes(10)));
        Files.setPosixFilePermissions(jar, PosixFilePermissions.fromString("---------"));
        Assumptions.assumeFalse(Files.isReadable(jar), "管理者の権限では読めてしまうため飛ばす");

        assertThat(small.inspect(jar)).hasValueSatisfying(r -> assertThat(r).startsWith("cannot be read"));
    }

    @Test
    void selectKeepsTheOrderAndWarnsAboutSkippedJars() throws IOException {
        Path first = jar("first.jar", Map.of("p/A.class", bytes(10)));
        Path big = jar("big.jar", Map.of("p/B.class", bytes(2_000)));
        Path last = jar("last.jar", Map.of("p/C.class", bytes(10)));
        List<Diagnostic> diagnostics = new ArrayList<>();

        List<Path> usable = small.select(List.of(first, big, last), diagnostics);

        assertThat(usable).containsExactly(first, last);
        assertThat(diagnostics).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.CLASSPATH_ENTRY_SKIPPED);
            assertThat(d.message()).contains("big.jar").contains("an entry expands");
        });
    }
}
