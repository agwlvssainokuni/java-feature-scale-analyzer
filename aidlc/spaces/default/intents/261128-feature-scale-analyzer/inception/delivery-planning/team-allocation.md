# Team Allocation — 機能別コード規模計測ツール（Feature Scale Analyzer）

上流の成果物：`inception/units-generation/unit-of-work.md`、`inception/practices-discovery/team-practices.md`。Bolt の順番は `bolt-plan.md`。

**Bolt** は作業の一部を1回作り切って動くものができるまでの区切り、**mob** は1つの Bolt を一緒に作る人と AI の組です。

このワークフロー（mvp）ではチームの編成のステージを行っていないため、すべての Bolt を AI の開発者（aidlc-developer-agent）が作り、ご本人が確認・承認します。開発者はご本人お一人です（team-practices.md）。

| Bolt | Unit | 作る人（mob） | 確認・承認 |
|---|---|---|---|
| B1 | u1-walking-skeleton | AI の開発者 | ご本人（細い一本の確認と承認） |
| B2 | u2-size-measurement | AI の開発者 | ご本人 |
| B3 | u4-inputs | AI の開発者 | ご本人 |
| B4 | u3-call-graph | AI の開発者 | ご本人 |
| B5 | u5-allocation-output | AI の開発者 | ご本人 |
| B6 | u6-entrypoint-suggester | AI の開発者 | ご本人 |
| B7 | u7-packaging | AI の開発者 | ご本人（リリースの実行もご本人） |

- 各 Bolt の設計とコードは、ステージごとに AI のレビュー担当（設計はアーキテクチャのレビュー担当など）が確かめ、そのうえでご本人が承認します。
- リリース（タグ付けと JAR の公開）は、ご本人が手動で行います（team-practices.md の Deployment）。
