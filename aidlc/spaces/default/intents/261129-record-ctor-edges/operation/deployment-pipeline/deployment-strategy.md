# Deployment Strategy — record のコンストラクタの辺の修正（v0.1.2）

上流：`deployment-pipeline-questions.md`（Q1：A）、`cd-config.md`、前の作業の `261129-symbol-resolver-fix/operation/deployment-pipeline/deployment-strategy.md`、team.md の Deployment。

| 項目 | 決め | 理由 |
|---|---|---|
| 配布のやり方 | 1 つの実行可能 JAR と `.sha256` を GitHub の Releases に置く（前の作業と同じ） | 利用者の PC で動かす CLI で、サーバーがない |
| 版 | `0.1.2` | record のコンストラクタの辺の修正（ご本人の判断） |
| タグの push と確かめ・本文 | AI が行う（Q1：A） | 前の作業と同じ手順 |
| 公開の承認 | ご本人が下書きを確かめて公開する | team.md：リリースはご本人が手動で行う |
| 前の版 | `v0.1.1`・`v0.1.0` は公開済みのまま触れない | 公開済みのタグと版は使い回さない（team.md） |
| feature flag | 使わない | CLI の機能の切り替えはコマンドの引数で行う |

成功の判断：release.yml の 4 つのジョブの成功、下書きの添付 2 つ、SHA-256 の一致、`--version` が `fsa 0.1.2`、JAR の guava が 33.7.2-jre。公開すると `v0.1.2` が Latest になる。
