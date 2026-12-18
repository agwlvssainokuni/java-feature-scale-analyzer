# サンプル：Feature Scale Analyzer 自身の計測

Feature Scale Analyzer（fsa）0.1.7 で、このリポジトリ自身のソース（`src/main/java` の 164 ファイル、メソッド 921 件）を計測した結果です（実行ID 20261218T131941Z-0d3529b4）。
ツールの出力（`report.md`・`result/`・`intermediate/`）を、手を加えずに（下の「絶対パスの置き換え」を除く）`output/` に入れています。

- 要約のレポート：[`output/20261218T131941Z-0d3529b4/report.md`](output/20261218T131941Z-0d3529b4/report.md)
- 機能別・枠別の値：`output/20261218T131941Z-0d3529b4/result/`（jsonl・json・csv）
- 中間データ（ファイル・型・メソッド・呼び出し箇所・未解決の呼び出し・到達など）：`output/20261218T131941Z-0d3529b4/intermediate/`

## 何を計測したか

| ファイル | 中身 |
|---|---|
| [`fsa.yaml`](fsa.yaml) | 設定ファイル。対象はリポジトリのルート（`../..`）。テストのソース・`samples/**`・`buildSrc/**`・`src/nullawayCanary/**`（NullAway が効いていることを確かめる、わざと違反するサンプル。ツールのソースではない）は対象から外し、型の解決に、配布する JAR に同梱した依存 JAR（`build/self-analysis-cp/`）を使う |
| [`entrypoints.yaml`](entrypoints.yaml) | 機能の定義。3 つのコマンドを 3 つの機能にする |
| [`platform.yaml`](platform.yaml) | 基盤コードの定義。3 つのコマンドが共通に使う部品を基盤・共通枠（PLATFORM）に入れる |

### 3 つの機能と基盤の決め方

- 機能は、ツールの 3 つのコマンドです。`fsa suggest-entrypoints` のひな形（`FsaRunner#run` だけが拾われた）から、各コマンドの入口のメソッドを機能の起点として書き直しました。
  - `ANALYZE`：`cherry.fsa.cli.AnalyzeCommand#call()`（プロジェクトを解析し、機能別のコード規模を出力する）
  - `REPORT`：`cherry.fsa.cli.ReportCommand#call()`（保存済みの中間データから、按分と出力をやり直す）
  - `SUGGEST_ENTRYPOINTS`：`cherry.fsa.cli.SuggestEntrypointsCommand#call()`（エントリポイントの候補を拾い、ひな形を出力する）
- 各機能の起点には、`call()` に加えて、Spring がそのコマンドを組み立てるときに呼ぶ `cherry.fsa.app.FsaConfiguration` の `@Bean` のメソッド（コマンドそのものと、コマンドに注入する部品）も入れています。
  - コマンドは組み立て済みの部品を受け取って使うだけなので、`call()` からたどるだけでは、部品のコンストラクタ（例：`JarInspector#<init>()`、`SymbolSolverCallGraphBuilder#<init>(...)`）に届かず、未到達（UNREACHED）に入るためです。
  - 例：`ANALYZE` には `analyzeCommand`・`callGraphBuilder`・`structureAnalyzer` など 13 の `@Bean` のメソッド、`REPORT` には `reportCommand` など 8、`SUGGEST_ENTRYPOINTS` には `suggestEntrypointsCommand` など 6 を入れました。複数のコマンドが使う部品（`runStore`・`messages` など）は、使うすべての機能に入れています（按分の方式で分けられます）。
  - `FsaConfiguration` 自身は `cherry.fsa.app` にあるので、その行は基盤・共通枠に数えたままです（起点にしても、基盤の規則に当てはまった行は機能へは按分しません）。
  - 0.1.1 で計測したとき、組み立てのメソッドを起点に入れる前（`call()` だけ）は、未到達が 1,859.05 行（12.6%）でした。入れた後は 1,630.44 行（11.1%）でした（0.1.2 では 946.05 行、6.4%。下の「record のコンストラクタの辺の不具合を直す前（0.1.1）と後（0.1.2）」。0.1.3 では 216.20 行、1.5%。下の「互換のコードを片づける前（0.1.2）と後（0.1.3）」。0.1.4 では 103.87 行、0.7%。下の「暗黙の close() と抽象メソッドの宣言の辺を直す前（0.1.3）と後（0.1.4）」。0.1.5 でも 103.87 行、0.7%。下の「依存の更新の前（0.1.4）と後（0.1.5）」。0.1.6 では 138.13 行、0.9%。下の「null の注釈を付ける前（0.1.5）と後（0.1.6）」。0.1.7 でも 138.13 行、0.9%。下の「依存の更新の前（0.1.6）と後（0.1.7）」）。
- 基盤・共通枠には、どのコマンドも使い、特定の機能のものとは言えない次の部品を入れています（[`platform.yaml`](platform.yaml)）。
  - **パッケージ（ファイル単位）**：`app-bootstrap`（`cherry.fsa.app`、起動の部品）・`core-model`（`cherry.fsa.core`、共通の型）・`messages`（`cherry.fsa.messages`、文言）。クラス単位の規則はメソッドの行にだけ当てはまり、enum の定数などのメソッドの外の行が未到達に残るため、ファイル単位の規則にしています。
  - **ライブラリから呼ばれる差し込み口（クラス単位）**：JavaParser の型の解決の部品の実装（`callgraph.SafeJarTypeSolver`・`callgraph.SourceTypeSolver`）、型の解決のキャッシュ（`callgraph.TypeResolution$TypeNameCache`）、Jackson・SnakeYAML から呼ばれる `definition.SafeDocuments` の中のクラス（`CheckingYamlFactory`・`CheckingYamlParser`・`TreeReader`）。ライブラリが呼ぶメソッドは、ソースの中の誰からも呼ばれていないように見えるため、起点からはたどれません。
  - **起動とエラー表示の経路（クラス単位）**：`cli.FsaCommandLine`・`cli.FsaCommand`・`cli.InputErrorPrinter`・`cli.ToolVersion`。実際の入口は `FsaRunner#run` で、3 つのコマンドに共通です（機能の起点はコマンドの `call()` なので、ここには届きません）。
- 按分の方式は `EQUAL_REACH`（複数の機能が到達したメソッドの行を、到達した機能の数で均等に分ける）です。

## 計測のし直し方

リポジトリのルートで、次を順に実行します。

### macOS・Linux

macOS で、この手順のとおりに実行して確かめています（Linux は同じコマンドで動くはずですが、手元では確かめていません）。

```bash
# 1. 実行可能 JAR を作る（build/libs/feature-scale-analyzer-0.1.7.jar）
./gradlew bootJar

# 2. JAR に同梱した依存 JAR を build/self-analysis-cp/ に取り出す（型の解決に使う）
rm -rf build/self-analysis-cp
unzip -q -j -o build/libs/feature-scale-analyzer-0.1.7.jar 'BOOT-INF/lib/*' -d build/self-analysis-cp

# 3. 計測する（出力は samples/self-analysis/output/<実行ID>/）
java -jar build/libs/feature-scale-analyzer-0.1.7.jar analyze --config samples/self-analysis/fsa.yaml
```

### Windows（PowerShell）

**この手順は Windows では確かめていません**（手元に Windows の環境がないため）。macOS の手順を PowerShell に置き換えたものです。手順 2 の `jar --extract --file … --dir … BOOT-INF/lib/`（JDK 25 の `jar` コマンド）が `BOOT-INF/lib/` の 36 個の JAR だけを取り出すことは、macOS で確かめています。

```powershell
# 1. 実行可能 JAR を作る（build\libs\feature-scale-analyzer-0.1.7.jar）
.\gradlew.bat bootJar

# 2. JAR に同梱した依存 JAR を build\self-analysis-cp\ に取り出す（型の解決に使う）
#    JDK の jar コマンドで BOOT-INF/lib/ だけを一時のディレクトリに展開し、その中の *.jar を移す
if (Test-Path build\self-analysis-cp) { Remove-Item -Recurse -Force build\self-analysis-cp }
if (Test-Path build\self-analysis-jar) { Remove-Item -Recurse -Force build\self-analysis-jar }
jar --extract --file build\libs\feature-scale-analyzer-0.1.7.jar --dir build\self-analysis-jar BOOT-INF/lib/
New-Item -ItemType Directory -Force build\self-analysis-cp | Out-Null
Move-Item build\self-analysis-jar\BOOT-INF\lib\*.jar build\self-analysis-cp\

# 3. 計測する（出力は samples\self-analysis\output\<実行ID>\）
java -jar build\libs\feature-scale-analyzer-0.1.7.jar analyze --config samples\self-analysis\fsa.yaml
```

`jar` コマンドの代わりに `Expand-Archive` も使えます。ただし `Expand-Archive` は拡張子が `.zip` のファイルしか受け付けないため、JAR を `.zip` の名前で写してから展開します（`Copy-Item build\libs\feature-scale-analyzer-0.1.7.jar build\self-analysis-jar.zip` の後に `Expand-Archive build\self-analysis-jar.zip -DestinationPath build\self-analysis-jar`）。

### 入れ直すとき

実行するたびに新しい実行ID のディレクトリができます。サンプルとして入れ直すときは、前の出力を消してから実行し、`output/` に 1 回分だけを置きます。その後、下の「絶対パスの置き換え」のとおり、`report.md` と `intermediate/run.json` の中のリポジトリのルートの絶対パスを `<repo>` に置き換えます（どの OS でも、リポジトリを置いたディレクトリの絶対パスそのものを置き換えます。Windows ではパスの区切りが `\` で、JSON の `run.json` の中では `\\` と書かれる点に注意してください）。置き換えた後、`samples/` の中に手元の PC のパス（ホームディレクトリや一時ディレクトリの下のパス）やユーザー名が残っていないことを確かめます。

## 結果の要点

総量の整合（各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量）は code・comment・blank のすべてで OK です。

| 項目（0.1.7、実行ID 20261218T131941Z-0d3529b4） | code |
|---|---:|
| 全体総量 | 14,969 |
| ANALYZE | 6,577.69 |
| REPORT | 3,451.45 |
| SUGGEST_ENTRYPOINTS | 2,578.00 |
| 基盤・共通枠 | 2,223.73 |
| 未到達 UNREACHED | 138.13（0.9%） |
| 未帰属 UNATTRIBUTED・解析不可 UNPARSED | 0 |

ファイル 164、メソッド 921、呼び出し箇所 2,599、未解決の呼び出し 87 です。

### 依存の更新の前（0.1.6）と後（0.1.7）

0.1.7 では、同梱の JavaParser を 3.29.0 に（あわせて javassist は 3.33.0-GA に）、Spring Boot を 4.2.1 に、ビルドの時だけ使う Error Prone を 2.54.0 に上げました。JavaParser 3.29.0 はメソッドの中で宣言した enum（ローカルの enum）を構文解析できるので、それをローカルのクラス・record と同じに扱うようにしました（このリポジトリのソースにはローカルの enum はありません）。

- **同じ入力での比べ**：JavaParser を上げる直前のソース（Spring Boot 4.2.1・Error Prone 2.54.0 に上げた後）を、このサンプルの定義（`fsa.yaml`）で、そのソースから作った JAR と、JavaParser を上げた後の JAR で計測して比べました（型の解決に使う依存 JAR は、どちらも上げる前の JAR に同梱したもの）。ローカルの enum を扱う直しを入れた後の JAR でも、結果は同じでした。メソッド・呼び出し箇所の組・到達・機能ごとの値・4 つの枠は同じで、違うのは未解決の呼び出しだけでした（91 件 → 87 件）。
  - JavaParser の型の解決の部品が扱えなかった 4 件（`TypeResolution.java` の `elements.add(inner.apply(...))` の 3 件の `MethodAmbiguityException` と、`CallSiteCollector.java` の `position.or(node::getBegin).orElse(Position.HOME)` の `UnsolvedSymbolException`）が解決できるようになりました。どれも呼び出し先が JDK のメソッドなので、辺は増えません。
  - `TypeNameResolver.java:266` の `Class.forName(n, false, ClassLoader.getPlatformClassLoader())` は、部品が `Class#forName` に解決できるようになり、理由が `NOT_IN_SOURCE` から、決めてある動的な呼び出しの `DYNAMIC` に変わりました。
- **このサンプル（0.1.7 のソースを 0.1.7 の JAR で計測）**：0.1.6 のサンプル（実行ID 20261201T234007Z-97bb3370）と比べ、ファイル（164）・メソッド（921 件）・到達（機能とメソッドの組 1,402）は同じです。全体総量の code が 9 行増えたのは、ローカルの enum を扱うために足したソースの行（`TypeHierarchy.java` の 7 行、`SymbolSolverCallGraphBuilder.java` の 2 行）で、どれも ANALYZE だけが到達するメソッドとファイルの行なので、ANALYZE が 9.00 増えます。呼び出し箇所の組が 2 つ増えたのも、足した行の中の呼び出しです。

| 項目 | 0.1.6（実行ID 20261201T234007Z-97bb3370） | 0.1.7（実行ID 20261218T131941Z-0d3529b4） | 差 |
|---|---:|---:|---:|
| 全体総量（code） | 14,960 | 14,969 | +9 |
| ANALYZE（code） | 6,568.69 | 6,577.69 | +9.00 |
| 呼び出し箇所 | 2,597 | 2,599 | +2 |
| 未解決の呼び出し | 91 | 87 | −4 |

comment・blank、REPORT・SUGGEST_ENTRYPOINTS・基盤・共通枠・未到達（138.13、0.9%）は 0.1.6 と同じです。

### null の注釈を付ける前（0.1.5）と後（0.1.6）

0.1.6 では、JSpecify の注釈（`@NullMarked`・`@Nullable`）と NullAway を組み込みました。`src/main/java/cherry/fsa/` の 14 のパッケージすべてに `package-info.java`（`@NullMarked`）を置き、null を許す所に `@Nullable` を付け、null にならないと分かっている所に `Objects.requireNonNull` で前提を書きました。ツールの振る舞いと解析の規則は変えていません。

- **同じ入力での比べ**：タグ `v0.1.5` のソースを、このサンプルの定義（`fsa.yaml`）で、0.1.5 の JAR と 0.1.6 の JAR で計測して比べました（型の解決に使う依存 JAR は、どちらも 0.1.5 の JAR に同梱したもの）。`analyze` と、続けて実行した `report` のどちらも、実行ID・元の実行ID・開始時刻・ツールの版と、出力先のパス（別々の出力先を指定したため）のほかは、`result/` と `intermediate/` のすべてのファイルと `report.md` が一致しました。
- **このサンプル（0.1.6 のソースを 0.1.6 の JAR で計測）**：0.1.5 のサンプル（実行ID 20261130T130149Z-f318c259）と比べ、メソッド（921 件）・到達（機能とメソッドの組 1,402）・呼び出し箇所の組（2,597）・未解決の呼び出し（91 件。理由・式・呼び出し元が同じで、行の位置だけがずれる）は同じです。違うのは、今回足したファイルと行の分だけです。

| 項目 | 0.1.5（実行ID 20261130T130149Z-f318c259） | 0.1.6（実行ID 20261201T234007Z-97bb3370） | 差 |
|---|---:|---:|---:|
| ファイル | 150 | 164 | +14 |
| 全体総量（code） | 14,773 | 14,960 | +187 |
| 全体総量（comment） | 6,087 | 6,353 | +266 |
| 全体総量（blank） | 1,659 | 1,691 | +32 |
| ANALYZE（code） | 6,518.14 | 6,568.69 | +50.55 |
| REPORT（code） | 3,410.27 | 3,451.45 | +41.18 |
| SUGGEST_ENTRYPOINTS（code） | 2,564.81 | 2,578.00 | +13.19 |
| 基盤・共通枠（code） | 2,175.91 | 2,223.73 | +47.82 |
| 未到達 UNREACHED（code） | 103.87（0.7%） | 138.13（0.9%） | +34.26 |

- **増えたファイル 14 件**は、パッケージごとの `package-info.java` です（1 件あたり code 3・comment 16・blank 2 行。合わせて code 42・comment 224・blank 28）。メソッドを持たないので、基盤のファイル単位の規則に当てはまる `core`・`messages`・`app` の 3 件（code 9）は基盤・共通枠に、ほかの 11 件（code 33）は未到達に入ります。
- **既にあるファイル 67 件**で増えた行（code 145・comment 42・blank 4）は、`@Nullable` の注釈（整形で宣言が複数の行に分かれた分を含む）、`import`（`org.jspecify.annotations.Nullable` 59 件、`java.util.Objects` 16 件）、`Objects.requireNonNull` による前提の明示と、その理由のコメントです。これらの行は、今までと同じ按分の規則で、そのメソッドや、ファイルのメソッドの外の行の比率（BR3.1）に従って機能・枠へ入ります。
- 未到達が 34.26 行増えたのは、上の `package-info.java` の 33 行と、メソッドの外の行の比率の変化の分（1.26 行）です。

### 依存の更新の前（0.1.4）と後（0.1.5）

0.1.5 では、`report --help` の `--output-dir` の説明の文を直し、同梱の guava を 33.8.0-jre に（あわせて `error_prone_annotations` は 2.52.0 に）、ビルドの時だけ使う commons-lang3 を 3.22.0 に上げました。解析の規則は変えていません。

- **同じ入力での比べ**：タグ `v0.1.4` のソースを、このサンプルの定義（`fsa.yaml`）で、0.1.4 の JAR と 0.1.5 の JAR で計測して比べました（型の解決に使う依存 JAR は、どちらも 0.1.4 の JAR に同梱したもの）。実行ID・開始時刻・ツールの版と、出力先のパス（別々の出力先を指定したため）のほかは、`result/` と `intermediate/` のすべてのファイルと `report.md` が一致しました。
- **このサンプル（0.1.5 のソースを 0.1.5 の JAR で計測）**：0.1.4 のサンプル（実行ID 20261129T134614Z-7ed5aec3）と比べ、全体総量・機能ごとの値と内訳・4 つの枠・到達・呼び出し箇所・未解決の呼び出し（91 件）はすべて同じです。違うのは、実行ID・開始時刻・ツールの版と、`intermediate/run.json` の型の解決に使う依存 JAR の名前（`guava-33.8.0-jre.jar`・`error_prone_annotations-2.52.0.jar`）だけです。0.1.4 からのソースの変更は `cli/ReportCommand.java` の説明の文の 1 行で、行の数と分類が変わらないため、値は変わりません（テストのソースは計測の対象から外しています）。

### 暗黙の close() と抽象メソッドの宣言の辺を直す前（0.1.3）と後（0.1.4）

0.1.4 では、呼び出しグラフの 2 つの取りこぼしを直しました。

- **try-with-resources が暗黙に呼ぶ `close()`**：資源ごとに、資源の静的な型の引数のない `close()` への呼び出しを記録するようにしました（位置は資源の宣言の始まり）。書かれた `r.close()` と同じ規則で、ソースの型なら上書きへ広げ、JDK・依存 JAR の型ならソースの子の型の上書きへの辺か外部の呼び出しにします。
- **抽象メソッドの宣言**：静的に決まった呼び出し先が、本体のないソースのメソッド（インターフェース・抽象クラス・enum の抽象メソッド）なら、その宣言も呼び出し先に加えるようにしました。`dispatchTargetCount` は宣言を含めた数です。本体のある実装がソースにないときは、宣言への辺に加えて、今までどおり `NO_IMPLEMENTATION` の未解決も残します（同じ呼び出し箇所が `callsites.jsonl` と `unresolved.jsonl` の両方に出ます）。実装がラムダだけのとき、今までは辺も未解決も記録しませんでしたが、宣言への辺を作るようにしました。

修正の効果だけを見るため、**同じ 0.1.4 のソースを、0.1.3 の JAR（リリースの添付）と 0.1.4 の JAR で計測して比べました**（サンプルの定義はどちらも同じ）。0.1.4 の列は、0.1.4 のサンプルの出力の値です（0.1.5 のサンプルの値も同じです）。

| 項目（同じ 0.1.4 のソース） | 0.1.3 の JAR | 0.1.4 の JAR（実行ID 20261129T134614Z-7ed5aec3） |
|---|---:|---:|
| 全体総量（code） | 14,773 | 14,773 |
| ANALYZE（code） | 6,449.87 | 6,518.14 |
| REPORT（code） | 3,383.04 | 3,410.27 |
| SUGGEST_ENTRYPOINTS（code） | 2,547.99 | 2,564.81 |
| 基盤・共通枠（code） | 2,175.91 | 2,175.91 |
| 未到達 UNREACHED（code） | 216.19（1.5%） | 103.87（0.7%） |
| 未到達 UNREACHED（comment） | 572.45 | 170.71 |
| 到達（機能とメソッドの組） | 1,352 | 1,402 |
| 到達したメソッド | 795 | 828 |
| 呼び出し箇所（`callsites.jsonl` の行） | 2,517 | 2,597 |
| 外部の呼び出しの数（`--verbose` のログの `external calls`） | 4,815 | 4,843 |
| 未解決の呼び出し | 91 | 91 |

- **新しく到達したメソッドは 33 件**です。暗黙の `close()` の 3 件（`TypeResolution#close()`・`CsvReportWriter$Csv#close()`・`IntermediateRecordWriter$JsonLines#close()`）と、抽象メソッドの宣言 30 件（`AllocationEngine#allocate(...)`・`CallEdgeContributor#contribute(...)`・`VerboseLogging#enable()`・`DocumentNode#line()`・`RunStore` の 5 つ・`FileOps` の 5 つなど。うち `Messages#text(...)` は、ファイル単位の基盤の規則 `messages` に当てはまるので値は基盤・共通枠のまま）です。
- 0.1.3 の JAR で到達していたメソッド（機能とシグネチャの組）は、すべて 0.1.4 の JAR でも到達しています（到達の集合は増えただけ）。
- 未到達（code）は 112.32 行減りました。メソッドの中の行で 63 行（暗黙の `close()` の 25 行と、抽象メソッドの宣言の 38 行）、残りは、それらのファイルのメソッドの外の行が、按分の規則（BR3.1）の比率の変化で機能へ移った分です。宣言の Javadoc が機能へ入るので、comment の未到達は 401.74 行減りました。
- 呼び出し箇所が 80 行増えたのは、抽象メソッドの宣言への辺（72 行。実装へ広げていた呼び出し箇所では行が 1 つ増え、実装がラムダだけで何も記録していなかった呼び出し箇所では新しい行になる）と、暗黙の `close()` の辺（8 行。ソースの型の資源の 8 か所）の分です。JDK・依存 JAR の型の資源（28 か所）は外部の呼び出しとして数えるので、外部の呼び出しの数が 28 増えました。
- 未解決の呼び出し 91 件は、理由・式・位置で比べて 0.1.3 の JAR と同じです。`NO_IMPLEMENTATION` の 4 件（`cli/ConfigFileReader.java:141` の `root.line()` など）は、0.1.4 では宣言（`DocumentNode#line()`）への辺もあります。
- どこからも呼ばれていない `DocumentNode#column()` は、0.1.4 でも未到達です（呼び出し先にも出ません）。
- 総量の整合は、正確な分数で差 0 です。
- 残る未到達（103.87 行）の主なものは、ユーティリティクラスの `private` コンストラクタ（作らせないための書き方。25 件）、テストからだけ使うメソッド（`ClasspathSpec#empty()`・`ParsedSources#empty()`・`ScanRequest#of(...)` など）、未解決の呼び出しの先のメソッド（`PlatformMatcher#packageOf`・`simpleName`・`IntermediateData$UnparsedFile#<init>(...)`）、ライブラリから呼ばれる `DefaultAllocationEngine$RatioKey#compareTo(...)`、どこからも呼ばれない `DocumentNode#column()` と、それらのファイルのメソッドの外の行、メソッドのない `report/Format.java`・`suggest/TriggerKind.java`（各 7 行）です。

### 互換のコードを片づける前（0.1.2）と後（0.1.3）

0.1.3 では、`src/main` から呼ばれず、テストからだけ使われていた互換用のコンストラクタ・メソッド 16 件を消しました（テストは残る形で作るよう書き換えました）。

- コンストラクタ 8 件：`EffectiveSettings`（8 引数）・`MethodUnit`（8 引数）・`AllocationResult`（9 引数）・`ReportModel`（6 引数）・`FileLineProfile`（4 引数）・`scan.Module`（2 引数）・`FeatureReach`（4 引数）・`CallGraph`（3 引数）
- メソッド 8 件：`RunStore#writeIntermediate` の 7 引数の形、`Reconciliation#of` の 1 引数の形、`FeatureTotals#zero`、`DisplayRounding#display`、`CallGraphBuilder#create()` の引数なしの形、`SyntheticMethods#contains`、`ParsedSources#enclosingTypeName`、`AnnotationCatalog#isSourceAnnotation`

あわせて、クラスの中（クラスの中の record の中を含む）に入れ子になった enum の `this(...)` が、外側のクラスのコンストラクタへの辺になっていた不具合を直しました。このリポジトリのソースには、`this(...)` で委ねるコンストラクタを持つ入れ子の enum はないので、この修正では計測の値は変わりません（修正で `SymbolSolverCallGraphBuilder` の import が 1 行増え、メソッド `insideRecord(Node)` が `insideClass(Node)` に名前が変わっただけです）。

| 項目 | 片づける前（0.1.2、実行ID 20261129T095921Z-998c33e9） | 片づけた後（0.1.3、実行ID 20261129T104629Z-c28cc609） |
|---|---:|---:|
| 全体総量（code） | 14,821 | 14,678 |
| ANALYZE（code） | 6,311.09 | 6,357.53 |
| REPORT（code） | 3,356.58 | 3,381.71 |
| SUGGEST_ENTRYPOINTS（code） | 2,524.96 | 2,546.66 |
| 基盤・共通枠（code） | 2,175.91 | 2,175.91 |
| 未到達 UNREACHED（code） | 452.46（3.1%） | 216.20（1.5%） |
| メソッド | 933 | 917 |
| 到達（機能とメソッドの組） | 1,348 | 1,348 |
| 呼び出し箇所 | 2,505 | 2,490 |
| 未解決の呼び出し | 91 | 91 |

- 消した 16 件は、`intermediate/methods.jsonl` からなくなりました。0.1.2 でも、どの機能からも到達していませんでした（未到達でした）。
- 到達したメソッドの集合（機能とシグネチャの組）は、名前の変わった `insideRecord(Node)` → `insideClass(Node)` を除いて 0.1.2 と同じです。新しく到達したメソッドはなく、メソッドの中の行の機能への按分も 0.1.2 と同じです（差 0）。
- 未解決の呼び出し 91 件の理由ごとの件数も 0.1.2 と同じです。
- 全体総量が 143 行減ったのは、消したコードの分です。
- **機能の値が合わせて 93.26 行増えたのは、メソッドの外の行の分け方によるもの**です。メソッドの外の行（import・型の宣言の行・フィールド・閉じ括弧など）は、そのファイルのメソッドの中の行の行き先の比率で分けます（按分の規則 BR3.1）。片づけで未到達のメソッドを消したファイルでは比率が機能の側へ寄り、それまで未到達に入っていたメソッドの外の行の一部が機能へ移りました。増えたのは、片づけた 16 ファイル（多いもの：`run/EffectiveSettings.java` +27.68、`structure/MethodUnit.java` +16.18、`allocation/AllocationResult.java` +12.50、`report/ReportModel.java` +9.57、`allocation/FeatureTotals.java` +5.21）と、修正で import が 1 行増えた `callgraph/SymbolSolverCallGraphBuilder.java`（+1）だけです。
- この作業の要件では「機能別の値は 0.1.2 より増えない（修正で増えた行の分を除く）」としていましたが、上のメソッドの外の行の移り変わりを見込んでいませんでした。この基準は「メソッドの中の按分と到達の集合は変わらない。メソッドの外の行は、BR3.1 の比率の変化の分だけ機能へ移る」と読み替えることを、ご本人が判断しました（2026-11-29）。
- 残る未到達（216.20 行）の主なものは、ユーティリティクラスの `private` コンストラクタ（作らせないための書き方）、抽象メソッドの宣言、try-with-resources が暗黙に呼ぶ `close()`、未解決の呼び出しの先のメソッド（`PlatformMatcher#packageOf`・`simpleName` など）と、それらのファイルのメソッドの外の行です。

### 基盤の定義を広げる前と後（0.1.2）

未到達に残っていた行のうち、実際には使われている、または使われないのが設計どおりの部品（基盤のパッケージのメソッドの外の行、ライブラリから呼ばれる差し込み口、起動とエラー表示の経路）を、基盤・共通枠に入れるよう定義を広げました（上の「3 つの機能と基盤の決め方」）。ツールは同じ 0.1.2 で、変えたのは `platform.yaml` だけです。

| 項目 | 広げる前（実行ID 20261129T091930Z-f64671d0） | 広げた後（実行ID 20261129T095921Z-998c33e9） |
|---|---:|---:|
| ANALYZE（code） | 6,538.13 | 6,311.09 |
| REPORT（code） | 3,414.21 | 3,356.58 |
| SUGGEST_ENTRYPOINTS（code） | 2,582.60 | 2,524.96 |
| 基盤・共通枠（code） | 1,340.00 | 2,175.91 |
| 未到達 UNREACHED（code） | 946.05（6.4%） | 452.46（3.1%） |

- 機能の値が少し減ったのは、`FsaCommandLine`・`ToolVersion` などのうち機能から到達していた行も、基盤の規則に当てはまって基盤に数えるようになったためです（基盤の規則に当てはまった行は、到達していても機能へは按分しません）。
- 残る未到達（452.46 行）の主なものは、`src/main` から呼ばれない互換用のコンストラクタ・メソッド（record の引数の少ない古い形、`RunStore#writeIntermediate` の互換の形など。テストからだけ使われる。0.1.3 で消した）、ユーティリティクラスの `private` コンストラクタ（作らせないための書き方）、try-with-resources が暗黙に呼ぶ `close()`、未解決の呼び出しの先のメソッドと、それらのファイルのメソッドの外の行です。

### record のコンストラクタの辺の不具合を直す前（0.1.1）と後（0.1.2）

0.1.1 では、compact constructor を持つ record の `new R(...)`（例：`new MethodUnit(...)`）が、型の解決の部品（JavaParser 3.28.2）の中で「宣言の位置を持たない暗黙の正準コンストラクタ」に解決され、ソースの compact constructor に結び付けられずに、辺にも未解決にもならず外部の呼び出しとして数えられて消えていました。そのため compact constructor とその中から呼ぶメソッドが到達せず、未到達に入っていました。0.1.2 で次のとおり直しました。

- `new R(...)` が暗黙の正準コンストラクタに解決されたときは、R の compact constructor（構造の解析と同じ名前 `R#<init>(部品の型)`）への辺にします。
- ソースの型のコンストラクタに解決されたのに、ソースのメソッドに結び付けられないときは、外部の呼び出しに数えず、未解決（`NOT_IN_SOURCE`）として残します。診断のメッセージは `NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): 式` の形で、ほかの `NOT_IN_SOURCE` と見分けられます（出力の項目は増やしていません）。
- クラスの中に入れ子になった record の `this(...)` が、外側のクラスのコンストラクタに解決されていた（同じ引数の形のコンストラクタが外側にあるとき）のを、その record のコンストラクタに解決されるよう直しました。

| 項目 | 直す前（0.1.1、実行ID 20261129T081210Z-9ba47b4e） | 直した後（0.1.2、実行ID 20261129T091930Z-f64671d0。基盤の定義を広げる前） |
|---|---:|---:|
| 全体総量（code） | 14,748 | 14,821 |
| ANALYZE（code） | 6,120.51 | 6,538.13 |
| REPORT（code） | 3,234.04 | 3,414.21 |
| SUGGEST_ENTRYPOINTS（code） | 2,423.01 | 2,582.60 |
| 基盤・共通枠（code） | 1,340.00 | 1,340.00 |
| 未到達 UNREACHED（code） | 1,630.44（11.1%） | 946.05（6.4%） |
| 呼び出し箇所 | 2,339 | 2,505 |
| 外部の呼び出しの数（`--verbose` のログの `external calls`） | 4,911 | 4,779 |
| 未解決の呼び出し | 91 | 91 |
| うち `NOT_IN_SOURCE(unmapped source constructor …)` | — | 0 |
| compact constructor を持つ record のうち、`new` からの辺があるもの | 0 / 68 | 67 / 68 |

- 全体総量が 73 行増えたのは、この修正（record のコンストラクタの辺と、入れ子・ローカルの record の `this(...)` の扱い）でツールのソースが増えたためです（計測の決まりは変えていません）。
- 未解決の呼び出し 91 件は、理由と式の組で比べて 0.1.1 と同じです（この修正で増えた未解決・減った未解決はありません）。
- **結び付けられないソースのコンストラクタの未解決（`NOT_IN_SOURCE(unmapped source constructor …)`）は 0 件です。** `intermediate/diagnostics.jsonl` に、このメッセージで始まる診断はありません。
- 0.1.1 の外部の呼び出しの数は出力のファイルにないため、0.1.1 の JAR を `--verbose` で同じ設定で実行し直して、ログの `call graph: … external calls` の値を取りました。

#### `new` からの辺がない 1 つの record（`IntermediateData$UnparsedFile`）

compact constructor を持つ record 68 個は、すべてソースの中で `new` されています。直した後、`new` の式 154 か所のうち 152 か所に辺があり、record 単位では 67 個に辺があります。残る 1 個 `cherry.fsa.run.IntermediateData$UnparsedFile` は、これを `new` する唯一の式（`run/IntermediateDataReader.java:392`　`new IntermediateData.UnparsedFile(r.relativePath(), r.parseFailureReason())`）が、未解決（`NOT_IN_SOURCE`）として見える形で残っているためです（同じラムダの中の `:388` の `new AllocationInput.FileInput(...)` も同じですが、`AllocationInput$FileInput` にはほかの場所からの辺があります）。

- 原因は今回の不具合ではなく、0.1.1 からある別の制約です。`IntermediateRecordReader.forEach(..., (r, line) -> {...})` のラムダの引数 `r` の型を型の解決の部品が推論できず、`r.relativePath()` などが RESOLVER_ERROR、引数の型が分からない `new` が `NOT_IN_SOURCE` になります。0.1.1 でも同じ式が同じ理由で未解決でした。
- この不具合の修正の合否の基準のうち「ソースの中で `new` されている compact constructor のすべてに辺がある」は、「今回の不具合（暗黙の正準コンストラクタへの解決が外部の呼び出しに数えられて消えること）で辺が消えていないこと」と読み、この 1 件は別の原因による見える未解決として扱う、とご本人が判断しました（2026-11-29）。

### 型の解決の不具合を直す前（0.1.0）と後（0.1.1）

0.1.0 では、呼び出しグラフを作るときに構文木に型の解決の仕組み（SymbolResolver）が付いておらず、record の読み出し・compact constructor・ラムダや stream を引数にする呼び出し・入れ子の型の中の呼び出しの多くが `Symbol resolution not configured` で失敗して RESOLVER_ERROR になり、呼び出しの辺が欠けて到達が途中で切れていました。0.1.1 で直しました。

| 項目 | 直す前（0.1.0、実行ID 20261129T063122Z-dac2ab4c） | 直した後（0.1.1、実行ID 20261129T081210Z-9ba47b4e） |
|---|---:|---:|
| 全体総量（code） | 14,688 | 14,748 |
| ANALYZE（code） | 589.60 | 6,120.51 |
| REPORT（code） | 2,463.00 | 3,234.04 |
| SUGGEST_ENTRYPOINTS（code） | 1,148.43 | 2,423.01 |
| 基盤・共通枠（code） | 1,340.00 | 1,340.00 |
| 未到達 UNREACHED（code） | 9,146.98（62.3%） | 1,630.44（11.1%） |
| 呼び出し箇所 | — | 2,339 |
| 未解決の呼び出し | 2,896 | 91 |
| うち RESOLVER_ERROR | 2,261 | 36 |
| うち RECEIVER_UNKNOWN | 368 | 16 |
| うち NOT_IN_SOURCE | 178 | 20 |
| うち AMBIGUOUS | 86 | 15 |
| うち NO_IMPLEMENTATION | 3 | 4 |

- 直した後の列は、組み立てのメソッド（`FsaConfiguration` の `@Bean`）も起点に入れた定義での値です。直す前の列は `call()` だけを起点にした定義での値なので、機能別の値と未到達には、定義の違いの分（未到達で約 229 行）も含まれます。型の解決の修正だけの効果は、同じ定義（`call()` だけ）で 9,146.98 行（62.3%）→ 1,859.05 行（12.6%）でした。
- 全体総量が 60 行増えたのは、この修正（型の解決の修正と、RESOLVER_ERROR の原因の例外を診断に出す直し）でツールのソースが増えたためです（計測の決まりは変えていません）。
- ANALYZE は解析の全体（①規模計測・②到達解析・③按分と出力）を通り、REPORT は③だけなので、正しく到達すれば ANALYZE のほうが大きくなります。直す前は逆（ANALYZE 589.60 ＜ REPORT 2,463.00）でしたが、直した後は ANALYZE のほうが大きくなりました。
- 直した後の `--verbose` のログに `Symbol resolution not configured` は出ません（RESOLVER_ERROR のうち、この例外によるものは 0 件）。

### 0.1.7 で残る未解決の呼び出し（87 件）

すべては `output/20261218T131941Z-0d3529b4/intermediate/unresolved.jsonl` にあります。0.1.6 からは、上の「依存の更新の前（0.1.6）と後（0.1.7）」のとおり、RESOLVER_ERROR が 4 件減り、NOT_IN_SOURCE の 1 件が DYNAMIC に変わりました（見本の行の番号は、0.1.7 のソースのものです）。ファイルは `src/main/java/cherry/fsa/` からの相対です。

| 理由 | 件数 | 主な原因 | 見本（ファイル：行　式） |
|---|---:|---|---|
| RESOLVER_ERROR | 32 | JavaParser 3.29.0 の型の解決の部品が扱えない形（ラムダの型の制約 `ResolvedLambdaConstraintType`、`switch` の `yield` やラムダの本体の文の中の式の型、型変数を含むメソッド参照など） | `allocation/DefaultAllocationEngine.java:127　methodsByFile.computeIfAbsent(method.relativePath(), k -> new ArrayList<>()).add(method)`、`allocation/PlatformMatcher.java:114　packageOf(m.declaringType())` |
| NOT_IN_SOURCE | 19 | 引数や受け手の型が、ソースにも JDK にも指定した依存 JAR にも見つからない（`Comparator.comparing(...).thenComparing(...)` の長い連鎖の途中で型の推論が切れるもの、ラムダの引数の読み出しを引数にする `new` など）。結び付けられないソースのコンストラクタ（`NOT_IN_SOURCE(unmapped source constructor …)`）は 0 件 | `allocation/AllocationShare.java:64　Comparator.comparing(AllocationShare::target).thenComparing(...)`、`callgraph/SymbolSolverCallGraphBuilder.java:472　call.getArguments()`、`run/IntermediateDataReader.java:395　new IntermediateData.UnparsedFile(r.relativePath(), r.parseFailureReason())` |
| RECEIVER_UNKNOWN | 16 | 受け手の式の型が分からない（ラムダの引数を受け手にする呼び出しなど） | `allocation/PlatformMatcher.java:111　m.declaringType()` |
| AMBIGUOUS | 15 | メソッド参照の受け取る関数型が決まらず、呼び出し先を 1 つに決められない（名前だけで推測はしない） | `allocation/AllocationShare.java:64　AllocationShare::signature`、`allocation/DefaultAllocationEngine.java:63　RatioKey::ruleId` |
| NO_IMPLEMENTATION | 4 | インターフェースのメソッドに、ソースの中の実装がない（sealed interface の record の暗黙の読み出しで実装されるもの）。0.1.4 からは、同じ呼び出し箇所に宣言（`DocumentNode#line()`）への辺もある | `cli/ConfigFileReader.java:142　root.line()`、`definition/TreeChecks.java:104　node.line()` |
| DYNAMIC | 1 | 動的な呼び出しとして決めてあるメソッド（`Class#forName` など）。呼び出し先がソースの外に解決できても、辺にせず未解決にする | `structure/TypeNameResolver.java:266　Class.forName(n, false, ClassLoader.getPlatformClassLoader())` |

#### RESOLVER_ERROR の原因（例外のクラス別）

0.1.1 から、RESOLVER_ERROR の診断のメッセージ（`intermediate/diagnostics.jsonl` の `message`）に、原因になった例外のクラスの単純名を `RESOLVER_ERROR(UnsupportedOperationException): 式` の形で付けています（出力の項目は増やしていません）。このツールの不具合による例外（`Symbol resolution not configured` の `IllegalStateException` や `NullPointerException`）を、型の解決の部品の失敗と見分けるためです。32 件の内訳は次のとおりです。

| 原因 | 件数 | 中身 |
|---|---:|---|
| 例外なし（括弧なしの `RESOLVER_ERROR: 式`） | 12 | 型の解決の部品が例外を投げずに「解決できない」と返し、受け手の型は部品で分かるもの。ラムダの引数 `r`・`m` を受け手にする record の読み出し（`r.relativePath()`・`m.declared()` など） |
| `UnsupportedOperationException` | 11 | 部品が扱えない形（ラムダの型の制約など）。`packageOf(m.declaringType())`・`simpleName(m.declaringType())` など |
| `UnsolvedSymbolException` | 8 | 部品が型や名前を見つけられず、自前の解決でも決まらず、受け手の型は部品で分かるもの |
| `MethodAmbiguityException` | 0 | —（0.1.6 の 3 件は、JavaParser 3.29.0 で解決できるようになった） |
| `IllegalStateException` | 1 | `callgraph/TypeHierarchy.java:653` の条件演算子（`? :`）を引数にする呼び出し。`--verbose` のログでは `Resolved type is null for node: …`（JavaParser の部品が条件演算子の型を求められない）で、`Symbol resolution not configured` ではありません |
| `NullPointerException` | 0 | — |

## 絶対パスの置き換え

公開するリポジトリに手元の PC の情報を入れないため、ツールの出力のうち次の 2 つのファイルにあったリポジトリのルートの絶対パスを、`<repo>` という文字に置き換えています（ツールの出力の形は変えていません）。

| ファイル | 置き換えた値 |
|---|---|
| `output/20261218T131941Z-0d3529b4/report.md` | 「使った設定」の表の `projectRoot`・`entrypoints`・`platform`・`config`・`outputDir`・`classpath` の値（7 か所） |
| `output/20261218T131941Z-0d3529b4/intermediate/run.json` | `settings` の `projectRoot`・`entrypoints`・`platform`・`config`・`outputDir`・`classpath` の値（41 か所） |

ほかの出力のファイルには絶対パスはなく（パスはすべて対象のルートからの相対）、計測の値は置き換えの影響を受けません。実行ID（`runId`）と開始の日時（`startedAt`）は、実行の記録としてそのまま残しています。
