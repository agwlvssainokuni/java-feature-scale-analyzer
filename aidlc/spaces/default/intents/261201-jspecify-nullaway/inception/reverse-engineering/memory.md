<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-02T00:00:00Z — 焦点の範囲を「ビルドの設定」と「src/main/java の null の扱い」と解釈した（ご本人が Focused scan を選択）。テスト・文書は今回の変更の対象外。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-02T00:00:00Z — ArchUnit の規則（core・allocation は java.. だけに依存）が org.jspecify のアノテーションで失敗する見込み。規則に org.jspecify.annotations.. を足すかを要件で決める。
- 2026-12-02T00:00:00Z — NullAway をテストのコンパイルから外す設定、jspecify の直接宣言（compileOnly か implementation か、版 1.0.1）を要件・計画で決める。
- 2026-12-02T00:00:00Z — 違反の見込みは 120〜200 件（コンパイルしていない見込み）。-Werror のため有効化と解消は同じ変更になる。
