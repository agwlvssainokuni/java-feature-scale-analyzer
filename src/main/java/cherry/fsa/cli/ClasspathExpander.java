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

import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.DisplayText;
import cherry.fsa.core.InputProblem;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 依存 JAR の場所を展開する（BR5.5、NFR4.3、security-design.md 5）。JAR の中身は、呼び出しグラフを作るとき（callgraph の JarInspector と型の解決の部品）に読む。
 *
 * <p>JAR のファイルはそのまま、ディレクトリは直下の名前が {@code .jar} で終わるファイル（大文字と小文字を区別しない）を名前の辞書順に並べる。下のディレクトリはたどらない。直下の記号リンクは、実際のパスが指したディレクトリの外なら読まずに警告にする。同じ
 * JAR は最初の1つだけにする。展開した JAR が {@value #MAX_JARS} 本を超えるか、ファイルとしての大きさの合計が 4 GB を超えれば、入力の誤りにする（NFR9.7）。
 */
final class ClasspathExpander {

    private static final Logger LOG = LoggerFactory.getLogger(ClasspathExpander.class);

    /**
     * 展開の結果。
     *
     * @param jars 依存 JAR の並び（絶対パス）
     * @param problems 入力の誤り（ないパス・JAR でないファイル）
     * @param diagnostics 警告（JAR のないディレクトリ・外を指す記号リンク）
     */
    record Result(List<Path> jars, List<InputProblem> problems, List<Diagnostic> diagnostics) {
        Result {
            jars = List.copyOf(jars);
            problems = List.copyOf(problems);
            diagnostics = List.copyOf(diagnostics);
        }
    }

    /**
     * 並びの1つ。
     *
     * @param path 絶対パス
     * @param file 書かれたファイル（設定ファイルなら、そのファイル。引数なら null）
     * @param line 書かれた行（なければ null）
     * @param item 項目の名前（{@code --classpath} か {@code classpath}）
     */
    record Entry(Path path, @Nullable Path file, @Nullable Integer line, String item) {}

    /** 依存 JAR の本数の上限（NFR9.7、security-design.md 2）。 */
    static final int MAX_JARS = 1_000;

    /** 依存 JAR のファイルとしての大きさの合計の上限（4 GB。NFR9.7）。 */
    static final long MAX_TOTAL_BYTES = 4L * 1024 * 1024 * 1024;

    private ClasspathExpander() {}

    /**
     * 並びを展開する。
     *
     * @param entries 並び（書かれた順）
     * @return 展開の結果
     */
    static Result expand(List<Entry> entries) {
        return expand(entries, MAX_JARS, MAX_TOTAL_BYTES);
    }

    /**
     * 並びを展開し、本数と合計の大きさの上限を確かめる（超えれば入力の誤り。テストで小さな上限を使う）。
     *
     * @param entries 並び（書かれた順）
     * @param maxJars 本数の上限
     * @param maxTotalBytes ファイルとしての大きさの合計の上限
     * @return 展開の結果
     */
    static Result expand(List<Entry> entries, int maxJars, long maxTotalBytes) {
        Result result = expandEntries(entries);
        if (result.jars().isEmpty()) {
            return result;
        }
        List<InputProblem> problems = new ArrayList<>(result.problems());
        Entry first = entries.getFirst();
        if (result.jars().size() > maxJars) {
            problems.add(new InputProblem(
                    first.file(),
                    first.line(),
                    first.item(),
                    "依存 JAR が " + result.jars().size() + " 本あり、上限の " + maxJars + " 本を超えています。",
                    "型の解決に要る JAR だけを指定してください。"));
        } else {
            long total = 0;
            for (Path jar : result.jars()) {
                try {
                    total += Files.size(jar);
                } catch (IOException e) {
                    // 大きさを読めない JAR は、型の解決の前の確かめ（callgraph の JarInspector）で警告にして使わない
                    LOG.debug("cannot read the size of {}: {}", jar, e.toString());
                }
            }
            if (total > maxTotalBytes) {
                problems.add(new InputProblem(
                        first.file(),
                        first.line(),
                        first.item(),
                        "依存 JAR の大きさの合計が " + total + " バイトで、上限の " + maxTotalBytes + " バイトを超えています。",
                        "型の解決に要る JAR だけを指定してください。"));
            }
        }
        return new Result(result.jars(), problems, result.diagnostics());
    }

    private static Result expandEntries(List<Entry> entries) {
        List<Path> jars = new ArrayList<>();
        List<InputProblem> problems = new ArrayList<>();
        List<Diagnostic> diagnostics = new ArrayList<>();
        Set<Path> seen = new HashSet<>();
        for (Entry entry : entries) {
            Path path = entry.path();
            String shown = "「" + DisplayText.quote(path.toString()) + "」";
            if (Files.isDirectory(path)) {
                List<Path> found = directory(path, diagnostics);
                if (found.isEmpty()) {
                    diagnostics.add(Diagnostic.warning(
                            DiagnosticKind.CLASSPATH_EMPTY_DIRECTORY,
                            null,
                            null,
                            "no .jar file directly under the classpath directory "
                                    + DisplayText.quote(path.toString())));
                }
                for (Path jar : found) {
                    add(jar, jars, seen);
                }
            } else if (Files.isRegularFile(path)) {
                if (isJar(path)) {
                    add(path, jars, seen);
                } else {
                    problems.add(new InputProblem(
                            entry.file(),
                            entry.line(),
                            entry.item(),
                            "依存 JAR の場所 " + shown + " は JAR のファイルではありません。",
                            "名前が .jar で終わるファイルか、JAR を置いたディレクトリを指定してください。"));
                }
            } else {
                problems.add(new InputProblem(
                        entry.file(),
                        entry.line(),
                        entry.item(),
                        "依存 JAR の場所 " + shown + " がありません。",
                        "存在する JAR のファイルかディレクトリを指定してください（並べるときの区切りは、引数では OS のパスの区切り、設定ファイルでは並び）。"));
            }
        }
        return new Result(jars, problems, diagnostics);
    }

    private static List<Path> directory(Path directory, List<Diagnostic> diagnostics) {
        Path realDirectory;
        List<Path> children = new ArrayList<>();
        try {
            realDirectory = directory.toRealPath();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory)) {
                stream.forEach(children::add);
            }
        } catch (IOException e) {
            diagnostics.add(Diagnostic.warning(
                    DiagnosticKind.CLASSPATH_EMPTY_DIRECTORY,
                    null,
                    null,
                    "cannot list the classpath directory " + DisplayText.quote(directory.toString()) + ": "
                            + e.getClass().getSimpleName()));
            return List.of();
        }
        children.sort(Comparator.comparing(p -> p.getFileName().toString()));
        List<Path> jars = new ArrayList<>();
        for (Path child : children) {
            if (!isJar(child) || !Files.isRegularFile(child)) {
                continue;
            }
            if (Files.isSymbolicLink(child) && !isInside(child, realDirectory)) {
                diagnostics.add(Diagnostic.warning(
                        DiagnosticKind.CLASSPATH_ENTRY_SKIPPED,
                        null,
                        null,
                        "symbolic link " + DisplayText.quote(child.toString())
                                + " points outside the classpath directory and was not read"));
                continue;
            }
            jars.add(child.toAbsolutePath().normalize());
        }
        return List.copyOf(jars);
    }

    private static boolean isInside(Path link, Path realDirectory) {
        try {
            return link.toRealPath().startsWith(realDirectory);
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean isJar(Path path) {
        Path name = path.getFileName();
        return name != null && name.toString().toLowerCase(Locale.ROOT).endsWith(".jar");
    }

    private static void add(Path jar, List<Path> jars, Set<Path> seen) {
        Path key;
        try {
            key = jar.toRealPath();
        } catch (IOException e) {
            key = jar.toAbsolutePath().normalize();
        }
        if (seen.add(key)) {
            jars.add(jar.toAbsolutePath().normalize());
        }
    }
}
