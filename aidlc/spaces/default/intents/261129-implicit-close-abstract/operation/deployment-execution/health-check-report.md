# Health Check Report — v0.1.4

上流：`deployment-log.md`、`smoke-test-results.md`、`operation/deployment-pipeline/deployment-strategy.md`。

このツールは利用者の PC で動く CLI で、動き続けるサービスはありません。配布の流れと依存の健全さを確かめました。

| 対象 | 確かめ方 | 結果 |
|---|---|---|
| main の CI | `ed7d0bc` の run 46275942723 | 3 OS の check と dependency-submission が success |
| 配布の流れ | release.yml | 動かしていない（タグを付けていないため） |
| 依存の脆弱性 | `gh api repos/{owner}/{repo}/dependabot/alerts?state=open` | 0 件（Build and Test で確かめた） |
| 公開済みの版 | `gh release list` | `v0.1.3`（Latest）・`v0.1.2`・`v0.1.1`・`v0.1.0`。0.1.4 はタグなし |

タグを付けるときは、`cd-config.md` の手順で行い、release.yml の 4 つのジョブと下書きの JAR を確かめます。
