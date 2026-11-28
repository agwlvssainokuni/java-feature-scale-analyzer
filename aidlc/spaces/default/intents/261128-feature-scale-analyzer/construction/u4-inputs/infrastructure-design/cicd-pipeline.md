# CI/CD Pipeline — u4-inputs（入力の完成）

上流の成果物：`construction/u4-inputs/nfr-design/security-design.md`（1〜7）・`logical-components.md`、`inception/domain-design/components.md`、`construction/u4-inputs/functional-design/functional-spec.md`（6章のフィクスチャ）、`inception/contract-design/contract-summary.md`。CI の全体（3 OS の行列、`./gradlew check`、権限、Actions の固定、テストを先に書くコミットの例外、u2 で足した Linux の cloc）は `construction/u1-walking-skeleton/infrastructure-design/cicd-pipeline.md` のとおりで、変えません。

この Unit は、配置する資源を持たない部品（library）です。`.github/workflows/ci.yml` の手順は変えません。変えるのは `./gradlew check` が確かめる中身だけです。

## 1. `./gradlew check` の中身（追加の分）

| 段階 | 中身 | 止める条件 | 要件 |
|---|---|---|---|
| 単体のテスト | 安全な読み込み（タグ・アンカー・別名・マージキー・重複キー・2つめの文書・深さ・10 MB の上限・3 MB を超える YAML・特殊なファイル・XXE と DOCTYPE・壊れた UTF-8）、パスの判定（外を指す相対・絶対・記号リンク）、glob、依存 JAR のディレクトリ、値の加工、基盤コード定義の CSV（引用・値の中の改行・見出しの誤り・行番号、YAML / JSON と同じ結果） | 失敗 | NFR10.1〜NFR10.7・NFR4.1〜NFR4.3 |
| end-to-end のテスト | Maven / Gradle のマルチモジュールのフィクスチャ、入力の誤りで終了コード 1 と出力ディレクトリを作らないこと | 失敗 | NFR10.8・NFR4.1 |
| 境界のテスト（ArchUnit） | 入口（`InputText`）以外で入力のファイルを読まない、default typing を使わない、`ProcessBuilder`・`Runtime.exec`・`javax.script` を使わない。部品の境界と依存の向き、ネットワークの API の禁止は u1 のとおり | 違反 | NFR10.1・NFR10.3・NFR10.5・NFR5.1 |
| 依存の確認 | 許可した一覧に `jackson-dataformat-csv` の行を、すべての列（module・version・license・chosenLicense・networkCapable・conditions・checkedAt）を埋めて足す。`gradle/libs.versions.toml`・`build.gradle.kts`・ロックファイル（`gradle.lockfile`）の更新と同じコミットで行う。一覧にない同梱の依存があれば失敗（u1 のタスク） | 一覧との食い違い | NFR5.2 |

## 2. OS ごとの扱い

- 3 OS の行列（u1）で、パスの区切り（Windows の `\`、依存 JAR の並びの `;`）と glob が同じ結果になることを確かめる（NFR4.2・NFR4.3）。
- 記号リンクと名前付きパイプを作るテストは、Windows のときだけ、作れなければ理由を残して飛ばす（JUnit の `@DisabledOnOs(WINDOWS)` か、Windows に限った前提の確かめ）。Linux と macOS では飛ばさず、作れなければ失敗にする（NFR4.1・NFR10.3）。
- テストで作る大きなファイル（10 MB を超えるもの）は JUnit の一時ディレクトリに作り、リポジトリには入れない。

## 3. 変えないもの

- 動くきっかけ、行列、権限、Actions の固定、成果物の保存、リリースの手順、Linux の cloc の手順は u1・u2 のとおり。
- テストを先に書くコミットの例外は u1 のとおり（この Unit には按分の規則の変更はないため、使わない見込み）。
- 解析対象の pom.xml・settings.gradle のフィクスチャは、テストの中で読むだけで、CI が Maven や Gradle として動かすことはない（NFR5.1）。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR10.1 | 1 の単体のテストと ArchUnit（default typing の禁止） |
| NFR10.2 | 1 の単体のテスト（タグ・別名・重複キーなど） |
| NFR10.3 | 1 の単体のテスト（10 MB・3 MB を超える YAML・特殊なファイル）と ArchUnit（入口）、2 の名前付きパイプ |
| NFR10.4 | 1 の単体のテスト（XXE と DOCTYPE） |
| NFR10.5 | 1 の ArchUnit（`javax.script` の禁止） |
| NFR10.6 | 1 の単体のテスト（壊れた UTF-8） |
| NFR10.7 | 1 の単体のテスト（値の加工） |
| NFR10.8 | 1 の end-to-end のテスト |
| NFR5.1 | 1 の ArchUnit、3 のフィクスチャを動かさないこと |
| NFR5.2 | 1 の依存の確認 |
| NFR4.1 | 1 の単体のテスト（実際のパスでの判定）、2 の記号リンク |
| NFR4.2 | 2 の 3 OS での glob |
| NFR4.3 | 1 の単体のテスト（依存 JAR のディレクトリ）、2 の `;` |
