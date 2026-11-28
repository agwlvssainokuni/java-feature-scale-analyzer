# Contract Design — 質問

前提とする成果物：`inception/units-generation/unit-of-work.md`・`unit-of-work-dependency.md`（7 Unit・1つの JAR）、`inception/domain-design/components.md`（13 部品・CoreModel の値の型）、`inception/requirements-analysis/requirements.md`。

このツールの「契約」は2種類です。
- **Unit の間の契約**：同じ JAR の中で、部品どうしが受け渡す型と呼び出し方。
- **外部との契約**：利用者が書くファイル（エントリポイント定義・基盤コード定義・設定ファイル）、コマンドの引数と終了コード、出力するファイル（中間データ・jsonl / json・csv・md）。

各質問の (Recommended) は AI の推奨と、その理由です。

## Q1. [アーキテクト] Unit の間の境界の守り方

部品どうしの境界を、どう作り、どう守りますか？

A. 部品ごとに Java のパッケージ（`cherry.fsa.<部品名>`）に分け、外に見せるのはインターフェースと CoreModel の record だけにする。境界の違反（ほかの部品の内部クラスを使うなど）は、テストで自動的に検出する（ArchUnit。テスト時だけ使う） (Recommended：1つの JAR のままで境界を確実に守れ、ビルドの構成も単純なため)
B. 部品ごとに Gradle のサブプロジェクトに分け、依存をビルドの設定で強制する
C. Java のモジュールシステム（JPMS）で境界を強制する
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q2. [アーキテクト] 中間データの形の版

`report` コマンドは、保存済みの中間データを読み直します（FR4.9）。ツールの版が上がって中間データの形が変わったとき、どう扱いますか？

A. 中間データに形の版（`schemaVersion`、例：`1.0`）を持たせる。互換のない変更では大きい方の番号を上げ、`report` は番号が違う中間データを、理由を示して読まない（終了コード 1）。項目の追加は互換のある変更とし、読む側は知らない項目を無視する (Recommended：古い中間データを誤って読み、数字を間違えることを防げるため)
B. 版を持たず、常に最新の形として読む
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q3. [プロダクトオーナー] 定義ファイルのスキーマを決める場所

エントリポイント定義・基盤コード定義・設定ファイルの項目名や形（スキーマ）は、利用者が書くファイルの約束です。要件定義では「Functional Design で決める」としていました（requirements.md の仮定 A-05）。どこで決めますか？

A. ここ（Contract Design）で外部との契約として決める (Recommended：u4（読み込み）と u6（ひな形の出力）の2つの Unit が同じ形を使うため、Unit ごとの Functional Design より前に1か所で決めるのがよいため)
B. 予定どおり、u4 の Functional Design で決める
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q4. [開発者] 境界でのエラーの扱い

部品の境界で問題が起きたとき、どう伝えますか？

A. 2種類に分ける。続けられない誤り（入力の誤りなど）は種類を持つ例外として Cli まで伝え、Cli が表示と終了コード（1・2・3）を決める。続けられる問題（1つのファイルが解析できない、呼び出しが解決できないなど）は例外にせず、結果の中に理由つきで記録して処理を続ける (Recommended：要件の「1つのファイルが解析できなくても続ける」（NFR9）と「入力の誤りは終了コード 1」（FR1.6）をそのまま表せるため)
B. すべて例外で伝え、Cli で続けるか止めるかを判断する
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q5. [開発者] 出力ファイルの項目名の書き方

jsonl / json と中間データの項目名（キー）を、どう書きますか？（csv の列名は英語と決まっています）

A. lowerCamelCase（例：`runId`、`rulesetVersion`、`featureId`）。csv の列名も同じにする (Recommended：仕様書が `runId` / `rulesetVersion` / `featureId` と書いており、Java の項目名ともそろうため)
B. snake_case（例：`run_id`）
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Unit の間の境界：部品ごとに Java のパッケージ（`cherry.fsa.<部品名>`）に分け、外に見せるのはインターフェースと CoreModel の record だけ。境界の違反はテスト（ArchUnit、テスト時だけ使う）で自動的に検出する（Q1）
- 中間データの形の版：`schemaVersion` を持たせ、互換のない変更で大きい方の番号を上げる。`report` は番号が違う中間データを理由つきで読まない（終了コード 1）。項目の追加は互換のある変更で、読む側は知らない項目を無視する（Q2）
- 定義ファイルと設定ファイルのスキーマ：ここで外部との契約として決める（Q3）
- 境界でのエラー：続けられない誤りは種類を持つ例外で Cli まで伝え、Cli が表示と終了コードを決める。続けられる問題は結果の中に理由つきで記録して続ける（Q4）
- 項目名：jsonl / json・中間データ・csv の列名は lowerCamelCase（Q5）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
