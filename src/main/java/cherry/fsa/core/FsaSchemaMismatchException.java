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

/**
 * 中間データの版が違う（C7、E5）。終了コードは 1。u1 では型だけを定義し、投げるのは u5（report コマンド）。
 */
public class FsaSchemaMismatchException extends FsaInputException {

    private static final long serialVersionUID = 1L;

    /**
     * 版の違いの誤りを作る。
     *
     * @param file 読んだファイル
     * @param reason なぜ誤りか
     * @param fix どう直すか
     */
    public FsaSchemaMismatchException(Path file, String reason, String fix) {
        super(file, null, "schemaVersion", reason, fix);
    }
}
