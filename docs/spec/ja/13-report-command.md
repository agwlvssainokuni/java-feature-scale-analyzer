# 13. report による出力のやり直し

[目次](00-README.md)

この章は、`report` コマンドが保存済みの中間データから按分と出力をやり直す規則を定める。オプションの一覧は [コマンドライン](05-cli.md)、中間データの形は [出力](12-outputs.md)、按分の計算は [按分と総量の整合](11-allocation.md) で定める。

## 13.1 目的と、変えられるもの

`report --run-dir <dir>` は、`analyze` が保存した中間データ（計測①と到達解析②の結果）を読み直し、按分（③）と出力だけをやり直す。ソースは読み直さない。

- 走査・行の分類・構造・コールグラフ・到達の部品は一切使わず、中間データの読み込み・按分・出力の部品だけで動く。按分の入力（`AllocationInput`）は中間データだけから組み立てる（13.2）。
- 変えられるもの：按分方式（`--allocation`）、基盤コード定義（`--platform`）、ルールのバージョン（`--ruleset-version`）、出力の形式（`--format`）、言語（`--lang`）、出力先（`--output-dir`）。
- 変えられないもの：エントリポイント定義、解析の対象と除外（`projectRoot`・`modules`・`excludeModules`・`exclude`・`includeTests`）、依存 JAR（`classpath`）。これらを変えるには到達解析（②）からのやり直しが要るため、`analyze` を実行し直す。

## 13.2 中間データの読み込みと確かめ

`report` は中間データを信頼できない入力として読む。開くのは `<dir>/intermediate/` の下の固定の名前のファイルだけとし、中間データの中のパスは値として持つだけで、そのパスのファイルを開くのに使わない（`run.json` の中のパスを書き込み先にも使わない）。

1. `<dir>` がディレクトリでなければ入力の誤り（終了コード 1）。
2. `intermediate/run.json` が通常のファイルでなければ入力の誤り。中間データの書き出しが途中で止まった実行か、実行のディレクトリではないため（[出力](12-outputs.md) の 12.2）。
3. `run.json` を読む（1 つの JSON。10 MB まで、UTF-8、入れ子 64 段まで、同じキーの重複は誤り）。`schemaVersion` の大きい方の番号（最初の `.` の前）が `1` でなければ、ほかの値より先に版の違いの誤り（`FsaSchemaMismatchException`）とする。直し方は「このツールの版で `analyze` を実行し直して中間データを作り直す」。
4. `run.json` のほかの値を確かめる：必須の項目（`schemaVersion`・`runId`・`rulesetVersion`・`toolVersion`・`startedAt`・`entrypointDefinitionDigest`・`settings`）、`startedAt` の日時の形、`settings` の値（`command`・`allocation`・`lang`・`format`・`sourceOfEachValue` の値）。
5. 各 jsonl を 1 行ずつ読み、次を確かめる。
   - 行の読み方：上限つきの行の読み込み（`BoundedLineReader`）で取り出す。1 行が 1 MB（1,048,576 バイト）を超えた時点で、改行を待たずに読むのをやめて入力の誤りとする（上限のない `BufferedReader.readLine` は使わない）。行の終わりの CR は除く。ファイル全体の大きさには上限を設けない（大きなリポジトリの中間データは 10 MB を超えるため）。
   - 各行はまず UTF-8 として厳密に文字列にしてから（UTF-16・UTF-32 や不正なバイト列は入力の誤り）、行ごとに新しい JSON のパーサー（文書の長さ 1 MB・文字列の長さ 1 MB・入れ子 64 段まで）で読む。JSON のオブジェクトであること。同じキーの重複と、ルートの値を閉じた後に残る字句は入力の誤りとする。空白だけの行は読み飛ばし、知らない項目は無視する。
   - 決まった項目の形にだけ読む：必須の項目と型、列挙の値、数が 0 以上で `int` の範囲にあること。
   - 重複がないこと：`featureId`（features）・`ruleId`（platform-rules）・`relativePath`（files）・`signature`（methods）・（`featureId`, `signature`）（reach）。
   - 値の関係：files の `totals` が `inMethod ＋ outsideMethod ＋ unattributed` と等しい。methods の `startLine ≥ 1`・`endLine ≥ startLine`。callsites の `line`・`column`・`dispatchTargetCount` が 1 以上。unresolved の `line ≥ 1`。
   - 参照：reach の `featureId` が features にある。reach の `shortestPath` が `signature` で終わる。methods の `relativePath` が files にある。
   - platform-rules の粒度と当て方の組と、パターンの形（[入力の形式](06-inputs.md) と同じ確かめ）。
   - files の `inMethod` が、そのファイルのメソッドの `inMethod` の和と等しい（違えば files の行の誤り）。ほかの誤りがあるときはこの確かめを行わない（誤りが連鎖して出ないように）。
6. 誤りは按分を始める前にすべて確かめ、ファイル・行・項目つきで集め、最大 20 件を表示して入力の誤り（終了コード 1）とする。直し方は「`analyze` を実行し直して中間データを作り直し、その実行のディレクトリを `--run-dir` に指定する」。

按分の入力の組み立て：

| 按分の入力 | 元 |
|---|---|
| 機能の一覧 | `features.jsonl` |
| ファイル | `files.jsonl` |
| メソッド | `methods.jsonl`（宣言した型はシグネチャから取る） |
| 到達 | `reach.jsonl` |
| 型のアノテーション | `types.jsonl` |
| 基盤コードの規則 | `--platform`（または設定ファイルの `platform`）があればそのファイルを読んだもの、なければ `platform-rules.jsonl` |

メモリに組み立てるのは按分の入力（機能・ファイル・メソッド・到達・型のアノテーション・規則）だけとする。`callsites.jsonl` と `unresolved.jsonl` は、件数と、`report.md` の要確認の節に出す理由ごとの最初の 50 件だけを持ち、レコードは新しい実行のディレクトリへ流して写す（13.5）。

`FsaSchemaMismatchException` は入力の誤り（`FsaInputException`）の一種とし、終了コードは 1 とする（[コマンドライン](05-cli.md)）。

## 13.3 エントリポイント定義の確かめ

`--entrypoints`（または設定ファイルの `entrypoints`）を渡したときは、その定義を読み、digest を `run.json` の `entrypointDefinitionDigest` と比べる。

- 違えば「エントリポイント定義が解析したときと違う。`analyze` を実行し直す」という入力の誤り（終了コード 1）とし、実行のディレクトリを作らない（出力を何も作らない）。エントリポイント定義を変えると到達解析からのやり直しが要るためである。
- 渡さなければ確かめない（中間データの機能の一覧をそのまま使う）。
- 中間データの読み込みと確かめ（13.2）を先に行い、続いて渡された定義を読む。エントリポイント定義と基盤コード定義の読み込みの誤りは、合わせて 1 つの入力の誤りとして示す。

digest の作り方（`EntrypointDigest`。`analyze` が `run.json` に書くときも同じ）：

1. 機能を `featureId` の辞書順に並べる。
2. 各機能を `{"description": 説明（なければ空の文字列）, "entrypoints": [セレクタの正規形を辞書順に並べて重複を除いたもの], "featureId": ID}`（キーの辞書順）のオブジェクトにする。
3. その JSON の配列を空白なしで書いた UTF-8 のバイト列の SHA-256 を求め、`sha256:` ＋ 64 桁の小文字の 16 進とする。

書き方（YAML か JSON か、字下げ、機能と起点の順、コメント）が違っても、中身が同じなら同じ digest になる。

## 13.4 設定の決め方

| 設定 | 決め方 |
|---|---|
| `allocation`・`rulesetVersion`・`lang`・`format`・`platform`・`entrypoints`・`outputDir` | 引数 ＞ 設定ファイル ＞ 元の実行の値（出どころ `sourceRun`） |
| `projectRoot`・`includeTests`・`modules`・`excludeModules`・`exclude`・`classpath` | 元の実行の値をそのまま写す（出どころ `sourceRun`）。`report` では変えられない |
| `config` | 引数（なければ出どころ `default`） |

- `outputDir` の既定は `--run-dir` の親のディレクトリとする（ふつうは元の実行の出力先と同じ）。`run.json` の中のパスは使わない。
- `platform` を指定しなかったときは、`settings.platform` に元の実行の値を記録し、規則は `platform-rules.jsonl` から取る（元のファイルは読まない）。`entrypoints` を指定しなかったときも、元の実行の値を記録するだけで、そのファイルは読まない。
- 決めた値と出どころは、新しい実行の `run.json` の `settings` と `report.md` の算出方法の節に書く（[出力](12-outputs.md) の 12.4・12.8）。

## 13.5 やり直しの流れ

1. 引数と設定ファイルの値を決める（元の実行の値で埋めるのは中間データを読んだ後）。
2. 中間データを読んで確かめる（13.2）。
3. 渡された定義を読み、エントリポイント定義の digest を確かめる（13.3）。
4. 設定を決める（13.4）。
5. 新しい実行 ID で新しい実行のディレクトリを作る（[出力](12-outputs.md) の 12.1）。`sourceRunId` は元の実行 ID とする。
6. 中間データの一式を写す。新しい実行のディレクトリだけで読め、そこへさらに `report` を重ねられるようにするためである。
   - `features`・`files`・`types`・`methods`・`callsites`・`unresolved`・`reach` の各 jsonl は、元のレコードを読み直して確かめながら書き、`runId` だけを新しい実行 ID にする（`rulesetVersion` は元のまま）。
   - `platform-rules.jsonl` は、この実行で使う規則（`--platform` を読んだもの、なければ元の規則）を、新しい `runId` とこの実行の `rulesetVersion` で書く。
   - `diagnostics.jsonl` は、計測と到達解析の段階の診断だけを写す（`EQUAL_SPLIT_FALLBACK`・`MESSAGE_FALLBACK` を除く）。`runId` は新しい実行 ID にする。この実行の按分の段階の診断は、後で足す。
   - 最後に `run.json` を新しく書く：新しい `runId`、この実行の `rulesetVersion`・`toolVersion`・`startedAt`・`settings`、`sourceRunId`（元の実行 ID）、元の `entrypointDefinitionDigest`。
7. 中間データの値で按分する（方式と規則はこの実行のもの。[按分と総量の整合](11-allocation.md)）。按分の段階の診断を `diagnostics.jsonl` に足し、結果を書く（[出力](12-outputs.md) の 12.2 の順）。`report.md` の先頭と算出方法の節には元の実行 ID を書く。
8. 標準出力に要約を書く。要約の呼び出し箇所の数は `callsites.jsonl` のレコードの数、未解決の件数は `unresolved.jsonl` の行の数とする。同じ呼び出し箇所が辺と未解決（`NO_IMPLEMENTATION`）の両方に出る中間データでも、二重に数えない。
9. 整合が `NG` なら終了コード 2、`OK` なら 0 で終わる。

5 より後で失敗したときは、実行のディレクトリを残し、そのパスを標準エラーに出す（[出力](12-outputs.md) の 12.1）。

## 13.6 結果の一致

- 同じ中間データと同じ設定で `report` を 2 回行えば、実行 ID・開始時刻を除いて同じ結果になる（[出力](12-outputs.md) の 12.10）。
- `analyze` の結果と、同じ按分方式・同じ基盤コード定義で行った `report` の結果は、機能ごと・枠ごとの値（正確な値と丸めた値）と総量の整合が同じになる。
- 按分方式や基盤コード定義を変えても、総量の整合（各機能の合計 ＋ 4 つの枠 ＝ 全体総量）は成り立つ。全体総量は中間データの `files.jsonl` の `totals` の和で、`report` では変わらない。
