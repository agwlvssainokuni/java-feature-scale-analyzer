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
package cherry.fsa.testing;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 入力の読み込みのテストのマルチモジュールのフィクスチャ（{@code src/test/resources/fixtures/inputs/}）を一時ディレクトリに写す、テストだけの道具。
 *
 * <p>リポジトリの {@code .gitignore} は {@code build/} を除外するため、{@code build} という名前のディレクトリは、フィクスチャでは {@code _build_}
 * と書いておき、写すときに {@code build} に変える（{@code build/generated} とパッケージ名 {@code build} のソースを作るため）。
 */
public final class InputFixtures {

    /** フィクスチャで build の代わりに書く名前。 */
    public static final String BUILD_PLACEHOLDER = "_build_";

    private InputFixtures() {}

    /**
     * フィクスチャを写す。
     *
     * @param name フィクスチャの名前（{@code fixtures/inputs/} からの相対。例：{@code maven-multi}、{@code gradle-multi/kts}）
     * @param target 写す先（なければ作る）
     * @return 写した先
     * @throws IOException 写せないとき
     */
    public static Path copy(String name, Path target) throws IOException {
        URL resource = InputFixtures.class.getResource("/fixtures/inputs/" + name);
        if (resource == null) {
            throw new IOException("no fixture: " + name);
        }
        Path source;
        try {
            source = Path.of(resource.toURI());
        } catch (URISyntaxException e) {
            throw new IOException("bad fixture location: " + resource, e);
        }
        List<Path> paths;
        try (Stream<Path> walk = Files.walk(source)) {
            paths = walk.toList();
        }
        for (Path path : paths) {
            List<String> segments = new ArrayList<>();
            for (Path segment : source.relativize(path)) {
                String text = segment.toString();
                segments.add(text.equals(BUILD_PLACEHOLDER) ? "build" : text);
            }
            Path destination = segments.isEmpty() || segments.getFirst().isEmpty()
                    ? target
                    : target.resolve(String.join("/", segments));
            if (Files.isDirectory(path)) {
                Files.createDirectories(destination);
            } else {
                Files.createDirectories(destination.getParent());
                Files.copy(path, destination);
            }
        }
        return target;
    }
}
