<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-28T14:15:00Z — team.md の「main のコミットは3 OS で通っていること」に、先に書いたテストだけのコミットの例外を設けた; ご本人が Q1 で C（CI の失敗を認める）を選んだため。例外の範囲を限り、Unit の最後のコミットで通ることを確かめる形にした。チームの決まりとして残すかは Unit の完了の確認で聞く。
- 2026-11-28T14:15:00Z — AWS のナレッジは使わなかった; クラウドの資源がなく、この段階で決めることは CI と配布物だけのため。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
