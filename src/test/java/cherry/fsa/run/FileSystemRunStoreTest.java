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
package cherry.fsa.run;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.FsaInputException;
import cherry.fsa.core.FsaInternalException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileSystemRunStoreTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-28T10:00:00.789Z"), ZoneOffset.UTC);

    @TempDir
    Path temp;

    /** 決まった値を順に返す乱数。 */
    private static RandomGenerator sequence(int... values) {
        Deque<Integer> queue = new ArrayDeque<>();
        for (int value : values) {
            queue.add(value);
        }
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                return nextInt();
            }

            @Override
            public int nextInt() {
                return queue.isEmpty() ? 0 : queue.removeFirst();
            }
        };
    }

    private EffectiveSettings settings(Path outputDir) {
        return new EffectiveSettings(
                EffectiveSettings.Command.ANALYZE,
                temp,
                temp.resolve("entrypoints.yaml"),
                outputDir,
                AllocationMode.EQUAL_REACH,
                "1.0",
                "ja",
                Map.of("outputDir", EffectiveSettings.ValueSource.ARGUMENT),
                null,
                null,
                EffectiveSettings.DEFAULT_FORMATS,
                false,
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    @Test
    void runIdHasTimestampAndEightHexDigits() {
        RunStore store = new FileSystemRunStore(CLOCK, sequence(0x1a2b3c4d), "0.1.0");

        Run run = store.createRun(settings(temp.resolve("out")));

        assertThat(run.runId()).isEqualTo("20261128T100000Z-1a2b3c4d").matches("\\d{8}T\\d{6}Z-[0-9a-f]{8}");
        assertThat(run.runDirectory()).isDirectory().hasFileName(run.runId());
        assertThat(run.startedAt()).isEqualTo(Instant.parse("2026-11-28T10:00:00Z"));
        assertThat(run.toolVersion()).isEqualTo("0.1.0");
        assertThat(run.rulesetVersion()).isEqualTo("1.0");
    }

    @Test
    void sameClockAndRandomGiveSameRunId() {
        Run first = new FileSystemRunStore(CLOCK, sequence(7), "v").createRun(settings(temp.resolve("a")));
        Run second = new FileSystemRunStore(CLOCK, sequence(7), "v").createRun(settings(temp.resolve("b")));

        assertThat(first.runId()).isEqualTo(second.runId()).endsWith("-00000007");
    }

    @Test
    void existingDirectoryIsNotOverwrittenAndRandomIsRegenerated() throws IOException {
        Path out = temp.resolve("out");
        Path existing = Files.createDirectories(out.resolve("20261128T100000Z-00000001"));
        Files.writeString(existing.resolve("keep.txt"), "keep");

        Run run = new FileSystemRunStore(CLOCK, sequence(1, 2), "v").createRun(settings(out));

        assertThat(run.runId()).isEqualTo("20261128T100000Z-00000002");
        assertThat(existing.resolve("keep.txt")).hasContent("keep");
    }

    @Test
    void givesUpAfterRetries() throws IOException {
        Path out = temp.resolve("out");
        Files.createDirectories(out.resolve("20261128T100000Z-00000005"));

        RunStore store = new FileSystemRunStore(CLOCK, sequence(5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5), "v");

        // u5（BR7.1）：作り直しは最大 16 回で、16 回とも重なれば内部の誤り（u1 は 3 回の作り直しの後に入力の誤りだった）
        assertThatThrownBy(() -> store.createRun(settings(out)))
                .isInstanceOf(FsaInternalException.class)
                .hasMessageContaining("16 attempts");
    }

    @Test
    void outputDirWithDotDotIsNormalizedAndRunIsCreatedOnlyBelowIt() throws IOException {
        Path messy = temp.resolve("a").resolve("..").resolve("b");

        Run run = new FileSystemRunStore(CLOCK, sequence(9), "v").createRun(settings(messy));

        assertThat(run.runDirectory()).isEqualTo(temp.resolve("b").resolve("20261128T100000Z-00000009"));
        assertThat(run.runDirectory().toString()).doesNotContain("..");
        try (var listing = Files.list(temp)) {
            assertThat(listing.map(p -> p.getFileName().toString()).toList()).containsExactly("b");
        }
    }

    @Test
    void cannotCreateOutputDirIsInputError() throws IOException {
        Path file = Files.writeString(temp.resolve("not-a-dir"), "x");

        RunStore store = new FileSystemRunStore(CLOCK, sequence(1), "v");

        assertThatThrownBy(() -> store.createRun(settings(file.resolve("child"))))
                .isInstanceOfSatisfying(FsaInputException.class, e -> {
                    assertThat(e.item()).isEqualTo("--output-dir");
                    assertThat(e.fix()).contains("--output-dir");
                });
        assertThat(List.of(file)).allSatisfy(p -> assertThat(p).isRegularFile());
    }
}
