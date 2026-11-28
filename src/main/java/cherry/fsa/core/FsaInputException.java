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

/**
 * 続けられない入力の誤り（C7、BR11.1）。終了コードは 1。
 *
 * <p>何が（file・line・item）・なぜ（reason）・どう直すか（fix）を持つ。reason と fix は利用者に見せる日本語の文。
 */
public class FsaInputException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    @SuppressWarnings("serial") // Path は直列化しない（終了コードを決めるためだけに使う）
    private final transient Path file;

    private final Integer line;
    private final String item;
    private final String reason;
    private final String fix;

    /**
     * 入力の誤りを作る。
     *
     * @param file 誤りのあるファイル（なければ null）
     * @param line 行番号（分からなければ null）
     * @param item 項目の名前（なければ null）
     * @param reason なぜ誤りか
     * @param fix どう直すか
     */
    public FsaInputException(Path file, Integer line, String item, String reason, String fix) {
        this(file, line, item, reason, fix, null);
    }

    /**
     * 原因の例外つきで入力の誤りを作る。
     *
     * @param file 誤りのあるファイル（なければ null）
     * @param line 行番号（分からなければ null）
     * @param item 項目の名前（なければ null）
     * @param reason なぜ誤りか
     * @param fix どう直すか
     * @param cause 原因の例外（なければ null）
     */
    public FsaInputException(Path file, Integer line, String item, String reason, String fix, Throwable cause) {
        super(Objects.requireNonNull(reason, "reason"), cause);
        this.file = file;
        this.line = line;
        this.item = item;
        this.reason = reason;
        this.fix = Objects.requireNonNull(fix, "fix");
    }

    /**
     * 誤りのあるファイル。
     *
     * @return ファイル（なければ null）
     */
    public Path file() {
        return file;
    }

    /**
     * 行番号。
     *
     * @return 行番号（分からなければ null）
     */
    public Integer line() {
        return line;
    }

    /**
     * 項目の名前。
     *
     * @return 項目（なければ null）
     */
    public String item() {
        return item;
    }

    /**
     * なぜ誤りか。
     *
     * @return 理由
     */
    public String reason() {
        return reason;
    }

    /**
     * どう直すか。
     *
     * @return 直し方
     */
    public String fix() {
        return fix;
    }
}
