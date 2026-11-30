# Health Check Report — report --help の説明の修正と依存の更新（v0.1.5）

上流：`deployment-log.md`、`smoke-test-results.md`、`operation/deployment-pipeline/deployment-strategy.md`。

fsa は利用者の PC で動かす CLI で、動き続けるサービスはない。そのため、ここでの「健全さ」は `main` の状態と配布の準備の状態で判断する。

| 項目 | 状態 | 根拠 |
|---|---|---|
| `main` の 3 OS の CI | 良好 | run 46440839483（`027de12`）がすべて成功 |
| 依存の脆弱性 | 良好 | Dependabot の開いている警告 0 件 |
| 開いている Dependabot の PR | なし | PR #3・#4 は閉じていて、取り込んだコミットと CI の結果をコメントした |
| 解析の結果の互換 | 良好 | 固定した入力（タグ `v0.1.4` のソース）で 0.1.4 と 0.1.5 の出力が一致（`construction/code-generation/code-summary.md`） |
| 公開済みの版 | 変更なし | `v0.1.4`（Latest）以前は触れていない |
| リリースの準備 | 準備できている（タグはまだ） | 版 0.1.5、`./gradlew check` と 3 OS の CI が通っている。タグ `v0.1.5` はこの作業では付けない（Deployment Pipeline の Q1：C） |

問題は見つかっていない。戻す必要はない（戻し方は `rollback-runbook.md`）。

## 追記：v0.1.5 のリリースの後（2026-11-30 14:49 UTC）

| 項目 | 状態 | 根拠 |
|---|---|---|
| 公開済みの版 | v0.1.5 が Latest | release.yml の run 46442247947 が成功し、日英のリリースノートを付けて公開した。`v0.1.4` 以前は触れていない |
| 配布する JAR | 良好 | 下書きの JAR で SHA-256・`--version`・`report --help`・同梱の guava を確かめた（`smoke-test-results.md` の追記） |

上の表の「リリースの準備」の行（タグはまだ）は、このリリースで済んだ。
