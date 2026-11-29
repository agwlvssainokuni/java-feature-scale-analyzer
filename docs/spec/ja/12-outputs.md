# 12. 出力

[目次](00-README.md)

この章は、`analyze` と `report` が書く出力（実行のディレクトリ、中間データ、結果、Markdown のレポート）の場所・形・項目・並びを定める。値の意味は [按分と総量の整合](11-allocation.md)、標準出力の進み具合と要約・終了コードは [コマンドライン](05-cli.md) で定める。

## 12.1 実行のディレクトリと実行 ID

`analyze` と `report` は、実行のたびに出力先の下へ実行のディレクトリ `<出力先>/<実行ID>/` を新しく作り、その中にだけ書く。

- **実行 ID**（`runId`）：開始時刻（UTC、秒の単位、形は `yyyyMMdd'T'HHmmss'Z'`）＋ `-` ＋ 8 桁の小文字の 16 進の乱数（`SecureRandom`）。例：`20261128T100000Z-1a2b3c4d`。
- **出力先**（`--output-dir`）：正規化（`..` を解いた絶対パス）してから使う。なければ作る。作れなければ入力の誤り（終了コード 1。書き込みのできるディレクトリを指定するよう示す）とする。出力先が記号リンクでも、その先に書く。
- **実行のディレクトリ**：`createDirectory` で作る。同じ名前が既にあれば別の乱数で作り直す。作り直しは最大 16 回で、16 回とも重なれば内部エラー（終了コード 3）とする。既にあるディレクトリには書かない（上書きしない）。
- 実行のディレクトリの名前はツールが作り、利用者の入力を含めない。実行のディレクトリの外へは書かない。
- 実行のディレクトリの中には、固定の名前のファイルだけを新しく（`CREATE_NEW`）作る。同じ名前のファイルが既にあれば内部エラーとする。パス・シグネチャ・機能 ID などの値をファイルの名前に使わない。実行のディレクトリの中に記号リンクを作らない。
- 書き出しの途中で失敗したら、実行のディレクトリは消さずに残し（原因を調べられるように）、そのパスを残した旨と理由を標準エラーに出す。終了コードは誤りの種類による（内部エラーは 3、入力の誤りは 1）。
- 時刻（`Clock`）と乱数（`RandomGenerator`）は外から渡せる作りにし、テストでは固定の値を渡す。
- 出力はローカルの出力先にだけ作る。出力と中間データにはファイルのパスやソースの断片（未解決の呼び出しの式の文）が入るため、置き場所と共有の範囲は利用者が管理する（README にその注意を書く）。

```text
<出力先>/<実行ID>/
├── report.md                     （--format に md があるとき）
├── intermediate/                 （形式によらず必ず）
│   ├── features.jsonl
│   ├── platform-rules.jsonl
│   ├── files.jsonl
│   ├── types.jsonl
│   ├── methods.jsonl
│   ├── callsites.jsonl
│   ├── unresolved.jsonl
│   ├── reach.jsonl
│   ├── diagnostics.jsonl
│   └── run.json                  （中間データの最後に書く）
└── result/
    ├── features.jsonl・buckets.jsonl・shares.jsonl   （jsonl）
    ├── result.json                                  （json）
    ├── features.csv・buckets.csv・shares.csv         （csv）
    └── reconciliation.json                          （形式によらず必ず。結果の最後に書く）
```

## 12.2 書く順と、書き終えたしるし

書く順は次のとおりとする。

1. 実行のディレクトリ
2. `intermediate/` の各ファイル（12.1 の図の順。`run.json` が最後）
3. `diagnostics.jsonl` に按分（③）の段階の診断を足す（追記）
4. `result/` の jsonl → json → csv → `report.md`
5. `result/reconciliation.json`
6. `diagnostics.jsonl` に `MESSAGE_FALLBACK`（12.9）を足す（あれば）

- `intermediate/run.json` があれば中間データが最後まで書けており、`result/reconciliation.json` があれば結果が最後まで書けている。`report` は `run.json` のない実行のディレクトリを読まない（[report による出力のやり直し](13-report-command.md)）。
- `intermediate/` と `result/reconciliation.json` は `--format` によらず必ず書く。ほかの結果は選んだ形式のものだけを書く（README の出力の表にもそう書く）。

## 12.3 共通の書き方

- 出力の形式は `jsonl`・`json`・`csv`・`md` から 1 つ以上を選ぶ（`--format`。[コマンドライン](05-cli.md)）。すべての形式を共通の内部データ（`ReportModel`）から作る。機能ごと・枠ごとの値（正確な値と丸めた値）は、どの形式でも同じである。
- 項目名（jsonl・json・中間データ）と csv の列名は英語の lowerCamelCase（例：`runId`・`rulesetVersion`・`featureId`）とする。採らなかった案：snake_case。言語（`--lang`）で変わるのは `report.md` の見出しと説明文だけで、項目名・列挙の値は変わらない（12.9）。
- 文字コードは UTF-8（BOM なし）、改行は LF とする。
- 行数の正確な値は分数の文字列（`分子/分母`、整数は分子だけ。例：`"3/2"`・`"2650"`。[按分と総量の整合](11-allocation.md) の 11.8）で、表示の値（`*Display`）は小数第 2 位に `HALF_UP` で丸めた数で持つ。
- JSON・jsonl は Jackson の生成器（`JsonGenerator`）で 1 件ずつ流して書き、キーはこの章の表の順に 1 つずつ明示して書く（record をそのまま渡さない。文字列をつないで JSON を作らない）。jsonl は空白なし、`json` の各ファイル（`run.json`・`result.json`・`reconciliation.json`）は 2 つの空白の字下げ（`"key" : value` の形）とする。表示の値は `BigDecimal` を指数の形にしない小数で書く。

## 12.4 run.json

`intermediate/run.json` は、字下げつきの 1 つの JSON で、実行の情報と使った設定を持つ。キーはこの順とする。

| 項目 | 型 | 内容 |
|---|---|---|
| `schemaVersion` | 文字列 | 中間データの形式の版。`"1.0"`（12.7） |
| `runId` | 文字列 | 実行 ID |
| `rulesetVersion` | 文字列 | この実行のルールのバージョン |
| `toolVersion` | 文字列 | ツールの版（`MAJOR.MINOR.PATCH`。[リリースと配布](20-release.md)） |
| `startedAt` | 文字列 | 開始時刻（ISO-8601、UTC、秒の単位。例：`"2026-11-28T10:00:00Z"`） |
| `sourceRunId` | 文字列か null | `report` のときの元の実行 ID。`analyze` は null |
| `settings` | 対応表 | 実際に使った設定（下） |
| `entrypointDefinitionDigest` | 文字列 | 正規化したエントリポイント定義の SHA-256（`sha256:` ＋ 64 桁の小文字の 16 進。作り方は [report による出力のやり直し](13-report-command.md) の 13.3） |

`settings`（設定ファイルと同じキー。パスは絶対パスに解決したもの）：

| 項目 | 型 | 内容 |
|---|---|---|
| `command` | 文字列 | `analyze` か `report` |
| `projectRoot`・`entrypoints`・`platform`・`config`・`outputDir` | 文字列か null | 絶対パス（OS の書き方）。指定がなければ null（`outputDir` は常にある） |
| `format` | 文字列の並び | 書いた形式（書いた順） |
| `allocation` | 文字列 | `EQUAL_REACH`・`CALL_COUNT` |
| `rulesetVersion` | 文字列 | |
| `lang` | 文字列 | `ja`・`en` |
| `includeTests` | 真偽値 | |
| `modules`・`excludeModules`・`exclude` | 文字列の並び | 指定した値（既定の除外は含まない） |
| `classpath` | 文字列の並び | 展開した後の JAR の絶対パス |
| `sourceOfEachValue` | 対応表 | キー（`allocation`・`classpath`・`config`・`entrypoints`・`exclude`・`excludeModules`・`format`・`includeTests`・`lang`・`modules`・`outputDir`・`platform`・`projectRoot`・`rulesetVersion`。辞書順）ごとの出どころ：`argument`・`config`・`default`・`sourceRun`（`report` で元の実行の値を引き継いだもの） |

- 値の決め方（引数・設定ファイル・既定値）は [コマンドライン](05-cli.md)、`report` での決め方は [report による出力のやり直し](13-report-command.md) の 13.4 で定める。
- 実行（`Run`）は `runId`・`rulesetVersion`・`startedAt`・`toolVersion`・実行のディレクトリを持ち、使った設定（`EffectiveSettings`）は上の `settings` の値と値ごとの出どころを持つ。どちらも書き出しの部品（`RunStore`）の入力とする。
- `run.json` の `runId`・`startedAt` のほかに、日時・乱数・環境に左右される値を書かない。絶対パスは `settings` の中だけに書く。

## 12.5 中間データ（intermediate/*.jsonl）

計測（①）と到達解析（②）の結果を JSON Lines（1 行に 1 つの JSON）で保存し、`report` での再計算と、利用者による数字の検証に使う。

- すべてのレコードは先頭に `runId`（文字列）と `rulesetVersion`（文字列）を持つ。
- 行数の組 `{code, comment, blank}` は 0 以上の整数とする（中間データには分数の項目はない）。
- 並びはファイルごとに下に書いた決まった順とする。

**features.jsonl**：機能の一覧（エントリポイント定義を読んだ結果）。`featureId` の辞書順。到達が 0 件の機能も含む。

| 項目 | 型 | 内容 |
|---|---|---|
| `featureId` | 文字列 | |
| `description` | 文字列か null | |
| `entrypoints` | 文字列の並び | セレクタの正規形（[到達](10-reach.md)）。定義に書いた順 |

**platform-rules.jsonl**：この実行で使った基盤コード定義。定義に書いた順（順に意味がある。[按分と総量の整合](11-allocation.md) の 11.3）。`report` で `--platform` を渡さないときに使う。

| 項目 | 型 | 内容 |
|---|---|---|
| `ruleId` | 文字列 | |
| `granularity` | 文字列 | `FILE`・`CLASS`・`METHOD` |
| `matchBy` | 文字列 | `GLOB`・`FQCN`・`PACKAGE`・`SUFFIX`・`ANNOTATION`・`SIGNATURE` |
| `pattern` | 文字列 | |

**files.jsonl**：1 ファイル 1 行。`relativePath` の辞書順。

| 項目 | 型 | 内容 |
|---|---|---|
| `relativePath` | 文字列 | 対象ルートからの相対パス（`/` 区切り） |
| `module` | 文字列 | 属するモジュールのパス（ルートは `.`） |
| `parseStatus` | 文字列 | `PARSED`・`UNPARSED` |
| `parseFailureReason` | 文字列か null | 解析不可の理由（[プロジェクトの走査と行の計測](07-scan-and-measure.md)）。`UNPARSED` のときだけ |
| `totals` | 行数の組 | ファイルの合計。`inMethod ＋ outsideMethod ＋ unattributed` |
| `inMethod` | 行数の組 | メソッドの中の行の合計（そのファイルのメソッドの `inMethod` の和） |
| `outsideMethod` | 行数の組 | メソッド外の行 |
| `unattributed` | 行数の組 | 未帰属の行 |

**types.jsonl**：型ごと。`fqcn` の辞書順（[構造とメソッドのシグネチャ](08-signatures.md)）。

| 項目 | 型 | 内容 |
|---|---|---|
| `fqcn` | 文字列 | 重なりを区別した型は `FQCN@パス:行` |
| `relativePath` | 文字列 | |
| `annotations` | 文字列の並び | 型に直接付いたアノテーション（解決した名前） |
| `supertypes` | 文字列の並び | |
| `isInterface` | 真偽値 | |
| `isSpringComponent` | 真偽値 | |

**methods.jsonl**：ソースのメソッドごと。`signature` の辞書順。合成のメソッドは含まない。

| 項目 | 型 | 内容 |
|---|---|---|
| `signature` | 文字列 | [構造とメソッドのシグネチャ](08-signatures.md) の形 |
| `relativePath` | 文字列 | |
| `startLine`・`endLine` | 整数 | メソッドの範囲（1 から。`startLine ≤ endLine`） |
| `implicitRole` | 文字列 | `ENTRY_POINT`・`INJECT_CONSTRUCTOR`・`GETTER_SETTER`・`NORMAL` |
| `inMethod` | 行数の組 | このメソッドに帰属した行 |
| `annotations` | 文字列の並び | メソッドのアノテーション（解決した名前） |

**callsites.jsonl**：呼び出し箇所ごと（[コールグラフ](09-call-graph.md)）。`relativePath`・`line`・`column`・`callee`・`caller` の順。

| 項目 | 型 | 内容 |
|---|---|---|
| `callSiteId` | 文字列 | `<relativePath>:<line>:<column>` |
| `caller` | 文字列 | 呼び出し元のシグネチャ（合成を含む） |
| `callee` | 文字列 | 呼び出し先のシグネチャ（合成を含む） |
| `relativePath` | 文字列 | |
| `line`・`column` | 整数 | 1 から |
| `dispatchTargetCount` | 整数 | その式の呼び出し先の数（1 以上） |

1 つの式は、呼び出し元の数 × 呼び出し先の数のレコードになる。標準出力の要約の「呼び出し箇所 N 件」は、このファイルのレコードの数とする（重なりのない `callSiteId` の数ではない。上書きへの広げと宣言への辺で、1 つの ID が複数のレコードになるため）。

**unresolved.jsonl**：未解決の呼び出しごと。`relativePath`・`line`・`callSiteId`・`caller` の順。

| 項目 | 型 | 内容 |
|---|---|---|
| `callSiteId` | 文字列 | |
| `caller` | 文字列 | |
| `expressionText` | 文字列 | 式の文（ソースの断片。表示のために加工したもの） |
| `reason` | 文字列 | `RESOLVER_ERROR`・`NOT_IN_SOURCE`・`RECEIVER_UNKNOWN`・`AMBIGUOUS`・`NO_IMPLEMENTATION`・`DYNAMIC`（意味は [コールグラフ](09-call-graph.md)） |
| `relativePath` | 文字列 | |
| `line` | 整数 | |

理由の種類はこの 6 つとし、取りこぼしの細かい区別は種類を足さずに診断の文で行う。外部の呼び出しの件数は出力のファイルに書かず、`--verbose` のログにだけ出す（[コールグラフ](09-call-graph.md)）。

**reach.jsonl**：機能とメソッドの組ごと（[到達](10-reach.md)）。`featureId`・`signature` の順。

| 項目 | 型 | 内容 |
|---|---|---|
| `featureId` | 文字列 | |
| `signature` | 文字列 | ソースのメソッド |
| `reachKind` | 文字列 | `ENTRY_POINT`・`DIRECT`・`IMPLICIT_CLASS_FALLBACK` |
| `callCount` | 整数 | |
| `shortestPath` | 文字列の並び | 起点からの最短経路のシグネチャの並び。最後は `signature` |

**diagnostics.jsonl**：診断ごと（[診断](15-diagnostics.md)）。記録した順（設定、走査、行の分類（ファイルの順）、構造、コールグラフ、見つからない起点、按分、文言の切り替え）。

| 項目 | 型 | 内容 |
|---|---|---|
| `severity` | 文字列 | `WARNING`・`INFO` |
| `kind` | 文字列 | 診断の種類 |
| `relativePath` | 文字列か null | |
| `line` | 整数か null | 1 以上 |
| `message` | 文字列 | 英語の説明（入力から来た値は加工済み） |

## 12.6 結果（result/）

結果は、機能ごとの集計（features）、枠ごとの集計（buckets）、按分の明細（shares）、総量の整合（reconciliation）からなる。明細は「どのメソッド・ファイルの行が、どの機能・枠へどれだけ入ったか」を集計とは別のファイルに出し、利用者が数字をたどれるようにする。

| 形式 | 書くファイル |
|---|---|
| `jsonl` | `result/features.jsonl`・`result/buckets.jsonl`・`result/shares.jsonl` |
| `json` | `result/result.json` |
| `csv` | `result/features.csv`・`result/buckets.csv`・`result/shares.csv` |
| `md` | `report.md`（12.8） |
| （形式によらず） | `result/reconciliation.json` |

**features**（`featureId` の辞書順。到達が 0 件の機能も含む）

| 項目 | 型（JSON） | 内容 |
|---|---|---|
| `runId`・`rulesetVersion` | 文字列 | |
| `allocationMode` | 文字列 | `EQUAL_REACH`・`CALL_COUNT` |
| `featureId` | 文字列 | |
| `code`・`comment`・`blank` | 文字列（分数） | 機能の規模（正確な値） |
| `codeDisplay`・`commentDisplay`・`blankDisplay` | 数（小数 2 桁） | 表示の値 |
| `directCode`・`allocatedCode`・`implicitCode` | 文字列（分数） | code の内訳 |
| `reachedMethodCount` | 整数 | 到達したメソッドの数 |
| `directComment`・`directBlank`・`allocatedComment`・`allocatedBlank`・`implicitComment`・`implicitBlank` | 文字列（分数） | comment・blank の内訳。**jsonl と json だけ**に書く（csv の列は上の 14 列） |

**buckets**（`PLATFORM`・`UNREACHED`・`UNATTRIBUTED`・`UNPARSED` の順に、0 でも必ず 4 行）

| 項目 | 型（JSON） | 内容 |
|---|---|---|
| `runId`・`rulesetVersion`・`allocationMode` | 文字列 | |
| `bucket` | 文字列 | |
| `code`・`comment`・`blank` | 文字列（分数） | |
| `codeDisplay`・`commentDisplay`・`blankDisplay` | 数 | |

**shares**（按分の明細。並びは [按分と総量の整合](11-allocation.md) の 11.11）

| 項目 | 型（JSON） | 内容 |
|---|---|---|
| `runId` | 文字列 | |
| `target` | 文字列 | `FEATURE`・`BUCKET` |
| `featureId` | 文字列か null | 機能のときだけ |
| `bucket` | 文字列か null | 枠のときだけ |
| `signature` | 文字列か null | `lineScope` が `IN_METHOD` のときだけ |
| `relativePath` | 文字列 | |
| `shareKind` | 文字列か null | 機能のときだけ。`DIRECT`・`ALLOCATED`・`IMPLICIT` |
| `matchedRuleId` | 文字列か null | `PLATFORM` のときだけ |
| `code`・`comment`・`blank` | 文字列（分数） | |
| `lineScope` | 文字列 | `IN_METHOD`（メソッドの中）・`OUTSIDE_METHOD`（メソッド外）・`UNATTRIBUTED`（未帰属）・`WHOLE_FILE`（ファイル全体：解析不可とファイル単位の基盤） |

csv の shares はこの 12 列とする。

**reconciliation.json**（字下げつき）

| 項目 | 型 | 内容 |
|---|---|---|
| `runId` | 文字列 | |
| `status` | 文字列 | `OK`・`NG` |
| `grandTotals` | `{code, comment, blank}` の整数 | 全体総量 |
| `sumOfTargets` | 並び | 機能（`featureId` の順）、続いて 4 つの枠。各要素は `{target, featureId, bucket, code, comment, blank}`（行数は分数の文字列）。`OK` のときも書く |
| `diff` | `{code, comment, blank}` の分数の文字列 | 全体総量 − 行き先の合計 |
| `displayRoundingNotes` | 並び | `{lineClass（CODE・COMMENT・BLANK）, displayedSum（数）, total（整数）, diff（数）}`。[按分と総量の整合](11-allocation.md) の 11.10 |

**result.json**（`--format` に `json` があるとき。字下げつき）：`{runId, rulesetVersion, allocationMode, features: [...], buckets: [...], shares: [...], reconciliation: {reconciliation.json と同じ中身}}`。

**csv の書き方**

- 見出しの行と、上の表の列（features は 14 列、buckets は 10 列、shares は 12 列）。
- UTF-8（BOM なし）、LF、RFC 4180 の引用（カンマ・二重引用符・改行を含む値を二重引用符で囲み、中の二重引用符は 2 つ重ねる）。シグネチャのようにカンマを含む値もこれで 1 つのセルになる。
- null は空のセル。分数は `分子/分母`、表示の値は小数、整数はそのまま。
- 表計算ソフトで式として動くのを防ぐため、**文字列の列**の値が `=`・`+`・`-`・`@`・タブ・CR で始まるときだけ、先頭に `'` を付ける（`CsvFormulaGuard`）。分数と数の列には付けない。付けたかどうかを `report.md` の算出方法の節に書く。

## 12.7 形式の版（schemaVersion）

- 中間データの形式の版は、`intermediate/run.json` の `schemaVersion` で表す（初めの版は `"1.0"`）。各 jsonl の行と `result/` のファイルは版の項目を持たない（中間データは同じ実行で一度に書き、`run.json` と一組で読むため）。
- 互換のない変更（項目の削除・名前や型や意味の変更）では、大きい方の番号（最初の `.` の前）を上げる。項目の追加は互換のある変更とし、読む側は知らない項目を無視する。
- `report` は大きい方の番号が `1` でない中間データを、理由と直し方を示して読まない（[report による出力のやり直し](13-report-command.md) の 13.2）。
- 採らなかった案：版を持たない。`report` が別の版のツールで書いた中間データを黙って読み違えるおそれがあるため。
- 定義ファイルと設定ファイルの `schemaVersion` は [入力の形式](06-inputs.md) で定める。

## 12.8 report.md

`--format` に `md` があるときに書く、人が読むための Markdown のレポートである。

- 見出しと説明文は `Messages` から `--lang` の言語（12.9）で取る。数値は言語によらず同じにする。
- 表のセルに入れる値（パス・シグネチャ・説明・式など）は、表示のための加工（制御文字などを見える形にし、長い値を切る。[診断](15-diagnostics.md)）をした後、表を壊さないよう `|` を `\|` に、改行（LF・CR）を空白にする。
- 見出しは h1 → h2 → h3 → h4 の順で段を飛ばさない。表には必ず見出し行を付ける。`OK`・`NG` は文字で示す（色や記号だけに頼らない）。
- UTF-8・LF。

**先頭**：タイトル（`# 機能別のコード規模`／`# Code size by feature`）と、次の行の並び。

- 実行 ID
- 元の実行 ID（`report` のときだけ）
- ルールのバージョン
- ツールの版
- 開始時刻（UTC）
- 按分方式
- 診断（未解決の呼び出しの数と、解析不可のファイルの数）

**節**（h2。この順の 6 節）

| 節 | 中身 |
|---|---|
| 1. 総量の整合 | 「各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量」を確かめる旨の説明。code・comment・blank の行ごとに「全体総量（整数）・行き先の合計（表示の値）・差（分数）・判定（`OK`／`NG`）」の表と、総合の判定。`NG` のときは行き先ごとの合計（正確な分数）の表（h3）。表示の丸めの注記があれば、その旨と行の種類ごとの注記（表示上の合計・全体総量・差） |
| 2. 機能別の規模 | 内訳の説明と、機能ごと（`featureId` の辞書順）の「code・comment・blank・直接到達（code）・按分で受け取った分（code）・暗黙の紐づけ（code）・到達したメソッド」の表（表示の値）。機能がなければその旨 |
| 3. 基盤・共通枠 | 基盤コード定義に当てはまった行で機能に按分していない旨と、当てはめの優先の説明。規則がなければその旨。規則ごと（`ruleId` の辞書順。0 行の規則を含む）の code・comment・blank の表と合計の行 |
| 4. 未到達・未帰属・解析不可の枠 | 3 つの枠の意味の説明と、3 つの枠の表 |
| 5. 要確認 | 未解決の呼び出し（h3）：理由ごとの件数の表（理由の宣言の順。0 件の理由は出さない）と、理由ごとの節（h4、`理由（N 件）`）に最初の 50 件（`relativePath`・行の順）の「ファイル・行・呼び出し元・式」の表。残りがあれば「ほかに N 件」と書いて `intermediate/unresolved.jsonl` を案内する。未解決の呼び出しがなければその旨。続いて解析できなかったファイル（h3）の「ファイル・理由」の表（全件）。なければその旨 |
| 6. 算出方法 | 計測の規則（行は cloc と同じ決まりで code・comment・blank に分け、メソッドの中・メソッド外・未帰属に分けて数えた旨）、按分の方式の説明（方式ごとの文）、ルールのバージョン、元の実行 ID（`report` のときだけ。元の実行の中間データから按分と出力だけをやり直した旨）、csv の `'` の扱い（付けた値があったか。csv を書かなかったときは「付けた値はない」）、使った設定の表（h3。`projectRoot`・`entrypoints`・`platform`・`config`・`outputDir`・`format`・`allocation`・`rulesetVersion`・`lang`・`includeTests`・`modules`・`excludeModules`・`exclude`・`classpath` の順に、値と出どころ） |

各節の読み方は利用者向けの [読み方ガイド](../../report-guide.md) に書く。

## 12.9 言語

- `--lang ja`（既定）か `--lang en` で、次の文の言語が変わる：`report.md` の見出しと説明文、標準出力の進み具合と要約、見つからない起点の警告、実行のディレクトリを残した旨の文。英語を選んでも数値は日本語のときと同じである。採らなかった案は、日本語だけ・英語だけ（利用者が日本語と英語のどちらの読み手にも渡せるようにするため）。
- 出力のファイルの値（項目名・列名・列挙の値・診断の `message`）は言語によらず同じとする。診断の `message` は英語の内部の説明とし、利用者向けの表示の文言は `Messages` が作る。
- 入力の誤り・引数の誤り・内部エラーの文、`--help` の文、ひな形の先頭のコメントは日本語だけとする。
- 表示とレポートの文言は、`Messages` から鍵（`MessageKey`）で取る。すべての鍵に日本語と英語の文言を用意し、欠けがないことをテストで確かめる。
- 英語の文言が万一欠けている鍵は日本語の文言に戻し、その鍵ごとに 1 回だけ `MESSAGE_FALLBACK` の診断を `diagnostics.jsonl` に残す（12.2 の 6）。`Messages` は診断の型に依存しないので、欠けた鍵を覚えるだけにし、診断はコマンドの部品が作る。

## 12.10 決まった順と、同じ入力で違うもの

出力は、同じ入力・同じ設定・同じルールのバージョンなら同じバイト列になるよう、すべての並びを決める（この章の各表の順）。ディレクトリの走査は名前の順、ファイルは相対パスの順、メソッドと到達はシグネチャの辞書順、機能は `featureId` の辞書順、明細は [按分と総量の整合](11-allocation.md) の 11.11 の順とする。並びは `TreeMap` と明示の `Comparator` で決め、`HashMap` の順を出力に使わない。

同じ入力・同じ設定で 2 回実行して違ってよいのは、次のものだけである。

- 実行 ID（実行のディレクトリの名前、すべてのレコードの `runId`、`report.md` の実行 ID の行）
- 開始時刻（`run.json` の `startedAt`、`report.md` の開始時刻の行）
- `report` の実行では `sourceRunId`（元の実行による）と、それを含む `report.md` の行

再現性のテストは、これらの項目と行を除いて、中間データ・結果・`report.md` のすべてのファイルが同じであることを確かめる（[開発の約束とテスト](19-development.md)）。
