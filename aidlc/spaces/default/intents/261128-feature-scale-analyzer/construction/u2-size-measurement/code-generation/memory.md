<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-28T16:40:00Z — FileLineProfile.readFailureReason を entities.md にない項目として足した（BR5.2 の「理由つき」）。入れ子の上限 1000 は nfr-design/security-design.md の「上限は設けない」と食い違う。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-11-28T16:40:00Z — レビューの Major：括弧のない長い連結式（30,000 項以上）は入れ子の上限を通り抜け、u1 の SourceOnlyCallGraphBuilder がメインのスレッドで StackOverflowError になり実行全体が終了コード 3 で止まる（NFR9.3 に反する）。u3 で走査を ParsedSources.onParserThread に移し、連結式のテストを足す。
- 2026-11-28T16:40:00Z — レビューの Minor：cloc の版が expected.csv と違うとき、FSA_REQUIRE_CLOC=true なら失敗にする（u3 以降で直す）。
