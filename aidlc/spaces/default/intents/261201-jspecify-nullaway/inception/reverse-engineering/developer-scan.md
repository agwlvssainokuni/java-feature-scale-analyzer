## Developer Code Scan Results

intent `jspecify-nullaway`（scope refactor、深さ Minimal）の焦点の走査。先頭のコミット `aebd39e6b5b7a1d6a75e38c1e0bc352b493db1b6`（版 0.1.5）。ビルド・テスト・プログラムは動かしていない（コンパイルもしていない）。件数はソースの文字列の検索と要所の通読から見積もったもので、NullAway の実際の報告の数ではない。

### Scan Coverage
- **Analyzed deeply**:
  - build.gradle.kts
  - gradle/libs.versions.toml
  - buildSrc/build.gradle.kts
  - buildSrc/settings.gradle.kts
  - src/main/java/（14 パッケージ・150 ファイル・22,519 行。null の扱いの観点で、全ファイルを対象に null の書き方を検索し、`cli`・`callgraph`・`definition`・`core` の該当箇所を通読した）
- **Skimmed only**:
  - buildSrc/src/（Kotlin のファイルの一覧だけ。`cherry.fsa.notice` の 6 ファイルとテスト 5 ファイル）
  - gradle.lockfile（jspecify・guava・error_prone_annotations・checker-qual の行だけ）
  - gradle/runtime-dependency-allowlist.csv（同じ 4 つの行だけ）
  - settings.gradle.kts
  - src/main/resources/（ファイル名だけ）
  - src/test/java/cherry/fsa/ArchitectureRulesTest.java（`coreAndAllocationArePureJava` などの規則の部分だけ）
- **Left out**:
  - build/
  - .gradle/
  - buildSrc/build/
  - buildSrc/.gradle/
  - fsa-out/
  - .idea/
  - AI-DLC の導入物（.claude/ と aidlc/。既存の codekb を読むのを除く）

### Packages Found
- `cherry.fsa.app` — 起動と Bean の登録 — Java — 4 ファイル・373 行
- `cherry.fsa.cli` — コマンドと設定の解決 — Java — 13 ファイル・2,677 行
- `cherry.fsa.core` — 共通のモデル・例外 — Java — 25 ファイル・1,916 行
- `cherry.fsa.scan` — モジュールと対象ファイル — Java — 9 ファイル・1,245 行
- `cherry.fsa.linecount` — 行の分類 — Java — 3 ファイル・425 行
- `cherry.fsa.structure` — 構文解析と構造 — Java — 13 ファイル・1,904 行
- `cherry.fsa.callgraph` — 呼び出しの解決 — Java — 17 ファイル・4,135 行
- `cherry.fsa.reach` — 到達 — Java — 6 ファイル・579 行
- `cherry.fsa.definition` — 定義ファイルの読み込み — Java — 10 ファイル・1,677 行
- `cherry.fsa.allocation` — 按分 — Java — 9 ファイル・1,105 行
- `cherry.fsa.run` — 実行のディレクトリと中間データ — Java — 12 ファイル・2,841 行
- `cherry.fsa.report` — 出力 — Java — 12 ファイル・1,503 行
- `cherry.fsa.messages` — 文言 — Java — 6 ファイル・638 行
- `cherry.fsa.suggest` — エントリポイントの候補 — Java — 11 ファイル・1,501 行
- **package-info.java は 1 つもない**（`find src/main/java -name package-info.java` が空）。`cherry.fsa` の直下にファイルはなく、入れ子のパッケージもない。`@NullMarked` を置く先は上の 14 パッケージ。

### Build System
- **Type**: Gradle 9.9.2（Kotlin DSL、Wrapper）。toolchain と `options.release` は Java 25。
- **Config Files**: `build.gradle.kts`、`settings.gradle.kts`、`gradle/libs.versions.toml`、`buildSrc/build.gradle.kts`、`buildSrc/settings.gradle.kts`、`gradle.lockfile`、`gradle/runtime-dependency-allowlist.csv`
- **Build Dependencies**: 本体 → buildSrc（`cherry.fsa.notice` の関数を `generateNotice` などが呼ぶ）。buildSrc は本体と同じ Version Catalog を読む（`buildSrc/settings.gradle.kts:5-11`）。
- **Error Prone の設定**（`build.gradle.kts`）：
  - プラグイン `net.ltgt.errorprone` 5.2.0（`libs.versions.toml:11`、`build.gradle.kts:22`）、`errorprone(libs.errorprone.core)` で `error_prone_core` 2.53.0（59 行、toml 10 行）。プラグインの `errorprone` の設定に入るものはこの 1 つだけで、NullAway はない。
  - `tasks.withType<JavaCompile>().configureEach`（414〜422 行）で `-Werror -Xlint:all,-processing,-serial` と `options.errorprone { disableWarningsInGeneratedCode = true }`。**compileJava と compileTestJava の両方に同じ設定が当たる**。チェックごとの重さの指定（`check(...)`・`option(...)`）は今はない。
  - `-Werror` があるので、NullAway を WARN にしてもビルドは失敗する。
- **依存の構成**（38〜68 行）：同梱は `implementation`（Spring Boot の BOM・starter、picocli 2 つ、javaparser-core・symbol-solver-core、Jackson 3 の databind・yaml・csv）と、guava の版を上げる `constraints`（51〜56 行）。`compileOnly` と `annotationProcessor` の宣言はない。テストは `testImplementation`／`testRuntimeOnly`。ビルドスクリプトのクラスパスは `buildscript { constraints }` で commons-lang3（7〜15 行）。
- **lockfile と許可した一覧**：`runtimeClasspath` と `bootLoader` だけに `activateDependencyLocking()`（113〜124 行）。`gradle.lockfile` の行はすべて `=runtimeClasspath`（bootLoader の行を除く）で、compileClasspath・`errorprone`・テストはロックしない。`checkRuntimeDependencyAllowlist`（131〜174 行）が runtimeClasspath の全座標と一覧の版を照らし、`generateNotice`（252〜281 行）と `checkNotice`（315〜332 行）が NOTICE を作って比べ、`bootJarTest`（358〜394 行）が JAR の中身を一覧と比べる。
- **buildSrc の役割**：NOTICE とライセンスの表記を組み立てる純粋な Kotlin の関数（Gradle の型に依存しない）とそのテスト。`kotlin-dsl` と Spotless（ヘッダーだけ）を使い、`jar` の後に `check` を続けて動かす（`buildSrc/build.gradle.kts:28-30`）。Error Prone は当たらない。NullAway の導入では触らない。
- **Spotless**（432〜445 行）：`src/main/java/**/*.java` に palantir-java-format とライセンスヘッダー。新しい `package-info.java` も対象になり、ヘッダー（Copyright 2026 agwlvssainokuni）と整形が要る。
- **JaCoCo**：行カバレッジ 80%。`package-info.java` は実行する行を持たないので数に影響しない。

### APIs Discovered
- CLI（picocli）— `cherry.fsa.cli` — 4 コマンド（`fsa`・`analyze`・`report`・`suggest-entrypoints`）。今回の範囲では `@Option` のフィールドの null の扱いだけを見た（下の「Technical Debt Signals」の A）。

### Frameworks & Libraries
- JSpecify — 1.0.1 — 推移的に同梱済み（`gradle.lockfile:25` `org.jspecify:jspecify:1.0.1=runtimeClasspath`、許可した一覧 22 行、Apache-2.0、`checkedAt` 2026-11-28）。Version Catalog と `build.gradle.kts` には宣言がない。入る経路は Spring（と guava）。compileClasspath に載るかは lockfile からは分からない（compileClasspath はロックしない）。本体のコードは今 `org.jspecify` を import していない（`grep` で 0 件）。
- NullAway — なし（Version Catalog にも `errorprone(...)` にもない）。
- Error Prone — 2.53.0 ／ プラグイン 5.2.0 — コンパイル時の静的解析。
- 同梱の推移的な依存の版（0.1.5 の時点、`gradle.lockfile`）：guava 33.8.0-jre（12 行）、error_prone_annotations 2.52.0（10 行）、checker-qual 3.55.1（23 行）。Version Catalog は `guava = "33.8.0-jre"`（9 行）、`commons-lang3 = "3.22.0"`（17 行）。`build.gradle.kts:26` は `version = "0.1.5"`。
- 注釈のついたライブラリ：Spring Framework 7 ／ Spring Boot 4 は JSpecify で注釈されている（Spring の慣行による。本体の `app` が使う API は少ない）。JavaParser・picocli・Jackson 3 には `org.jspecify` の注釈がない前提で扱う（NullAway は注釈のないコードの戻り値を null でないとみなす）。guava は本体から import しない。

### Test Coverage
- **Test Directories**: `src/test/java/cherry/fsa/`（今回は `ArchitectureRulesTest` だけを浅く見た）
- **Test Frameworks**: JUnit Jupiter、AssertJ、ArchUnit 1.5.1、spring-boot-test
- **Coverage Config**: present（JaCoCo 0.8.16、行 80%）

### Code Quality Indicators
- **Linting**: Error Prone（`build.gradle.kts:414-422`）、Spotless（432〜445 行）、ArchUnit（`ArchitectureRulesTest`）
- **CI/CD**: `.github/workflows/`（今回は開いていない。既存の記録のとおり 3 OS の `./gradlew check`）
- **Documentation**: Javadoc が null を許す成分・引数・戻り値を日本語で書く（「なければ null」「ほかは null」など。null に触れるコメントは 40 ファイル・83 行）。これが `@Nullable` を付ける場所の手がかりになる。

### Technical Debt Signals

null の扱いの全体の傾向：null を「値がない」の表し方として広く使い、`Optional` は JavaParser の API の戻り値（`getParentNode()`・`getScope()`・`toAst()` など）と一部の自前のメソッドだけ。null の確かめは `Objects.requireNonNull` が 221 か所（record の compact constructor が中心）と、`== null`／`!= null` が約 200 か所。

NullAway（JSpecifyMode、`@NullMarked` の 14 パッケージ、main だけ、ERROR）を有効にしたときに違反が出そうな箇所の種類と見込み：

| # | 種類 | 量の見込み | 集中しているところ | 例 |
|---|---|---|---|---|
| A | picocli が後から入れるフィールドが初期化されない | フィールド 33（参照型。`boolean` は除く）。報告はコンストラクタごとにまとまるので 4 件前後 | `cli` の 4 クラス：`AnalyzeCommand`（`@Spec` と `@Option` 13）・`ReportCommand`（1＋9）・`SuggestEntrypointsCommand`（1＋7）・`FsaCommand`（`@Spec` 1） | `cli/AnalyzeCommand.java:103-167`。オプションは与えなければ null のまま（`putIfPresent`、447〜450 行が `null` を確かめて捨てる）。`@Option` に `defaultValue` はない |
| B | `@Nullable` のない戻り値で null を返す | `return null` 35 か所＋三項演算子の `: null`・`orElse(null)` を返す所 十数か所。メソッドにして約 30 | `definition`（23。`EntrypointDefinitionReader` の `readFeature`・`readFeatureId`・`readEntrypoints`・`readEntrypoint`、`TreeChecks` の `object`・`array`・`string`、`PlatformRuleReader` の `parseEnum`・`checkId`・`claimId`）、`cli`（6。`SettingsResolver` の `path`・`argumentPath`・`configPath`・`configValue`、`ConfigFileReader#list`）、`callgraph`（`SymbolSolverCallGraphBuilder#receiverTypeOf` 1164〜1194 行）、`run`（`BoundedLineReader#next`：終わりで null）、`scan`（1） | 「不正なら null を返し、問題は別に集める」読み込みの書き方 |
| C | null の実引数を `@Nullable` のない引数・record の成分へ渡す | `(null`・`, null` が 86 か所（30 ファイル） | `callgraph`（27。`SymbolSolverCallGraphBuilder` 11・`FallbackResolver` 9・`TypeHierarchy` 4・`CallSiteCollector` 3）、`run`（12）、`structure`（12）、`allocation`（8）、`core`（8） | 受け手は Javadoc で null を許す record：`core.Diagnostic`（relativePath・line）、`core.InputProblem`（file・line・item）、`core.AllocationTarget`（featureId・bucket）、`core.FsaInputException`（file・line・item・cause）、`core.MethodSelector`（parameterTypes）、`allocation.AllocationShare`（signature・shareKind・matchedRuleId）、`structure.TypeUnit`（enclosingType）、`structure.FileMeasurement`（parseFailureReason）、`run.EffectiveSettings`（projectRoot など 4）、`run.Run`・`report.ReportModel`（sourceRunId）、`definition.FeatureDefinition`・`AllocationInput.FeatureInput`（description）、`linecount.FileLineProfile`（readFailureReason）、`callgraph.CallSiteCollector` の callee、`TypeHierarchy` の start。例：`cli/SettingsResolver.java:184` `new InputProblem(null, null, option(key), reason, fix)` |
| D | null になりうるフィールドの参照 | 10 前後 | `cli.SettingsResolver#config`（73 行。設定ファイルがないと null のまま。`config.file()` を 188・236・418 行で確かめずに使う。呼ぶ側の不変条件で守られている）、`callgraph.SourceTypeSolver#parent`・`SafeJarTypeSolver#parent`（`setParent` で後から入り、`getParent` が null を返しうる）、`definition.SafeDocuments` の `listener`（429 行）、`scan.GradleSettingsReader` の `incompleteLine`（`Integer`） | 初期化を後回しにするフィールド |
| E | `Map#get` の結果をそのまま使う | 直接の `.get(k).x()` が 5、いったん変数に入れてから使うものを含めて 10〜30 の見込み | `scan.ModuleResolver`（117・169・225 行 `found.get(Module.ROOT)`）、`allocation.DefaultAllocationEngine`（154・175 行 `targetTotals.get(...).total()`）。`containsKey` の後の `get`（`TypeHierarchy.java:491`）は NullAway が通す | NullAway は `Map#get` を null を返しうるものとして扱う |
| F | JSpecifyMode の総称型の確かめ | 数件 | `callgraph` | `FallbackResolver.java:264` `List<String>` に `type.orElse(null)` を足す（要素に null を入れる設計）、`SymbolSolverCallGraphBuilder.java:1197` `Optional#map(sourceTypeNames::get)`（null を返しうるメソッド参照） |
| G | JDK のメソッドの戻り値のモデル | 数件〜十数件。NullAway のモデルによる（コンパイルで確かめる） | `cli`・`scan`・`suggest`・`definition` | `Path#getParent()`・`getFileName()`（11 か所）、`Throwable#getMessage()`（`cli/FsaCommandLine.java:125` が確かめずに渡す。146 行は確かめている）、`Properties#getProperty`（`cli/ToolVersion.java:41`）、`ThreadLocal#get`（`structure/ParserThread`） |

- 違反にならない見込みのもの：Spring の注入はすべて `app.FsaConfiguration` の `@Bean` メソッド（19）とコンストラクタの引数で、フィールドへの注入（`@Autowired` のフィールド・`@Value`）はない。Jackson は `JsonParser`・`JsonGenerator` のストリームと `CsvMapper` の書き出しだけで、デシリアライズ用のクラス（databind で組み立てる POJO・`@JsonCreator`）はない。record は 131 で、null を許す成分は上の C の列のもの（Javadoc に書かれている）。
- 集中の順（見込み）：`callgraph`（C・F・Optional の多用）＞ `definition`（B）＞ `cli`（A・B・D）＞ `run`・`structure`（C）＞ `core`（C の受け手の宣言）。`app`・`messages`・`report`・`linecount`・`reach` は少ない。
- 全体の見込み：最初のコンパイルで 120〜200 件（B と C が大半）。`@Nullable` を宣言（成分・引数・戻り値・フィールド）に 50〜80 か所付けると、その先の参照（確かめずに使う所）が 30〜80 件出てくる。javac の既定では 1 回に 100 件までしか表示しない（`-Xmaxerrs`）。

## Handoff Summary
- **Intent-relevant finding**:
  - Error Prone の設定は `build.gradle.kts:414-422` の `tasks.withType<JavaCompile>().configureEach` 1 か所で、compileJava と compileTestJava に同じに当たる。「main のコードだけ」にするには、NullAway を compileJava だけで ERROR にし、compileTestJava では明示的に外す必要がある。テストは main と同じパッケージ名なので、main の `package-info` の `@NullMarked` がテストのコンパイルにも見える見込みがある（OnlyNullMarked でも外しきれない）。
  - NullAway は `errorprone(...)` の構成に足すビルド時だけの道具で、runtimeClasspath に入らないため、lockfile・許可した一覧・NOTICE・`bootJarTest` は変わらない（team.md の Code Style と project.md の Mandated の対象外）。
  - JSpecify 1.0.1 は runtimeClasspath にある（`gradle.lockfile:25`、一覧 22 行）が、Version Catalog には宣言がなく、compileClasspath に載るかは確かめていない。明示して宣言するなら版を 1.0.1 にそろえないと、lockfile・一覧・NOTICE がずれて `check` が失敗する。
  - package-info.java は 14 パッケージのどれにもない。違反の見込みは `Technical Debt Signals` の表（A〜G）。
- **Risks / follow-up**:
  - `ArchitectureRulesTest#coreAndAllocationArePureJava`（146〜154 行）は `core..`・`allocation..` のクラスが `java..` と自分たちだけに依存することを求める。`package-info` の `@NullMarked` と、`@Nullable`（`org.jspecify.annotations`）は ArchUnit の依存に数えられる見込みが高く、この規則を `org.jspecify.annotations..` を許すように直さないと `./gradlew check` が失敗しうる（ツールの振る舞いは変わらないが、テストの規則の変更になる）。
  - NullAway の版と Error Prone 2.53.0 の組み合わせ、JSpecifyMode が JDK 25 で追加の javac の引数を要らないことは、版を選ぶときに確かめる。
  - `-Werror` のため、段階的に WARN で入れる方法は取れない。違反の解消（`@Nullable` の付与・確かめの追加）と NullAway の有効化は同じ変更で入れることになる。違反の解消で振る舞いを変えないこと（null の確かめを足すと分岐が変わりうる所は、`@Nullable` を付けるか、既にある不変条件を `Objects.requireNonNull` で表すかを選ぶ）。
  - `.idea/compiler.xml` は Gradle の注釈処理のパスを写しているので、NullAway を足すと IntelliJ の設定も変わりうる（team.md の約束で `.idea/` の変更もコミットする）。
  - 既存の知識ベースの版の記述（0.1.4、guava 33.7.2-jre など）は古い。0.1.5 の時点の値は上の Frameworks & Libraries のとおり。
