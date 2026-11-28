<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-11-28T13:24:52Z — AST 解析ライブラリの選定は技術の選定なので、この段階では聞かず NFR Requirements に回した; Functional Design は技術に依存しない書き方と決まっており、B1 の前提（選定してから着手）は Code Generation の前に満たせば足りる。
- 2026-11-28T13:24:52Z — 追跡の対象は FR1.7 と FR4.6 の2つだけになった; ストーリーマップで u1 は NFR5・NFR7・NFR8 だけを持ち、FR は「複数の Unit にまたがるもの」の表から拾われた。ほかの規則は u1 の最小版として reverse に理由つきで並べた。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-28T13:24:52Z — 解析不可のファイルの扱い（BR4.6）と UNPARSED 枠（BR8.4）を u1 にも最小で入れた; unit-of-work.md の u1 の範囲には書かれていないが、総量の整合を崩さずに続けるにはどこかの枠に入れる必要があり、規則も単純なため。フィクスチャには含めない（Q4）。
- 2026-11-28T13:24:52Z — C1 に MethodSelector（引数を省いた指定）を足した; MethodSignature だけでは「引数なし」と「引数を省いた」を区別できないため。u1 は C1 の持ち主なので互換のある追加として扱った。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-11-28T13:24:52Z — メソッド外の行の按分の比率（BR8.3）は code・comment・blank の合計の行数で取った; 区分ごとの比率にすると区分によって 0 除算が起きうる。FR4.4 の受け入れ基準も行数の合計で書かれている。
- 2026-11-28T13:24:52Z — 最短経路（FR3.10）は u1 では作らない; md の2節に出ず、u3 で到達の規則と一緒に作る方が手戻りが少ない。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
