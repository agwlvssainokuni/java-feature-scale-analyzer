<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-11-29T07:42:00Z — ci-pipeline は SKIP のため、team.md の「取り込む前に CI」の確かめは Step 1 のとおり N/A にした。NFR2（3 つの OS の CI で check が通る）は要件の目標として既存の CI の実行 46238703728 で Met とした

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-29T07:40:00Z — 性能のスクリプト build/perf/run-perf.sh で /usr/bin/time の出力が .stderr に入っていたため、出力先を分けるように直し、結果を消して測り直した（この段階の中の直し 1 回。ソース・基準は変えていない）

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-11-29T07:41:00Z — Minimal でも security-test-instructions.md を作った。NFR3（通信しない）と FR5.5（公開するサンプルの中身）を確かめるため

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-11-29T07:42:00Z — サンプルの計測のし直しの手順は Windows・Linux で未確認（code-summary と同じ）
