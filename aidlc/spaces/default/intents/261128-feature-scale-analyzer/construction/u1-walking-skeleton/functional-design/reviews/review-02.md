## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T15:14:33Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u1-walking-skeleton/functional-design/rules.md > BR4.5, BR5.4 と functional-spec.md > WF1 手順 5〜6 | ENTRY_POINT の判定の順番が循環している。BR4.5 は ① の StructureAnalyzer が「エントリポイントの指定に当てはまるメソッド」を ENTRY_POINT にすると定めるが、契約（contract-summary.md の `StructureAnalyzer.analyze(..., Set<MethodSignature> entrypoints)`）は、確定したシグネチャの集合を入力にする。ところが BR1.3 の引数を省いた指定（フィクスチャの `ORDER_CANCEL`）は、メソッドの一覧ができて初めて全オーバーロードに展開できる。WF1 の手順 5 には、Cli が定義をどう展開して StructureAnalyzer に渡すかが書かれていない。見つからない起点の警告（BR5.4）が手順 6 にあるのも、この展開の場所が決まっていないことを示している。 | 引数を省いた指定をいつ・誰が展開するかを決めて書く。たとえば「StructureAnalyzer に MethodSelector の一覧を渡し、StructureAnalyzer が当てはまるメソッドを ENTRY_POINT にする」と契約の入力型を直す（contract-summary.md を先に直す）か、「implicitRole の ENTRY_POINT は ② の後に Cli が付ける」と流れを変える。あわせて ENTRYPOINT_NOT_FOUND を出す手順と、WF1 の手順 5・6 を揃える。 | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u1-walking-skeleton/functional-design/entities.md > Entity Model（ReportModel・ScanRequest・ClasspathSpec・IntermediateData） | 契約のインターフェースが使う `ReportModel`・`ScanRequest`・`ClasspathSpec` が、エンティティにも値の型にも定義されていない。BR9.2・BR9.3 は md の中身（総量の整合・機能別の規模・丸めの注記）を決めているが、それを運ぶ値の形が決まっておらず、丸めの注記を ReportWriter と AllocationResult のどちらが計算するかも読み取れない。`ParsedSources` は不透明な型でよいが、それ以外は実装者が推測することになる。 | u1 が使う項目だけの `ReportModel`（総量の整合・機能別・枠・丸めの注記）と `ScanRequest`・`ClasspathSpec`（u1 では空でよい）を entities.md に足す。丸めの注記の計算の持ち主も BR9.3 に書く。 | Unresolved |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u1-walking-skeleton/functional-design/traceability.json > upstream_ids と coverage | unit-of-work-story-map.md が U1 の担当とする NFR5・NFR7・NFR8 が coverage に入っておらず、reverse でも BR10.4（NFR5）に触れるだけである。NFR8（部品の分離）は functional-spec.md の 1 章に 1 文あるだけで規則がなく、NFR7 は 7 章で「この文書では扱わない」としている。検証ツールは通っているが（`pass: true`、gaps 0）、追跡表が U1 の担当範囲を全部は示していない。 | NFR5・NFR7・NFR8 を追跡表に載せ、扱う場所（BR10.4、パッケージ分離の検査、Code Generation）を書く。NFR8 には、部品の外に見せるものを契約の型に限るという検査の規則を rules.md に1つ足すか、Code Generation で扱うと明記する。 | Unresolved |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u1-walking-skeleton/functional-design/rules.md > BR7.2 logic、BR9.1 | BR7.2 の「起点が呼ばれてもいても ENTRY_POINT」は誤記で、意図が読み取りにくい（「呼ばれていても」か）。BR9.1 の runId は時刻と乱数に依存するため、テストで決まった値を期待するには時刻と乱数の差し替えが要るが、規則に書かれていない。 | BR7.2 の文を直す。BR9.1 に、時刻と乱数は差し替えられる入力であることを1行足す。 | Unresolved |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u1-walking-skeleton/functional-design/functional-spec.md > WF1 手順 5〜6、rules.md > BR5.4 | 引数を省いた指定の展開が StructureAnalyzer に移ったため、ENTRYPOINT_NOT_FOUND の診断を出す部品が曖昧になった。WF1 は手順 6（②到達解析）に置いているが、当てはまるメソッドの有無が分かるのは①の StructureAnalyzer である。手順 5 も、Cli が選択子の集合を StructureAnalyzer に渡すことを書いていない。 | WF1 手順 5 に、Cli が `MethodSelector` の集合を StructureAnalyzer に渡すことを書く。BR5.4 に、ENTRYPOINT_NOT_FOUND を出すのが StructureAnalyzer か ReachabilityAnalyzer か、どちらの結果の diagnostics に入るかを書く。 | New |

> R-01 Reviewer note: contract-summary.md の `StructureAnalyzer.analyze(..., Set<MethodSelector> entrypoints)`（115〜116 行）が「定義での指定のまま受け取る」に直っている。BR4.5 と BR1.3 の「指定に当てはまるメソッドを ENTRY_POINT にする」は、メソッドの一覧を持つ StructureAnalyzer の中で展開できるようになり、判定の順番の循環は解けた。ENTRYPOINT_NOT_FOUND を出す部品だけが残る（新しい指摘を参照）。

> R-02 Reviewer note: entities.md に `ReportModel`・`ScanRequest`・`ClasspathSpec` の定義がない。contract-summary.md の `ReportWriter.write(ReportModel, ...)`（143 行）と `ScanRequest`（110 行）は契約にあるが、u1 が使う項目の形は決まっていない。BR9.3 の丸めの注記を計算する部品も未定。

> R-03 Reviewer note: traceability.json の NFR5 は BR10.4 に N/A で触れるだけで、NFR7・NFR8 は載っていない。検証ツールは通っている（`pass: true`）が、U1 の担当範囲を全部は示していない。

> R-04 Reviewer note: rules.md の BR7.2 logic に「起点が呼ばれてもいても」の誤記が残る。BR9.1 の runId が時刻と乱数に依存する点について、差し替えられる入力であるという記述もない。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 構造は整っている。NFR7・NFR8 の抜けはツールでは検出されない内容の指摘（R-03）。 |

### Summary

契約の入力型が修正されて Major の R-01 は解け、Critical と Major は残っていないため、実装者は推測なしに作れる。残るのは値の型の補足、追跡表の網羅、誤記と診断の持ち主の明記という Minor だけである。
