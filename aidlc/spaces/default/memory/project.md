# Project-Level Rules

> Project-specific specialisation and corrections. Loaded after `org.md` and
> `team.md` as strict-additive guidance.
> Populated by practices-discovery and the self-learning loop.
>
> Use sparingly: most teams don't need a project layer. Reach for it
> only when this specific project needs stable, durable guidance beyond the
> team practice (for example, package-specific release checks or an additional
> regression suite for a legacy component).

## Way of Working

<!-- Project-specific specialisation. Example: -->
<!-- This monorepo requires package-scoped branch names and a package owner -->
<!-- review in addition to the team's normal merge policy. -->
<!-- A project that merges into another branch than team.md names says so on its own line, read before team.md's: -->
<!-- - **Integration branch**: develop -->

- コミットはこまめに行う（各ステップの成果物・コードの区切りごとに、今いるブランチへコミットする）。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:intent-capture:ec911a1fb8ee245bc26bd95096994334ae100bfbefd5ce691b00244dea8affbc -->

- コミットメッセージ（コミットコメント）は日本語で書く。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:intent-capture:9cdc16bfa6b05579a95ecb07be7c3b136d1e954ce9ec48748a58a678622e94a4 -->

- Code Generation では、計画のステップの単位でもできるだけコミットする。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:code-generation:6381d3e134bed36a222ac83bc6d0233bcf3d5cec91991f8e6c8ede5c43dcd8f0 -->

## Walking Skeleton

<!-- Project-specific specialisation. Example: -->
<!-- The walking skeleton must exercise the legacy service adapter as well -->
<!-- as the new service boundary. -->

## Testing Posture

<!-- Project-specific specialisation. -->

## Guard Policy

<!-- Project-specific. Mode: strict, relaxed, or off. Strict here holds for every intent, whatever one person asks in chat; relaxed or off here applies to every intent whose policy came from its scope, unless the person sets another; changing this line changes it. A section under the retired Change Control heading, written by an earlier release, is still read. -->

## Deployment

<!-- Project-specific specialisation. -->

## Code Style

<!-- Project-specific specialisation. -->

- ソースのライセンスヘッダー（Apache License 2.0）の著作者は agwlvssainokuni とする（Copyright <年> agwlvssainokuni）。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:code-generation:f586ad605c7be38094f8158e39cd2616e79cb6aa461bab1baa633e5b36af4c14 -->

## Tech Stack

<!-- Technology choices locked for this project. -->

## Decided

<!-- Decisions made in earlier stages that should not be re-asked. -->
<!-- Format: DECIDED: [decision] (Stage [slug], [date]) -->

## Scope Overrides

<!-- Custom scope rules for this project. -->

## Forbidden

<!-- Populated by practices-discovery affirmation gate. -->
<!-- Format: - NEVER [behavior] (affirmed [date]) -->
<!-- Example: - NEVER throw exceptions across service layer boundaries (affirmed 2026-05-17) -->

- NEVER 解析対象のコードや解析結果を外部のサービスへ送らない（解析はローカルで完結させ、実行時にネットワークへ接続する機能を持たない）。 (affirmed 2026-11-28)

## Mandated

<!-- Populated by practices-discovery affirmation gate. -->
<!-- Format: - ALWAYS [behavior] (affirmed [date]) -->
<!-- Example: - ALWAYS use Result<T,E> for fallible operations in service layer (affirmed 2026-05-17) -->

- ALWAYS 本ツールは Apache License 2.0 のもとで公開・配布する。 (affirmed 2026-11-28)

- ALWAYS 配布物に含めるライブラリは Apache License 2.0 と互換性のあるライセンスのものだけを選び、採用前にライセンスを確認する（配布物に含まれないビルド時だけの道具は対象外）。 (affirmed 2026-11-28)

## Corrections

<!-- Project-specific corrections from human feedback. -->
<!-- Format: NEVER/ALWAYS [behavior] (learned [date]) -->
- 質問で選択肢を示すときは、AI の推奨する選択肢とその理由も示す。 (learned 2026-11-28) <!-- cid:261128-feature-scale-analyzer:intent-capture:97d6ab16e66df33021b0c65395d3303fc4cec10045d62643fb4550fb96dc929a -->
