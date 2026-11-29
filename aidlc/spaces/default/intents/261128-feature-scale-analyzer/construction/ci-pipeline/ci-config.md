# CI Config — Feature Scale Analyzer（fsa）

上流の成果物：`construction/build-and-test/build-and-test-summary.md`・`test-results.md`・`build-instructions.md`、各 Unit の `code-generation/code-summary.md`（とくに u1・u2・u7）、u1・u7 の `infrastructure-design/cicd-pipeline.md`、`ci-pipeline-questions.md`（Q1・Q2 とも A）、team.md（Way of Working・Testing Posture・Deployment）。

CI の道具は GitHub Actions。リポジトリは公開（PUBLIC）、既定のブランチは `main`。トランクベースで `main` へ直接コミットし、プルリクエストのレビューは必須にしない（team.md）。

## 1. ワークフローの一覧

| ファイル | きっかけ | ジョブ | 権限 | 中身 |
|---|---|---|---|---|
| `.github/workflows/ci.yml` | `main` への push、`main` への pull request、手動 | `check`（ubuntu-24.04・macos-15・windows-2025 の行列、`fail-fast: false`） | `contents: read` | checkout（`persist-credentials: false`）→ Temurin 25 → setup-gradle（Wrapper の検証とキャッシュ）→ Linux だけ cloc 2.12（SHA-256 で固定）→ `./gradlew check` → `./gradlew bootJar` → JAR の `--version`・`--help` → テストと JaCoCo の報告を保存（14 日） |
| 同上 | `main` への push のときだけ | `dependency-submission`（ubuntu-24.04）**この段階で追加** | `contents: write`（このジョブだけ） | checkout → Temurin 25 → `gradle/actions/dependency-submission` で Gradle の依存の一覧を GitHub の依存グラフに送る（Dependabot alerts の元） |
| `.github/workflows/release.yml` | タグ `v[0-9]+.[0-9]+.[0-9]+` の push | `verify` → `check`（3 OS）→ `build` → `draft`（`needs` でつなぐ） | 既定 `contents: read`、`draft` だけ `contents: write` | タグが `main` の履歴の上にあること・タグの版と `printVersion` の一致 → 3 OS の check と JAR の起動 → JAR と `.sha256` → 同じタグの Release がないことを確かめて下書きを作る（u7 の cicd-pipeline.md 2） |
| `.github/dependabot.yml` **この段階で追加** | 週1回 | Gradle と GitHub Actions の版の更新の pull request（それぞれ最大 5 件） | — | 取り込むかはご本人が決める。配布物に入るライブラリを上げるときは、採用の前にライセンスを確かめ、`gradle/runtime-dependency-allowlist.csv` と `NOTICE` を同じコミットで直す（project.md の Mandated） |

Actions はすべてコミットの SHA で固定する（`actions/checkout` v7.0.1・`actions/setup-java` v6.3.0・`gradle/actions/setup-gradle` と `gradle/actions/dependency-submission` v6.4.1（同じリポジトリの同じコミット `8da46b5…`。`dependency-submission/action.yml` があることを `gh api` で確かめた）・`actions/upload-artifact` v7.0.2・`actions/download-artifact` v7.0.0）。Dependabot の Actions の更新の pull request も SHA の固定のまま届く。

## 2. ブランチの保護（GitHub の設定。リポジトリのファイルではない）

- GitHub の Ruleset「main を守る（強制 push と削除の禁止）」（id 28321484、`enforcement: active`、対象は既定のブランチ）を作った。規則は `non_fast_forward`（強制 push の禁止）と `deletion`（削除の禁止）だけ。
- 直接の push はこれまでどおりできる。CI が通らないと取り込めない形の保護（必須の確かめ）は、直接 push する進め方では使えないため置かない。代わりに「`main` のコミットは 3 OS の CI が通っていること」をご本人が確かめる（team.md、push のたびに CI の結果を見る）。
- 戻し方：GitHub の Settings → Rules → Rulesets で無効にするか消す（`gh api -X DELETE repos/{owner}/{repo}/rulesets/28321484`）。

## 2a. リポジトリの設定（GitHub の設定）

- Dependabot alerts を有効にした（`gh api -X PUT repos/{owner}/{repo}/vulnerability-alerts`）。最初の push（1c47dbf）では依存グラフが無効だったため `dependency-submission` が「The Dependency graph is disabled for this repository」で失敗し、有効にしてからそのジョブだけを再実行して成功した（実行 46227789543、3 OS の check も成功）。
- 戻し方：`gh api -X DELETE repos/{owner}/{repo}/vulnerability-alerts`、または Settings → Code security。

## 3. 秘密の値と通信

- 秘密の値は GitHub が渡す `GITHUB_TOKEN` だけ。書き込みの権限は `dependency-submission` と `release.yml` の `draft` のジョブだけ。
- CI の通信はビルドの時のもの（Gradle の依存の取得、cloc の取得、依存グラフへの依存の一覧の送信）だけで、ツールの実行時の通信ではない。依存グラフに送るのはビルドの依存の座標と版の一覧で、解析対象のコードや解析結果は送らない（project.md の Forbidden）。

## 4. 成果物の置き場所

- 配布物：GitHub の Releases（`feature-scale-analyzer-<版>.jar` と `.sha256`）。下書きを作るのは `release.yml`、公開はご本人（team.md の Deployment）。
- CI の報告：Actions の成果物（`reports-<OS>`、14 日）。

## 5. Build and Test のコマンドとの対応

| Build and Test のコマンド | CI での実行 |
|---|---|
| `./gradlew clean check`（buildSrc のテストと Spotless・本体の Spotless・Error Prone・依存の一覧の確認・checkNotice・`test`・`bootJarTest`・JaCoCo 80%） | `ci.yml` の `check` の `./gradlew check`（3 OS。CI はまっさらなチェックアウトなので `clean` は要らない） |
| cloc の実物との比較（`FSA_REQUIRE_CLOC`・`FSA_CLOC_LIVE`） | Linux のジョブで cloc 2.12 を入れて必ず動かす |
| `./gradlew bootJar` と `java -jar … --version`・`--help` | `ci.yml` の `check` の後の2つのステップ（3 OS） |
| 公開 OSS での性能・cloc の一致・sandbox（手で1回） | CI では動かさない（`performance-test-instructions.md` の手順で、大きな変更のときにご本人の PC で測り直す）。品質の関門ではない |
