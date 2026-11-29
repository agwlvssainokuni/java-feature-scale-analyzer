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
package cherry.fsa.packaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 実行可能 JAR の中身を確かめる（NFR6.1・NFR6.3・NFR6.4・NFR6.6・NFR6.7・NFR6.11、security-design 1）。
 *
 * <p>{@code ./gradlew bootJarTest} が bootJar を作ってから、そのパスを {@code fsa.bootJar} のシステムプロパティで渡す。
 * ふだんの {@code test} からはタグ {@code bootJar} で外す。
 */
@Tag("bootJar")
class BootJarContentsTest {

    private static final String LOADER_MODULE = "org.springframework.boot:spring-boot-loader";

    private static final String LOADER_ROOT = "org/springframework/boot/loader/";

    private static final Pattern COMMA = Pattern.compile(",");

    /** BOOT-INF/lib の guava の jar の名前（例 {@code guava-33.7.2-jre.jar}）。パッチの版の数字は省かれることがある。 */
    private static final Pattern GUAVA_JAR =
            Pattern.compile("guava-(\\d+)\\.(\\d+)(?:\\.(\\d+))?-(?:jre|android)\\.jar");

    /** 脆弱性 GHSA-xxph-c9ww-hj94 が直った最初の guava の版（33.7.2）。 */
    private static final int[] FIRST_PATCHED_GUAVA = {33, 7, 2};

    private static Path bootJar;

    private static Path projectDir;

    private static String version;

    private static List<String> entryNames;

    @BeforeAll
    static void readJar() throws IOException {
        bootJar = Path.of(requiredProperty("fsa.bootJar"));
        projectDir = Path.of(requiredProperty("fsa.projectDir"));
        version = requiredProperty("fsa.version");
        try (JarFile jar = new JarFile(bootJar.toFile())) {
            entryNames = jar.stream().map(JarEntry::getName).toList();
        }
    }

    @Test
    void jarNameFollowsTheVersion() {
        assertThat(bootJar.getFileName()).hasToString("feature-scale-analyzer-" + version + ".jar");
    }

    @Test
    void entriesAreOnlyInTheFiveAllowedPlaces() {
        List<String> outside =
                entryNames.stream().filter(name -> !isAllowedPlace(name)).toList();

        assertThat(outside).isEmpty();
        assertThat(entryNames)
                .anyMatch(name -> name.startsWith("BOOT-INF/classes/cherry/fsa/"))
                .contains("BOOT-INF/classpath.idx", "BOOT-INF/layers.idx");
    }

    @Test
    void bootInfLibMatchesTheAllowlistWithoutTheLoaderRow() throws IOException {
        Set<String> starters = COMMA.splitAsStream(System.getProperty("fsa.starterModules", ""))
                .filter(module -> !module.isBlank())
                .collect(Collectors.toSet());
        Set<String> expected = new TreeSet<>();
        for (String[] row : allowlistRows()) {
            String module = row[0];
            if (!module.equals(LOADER_MODULE) && !starters.contains(module)) {
                expected.add(module.substring(module.indexOf(':') + 1) + "-" + row[1] + ".jar");
            }
        }
        Set<String> actual = entryNames.stream()
                .filter(name -> name.startsWith("BOOT-INF/lib/") && !name.endsWith("/"))
                .map(name -> name.substring("BOOT-INF/lib/".length()))
                .collect(Collectors.toCollection(TreeSet::new));

        assertThat(actual).isEqualTo(expected);
        assertThat(actual)
                .noneMatch(name -> name.startsWith("junit-")
                        || name.startsWith("assertj-")
                        || name.startsWith("archunit-")
                        || name.startsWith("error_prone_core-")
                        || name.startsWith("spring-boot-loader-")
                        || name.startsWith("spring-boot-jarmode-tools-"));
    }

    @Test
    void bundledGuavaIsPatchedAgainstGhsaXxphC9wwHj94() {
        // 既存の一覧との比べとは別に、脆弱性の対策そのもの（guava 33.7.2 以上を同梱すること）を名指しで確かめる
        List<String> guavaJars = entryNames.stream()
                .filter(name -> name.startsWith("BOOT-INF/lib/guava-") && !name.endsWith("/"))
                .map(name -> name.substring("BOOT-INF/lib/".length()))
                .toList();

        assertThat(guavaJars).hasSize(1).allMatch(BootJarContentsTest::isPatchedGuavaJar);
        assertThat(guavaJars).doesNotContain("guava-33.6.0-jre.jar");
    }

    @Test
    void patchedGuavaCheckRejectsVulnerableVersions() {
        assertThat(isPatchedGuavaJar("guava-33.6.0-jre.jar")).isFalse();
        assertThat(isPatchedGuavaJar("guava-33.7.1-jre.jar")).isFalse();
        assertThat(isPatchedGuavaJar("guava-31.1-jre.jar")).isFalse();
        assertThat(isPatchedGuavaJar("guava-33.7.2-jre.jar")).isTrue();
        assertThat(isPatchedGuavaJar("guava-33.8.0-jre.jar")).isTrue();
        assertThat(isPatchedGuavaJar("guava-34.0-jre.jar")).isTrue();
        // 名前の形が違うもの（版を読めないもの）は、直った版とみなさない
        assertThat(isPatchedGuavaJar("guava-33.7.2-jre-sources.jar")).isFalse();
        assertThat(isPatchedGuavaJar("failureaccess-1.0.3.jar")).isFalse();
    }

    @Test
    void loaderClassesAreAtTheRootAndStartTheJar() throws IOException {
        assertThat(entryNames).contains(LOADER_ROOT + "launch/JarLauncher.class");
        try (JarFile jar = new JarFile(bootJar.toFile())) {
            assertThat(jar.getManifest().getMainAttributes().getValue("Main-Class"))
                    .isEqualTo("org.springframework.boot.loader.launch.JarLauncher");
            assertThat(jar.getManifest().getMainAttributes().getValue("Start-Class"))
                    .isEqualTo("cherry.fsa.app.FsaApplication");
        }
    }

    @Test
    void licenseNoticeAndLicenseTextsAreInMetaInf() throws IOException {
        assertThat(entryBytes("META-INF/LICENSE")).isEqualTo(Files.readAllBytes(projectDir.resolve("LICENSE")));
        assertThat(entryBytes("META-INF/NOTICE")).isEqualTo(Files.readAllBytes(projectDir.resolve("NOTICE")));
        for (String license : List.of("Apache-2.0", "EPL-2.0", "MIT")) {
            assertThat(entryBytes("META-INF/licenses/" + license + ".txt"))
                    .as(license)
                    .isEqualTo(Files.readAllBytes(projectDir.resolve("gradle/licenses/" + license + ".txt")));
        }
    }

    @Test
    void noticeFilesOfDependenciesAreCopied() throws IOException {
        String springCoreNotice = new String(
                entryBytes("META-INF/licenses/org.springframework/spring-core/notice.txt"), StandardCharsets.UTF_8);
        assertThat(springCoreNotice).contains("Spring Framework");
        assertThat(entryNames)
                .contains(
                        "META-INF/licenses/org.springframework.boot/spring-boot-loader/LICENSE.txt",
                        "META-INF/licenses/org.springframework.boot/spring-boot-loader/NOTICE.txt",
                        "META-INF/licenses/tools.jackson.core/jackson-core/FastDoubleParser-LICENSE",
                        "META-INF/licenses/org.slf4j/slf4j-api/LICENSE.txt");
    }

    @Test
    @Timeout(120)
    void versionOptionPrintsTheBuildVersion() throws IOException, InterruptedException {
        ProcessResult result = runJar("--version");

        assertThat(result.exitCode()).isZero();
        assertThat(result.output()).contains("fsa " + version);
    }

    @Test
    @Timeout(120)
    void helpOptionEndsWithExitCodeZero() throws IOException, InterruptedException {
        ProcessResult result = runJar("--help");

        assertThat(result.exitCode()).isZero();
        assertThat(result.output()).contains("analyze", "report", "suggest-entrypoints");
    }

    private static boolean isAllowedPlace(String name) {
        if (name.startsWith("BOOT-INF/classes/")
                || name.startsWith("BOOT-INF/lib/")
                || name.equals("BOOT-INF/classpath.idx")
                || name.equals("BOOT-INF/layers.idx")
                || name.startsWith(LOADER_ROOT)
                || name.startsWith("META-INF/")) {
            return true;
        }
        // 5つの場所へ至るディレクトリの項目だけを許す
        return name.endsWith("/") && (name.equals("BOOT-INF/") || LOADER_ROOT.startsWith(name));
    }

    /** guava の jar の名前から版を読み、脆弱性が直った版（33.7.2 以上）かどうかを返す。版を読めない名前は {@code false}。 */
    static boolean isPatchedGuavaJar(String fileName) {
        Matcher matcher = GUAVA_JAR.matcher(fileName);
        if (!matcher.matches()) {
            return false;
        }
        int[] version = {
            Integer.parseInt(matcher.group(1)),
            Integer.parseInt(matcher.group(2)),
            matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3))
        };
        return Arrays.compare(version, FIRST_PATCHED_GUAVA) >= 0;
    }

    private static List<String[]> allowlistRows() throws IOException {
        List<String> lines = Files.readAllLines(
                projectDir.resolve("gradle/runtime-dependency-allowlist.csv"), StandardCharsets.UTF_8);
        List<String[]> rows = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            if (!line.isBlank()) {
                rows.add(COMMA.split(line, -1));
            }
        }
        return rows;
    }

    private static byte[] entryBytes(String name) throws IOException {
        try (JarFile jar = new JarFile(bootJar.toFile())) {
            JarEntry entry = jar.getJarEntry(name);
            assertThat(entry).as(name).isNotNull();
            try (InputStream in = jar.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    private static ProcessResult runJar(String option) throws IOException, InterruptedException {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Process process = new ProcessBuilder(java.toString(), "-jar", bootJar.toString(), option)
                .redirectErrorStream(true)
                .start();
        process.getOutputStream().close();
        byte[] output;
        try (InputStream in = process.getInputStream()) {
            output = in.readAllBytes();
        }
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new AssertionError("java -jar " + option + " が 60 秒で終わりません");
        }
        return new ProcessResult(process.exitValue(), new String(output, StandardCharsets.UTF_8));
    }

    private static String requiredProperty(String name) {
        String value = System.getProperty(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("システムプロパティ " + name + " がありません。./gradlew bootJarTest で動かしてください");
        }
        return value;
    }

    private record ProcessResult(int exitCode, String output) {}
}
