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
import cherry.fsa.core.FsaInternalException;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 実行のディレクトリの作り方（BR7.1、NFR5.6、security-design.md 3）。
 *
 * <p>出力先がなければ作り、{@code createDirectory} で {@code <outputDir>/<runId>} を新しく作る。同じ名前が既にあれば、別の乱数の実行 ID で作り直す（最大
 * {@value #MAX_ATTEMPTS} 回）。既にあるディレクトリには何も書かない。実行のディレクトリの名前はツールが作り、利用者の入力を含めない。
 */
final class RunDirectories {

    private static final Logger LOG = LoggerFactory.getLogger(RunDirectories.class);

    private static final DateTimeFormatter RUN_ID_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    /** 実行のディレクトリを作る回数の上限（BR7.1）。 */
    static final int MAX_ATTEMPTS = 16;

    /**
     * 作った実行のディレクトリ。
     *
     * @param runId 実行 ID
     * @param directory 実行のディレクトリ
     */
    record Created(String runId, Path directory) {}

    private RunDirectories() {}

    /**
     * 実行のディレクトリを作る。
     *
     * @param outputDir 出力先（正規化した絶対パス）
     * @param startedAt 開始時刻（秒の単位）
     * @param random 乱数
     * @return 作った実行のディレクトリ
     * @throws FsaInputException 出力先を作れない・書けないとき
     * @throws FsaInternalException {@value #MAX_ATTEMPTS} 回とも既にある名前と重なったとき
     */
    static Created create(Path outputDir, Instant startedAt, RandomGenerator random) {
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
        String time = RUN_ID_TIME.format(startedAt);
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            String runId = time + "-" + String.format(Locale.ROOT, "%08x", random.nextInt());
            Path directory = outputDir.resolve(runId);
            try {
                Files.createDirectory(directory);
                LOG.debug("created run directory {}", directory);
                return new Created(runId, directory);
            } catch (FileAlreadyExistsException e) {
                LOG.debug("run directory already exists, retrying: {}", directory);
            } catch (IOException e) {
                throw new FsaInputException(
                        directory,
                        null,
                        "--output-dir",
                        "実行のディレクトリを作れません（" + e + "）。",
                        "書き込みのできるディレクトリを --output-dir に指定してください。",
                        e);
            }
        }
        throw new FsaInternalException(
                "could not create a new run directory under " + outputDir + " after " + MAX_ATTEMPTS + " attempts");
    }
}
