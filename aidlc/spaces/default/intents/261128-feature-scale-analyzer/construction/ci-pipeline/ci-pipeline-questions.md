# CI Pipeline の質問

CI はすでに `.github/workflows/ci.yml`（main への push と pull request、3 OS の `./gradlew check` と JAR の起動の確かめ）と `.github/workflows/release.yml`（タグからの Releases の下書き）があり、Build and Test の後の push（654ca25）で 3 OS とも通っています。次の4つは、これまでの決定（team.md・u1/u7 の Infrastructure Design）で答えが決まっているので、記録だけ残します。

## 決まっている答え（記録）

- CI の道具：GitHub Actions（team.md の Testing Posture、u1 の cicd-pipeline.md）。
- ブランチの方針：トランクベース。`main` へ直接コミットし、プルリクエストのレビューは必須にしない（team.md の Way of Working）。
- マージの前の品質の関門：`./gradlew check`（Spotless・Error Prone・依存の一覧の確認・checkNotice・全テスト・bootJarTest・行カバレッジ 80%）と JAR の起動の確かめが、macOS・Windows・Linux の 3 つで通ること（team.md、Build and Test）。
- 成果物の置き場所：GitHub の Releases（JAR と `.sha256`。u7 の infrastructure-specification.md）。

## 質問

### Q1. 依存ライブラリの脆弱性（CVE）の確かめ

Build and Test では、同梱するライブラリの既知の脆弱性を照らし合わせていません（既知の限界）。リポジトリは公開（PUBLIC）です。

A. Dependabot を設定する（`.github/dependabot.yml`：Gradle と GitHub Actions の版の更新を週1回の pull request で知らせる）。あわせて、GitHub の依存グラフに Gradle の依存を送る `gradle/actions/dependency-submission` を ci.yml の別のジョブ（Linux だけ、`contents: write`）で動かし、脆弱性の警告（Dependabot alerts）が出るようにする
B. A の Dependabot だけ（版の更新の知らせのみ。依存グラフへの送信はしない）
C. OWASP dependency-check の Gradle プラグインを CI で動かす（NVD のデータを毎回取りに行くため遅く、API キーが要る）
D. いまは入れない（README の既知の限界のまま）
X. Other (please specify)

AI の推奨：**A**。理由：公開リポジトリでは無料で、ビルドに道具を足さずに済み（配布物は変わらない）、警告は GitHub の画面とメールで届く。依存グラフへの送信は CI の上の Gradle の依存の一覧だけで、解析対象のコードや解析結果は送らない（project.md の Forbidden はツールの実行時の話で、CI のビルドの依存の一覧は当たらない）。C は遅く、秘密の値が増える。

[Answer]: A

### Q2. main を守る設定（ブランチの保護）

いま `main` には保護の設定がありません。直接 push する進め方なので、「CI が通らないと取り込めない」形の保護は使えません。

A. 強制 push（force push）と `main` の削除だけを禁じる（GitHub の Rulesets。直接の push はこれまでどおりできる）
B. 何も設定しない（いまのまま）
C. プルリクエストを必須にし、3 OS の CI を必須の確かめにする（進め方を変える）
X. Other (please specify)

AI の推奨：**A**。理由：トランクベースで直接 push する進め方（team.md）を変えずに、履歴の書き換えと消してしまう事故だけを防げる。設定はご本人の GitHub の画面か `gh api` で行う（リポジトリのファイルではない）。

[Answer]: A
