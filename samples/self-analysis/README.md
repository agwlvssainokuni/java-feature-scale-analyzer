# サンプル：Feature Scale Analyzer 自身の計測

Feature Scale Analyzer（fsa）0.1.1 で、このリポジトリ自身のソース（`src/main/java` の 150 ファイル、メソッド 927 件）を計測した結果です。
ツールの出力（`report.md`・`result/`・`intermediate/`）を、手を加えずに（下の「絶対パスの置き換え」を除く）`output/` に入れています。

- 要約のレポート：[`output/20261129T081210Z-9ba47b4e/report.md`](output/20261129T081210Z-9ba47b4e/report.md)
- 機能別・枠別の値：`output/20261129T081210Z-9ba47b4e/result/`（jsonl・json・csv）
- 中間データ（ファイル・型・メソッド・呼び出し箇所・未解決の呼び出し・到達など）：`output/20261129T081210Z-9ba47b4e/intermediate/`

## 何を計測したか

| ファイル | 中身 |
|---|---|
| [`fsa.yaml`](fsa.yaml) | 設定ファイル。対象はリポジトリのルート（`../..`）。テストのソース・`samples/**`・`buildSrc/**` は対象から外し、型の解決に、配布する JAR に同梱した依存 JAR（`build/self-analysis-cp/`）を使う |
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
  - 組み立てのメソッドを起点に入れる前（`call()` だけ）は、未到達が 1,859.05 行（12.6%）でした。入れた後は 1,630.44 行（11.1%）です。
- 基盤・共通枠は、どのコマンドも使い、特定の機能のものとは言えない次の 3 つのパッケージです。
  - `app-bootstrap`：`cherry.fsa.app`（起動の部品）
  - `core-model`：`cherry.fsa.core`（共通の型）
  - `messages`：`cherry.fsa.messages`（文言）
- 按分の方式は `EQUAL_REACH`（複数の機能が到達したメソッドの行を、到達した機能の数で均等に分ける）です。

## 計測のし直し方

リポジトリのルートで、次を順に実行します。

### macOS・Linux

macOS で、この手順のとおりに実行して確かめています（Linux は同じコマンドで動くはずですが、手元では確かめていません）。

```bash
# 1. 実行可能 JAR を作る（build/libs/feature-scale-analyzer-0.1.2.jar）
./gradlew bootJar

# 2. JAR に同梱した依存 JAR を build/self-analysis-cp/ に取り出す（型の解決に使う）
rm -rf build/self-analysis-cp
unzip -q -j -o build/libs/feature-scale-analyzer-0.1.2.jar 'BOOT-INF/lib/*' -d build/self-analysis-cp

# 3. 計測する（出力は samples/self-analysis/output/<実行ID>/）
java -jar build/libs/feature-scale-analyzer-0.1.2.jar analyze --config samples/self-analysis/fsa.yaml
```

### Windows（PowerShell）

**この手順は Windows では確かめていません**（手元に Windows の環境がないため）。macOS の手順を PowerShell に置き換えたものです。手順 2 の `jar --extract --file … --dir … BOOT-INF/lib/`（JDK 25 の `jar` コマンド）が `BOOT-INF/lib/` の 36 個の JAR だけを取り出すことは、macOS で確かめています。

```powershell
# 1. 実行可能 JAR を作る（build\libs\feature-scale-analyzer-0.1.2.jar）
.\gradlew.bat bootJar

# 2. JAR に同梱した依存 JAR を build\self-analysis-cp\ に取り出す（型の解決に使う）
#    JDK の jar コマンドで BOOT-INF/lib/ だけを一時のディレクトリに展開し、その中の *.jar を移す
if (Test-Path build\self-analysis-cp) { Remove-Item -Recurse -Force build\self-analysis-cp }
if (Test-Path build\self-analysis-jar) { Remove-Item -Recurse -Force build\self-analysis-jar }
jar --extract --file build\libs\feature-scale-analyzer-0.1.2.jar --dir build\self-analysis-jar BOOT-INF/lib/
New-Item -ItemType Directory -Force build\self-analysis-cp | Out-Null
Move-Item build\self-analysis-jar\BOOT-INF\lib\*.jar build\self-analysis-cp\

# 3. 計測する（出力は samples\self-analysis\output\<実行ID>\）
java -jar build\libs\feature-scale-analyzer-0.1.2.jar analyze --config samples\self-analysis\fsa.yaml
```

`jar` コマンドの代わりに `Expand-Archive` も使えます。ただし `Expand-Archive` は拡張子が `.zip` のファイルしか受け付けないため、JAR を `.zip` の名前で写してから展開します（`Copy-Item build\libs\feature-scale-analyzer-0.1.2.jar build\self-analysis-jar.zip` の後に `Expand-Archive build\self-analysis-jar.zip -DestinationPath build\self-analysis-jar`）。

### 入れ直すとき

実行するたびに新しい実行ID のディレクトリができます。サンプルとして入れ直すときは、前の出力を消してから実行し、`output/` に 1 回分だけを置きます。その後、下の「絶対パスの置き換え」のとおり、`report.md` と `intermediate/run.json` の中のリポジトリのルートの絶対パスを `<repo>` に置き換えます（どの OS でも、リポジトリを置いたディレクトリの絶対パスそのものを置き換えます。Windows ではパスの区切りが `\` で、JSON の `run.json` の中では `\\` と書かれる点に注意してください）。置き換えた後、`samples/` の中に手元の PC のパス（ホームディレクトリや一時ディレクトリの下のパス）やユーザー名が残っていないことを確かめます。

## 結果の要点

総量の整合（各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量）は code・comment・blank のすべてで OK です。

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

### 直した後も残る未解決の呼び出し（91 件）

すべては `output/20261129T081210Z-9ba47b4e/intermediate/unresolved.jsonl` にあります。ファイルは `src/main/java/cherry/fsa/` からの相対です。

| 理由 | 件数 | 主な原因 | 見本（ファイル：行　式） |
|---|---:|---|---|
| RESOLVER_ERROR | 36 | JavaParser 3.28.2 の型の解決の部品が扱えない形（ラムダの型の制約 `ResolvedLambdaConstraintType`、`switch` の `yield` やラムダの本体の文の中の式の型、型変数を含むメソッド参照など） | `allocation/DefaultAllocationEngine.java:125　methodsByFile.computeIfAbsent(method.relativePath(), k -> new ArrayList<>()).add(method)`、`allocation/PlatformMatcher.java:106　packageOf(m.declaringType())` |
| NOT_IN_SOURCE | 20 | 引数や受け手の型が、ソースにも JDK にも指定した依存 JAR にも見つからない（`Comparator.comparing(...).thenComparing(...)` の長い連鎖の途中で型の推論が切れるものが多い） | `allocation/AllocationShare.java:63　Comparator.comparing(AllocationShare::target).thenComparing(...)`、`callgraph/SymbolSolverCallGraphBuilder.java:381　call.getArguments()` |
| RECEIVER_UNKNOWN | 16 | 受け手の式の型が分からない（ラムダの引数を受け手にする呼び出しなど） | `allocation/PlatformMatcher.java:103　m.declaringType()` |
| AMBIGUOUS | 15 | メソッド参照の受け取る関数型が決まらず、呼び出し先を 1 つに決められない（名前だけで推測はしない） | `allocation/AllocationShare.java:63　AllocationShare::signature`、`allocation/DefaultAllocationEngine.java:61　RatioKey::ruleId` |
| NO_IMPLEMENTATION | 4 | インターフェースのメソッドに、ソースの中の実装がない（sealed interface の record の暗黙の読み出しで実装されるもの） | `cli/ConfigFileReader.java:137　root.line()`、`definition/TreeChecks.java:103　node.line()` |

#### RESOLVER_ERROR の原因（例外のクラス別）

0.1.1 から、RESOLVER_ERROR の診断のメッセージ（`intermediate/diagnostics.jsonl` の `message`）に、原因になった例外のクラスの単純名を `RESOLVER_ERROR(UnsupportedOperationException): 式` の形で付けています（出力の項目は増やしていません）。このツールの不具合による例外（`Symbol resolution not configured` の `IllegalStateException` や `NullPointerException`）を、型の解決の部品の失敗と見分けるためです。36 件の内訳は次のとおりです。

| 原因 | 件数 | 中身 |
|---|---:|---|
| 例外なし（括弧なしの `RESOLVER_ERROR: 式`） | 12 | 型の解決の部品が例外を投げずに「解決できない」と返し、受け手の型は部品で分かるもの。ラムダの引数 `r`・`m` を受け手にする record の読み出し（`r.relativePath()`・`m.declared()` など） |
| `UnsupportedOperationException` | 11 | 部品が扱えない形（ラムダの型の制約など）。`packageOf(m.declaringType())`・`simpleName(m.declaringType())` など |
| `UnsolvedSymbolException` | 9 | 部品が型や名前を見つけられず、自前の解決でも決まらず、受け手の型は部品で分かるもの |
| `MethodAmbiguityException` | 3 | 部品が呼び出し先を 1 つに決められない（`TypeResolution.java:110`・`111`・`114` の `elements.add(inner.apply(...))`） |
| `IllegalStateException` | 1 | `callgraph/TypeHierarchy.java:628` の条件演算子（`? :`）を引数にする呼び出し。`--verbose` のログでは `Resolved type is null for node: …`（JavaParser の部品が条件演算子の型を求められない）で、`Symbol resolution not configured` ではありません |
| `NullPointerException` | 0 | — |

## 絶対パスの置き換え

公開するリポジトリに手元の PC の情報を入れないため、ツールの出力のうち次の 2 つのファイルにあったリポジトリのルートの絶対パスを、`<repo>` という文字に置き換えています（ツールの出力の形は変えていません）。

| ファイル | 置き換えた値 |
|---|---|
| `output/20261129T081210Z-9ba47b4e/report.md` | 「使った設定」の表の `projectRoot`・`entrypoints`・`platform`・`config`・`outputDir`・`classpath` の値（7 か所） |
| `output/20261129T081210Z-9ba47b4e/intermediate/run.json` | `settings` の `projectRoot`・`entrypoints`・`platform`・`config`・`outputDir`・`classpath` の値（41 か所） |

ほかの出力のファイルには絶対パスはなく（パスはすべて対象のルートからの相対）、計測の値は置き換えの影響を受けません。実行ID（`runId`）と開始の日時（`startedAt`）は、実行の記録としてそのまま残しています。
