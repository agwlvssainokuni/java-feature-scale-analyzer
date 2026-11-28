<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-11-28T11:37:07Z — org.md の Deployment（ステージング配置・本番承認）は、ローカルで手動実行する CLI には当てはまらないため、リリース（配布）の方法として読み替えて提案した。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-28T11:37:07Z — org.md の Code Style の例（Prettier・Black など）は Java に合わないため、Spotless・Error Prone などの Java 向けの候補に置き換えた。
- 2026-11-28T11:47:24Z — Q1 の回答（squash は不要）により、org.md の既定である Bolt ごとの squash マージは採らず、コミットを保ったまま main へ取り込むと確定した。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-11-28T11:37:07Z — mvp の「マージ前に CI 実行」は CI が未定のため、CI があれば CI、なければローカルの ./gradlew check と読み替えた。方法論は既定の test-after を提案し、按分規則への TDD は選択肢として残した。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-11-28T11:37:07Z — ビルド時だけ使う LGPL の道具（Checkstyle・SpotBugs）が C-10 の対象外かどうか、リポジトリの公開先と CI の有無はインタビューで確認する。
