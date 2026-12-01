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
package cherry.fsa.core;

import java.nio.file.Path;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 入力の誤りの1件（C7 への互換のある追加、BR6.1）。
 *
 * <p>信頼できない入力から来た値を reason・fix・item に入れるときは、{@link DisplayText#quote(String)} を通す（NFR10.7）。
 *
 * @param file 誤りのあるファイル（なければ null）
 * @param line 誤りのある項目が始まる行（1 から。決められなければ null）
 * @param item 項目の位置（例：{@code features[2].featureId}）か、オプションの名前（なければ null）
 * @param reason なぜ誤りか（利用者に見せる日本語の文）
 * @param fix どう直すか（利用者に見せる日本語の文）
 */
public record InputProblem(
        @Nullable Path file,
        @Nullable Integer line,
        @Nullable String item,
        String reason,
        String fix) {

    public InputProblem {
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(fix, "fix");
        if (line != null && line < 1) {
            throw new IllegalArgumentException("line must be 1 or more: " + line);
        }
    }
}
