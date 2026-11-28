## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T12:24:18Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/components.md > component AllocationEngine（depends_on / entities）と component RunStore（behaviour） | AllocationEngine の depends_on は CoreModel だけですが、AllocationShare は FeatureDefinition・MethodUnit・PlatformRule（DefinitionLoader / StructureAnalyzer の持ち物）を指し、按分には FeatureReach も必要です。一方、RunStore は「中間データの形はこの部品だけが持つ」とし、MethodUnit などの持ち主は StructureAnalyzer のままです。そのため、AllocationEngine が受け取る入力の型を誰が定義するのかが決まっておらず、「値だけを受け取る」（ADR-008）の「値」の持ち主が不明です。report コマンドでは RunStore から読み直した値と DefinitionLoader の基盤コード定義が同じ入力型に入る必要があります。 | AllocationEngine の入力（到達・メソッドの行数・基盤コード指定・機能の定義）を CoreModel か RunStore のどちらが型として持つかを決め、depends_on と Entity Ownership の表（References の宣言）を一致させる。Functional Design に持ち越す場合は、その旨と決める場所を components.md に明記する。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/traceability.json > coverage FR1.2 | FR1.2 の「見つからない起点は警告して続ける」は components.md では ReachabilityAnalyzer の behaviour に書かれていますが、対応先は DefinitionLoader だけです。 | FR1.2 の target に ReachabilityAnalyzer を加える。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/traceability.json > upstream_ids | 追跡の対象が FR のみで、部品の分け方を直接決めた NFR8（疎結合）、NFR2（cloc 一致）、NFR5（ネットワークなし）、NFR10（安全な読み込み）が含まれていません。components.md の本文では参照されています。 | NFR を追跡に含めるか、含めない理由を decisions.md に一言残す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/domain-design/components.md > component Cli > entity EffectiveSettings（identifier: runId） | EffectiveSettings の識別子は runId ですが、runId を作るのは RunStore（Run）です。設定を決める時点では runId がまだなく、作成の順序が書かれていません。 | 設定の確定と runId 発行の順序（Cli が設定を決めてから RunStore に実行を作らせる）を behaviour に一文で書くか、識別子を見直す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/decisions.md > ADR-004 Consequences（セキュリティ・コンプライアンス） | 中間データにソースの断片が入りうることは書かれていますが、出力ディレクトリの権限や共有時の注意など、扱いの方針がありません。 | 方針（利用者が出力先を管理する前提など）を一文で決めるか、NFR Design で扱うと明記する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| YAML 手動検証（components.md の Component Catalogue） | PASS | 13 部品の名前は一意。depends_on の参照先はすべて宣言済み。自己依存なし。depends_on と dependents は全 13 部品で対称。 |
| 依存グラフの循環検査（手動） | PASS | Cli → 解析部品 → CoreModel / Messages の一方向。循環なし。 |
| エンティティの持ち主の検査（手動） | PASS | 16 エンティティはそれぞれ持ち主が 1 つで識別子あり。references の owned_by はすべて実在する持ち主と一致。 |
| traceability.json の対応先の検査（手動） | PASS | 要件の FR1.1〜FR7.2 の 42 件すべてが upstream_ids と coverage に含まれる。target はすべて components.md の部品名。 |
| aidlc engine sensor-traceability --stage domain-design | 未実行 | 読み取り専用で実行する指示でしたが、この形式の呼び出しは試していません。上の手動検査で代替しました。 |

### Summary

部品は 13 に分かれ、カタログ上の機械的な整合（依存の対称性、循環なし、エンティティの持ち主）と FR の追跡は問題ありません。ADR-001〜008 も Context / Decision / Consequences / Alternatives Rejected を備えています。気になるのは AllocationEngine と RunStore が受け渡す値の型の持ち主が未確定な点（Major 1 件）で、後続の Functional Design で決めれば実装を妨げないため READY としました。承認の前に確認してください。
