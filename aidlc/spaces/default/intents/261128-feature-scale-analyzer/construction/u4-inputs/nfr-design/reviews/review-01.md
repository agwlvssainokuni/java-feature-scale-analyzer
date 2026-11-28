## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T18:45:28Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-design/security-design.md > 2. YAML と JSON の読み方 > 段1「字句」 | YAML の読み込み設定の説明が、実際の依存の API と合っていません。Jackson 3.1.8 の `YAMLParser` は snakeyaml-engine の `ParserImpl`（出来事の段）だけを使い、別名を解決する Composer を使いません。そのため `LoadSettings` の別名の数（`maxAliasesForCollections`）は効きません。`LoadSettings` に文書の数の設定はなく、`YAMLParser` は `DocumentStart` と `DocumentEnd` を読み飛ばして字句を続けます（YAMLParser.java の `case DocumentEnd` と `case DocumentStart` の `continue`）。さらに `LoadSettings` の `codePointLimit` の既定は 3,145,728 文字です（`LoadSettingsBuilder` の定数 `int 3145728` を javap で確認）。設計は `StreamReadConstraints` の長さだけで「本文 10 MB を読める」としていますが、snakeyaml 側の上限は別に残ります。このままだと 3 MB を超える YAML は 10 MB の上限より前に、入力の誤りでない例外で止まります。NFR10.3 の「10 MB の本文を読めるように設定する」を満たせません。 | 次の3点を設計に書き直します。(1) `LoadSettings.builder().setCodePointLimit(...)` を 10 MB の本文を読める大きさに設定する。(2) 2つめ以降の文書は、ルートの値が終わった後にさらに字句が出ることで検出する。「`LoadSettings` で文書の数を 1 にする」「別名の数を 0 にする」という記述は消す。(3) 別名は `YAMLParser.isCurrentAlias()` で検出する。あわせて 3 MB を超え 10 MB 以下の YAML が読めること、超える YAML が入力の誤りになることをテストの項目に加える。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-design/logical-components.md > 部品の中の要素（`Glob` の行）と「依存の向き（変更なし）」の説明 | `Glob` を `scan` に置き、「u5 の AllocationEngine が `scan` から使う」としています。しかし `ArchitectureRulesTest` の許可表は `map.put("allocation", Set.of("core"))`（65 行目）で、`allocation` は `core` にしか依存できません。同じ文書が「依存の向きは u1 のとおりで変えません」と言っており、両立しません。「u5 の Functional Design で確かめる」と先送りしていますが、`Glob` の置き場所は u4 のこの設計で決める事柄で、先送りすると u5 で規則の緩和か `Glob` の移動かが必要になります。 | `Glob` を `core` に移す（`core` は他に依存しないので NFR4.2 の同一結果の保証もそのまま保てる）。または `allocation` から `scan` への依存を認める変更を、理由つきでこの設計に明記して許可表の更新を作業に含める。どちらかをここで決めて書く。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-design/security-design.md > 6. 診断と誤りの文の値の加工 | `DisplayText.quote` の制御文字の説明に「ただし表示の改行を除く」とあります。信頼できない値の中の改行（U+000A）を残すのか、このツール自身が付ける改行を指すのかが読み取れません。値の中の改行を残すと、診断の行の偽装ができます。また 200 文字で切る単位が UTF-16 のコードユニットか文字（コードポイント）かが未定で、サロゲートペアの途中で切れる恐れがあります。双方向の制御の範囲（U+202A〜202E・2066〜2069）に、U+200E・U+200F・U+061C・U+2028・U+2029 は入っていません。 | 値の中の改行は `u000a` の形にする、と明記する。切る単位はコードポイントにする。見えない向きの制御として U+200E・U+200F・U+061C・U+2028・U+2029 を対象に足すか、足さない理由を書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-design/security-design.md > 1. ファイルを読む入口を1つにする と logical-components.md > `InputText` | `InputText.read(Path, Kind)` の戻り値の型が書かれていません。BUILD_FILE の pom.xml は「バイト列のまま」、DEFINITION・CONFIG と settings.gradle は文字列で返すと読めますが、1つのメソッドでは型が決まりません。settings.gradle の読めないバイトを置き換えて警告にする経路（警告をどう返すか）も未定です。1 の 1 の文も「`NOFOLLOW_LINKS` ではなく…」と読み取りにくく、記号リンクを辿ることが意図かどうか確かめにくい状態です。 | 戻り値の型（`byte[]` と `String` を返すメソッドを分ける、または結果の record を定義する）と、置き換えが起きたことの返し方を書く。手順 1 は「記号リンクを辿って通常のファイルか確かめる」と、辿ることを肯定する形に直す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-design` | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | NFR10.1〜10.8・NFR5.1・5.2・NFR4.1〜4.3 の対応表は欠けも孤立もなし。ただし対応表の「OK」は、上の 1 件目のとおり NFR10.2・NFR10.3 の実現方法の API の事実までは確かめていません。 |
| JDK の StAX を実際に動かして確認（`SUPPORT_DTD=false` ほか、設計と同じ設定） | DOCTYPE があると `DTD`（11）の出来事が出る。内部の実体の参照は `ENTITY_REFERENCE`（9）が出る | security-design 3 の「DTD の出来事・実体の参照を入力の誤りにする」は成り立つ。XXE の設計は妥当。 |
| Jackson 3.1.8 / snakeyaml-engine 3.0.1 の読み取り | `YAMLFactoryBuilder.loadSettings(LoadSettings)` あり、`getTypeId()`・`getObjectId()`・`isCurrentAlias()` あり、文書の区切りは読み飛ばし、`codePointLimit` の既定 3,145,728 | 1 件目の根拠。タグ・アンカー・別名の検出自体は実現できる。 |

### Summary

信頼できない入力を読む入口の一本化・XXE 対策・パスの判定・出力前の入力確認という設計の骨格は妥当で、対応表も揃っています。ただし YAML の上限と文書数・別名の設定が依存の実際の API と合わず（10 MB の要件を満たせない）、`Glob` の置き場所が既存の ArchUnit の許可表と矛盾しています。この 2 点（Major）は実装の前に直してください。Major は 2 件のため、規則どおり READY とします。
