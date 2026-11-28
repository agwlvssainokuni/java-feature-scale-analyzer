## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-11-28T12:07:09Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/requirements-analysis/requirements.md > FR4.6 と FR4.3 | FR4.6 は「丸める前の値で判定し、差は 0 でなければならない」とある。しかし按分（EQUAL_REACH の 1/3 など、CALL_COUNT の比）は小数になる。浮動小数点では差がぴったり 0 にならず、このままではテストが書けない。 | 数値表現を決める。たとえば行数を有理数や整数の重みで持つ。または許容誤差（例：1e-9）を明記する。そのうえで「差 0」の意味を言い換える。 | Resolved (reviewer) |
| R-02 | Major | requirements.md > FR4.3 と FR3.8 と FR3.2 | CALL_COUNT の重みは「到達範囲にある呼び出し箇所の数」。ところが `IMPLICIT_CLASS_FALLBACK` で紐づくメソッドには呼び出し元がなく、その機能での呼び出し回数は 0 になる。A-03 が補うのはエントリポイントだけ。重みが全機能で 0 のメソッドの按分先が決まっておらず、0 除算も起こりうる。 | 暗黙の紐づけメソッドの重み（例：1 回とみなす）と、重みの合計が 0 のときの扱いを定める。EQUAL_REACH で暗黙の紐づけを到達機能数に数えるかどうかも書く。AC を追加する。 | Resolved (reviewer) |
| R-03 | Major | requirements.md > FR2.3 と FR2.4 | メソッド宣言行、アノテーション行、閉じ括弧の行が、メソッド内かメソッド外かが定義されていない。FR2.4 はアノテーションより前のコメントと空行をメソッドに帰属させるが、アノテーション自体のコード行は記述がない。6区分の件数に直接効くため、実装者によって結果が変わる。 | メソッド内の範囲（アノテーションから閉じ括弧まで、など）を明記する。抽象メソッド、インターフェースの default メソッド、record、enum の扱いと、AC を加える。 | Resolved (reviewer) |
| R-04 | Major | requirements.md > FR1.3、FR1.5、FR1.6、FR2.5、FR2.6、FR3.4、FR3.6〜FR3.11、FR4.2〜FR4.5、FR4.7〜FR4.9、FR5.1〜FR5.6、FR7.1〜FR7.2 | 冒頭は「各要件に Given/When/Then の AC を書く」としている。実際に AC があるのは FR1.1、FR1.2、FR1.4、FR2.1〜FR2.4 など一部だけ。残りは合否の基準がなく、フェーズ規則（各要件に明確な合否基準）を満たさない。例として、暗黙の役割の判定（FR2.5）、解析不可ファイルの扱い（FR2.6）、実装が複数ある呼び出し（FR3.4）、メソッド外の行の按分（FR4.4）、終了コード 2（FR4.8）、csv の引用（FR5.4）が挙げられる。 | 欠けている要件に AC を追加する。少なくとも、ふるまいを分ける要件には Given/When/Then を付ける。 | Resolved (reviewer) |
| R-05 | Minor | requirements.md > FR1.2、FR1.3、FR2.5、FR3.8 | 定義ファイルのスキーマ（JSON / YAML / CSV の項目）、メソッドのシグネチャの表記（オーバーロード、ジェネリクス）が未定義。`ENTRY_POINT` と `INJECT_CONSTRUCTOR` など複数の役割に当てはまる場合の優先順位もない。 | 設計で決めるなら、その旨を仮定として書く。最低限、役割の優先順位とシグネチャの正規形を定める。 | Resolved (reviewer) |
| R-06 | Minor | requirements.md > NFR1、NFR2、第7節 | 性能と cloc 一致の基準になる公開 OSS が未選定で、検証できない状態のまま。Build and Test までに決めると書かれているので、承認は妨げない。 | 選定期限と、見つからないときの代替（規模の近い OSS の組み合わせ）を、Build and Test の前提として確認する。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/requirements-analysis/requirements.md > FR3.2 と FR3.4 | 呼び出し先が複数の実装に展開される場合（FR3.4）、CALL_COUNT の「呼び出し回数」を各実装に 1 ずつ数えるのか、実装の数で割るのかが書かれていない。CALL_COUNT の結果が実装の判断で変わる。 | 展開された呼び出し箇所を各実装に 1 回ずつ数えるのか、別の扱いにするのかを 1 文で定め、AC を 1 つ足す。Functional Design で決めるなら仮定に書く。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/requirements-analysis/requirements.md > FR4.3 | 到達の種別が DIRECT であれば呼び出し箇所が必ず 1 件以上あるため、「重みの合計が 0」の分岐は通常は起きない。この分岐は到達できないのに、仕様として残っている。 | 防御的な規定であることを一言添えるか、AC を「呼び出し回数 0 の DIRECT 到達が起きない」ことの確認に置き換える。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/requirements-analysis/requirements.md > FR7.2 | 終了コード 3（予期しない内部エラー）に AC がない。 | 内部エラーを起こしたときに終了コード 3 と原因が表示される AC を足す。 | New |

> R-01 Reviewer note: FR4.6 で按分値を有理数で保持し、整合の判定を正確な値で行い、丸めは出力時だけとした。AC（10 行を 3 機能で 3.33 表示、差 0.01 の注記）でテストを書ける。

> R-02 Reviewer note: FR4.3 で ENTRY_POINT と IMPLICIT_CLASS_FALLBACK の重みを「呼び出し回数 + 1」とし、重み合計 0 のときは均等に分けると定めた。FR4.2 は暗黙の紐づけを到達機能に数える。AC と A-03 もある。

> R-03 Reviewer note: FR2.3 でメソッドの範囲を、最初のアノテーション行から閉じ括弧の行まで（本体がなければ末尾の `;` の行まで）と定義した。abstract、default、record のコンパクトコンストラクタ、enum 定数の本体、入れ子の扱いも書かれ、AC（7 行の例など）もある。

> R-04 Reviewer note: 指摘された FR1.x から FR7.x のすべてに Given/When/Then の AC が付いた。FR3.9 から FR3.11、FR4.7、FR5.4 から FR5.6、FR7.2 も確認した。

> R-05 Reviewer note: 役割の優先順位は FR2.5、シグネチャの正規形は FR1.7、到達の種別の優先順位は FR3.9 で定めた。定義ファイルの詳しいスキーマは A-05 で Functional Design に回した。

> R-06 Reviewer note: 第 7 節で、公開 OSS の選定を Build and Test の開始までとし、見つからないときの代替も書いた。

### Summary

前回の指摘 6 件はすべて解消している。按分の数値表現、暗黙の紐づけの重み、メソッドの範囲、AC、役割の優先順位とシグネチャの正規形、OSS 選定の持ち越しが明記され、開発者が質問に戻らずに実装を始められ、QA がテストを書ける水準になっている。traceability.json の ids は requirements.md の FR と NFR に過不足なく一致している。新しい指摘は軽微なもの 3 件で、承認を妨げない。
