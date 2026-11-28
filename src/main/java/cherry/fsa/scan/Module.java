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
package cherry.fsa.scan;

import java.util.Objects;

/**
 * モジュール（持ち主：ProjectScanner）。
 *
 * @param modulePath モジュールのパス（u1 では常にルートの {@code "."}）
 * @param buildSystem ビルドの仕組み（u1 は Maven / Gradle を見ないため常に NONE）
 */
public record Module(String modulePath, BuildSystem buildSystem) {

    /** ルートのモジュールのパス。 */
    public static final String ROOT = ".";

    /** ビルドの仕組み。 */
    public enum BuildSystem {
        /** 見ていない（u1）。 */
        NONE
    }

    public Module {
        Objects.requireNonNull(modulePath, "modulePath");
        Objects.requireNonNull(buildSystem, "buildSystem");
    }
}
