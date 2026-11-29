<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-11-29T03:40:00Z — レビューの Minor：report の読み込みで、files.jsonl の inMethod とそのファイルのメソッドの inMethod の和の食い違いを確かめておらず、壊れた中間データが入力の誤り（1）でなく整合 NG（2）になる。files.jsonl の1行の誤りから同じファイルの2つめの誤りが連鎖して出る。Build and Test か u7 で直す。
- 2026-11-29T03:40:00Z — レビューの Minor：「テストを先に書いて失敗を確かめた」のうち 26 件中 23 件の失敗は、コミットしていない途中の状態での実行（dcd0463 はコンパイルの誤り 46 件）。次からは、型だけを足した状態もコミットして失敗を再現できるようにする。
