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

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 1回の実行（持ち主：RunStore）。
 *
 * @param runId 実行 ID（{@code YYYYMMDDTHHMMSSZ-<8桁の16進>}。E5、BR7.1）
 * @param rulesetVersion ルールのバージョン
 * @param startedAt 開始時刻（UTC、秒の単位）
 * @param toolVersion ツールの版
 * @param runDirectory 実行のディレクトリ（{@code <outputDir>/<runId>}）
 * @param sourceRunId report のときの元の実行 ID（analyze では null）
 * @param settings この実行で使った設定
 */
public record Run(
        String runId,
        String rulesetVersion,
        Instant startedAt,
        String toolVersion,
        Path runDirectory,
        @Nullable String sourceRunId,
        EffectiveSettings settings) {

    public Run {
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(rulesetVersion, "rulesetVersion");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(toolVersion, "toolVersion");
        Objects.requireNonNull(runDirectory, "runDirectory");
        Objects.requireNonNull(settings, "settings");
    }
}
