<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-11-28T14:05:00Z — NFR Requirements のレビューの指摘（行数の書き方の食い違い・NFR8.3 の書き方の違い・Jackson の版・Windows の記号リンク・runId の差し替え）は、承認済みの要件の文書を直さず、設計の文書の側で正とする扱いを書いて解いた; 要件の文書はレビュー済みで、直すと再レビューが要るため。
- 2026-11-28T14:05:00Z — 追跡の対象に observability-requirements.md の NFR5.8〜NFR5.11 が入らなかった; ツールが拾わなかったため json には入れず、observability-design.md で設計と確かめ方を書いた。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
