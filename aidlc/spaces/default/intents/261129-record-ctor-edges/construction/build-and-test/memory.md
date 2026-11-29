<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-11-29T09:27:00Z — ci-pipeline は SKIP のため、team.md の「取り込む前に CI」の確かめは Step 1 のとおり N/A にした。NFR2（3 つの OS の CI で check が通る）は要件の目標として、CI の実行 46246928478 で Met とした
- 2026-11-29T09:27:00Z — NFR1 (1) の IntermediateData$UnparsedFile は、ご本人の判断（案 A）どおり基準を落とさないものとして Met にした

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-29T09:25:00Z — build/perf/ と NFR1 の確かめのスクリプトが ./gradlew clean で消えていたため、手順のとおりに作り直した（build/perf/run-perf.sh・oss/pom.xml・build/nfr1-check/Nfr1Check.java）。ソース・テスト・基準は変えていない

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-11-29T09:27:00Z — Minimal でも performance-test-instructions.md（NFR4 をこの段階が持つため）と security-test-instructions.md（NFR3 とサンプルの中身）を作った

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-11-29T09:27:00Z — 入れ子の enum の this(...) は未確認（code-summary の懸念のまま）。サンプルの計測のし直しの手順は Windows・Linux で未確認
