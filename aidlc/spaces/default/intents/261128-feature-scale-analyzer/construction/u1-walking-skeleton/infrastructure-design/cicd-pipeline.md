# CI/CD Pipeline — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-design/reliability-design.md`（5：3 OS・カバレッジ・テストを先に）・`security-design.md`（1：許可した依存の一覧、5：ライセンス）・`performance-design.md`（NFR7.10・NFR7.11）・`scalability-design.md`（ArchUnit の規則）・`observability-design.md`・`logical-components.md`、`inception/domain-design/components.md`、`construction/u1-walking-skeleton/functional-design/functional-spec.md`（end-to-end のフィクスチャ）、`inception/contract-design/contract-summary.md`。回答は `infrastructure-design-questions.md`（Q1）。チームの決まりは team.md（Way of Working・Testing Posture・Deployment）。

配置する先がないため、デプロイの段階・環境の昇格・ブルーグリーンなどはありません。CI は「どのコミットでも `./gradlew check` が3 OS で動き、結果が分かる」ことを受け持ちます。リリース（タグと JAR の公開）はご本人が手動で行い、手順は u7 で書きます。

## 1. いつ動くか

| きっかけ | 対象 |
|---|---|
| `push` | `main`（直接コミットする運用のため、すべてのコミット） |
| `pull_request` | `main` 向け（使うときのため） |
| `workflow_dispatch` | 手動で動かし直すとき |

## 2. ジョブ（1つのジョブを3 OS の行列で動かす）

- 行列：`ubuntu-latest`・`macos-latest`・`windows-latest`。1つの OS で失敗しても、ほかの OS は最後まで動かす（どの OS で何が起きたかを全部見るため）。
- 手順：
  1. ソースを取得する（`.gitattributes` で改行を LF に固定済み。team.md の Code Style）。
  2. Java 25（Temurin）を入れる。Gradle の toolchain も 25 に固定しているため、手元と同じ版で動く。
  3. Gradle を準備する（Gradle Wrapper の検証と、ビルドキャッシュ・依存のキャッシュを使う。NFR7.11）。
  4. `./gradlew check` を、3 OS とも bash で実行する（コマンドを OS で分けないため）。
  5. テストの結果と JaCoCo の報告を、成否にかかわらず成果物として保存する（14日）。

## 3. `./gradlew check` に含めるもの（段階と、止める条件）

| 段階 | 中身 | 止める条件 | 要件 |
|---|---|---|---|
| 依存の確認 | 依存のロックと許可した一覧の突き合わせ（4 を参照） | 一覧にない・版の違う依存がある | NFR5.2 |
| フォーマット | Spotless（palantir-java-format・ライセンスヘッダー） | 差分がある | team.md の Code Style |
| コンパイル | Error Prone を有効にしてコンパイル | Error Prone の違反 | team.md の Code Style |
| 単体のテスト | 部品のテスト（Spring なし）。按分と総量の整合、行の分類、シグネチャ、6区分 など | 失敗 | NFR7.1・NFR7.7・NFR7.9・NFR8.4 |
| 境界のテスト | ArchUnit（公開の範囲・Spring 禁止・依存の向き・ネットワーク API 禁止） | 違反 | NFR5.1・NFR8.1・NFR8.2・NFR8.3 |
| end-to-end のテスト | フィクスチャに対して CLI を実行し、標準出力・標準エラー・終了コード・report.md・実行ディレクトリの外にファイルが増えないこと・待ち受けのポートがないことを確かめる | 失敗 | NFR5.3・NFR5.4・NFR5.5・NFR5.6・NFR5.7・NFR5.8・NFR7.4・NFR7.5・NFR7.6・NFR7.8 |
| カバレッジ | JaCoCo の行カバレッジ | 80% 未満 | NFR7.2 |

記号リンクのテスト（NFR5.6）は、記号リンクを作れない環境（Windows で権限がない場合）では理由を残して飛ばします。macOS と Linux では必ず動きます。

## 4. 許可した依存の一覧（NFR Design のレビューの指摘への手当て）

- **ロック**：Gradle の依存のロックを、実行時に同梱する依存（`runtimeClasspath`）に使い、ロックのファイルをリポジトリに入れます。
- **一覧**：リポジトリに1つのファイル（`gradle/runtime-dependency-allowlist.csv`）を置きます。列は `module`（group:name）・`version`・`license`・`chosenLicense`（二重ライセンスで選んだ側）・`networkCapable`（ネットワークを使う機能の有無）・`conditions`（同梱の条件。例：Logback は「変更しない・NOTICE に書く」）・`checkedAt`。
- **突き合わせ**：Gradle の確認のタスクを `check` に入れ、`runtimeClasspath` の解決結果（推移的な依存を含む）と一覧を比べます。一覧にない依存、版の違う依存、`chosenLicense` が空のものがあれば失敗します。
- 依存を足す・版を上げるときは、ロックを更新し、一覧に行を足して確かめた内容を書きます。u7 では、この一覧から NOTICE を作ります。

## 5. 「テストを先に書く」コミットの扱い（Q1）

- 按分の規則と総量の整合のテストを先に書くときは、失敗するテストだけのコミットを `main` に入れます。**そのコミットでは CI が失敗することを認めます**。
- これは team.md の「`main` へ取り込んだコミットは3 OS すべてで通っていること」の例外で、例外はこの「先に書いたテストだけのコミット」に限ります。
- そのコミットのメッセージには「テストを先に追加（失敗する）」と書き、意図した失敗だと分かるようにします。
- 次の実装のコミットで CI が通る状態に戻します。Unit の完了の確認では、その Unit の最後のコミットが3 OS で通っていることを確かめます。
- CI の側では特別な扱いをしません（失敗は失敗として表示します）。

## 6. 権限と秘密の情報

- CI のジョブの権限は、リポジトリの読み取りだけにします。
- 秘密の情報（トークン・鍵）は使いません。外部のサービスへの送信もありません（project.md の Forbidden。CI が使うのは GitHub の中の仕組みだけです）。
- 使う GitHub Actions は、版をコミットの識別子で固定します（中身が差し替わることへの手当て）。

## 7. リリースと戻し方

- リリースはご本人が手動で行います。3 OS の CI が通ったコミットに `vX.Y.Z` のタグを付け、実行可能 JAR を作って公開します（team.md の Deployment）。CI でのリリースの自動化は作りません。
- 戻し方：利用者は一つ前のバージョンの JAR を使います。公開済みのタグと版は使い回しません。手順の詳細は u7 で書きます。

## 8. まだ確かめていないこと

| 内容 | いつ |
|---|---|
| ArchUnit が Java 25 のクラスファイルを読めること | Code Generation の最初（JavaParser の確認と同じステップ） |
| `macos-latest`・`windows-latest` で Java 25 の Temurin が入ること | 最初の CI の実行 |
