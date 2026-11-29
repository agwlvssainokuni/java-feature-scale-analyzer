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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/**
 * テストで使う依存 JAR を、テストの中で作る（unit-test-instructions.md。リポジトリには入れない）。
 *
 * <p>ソースは JDK のコンパイラ（{@link ToolProvider#getSystemJavaCompiler()}）でクラスファイルにし、{@link JarOutputStream} で JAR にする。
 */
public final class TestJars {

    private TestJars() {}

    /**
     * ソースをコンパイルして、クラスファイルの中身を返す。
     *
     * @param work 作業用のディレクトリ（テストの一時ディレクトリの中）
     * @param sources 相対パス（{@code p/A.java}）→ ソース
     * @return JAR の項目の名前（{@code p/A.class}）→ クラスファイルの中身
     * @throws IOException 書き込みに失敗したとき
     */
    public static Map<String, byte[]> compile(Path work, Map<String, String> sources) throws IOException {
        Path src = Files.createDirectories(work.resolve("src"));
        Path out = Files.createDirectories(work.resolve("classes"));
        List<String> arguments = new ArrayList<>(List.of("-d", out.toString(), "-encoding", "UTF-8", "-nowarn"));
        for (Map.Entry<String, String> source : sources.entrySet()) {
            Path file = src.resolve(source.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, source.getValue(), StandardCharsets.UTF_8);
            arguments.add(file.toString());
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        int status = compiler.run(null, OutputStream.nullOutputStream(), errors, arguments.toArray(String[]::new));
        if (status != 0) {
            throw new IllegalStateException(
                    "compilation failed: " + errors.toString(StandardCharsets.UTF_8) + " " + sources.keySet());
        }
        Map<String, byte[]> classes = new LinkedHashMap<>();
        try (Stream<Path> walk = Files.walk(out)) {
            for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                String name = out.relativize(file).toString().replace('\\', '/');
                classes.put(name, Files.readAllBytes(file));
            }
        }
        return classes;
    }

    /**
     * JAR を書く。
     *
     * @param jar JAR のファイル
     * @param entries 項目の名前 → 中身（書く順）
     * @param classPath マニフェストの Class-Path（なければ null）
     * @return JAR のファイル
     * @throws IOException 書き込みに失敗したとき
     */
    public static Path write(Path jar, Map<String, byte[]> entries, String classPath) throws IOException {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        if (classPath != null) {
            manifest.getMainAttributes().put(Attributes.Name.CLASS_PATH, classPath);
        }
        Files.createDirectories(jar.toAbsolutePath().getParent());
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar), manifest)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                out.putNextEntry(new JarEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
        return jar;
    }

    /**
     * ソースをコンパイルして JAR を書く。
     *
     * @param work 作業用のディレクトリ
     * @param jar JAR のファイル
     * @param sources 相対パス → ソース
     * @return JAR のファイル
     * @throws IOException 書き込みに失敗したとき
     */
    public static Path compileToJar(Path work, Path jar, Map<String, String> sources) throws IOException {
        return write(jar, compile(work, sources), null);
    }
}
