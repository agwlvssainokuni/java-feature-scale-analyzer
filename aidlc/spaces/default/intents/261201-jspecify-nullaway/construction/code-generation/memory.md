<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-02T00:00:00Z — カナリアの Error Prone のクラスパスは、解決できない `errorprone` の構成の代わりに main の `annotationProcessor` を使った（開発担当の判断。code-summary の「計画からの違い」）。
- 2026-12-02T00:00:00Z — `samples/self-analysis/fsa.yaml` の除外に `src/nullawayCanary/**` を足した（計画にない計測の定義の変更。承認の場で示す）。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
