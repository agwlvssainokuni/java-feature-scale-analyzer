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
- 2026-11-28T19:55:00Z — レビューの Major：入力の誤りの「項目」と「直し方」に、解析対象のディレクトリ名から来た相対パスが DisplayText.quote を通さずに出る（MavenModuleReader → InputText.readBytes の item → InputErrorPrinter。U+202E が生のまま出る）。NFR10.7 に反する。InputErrorPrinter で全項目を quote に通す形で直し、テストを足す（Build and Test か u5 の Code Generation で）。
- 2026-11-28T19:55:00Z — レビューの Minor：GradleSettingsReader が `include 'app'; include 'lib'`（セミコロン区切り）を読めず、`includeFlat` を警告なしで読み飛ばす。同じ時に直す。
