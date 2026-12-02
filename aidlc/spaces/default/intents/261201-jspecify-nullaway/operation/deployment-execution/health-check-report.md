# Health Check Report — JSpecify と NullAway の組み込み（v0.1.6）

上流：`deployment-execution-questions.md`（要約の確認済み）、`deployment-log.md`、`smoke-test-results.md`、`operation/deployment-pipeline/deployment-strategy.md`。

fsa は利用者の PC で動かす CLI で、動き続けるサービスはない。そのため、ここでの「健全さ」は `main` の状態と配布の準備の状態で判断する。

| 項目 | 状態 | 根拠 |
|---|---|---|
| `main` の 3 OS の CI | 良好 | run 46924802134（`893e429`）がすべて成功 |
| 依存の脆弱性 | 良好 | Dependabot の開いている警告 0 件、開いている PR 0 件 |
| 解析の結果の互換 | 良好 | 固定した入力（タグ `v0.1.5` のソース）で 0.1.5 と 0.1.6 の出力が一致（`construction/code-generation/code-summary.md`） |
| 配布物の中身 | 変更なし | lockfile・同梱するライブラリの一覧・NOTICE に差分なし、`bootJarTest` 通過 |
| 公開済みの版 | 変更なし | `v0.1.5`（Latest）以前は触れていない |
| リリースの準備 | 準備できている（タグはご本人） | 版 0.1.6、3 OS の CI が通っている。手順は `cd-config.md`、リリースノートの案は `release-notes-v0.1.6.md` |

問題は見つかっていない。戻す必要はない（戻し方は `rollback-runbook.md`）。
