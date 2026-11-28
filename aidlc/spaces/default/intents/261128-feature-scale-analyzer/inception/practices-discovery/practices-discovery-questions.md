# Practices Discovery — 質問

新規プロジェクトのため、まだ決まったチームの進め方はありません。各質問の選択肢は、リリースエンジニアの下書き（`team-practices.md`・`discovered-rules.md`・`evidence.md`）にある提案です。(Recommended) は AI の推奨と、その理由です。

## Q1. [リリースエンジニア] ブランチの運用

作業をどう `main` に取り込みますか？

A. トランクベース：`main` へ直接コミットし、作業のまとまりごとに squash でまとめる。統合先は `main` (Recommended：開発者はご本人お一人で、これまでの履歴も main への直接コミットのため)
B. 作業ごとにブランチを切り、プルリクエストでレビューしてから `main` へマージする
C. `develop` などの別ブランチに統合し、リリース時に `main` へ取り込む
D. Not yet defined
X. Other (please specify)

[Answer]: A（ただし squash は不要）

## Q2. [リリースエンジニア] 最初に、端から端まで通る細い一本を作るか

最初に、端から端まで通る細い一本を作りますか？ walking skeleton とは、全体を最後まで通して動く最小の版のことで、本格的な機能を入れる前に、部品がつながることを確かめるために最初に作ります。

A. 作る。最初の一本は「小さなフィクスチャ1つで、①→②→③を通して md を出力する」まで (Recommended：スコープ定義で決めた作る順番の方針と一致するため)
B. 作らない。最初から部品ごとに作り込む
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q3. [品質エンジニア] テストの書き方（順番）

テストを、実装の前に書きますか、後に書きますか？

A. test-after：実装してからテストを書いて実行する（既定）
B. TDD：先にテストを書き、それを通す実装を書く
C. custom：按分の規則と総量の整合は先にテストを書き、それ以外は実装の後に書く (Recommended：按分と総量の整合は入力と期待値をはっきり書け、間違えたときの影響が大きいため)
D. Not yet defined
X. Other (please specify)

[Answer]: C

## Q4. [品質エンジニア] テストの道具とカバレッジの下限

テストの道具と、カバレッジ（テストで実行された行の割合）の扱いはどうしますか？

A. JUnit 5 ＋ AssertJ。カバレッジは JaCoCo で計測し、行カバレッジが 80% を下回ったらビルドを失敗させる (Recommended：mvp プランの下限が行 80% で、Java で広く使われる組み合わせのため)
B. JUnit 5 ＋ AssertJ。カバレッジは計測するが、ビルドは失敗させない
C. 別の道具を使う（Other で指定）
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q5. [リリースエンジニア] CI（自動ビルド・テスト）

ツール自身のビルドとテストを、どこで回しますか？

A. GitHub Actions で macOS / Windows / Linux の3つの OS で回す (Recommended：OS ごとのパスや改行の違いを、ローカルだけでは確かめにくいため。リポジトリを GitHub に置く場合)
B. GitHub Actions で Linux だけ回す
C. CI は使わず、ローカルの `./gradlew check` だけにする
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q6. [開発者] コードの自動整形（フォーマッタ）

Java のコードの自動整形に何を使いますか？

A. Spotless ＋ palantir-java-format (Recommended：Apache-2.0 で、Gradle から整形と確認を自動でできるため)
B. Spotless ＋ google-java-format
C. 自動整形は使わない（IDE の設定に任せる）
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q7. [セキュリティエンジニア] 静的解析

コードの静的解析（バグになりやすい書き方の検出）に何を入れますか？

A. Error Prone だけを入れ、違反があればビルドを失敗させる (Recommended：設定が少なく済み、Apache-2.0 のため)
B. Error Prone に加えて、Checkstyle と SpotBugs も入れる
C. 静的解析は入れない
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q8. [コンプライアンス] ライセンス制約の範囲

「組み込むライブラリは Apache License 2.0 と互換であること」という制約は、配布物に含まれないビルド時だけの道具（LGPL の解析ツールなど）にも適用しますか？

A. 適用しない。配布物に含まれるライブラリだけが対象 (Recommended：ビルド時だけの道具は配布物に入らず、ライセンスの互換性の問題が生じないため)
B. 適用する。ビルド時の道具も Apache-2.0 互換に限る
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q9. [リリースエンジニア] 配布の形

ツールをどんな形で配りますか？

A. zip / tar（Gradle の application プラグイン）。起動スクリプト付きで、Java 25 は利用者が用意する (Recommended：3つの OS 共通の起動スクリプトが付き、作るのが簡単なため)
B. 1つの実行可能 JAR（java -jar で起動）
C. Java の実行環境を同梱した形（jlink / jpackage）
D. Not yet defined
X. Other (please specify)

[Answer]: B

## Q10. [リリースエンジニア] バージョンの付け方

バージョン番号をどう付けますか？

A. セマンティックバージョニング（例：0.1.0）で、リリースごとに `vX.Y.Z` のタグを付ける。初版は 0.1.0 (Recommended：一般的な付け方で、初版が試用段階であることを示せるため)
B. 日付ベース（例：2026.11.0）
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q11. [開発者] ソースファイルのライセンスヘッダー

各ソースファイルの先頭に、Apache License 2.0 のヘッダー（著作権とライセンスの短い表記）を付けますか？

A. 付ける。Spotless で自動的に付け、抜けをチェックする (Recommended：Apache License の慣例で、自動化すれば手間がかからないため)
B. 付けない（リポジトリ直下の LICENSE ファイルだけ）
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q12. [開発者] Java のパッケージ名

Java のパッケージ名のルートを何にしますか？

A. `io.github.agwlvssainokuni.fsa`（GitHub アカウント名に基づく） (Recommended：公開する場合も名前が重複しにくいため)
B. AI に任せる
C. Not yet defined
X. Other (please specify)

[Answer]: X. cherry.fsa

## Consolidated Summary Confirmation

- ブランチ：トランクベース。`main` へ直接コミットし、統合先も `main`。squash は不要（Q1）
- 最初の細い一本（walking skeleton）：作る。小さなフィクスチャ1つで①→②→③を通し、md を出力するまで（Q2）
- テストの順番：custom。按分の規則と総量の整合は先にテストを書き、それ以外は実装の後に書く（Q3）
- テストの道具：JUnit 5 ＋ AssertJ。JaCoCo で計測し、行カバレッジ 80% 未満でビルドを失敗させる（Q4）
- CI：GitHub Actions で macOS / Windows / Linux の3つの OS（Q5）
- 自動整形：Spotless ＋ palantir-java-format（Q6）
- 静的解析：Error Prone のみ。違反でビルドを失敗させる（Q7）
- ライセンス制約の範囲：配布物に含まれるライブラリだけが対象。ビルド時だけの道具は対象外（Q8）
- 配布の形：1つの実行可能 JAR（java -jar で起動）（Q9）
- バージョン：セマンティックバージョニング、リリースごとに `vX.Y.Z` タグ、初版は 0.1.0（Q10）
- ライセンスヘッダー：各ソースファイルに Apache License 2.0 のヘッダーを付け、Spotless で自動化（Q11）
- パッケージ名のルート：`cherry.fsa`（Q12）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
