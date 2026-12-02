# Deployment Strategy — JSpecify と NullAway の組み込み（v0.1.6）

上流：`deployment-pipeline-questions.md`（Q1：C）、`cd-config.md`、team.md の Deployment と Way of Working、`inception/requirements-analysis/requirements.md`（FR5）。

| 項目 | 決め | 理由 |
|---|---|---|
| 配布のやり方 | 1 つの実行可能 JAR と `.sha256` を GitHub の Releases に置く（これまでと同じ） | 利用者の PC で動かす CLI で、サーバーがない |
| 版 | `0.1.6`（`main` の版） | 要件 FR5（Q5：0.1.6 でリリース） |
| 役割の分け方 | AI は `main` の push と 3 OS の CI の確かめ、手順とリリースノートの案の用意まで。タグ `v0.1.6` の付与から下書きの確かめ・公開まではご本人（Q1：C） | ご本人の判断。公開は利用者に届く取り消しにくい操作 |
| 取り込みの条件 | `main` の push の後、3 OS の CI が通ること（`nullAwayCanary` を含む） | team.md：`main` へ取り込んだコミットは 3 OS すべてで通っていることを条件にする |
| 公開の承認 | ご本人が下書きを確かめて公開する | team.md：リリースはご本人が手動で行う |
| 前の版 | `v0.1.5`（Latest）以前は公開済みのまま触れない | 公開済みのタグと版は使い回さない（team.md） |
| 段階的な配布 | 行わない（blue/green・canary は当てはまらない） | 利用者が JAR を選んで落とす配布で、切り替える稼働中の環境がない |
| feature flag | 使わない | CLI の機能の切り替えはコマンドの引数で行う。今回は利用者に見える機能の変更もない |

成功の判断：

- この作業（AI の分）：push した最新のコミットで 3 OS の CI が通っていること。手順とリリースノートの案があること。
- リリース（ご本人の分）：release.yml の 4 つのジョブが成功し、下書きの確かめ（`cd-config.md` の手順 4）がすべて合い、v0.1.6 が Latest として公開されていること。
