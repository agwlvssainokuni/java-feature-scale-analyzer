# Tech Stack Decisions — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`construction/u6-entrypoint-suggester/functional-design/functional-spec.md`・`rules.md`、`inception/requirements-analysis/requirements.md`（NFR5・NFR6・NFR10）、`inception/contract-design/contract-summary.md`（C6・E2）。u1〜u4 の技術の決定（Java 25、Spring Boot 4.2.0、picocli 4.7.7、JavaParser 3.28.2、Jackson 3 の YAML）はそのままです。

## 決定

| 対象 | 決定 | 理由 | 採らなかった案 |
|---|---|---|---|
| ひな形の YAML の書き出し（BR3.1、NFR11.1） | Jackson 3 の YAML（`tools.jackson.dataformat:jackson-dataformat-yaml`、u1 で導入済み）の木（`ObjectNode`）を組み立てて書く（木には型の情報がないので、タグ・アンカー・別名は出ない）。`YAMLWriteFeature.MINIMIZE_QUOTES` は無効（既定）と明示して固定し、文字列を引用して書く。`WRITE_DOC_START_MARKER` は無効にする（`---` を書かない）。先頭のコメントは、Jackson の出力の前に固定の文字列として書く | 引用の要否を部品に任せて、YAML として壊れない値を書ける。u4 の安全な読み込みで読める形になる | 文字列をつないで YAML を作る（引用の誤りで壊れる） |
| 構文木からアノテーションの属性を読む（BR3.1） | JavaParser の構文木（u2 の `ParsedSources`）。新しい依存なし | 説明のパスは文字列のリテラルだけを読むので、型の解決は要らない | 型の解決の部品（定数の値まで解く。初版では要らない） |
| ファイルの書き出し（BR3.2、NFR11.2・NFR11.3） | ひな形の全体をメモリで作り、同じディレクトリに乱数の名前の一時ファイル（`.<出力のファイル名>.<乱数>.tmp`）を `Files.createFile`（umask に従う既定の権限）で作って書き、`Files.createLink(出力先, 一時ファイル)` で出力先の名前を付けてから一時ファイルを消す。ハードリンクは出力先が既にあれば（宛先のない記号リンクを含む）必ず失敗するので、確かめと名前付けの間に別のファイルができても上書きしない。ハードリンクを作れないファイルシステム（`UnsupportedOperationException`・`FileSystemException`）では、`Files.newOutputStream(出力先, CREATE_NEW, WRITE, LinkOption.NOFOLLOW_LINKS)` で直接書き、失敗したら作った出力先を消す | どの OS でも既存のファイルと記号リンクを上書きしない（`Files.move` の `ATOMIC_MOVE` は、移動先が既にあると置き換えるか失敗するかが実装しだいで、macOS・Linux の rename(2) は置き換える）。途中で止まっても出力先に壊れたファイルを残さない | `Files.move` の `ATOMIC_MOVE`（既存のファイルを置き換えうる）、出力先へ直接書くだけ（途中で止まると壊れたファイルが残る） |

## 依存の変更

- なし（配布物に含める依存は増えない）。
