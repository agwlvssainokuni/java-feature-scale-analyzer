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

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * 列挙の指定（C4）。
 *
 * @param projectRoot 対象ルート
 * @param modules 対象のモジュールの名前（空ならすべて。入れ子のモジュールを含む。BR1.6）
 * @param excludeModules 外すモジュールの名前（入れ子のモジュールを含む。BR1.6）
 * @param excludePatterns 外す glob（既定の {@code **}&#47;build&#47;{@code **}・{@code **}&#47;target&#47;{@code **} に足すもの。BR2.1）
 * @param includeTests テストのコードを含めるか（BR2.2）
 */
public record ScanRequest(
        Path projectRoot,
        List<String> modules,
        List<String> excludeModules,
        List<String> excludePatterns,
        boolean includeTests) {

    public ScanRequest {
        Objects.requireNonNull(projectRoot, "projectRoot");
        modules = List.copyOf(modules);
        excludeModules = List.copyOf(excludeModules);
        excludePatterns = List.copyOf(excludePatterns);
    }

    /**
     * 対象ルートだけを指定した既定の列挙。
     *
     * @param projectRoot 対象ルート
     * @return 列挙の指定
     */
    public static ScanRequest of(Path projectRoot) {
        return new ScanRequest(projectRoot, List.of(), List.of(), List.of(), false);
    }
}
