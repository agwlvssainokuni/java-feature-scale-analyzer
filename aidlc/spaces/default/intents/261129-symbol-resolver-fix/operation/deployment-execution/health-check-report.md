# Health Check Report — v0.1.1

上流：`deployment-log.md`、`smoke-test-results.md`、`operation/deployment-pipeline/deployment-strategy.md`。

このツールは利用者の PC で動く CLI で、動き続けるサービスや健康の確かめの窓口はない。代わりに、配布の流れと依存の健全さを確かめた。

| 対象 | 確かめ方 | 結果 |
|---|---|---|
| main の CI | `c96be3a` の run 46239722020 | 3 OS の check と dependency-submission が success |
| 配布の流れ | release.yml の run 46239962489 | 4 つのジョブがすべて success |
| 依存の脆弱性 | `gh api repos/{owner}/{repo}/dependabot/alerts?state=open` | 0 件 |
| 下書きの JAR | `smoke-test-results.md` | すべて合格 |
| 公開済みの版 | `gh release list` | `v0.1.0` が公開済み（Latest）。型の解決の不具合を含むため、`v0.1.1` を公開して入れ替えを促す |

公開の後の見張り：Dependabot alerts と CI の結果（メールの通知）、GitHub の Issues。問題が見つかったら `rollback-runbook.md` の 2 に沿って、新しいパッチの版（0.1.2）で直す。
