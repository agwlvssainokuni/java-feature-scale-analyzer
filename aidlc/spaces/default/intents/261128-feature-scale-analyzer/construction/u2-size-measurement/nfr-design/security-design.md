# Security Design — u2-size-measurement（規模計測①の完成）

上流の成果物：`construction/u2-size-measurement/nfr-requirements/security-requirements.md`（NFR9.1〜NFR9.4・NFR4.1・NFR4.2・NFR2.1〜NFR2.3）・`tech-stack-decisions.md`（NFR4.3・NFR9.5）、`construction/u2-size-measurement/functional-design/functional-spec.md`（WF1〜WF3、6章のフィクスチャ）、`inception/contract-design/contract-summary.md`（C2・C7）。ツール全体の設計（ネットワークの禁止・部品の分離）は `construction/u1-walking-skeleton/nfr-design/` のとおりで、この Unit もそれに従います。

この Unit の守りは、信頼できない入力（解析対象のソース）を読むところに集中します。

## 1. 壊れた入力への強さ（NFR9.1〜NFR9.4・NFR9.5）

| 場合 | 設計 | 確かめ方 |
|---|---|---|
| 読めないバイト（NFR9.1） | UTF-8 のデコーダを「不正なバイトは置き換える」設定で使う。最初に置き換えた行の番号を記録し、ファイルごとに ENCODING_INVALID を1件残す | テストの中で作った Shift_JIS のコメントを含むバイト列 |
| 構文エラー（NFR9.2） | 構文解析の結果に問題が1つでもあれば、そのファイルを UNPARSED にする（BR5.1）。例外は、そのファイルの処理の中で捕まえる | 構文エラーのフィクスチャ |
| 極端な入れ子（NFR9.3） | 構文解析は、スタックの大きさを決めた専用のスレッド（スタック 64 MB、1本）の上で1ファイルずつ行う。そのスレッドで `StackOverflowError` が起きたら、そのファイルを UNPARSED（理由「入れ子が深すぎる」）にする。入れ子の深さの上限は設けない（スタックの大きさで決まる） | 入れ子が 10,000 段の式をテストの中で作る |
| 読み込みの失敗（NFR9.4） | ファイルを読む入出力の例外は Cli がファイルごとに捕まえ、行のない FileLineProfile を渡す（BR5.2） | 読めないファイル（権限を外せない OS では飛ばす） |
| 止めるべきもの（NFR9.5） | `OutOfMemoryError` などそのほかの `Error` と、内部の不変条件の破れ（BR1.5・BR2.5）は捕まえず、内部エラー（終了コード 3）にする。壊れた入力ではなく、ツールか実行環境の問題のため | 不変条件の破れを細工したテスト（u1 のとおり） |

## 2. OS の違い（NFR4.1・NFR4.2）

- 計測の部品は、ファイルの中身をバイト列で受け取り（C2 の classify）、行の区切りをバイト（LF・CR）で決める。文字列への変換は UTF-8 を明示する。
- ArchUnit のテストで、`cherry.fsa.linecount` と `cherry.fsa.structure` が、OS の既定の文字コードを使う API（文字コードを指定しない `String` のコンストラクタ・`getBytes()`・`FileReader`・`Files.readString(Path)` の引数なしの版など）を使っていないことを確かめる。
- 改行・BOM の境界のファイルは、テストの中でバイト列として作って一時ディレクトリに書き出す（BR7.3）。3 OS の CI で、LF の場合と完全に同じ結果になることを確かめる。

## 3. cloc との一致（NFR2.1〜NFR2.3）

| 要件 | 設計 |
|---|---|
| NFR2.1 | `src/test/resources/cloc/expected.csv` に、フィクスチャごとの code / comment / blank と、使った cloc の版を書く（1行目に版）。テストの中でバイト列として作る場合の結果も同じファイルに書く |
| NFR2.2 | 手元に cloc があれば実物とも比べる（なければ理由を残して飛ばす）。加えて、3 OS の CI のうち Linux のジョブでは cloc をパッケージで入れ、実物との比較を必ず動かす（レビューの指摘：一度も実物と比べないまま通るのを防ぐ）。保存した結果の版と実物の版が違えば、テストの記録にそのことを出す |
| NFR2.3 | 既知の違いは `src/test/resources/cloc/known-differences.csv`（列：`path,bucket,reason`）に書く。テストで、`reason` が空の行、存在しないファイルを指す行、実際には違いのない行（不要になった行）があれば失敗にする |

公開 OSS（約10万行）での一致の実測は、Build and Test で行います。合否の基準（ファイルごとの一致率、既知の違いの扱い）は Build and Test の計画で決めます。

## 4. ソースを実行しない

- 構文解析は構文木を作るだけで、解析対象のクラスを読み込んだり実行したりしない。依存 JAR も読まない（u3 の範囲）。

## 要件との対応

| 要件 | 設計 |
|---|---|
| NFR9.1〜NFR9.4 | 1 |
| NFR4.1・NFR4.2 | 2 |
| NFR2.1〜NFR2.3 | 3 |
| NFR5.1・NFR5.2 | 4 と u1 の security-design.md 1（ネットワークの API を使わない。新しい依存なし） |
| NFR8.1・NFR8.3 | `logical-components.md`（部品の境界は変えない） |
