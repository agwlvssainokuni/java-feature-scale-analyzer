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

import org.jspecify.annotations.Nullable;

/**
 * 予期しない内部エラー・内部の不変条件の破れ（C7、FR7.2）。終了コードは 3。
 *
 * <p>メッセージは英語の内部の説明。
 */
public class FsaInternalException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * 内部エラーを作る。
     *
     * @param message 英語の内部の説明
     */
    public FsaInternalException(String message) {
        super(message);
    }

    /**
     * 原因の例外つきで内部エラーを作る。
     *
     * @param message 英語の内部の説明
     * @param cause 原因の例外（分からなければ null）
     */
    public FsaInternalException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
