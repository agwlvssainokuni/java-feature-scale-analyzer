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

import cherry.fsa.core.FsaInputException;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ファイルシステムに実行ディレクトリを作る実装（BR9.1、NFR5.7）。
 *
 * <p>出力先は正規化（{@code ..} を解いた絶対パス）してから使う。実行ディレクトリ名はツールが作り、利用者の入力を含めない。
 */
final class FileSystemRunStore implements RunStore {

    private static final Logger LOG = LoggerFactory.getLogger(FileSystemRunStore.class);

    private static final DateTimeFormatter RUN_ID_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    /** 既存のディレクトリと重なったときに乱数を作り直す回数。 */
    static final int MAX_RETRIES = 3;

    private final Clock clock;
    private final RandomGenerator random;
    private final String toolVersion;

    FileSystemRunStore(Clock clock, RandomGenerator random, String toolVersion) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.random = Objects.requireNonNull(random, "random");
        this.toolVersion = Objects.requireNonNull(toolVersion, "toolVersion");
    }

    @Override
    public Run createRun(EffectiveSettings settings) {
        Path outputDir = settings.outputDir().toAbsolutePath().normalize();
        try {
            Files.createDirectories(outputDir);
        } catch (IOException e) {
            throw new FsaInputException(
                    outputDir,
                    null,
                    "--output-dir",
                    "出力先のディレクトリを作れません（" + e + "）。",
                    "書き込みのできるディレクトリを --output-dir に指定してください。",
                    e);
        }
        Instant startedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        String time = RUN_ID_TIME.format(startedAt);
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            String runId = time + "-" + String.format(Locale.ROOT, "%08x", random.nextInt());
            Path runDirectory = outputDir.resolve(runId);
            try {
                Files.createDirectory(runDirectory);
                LOG.debug("created run directory {}", runDirectory);
                return new Run(runId, settings.rulesetVersion(), startedAt, toolVersion, runDirectory);
            } catch (FileAlreadyExistsException e) {
                LOG.debug("run directory already exists, retrying: {}", runDirectory);
            } catch (IOException e) {
                throw new FsaInputException(
                        runDirectory,
                        null,
                        "--output-dir",
                        "実行ディレクトリを作れません（" + e + "）。",
                        "書き込みのできるディレクトリを --output-dir に指定してください。",
                        e);
            }
        }
        throw new FsaInputException(
                outputDir,
                null,
                "--output-dir",
                "実行ディレクトリの名前が既存のディレクトリと重なり、作れませんでした。",
                "少し時間をおいて実行し直すか、別の --output-dir を指定してください。");
    }
}
