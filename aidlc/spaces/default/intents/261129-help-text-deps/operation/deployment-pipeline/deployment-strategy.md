# Deployment Strategy — report --help の説明の修正と依存の更新（v0.1.5）

上流：`deployment-pipeline-questions.md`（Q1：C）、`cd-config.md`、team.md の Deployment と Way of Working。

| 項目 | 決め | 理由 |
|---|---|---|
| 配布のやり方 | 1 つの実行可能 JAR と `.sha256` を GitHub の Releases に置く（これまでと同じ） | 利用者の PC で動かす CLI で、サーバーがない |
| 版 | `0.1.5`（`main` の版） | 説明の文の修正と依存の更新（要件の FR6） |
| タグ | この作業では付けない（Q1：C） | ご本人の判断。付けるときは `cd-config.md` の手順で行う |
| 取り込みの条件 | `main` の push の後、3 OS の CI が通ること | team.md：`main` へ取り込んだコミットは 3 OS すべてで通っていることを条件にする |
| Dependabot の PR | CI が通った後に、取り込んだコミットを示して閉じる（マージしない） | `main` へ直接コミットするトランクベースのため（要件の FR7） |
| 公開の承認 | ご本人が下書きを確かめて公開する | team.md：リリースはご本人が手動で行う |
| 前の版 | `v0.1.4`（Latest）・`v0.1.3`・`v0.1.2`・`v0.1.1`・`v0.1.0` は公開済みのまま触れない | 公開済みのタグと版は使い回さない（team.md） |
| feature flag | 使わない | CLI の機能の切り替えはコマンドの引数で行う |

成功の判断（この作業）：push したコミットで 3 OS の CI が通り、PR #3・#4 が閉じていること。
