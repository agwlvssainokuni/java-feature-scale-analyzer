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
package cherry.fsa.cli;

import cherry.fsa.core.FsaInternalException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import picocli.CommandLine;

/** ツールの版（ビルドで {@code fsa-version.properties} に埋めたもの）。{@code --version} にも使う。 */
public final class ToolVersion implements CommandLine.IVersionProvider {

    private static final String RESOURCE = "/fsa-version.properties";

    /**
     * ツールの版を返す。
     *
     * @return 版（例：{@code 0.1.0-SNAPSHOT}）
     */
    public static String current() {
        try (InputStream in = ToolVersion.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new FsaInternalException("missing resource " + RESOURCE);
            }
            Properties properties = new Properties();
            properties.load(in);
            String version = properties.getProperty("version");
            if (version == null || version.isBlank() || version.contains("${")) {
                throw new FsaInternalException("tool version is not set in " + RESOURCE);
            }
            return version;
        } catch (IOException e) {
            throw new FsaInternalException("cannot read " + RESOURCE, e);
        }
    }

    @Override
    public String[] getVersion() {
        return new String[] {"fsa " + current()};
    }
}
