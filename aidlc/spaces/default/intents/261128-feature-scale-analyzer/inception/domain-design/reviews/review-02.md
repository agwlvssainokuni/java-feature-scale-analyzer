## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T12:27:04Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/components.md > component AllocationEngine（depends_on / entities）と component RunStore（behaviour） | AllocationEngine の depends_on は CoreModel だけですが、AllocationShare は FeatureDefinition・MethodUnit・PlatformRule（DefinitionLoader / StructureAnalyzer の持ち物）を指し、按分には FeatureReach も必要です。一方、RunStore は「中間データの形はこの部品だけが持つ」とし、MethodUnit などの持ち主は StructureAnalyzer のままです。そのため、AllocationEngine が受け取る入力の型を誰が定義するのかが決まっておらず、「値だけを受け取る」（ADR-008）の「値」の持ち主が不明です。report コマンドでは RunStore から読み直した値と DefinitionLoader の基盤コード定義が同じ入力型に入る必要があります。 | AllocationEngine の入力（到達・メソッドの行数・基盤コード指定・機能の定義）を CoreModel か RunStore のどちらが型として持つかを決め、depends_on と Entity Ownership の表（References の宣言）を一致させる。Functional Design に持ち越す場合は、その旨と決める場所を components.md に明記する。 | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/traceability.json > coverage FR1.2 | FR1.2 の「見つからない起点は警告して続ける」は components.md では ReachabilityAnalyzer の behaviour に書かれていますが、対応先は DefinitionLoader だけです。 | FR1.2 の target に ReachabilityAnalyzer を加える。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/traceability.json > upstream_ids | 追跡の対象が FR のみで、部品の分け方を直接決めた NFR8（疎結合）、NFR2（cloc 一致）、NFR5（ネットワークなし）、NFR10（安全な読み込み）が含まれていません。components.md の本文では参照されています。 | NFR を追跡に含めるか、含めない理由を decisions.md に一言残す。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/components.md > component Cli > entity EffectiveSettings（identifier: runId） | EffectiveSettings の識別子は runId ですが、runId を作るのは RunStore（Run）です。設定を決める時点では runId がまだなく、作成の順序が書かれていません。 | 設定の確定と runId 発行の順序（Cli が設定を決めてから RunStore に実行を作らせる）を behaviour に一文で書くか、識別子を見直す。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/decisions.md > ADR-004 Consequences（セキュリティ・コンプライアンス） | 中間データにソースの断片が入りうることは書かれていますが、出力ディレクトリの権限や共有時の注意など、扱いの方針がありません。 | 方針（利用者が出力先を管理する前提など）を一文で決めるか、NFR Design で扱うと明記する。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/components.md > component AllocationEngine > entity AllocationResult（references と depends_on） | AllocationResult は Run（owned_by: RunStore）を参照するが、AllocationEngine の depends_on に RunStore がない。さらに AllocationResult の識別子は runId だが、AllocationInput には runId がなく、誰が値を渡すかが書かれていない。AllocationShare では「値として持つ」と注記して解決しているのに、AllocationResult にはその注記がない。 | AllocationResult の Run 参照にも「runId は値として持つ」旨を注記して参照を外すか、AllocationInput に runId を加えて CoreModel の値であることを明記する。Entity Ownership の表も合わせる。 | New |

> R-01 Reviewer note: AllocationInput を CoreModel の値の型として置き、CoreModel の behaviour・responsibilities、AllocationEngine の behaviour、ADR-005（却下案も記載）で一貫している。AllocationEngine の depends_on は CoreModel のみで、AllocationShare の参照も AllocationResult（自部品）に閉じている。ただし AllocationResult から Run への参照が残っている点は、下の新しい指摘で扱う。

> R-02 Reviewer note: traceability.json の FR1.2 の target が「DefinitionLoader, ReachabilityAnalyzer」になり、どちらも components.md に存在する。

> R-03 Reviewer note: decisions.md の「追跡の範囲について」に、NFR は NFR Requirements で追跡すること、設計に直接効いた NFR の ADR との対応が書かれている。

> R-04 Reviewer note: Cli の behaviour に「設定が確定してから RunStore に実行を作らせて runId を受け取り、設定に結びつける」とあり、入力の誤りでは実行を作らないことも書かれている。

> R-05 Reviewer note: RunStore の behaviour と ADR-004 に、出力ディレクトリはローカルのみで場所と共有は利用者が管理すること、詳細は NFR Design で決めることが書かれている。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 目視による YAML カタログの確認（名前の一意・depends_on と dependents の対称・自己依存なし・循環なし） | PASS | 13部品の名前は一意で、depends_on と dependents は対称、依存は非循環。CoreModel と Messages は他に依存しない。 |
| traceability.json の確認 | PASS | 42個の FR すべてに target があり、target はすべて components.md に実在する部品。 |
| 参照が owned_by の部品を指しているかの確認 | PASS（Minor 1件） | 所有者は実在する。ただし AllocationResult → Run は、depends_on にない RunStore を指している（上の新しい指摘）。 |

### Summary

前回の R-01〜R-05 はすべて直っている。按分の入力を CoreModel に置いたことで、AllocationEngine は CoreModel だけに依存する形になった。残る指摘は AllocationResult の Run 参照と runId の出どころの Minor 1件で、実装前にあいまいさが残る程度であり、READY を妨げない。
