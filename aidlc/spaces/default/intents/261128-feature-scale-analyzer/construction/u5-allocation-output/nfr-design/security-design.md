# Security Design — u5-allocation-output（按分と出力③の完成）

上流の成果物：`construction/u5-allocation-output/nfr-requirements/security-requirements.md`（NFR1.4〜NFR1.6・NFR3.2・NFR3.3・NFR5.6・NFR5.7・NFR10.9〜NFR10.12、u3 の NFR1.2・u4 の NFR10.1・NFR10.7 の参照）・`tech-stack-decisions.md`、`construction/u5-allocation-output/functional-design/functional-spec.md`・`rules.md`、`inception/contract-design/contract-summary.md`（C5・E5・E6）。部品の置き場所は `logical-components.md`。

## 1. 按分の計算の持ち方（NFR1.4・NFR1.5）

- `FractionAccumulator`：行き先（機能・枠）と行の種類ごとに、「分母 → 分子の合計（BigInteger）」の表を持つ。按分の1件を足すときは、その分母の分子に足すだけ（約分しない）。合計を取り出すときだけ、分母ごとの値を足し合わせて約分する。EQUAL_REACH の分母は到達した機能の数なので、分母の種類は機能の数以下に収まる。CALL_COUNT の分母は重みの合計なので、最悪はメソッドごとに違い、分母の種類はメソッドの数まで増える。そのときも、1つの行き先の合計を取り出すのは最後の1回だけで、その計算は分母の種類の数 × 足し算1回（通分は最後に一度、分母の最小公倍数でまとめる）に収まる。
- メソッドごとの按分は1回だけ計算し、明細（AllocationShare）と行き先の合計の両方に使う。ファイルのメソッド外の比率は、そのファイルのメソッドの行き先の合計（同じ表）から作る。
- 計算量はメソッドの数 × 到達した機能の数。単体のテストで、10,000 メソッド × 50 機能、200 機能に分かれるメソッド、CALL_COUNT でメソッドごとに重みの合計がすべて違う（分母の種類が 10,000）入力の、時間と正しさを確かめる。

## 2. 決まった順と同じバイト列（NFR3.2・NFR3.3）

- 行き先・明細・中間データのレコードは、TreeMap と明示の Comparator（E5・E6 の order）で並べ、HashMap の順を出力に使わない。
- 書き出しはすべて UTF-8・LF。JSON・jsonl は `JsonGenerator` で、キーを E5・E6 に書いた列の順に1つずつ明示して書く（record をそのまま ObjectMapper に渡さない。クラスの宣言の順や木の順に頼らない）。分数は「分子/分母」の文字列、丸めの値は `BigDecimal` を HALF_UP で小数第2位にして `toPlainString`（指数の表記にしない）。
- run.json の startedAt と runId 以外に、日時・乱数・環境に左右される値を書かない（絶対パスは settings の中だけ）。テストでは runId・startedAt を除いて2回の出力を比べる。

## 3. 実行のディレクトリと書き出し（NFR5.6・NFR5.7）

- `RunDirectories.create(outputDir)`：`createDirectories(outputDir)` の後、`createDirectory(outputDir/runId)` を、`FileAlreadyExistsException` なら別の乱数の runId で最大 16 回試す。
- 実行のディレクトリの中のファイルは、固定の名前（E5・E6 のとおり）だけを `Files.newOutputStream(path, CREATE_NEW, WRITE)` で作る。値（パス・シグネチャ・機能 ID）をファイルの名前に使わない。
- 書く順（2つに分ける）：
  1. `RunStore.writeIntermediate`：intermediate/ の run.json 以外のファイル（diagnostics.jsonl には①②の診断）を書き、その呼び出しの最後に intermediate/run.json を書く。run.json の存在が「中間データが最後まで書けた」しるしで、report はこれがない実行のディレクトリを断る。③で失敗しても中間データはそろっているので、report でやり直せる。
  2. `RunStore.writeDiagnostics`（③の診断）：自分が 1 で作った diagnostics.jsonl に `APPEND`（`CREATE_NEW` でない、ただ1つの書き方）で足す。
  3. `ReportWriter.write`：result/ のファイルと report.md を `CREATE_NEW` で書く。最後に result/reconciliation.json を書き、これを「結果が最後まで書けた」しるしにする（読む人向けの目印。report は結果を読まないので確かめない）。
- 途中で失敗したら、実行のディレクトリは消さずに残し、そのパスと理由を標準エラーに出す（終了コード 3、入力の誤りなら 1）。

## 4. 中間データの読み込み（NFR10.9〜NFR10.11、u4 の NFR10.1）

- `BoundedLineReader`：`InputStream` から1バイトずつ（内部は 64 KB のバッファ）読み、改行（LF）までを1行にする。1行が 1 MB（1,048,576 バイト）を超えた時点で読むのをやめ、ファイル・行番号つきの入力の誤りにする（改行を待たない）。CR は行の終わりの前なら除く。
- 行ごとに新しい Jackson の `JsonParser`（StreamReadConstraints：maxDocumentLength 1 MB、maxNestingDepth 64、maxStringLength 1 MB）を作り、木にせず決まった項目を1つずつ読む（`IntermediateRecordReader`）。多態の型の指定は使わない。知らない項目は無視する（E5 の reading）。知らない enum の値・分数の形の誤り・分母 0・負の行数・知らない機能 ID を指す reach は、誤りとして集める（最大 20 件、u4 の表示）。按分を始める前にすべて確かめる。
- run.json は字下げつき（人が読める形）で書く1つの JSON。u4 の `InputText.readUtf8`（ファイル全体 10 MB の上限）で読み、上と同じ字句の読み方（`IntermediateRecordReader`。ただし run.json では maxDocumentLength を 10 MB にし、行の上限は当てない）で決まった項目を取り出す（`definition` の `SafeDocuments` は使わない。`run` から `definition` の読み込みの部品に依存しないため）。
- 行ごとのパーサーの細部：行のバイト列を、まず UTF-8 として厳密に（`CodingErrorAction.REPORT`）文字列にしてから `JsonFactory.createParser(String)` に渡す（Jackson の文字コードの自動判別に頼らない。UTF-16・UTF-32 は読めないので入力の誤り）。`StreamReadFeature.STRICT_DUPLICATE_DETECTION` を有効にし、同じキーの重複は入力の誤り。ルートの値（1つの JSON オブジェクト）を閉じた後に字句が残れば入力の誤り。空の行は読み飛ばす。
- 中間データの中のパスは、データとして持つだけで、ファイルを開くのに使わない。report が開くのは `--run-dir` の下の固定の名前のファイルだけ（`runDir.resolve(固定の名前)` で、値から作らない）。

## 5. 出力の値（NFR10.12、u4 の NFR10.7）

- md：`MarkdownText.cell(value)` が `DisplayText.quote` の後、`|` を `\|`、改行を空白にする。見出しと説明文は Messages から取る。
- csv：`jackson-dataformat-csv` の `CsvMapper` で、列の型（文字列・整数・分数の文字列）を決めたスキーマで書く。文字列の列だけ、値が `=`・`+`・`-`・`@`・タブ・CR で始まるときに先頭へ `'` を付ける（`CsvFormulaGuard`）。付けたら ReportModel の csvFormulaGuarded を true にする。
- json・jsonl：Jackson の `JsonGenerator` で1件ずつ書く（文字列をつながない）。

## 6. メモリ（NFR1.6、u3 の NFR1.2）

- 明細（shares）は、契約 C5 のとおり `AllocationResult.shares` に全件を持つ（ReportModel もそれを運ぶ）。量の見積もり：明細の件数は「メソッドの数 × 到達した機能の数 ＋ ファイルの数 × 行き先の数」で、約10万行（約 1 万メソッド・平均数機能）なら数万〜数十万件、1件あたり数百バイトで数十〜百数十 MB。4 GB のヒープに十分収まる。各形式への書き出しは `JsonGenerator`・`CsvMapper` の書き出しで1件ずつ流す（文字列にまとめてから書かない）。
- Build and Test の性能の確かめで、明細の件数と使ったヒープの最大を記録する。見積もりを大きく超える入力が出たら、明細を流して書く作り（AllocationEngine から書き出しへの受け口）を、契約の変更として検討する。
- report は中間データを1行ずつ読み、AllocationInput（ファイル・メソッド・到達）だけをメモリに組み立てる。callsites と unresolved は件数と理由ごとの 50 件だけを持ち、残りは新しい実行のディレクトリへ流して写す。
- 約10万行で `-Xmx4g` のまま動くことを Build and Test で測る。

## 要件との対応

| 要件 | 設計 |
|---|---|
| NFR1.4・NFR1.5 | 1 |
| NFR1.6・NFR1.2 | 6 |
| NFR3.2・NFR3.3 | 2 |
| NFR5.6 | 3（作り直し、CREATE_NEW、書く順、途中の失敗） |
| NFR5.7 | 3（固定の名前だけ） |
| NFR10.9・NFR10.1 | 4（上限つきの行の読み込み、行ごとのパーサー、多態の型を使わない） |
| NFR10.10 | 4（パスを開かない） |
| NFR10.11 | 4（値の確かめ） |
| NFR10.12・NFR10.7 | 5 |
