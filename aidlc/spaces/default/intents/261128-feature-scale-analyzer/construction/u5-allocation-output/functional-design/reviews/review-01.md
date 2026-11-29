## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T02:17:09Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/functional-design/entities.md > AllocationShare の shareKind（required: true、「枠への行は … DIRECT とする」） | 枠（PLATFORM・UNREACHED など）への行にも shareKind=DIRECT を必須とするが、u1 の `AllocationShare` のコンストラクタは `target.isFeature() != (shareKind != null)` のとき `IllegalArgumentException` を投げる（枠の行は shareKind が null でなければならない）。既存の `DefaultAllocationEngine`（139 行目）も枠の行に null を渡している。entities.md の冒頭は「項目を消したり意味を変えたりはしません」とするが、この変更は互換のない意味の変更で、設計どおりに実装すると既存の不変条件と衝突する。E6 の shares 列でも bucket 行の shareKind の扱いが決まっていない。 | 枠の行の shareKind を「空（null）」に戻して不変条件を保つか、不変条件の変更を entities.md に明記して E6 の shares 列の値（枠の行で空か DIRECT か）と csv/jsonl での表し方を決める。いずれにせよ BR5.1 の内訳が機能の行だけで数えられることを書く。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/functional-design/rules.md > BR6.1（写す対象）と BR7.2 | report が新しい実行に写す一覧が「files・methods・callsites・unresolved・reach・types・features・diagnostics」で、`platform-rules.jsonl` と `run.json`（entrypointDefinitionDigest・settings）が入っていない。E5 は、report で `--platform` を渡さないとき platform-rules.jsonl を使うと定めるので、report の結果にそれがないと「report を重ねられる」という BR6.1 自身の目的が成り立たない（2回目の report で基盤コード定義が失われ、digest も比べられない）。 | 新しい実行に書く platform-rules.jsonl（使った基盤コード定義）と run.json（元の digest の引き継ぎ・sourceRunId・settings）を BR6.1 に明記する。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/functional-design/rules.md > BR6.1（diagnostics を写す）、BR7.2、WF1 手順 2〜3・WF2 手順 3 | (1) 元の実行の diagnostics.jsonl には、C5 の `writeDiagnostics` で追記した按分の段階の診断（EQUAL_SPLIT_FALLBACK など）が入っている。report で按分の方式や基盤を変えても、これを丸ごと写すと古い按分の診断が新しい結果と混ざり、md の diagnosticsSummary と equalSplitFallbacks の件数が食い違う。写すのは構造・到達の段階の診断だけにし、按分の診断は作り直すべきだが、どちらとも書かれていない。(2) 写したレコードの runId・rulesetVersion を新しい値に書き換えるか、元のままかが未定。BR7.2 と FR5.3 は「すべてのレコードに runId と rulesetVersion」を求め、E6 の出力は新しい runId を持つため、元のままだと新しい実行のディレクトリ内で runId が混在する。 | 写すときに診断を段階で分け、按分の段階の診断は新しい按分の結果で作り直すと決める。写すレコードの runId・rulesetVersion は新しい値に書き換える（または元の実行を保持する別の項目を設ける）と BR6.1 / BR7.2 に書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/functional-design/rules.md > BR6.2 | digest の「正規化した内容（featureId・description・entrypoints の正規形）の SHA-256」は、バイト列の作り方（JSON の正規形か、区切り文字か、文字コードか）が決まっていない。analyze 側（BR7.2）と report 側で同じ関数を使えば一致はするが、E5 を読む外部の検証者や将来の版が再現できず、2つの実装の食い違いが「定義が違う」という誤判定になり得る。 | 正規化のバイト列（例：キーを辞書順に並べた UTF-8 の JSON、LF、空白なし）を1か所に決めて書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/functional-design/rules.md > BR1.2 と BR1.1 | BR1.1 は u4 の規則（定義の順で最初の規則だけ）に従うとする一方、BR1.2 はファイル単位の規則を順序によらず先に見る。メソッドの規則が先、FILE の規則が後に書かれたファイルで、メソッドの matchedRuleId がどちらになるかが分かれ、platformByRule（md の規則ごとの行数）が u4 の当てはめ結果と食い違い得る。 | 規則の優先順位（ファイル単位が先）を BR1.1 の「最初の規則」の定義に合わせて書き直し、matchedRuleId の決め方を1つにする。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/functional-design/rules.md > BR4.2（displayRoundingNotes の文言）と BR10.1 | displayRoundingNotes は `reconciliation.json` の文字列のリストだが、日本語の文言を示すだけで、`--lang en` のときの言語が決まっていない（BR10.1 の鍵にも入っていない）。FR5.5 の「数値は言語によらず同じ」と合わせ、機械で読む json に言語依存の文が入る。 | 注記を Messages の鍵で言語に従わせるか、json では構造化した値（行の種類・表示上の合計・総量・差）で持ち、文は md だけに出すと決める。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage functional-design | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | FR・規則の対応づけに欠けや不正はない。上の指摘は対応表の外にある、規則と既存の実装・契約の整合の問題 |

### Summary

按分の方式・分数での整合・md の6節・csv の守りなどの業務規則は要件と契約によく沿っているが、Major が3件ある。枠の行の shareKind が u1 の既存の不変条件と衝突すること、report が写す中間データに platform-rules.jsonl と run.json がなく重ねられないこと、写した診断と runId の扱いが決まっていないことで、このままでは実装者が推測せずに作れない。
