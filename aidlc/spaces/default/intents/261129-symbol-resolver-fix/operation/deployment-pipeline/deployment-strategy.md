# Deployment Strategy — 型の解決の不具合の修正（v0.1.1）

上流：`deployment-pipeline-questions.md`（Q1：A、Q2：B）、`cd-config.md`、前の作業の `261129-guava-cve-fix/operation/deployment-pipeline/deployment-strategy.md`、team.md の Deployment。

| 項目 | 決め | 理由 |
|---|---|---|
| 配布のやり方 | 1 つの実行可能 JAR と `.sha256` を GitHub の Releases に置く（前の作業と同じ） | 利用者の PC で動かす CLI で、サーバーがない |
| 版 | `0.1.1` | 型の解決の不具合の修正（ご本人の判断） |
| タグの push と確かめ・本文 | AI が行う（Q1：A） | 前の作業と同じ手順で、確かめと記録を残せる |
| 公開の承認 | ご本人が下書きを確かめて公開する | team.md：リリースはご本人が手動で行う |
| `v0.1.0` の下書きとタグ | そのまま残す（Q2：B） | 公開するかは、後でご本人が決める |
| feature flag | 使わない | CLI の機能の切り替えはコマンドの引数で行う |

成功の判断：release.yml の 4 つのジョブの成功、下書きの添付 2 つ、SHA-256 の一致、`--version` が `fsa 0.1.1`、JAR の guava が 33.7.2-jre。

注意：`v0.1.0` の下書きが残るため、Releases の画面には `v0.1.0` と `v0.1.1` の 2 つの下書きが並ぶ。`v0.1.0` を公開すると、型の解決の不具合を含む版が利用者に届く（`v0.1.1` の本文に違いを書いておく）。
