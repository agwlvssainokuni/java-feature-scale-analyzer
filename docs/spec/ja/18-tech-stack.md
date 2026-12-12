# 18. 技術の選択

[目次](00-README.md)

この章は、fsa を作る言語・実行環境・ビルドの道具・同梱するライブラリと版、ビルドの時だけ使う道具、依存の固定、ライセンスの確かめ方、脆弱性への方針を定める。部品の構成は [部品の構成と設計の判断](17-architecture.md)、道具の使い方（整形・静的解析・テスト・CI）は [開発の約束とテスト](19-development.md)、配布物の作り方は [リリースと配布](20-release.md) で定める。

## 18.1 言語と実行環境

| 項目 | 選んだもの |
|---|---|
| 言語 | Java 25 |
| コンパイル | Gradle の toolchain で Java 25 に固定し、`options.release = 25`。ソースの文字コードは `options.encoding = "UTF-8"`。`-Werror` と `-Xlint:all,-processing,-serial` で警告をすべて誤りにする |
| 構文解析の言語の水準 | JavaParser の `ParserConfiguration.LanguageLevel.JAVA_25` |
| 利用者の実行環境 | Java 25 の実行環境（JRE または JDK）。`java -jar` で起動する |
| 実行時の通信 | 行わない（[機能以外の要件](16-non-functional.md)） |

## 18.2 ビルド

| 項目 | 選んだもの |
|---|---|
| ビルドの道具 | Gradle（Kotlin DSL）。ルートのプロジェクトは 1 つ（`rootProject.name = "feature-scale-analyzer"`、`group = "cherry.fsa"`） |
| Gradle Wrapper | 9.9.4。`gradlew`・`gradlew.bat`・Wrapper の jar をリポジトリに入れる |
| Wrapper の固定 | `gradle/wrapper/gradle-wrapper.properties` に `distributionUrl=https\://services.gradle.org/distributions/gradle-9.9.4-bin.zip`、公式の `distributionSha256Sum=b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b`、`validateDistributionUrl=true` を書く |
| 依存の版の置き場 | Version Catalog（`gradle/libs.versions.toml`）。版はすべてここに書く |
| ビルドの補助 | `buildSrc`（Kotlin）。NOTICE とライセンスの表記を組み立てる純粋な関数（`cherry.fsa.notice`）とそのテストを置く。`buildSrc/settings.gradle.kts` は本体と同じ Version Catalog（`../gradle/libs.versions.toml`）を読む |
| 依存の取得先 | Maven Central（`buildSrc` はあわせて Gradle Plugin Portal） |

- Wrapper の jar と `gradlew`・`gradlew.bat` は `./gradlew wrapper --gradle-version <版> --gradle-distribution-sha256-sum <公式の値>` で作り、手で書かない。Wrapper の jar の SHA-256 も公式の値と比べる。
- Spring Boot の依存の管理（BOM、`spring-boot-dependencies`）に乗るもの（Jackson・Logback・SLF4J・JUnit・AssertJ など）は、Version Catalog に版を書かず、BOM の版に従う。BOM が管理しないもの（picocli・JavaParser・guava など）は Version Catalog に版を書く。

## 18.3 同梱するライブラリ

配布物（実行可能 JAR）に入れるライブラリを次の表とする。直接の依存は `build.gradle.kts` の `implementation` に書き、版は 18.2 の決まりで決める。

| ライブラリ | 版 | 用途 | 選んだライセンス | 選んだ理由 |
|---|---|---|---|---|
| Spring Boot（`spring-boot-starter`、Web なし） | 4.2.0 | アプリケーションの土台、部品の登録、ログの切り替え、終了コード | Apache-2.0 | 部品の組み立てと終了の仕組みを自前で作らずに済む（[ADR-010](17-architecture.md)） |
| picocli・picocli-spring-boot-starter | 4.7.7 | サブコマンドと引数の解釈、`--help`・`--version`、引数の検証 | Apache-2.0 | サブコマンドと検証を持ち、`PicocliSpringFactory` で Spring とつなげる |
| JavaParser（`javaparser-core`） | 3.28.2 | Java ソースの構文解析（言語の水準 `JAVA_25`） | Apache-2.0（LGPL-3.0 OR Apache-2.0 から） | Java 25 の構文を読め、同梱できる（[ADR-011](17-architecture.md)） |
| JavaParser の symbol solver（`javaparser-symbol-solver-core`） | 3.28.2（`javaparser-core` と同じ版） | 呼び出し先の型の解決 | Apache-2.0（LGPL-3.0 OR Apache-2.0 から） | 構文木と同じ作者の型の解決の部品で、ラムダ・ジェネリクスも解決できる（[ADR-012](17-architecture.md)） |
| Jackson 3（`tools.jackson.core:jackson-databind`） | 3.1.8（Spring Boot の BOM） | JSON の読み込み、json・jsonl の書き出し | Apache-2.0 | YAML・CSV の拡張と同じ API で扱える |
| Jackson 3（`tools.jackson.dataformat:jackson-dataformat-yaml`） | 3.1.8（BOM） | YAML の読み込みと書き出し | Apache-2.0 | 同上 |
| Jackson 3（`tools.jackson.dataformat:jackson-dataformat-csv`） | 3.1.8（BOM） | 基盤コード定義の CSV の読み込み、結果の csv の書き出し | Apache-2.0 | 同上 |
| guava | 33.8.0-jre | symbol solver の推移的な依存 | Apache-2.0 | JavaParser の pom が求める 33.6.0-jre ではなく、脆弱性 GHSA-xxph-c9ww-hj94 が直った版以上を constraints で使う（18.5・18.7） |

推移的な依存として、次のものも同梱する（版は `gradle.lockfile` で固定する。18.5）。

| ライブラリ | 版 | 入る理由 | 選んだライセンス |
|---|---|---|---|
| Spring Framework（`spring-core`・`spring-beans`・`spring-context`・`spring-aop`・`spring-expression`） | 7.1.0 | Spring Boot | Apache-2.0 |
| `spring-boot`・`spring-boot-autoconfigure`・`spring-boot-starter-logging` | 4.2.0 | Spring Boot | Apache-2.0 |
| `spring-boot-loader` | 4.2.0（Spring Boot と同じ） | 実行可能 JAR の起動の部品。JAR の根（`org/springframework/boot/loader/**`）に入り、`BOOT-INF/lib` には入らない | Apache-2.0 |
| Logback（`logback-classic`・`logback-core`） | 1.6.6 | Spring Boot の既定のログ | EPL-2.0（EPL-2.0 OR LGPL-2.1-only から） |
| SLF4J（`slf4j-api`・`jul-to-slf4j`） | 2.0.20 | ログの API | MIT |
| `log4j-api`・`log4j-to-slf4j` | 2.26.1 | Spring Boot のログの橋渡し | Apache-2.0 |
| `jakarta.annotation-api` | 3.0.0 | Spring Boot | EPL-2.0（EPL-2.0 OR GPL-2.0-with-classpath-exception から） |
| `commons-logging` | 1.4.0 | Spring Framework | Apache-2.0 |
| `micrometer-commons`・`micrometer-observation` | 1.18.0 | Spring Framework | Apache-2.0 |
| `jspecify` | 1.0.1 | Spring Framework | Apache-2.0 |
| `org.yaml:snakeyaml` | 2.7 | Spring Boot | Apache-2.0 |
| `org.snakeyaml:snakeyaml-engine` | 3.0.1 | jackson-dataformat-yaml | Apache-2.0 |
| `jackson-core` | 3.1.8 | Jackson 3 | Apache-2.0 |
| `com.fasterxml.jackson.core:jackson-annotations` | 2.21 | Jackson 3 | Apache-2.0 |
| `javassist` | 3.31.0-GA | symbol solver（依存 JAR のクラスファイルのバイト列を読む） | Apache-2.0（MPL-1.1 OR LGPL-2.1-or-later OR Apache-2.0 から） |
| `failureaccess`・`listenablefuture`（中身のない JAR） | 1.0.3・9999.0-empty-to-avoid-conflict-with-guava | guava | Apache-2.0 |
| `error_prone_annotations` | 2.52.0 | guava（アノテーションだけ） | Apache-2.0 |
| `j2objc-annotations` | 3.1 | guava（アノテーションだけ） | Apache-2.0 |
| `checker-qual` | 3.55.1 | symbol solver（アノテーションだけ） | MIT |

- ライブラリの使い方の決まり：
  - YAML の読み込みでは、snakeyaml-engine の `LoadSettings` を `setCodePointLimit(10 * 1024 * 1024)` で作って渡し、3 MB を超える YAML も読めるようにする。アンカーとタグは `YAMLParser` を小さく継承して snakeyaml-engine の出来事を 1 つずつ確かめ、重複キーは Jackson の既定の検出を切って自前で集める（[入力の形式](06-inputs.md)）。
  - JSON・YAML の位置（行・列）つきの読み込みは、Jackson の字句の読み込み（`JsonParser`）から自前で木（`DocumentNode`）を組み立てる。
  - Jackson の default typing と `@JsonTypeInfo` は使わない。
  - 出力の digest の並べ替えには Jackson の `ORDER_MAP_ENTRIES_BY_KEYS`・`SORT_PROPERTIES_ALPHABETICALLY` を使う。
  - ログは Logback を `logback-spring.xml` で標準エラーの出力先だけにして使う。既定の水準は「出さない」（`logging.level.root: "OFF"`）とし、`--verbose` のときだけ `cherry.fsa` を DEBUG、ほかを WARN にする。
  - Spring Boot の設定は `application.yml` に書き、`spring.main.web-application-type: none`・`banner-mode: "off"`・`log-startup-info: false` とする。

### 18.3.1 標準ライブラリと自前で済ませるもの

次のものはライブラリを足さず、Java の標準ライブラリか自前の小さな実装で作る。

| 対象 | 選んだもの | ライブラリを使わない理由 |
|---|---|---|
| 分数 | `core.Fraction`（`java.math.BigInteger`） | 標準ライブラリで足りる。`double` は誤差で整合が崩れる（[ADR-020](17-architecture.md)） |
| 文字コード | 標準ライブラリの UTF-8 のデコーダ（不正なバイトを置き換える設定） | 標準ライブラリで足りる |
| `pom.xml` の読み込み | JDK の StAX（`javax.xml.stream.XMLInputFactory`） | DOM や Maven のモデルのライブラリは要らない |
| `settings.gradle(.kts)` の読み取り | 自前の字句の読み取り | Gradle Tooling API は Gradle を起動し、通信が起きうる |
| glob | 自前で正規表現に変換（`core.Glob`） | 3 つの OS で同じ結果にするため、`/` 区切りの相対パスに当てる自前の規則にする。JDK の `FileSystem.getPathMatcher` と glob のライブラリは使わない（[ADR-021](17-architecture.md)） |
| md の書き出し | 自前（`StringBuilder`） | Markdown のライブラリは要らない |
| digest | JDK の `MessageDigest`（SHA-256） | 標準ライブラリで足りる |
| アノテーションの属性（`suggest-entrypoints` の説明のパス） | JavaParser の構文木から文字列のリテラルだけを読む | 型の解決の部品は要らない |
| 実行可能 JAR | Spring Boot の Gradle プラグインの `bootJar` | shadow などのプラグインは要らない |
| NOTICE とライセンスの本文 | `build.gradle.kts` の自前のタスクと `buildSrc` の Kotlin の純粋な関数 | 外部のライセンスのプラグインを使わず、組み立ての規則をテストできる |

## 18.4 ビルドの時だけ使う道具

次のものは配布物に入れない。そのため、同梱するライブラリのライセンスの制約（18.6）の対象外とする。

| 道具 | 版 | 用途 |
|---|---|---|
| Gradle（Wrapper） | 9.9.4 | ビルド |
| Spring Boot の Gradle プラグイン（`org.springframework.boot`） | 4.2.0 | 実行可能 JAR（`bootJar`）を作る |
| Spotless（`com.diffplug.spotless`） | 8.12.0 | 整形とライセンスヘッダーの確かめ |
| palantir-java-format | 2.103.0 | Java の整形の規則 |
| Error Prone（`error_prone_core`） | 2.53.0 | コンパイル時の静的解析 |
| Error Prone の Gradle プラグイン（`net.ltgt.errorprone`） | 5.2.0 | Error Prone をコンパイルにつなぐ |
| NullAway（`com.uber.nullaway:nullaway`） | 0.14.4 | main のコンパイルで null の誤りを見つける Error Prone のプラグイン（MIT） |
| JaCoCo | 0.8.16 | 行カバレッジの計測 |
| JUnit Jupiter（`junit-jupiter`・`junit-platform-launcher`） | Spring Boot 4.2.0 の BOM（6.1.3） | テスト |
| AssertJ（`assertj-core`） | BOM（3.27.7） | テストの確かめ |
| ArchUnit | 1.5.1 | 部品の境界とネットワークの禁止のテスト |
| `spring-boot-test` | BOM（4.2.0） | 起動のテスト |
| cloc | 2.12 | 行の分類を比べる相手（テストの時だけ） |
| commons-lang3 | 3.22.0 | Spring Boot の Gradle プラグインが `commons-compress` を経て持ち込む、ビルドスクリプトのクラスパスの依存（18.7） |

- 整形は Spotless で palantir-java-format を当てる。静的解析は Error Prone（と、そのプラグインの NullAway）だけをコンパイル時に有効にし、Checkstyle と SpotBugs は入れない。
- NullAway は `errorprone` の構成に入れ、`runtimeClasspath` には入らない。配布物と同梱するライブラリの一覧・`NOTICE` は変わらない。
- null の注釈（`@NullMarked`・`@Nullable`）の JSpecify（`org.jspecify:jspecify`）は、コンパイルの時だけ `compileOnly` で直接宣言し、版は配布物に推移的に入っている版（18.3 の表の 1.0.1。Spring Framework を通じて入る）とそろえる。実行時は推移的に入ったものを使い、直接の宣言で配布物の中身は変わらない。
- cloc は CI の Linux のジョブで、版と SHA-256（`621592d34f835ef178115a1643f15ebc8e73ec1d47b5484c46376fc15b78f03e`）を固定して入れる。cloc のない環境のために、事前に保存した cloc の結果（`src/test/resources/cloc/expected.csv`。1 行目に cloc の版）も持ち、それと比べる。cloc の版を上げるときは `expected.csv` を作り直し、両方を同時に直す。
- 道具の使い方とテストの決まりは [開発の約束とテスト](19-development.md) で定める。

## 18.5 依存の固定

- 配布物の依存（`runtimeClasspath`）と、JAR の根に入る起動の部品の専用の設定 `bootLoader`（`spring-boot-loader` だけを解決する）は、推移的な依存を含めて Gradle の依存のロック（`resolutionStrategy.activateDependencyLocking()`）で固定する。ロックファイル `gradle.lockfile` と `settings-gradle.lockfile` をリポジトリに入れる。
- ロックファイルは `./gradlew :dependencies --write-locks`（または `--update-locks`）で作り直し、手で書かない。
- テスト・Error Prone（NullAway を含む）・プラグイン・`buildSrc` の依存はロックの対象にしない。
- 推移的な依存の版を上げるときは、直接の依存の宣言は変えず、依存の制約（`constraints`）に理由（`because`）を付けて上げる。版は Version Catalog に書く。

```kotlin
dependencies {
    constraints {
        implementation(libs.guava) {
            because("GHSA-xxph-c9ww-hj94 の対策（同梱）")
        }
    }
}
```

## 18.6 ライセンスの確かめ

### 18.6.1 決まり

- fsa 自身は Apache License 2.0 で公開・配布する。
- 配布物に含めるライブラリは、Apache License 2.0 と互換のあるライセンスのものだけを選び、採用の前にライセンスを確かめる。ビルドの時だけ使う道具は対象外とする。
- 選んでよいライセンスは `Apache-2.0`・`EPL-2.0`・`MIT` の 3 つとし（`buildSrc` の `Allowlist.ALLOWED_LICENSES`）、それぞれの本文を `gradle/licenses/<ライセンス>.txt` に置く。
- 複数のライセンスから選べる依存は、Apache-2.0 の側があればそれを選ぶ（JavaParser・symbol solver・javassist）。Apache-2.0 の側がなければ EPL-2.0 の側を選ぶ（Logback・jakarta.annotation-api）。EPL-2.0 の依存は変更せずに同梱し、NOTICE に書く。MIT の依存は互換ありとして同梱し、NOTICE に書く。
- Apache-2.0 と互換のないライセンスの依存が入るなら採用しない。

### 18.6.2 許可した一覧

同梱する依存は、許可した一覧 `gradle/runtime-dependency-allowlist.csv` に 1 行ずつ記録する。列は次のとおり。

| 列 | 中身 |
|---|---|
| `module` | `group:artifact` |
| `version` | 版 |
| `license` | 依存が示すライセンス（複数なら `OR` でつなぐ） |
| `chosenLicense` | 選んだライセンス（18.6.1 の 3 つのどれか） |
| `networkCapable` | 通信の機能を持つか（`yes`／`no` と、その説明と使わない手立て） |
| `conditions` | 同梱の条件（変更しない・NOTICE に書く など） |
| `checkedAt` | 確かめた日 |

一覧は 39 行とし、選んだライセンスは Apache-2.0 が 33、EPL-2.0 が 3、MIT が 3 である。`networkCapable` が `yes` の 7 つは、その機能を使わない・設定で無効にする・ArchUnit で参照を禁じる条件つきで同梱する。

| 依存 | 通信の機能 | 使わない手立て |
|---|---|---|
| `logback-classic`・`logback-core` | 遠隔の出力先（SocketAppender・SMTPAppender など） | `logback-spring.xml` で標準エラーの出力先だけを使う |
| `guava` | `com.google.common.io.Resources` が URL を読む | 使わない。`com.google.common.net` と合わせて ArchUnit で禁じる |
| `spring-boot` | Web サーバーの起動の仕組み | Web の種類を「なし」に固定し、Web のスターターを入れない |
| `spring-boot-autoconfigure` | 通信する部品の自動設定 | 自動設定を有効にしない |
| `spring-context` | JNDI・RMI の連携 | 使わない。自分たちのコードからの参照を ArchUnit で禁じる |
| `spring-core` | URL の資源を読む仕組み | クラスパスの中だけを読む |

### 18.6.3 ビルドでの確かめ

`./gradlew check` に次のタスクを含め、どれかが失敗すればビルドを止める。

| タスク | 確かめること |
|---|---|
| `checkRuntimeDependencyAllowlist` | `runtimeClasspath` の依存がすべて一覧にあり、版が一致し、`chosenLicense` が空でない。一覧の見出しと列の数も確かめる。一覧にあって使っていない依存は警告する |
| `generateNotice`・`checkNotice` | 一覧と解決した依存（`runtimeClasspath` と `bootLoader`）の pom・jar から NOTICE を作り、リポジトリの `NOTICE` とバイト列で一致することを確かめる |
| `collectThirdPartyLicenses` | 依存の jar の中の告知のファイル（1 つ 1 MB まで）と選んだライセンスの本文を、JAR の `META-INF/licenses/` に入れる形で集める |
| `bootJarTest` | 実行可能 JAR の中身（`BOOT-INF/lib` と一覧の一致、`LICENSE` と `NOTICE`、同梱の guava の版など）を確かめる |

- `NOTICE` は UTF-8（BOM なし）・LF で、依存を座標の辞書順に並べ、依存ごとに名前・選んだライセンス（選んだ元）・ライセンスの本文の場所・ソースの場所・写した告知のファイルを書く。
- 配布物の依存の版は、一覧・`NOTICE`・JAR の中身の 3 か所で照らす。一覧・`NOTICE` は、版を上げるのと同じ変更で直す。
- 実行可能 JAR には Spring Boot の jarmode の道具（`spring-boot-jarmode-tools`）を入れない（`includeTools = false`）。同梱物を一覧のものだけに保つためである。

### 18.6.4 依存を足す・版を上げるとき

1. 新しい依存か版の jar の `META-INF`（LICENSE、MANIFEST の `Bundle-License`）と、pom（なければ親の pom）の `<licenses>` で、Apache-2.0 との互換を確かめる。推移的な依存が増えたときも同じにする。
2. 一覧の版・ライセンス・選んだライセンス・`networkCapable`・`checkedAt` を書く。
3. `./gradlew generateNotice` の結果で `NOTICE` を書き直す。
4. 互換のないライセンスなら採用しない。

## 18.7 脆弱性への方針

- 同梱するライブラリの脆弱性は、直った最初の版を下限とし、その版以上を使う。より新しい版は、Dependabot の知らせで取り込む。
- 版を上げると一緒に変わる推移的な依存（guava 33.8.0-jre では `error_prone_annotations` が 2.52.0 になる）は、解決の結果どおりに受け入れ、ほかの依存の版は変えない。
- 推移的な依存は、直接の依存の宣言を変えず、`constraints` で上げる（18.5）。同梱の guava は、GHSA-xxph-c9ww-hj94 が直った最初の版 33.7.2-jre を下限とし（使う版は 18.3 の表のとおり）、配布する JAR の guava が下限以上（33.7.2 以上）であることを `bootJarTest` で確かめる。
- 配布物に入らないビルドの時だけの依存の脆弱性も、入り口の設定（`buildEnvironment`・`dependencyInsight` で突き止める）で直った版以上へ上げる。ビルドスクリプトのクラスパスの commons-lang3 は、GHSA-j288-q9x7-2f5v が直った版以上（18.4 の表の 3.22.0）を、次のように使う。より新しい版は、Dependabot の知らせで取り込む。配布物の依存の一覧と `NOTICE` は変わらない。

```kotlin
buildscript {
    dependencies {
        constraints {
            classpath(libs.commons.lang3) {
                because("GHSA-j288-q9x7-2f5v の対策（ビルドの時だけ）")
            }
        }
    }
}
```

- ビルドの時だけの依存で、上げると道具が壊れるときだけは、配布物に入らない証跡（`runtimeClasspath` と `bootLoader` の `dependencyInsight` が「見つからない」こと、入り口の設定の名前と出力、`unzip -l` で JAR の `BOOT-INF/lib` にないこと）をそろえ、警告を「使っていない」として閉じる。
- 依存の更新は Dependabot で週 1 回 pull request で知らせる（`gradle` と `github-actions`、開く数の上限は各 5、コミットのメッセージの前置き「依存の更新」「Actions の更新」）。取り込むかどうかは開発者が決める。
- CI の `dependency-submission` のジョブ（`gradle/actions/dependency-submission`）で、ビルド全体（プラグインのクラスパスを含む）の依存の一覧を GitHub の依存グラフへ送り、既知の脆弱性の警告（Dependabot alerts）を受け取る。送るのは依存の一覧だけで、解析の対象のコードや解析の結果は送らない。このジョブは `main` への push のときだけ動かし、書き込みの権限（`contents: write`）はこのジョブにだけ与える。
- リリースの前提として、`dependency-submission` の成功の後に、開いた Dependabot alerts が 0 件（`gh api repos/{owner}/{repo}/dependabot/alerts?state=open`）であることを確かめる（[リリースと配布](20-release.md)）。
- GitHub Actions は、すべてコミットの SHA（40 桁）で固定し、版のコメントを付ける。SHA が公式のリポジトリの版のタグを指すことを `gh api`（`repos/<owner>/<action>/git/ref/tags/<tag>`）で確かめる。メジャーの版を上げるときは公式のリリースノートを読み、入力・出力・既定の動きの変化がワークフローの使い方に影響しないことを確かめる。
- 成果物の受け渡しの Actions は、`actions/upload-artifact` v7.0.2（`cf430e030ddbb5b0abf93d22962f4752f3646cd9`）と `actions/download-artifact` v8.0.2（`9000827ccba6bdab643e8b6fd33ac0654aef8333`）とする。upload と download は同じメジャーにそろえるのを原則とし、片方の新しいメジャーがまだないときは、リリースノートで組み合わせに影響がないことを確かめたうえで混ぜてよい。

## 18.8 採らなかった技術

| 対象 | 採らなかったもの | 理由 |
|---|---|---|
| 構文解析 | javac の構文木の API | 利用者に JDK が要り、API が低い水準である |
| 構文解析 | Eclipse JDT | EPL-2.0 で、同梱に注意が要る |
| 構文解析 | Spoon | JavaParser が Java 25 に対応できないときの代わりの候補にとどめる |
| 引数の解釈 | Spring Boot の `ApplicationArguments` だけ | サブコマンド・`--help`・検証がない |
| ログ | Log4j2 への差し替え | Spring Boot の既定の Logback で足り、同梱物を増やさない |
| 整形 | google-java-format、自動整形なし | palantir-java-format を選ぶ |
| 静的解析 | Checkstyle・SpotBugs | Error Prone だけで足りる |
| 実行可能 JAR | shadow などのプラグイン | Spring Boot の `bootJar` で足りる |
| ライセンスの表記 | 外部のライセンスのプラグイン | 自前のタスクと `buildSrc` の関数で作り、テストする |
| ビルド定義の読み取り | Gradle Tooling API、Maven のモデルのライブラリ | Gradle を起動して通信が起きうる／StAX で足りる |
| ライセンスの制約 | ビルドの時だけの道具も Apache-2.0 互換に限る | 配布物に入らないので、制約の目的に関係しない |
