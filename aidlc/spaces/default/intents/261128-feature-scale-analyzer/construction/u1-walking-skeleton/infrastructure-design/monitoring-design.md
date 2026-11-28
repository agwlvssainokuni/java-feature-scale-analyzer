# Monitoring Design — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-design/observability-design.md`（3つの経路）・`reliability-design.md`・`performance-design.md`・`security-design.md`・`scalability-design.md`・`logical-components.md`、`inception/domain-design/components.md`、`construction/u1-walking-skeleton/functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`。CI は `cicd-pipeline.md`。

ツール自体は常駐せず、実行時に外へ何も送らないため（NFR5）、実行中の監視の仕組み（メトリクスの収集・ログの集約・トレース・ダッシュボード）は作りません。実行時に利用者が見るものは `observability-design.md` の3つの経路（標準出力・標準エラー・`--verbose` の詳しいログ）です。監視の対象は、開発の健全さを示す CI です。

## Metrics & KPIs

| Metric | Source | Threshold | Why it matters |
|---|---|---|---|
| 3 OS の `./gradlew check` の成否 | GitHub Actions | Unit の最後のコミットで3 OS とも成功（先に書いたテストだけのコミットは例外。`cicd-pipeline.md` 5） | NFR7.3 |
| 行カバレッジ | JaCoCo の報告 | 80% 以上 | NFR7.2 |
| end-to-end のテスト1回の時間 | テストの結果 | 30秒以内 | NFR7.10 |
| `./gradlew check` 全体の時間 | GitHub Actions | 10分以内 | NFR7.11 |
| 依存の確認の成否 | `check` の依存の確認 | 一覧との食い違い 0 件 | NFR5.2 |

## Alerts

| Alert | Condition | Severity | Routes to |
|---|---|---|---|
| CI の失敗 | どれかの OS で `check` が失敗 | 高（先に書いたテストだけのコミットでは想定どおり） | GitHub の通知でご本人へ |
| カバレッジの不足 | 行カバレッジが 80% 未満で `check` が失敗 | 高 | CI の失敗として通知 |
| 依存の食い違い | 許可した一覧にない依存 | 高 | CI の失敗として通知 |

## SLIs / SLOs

| SLI | SLO target | Measurement window |
|---|---|---|
| Unit の最後のコミットで3 OS の CI が成功している割合 | 100% | Unit ごと（完了の確認のとき） |

常駐するサービスではないため、可用性や応答時間の SLO はありません。

## Logs & Tracing

- 実行時のログはファイルに書かず、集約もしません（NFR5.4）。`--verbose` のときだけ標準エラーに出ます。
- CI のテストの結果と JaCoCo の報告は、GitHub Actions の成果物として14日保存します。失敗したときの調べ方は、その報告とジョブの記録です。
- 分散トレース・ダッシュボードは作りません。
