## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-11-28T12:03:10Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/requirements-analysis/requirements.md > FR4.6 と FR4.3 | FR4.6 は「丸める前の値で判定し、差は 0 でなければならない」とある。しかし按分（EQUAL_REACH の 1/3 など、CALL_COUNT の比）は小数になる。浮動小数点では差がぴったり 0 にならず、このままではテストが書けない。 | 数値表現を決める。たとえば行数を有理数や整数の重みで持つ。または許容誤差（例：1e-9）を明記する。そのうえで「差 0」の意味を言い換える。 | New |
| R-02 | Major | requirements.md > FR4.3 と FR3.8 と FR3.2 | CALL_COUNT の重みは「到達範囲にある呼び出し箇所の数」。ところが `IMPLICIT_CLASS_FALLBACK` で紐づくメソッドには呼び出し元がなく、その機能での呼び出し回数は 0 になる。A-03 が補うのはエントリポイントだけ。重みが全機能で 0 のメソッドの按分先が決まっておらず、0 除算も起こりうる。 | 暗黙の紐づけメソッドの重み（例：1 回とみなす）と、重みの合計が 0 のときの扱いを定める。EQUAL_REACH で暗黙の紐づけを到達機能数に数えるかどうかも書く。AC を追加する。 | New |
| R-03 | Major | requirements.md > FR2.3 と FR2.4 | メソッド宣言行、アノテーション行、閉じ括弧の行が、メソッド内かメソッド外かが定義されていない。FR2.4 はアノテーションより前のコメントと空行をメソッドに帰属させるが、アノテーション自体のコード行は記述がない。6区分の件数に直接効くため、実装者によって結果が変わる。 | メソッド内の範囲（アノテーションから閉じ括弧まで、など）を明記する。抽象メソッド、インターフェースの default メソッド、record、enum の扱いと、AC を加える。 | New |
| R-04 | Major | requirements.md > FR1.3、FR1.5、FR1.6、FR2.5、FR2.6、FR3.4、FR3.6〜FR3.11、FR4.2〜FR4.5、FR4.7〜FR4.9、FR5.1〜FR5.6、FR7.1〜FR7.2 | 冒頭は「各要件に Given/When/Then の AC を書く」としている。実際に AC があるのは FR1.1、FR1.2、FR1.4、FR2.1〜FR2.4 など一部だけ。残りは合否の基準がなく、フェーズ規則（各要件に明確な合否基準）を満たさない。例として、暗黙の役割の判定（FR2.5）、解析不可ファイルの扱い（FR2.6）、実装が複数ある呼び出し（FR3.4）、メソッド外の行の按分（FR4.4）、終了コード 2（FR4.8）、csv の引用（FR5.4）が挙げられる。 | 欠けている要件に AC を追加する。少なくとも、ふるまいを分ける要件には Given/When/Then を付ける。 | New |
| R-05 | Minor | requirements.md > FR1.2、FR1.3、FR2.5、FR3.8 | 定義ファイルのスキーマ（JSON / YAML / CSV の項目）、メソッドのシグネチャの表記（オーバーロード、ジェネリクス）が未定義。`ENTRY_POINT` と `INJECT_CONSTRUCTOR` など複数の役割に当てはまる場合の優先順位もない。 | 設計で決めるなら、その旨を仮定として書く。最低限、役割の優先順位とシグネチャの正規形を定める。 | New |
| R-06 | Minor | requirements.md > NFR1、NFR2、第7節 | 性能と cloc 一致の基準になる公開 OSS が未選定で、検証できない状態のまま。Build and Test までに決めると書かれているので、承認は妨げない。 | 選定期限と、見つからないときの代替（規模の近い OSS の組み合わせ）を、Build and Test の前提として確認する。 | New |

### Summary

要件の範囲、仕様書との対応、`traceability.json` の ID は `requirements.md` と一致している（FR1〜FR7 の各項目と NFR1〜NFR10、漏れも余りもなし）。ただし、総量の整合判定（差 0 の扱い）、CALL_COUNT で重みが 0 になる場合、メソッド境界の定義、AC の欠落という4件の Major がある。このままでは実装者が推測する箇所が残るため NOT-READY とした。承認前に確認してほしい。
