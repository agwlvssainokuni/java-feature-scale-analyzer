# Code Summary — u5-allocation-output（按分と出力③の完成）

計画：`code-generation-plan.md`（11 ステップ、すべて完了）。コミット：dcd0463〜f44d3f4（ステップごとに 1 つ、`main`、push は未実施）。

## 結果

- `./gradlew clean check` が手元（macOS）で成功。テスト 575 件（失敗・飛ばしなし）、行カバレッジ 93.0%（分岐 82.4%）。Spotless・Error Prone・依存の確認も成功。品質の目標は緩めていない。新しい依存なし。
- 性能の小さなテスト：10,000 メソッド × 50 機能で約 1.5 秒、分母の種類が 10,000 の CALL_COUNT で約 0.8 秒。

## テストを先に書いた記録（按分の規則と総量の整合）

- Step 1 のテストだけのコミット（dcd0463、「テストを先に追加（失敗する）」）は、まだない型（LineScope・DisplayRoundingNote・matchedRuleId など）を使うので、テストのコンパイルで 46 件の誤りになった。
- コンパイルの誤りだけでは中身の失敗を確かめたことにならないので、Step 2 では先に記録の型だけを足し（按分は u1 のまま）、AllocationRulesTest の 26 件のうち 23 件が失敗することを確かめてから実装した。
- dcd0463 は `main` で `./gradlew check` が失敗する（u1 の例外の範囲。CI でも想定どおり失敗する）。

## 作ったもの

| Step | 中身 | 主なファイル |
|---|---|---|
| 1〜3 | 按分の規則と整合のテスト（先に）、基盤（FILE を先に、次に CLASS・METHOD を書いた順）、CALL_COUNT、分母ごとに足す、行の種類ごとのメソッド外の比率、HALF_UP と注記の値、3つの内訳、性能のテスト | `allocation/PlatformMatcher`・`FractionAccumulator`・`DisplayRounding`・`DefaultAllocationEngine`・`AllocationRulesTest`・`AllocationPerformanceTest` |
| 4・5 | 実行のディレクトリ（作り直し最大 16 回）、E5 の列の順の書き出し（run.json を最後に）、③の診断の追記、digest、1 MB の行の上限と行ごとのパーサーでの読み込み、値の確かめ（最大 20 件）、report の新しい実行への写し。ArchUnit の許可表の `run` を広げ、`EntrypointDigest` を公開 | `run/RunDirectories`・`IntermediateRecordWriter`・`BoundedLineReader`・`IntermediateRecordReader`・`IntermediateDataReader`・`EntrypointDigest` |
| 6・7 | jsonl・json・csv（`'` の付け方）、reconciliation.json を最後に、md の6節 | `report/CompositeReportWriter`・`JsonlReportWriter`・`JsonReportWriter`・`CsvReportWriter`・`CsvFormulaGuard`・`MarkdownReportWriter`・`MarkdownText` |
| 8 | 英語の文言、言語の選び方と日本語への戻し方 | `messages/EnglishMessages`・`DefaultMessages` |
| 9 | report コマンド、要約、3つのサブコマンドと知らないサブコマンド、内部エラーの表示、analyze と suggest-entrypoints の --lang | `cli/ReportCommand`・`SummaryPrinter`・`ReportModels`・`FsaCommand` |
| 10 | end-to-end（`fixtures/allocation/allocation-e2e/`） | `app/AllocationEndToEndTest` |

## 設計から外れた点・足した点（互換のある追加）

- **C5**：`RunStore.writeIntermediate` に基盤コード定義を受け取る形を足し、C5 の 7 引数の形は default メソッドとして残した（platform-rules.jsonl を書くため）。BR6.1 の写しのために `writeIntermediateFrom` を足した。`Messages` に `fallbackKeys()` を default メソッドとして足した（messages は core に依存できないので、MESSAGE_FALLBACK の診断は Cli が作る）。
- **IntermediateData**：entities.md では「変更なし」だが、要確認の節に要る件数・理由ごとの 50 件・解析不可のファイルを互換のある追加として持たせた。
- **ReportModel**：report の部品は Run と UnresolvedCall に依存できない（許可表は core・allocation・messages）ので、値の形に写して持つ。
- **report の出力先の既定**：`--run-dir` の親（run.json の中のパスを書き込み先に使わない。NFR10.10）。
- **shares**：最後の列に `lineScope` を足した。
- **丸めの注記の差**：「全体総量 − 表示上の合計」（FR4.6 の受け入れ基準の「差 0.01」に合わせる）。
- **内部の誤り**：実行のディレクトリの中に同じ名前があるとき、作り直しを 16 回試しても重なるとき。

## 前の Unit のテストの期待値の変更（理由はテストのコメントに記載）

- `AnalyzeEndToEndTest`：メソッド外の行を行の種類ごとの比率で分けるようになり（BR3.1）、ORDER_CANCEL・ORDER_PLACE・UNREACHED の値が変わった。md の列（暗黙の紐づけ、到達したメソッドの数）、PLATFORM の節、実行のディレクトリの中身も直した。
- `MarkdownReportWriterTest`：md の列と注記の文、形式を断る確かめを外した。
- `FileSystemRunStoreTest`：作り直しの上限を入力の誤りから内部の誤りに（BR7.1）。
- `AnalyzeCommandTest`：RunStore の偽物をクラスに。`DefaultAllocationEngineTest`：`FeatureTotals.ZERO` を `zero(id)` に。

## 残っている課題

- cicd-pipeline.md の「壊れた分数・分母 0」の読み込みのテストは、E5 の中間データに分数の項目がないため当てはまらず作っていない（ほかの読み込みのテストはすべて作った）。
- 3 OS の CI は push していないため未確認。約10万行・`-Xmx4g` の性能とメモリは Build and Test で測る。
