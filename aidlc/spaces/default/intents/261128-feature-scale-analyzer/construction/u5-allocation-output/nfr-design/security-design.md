# Security Design — u5-allocation-output（按分と出力③の完成）

上流の成果物：`construction/u5-allocation-output/nfr-requirements/security-requirements.md`（NFR1.4〜NFR1.6・NFR3.2・NFR3.3・NFR5.6・NFR5.7・NFR10.9〜NFR10.12、u3 の NFR1.2・u4 の NFR10.1・NFR10.7 の参照）・`tech-stack-decisions.md`、`construction/u5-allocation-output/functional-design/functional-spec.md`・`rules.md`、`inception/contract-design/contract-summary.md`（C5・E5・E6）。部品の置き場所は `logical-components.md`。

## 1. 按分の計算の持ち方（NFR1.4・NFR1.5）

- `FractionAccumulator`：行き先（機能・枠）と行の種類ごとに、「分母 → 分子の合計（BigInteger）」の表を持つ。按分の1件を足すときは、その分母の分子に足すだけ（約分しない）。合計を取り出すときだけ、分母ごとの値を足し合わせて約分する。EQUAL_REACH の分母は到達した機能の数、CALL_COUNT の分母は重みの合計なので、分母の種類はメソッドの数より少なく収まる。
- メソッドごとの按分は1回だけ計算し、明細（AllocationShare）と行き先の合計の両方に使う。ファイルのメソッド外の比率は、そのファイルのメソッドの行き先の合計（同じ表）から作る。
- 計算量はメソッドの数 × 到達した機能の数。単体のテストで 10,000 メソッド × 50 機能、200 機能に分かれるメソッドの入力の時間と正しさを確かめる。

## 2. 決まった順と同じバイト列（NFR3.2・NFR3.3）

- 行き先・明細・中間データのレコードは、TreeMap と明示の Comparator（E5・E6 の order）で並べ、HashMap の順を出力に使わない。
- 書き出しはすべて UTF-8・LF。JSON は Jackson のキーの順をクラスの宣言の順で固定し（`@JsonPropertyOrder` を使わず、木を明示の順に組み立てる）、分数は「分子/分母」の文字列、丸めの値は `BigDecimal` を HALF_UP で小数第2位にして `toPlainString`（指数の表記にしない）。
- run.json の startedAt と runId 以外に、日時・乱数・環境に左右される値を書かない（絶対パスは settings の中だけ）。テストでは runId・startedAt を除いて2回の出力を比べる。

## 3. 実行のディレクトリと書き出し（NFR5.6・NFR5.7）

- `RunDirectories.create(outputDir)`：`createDirectories(outputDir)` の後、`createDirectory(outputDir/runId)` を、`FileAlreadyExistsException` なら別の乱数の runId で最大 16 回試す。
- 実行のディレクトリの中のファイルは、固定の名前（E5・E6 のとおり）だけを `Files.newOutputStream(path, CREATE_NEW, WRITE)` で作る。値（パス・シグネチャ・機能 ID）をファイルの名前に使わない。
- 書く順：intermediate/ の run.json 以外のファイル → result/ のファイル → report.md → 最後に intermediate/run.json。run.json の存在が「最後まで書けた」しるし（report はこれがなければ断る）。
- 途中で失敗したら、実行のディレクトリは消さずに残し、そのパスと理由を標準エラーに出す（終了コード 3、入力の誤りなら 1）。

## 4. 中間データの読み込み（NFR10.9〜NFR10.11、u4 の NFR10.1）

- `BoundedLineReader`：`InputStream` から1バイトずつ（内部は 64 KB のバッファ）読み、改行（LF）までを1行にする。1行が 1 MB（1,048,576 バイト）を超えた時点で読むのをやめ、ファイル・行番号つきの入力の誤りにする（改行を待たない）。CR は行の終わりの前なら除く。
- 行ごとに新しい Jackson の `JsonParser`（StreamReadConstraints：maxDocumentLength 1 MB、maxNestingDepth 64、maxStringLength 1 MB）を作り、木にせず決まった項目を1つずつ読む（`IntermediateRecordReader`）。多態の型の指定は使わない。知らない項目は無視する（E5 の reading）。知らない enum の値・分数の形の誤り・分母 0・負の行数・知らない機能 ID を指す reach は、誤りとして集める（最大 20 件、u4 の表示）。按分を始める前にすべて確かめる。
- run.json は u4 の `InputText.readUtf8`（10 MB の上限）で読み、`SafeDocuments` の確かめを通してから項目を取り出す。
- 中間データの中のパスは、データとして持つだけで、ファイルを開くのに使わない。report が開くのは `--run-dir` の下の固定の名前のファイルだけ（`runDir.resolve(固定の名前)` で、値から作らない）。

## 5. 出力の値（NFR10.12、u4 の NFR10.7）

- md：`MarkdownText.cell(value)` が `DisplayText.quote` の後、`|` を `\|`、改行を空白にする。見出しと説明文は Messages から取る。
- csv：`jackson-dataformat-csv` の `CsvMapper` で、列の型（文字列・整数・分数の文字列）を決めたスキーマで書く。文字列の列だけ、値が `=`・`+`・`-`・`@`・タブ・CR で始まるときに先頭へ `'` を付ける（`CsvFormulaGuard`）。付けたら ReportModel の csvFormulaGuarded を true にする。
- json・jsonl：Jackson の `JsonGenerator` で1件ずつ書く（文字列をつながない）。

## 6. メモリ（NFR1.6、u3 の NFR1.2）

- 明細（shares）は、按分しながら jsonl・csv に流して書き、全件をメモリに持たない（md と json の結果に要る合計だけを持つ）。json の result.json は `JsonGenerator` で流して書く。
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
