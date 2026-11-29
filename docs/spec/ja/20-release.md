# 20. リリースと配布

[目次](00-README.md)

fsa はサーバーへ配置するものではなく、開発者が自分の PC で手動で実行する CLI である。この章は、版の付け方、配布物の中身、リリースの手順、戻し方、利用者向けの文書と自己計測のサンプルを定める。ビルドと CI の共通の約束は [開発の約束とテスト](19-development.md) で定める。

## 20.1 版の付け方

- 版はセマンティックバージョニング（`MAJOR.MINOR.PATCH`）とする。採らなかった案：日付による版。
- 初版は `0.1.0` とする。
- 版の唯一の置き場は `build.gradle.kts` の `version` とする。ビルドの時に `fsa-version.properties` に埋め込み、`--version` は `fsa <版>` を出す。`./gradlew -q printVersion` は版だけを 1 行で出す。
- リリースごとに、`main` 上のコミットへ `v<MAJOR>.<MINOR>.<PATCH>` のタグを付ける。
- 版の動かし方：
  - 初版の前の開発の間は `0.1.0-SNAPSHOT` とし、初版のリリースの準備で `0.1.0` にする。
  - リリースの後は `version` をリリースした版のまま置き、次の変更を始めるときに、その変更を出す版（不具合の修正ならパッチを上げた版）へ直接上げる。初版より後は `-SNAPSHOT` の接尾辞を使わない。
  - まだタグを付けて公開していない版は、版を上げずに直してよい（版の使い回しに当たらない）。公開済みのタグと版は使い回さない。
- 版を上げたときは、`./gradlew -q printVersion`、`build/libs/feature-scale-analyzer-<版>.jar` ができること、`java -jar … --version` が `fsa <版>` を出すことを確かめる。README とサンプルの README のコマンドとインストールの例の JAR の名前を新しい版にし、前の版の JAR の名前が残っていないことを検索で確かめる（過去の版を比べる表は除く）。

## 20.2 互換の方針

- コマンド・定義ファイル・設定ファイル・出力などの外部との契約の変更は、ツールの版にも反映する。
- 1.0.0 までは、コマンドのオプション・定義ファイル・出力の形に互換のない変更を入れることがある。このことを README の冒頭に書く。
- 中間データの形式の版は `intermediate/run.json` の `schemaVersion`（`"1.0"`）で表す。互換のない変更では大きい方の番号を上げ、項目の追加は互換のある変更とする（読む側は知らない項目を無視する）。`report` が読む版の決まりは [出力](12-outputs.md) と [report による出力のやり直し](13-report-command.md) で定める。
- 定義ファイルと設定ファイルの `schemaVersion` は `1.x` を受け付ける（[入力の形式](06-inputs.md)）。

## 20.3 配布物

配布物は、依存ライブラリを同梱した 1 つの実行可能 JAR とし、`java -jar` で起動する。利用者の PC には Java 25 の実行環境が要る（配布物に Java は含めない）。

採らなかった案：zip・tar と起動スクリプトの組、実行環境を同梱した配布（jlink・jpackage）。1 つのファイルで 3 つの OS に同じものを配れ、確かめも 1 つの SHA-256 で済むため。

| 項目 | 決定 |
|---|---|
| 作り方 | Spring Boot の Gradle プラグインの `bootJar` |
| ファイルの名前 | `feature-scale-analyzer-<版>.jar` |
| main のクラス | `cherry.fsa.app.FsaApplication` |
| 素の JAR | 作らない（`tasks.jar` を無効にする） |
| jarmode の道具 | 入れない（`includeTools = false`。`spring-boot-jarmode-tools` を `BOOT-INF/lib` に入れないため） |
| 添付のファイル | JAR と、その SHA-256 のファイル `feature-scale-analyzer-<版>.jar.sha256`。GitHub の Releases に添付する |

JAR の項目は、次の 5 つの場所にだけ置く。

| 場所 | 中身 |
|---|---|
| `BOOT-INF/classes/` | ツール自身のクラスと資源 |
| `BOOT-INF/lib/` | 同梱する依存。許可した一覧（[開発の約束とテスト](19-development.md) の 19.5）と一致する |
| `BOOT-INF/classpath.idx`・`BOOT-INF/layers.idx` | Spring Boot の索引 |
| `org/springframework/boot/loader/**` | Spring Boot の起動の部品（`spring-boot-loader`。版は Spring Boot と同じ） |
| `META-INF/` | マニフェスト、`LICENSE`、`NOTICE`、`licenses/` |

テストの時だけの依存とビルドの時だけの道具（JUnit・AssertJ・ArchUnit・spring-boot-test・Error Prone・Spotless・palantir-java-format・JaCoCo など）は入れない。中身は `bootJarTest`（19.12）で確かめる。

## 20.4 ライセンスと NOTICE

- 本ツールは Apache License 2.0 で公開・配布する。リポジトリのルートに `LICENSE` を置く。
- 同梱するライブラリは、Apache License 2.0 と互換のライセンスのものだけを選び、採用の前にライセンスを確かめる（[制約](03-constraints.md)）。選んでよいライセンスは `Apache-2.0`・`EPL-2.0`・`MIT` とする。二重ライセンスのものは選んだ側を許可した一覧の `chosenLicense` に書く（JavaParser の `javaparser-core`・`javaparser-symbol-solver-core` と javassist は `Apache-2.0`、Logback と `jakarta.annotation-api` は `EPL-2.0`）。同梱するバイナリは変更しない。
- 実行可能 JAR には次を入れる。

| JAR の中の場所 | 中身 |
|---|---|
| `META-INF/LICENSE` | ツール自身の LICENSE（Apache License 2.0） |
| `META-INF/NOTICE` | 生成した NOTICE |
| `META-INF/licenses/<ライセンス>.txt` | 選んだライセンスの本文。リポジトリの `gradle/licenses/Apache-2.0.txt`・`EPL-2.0.txt`・`MIT.txt` から写す |
| `META-INF/licenses/<group>/<artifact>/` | 各依存の jar にあった告知のファイル（元の相対パスのまま） |

### NOTICE の作り方

- NOTICE は、許可した一覧と解決した依存（`runtimeClasspath` と、起動の部品を解決する `bootLoader` の設定）から、Gradle のタスク `generateNotice` で `build/generated/notice/NOTICE` に作る。JAR の根に入る起動の部品 `org.springframework.boot:spring-boot-loader`（版は Spring Boot と同じ）も、許可した一覧・NOTICE・ライセンスの表記に載せる。
- 中身は英語で書く（配布物に入る法的な表記のため）。UTF-8（BOM なし）、改行は OS によらず LF とする。
- 先頭にツール自身の告知（`Feature Scale Analyzer`、`Copyright 2026 agwlvssainokuni`、Apache License 2.0 であることと本文の場所）を書き、その後に同梱する依存を `group:artifact` の辞書順に並べる。依存ごとに次を書く。

| 項目 | 内容 |
|---|---|
| 見出し | `group:artifact:version` |
| `Name` | 依存自身の pom の名前 |
| `License` | 選んだライセンス（二重ライセンスなら `chosen from:` で元の表記も書く） |
| `License text` | `META-INF/licenses/<ライセンス>.txt` |
| `Source` | 依存自身の pom の `<url>`、なければ `<scm><url>`、なければ `Maven Central, group:artifact:version` |
| `Copied files` | 写した告知のファイルの一覧。無ければ無いことを書く |

- EPL-2.0 の依存には、ソースが入手先から手に入ることを書く。
- MIT の依存の著作権の表示は、jar の中の告知のファイルに著作権の行があればそれで足りるとする。なければ pom の `<organization><name>`、なければ `<developers>` の名前（並びの順）から `Copyright (c) <名前>` を書く。どれもなければ `see the original distribution: <入手先>` と書き、警告を出す（失敗にはしない）。
- 依存の pom は、その依存自身の pom だけを読み、親の pom はたどらない。`${...}` を含む値は使わない。
- `generateNotice` は、一覧にない依存、一覧にあって解決されない依存、許可していないライセンス、`spring-boot-loader` の版と Spring Boot の版の食い違いで失敗する。
- 依存の告知のファイルは、`collectThirdPartyLicenses` で集める。対象は同梱する依存の jar の `META-INF/` の下（深さは問わない。`META-INF/versions/` を除く）の `.class` でない項目で、ファイル名を小文字にしたものが `license` か `notice` を含むもの。1 つ 1 MB までとし、超えればビルドを失敗させる。
- NOTICE の組み立て、許可したライセンスの確かめ、告知のファイルの選び方、MIT の著作権の表示の決め方は、`buildSrc` の Kotlin の純粋な関数（パッケージ `cherry.fsa.notice`：`Allowlist`・`NoticeBuilder`・`NoticeFiles`・`PomInfo`・`MitCopyright`）に置き、`buildSrc` の JUnit のテストで確かめる。`buildSrc` のテストの依存の版は本体の Version Catalog を読み込んで使う。
- リポジトリの `NOTICE` は生成した NOTICE と同じ内容をコミットし、`checkNotice`（`./gradlew check` に含める）でバイト列で比べる。違えば「`./gradlew generateNotice` の結果（`build/generated/notice/NOTICE`）を NOTICE に写す」よう示して失敗させる。

## 20.5 リリースの手順

リリースは、タグの push で GitHub Actions が Releases の下書きを作り、公開だけを開発者が手で行う。blue/green・canary・rolling、環境の段階、feature flag は使わない（CLI の機能の切り替えは引数で行う）。

1. `main` の最新のコミットを push し、そのコミットで 3 つの OS の CI と `dependency-submission` が通っていることを確かめる。
2. `build.gradle.kts` の `version` をリリースの版にしたコミットが `main` に入っていることを確かめる（20.1）。
3. その `main` の先頭のコミットに `git tag v<版>` を付け、`git push origin v<版>` を実行する。タグを後から付けるときも、その時点の `main` の最新のコミットで CI が通っていることを確かめてから付ける。
4. リリースのワークフロー（20.6）が、タグと版の確かめ、3 つの OS の確かめ、JAR と SHA-256 の作成を通し、Releases の下書きに添付する。
5. 公開の前に下書きを確かめる（20.7）。
6. リリースノートを書いて下書きに入れ、公開する（20.7）。

## 20.6 リリースのワークフロー（`release.yml`）

`.github/workflows/release.yml` は、`push` の `tags: ['v[0-9]+.[0-9]+.[0-9]+']` で動く。既定の権限は `contents: read` とする。ジョブを `verify` → `check` → `build` → `draft` の順に `needs` でつなぎ、前のジョブが失敗すれば下書きを作らない。使う Actions とその SHA は [開発の約束とテスト](19-development.md) の 19.16 と同じとする。

| ジョブ | ランナー・上限 | すること |
|---|---|---|
| `verify` | `ubuntu-24.04`・10 分 | `checkout` を `fetch-depth: 0`・`persist-credentials: false` で行う（`git fetch origin main` はしない）。`git rev-parse --verify --quiet origin/main` で `origin/main` があることを確かめてから、`git merge-base --is-ancestor "$GITHUB_SHA" origin/main` でタグのコミットが `main` の履歴の上にあることを確かめる。タグの版 `${GITHUB_REF_NAME#v}` と `./gradlew -q printVersion` の値（CR を除く）が一致することを確かめる |
| `check` | `ubuntu-24.04`・`macos-15`・`windows-2025` の行列（`fail-fast: false`）・20 分 | `ci.yml` の `check` のジョブと同じ手順（cloc の固定、`./gradlew check`、`bootJar`、JAR の `--version`・`--help`）。報告の保存はしない |
| `build` | `ubuntu-24.04`・15 分 | `./gradlew bootJar` で JAR を作り、`dist/` に写す。`dist/` の中で `sha256sum <JAR の名前> > <JAR の名前>.sha256` を実行し、ファイル名だけを含む（利用者が `sha256sum -c` で確かめられる）形にする。`upload-artifact` で `release-jar` として渡す（保持は 7 日、`if-no-files-found: error`） |
| `draft` | `ubuntu-24.04`・10 分 | このジョブだけ `contents: write`。ソースを取得せず、Gradle もキャッシュも使わず、`download-artifact` と `gh` だけを使う。秘密の値は `GITHUB_TOKEN` だけで、`GH_TOKEN` と `GH_REPO` を環境変数で渡す。シェルは `bash -euo pipefail {0}` |

`draft` のジョブの手順：

1. `download-artifact` で `release-jar` を `dist/` に受け取る。
2. `gh api --paginate "repos/$GH_REPO/releases" --jq '.[].tag_name'` の一覧に同じタグ（下書きを含む）があれば失敗する（`gh release view` は使わない）。
3. JAR と `.sha256` があることを確かめ、`gh release create "$GITHUB_REF_NAME" --draft --verify-tag --title "$GITHUB_REF_NAME" --notes "" <JAR> <JAR>.sha256` で下書きを作る。本文は空で作り（入力を求められて止まらないため）、20.7 で入れる。

## 20.7 公開の前の確かめとリリースノート

### 確かめ

- 下書きの添付が `feature-scale-analyzer-<版>.jar` と `feature-scale-analyzer-<版>.jar.sha256` の 2 つであること。
- 2 つを同じディレクトリに落とし、`sha256sum -c`（macOS では `shasum -a 256 -c`）が OK であること。
- `java -jar feature-scale-analyzer-<版>.jar --version` が `fsa <版>` を出すこと。
- JAR の `BOOT-INF/lib` の guava が 33.7.2-jre 以上で、`commons-lang3` が入っていないこと（ビルドの時だけの依存が紛れ込んでいないこと）。

### リリースノート

- 下書きの本文は日本語と英語の両方で書き、`gh release edit <タグ> --notes-file <ファイル> --draft=true` で入れてから公開する。
- 中身：概要（直した不具合・そのほかの変更）、前の版との比べ（自己計測と公開 OSS の値）、3 つのコマンド、必要なもの（Java 25）、インストールと SHA-256 の確かめ方、セキュリティ（依存の更新）、ライセンス。
- 前の公開済みの版に結果を大きく変える不具合があったときは、本文の最初に新しい版への入れ替えを勧める。

## 20.8 戻し方と公開の後

### 公開の前

| 止まった場所 | すること |
|---|---|
| `verify` | タグか版を直す。公開していないタグは `git push --delete origin <タグ>` と `git tag -d <タグ>` で消し、正しいコミットに付け直す |
| `check`・`build` | 原因を `main` で直し、タグを消して直したコミットに付け直す |
| `draft`（添付の欠けた下書きが残った） | その下書き（公開していないもの）を GitHub の画面か `gh release delete <タグ> --yes` で消してから、失敗したジョブを再実行するかタグを付け直す |
| Actions の組み合わせが原因 | `download-artifact` を前の版（v7.0.0、`37930b1c2abaa49bbe596cd826c3c89aef350131`）に戻して再実行する |

公開していないタグと下書きは、消して付け直してよい。

### 公開の後

- 公開した Release とタグは消さず、Release の本文に問題を書く。
- 公開済みのタグと版の番号は使い回さず、直しは新しいパッチの版として出す。
- 利用者は、一つ前の版の JAR を使えば戻せる。
- 公開の後の見張りは、Dependabot alerts、CI の結果（失敗の知らせ）、GitHub の Issues で行う。ツールは実行時に通信せず、テレメトリを持たない。

## 20.9 利用者向けの文書

| 文書 | 置き場所 | 中身 |
|---|---|---|
| README | `README.md`（日本語）・`README.en.md`（英語） | 概要、必要なもの（Java 25、3 つの OS、メモリの目安）、インストール（20.10）、3 つのコマンドの使い方と例、定義ファイルと設定ファイルの書き方、出力の読み方、終了コード、自己計測のサンプルへの案内、既知の限界、リリースの手順（メンテナー向け。20.5）、ライセンス（LICENSE・NOTICE と JAR の中の場所） |
| 読み方ガイド | `docs/report-guide.md`・`docs/report-guide.en.md` | 出力（`report.md`・`result/`・`intermediate/`）の読み方 |
| 設計書 | `docs/spec/ja/`（この文書）と、同じ章の構成の英語版 | 目的からリリースまでの決定事項 |

- 日本語版と英語版は同じ内容に保ち、見出しと表の行が対応すること、文書の中のリンクとアンカーがたどれることを確かめる。
- README の冒頭に、初版が 0.1.0 であることと 20.2 の互換の方針を書く。
- README の既知の限界には、利用者が結果を読み違えやすい対象外の事項（[範囲](02-scope.md) と各章の「扱わない」事項）を書く。少なくとも次を含める：受け手の型が `Object`（範囲のない型変数を含む）の呼び出しはソースの上書きへ広げないため、`Object` の型でしか呼ばれない上書きは未到達になること（[コールグラフ](09-call-graph.md)）。JDK の型は実行中の JDK 25 の API で解決するため、解析対象が古い Java の版でも JDK 25 にあるメソッドとして扱うこと。
- 文書は、その版の振る舞いだけを根拠に書き、版を上げるたびに直す。文書の版の表記は今の版にし、過去の事実（性能の記録、版を比べる表）は書き換えない。小さな例の値は、その版の JAR で実際に解析して確かめる。

## 20.10 インストールの手順（README に書く）

1. GitHub の Releases から、`feature-scale-analyzer-<版>.jar` と `feature-scale-analyzer-<版>.jar.sha256` を同じディレクトリに落とす。
2. SHA-256 で JAR を確かめる：Linux は `sha256sum -c feature-scale-analyzer-<版>.jar.sha256`、macOS は `shasum -a 256 -c feature-scale-analyzer-<版>.jar.sha256`、Windows（PowerShell）は `Get-FileHash feature-scale-analyzer-<版>.jar -Algorithm SHA256` の値が `.sha256` の先頭の値と同じことを確かめる。
3. `java -jar feature-scale-analyzer-<版>.jar --version` で起動を確かめる。

ソースから作るときは、リポジトリで `./gradlew bootJar`（Windows は `gradlew.bat bootJar`）を実行すると `build/libs/feature-scale-analyzer-<版>.jar` ができる。

## 20.11 自己計測のサンプル（`samples/self-analysis/`）

このツール自身のソースを計測したサンプルをリポジトリに置き、README（日英）から案内する。

### 置くもの

| ファイル | 中身 |
|---|---|
| `fsa.yaml` | 設定ファイル。`projectRoot: ../..`、`entrypoints: ./entrypoints.yaml`、`platform: ./platform.yaml`、`outputDir: ./output`、`format: [jsonl, json, csv, md]`、`allocation: EQUAL_REACH`、`lang: ja`、`includeTests: false`、`exclude: ["samples/**", "buildSrc/**"]`、`classpath: ["../../build/self-analysis-cp"]` |
| `entrypoints.yaml` | 3 つのコマンドを 3 つの機能にする定義（下） |
| `platform.yaml` | 基盤コード定義（下） |
| `README.md` | 日本語の説明（下） |
| `output/<実行 ID>/` | その版の JAR で計測した出力のすべて（`report.md`・`result/`・`intermediate/`）を 1 回分だけ |

### 機能と基盤の決め方

- 機能は 3 つのコマンドとする：`ANALYZE`（`cherry.fsa.cli.AnalyzeCommand#call()`）、`REPORT`（`cherry.fsa.cli.ReportCommand#call()`）、`SUGGEST_ENTRYPOINTS`（`cherry.fsa.cli.SuggestEntrypointsCommand#call()`）。
- 各機能の起点には、`call()` に加えて、Spring がそのコマンドを組み立てるときに呼ぶ `cherry.fsa.app.FsaConfiguration` の `@Bean` のメソッド（コマンドそのものと、コマンドに注入する部品）を入れる。コマンドは組み立て済みの部品を受け取るだけなので、`call()` からたどるだけでは部品のコンストラクタに届かないためである。複数のコマンドが使う部品は、使うすべての機能に入れる。
- 基盤・共通枠には、どのコマンドも使う次の部品を入れる。
  - ファイル単位：`cherry.fsa.app`（起動の部品）、`cherry.fsa.core`（共通の型）、`cherry.fsa.messages`（文言）。クラス単位の規則はメソッドの行にだけ当たり、メソッド外の行が残るため、ファイル単位にする。
  - クラス単位：ライブラリから呼ばれる差し込み口（JavaParser の型の解決の部品の実装 `callgraph.SafeJarTypeSolver`・`callgraph.SourceTypeSolver`、`callgraph.TypeResolution$TypeNameCache`、Jackson・SnakeYAML から呼ばれる `definition.SafeDocuments` の中のクラス）と、起動とエラー表示の経路（`cli.FsaCommandLine`・`cli.FsaCommand`・`cli.InputErrorPrinter`・`cli.ToolVersion`）。
- 按分の方式は `EQUAL_REACH` とする。テストのソース・`samples/**`・`buildSrc/**` は対象から外し、型の解決には配布する JAR に同梱した依存 JAR を `build/self-analysis-cp/` に取り出して使う。

### サンプルの README に書くこと

- 何を計測したか、3 つの機能と基盤の決め方。
- 計測のし直し方を macOS・Linux（bash）と Windows（PowerShell）の両方で書く：`./gradlew bootJar`、同梱の依存 JAR を `build/self-analysis-cp/` に取り出す（bash は `unzip -q -j -o <JAR> 'BOOT-INF/lib/*' -d build/self-analysis-cp`、PowerShell は `jar --extract --file <JAR> --dir build\self-analysis-jar BOOT-INF/lib/` の後に `*.jar` を移す）、`java -jar <JAR> analyze --config samples/self-analysis/fsa.yaml`。確かめていない OS の手順は、確かめていないことを明記する。
- 結果の要点：機能別・基盤・未到達の値、未解決の理由ごとの数と見本。表の値は出力の `result/features.csv`・`result/buckets.csv` の表示の値と一致させ、`reconciliation.json` が OK であることを確かめる。
- 版を上げるたびに、新しい版で計測し直す。前の版の JAR（リリースの添付）と新しい版の JAR で同じソースを計測した比べを書く。
- 絶対パスを置き換えたこと（下）。

### 入れ直し方

- 版を上げて計測し直すときは、前の出力を消してから実行し、`output/` に 1 回分だけを置く。ツールの出力の形は変えない。
- 手元の PC の情報を残さない：`report.md` の「使った設定」の表と `intermediate/run.json` の `settings` の中の、リポジトリのルートの絶対パスを文字列のまま `<repo>` に置き換える（Windows では区切りが `\` で、JSON の中では `\\` と書かれる）。置き換えた後、`samples/` に `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` が残っていないことを検索で確かめる。実行 ID と開始の日時は残す。

### 受け入れの基準（自己計測）

版ごとにこのツール自身を計測し、次をすべて満たすことを確かめる。

- 総量の整合が code・comment・blank のすべてで OK。
- 理由 `RESOLVER_ERROR` の未解決のうち、`Symbol resolution not configured` によるものが 0。
- `unmapped source constructor` による未解決が 0。
- 機能 `ANALYZE` の code が `REPORT` より大きい。
