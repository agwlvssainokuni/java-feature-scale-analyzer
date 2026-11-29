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

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.DisplayText;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 依存 JAR を型の解決の部品に渡す前に確かめる（NFR9.6・NFR9.7、security-design.md 2）。
 *
 * <p>実際にクラスを読む {@code JarTypeSolver}（javassist の {@code JarClassPath}）と同じ見方で数えるため、{@link JarFile} で中央ディレクトリを開き、項目の数を確かめた後、各項目を
 * {@link JarFile#getInputStream} で読んで実際に展開したバイト数を数える（中央ディレクトリに書かれた大きさは偽装できるので信じない）。複数の項目が同じ展開データを指す重なり型の zip も、項目ごとに読んだバイト数の合計で止まる。zip
 * として読めない・権限がない JAR も使わない。
 */
final class JarInspector {

    private static final Logger LOG = LoggerFactory.getLogger(JarInspector.class);

    /** 1つの項目の展開後の大きさの上限（64 MB）。 */
    static final long MAX_ENTRY_BYTES = 64L * 1024 * 1024;

    /** 項目の数の上限。 */
    static final int MAX_ENTRIES = 100_000;

    /** 1つの JAR の展開後の合計の上限（1 GB）。 */
    static final long MAX_TOTAL_BYTES = 1024L * 1024 * 1024;

    /**
     * 上限。
     *
     * @param maxEntryBytes 1つの項目の展開後の大きさの上限
     * @param maxEntries 項目の数の上限
     * @param maxTotalBytes 展開後の合計の上限
     */
    record Limits(long maxEntryBytes, int maxEntries, long maxTotalBytes) {

        /** 要件の上限（NFR9.7）。 */
        static final Limits DEFAULT = new Limits(MAX_ENTRY_BYTES, MAX_ENTRIES, MAX_TOTAL_BYTES);
    }

    private final Limits limits;

    /** 要件の上限で作る。 */
    JarInspector() {
        this(Limits.DEFAULT);
    }

    /**
     * 上限を指定して作る（テストで小さな上限を使う）。
     *
     * @param limits 上限
     */
    JarInspector(Limits limits) {
        this.limits = limits;
    }

    /**
     * 並びの JAR を確かめ、使ってよいものだけを返す。使わない JAR は CLASSPATH_ENTRY_SKIPPED の警告にする。
     *
     * @param jars 依存 JAR の並び
     * @param diagnostics 警告を足す先
     * @return 使ってよい JAR（並びの順のまま）
     */
    List<Path> select(List<Path> jars, List<Diagnostic> diagnostics) {
        List<Path> usable = new ArrayList<>();
        for (Path jar : jars) {
            Optional<String> problem = inspect(jar);
            if (problem.isPresent()) {
                diagnostics.add(Diagnostic.warning(
                        DiagnosticKind.CLASSPATH_ENTRY_SKIPPED,
                        null,
                        null,
                        "classpath entry " + DisplayText.quote(jar.toString()) + " was not used: " + problem.get()));
                LOG.debug("classpath entry skipped: {} ({})", jar, problem.get());
            } else {
                usable.add(jar);
            }
        }
        return usable;
    }

    /**
     * 1つの JAR を確かめる。
     *
     * @param jar 依存 JAR
     * @return 使わないなら理由（英語の内部の説明）。使ってよければ空
     */
    Optional<String> inspect(Path jar) {
        try (JarFile file = new JarFile(jar.toFile(), false)) {
            if (file.size() > limits.maxEntries()) {
                return Optional.of("too many entries: " + file.size() + " (limit " + limits.maxEntries() + ")");
            }
            byte[] buffer = new byte[8192];
            long total = 0;
            Enumeration<JarEntry> entries = file.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                long size = 0;
                try (InputStream in = file.getInputStream(entry)) {
                    int read;
                    while ((read = in.read(buffer)) >= 0) {
                        size += read;
                        total += read;
                        if (size > limits.maxEntryBytes()) {
                            return Optional.of("an entry expands to more than " + limits.maxEntryBytes() + " bytes");
                        }
                        if (total > limits.maxTotalBytes()) {
                            return Optional.of(
                                    "entries expand to more than " + limits.maxTotalBytes() + " bytes in total");
                        }
                    }
                }
            }
            return Optional.empty();
        } catch (IOException | RuntimeException e) {
            // 壊れた zip・JAR でないファイル・読み取りの権限がない（ZipException・AccessDeniedException・SecurityException など）
            return Optional.of("cannot be read as a JAR file: " + e.getClass().getName());
        }
    }
}
