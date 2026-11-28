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
package cherry.fsa.callgraph;

import java.nio.file.Path;
import java.util.List;

/**
 * 依存 JAR の場所の並び（FR3.11）。u1 では常に空。中身は u3 が決める。
 *
 * @param entries 依存 JAR の場所
 */
public record ClasspathSpec(List<Path> entries) {

    public ClasspathSpec {
        entries = List.copyOf(entries);
    }

    /**
     * 空の指定。
     *
     * @return 依存 JAR のない指定
     */
    public static ClasspathSpec empty() {
        return new ClasspathSpec(List.of());
    }
}
