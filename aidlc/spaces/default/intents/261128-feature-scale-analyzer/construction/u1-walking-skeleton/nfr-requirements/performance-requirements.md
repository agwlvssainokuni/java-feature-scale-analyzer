# Performance Requirements — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/requirements-analysis/requirements.md`（NFR1 性能：約10万行を10分以内）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`・`rules.md`、`inception/contract-design/contract-summary.md`。回答は `nfr-requirements-questions.md`。

性能の目標（NFR1）は u3（コールグラフと型の解決）と u5（按分と出力）が、設計上の制約として持ちます（unit-of-work-story-map.md）。u1 には性能の要件はありません。ただし、u1 で決める土台（Spring Boot・JavaParser）が NFR1 を妨げないこと、テストが遅くならないことを、次の目安で確かめます。

| ID | 要件 | 確かめ方 | 合否の基準 |
|---|---|---|---|
| NFR7.10 | フィクスチャに対する end-to-end のテスト1回（ツールの起動を含む）が、CI の各 OS で30秒以内に終わる | CI のテストの時間 | 3 OS とも30秒以内 |
| NFR7.11 | `./gradlew check` 全体が、CI の各 OS で10分以内に終わる | CI の実行時間 | 3 OS とも10分以内 |

Spring Boot の起動にかかる数秒は、NFR1 の10分に比べて小さいため、問題にしません。ファイルの読み込みは1ファイルずつで、u1 では並列にしません（並列化を考えるのは u3・u5）。
