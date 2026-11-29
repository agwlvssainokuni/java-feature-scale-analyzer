# Tech Stack Decisions — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`construction/u6-entrypoint-suggester/functional-design/functional-spec.md`・`rules.md`、`inception/requirements-analysis/requirements.md`（NFR5・NFR6・NFR10）、`inception/contract-design/contract-summary.md`（C6・E2）。u1〜u4 の技術の決定（Java 25、Spring Boot 4.2.0、picocli 4.7.7、JavaParser 3.28.2、Jackson 3 の YAML）はそのままです。

## 決定

| 対象 | 決定 | 理由 | 採らなかった案 |
|---|---|---|---|
| ひな形の YAML の書き出し（BR3.1、NFR11.1） | Jackson 3 の YAML（`tools.jackson.dataformat:jackson-dataformat-yaml`、u1 で導入済み）の木（`ObjectNode`）を組み立てて書く。タグ・アンカー・別名・型の情報を書かない設定（`YAMLWriteFeature.USE_NATIVE_TYPE_ID` と `USE_NATIVE_OBJECT_ID` を切る）。先頭のコメントは、Jackson の出力の前に固定の文字列として書く | 引用の要否を部品に任せて、YAML として壊れない値を書ける。u4 の安全な読み込みで読める形になる | 文字列をつないで YAML を作る（引用の誤りで壊れる） |
| 構文木からアノテーションの属性を読む（BR3.1） | JavaParser の構文木（u2 の `ParsedSources`）。新しい依存なし | 説明のパスは文字列のリテラルだけを読むので、型の解決は要らない | 型の解決の部品（定数の値まで解く。初版では要らない） |
| ファイルの書き出し（BR3.2、NFR11.2・NFR11.3） | `Files.createTempFile` と `Files.move`（`ATOMIC_MOVE`、`REPLACE_EXISTING` なし） | 既存のファイルを上書きせず、途中で止まっても壊れたファイルを残さない | 出力先へ直接書く |

## 依存の変更

- なし（配布物に含める依存は増えない）。
