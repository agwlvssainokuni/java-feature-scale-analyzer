# CI/CD Pipeline — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`construction/u6-entrypoint-suggester/nfr-design/security-design.md`（1〜4）・`logical-components.md`、`inception/domain-design/components.md`、`construction/u6-entrypoint-suggester/functional-design/functional-spec.md`（6章のフィクスチャ）、`inception/contract-design/contract-summary.md`。CI の全体（3 OS の行列、`./gradlew check`、権限、Actions の固定、Linux の cloc）は `construction/u1-walking-skeleton/infrastructure-design/cicd-pipeline.md` のとおりで、変えません。

この Unit は、配置する資源を持たない部品（library）と CLI のサブコマンドです。`.github/workflows/ci.yml` の手順は変えません。変えるのは `./gradlew check` が確かめる中身だけで、依存は増えません。

## 1. `./gradlew check` の中身（追加の分）

| 段階 | 中身 | 止める条件 | 要件 |
|---|---|---|---|
| 単体のテスト | 候補の拾い方（標準・合成・除外・種類の順）、機能 ID（区切り・切り詰め・_2）、説明のパス | 失敗 | — |
| 出力の値のテスト | 改行・制御文字・`#`・`:`・`&`・`*`・`!`・`yes`・`null` と 150 文字を超えるパスを含むフィクスチャで、出力したひな形を u4 の DefinitionLoader で読み戻して同じ値（加工後）になる。出力に `---`・`\r`・`\` の折り返しがない | 失敗 | NFR11.1 |
| 書き出しのテスト | 既存のファイル、既存のファイルを指す記号リンク、宛先のない記号リンク、親のない相対パス、長いファイル名で入力の誤りか正しく書ける。`createLink` の失敗を差し込んで `CREATE_NEW` の直接書きに回り、上書きしない。書き込みの失敗を差し込んで一時ファイルも出力先も残らない | 失敗 | NFR11.2・NFR11.3 |
| 権限のテスト | POSIX の OS で、出力の権限が `Files.createFile` で作ったものと同じ | 失敗 | NFR11.4 |
| end-to-end のテスト | `suggest-basic`・`suggest-composed`・`suggest-edge`・`suggest-none` で `suggest-entrypoints` を動かし、ひな形と表示と終了コードを確かめる。`suggest-basic` のひな形を直さずに `analyze` に渡して終了コード 0 | 失敗 | — |
| 境界のテスト（ArchUnit） | `suggest` は `core`・`structure`・`scan` だけに依存する（許可表に足す） | 違反 | — |

## 2. OS ごとの扱い

- 3 OS の行列（u1）で、ひな形のバイト列が同じになることを確かめる（LF・UTF-8。NFR3・NFR4）。
- 記号リンクのテストは、記号リンクを作れない Windows の環境だけ、理由を残して飛ばす。Linux と macOS では飛ばさない。権限のテストは POSIX の OS だけ（Windows では飛ばす）。
- ハードリンクは 3 OS の CI のファイルシステム（ext4・APFS・NTFS）でどれも作れる、という前提で、実際に作れたことをテストで確かめる（正常に書いたときに、ハードリンクの経路を通ったことを `TemplateFileWriter` の結果（どちらの経路で書いたか）で確かめる。作れない環境でも `CREATE_NEW` に回るので上書きしない安全は保たれる）。
- `CREATE_NEW` の直接書きと書き込みの失敗の分岐は、`TemplateFileWriter` が受け取るファイル操作の小さな口（`FileOps`：`createFile`・`write`・`createLink`・`newOutputStream`・`delete`。本番は `java.nio.file.Files` をそのまま呼ぶ実装）をテストで差し替えて通す（package-private。Code Generation の計画に入れる）。

## 3. 変えないもの

- 動くきっかけ、行列、権限、Actions の固定、成果物の保存、リリースの手順、Linux の cloc の手順は u1・u2 のとおり。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR11.1 | 1 の出力の値のテスト、2 のバイト列 |
| NFR11.2 | 1 の書き出しのテスト、2 の記号リンク |
| NFR11.3 | 1 の書き出しのテスト（失敗の差し込み） |
| NFR11.4 | 1 の権限のテスト |
