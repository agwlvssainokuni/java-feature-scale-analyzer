# Deployment Strategy — enum の this(...) の修正と互換のコードの片づけ（v0.1.3）

上流：`deployment-pipeline-questions.md`（Q1：C）、`cd-config.md`、前の作業の `261129-record-ctor-edges/operation/deployment-pipeline/deployment-strategy.md`、team.md の Deployment。

| 項目 | 決め | 理由 |
|---|---|---|
| 配布のやり方 | 1 つの実行可能 JAR と `.sha256` を GitHub の Releases に置く（前の作業と同じ） | 利用者の PC で動かす CLI で、サーバーがない |
| 版 | `0.1.3`（`main` の版は 0.1.3 のまま） | enum の修正と片づけ（ご本人の判断） |
| タグ | この作業では付けない（Q1：C） | ご本人の判断。付けるときは `cd-config.md` の手順で行う |
| 公開の承認 | ご本人が下書きを確かめて公開する | team.md：リリースはご本人が手動で行う |
| 前の版 | `v0.1.2`（Latest）・`v0.1.1`・`v0.1.0` は公開済みのまま触れない | 公開済みのタグと版は使い回さない（team.md） |
| feature flag | 使わない | CLI の機能の切り替えはコマンドの引数で行う |

成功の判断（タグを付けるとき）：release.yml の 4 つのジョブが成功し、下書きに添付が 2 つあり、SHA-256 が一致し、`--version` が `fsa 0.1.3` であること。公開すると `v0.1.3` が Latest になります。
