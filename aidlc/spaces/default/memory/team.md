# Team-Level Rules

> This team's affirmed practices and corrections. Loaded after `org.md` as
> strict-additive guidance.
> Populated by the practices-discovery affirmation gate. Edit at the gate,
> not directly.

## Way of Working

私たちは **トランクベース開発** で進めます。統合先は `main` の 1 本だけで、長く残るブランチ（`develop` やリリース用ブランチ）は作りません。

- 作業は `main` へ直接コミットします。コミットはこまめに、今いるブランチへ行います（`project.md` に記録済みの作業ルールのとおり）。AI-DLC が勝手にブランチを作ることはありません。
- **squash はしません。** 個々のコミットをそのまま `main` の履歴に残します。Construction で AI-DLC が作業用のワークツリー（Bolt ごとのブランチ）を作る場合も、`main` から分岐し、squash せずにコミットを保ったまま `main` へ取り込みます。
- 開発者はご本人お一人のため、プルリクエストでのレビューは必須にしません。
- コミットメッセージは日本語で書きます（`project.md` に記録済み）。
- **Integration branch**: main

- .idea/ の変更（IntelliJ IDEA の共有の設定）もコミットする。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:code-generation:f78d1e25be07421e333783bd1ed5fbb9a740b4bbe728977a5e5f8246e457fb31 -->

## Walking Skeleton

**最初に、端から端まで通る細い一本を作ります。** 選択中のスコープ `mvp` の既定（`skeleton: on`）と、スコープ定義（scope-document.md「作る順番の方針」）に一致します。

- 最初の Unit は、**小さなフィクスチャ 1 つ**を入力に CLI を起動し、①規模計測 → ②到達解析 → ③按分と合算 を通して、**md の要約レポートを出力する**ところまでを最小構成で作ります。
- この最初の一本で「各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量」が成り立つことを確かめ、リスクの高い Java 25 のソース解析と到達解析に早い段階で触れます。
- 確認には、ご本人が認めた検証コマンド（`./gradlew check` に、フィクスチャに対して CLI を実行する end-to-end テストを含める）を使い、ご本人の承認を得てから残りの Unit へ進みます。

## Testing Posture

テストは各 Bolt の成果物の一部として扱います。

- **Methodology**: custom
- **Methodology evidence**: インタビュー Q3 でご本人が custom を選択した。按分の規則と総量の整合は入力と期待値をはっきり書け、間違えたときの影響が大きいため先にテストを書き、それ以外は実装の後に書く。
- **Ordering**: 按分の規則と総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）は先にテストを書いて失敗を確かめてから実装し、それ以外の層は実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。
- テストの道具：JUnit 5（JUnit Jupiter）と AssertJ を使います（Q4）。テスト時だけ使い、配布物には含めません。
- カバレッジ：JaCoCo で計測し、行カバレッジが 80% を下回ったら `./gradlew check` を失敗させます（Q4）。
- end-to-end：小さなマルチモジュール構成のフィクスチャに対して CLI を実行し、出力（jsonl / json、csv、md）と総量の整合を確かめるテストを用意します（スコープ S-12）。
- OS の違い：パス区切りと改行コードの違い（制約 C-07）を扱うテストを含めます。
- CI：GitHub Actions で macOS / Windows / Linux の 3 つの OS でビルドとテスト（`./gradlew check`）を実行します（Q5）。`main` へ取り込んだコミットは 3 つの OS すべてで通っていることを条件にします。
- テスト戦略は `Standard`（選択済み）で、テストの量と種類はそれに従います。

## Guard Policy

<!-- Affirmed by the team. Mode: strict, relaxed, or off. Strict here holds for every intent, whatever one person asks in chat; relaxed or off here applies to every intent whose policy came from its scope, unless project.md or the person sets another; changing this line changes it. A section under the retired Change Control heading, written by an earlier release, is still read. -->

## Deployment

このツールはサーバーへ配置するものではなく、開発者が自分の PC で手動実行する CLI です。そのため、ここでは **リリース（配布）** の方法を定めます。

- 配布物：**1 つの実行可能 JAR**（依存ライブラリを同梱し、`java -jar` で起動する）を作ります（Q9）。利用者の PC には Java 25 の実行環境が必要です。
- バージョン：セマンティックバージョニング（`MAJOR.MINOR.PATCH`）。リリースごとに `main` 上のコミットへ `vX.Y.Z` のタグを付けます。初版は `0.1.0` です（Q10）。
- リリースの手順：ご本人が手動で行います。3 つの OS の CI と `./gradlew check` が通ったコミットにタグを付け、実行可能 JAR を作って公開します。
- 同梱物のライセンス：配布物には `LICENSE`（Apache License 2.0）と、同梱するライブラリのライセンス表記（`NOTICE` など）を含めます。
- 戻し方：問題があれば、利用者は一つ前のバージョンの JAR を使えば戻せます。公開済みのタグとバージョン番号は再利用せず、修正は新しいパッチバージョンとして出します。
- 外部サービスへの接続：ツールは実行時にネットワークへ接続しません（`discovered-rules.md` 参照）。

## Code Style

Java と Gradle 向けに次の道具と約束を使います。道具の設定ファイルを置いた後は、その設定を正とし、AI-DLC の提案は設定で扱っていない点に限ります。

- フォーマッタ：Spotless（Gradle プラグイン）で palantir-java-format を適用し、`spotlessCheck` を `./gradlew check` に含めます（Q6）。
- 静的解析：Error Prone だけをコンパイル時に有効にし、違反があればビルドを失敗させます（Q7）。Checkstyle や SpotBugs は入れません。
- ライセンスヘッダー：すべてのソースファイルの先頭に Apache License 2.0 のヘッダーを付けます。Spotless の `licenseHeader` で自動的に付け、抜けは `spotlessCheck` で検出します（Q11）。
- パッケージ名のルート：`cherry.fsa`（Q12）。
- 命名：Java の慣例に従います（クラスは `UpperCamelCase`、メソッド・変数は `lowerCamelCase`、定数は `UPPER_SNAKE_CASE`、パッケージは小文字）。プロジェクト独自の命名規則は設けません。
- 文字コードと改行：ソースは UTF-8、改行は LF に統一し、`.editorconfig` と `.gitattributes` で固定します（3 つの OS で開発・実行するため。制約 C-07）。
- ビルド設定：Gradle Kotlin DSL（制約 C-03）。Gradle Wrapper（`gradlew`）を同梱し、依存のバージョンは Version Catalog（`gradle/libs.versions.toml`）にまとめ、Java のバージョンは toolchain で 25 に固定します（制約 C-01）。
- ビルド時だけ使う道具（Spotless、palantir-java-format、Error Prone、JaCoCo など）は配布物に含めないため、ライブラリのライセンス制約の対象外です（Q8）。
- テストのフィクスチャの .java ファイルにもライセンスヘッダーを付ける（Spotless で抜けを検出し、フィクスチャのコードの形は整形しない）。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:code-generation:06eef5962a20d101d55b51483e1fba0b404c70d05c222574dc8bcc4629cecc4b -->

- Spring Boot の設定は application.properties ではなく application.yml に書く。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:code-generation:f812fbf39773b1d042a9da03975f0996fbc93c2ba0cc3be6cc6cd27f1b2e77ce -->

## Forbidden

<!-- Team-specific forbidden patterns -->

## Mandated

<!-- Team-specific mandates -->

## Corrections

<!-- Self-learning loop appends here. -->
