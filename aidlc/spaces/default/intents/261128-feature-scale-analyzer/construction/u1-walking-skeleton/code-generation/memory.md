<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-29T00:00:00Z — ライセンスヘッダーの著作者は、ご本人の指示で「agwlvssainokuni」にした; 最初の伝達で私が指示を読み違え「the original author or authors」と伝えたが、コミット前に置き換わった。
- 2026-11-29T00:00:00Z — Logback と jakarta.annotation-api は EPL-1.0 ではなく EPL-2.0 の側を選んだ; 実際の版の選択肢に EPL-1.0 がないため。tech-stack-decisions.md の記述と違うので、Unit の確認でご本人に伝える。
- 2026-11-29T00:00:00Z — `.gitignore` に Gradle・Java・IDE・OS の生成物の除外を足した; ご本人の指示「.gitignore よしなに」。.idea/ は共有の設定がコミット済みのため丸ごとは除外せず、IDE が書き換えた .idea/misc.xml はコミットしていない。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
