# 19. 開発の約束とテスト

[目次](00-README.md)

この章は、fsa を作るときのリポジトリの構成、ビルドと品質の関門、コードの規約、テストの方針、受け入れの基準、作る順番、CI を定める。配布物の作り方とリリースの手順は [リリースと配布](20-release.md)、使う道具とライブラリの版は [技術の選択](18-tech-stack.md)、部品の分け方は [部品の構成と設計の判断](17-architecture.md) で定める。

## 19.1 リポジトリの構成

```
<repo>/
├── build.gradle.kts            本体のビルド設定（Gradle Kotlin DSL）
├── settings.gradle.kts         rootProject.name = "feature-scale-analyzer"
├── gradle.lockfile             runtimeClasspath などの依存のロック
├── settings-gradle.lockfile    settings の依存のロック
├── gradlew / gradlew.bat       Gradle Wrapper（gradle/wrapper/gradle-wrapper.jar もコミットする）
├── gradle/
│   ├── libs.versions.toml      Version Catalog（依存と道具の版の唯一の置き場）
│   ├── license-header.txt      ソースのライセンスヘッダー
│   ├── runtime-dependency-allowlist.csv   同梱を許可した依存の一覧
│   ├── licenses/               Apache-2.0.txt・EPL-2.0.txt・MIT.txt（ライセンスの本文）
│   └── wrapper/
├── buildSrc/                   NOTICE を組み立てる純粋な関数（Kotlin、パッケージ cherry.fsa.notice）とそのテスト
├── src/main/java/cherry/fsa/   本体（部品ごとのパッケージ。17 章）
├── src/main/resources/         application.yml・logback-spring.xml・fsa-version.properties
├── src/test/java/cherry/fsa/   テスト（本体と同じパッケージ）
├── src/test/resources/         フィクスチャ（fixtures/）と cloc の保存した結果（cloc/）
├── src/nullawayCanary/java/    NullAway が効いていることを確かめる、わざと違反するサンプル（19.4。どのソースセットにも入れない）
├── samples/self-analysis/      自己計測のサンプル（20 章）
├── docs/                       読み方ガイド・設計書（20 章）
├── .github/workflows/          ci.yml・release.yml
├── .github/dependabot.yml
├── .idea/                      IntelliJ IDEA の共有の設定
├── .editorconfig / .gitattributes / .gitignore
├── LICENSE / NOTICE
└── README.md / README.en.md
```

- `group` は `cherry.fsa`、`rootProject.name` は `feature-scale-analyzer` とする。`version` は `build.gradle.kts` に書き、版の唯一の置き場とする（[リリースと配布](20-release.md) の 20.1）。
- Gradle Wrapper は Gradle 9.9.4 を使う（`gradle/wrapper/gradle-wrapper.properties` の `distributionUrl`）。
- `.gitignore` で、Gradle の作業ディレクトリ（`.gradle/`・`build/`。ただし `gradle/wrapper/gradle-wrapper.jar` は除外しない）、`*.class`・`*.log`・`hs_err_pid*`、IDE の `out/`、OS のファイル（`.DS_Store`・`Thumbs.db`）、手元で試したツールの出力（`fsa-out/`）を除く。

## 19.2 ビルドの設定

| 項目 | 決定 |
|---|---|
| ビルドの道具 | Gradle（Kotlin DSL）と Gradle Wrapper |
| Java の版 | toolchain で `JavaLanguageVersion.of(25)` に固定し、コンパイルは `options.release = 25`。toolchain の自動取得は設定せず、JDK 25 は開発者の PC に入れておく |
| 依存の版 | `gradle/libs.versions.toml` にまとめる。Spring Boot の依存の管理（BOM）に乗るもの（Jackson・Logback・SLF4J・JUnit・AssertJ など）は版を書かず BOM の版に従う |
| 依存のロック | `configurations.runtimeClasspath` と `bootLoader` の設定で `activateDependencyLocking()` を有効にし、`gradle.lockfile`・`settings-gradle.lockfile` をコミットする |
| コンパイル | `options.encoding = "UTF-8"`、`-Werror -Xlint:all,-processing,-serial`、Error Prone を有効にし `disableWarningsInGeneratedCode = true`。`compileJava` だけに NullAway を ERROR でかけ（`NullAway:OnlyNullMarked=true`・`NullAway:JSpecifyMode=true`）、`compileTestJava` では外す。警告・違反が 1 件でもあれば失敗する |
| テストの JVM | JUnit Platform。`stdout.encoding`・`stderr.encoding`・`file.encoding` を `UTF-8` にする（どの OS でも標準出力・標準エラーの日本語を同じに読むため）。ヒープは Gradle の既定のままとし、大きな入力はテストの中で必要な分だけ作る |
| 版の埋め込み | `processResources` で `fsa-version.properties` に `version` を埋め込む。`printVersion` のタスクで版だけを 1 行で出す（CI とリリースのワークフローが使う） |
| 配布物 | `bootJar` で実行可能 JAR を作り、素の `jar` は無効にする（20 章） |
| ビルドの時だけのクラスパス | Spring Boot の Gradle プラグインが持ち込む `commons-lang3` を、`buildscript` の制約で脆弱性の直った版以上（3.22.0）へ上げる。配布物には入らない |

ビルドに要る環境変数・設定ファイル・常駐するサービスは無い。テストだけで使う環境変数は 19.10 の `FSA_REQUIRE_CLOC` と `FSA_CLOC_LIVE` の 2 つだけとする。

## 19.3 品質の関門（`./gradlew check`）

品質の関門はすべて `./gradlew check` の中に置き、開発者の PC と CI で同じものを動かす。作業の完了の確かめも `./gradlew check` で行う。関門の値（カバレッジの下限など）はどの変更でも下げない。

| 関門 | タスク | 失敗の条件 |
|---|---|---|
| 整形とライセンスヘッダー | `spotlessCheck` | 19.4 の Spotless の規則に合わない（本体・テストの Java、フィクスチャの Java のヘッダー、`buildSrc` の Kotlin のヘッダー） |
| コンパイル | `compileJava`・`compileTestJava` | javac の警告、Error Prone の警告・エラー（`compileJava` では NullAway の誤りを含む） |
| NullAway が効いていること | `nullAwayCanary` | わざと違反するサンプルが、`compileJava` と同じ NullAway の設定で NullAway の誤りにならない（19.4） |
| 同梱する依存の確かめ | `checkRuntimeDependencyAllowlist` | 19.5 |
| NOTICE の一致 | `checkNotice` | リポジトリの `NOTICE` が生成した NOTICE とバイト列で違う（20.4） |
| 単体・結合・境界・end-to-end のテスト | `test` | どれかのテストの失敗。タグ `bootJar` のテストは除く |
| 配布物の中身のテスト | `bootJarTest` | 19.12 |
| 行カバレッジ | `jacocoTestCoverageVerification` | JaCoCo の `LINE` の `COVEREDRATIO` が 0.80 未満 |
| `buildSrc` のテストとヘッダー | `buildSrc` の `check`（`buildSrc` の `jar` の `finalizedBy`） | `buildSrc` の JUnit のテストの失敗、ヘッダーの抜け。失敗すると本体のビルドも止まる |
| cloc の実物との比べ | `test` の中の `ClocComparisonTest` | 19.10。CI の Linux のジョブでは必須 |

- `test` の後に `jacocoTestReport` を動かし、報告を XML と HTML で出す。
- 行カバレッジの下限はプロジェクト全体に 1 つだけ 80% とし、パッケージや部品ごとの下限は設けない。

## 19.4 コードの規約

道具の設定ファイルを置いた後は、その設定を正とする。規約の提案は、道具の設定で扱っていない点に限る。

### 整形（Spotless と palantir-java-format）

| 対象 | Spotless の設定 |
|---|---|
| `src/main/java/**/*.java`・`src/test/java/**/*.java`・`src/nullawayCanary/java/**/*.java` | `java { palantirJavaFormat(2.103.0); licenseHeaderFile("gradle/license-header.txt"); endWithNewline(); trimTrailingWhitespace() }` |
| `src/test/resources/fixtures/**/*.java` | `format("fixtureJava") { licenseHeaderFile("gradle/license-header.txt", "package ") }`。ヘッダーの抜けだけを確かめ、コードの形と行の構成は整形しない（`package ` の行の前までをヘッダーとみなす） |
| `buildSrc/src/**/*.kt` | `kotlin { licenseHeaderFile("../gradle/license-header.txt") }`。ヘッダーの抜けだけを確かめ、整形は当てない |

### 静的解析

- Error Prone（と、そのプラグインの NullAway）だけをコンパイル時に有効にし、違反があればビルドを失敗させる。Checkstyle や SpotBugs は入れない。
- javac の `-Xlint:all,-processing,-serial` と `-Werror` で、javac の警告もビルドの失敗にする。

### null の約束（JSpecify と NullAway）

- `src/main/java/cherry/fsa/` のすべてのパッケージに `package-info.java` を置き、JSpecify の `@NullMarked` を付ける。型は既定で null を許さない。
- null を「値がない」の意味で使う所（戻り値・引数・フィールド・record の成分・指定がないと null のままの picocli のオプションのフィールド）は `@Nullable` を付け、使う側で確かめる。入れ子の型は `ConfigFileReader.@Nullable Config`、配列は `byte @Nullable []` の形で書く。
- 型の上では null かもしれないが、初期化の順番・直前の確かめ・picocli の必須のオプションなどで null にならないと分かっている所は、`Objects.requireNonNull` で前提を明示する。null になりうる所に確かめを足して、続いていた処理を例外で止めることはしない。
- 注釈のない外部ライブラリ（picocli・JavaParser・Jackson）の戻り値は null でないとみなす。
- NullAway は `compileJava` だけに ERROR でかけ（`NullAway:OnlyNullMarked=true`・`NullAway:JSpecifyMode=true`）、テストのコンパイル（`compileTestJava`）では外す。テストのコードには注釈を付けない。
- `@SuppressWarnings("NullAway")` と NullAway の除外の指定は原則使わない。どうしても要るときは、場所と理由を書いて承認を受けたものだけを使う。
- NullAway の設定（チェックの名前と `-XepOpt`）は `build.gradle.kts` の 1 か所にまとめる。検証のタスク `nullAwayCanary`（`check` に含める）が、わざと違反するサンプル（`src/nullawayCanary/java/`。`@NullMarked` のパッケージで、`@Nullable` の付いていない戻り値の型で null を返す）を、`compileJava` に設定した NullAway の重さと `-XepOpt` のまま toolchain の `javac` でコンパイルし、失敗して `[NullAway]` の誤りが出ることを確かめる。NullAway を `compileJava` から外したり、重さを WARN に下げたりすると、`check` が失敗する。出力は `build/nullaway-canary/` に書く。

### ライセンスヘッダー

すべてのソースファイル（本体・テスト・テストのフィクスチャの `.java`・`buildSrc` の `.kt`）の先頭に、Apache License 2.0 のヘッダーを付ける。著作者は agwlvssainokuni とする。`gradle/license-header.txt` の中身は次のとおりで、`$YEAR` は Spotless が年に置き換える。

```
/*
 * Copyright $YEAR agwlvssainokuni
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
```

ヘッダーは Spotless の `licenseHeaderFile` で付け、抜けを `spotlessCheck` で見つける。テストのフィクスチャの `.java` は、ヘッダーの後に `package` の行を持つ形にする。

### 名前

- Java のパッケージ名のルートは `cherry.fsa` とする（部品ごとのパッケージは 17 章）。
- 命名は Java の慣例に従う：クラスは `UpperCamelCase`、メソッド・変数は `lowerCamelCase`、定数は `UPPER_SNAKE_CASE`、パッケージは小文字。プロジェクト独自の命名規則は設けない。

### 文字コードと改行

3 つの OS で開発・実行するため、ソースは UTF-8、改行は LF に統一し、次の 2 つのファイルで固定する。

`.editorconfig`

| 対象 | 設定 |
|---|---|
| `[*]` | `charset = utf-8`、`end_of_line = lf`、`insert_final_newline = true`、`trim_trailing_whitespace = true`、`indent_style = space`、`indent_size = 4` |
| `[*.{yml,yaml}]` | `indent_size = 2` |
| `[*.md]` | `trim_trailing_whitespace = false` |
| `[*.bat]` | `end_of_line = crlf` |

`.gitattributes`

| パターン | 設定 |
|---|---|
| `*` | `text=auto eol=lf` |
| `NOTICE` | `text eol=lf`（生成した NOTICE とバイト列で比べるため） |
| `*.bat`・`gradlew.bat` | `text eol=crlf` |
| `*.jar`・`*.png` | `binary` |

### Spring Boot の設定

Spring Boot の設定は `application.properties` ではなく `src/main/resources/application.yml` に書く。中身（Web サーバーを起動しない、起動のロゴと起動時のログを出さない、ログの既定の水準を `OFF`）は [機能以外の要件](16-non-functional.md) と 17 章で定める。

### コメント

`src/main` と `src/test` のコメントには、そのコードが何をするか・なぜそうするかを書き、作った途中の段階の名前や経緯だけの記述を残さない。

### IntelliJ IDEA の共有の設定

`.idea/` のうち共有する設定をコミットする：`.idea/.gitignore`・`.name`・`compiler.xml`・`gradle.xml`・`kotlinc.xml`・`misc.xml`・`modules.xml`・`vcs.xml`・`*.iml`・`modules/*.iml`。個人の設定（`workspace.xml`・`shelf/`・`markdown.xml`・`httpRequests/`・`queries/`・`dataSources/`・`dataSources.local.xml`）は `.idea/.gitignore` で除く。

- プロジェクトの JDK は `temurin-25`、言語の水準は `JDK_25` とする（`misc.xml`）。
- IDE の javac の追加オプションは Gradle と同じにする（`compiler.xml`）：`-parameters -Werror -Xlint:all,-processing,-serial "-Xplugin:ErrorProne -XepDisableWarningsInGeneratedCode -Xep:NullAway:ERROR -XepOpt:NullAway:OnlyNullMarked=true -XepOpt:NullAway:JSpecifyMode=true" -XDcompilePolicy=simple --should-stop=ifError=FLOW -XDaddTypeAnnotationsToSymbol=true`。テストのモジュールは NullAway の代わりに `-XepCompilingTestOnlyCode -Xep:NullAway:OFF` を付け、`buildSrc` のモジュールには付けない。
- `gradle.xml` は本体と `buildSrc` を Gradle のプロジェクトとして結びつける。

## 19.5 依存の管理

- 配布物に入る依存（`runtimeClasspath`）は、`gradle/runtime-dependency-allowlist.csv` に載せたものだけとする。見出しは `module,version,license,chosenLicense,networkCapable,conditions,checkedAt` とする。
- `checkRuntimeDependencyAllowlist` は、`runtimeClasspath` で解決したすべての依存が一覧にあり、版が一致し、`chosenLicense` が空でないことを確かめ、違えばビルドを失敗させる。見出しの違い・列の数の違いも失敗にする。一覧にあって使っていない依存は警告だけにする（起動の部品 `spring-boot-loader` は `bootLoader` の設定で確かめるため除く）。このタスクは `buildSrc` でなく `build.gradle.kts` に書く。
- 同梱するライブラリを足す・上げるときは、採用の前にライセンス（Apache License 2.0 と互換であること。[制約](03-constraints.md)）と通信の機能の有無を確かめ、`libs.versions.toml`・`build.gradle.kts`・許可した一覧・`NOTICE`・ロックファイルを同じコミットで直す。
- 依存の更新と脆弱性は次のように知らせる。知らせはビルドを止めない（関門ではない）。
  - `.github/dependabot.yml`：`gradle` と `github-actions` のそれぞれで、週 1 回（`interval: weekly`）、開いた pull request は最大 5 件。コミットメッセージの接頭辞は `依存の更新`・`Actions の更新`。
  - CI の `dependency-submission` のジョブ（19.16）で Gradle の依存の一覧を GitHub の依存グラフに送り、Dependabot alerts を受け取る。
- 配布物に入るライブラリに重大な脆弱性の警告が出たら、版を上げてパッチの版を出す（20 章）。Dependabot の pull request を取り込むときは、品質の関門がすべて通ることを条件とする。
- 依存グラフに送るのはビルドの依存の座標と版の一覧だけで、解析対象のコードや解析結果は送らない。CI の通信はビルドの時のもの（依存の取得、cloc の取得、依存の一覧の送信）だけとし、ツールの実行時の通信ではない。

## 19.6 テストの方針

### テストを書く順番

- **按分の規則と総量の整合**（各機能の合計 ＋ 基盤枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量。[按分と総量の整合](11-allocation.md)）は、先にテストを書き、中身の失敗を確かめてから実装する。コンパイルの誤りだけでは失敗を確かめたことにしない。入力と期待値をはっきり書け、間違えたときの影響が大きいためである。
- **それ以外の層**は、その層の実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。
- 呼び出しの規則を変えて按分の結果が変わる場合も、総量の整合のテスト（`EQUAL_REACH` と `CALL_COUNT` のそれぞれで、正確な分数の期待値をフィクスチャの行と按分の規則から手で求めたもの）を変更の前に書く。
- 不具合を直すときは、再発を防ぐテストを先に書き、直す前のコードで失敗することを確かめる。呼び出しの解決の不具合では、誤った辺（呼び出し元 → 呼び出し先）をテストで名指しする。

採らなかった案：すべての層をテストより先に実装する（test-after）、すべての層をテストから書く（TDD）。按分と整合だけに先に書く利点が大きく、ほかの層は構文解析のライブラリの振る舞いを確かめながら作るほうが速いため。

### 道具

| 道具 | 用途 |
|---|---|
| JUnit 5（JUnit Jupiter。版は Spring Boot の BOM） | テストの実行 |
| AssertJ（版は Spring Boot の BOM） | 期待値の確かめ |
| ArchUnit 1.5.1 | 部品の境界と禁止した API の確かめ（19.11） |
| spring-boot-test | end-to-end のテストで Spring のコンテキストを作る |
| JaCoCo 0.8.16 | 行カバレッジ |

これらはテストの時だけ使い、配布物に入れない（ライセンスの制約の対象外）。モックのライブラリは使わない。

### テストの量と形

- 部品ごとに 5〜8 件以上の単体のテストと、主な境界の結合のテストを書く。要件があるところには end-to-end・性能・セキュリティのテストを置く。
- どのテストも、正しい場合と、少なくとも 2 つの誤り・境界の場合を含める。手作業の準備なしに動くようにし、実装にかかわらず通るテストは書かない。
- テストのパッケージは本体と同じ `cherry.fsa.<部品>` にする（package-private の実装をテストするため）。
- 部品のテストは Spring なしで動かす。Spring を起動するテストは end-to-end のものに限る。
- 按分の部品は、手で作った `AllocationInput` だけでテストし、ほかの部品も Spring も使わない。
- 到達の規則は、手で組み立てた `CallGraph` でもテストする。
- 読み込みの部品のテストは、ファイルを一時ディレクトリに書いて部品を直接呼ぶ。
- `Cli` のテストでは、各部品のインターフェースを手で書いた偽物の実装に差し替える。
- 型の解決の部品の失敗を作るテストには、テスト用の型の解決の部品を使う：`BrokenTypeSolver`（`java.lang.reflect.Proxy` で型とメソッドの宣言を作り、解決の途中で例外を起こす）、`UnmappedConstructorTypeSolver`（コンストラクタの `toAst()` だけを空にする）、`CountingTypeSolver`（解決の回数を数える）。
- 呼び出しグラフのテストでは、外部の呼び出しの数（`externalCallCount`）と未解決の件数を下限でなく等号で確かめる（黙って外部に数えられる取りこぼしを見つけるため）。辺は `containsExactlyInAnyOrder` で確かめ、あってはならない辺（例：外側の型のコンストラクタへの辺）が無いことを `noneMatch` で確かめる。
- ファイルを使うテストは JUnit の一時ディレクトリ（`@TempDir`）の中だけで読み書きし、テストどうしで状態を共有しない。テストで使う JAR・大きなファイル（10 MB を超えるもの、3 MB を超える YAML）・記号リンク・名前付きパイプはテストの中で一時ディレクトリに作り、リポジトリに入れない。

### 期待値の扱い

- 既存のテストの期待値を変えてよいのは、不具合の症状（未解決の件数・欠けた辺・少ない到達など）を固定していたものを正しい値に直すときだけとし、何がなぜ変わったかをテストのコメントに書く。それ以外の期待値が変われば、止まって原因を調べる。
- 按分の end-to-end のテストの期待値は、按分の規則を変えないかぎり変えない。

### 使われないコードを消すとき

消す前に `src/main` で呼ばれていないこと（`::new`・リフレクション・メソッド参照を含めて検索する）とコンパイルを確かめる。消した後に全テスト（end-to-end を含む）を動かし、実行可能 JAR で `analyze`・`report`（`analyze` の中間データを読む）・`suggest-entrypoints` を実際に動かして、Jackson・picocli・Spring の経路でも使われていないことを確かめる。テストの期待値は変えない。

## 19.7 フィクスチャ

フィクスチャは `src/test/resources/fixtures/` に置く。`.java` のフィクスチャにはライセンスヘッダーと `package` の行を付け、整形はしない（19.4）。

| ディレクトリ | 中身と使い道 |
|---|---|
| `walking-skeleton/` | 最初の一本（19.15）の end-to-end。1 モジュールの Spring Boot 風のソース（Spring の依存なし）で、Controller → Service の直接の呼び出し、2 つの機能が同じ Service のメソッドを共有（分数の按分）、どこからも呼ばれないメソッド（`UNREACHED`）、ファイル末尾のコメント（`UNATTRIBUTED`）、フィールドだけの record、外部ライブラリの呼び出し、record・`var`・switch のパターンを含む。`PLATFORM` と `UNPARSED` は含めない。`entrypoints.yaml` を持つ |
| `measurement/` | 行の計測の境界（テキストブロック、文字列の中のコメント記号、文字のリテラル、入れ子・メンバークラス、ラムダ・無名・ローカルクラス、フィールドの初期化の無名クラス、1 行の 2 メソッド、アノテーション付きのメソッド、メソッドの種類、暗黙の役割、型の名前、構文エラー、重なる名前の型 `duplicate1/`・`duplicate2/` など）。LF・UTF-8 の場合だけを置く |
| `inputs/` | 入力の部品：`maven-multi`・`gradle-multi`・`plain`・`test-and-generated`・`build-package`・`definitions` |
| `callgraph/` | 呼び出しグラフ：`multi-module`・`cycle`・`call-sites`・`lambda-ref-init`・`dispatch`・`constructors`・`unresolved`・`implicit`・`paths`・`classpath`・`records`・`record-constructors`・`enum-constructors` |
| `allocation/` | 按分の end-to-end：`allocation-e2e`、暗黙の `close()` と抽象メソッドの宣言への辺を含む `close-abstract` |
| `suggest/` | エントリポイントの候補：`suggest-basic`・`suggest-composed`・`suggest-edge`・`suggest-none` |

- `build` という名前のディレクトリが要るフィクスチャ（`build-package` のパッケージ、`test-and-generated` の生成物）は、`.gitignore` の `build/` に当たるため `_build_` という名前で置き、テストの道具（`cherry.fsa.testing.InputFixtures`）が一時ディレクトリへ写すときに `build` に変える。`.gitignore` は変えない。
- CRLF・CR・混在・BOM・Shift_JIS・深い入れ子の場合は、`.gitattributes` と Spotless の影響を受けないよう、ファイルとして置かず、テストの中でバイト列として作る（`cherry.fsa.testing.ByteFixtures`）。一時ディレクトリに書き出してから数える。
- 壊れた JAR などの特別な JAR は `cherry.fsa.testing.TestJars`・`RawZip` でテストの中で作る。
- 大きな入力・悪意のある入力のテストとして、30,000 項の連結式を含むファイル、入れ子 2,000 段の式（`UNPARSED` になる）と 500 段の式（解析される）、制御文字と長い式、壊れた JAR・項目の名前が重なる JAR・中央ディレクトリを偽装した JAR・上限を超える JAR・`Class-Path` を持つ JAR・static の初期化でファイルを作るクラスを持つ JAR（読み込まれず実行されないことを確かめる）を用意する。上限の値は [機能以外の要件](16-non-functional.md) で定める。

## 19.8 end-to-end のテスト

- クラスは `cherry.fsa.app.*EndToEndTest` とする：`AnalyzeEndToEndTest`・`InputsEndToEndTest`・`CallGraphEndToEndTest`・`AllocationEndToEndTest`・`CloseAbstractEndToEndTest`・`SuggestEndToEndTest`。
- Spring のコンテキストを作ってツールを起動し（Web のサーバーは起動しない）、標準出力・標準エラー・終了コード・出力のファイルを確かめる。ツールの起動は場合ごとに 1 回ずつ行う。
- 小さなフィクスチャ（単一モジュールとマルチモジュール）に対して CLI を実行し、出力（jsonl・json、csv、md）の値がすべての形式で一致することと、総量の整合を確かめる。
- 最初の一本のテスト（`AnalyzeEndToEndTest`）で確かめること：
  - 総量の整合が OK で終了コード 0。
  - 終了コード 1（必須の引数の欠落、タグを含む YAML）、2（按分の結果を細工して 1 行を枠から落とす）、3（部品に例外を起こさせる）。
  - 標準出力が進み具合の 3 行と要約だけであること。`--verbose` を付けても標準出力が同じであること。
  - 実行のディレクトリの外にファイルが増えないこと。必須の引数が欠けたとき出力先に何もできないこと。
  - 待ち受けのポートを開かないこと。
  - 同じ入力で 2 回実行すると、実行 ID とそれを含む行以外が一致すること。
- 時間の上限（JUnit の `@Timeout`、秒）：

| テスト | 上限 |
|---|---|
| `AnalyzeEndToEndTest`・`InputsEndToEndTest` | 30 |
| `CallGraphEndToEndTest`・`SuggestEndToEndTest` | 60 |
| `AllocationEndToEndTest`・`CloseAbstractEndToEndTest`・`BootJarContentsTest` | 120 |

- `./gradlew check` 全体は、CI の各 OS で 10 分以内を目安とする。

## 19.9 OS の違いを扱うテスト

パスの区切りと改行コードの OS による違い（[制約](03-constraints.md)）を扱うテストを含める。

- 改行：LF・CRLF・CR・混在のファイルを 19.7 のバイト列のフィクスチャで作り、行の区切りと行数を確かめる。
- 出力のファイルの改行が、どの OS でも LF になること。
- パス：出力の中の相対パス・シグネチャ・glob の当てはめが OS によらず `/` 区切りになること、依存 JAR の並びの区切り（Windows の `;`）とパスの扱いを、3 つの OS の CI の行列（19.16）で確かめる。
- 開いたままのファイルの数の確かめは、Linux と macOS で `com.sun.management.UnixOperatingSystemMXBean#getOpenFileDescriptorCount()` を使う。Windows では解決が通ることだけを確かめる。
- 記号リンク・名前付きパイプ・POSIX の権限を作るテストは、Windows のときだけ、作れなければ理由を残して飛ばす（JUnit の前提が満たされないとして中断する）。Linux と macOS では飛ばさず、作れなければ失敗にする。読み取りの権限を外せない環境での読めないファイルのテストも同じ扱いとする。

## 19.10 cloc との比べ

行の計測（[プロジェクトの走査と行の計測](07-scan-and-measure.md)）が cloc と一致することを `cherry.fsa.cloc.ClocComparisonTest` で確かめる。

- **保存した結果との比べ（どの OS でも動かす）**：境界のフィクスチャ（`fixtures/measurement` と 19.7 のバイト列）のファイルごとの code・comment・blank を、保存した cloc の結果 `src/test/resources/cloc/expected.csv` と比べる。
  - `expected.csv` の 1 行目は `cloc-version,2.12`、2 行目は見出し `path,code,comment,blank`。
  - 違いは既知の違いの一覧 `src/test/resources/cloc/known-differences.csv`（見出し `path,bucket,reason`。`bucket` は `code`・`comment`・`blank`）にあるものだけを通す。
  - 一覧には、cloc が誤って数え、このツールが正しく数える場合だけを書く。一覧の内容は、単独の CR を行の終わりとみなさない cloc の振る舞いによる `generated/Cr.java`（code・comment・blank）と `generated/Mixed.java`（code・comment）の 5 行とする。
  - 理由が空の行、存在しないファイルを指す行、実際には違いのない（もう要らない）行があれば失敗にする。
- **実物の cloc との比べ**：cloc がパスにあれば実物とも比べる。環境変数で次のように切り替える。

| 環境変数 | 振る舞い |
|---|---|
| `FSA_REQUIRE_CLOC=true` | 実物との比べを必須にする。cloc が見つからない・実行できない・版が `expected.csv` の 1 行目と違えば失敗にする |
| `FSA_CLOC_LIVE=false`（`FSA_REQUIRE_CLOC` が `true` でないとき） | 実物との比べを飛ばす |
| どちらもない | cloc がパスにあれば比べ、なければ飛ばす |

- **どの OS で実物と比べるか**：CI の Linux（`ubuntu-24.04`）のジョブだけで、版と SHA-256 を固定した cloc を公式のリリースから取得して入れ、`FSA_REQUIRE_CLOC=true`・`FSA_CLOC_LIVE=true` で必ず比べる。macOS と Windows のジョブは `FSA_REQUIRE_CLOC=false`・`FSA_CLOC_LIVE=false` で実物との比べを飛ばす（あらかじめ入っている別の版の cloc で結果が割れるのを防ぐため）。
  - cloc の版は 2.12、取得元は `https://github.com/AlDanial/cloc/releases/download/v2.12/cloc-2.12.pl`、SHA-256 は `621592d34f835ef178115a1643f15ebc8e73ec1d47b5484c46376fc15b78f03e`。取得や SHA-256 の確かめに失敗したらジョブを失敗にする。取得の後に `cloc --version` が `2.12` であることを確かめる。
  - cloc の版を上げるときは、開発者の PC で `expected.csv` を作り直し、`expected.csv`・`ci.yml`・`release.yml` を同じコミットで直す。
- 約 10 万行の公開 OSS での cloc との一致の確かめは、`./gradlew check` にも CI にも入れず、19.13 の手元の確かめで行う。

## 19.11 境界のテスト（ArchUnit）と道具の確かめ

`cherry.fsa.ArchitectureRulesTest` で、部品の境界と禁止した API を確かめる。規則の中身（どの型・パッケージを禁じるか）は [機能以外の要件](16-non-functional.md) と [部品の構成と設計の判断](17-architecture.md) で定める。

| 規則（テストのメソッド） | 確かめること |
|---|---|
| `componentsExposeOnlyContractTypes` | 部品は決めた契約の型だけを外に見せる |
| `onlyCliAndAppDependOnSpring` | Spring に依存するのは `cli` と `app` だけ |
| `coreAndAllocationArePureJava` | `core` と `allocation` はライブラリに依存しない（null の注釈の `org.jspecify.annotations..` だけは許す） |
| `componentsFollowTheDependencyDirections` | 部品の依存の向きを守る |
| `componentsAreFreeOfCycles` | 部品の間に循環がない |
| `noNetworkApis` | ネットワークの API を使わない |
| `analysedCodeIsNeverLoadedOrRun` | 解析対象のコードを読み込まず、動かさない |
| `onlyTypeResolutionAttachesASymbolResolver` | 型の解決を構文木に付けるのは型の解決の部品だけ |
| `callGraphDoesNotLoadClassesByName` | コールグラフの部品が名前でクラスを読み込まない |
| `onlyCallGraphUsesTheSymbolSolver` | 型の解決の部品を使うのはコールグラフだけ |
| `measurementDoesNotUseThePlatformDefaultCharset` | 既定の文字コードに頼らない |
| `untrustedInputFilesAreReadOnlyThroughInputText` | 信頼できない入力のファイルは `InputText` を通してだけ読む |
| `noPolymorphicTypeHandling` | Jackson の default typing（`activateDefaultTyping`・`enableDefaultTyping`）と `@JsonTypeInfo` を使わない |
| `noProcessesOrScripts` | `ProcessBuilder`・`Runtime.exec`・`javax.script` を使わない |

`cherry.fsa.ToolchainSmokeTest` で、Java 25 の上で JUnit と AssertJ が動くこと（`junitAndAssertjRunOnJava25`）と、ArchUnit が Java 25 のクラスファイルを読めること（`archUnitReadsJava25ClassFiles`）を確かめる。

## 19.12 配布物のテスト

実行可能 JAR の中身は `cherry.fsa.packaging.BootJarContentsTest`（タグ `bootJar`）で確かめる。このテストはふだんの `test` から外し、`bootJarTest` のタスク（`bootJar` に依存し、`test` の後に動く）で動かす。`bootJarTest` は JAR のパス・版・プロジェクトのディレクトリ・スターターの座標をシステムプロパティ（`fsa.bootJar`・`fsa.version`・`fsa.projectDir`・`fsa.starterModules`）で渡す。

| テスト | 確かめること |
|---|---|
| `jarNameFollowsTheVersion` | JAR の名前が `feature-scale-analyzer-<版>.jar` |
| `entriesAreOnlyInTheFiveAllowedPlaces` | 項目が決めた 5 つの場所にだけある（20.3） |
| `bootInfLibMatchesTheAllowlistWithoutTheLoaderRow` | `BOOT-INF/lib` が許可した一覧と一致する（`spring-boot-loader` の行と、マニフェストの `Spring-Boot-Jar-Type` が `dependencies-starter` のスターターを除く） |
| `bundledGuavaIsPatchedAgainstGhsaXxphC9wwHj94` | `BOOT-INF/lib/guava-*.jar` が 1 つだけで 33.7.2 以上、`guava-33.6.0-jre.jar` が無い |
| `patchedGuavaCheckRejectsVulnerableVersions` | 判定の関数 `isPatchedGuavaJar(String)` を名前で確かめる：`guava-33.6.0-jre.jar`・`guava-33.7.1-jre.jar`・`guava-31.1-jre.jar`・`guava-33.7.2-jre-sources.jar`・`failureaccess-1.0.3.jar` は偽、`guava-33.7.2-jre.jar`・`guava-33.8.0-jre.jar`・`guava-34.0-jre.jar` は真 |
| `loaderClassesAreAtTheRootAndStartTheJar` | 起動の部品が JAR の根にある |
| `licenseNoticeAndLicenseTextsAreInMetaInf` | `META-INF/LICENSE`・`META-INF/NOTICE`・ライセンスの本文がある |
| `noticeFilesOfDependenciesAreCopied` | 依存の jar の告知のファイルが写されている |
| `versionOptionPrintsTheBuildVersion` | `java -jar … --version` が `fsa <版>` を出す |
| `helpOptionEndsWithExitCodeZero` | `java -jar … --help` が終了コード 0 |

同梱する依存に脆弱性の対策として版を上げたときは、このテストに、その版が入っていることを名指しで確かめる回帰のテストを足す（guava の 2 件はその例）。

## 19.13 性能の確かめ

性能の目標値は [機能以外の要件](16-non-functional.md) で定める。ここでは確かめ方を定める。

- **`./gradlew check` に入れるもの**：時間でなく回数で見る小さな確かめ。数千行の生成したソースで、内側の型の解決と上書きの一覧を求める回数が型と宣言の数を超えないこと（`cherry.fsa.callgraph.ResourceUsageTest`）。按分は、1 万メソッドに 50 機能が到達する場合、1 つのメソッドを 200 機能で分ける場合、`CALL_COUNT` で 1 万の異なる分母の場合に結果が正しいこと（`cherry.fsa.allocation.AllocationPerformanceTest`。共有ランナーの差を見込んだ 30 秒の `@Timeout` を付ける）。時間そのものを目標値と比べるテストは入れない。
- **`./gradlew check` にも CI にも入れないもの**：約 10 万行の公開 OSS での性能、cloc との一致、通信しないことの確かめ。リリースの前と、解析の中心（型の解決・按分・出力の作り）を変えたときに、同じ入力（同じコミット）で開発者の PC で測り直す。前の測定より 10% を超えて遅くなっていれば原因を調べる。
  - 入力：`macrozheng/mall`（コミット `dcaa93b3150352e5044708d7211b5bed0af4509f`）と `apolloconfig/apollo`（コミット `19ae732d53c9f1e577f27cb99f6f0d95e257147a`）を集約の `pom.xml` で 1 つの対象ルートにまとめたもの。
  - エントリポイント定義は `suggest-entrypoints` のひな形をそのまま使う。依存 JAR は、ツール自身の実行可能 JAR の `BOOT-INF/lib` の JAR を使う（対象の OSS の実際の依存ではないため、未解決の呼び出しは実際より多くなる）。
  - 測り方：`java -Xmx4g`、`/usr/bin/time -l`（最大の常駐メモリ）、`-Xlog:gc*`（ヒープ）。通信しないことは、通信を禁じた sandbox の中で終了コード 0 で終わることで確かめる。

## 19.14 受け入れの基準

各要件の受け入れの基準を次の表で定める。どれもフィクスチャか手で作った入力で自動のテストにする。「前提」「操作」「結果」は Given・When・Then に当たる。

### 入力と走査

| 対象 | 前提（Given） | 操作（When） | 結果（Then） |
|---|---|---|---|
| モジュールの検出（[入力](06-inputs.md)・[走査](07-scan-and-measure.md)） | Maven 構成と Gradle 構成のマルチモジュールのフィクスチャ | `analyze` | 両方で全サブモジュールが検出される。`--exclude-module` で除いたモジュールのファイルは集計に入らない |
| 〃 | `maven-multi` | `analyze`、`--exclude-module web` | 全モジュールの検出、入れ子、最も深いモジュールへの帰属。`web` と `web/api` が外れる |
| 〃 | `gradle-multi` | `analyze` | 文字列の `include` が検出され、拾えない指定は警告になる |
| 〃 | ビルド定義のないディレクトリ（`plain`） | `analyze` | ルート直下を 1 モジュール（`SINGLE_MODULE`）として扱い、その旨を要約に示す |
| 既定の除外 | `build-package`（`build` という名前のパッケージ） | `analyze` | `.java` を含む `build` のディレクトリは既定の除外（`**/build/**`）で外れ、`EXCLUDED_BY_DEFAULT` の情報が残る（7 章） |
| テストと生成物 | `src/test` と `build/generated` にファイルがある（`test-and-generated`） | オプションなしで `analyze` / `--include-tests` を付けて `analyze` | なしならどちらも集計に入らない。付けると `src/test` だけが入る |
| 依存 JAR | `classpath` のディレクトリ | `analyze` | 直下の JAR だけが辞書順に入る |
| エントリポイント定義 | 1 機能に 2 つの起点、1 つの起点に 2 機能 | `analyze` | どちらの関係も到達と按分に反映される |
| 〃 | 存在しないクラスを起点にした定義 | `analyze` | `ENTRYPOINT_NOT_FOUND` の警告を出し、ほかの起点の解析は続ける |
| 基盤コード定義 | ファイル glob・パッケージ・メソッドの 3 種類を混ぜた定義 | `analyze` | 3 種類すべての対象が `PLATFORM` 枠に入り、どの規則で当てはまったかがレポートの基盤・共通枠の節に出る |
| 定義の形式 | 同じ内容を JSON・YAML・CSV（基盤コード定義）で書く | `analyze` | 結果が同じ |
| 値の優先 | 設定ファイルで `EQUAL_REACH`、引数で `CALL_COUNT` | `analyze` | `CALL_COUNT` が使われ、使われた設定がレポートの算出方法に記録される |
| 入力の誤り（[診断](15-diagnostics.md)） | `featureId` が欠けたエントリポイント定義 | `analyze` | ファイル名・行・欠けている項目・直し方を表示し、終了コード 1、出力ディレクトリには何も作らない |
| 〃 | 誤りが 20 件を超える壊れた入力 | `analyze` | 表示は最大 20 件、終了コード 1、出力ディレクトリを作らない |
| 〃 | タグを含む YAML | `analyze` | 終了コード 1 |
| オーバーロードの指定（[シグネチャ](08-signatures.md)） | `save(String)` と `save(String,int)` がある | セレクタ `cherry.Sample#save` / `cherry.Sample#save(java.lang.String)` | 前者は両方、後者は 1 つだけを対象にする |

### 行の計測と構造

| 対象 | 前提（Given） | 操作（When） | 結果（Then） |
|---|---|---|---|
| 行の種類（[行の計測](07-scan-and-measure.md)） | 文字列の中に `//` がある行、テキストブロックの中の空行、行末コメント付きのコード行、閉じていないブロックコメントの続き | 計測 | それぞれ `CODE`・`BLANK`・`CODE`・`COMMENT` |
| 行数 | 最終行に改行がないファイル / 改行で終わるファイル | 計測 | どちらも合計がエディタで数えた行数と一致する |
| 区分の合計 | 任意のファイル | 計測 | 6 区分の合計が code・comment・blank のそれぞれでファイル合計と一致する |
| メソッドの範囲 | アノテーション 2 行・宣言 1 行・本体 3 行・閉じ括弧 1 行のメソッド | 計測 | メソッド内のコードが 7 行 |
| 〃 | 抽象メソッド・`default` メソッド・record のコンパクトコンストラクタ・enum 定数の本体のメソッド | 構造の解析 | それぞれ 1 つのメソッドとして記録される。record の成分の並びと enum の定数の並びはメソッド外 |
| 行の帰属 | メソッド A の後に空行 2 行・Javadoc 3 行・アノテーション 1 行・メソッド B の宣言 | 計測 | 空行と Javadoc はメソッド B のメソッド内に数える |
| 〃 | 最後のクラスの閉じ括弧の後の空行とコメント | 計測 | 未帰属 |
| 〃 | フィールド宣言の直前のコメント | 計測 | メソッド外のコメント |
| 暗黙の役割（[シグネチャ](08-signatures.md)） | 単純な getter、ログ出力を含む getter、`@Service` クラスの引数つきコンストラクタ、起点に指定した getter | 構造の解析 | それぞれ `GETTER_SETTER`・`NORMAL`・`INJECT_CONSTRUCTOR`・`ENTRY_POINT` |
| 解析できないファイル | 構文エラーを含むファイルが 1 つ | `analyze` | その行は `UNPARSED` 枠に入り、理由がレポートの要確認の節に出て、ほかのファイルの結果は変わらず、終了コードは 0 |
| cloc との一致 | 19.10 | 19.10 | 19.10 |

### コールグラフと到達

| 対象 | 前提（Given） | 操作（When） | 結果（Then） |
|---|---|---|---|
| モジュールをまたぐ呼び出し（[コールグラフ](09-call-graph.md)・[到達](10-reach.md)） | モジュール A の Controller からモジュール B の Service を呼ぶ | `analyze` | B の Service のメソッドがその機能の到達に含まれる |
| 循環 | 互いに呼び合う 2 つのメソッド | `analyze` | 解析は終わり、どちらも 1 回ずつ到達として記録される |
| 呼び出し箇所 | 到達したメソッド X の中で `y()` を 2 か所から呼ぶ | `analyze` | X から y への呼び出し箇所が 2 件、行番号つきで記録され、その機能での y の `callCount` は 2 |
| ラムダとメソッド参照 | `list.forEach(x -> service.handle(x))` と `this::process` を含むメソッド | `analyze` | 囲むメソッドから `service.handle` と `process` への呼び出し箇所が記録される |
| 上書きへの広げ | 実装が 2 つあるインターフェース `PaymentService` の抽象メソッド `pay` を Controller が呼ぶ | `analyze` | 2 つの実装の `pay` がどちらも到達する。その式の呼び出し箇所は、2 つの実装と `PaymentService#pay` の宣言への 3 件で、各レコードの `dispatchTargetCount` は 3（9 章） |
| 呼び出しを補う差し込み口 | 呼び出し元 → 呼び出し先の組を 1 つ足すだけのテスト用の `CallEdgeContributor` を登録する | 呼び出しグラフを作る | 足した呼び出しが到達に反映される |
| 未解決 | リフレクションによる呼び出しと、依存 JAR なしでの外部ライブラリのメソッドの呼び出し | `analyze` | 解決できない呼び出しは未解決として、呼び出し箇所と理由つきで記録される（どの呼び出しが未解決・外部になるかは 9 章） |
| 依存 JAR の効果 | 外部ライブラリの型を引数に取るオーバーロードの呼び出し | 依存 JAR を指定して / 指定せずに `analyze` | 指定すると呼び出し先が 1 つに決まり、指定しないときより未解決が減る |
| 未到達 | どこからも呼ばれない public メソッド | `analyze` | 未到達として記録され、その行は `UNREACHED` 枠に入る |
| 暗黙の紐づけ | 機能 F が `OrderService.place` に到達し、`OrderService` の DI コンストラクタに呼び出し元がない | `analyze` | その DI コンストラクタは F に `IMPLICIT_CLASS_FALLBACK` として紐づく。どの機能も到達しないクラスの getter は未到達 |
| 起点の種別 | 機能 F の起点で、F の中から呼ばれてもいるメソッド | `analyze` | 到達の種別は `ENTRY_POINT` |
| 最短経路 | 起点 E → A → C と E → B → C の 2 経路 | `analyze` | C の最短経路として E → A → C が記録される |
| 決まった結果 | 同じフィクスチャ | 2 回解析する | 呼び出しグラフ・到達・最短経路が同じ |

### 按分と総量の整合

| 対象 | 前提（Given） | 操作（When） | 結果（Then） |
|---|---|---|---|
| 基盤（[按分](11-allocation.md)） | `*Util` クラスを基盤に指定し、機能 F がそのメソッドに到達する | 按分 | そのメソッドの行は F に入らず `PLATFORM` 枠に入る |
| `EQUAL_REACH` | 機能 F1・F2・F3 が到達する 10 行のメソッド | 按分 | 各機能に 10/3 行ずつ入る |
| `CALL_COUNT` | 機能 F1 から 2 か所、F2 から 1 か所で呼ばれる 9 行のメソッド | 按分 | F1 に 6 行、F2 に 3 行 |
| 〃 | F にだけ `IMPLICIT_CLASS_FALLBACK` で紐づく DI コンストラクタ | 按分 | その行はすべて F に入り、0 で割る誤りは起きない |
| メソッド外の行 | メソッド内の行が F1 に 30 行・F2 に 10 行入り、メソッド外が 8 行のファイル | 按分 | メソッド外の 8 行は F1 に 6 行、F2 に 2 行 |
| 〃 | フィールドだけを持つ DTO のクラスのファイル | 按分 | 行はすべて `UNREACHED` |
| 4 つの枠 | 未到達のメソッド・ファイル末尾のコメント・解析できないファイルを 1 つずつ含むフィクスチャ | `analyze` | それぞれの行が `UNREACHED`・`UNATTRIBUTED`・`UNPARSED` に入る |
| 正確な値と表示 | 10 行を 3 機能に均等に分ける | 按分 | 正確な値の合計は 10 で整合は OK。表示は 3.33 が 3 つで、表示上の差 0.01 が注記される |
| 方式によらない整合 | 同じフィクスチャ | `EQUAL_REACH` と `CALL_COUNT` で按分 | どちらも整合は OK |
| 内訳 | 単独で到達するメソッド、他機能と共有するメソッド、暗黙に紐づく getter を持つ機能 F | 按分 | F に `DIRECT`・`ALLOCATED`・`IMPLICIT` の 3 つの内訳が出て、和が F の規模と一致する |
| 整合の NG | テスト用に 1 行を枠から落とすよう細工した按分 | `analyze` | 出力ファイルはすべて作られ、要約に `NG` と差が表示され、終了コード 2 |
| report によるやり直し（[report](13-report-command.md)） | `EQUAL_REACH` で解析した中間データ | `report` で `CALL_COUNT` を指定 | ソースを読み直さずに `CALL_COUNT` の結果が出る。実行 ID は新しくなり、元の実行 ID が算出方法に記録される |
| 〃 | 中間データと違うエントリポイント定義 | `report` | 終了コード 1 |

### 出力とターミナル

| 対象 | 前提（Given） | 操作（When） | 結果（Then） |
|---|---|---|---|
| 実行のディレクトリ（[出力](12-outputs.md)） | 同じ出力先 | 2 回解析する | 実行 ID の違う 2 つのディレクトリができ、1 回目の出力は変わらない |
| 出力の形式 | 形式に `jsonl,csv,md` を指定 | `analyze` | 3 形式のファイルが作られ、機能ごとの規模の値がどの形式でも一致する |
| 中間データ | 任意のフィクスチャ | `analyze` | 中間データのすべてのレコードに `runId` と `rulesetVersion` があり、`report` がこの中間データだけで按分をやり直せる。形式の版 `schemaVersion` は `run.json` だけが持つ |
| csv の引用 | 引数にカンマを含むシグネチャ `cherry.A#m(java.lang.String,int)` | `analyze` | csv で 1 つの項目として引用され、一般的な csv の読み込みで列がずれない |
| csv の値 | カンマ・引用符・改行・`=` で始まる値 | `analyze` | 12 章の引用と式の防止のとおりに書かれる |
| 言語 | `--lang en` | `analyze` | レポートの 6 節の見出しと説明文が英語で出て、数値は日本語の場合と同じ |
| 〃 | `--lang ja` | `analyze` | 進み具合の 3 行と要約が日本語で表示され、整合の結果が `OK` か `NG` の文字で示される |
| 終了コード（[コマンドライン](05-cli.md)） | 存在しないサブコマンド | 起動 | サブコマンドの一覧を示して終了コード 1 |
| 〃 | 正常な入力 / 入力の誤り / 総量の不整合 / 部品の予期しない例外 | `analyze` | 終了コードがそれぞれ 0・1・2・3 |

### エントリポイントの候補

| 対象 | 前提（Given） | 操作（When） | 結果（Then） |
|---|---|---|---|
| 候補の種類（[suggest-entrypoints](14-suggest-entrypoints.md)） | Controller とイベントリスナーを含むフィクスチャ（`suggest-basic`） | `suggest-entrypoints` | 14 章の種類の候補がひな形に出て、そのひな形を直さずに `analyze` に渡しても読み込める |
| 合成のアノテーション | `suggest-composed` | `suggest-entrypoints` | 合成のアノテーションを推移的にたどって拾う |
| 境界 | `suggest-edge` | `suggest-entrypoints` | 拾わないものを拾わない。仮の機能 ID の `_2` の付け方、切り詰め、単語の区切りが 14 章のとおり |
| 候補なし | `suggest-none` | `suggest-entrypoints` | 「候補なし」と表示し、空のひな形を出力して終了コード 0 |
| 出力先 | ひな形の出力先が既にある | `suggest-entrypoints` | 終了コード 1（上書きしない） |
| 読み戻し | 出力したひな形 | `DefinitionLoader` で読む | そのまま読め、同じ値になる |
| 決まった結果 | 同じ入力 | 2 回実行する | 同じ内容 |

自己計測の受け入れの基準は [リリースと配布](20-release.md) の 20.11 で定める。

## 19.15 作る順番

最初に、端から端まで通る細い一本（walking skeleton）を作り、その後で各段階を深める。リスクの高い Java 25 のソースの解析と到達の解析に早い段階で触れ、「各機能の合計 ＋ 基盤枠 ＋ 未到達・未帰属枠 ＝ 全体総量」が成り立つ形を最初に固めるためである。

採らなかった案：リスクの高いものから順に部品を作る、部品の依存の順に作る。どちらも、端から端までの整合を確かめられるのが最後になるため。

1. **最初の一本**：`fixtures/walking-skeleton/`（19.7）を入力に `fsa analyze` を起動し、①規模の計測 → ②到達の解析 → ③按分と合算を最小の構成で通して、`EQUAL_REACH` で按分した md の要約レポートを出し、総量の整合が OK になることを end-to-end のテスト（`AnalyzeEndToEndTest`）で確かめる。Gradle のビルド設定（Spotless・Error Prone・JaCoCo を含む `./gradlew check`）と 3 つの OS の CI もこの一本で作る。`./gradlew check`（このフィクスチャに対して CLI を実行する end-to-end のテストを含む）が通るまで、残りに進まない。
2. 最初の一本の後は、次の作業の単位を 1 つずつ順に作る。順はリスクの高いものからとする。

| 順 | 作業の単位 | 中身 | 依存する単位 |
|---|---|---|---|
| 1 | 最初の一本 | 上の 1 | — |
| 2 | 規模の計測の完成 | 行の種類・メソッドの範囲・帰属・暗黙の役割・解析できないファイル、cloc との比べ（7・8 章） | 1 |
| 3 | 入力の完成 | エントリポイント定義・基盤コード定義・設定ファイル・モジュールの検出・依存 JAR（5・6 章） | 1 |
| 4 | 到達の解析の完成 | 型の解決・上書きへの広げ・コンストラクタ・ラムダ・未解決・暗黙の紐づけ・最短経路（9・10 章） | 1・2・3 |
| 5 | 按分と出力の完成 | 基盤・2 つの方式・メソッド外の比率・内訳・整合・全出力形式・`report`（11〜13 章） | 2・3・4 |
| 6 | エントリポイントの候補 | `suggest-entrypoints`（14 章） | 2・3 |
| 7 | 配布物の仕上げ | 実行可能 JAR、LICENSE と NOTICE の同梱、README、リリースの手順（20 章） | 5・6 |

- 単位どうしの依存は、コードとテストが本当に必要とするものだけにする。依存のない単位も同時には作らず、1 つずつ順に作る。
- 各単位の完了は、その単位の最後のコミットが 3 つの OS の CI で通っていることで確かめる。

## 19.16 CI

CI は GitHub Actions の `.github/workflows/ci.yml` とする。

| 項目 | 決定 |
|---|---|
| 動かす契機 | `main` への `push`、`main` 向けの `pull_request`、`workflow_dispatch`（手動） |
| 既定の権限 | `contents: read`。秘密の値は使わない |
| Actions の固定 | すべてコミットの SHA で固定し、版をコメントに書く（下の表） |
| ソースの取得 | `actions/checkout` を `persist-credentials: false` で使う |

使う Actions：

| Action | 版 | SHA |
|---|---|---|
| `actions/checkout` | v7.0.1 | `3d3c42e5aac5ba805825da76410c181273ba90b1` |
| `actions/setup-java` | v6.3.0 | `d1374f8ac74474200d16ef8ecee22c7ae7a51880` |
| `gradle/actions/setup-gradle` | v6.5.0 | `e8fca55a592a1b6a1217db26eec54c8faaf5aceb` |
| `gradle/actions/dependency-submission` | v6.5.0 | `e8fca55a592a1b6a1217db26eec54c8faaf5aceb` |
| `actions/upload-artifact` | v7.0.2 | `cf430e030ddbb5b0abf93d22962f4752f3646cd9` |
| `actions/download-artifact`（`release.yml` だけ） | v8.0.2 | `9000827ccba6bdab643e8b6fd33ac0654aef8333` |

### `check` のジョブ

- `ubuntu-24.04`・`macos-15`・`windows-2025` の行列（ランナーの版を固定する。`*-latest` は使わない）で動かし、`fail-fast: false` で 1 つの OS が失敗してもほかは最後まで動かす。ジョブの上限は 20 分、シェルは Windows を含めて `bash`。
- 手順：
  1. ソースを取得する（`persist-credentials: false`）。
  2. Java 25（`distribution: temurin`、`java-version: "25"`）を入れる。
  3. `gradle/actions/setup-gradle` で Wrapper の検証とキャッシュを行う。
  4. Linux だけ：cloc 2.12 を版と SHA-256 で固定して入れ、`cloc --version` を確かめる（19.10）。
  5. `./gradlew check --console=plain`（環境変数 `FSA_REQUIRE_CLOC`・`FSA_CLOC_LIVE` は Linux で `true`、macOS と Windows で `false`）。
  6. `./gradlew bootJar --console=plain`。
  7. 実行可能 JAR の起動の確かめ：`v="$(./gradlew -q printVersion | tr -d '\r')"` で版を取り、`build/libs/feature-scale-analyzer-$v.jar` があること、`java -jar … --version` の出力（CR を除く）に版が含まれること、`java -jar … --help` が終了コード 0 であることを確かめる。
  8. 成否にかかわらず（`if: always()`）、テストの結果と JaCoCo の報告（`build/reports/tests/`・`build/test-results/`・`build/reports/jacoco/`）を `reports-<OS>` の名前で 14 日保存する（`if-no-files-found: warn`）。

### `dependency-submission` のジョブ

- `main` への `push` のときだけ、`ubuntu-24.04` で動かす。上限は 15 分。
- 書き込みの権限（`contents: write`）はこのジョブにだけ与える。
- ソースを取得し、Java 25 を入れ、`gradle/actions/dependency-submission` で Gradle の依存の一覧を GitHub の依存グラフに送る（19.5）。

## 19.17 ブランチと取り込み

- 開発は `main` 1 本のトランクベースで行う。長く残るブランチ（`develop`・リリース用のブランチ）は作らない。作業は `main` へ直接コミットし、squash はせず個々のコミットを残す。
- 開発者は 1 人のため、プルリクエストでのレビューは必須にしない。
- `main` は GitHub の Ruleset で強制 push（`non_fast_forward`）と削除（`deletion`）だけを禁じ、直接の push はできるままにする。CI を必須の確かめ（required status check）にはせず、push のたびに 3 つの OS の CI の結果を確かめ、失敗すれば次の作業の前に直す。
- `main` に入れるコミットは、3 つの OS の CI すべてで通っていることを条件にする。例外は、按分の規則と総量の整合のテストを先に書いたときの、失敗するテストだけのコミットとする。このコミットは CI が失敗することを認め、次の実装のコミットで通る状態に戻す。失敗を認めるコミットは連続して 1 つまでとし、CI の側では特別な扱いをしない。
