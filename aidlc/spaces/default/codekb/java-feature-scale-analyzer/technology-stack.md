# 技術の構成

## 言語と実行環境

| 項目 | 版 | 出どころ |
|---|---|---|
| Java | 25（toolchain・`options.release = 25`） | `build.gradle.kts` |
| Kotlin（buildSrc、`kotlin-dsl`） | Gradle に同梱のもの | `buildSrc/build.gradle.kts` |
| Gradle | 9.9.0（Wrapper、Kotlin DSL） | `gradle/wrapper/gradle-wrapper.properties` |
| CI の JDK | Temurin 25 | `.github/workflows/*.yml` |

## 配布物に含まれるもの（実行時）

直接の依存だけを書きます。推移的なものを含む同梱物の全体と版は `dependencies.md` に一度だけまとめています。

| ライブラリ | 版 | 用途 |
|---|---|---|
| Spring Boot（`spring-boot-starter`、BOM `spring-boot-dependencies`） | 4.2.0 | 起動と DI（Web なし） |
| picocli ／ picocli-spring-boot-starter | 4.7.7 | CLI |
| JavaParser core | 3.28.2 | 構文解析（Java 25） |
| JavaParser symbol-solver-core | 3.28.2 | 型の解決（推移的に guava 33.6.0-jre・javassist 3.31.0-GA・checker-qual 3.55.1） |
| Jackson 3 databind ／ dataformat-yaml ／ dataformat-csv（`tools.jackson`） | 3.1.8（BOM） | 定義ファイル・中間データ・出力 |
| Logback ／ SLF4J（starter-logging 経由） | 1.6.6 ／ 2.0.20（BOM） | 標準エラーだけのログ（既定は出さない） |
| Spring Boot loader | 4.2.0 | 実行可能 JAR の起動の部品（JAR の根） |

## ビルドの時だけ使うもの（配布物に含まれない）

| 道具 | 版 | 用途 |
|---|---|---|
| Spring Boot Gradle プラグイン | 4.2.0 | `bootJar` |
| Spotless | 8.12.0 | 整形の確かめとライセンスヘッダー |
| palantir-java-format | 2.103.0 | Java の整形 |
| Error Prone（`error_prone_core`） ／ プラグイン `net.ltgt.errorprone` | 2.53.0 ／ 5.2.0 | コンパイル時の静的解析（違反で失敗） |
| JaCoCo | 0.8.16 | 行カバレッジ 80% の下限 |
| cloc（CI の Linux だけ、SHA-256 で固定） | 2.12 | 行の分類の比較 |

## テストの時だけ使うもの

| ライブラリ | 版 |
|---|---|
| JUnit Jupiter ／ junit-platform-launcher | BOM（Spring Boot 4.2.0） |
| AssertJ | BOM |
| spring-boot-test | BOM |
| ArchUnit | 1.5.1 |

## 版の置き場

- 版は `gradle/libs.versions.toml` にまとめる。Spring Boot の BOM が管理するもの（Jackson・Logback・SLF4J・JUnit・AssertJ など）は版を書かない。
- `buildSrc` も同じ Version Catalog を読む（`buildSrc/settings.gradle.kts`）。
- **guava は Version Catalog にも BOM にもない**。版は JavaParser の親 pom（javaparser-parent 3.28.2）の dependencyManagement が 33.6.0-jre に決める。
