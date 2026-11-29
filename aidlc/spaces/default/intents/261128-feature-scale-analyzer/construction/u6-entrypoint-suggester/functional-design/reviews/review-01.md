## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T01:32:24Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/functional-design/rules.md > BR3.1（description のパス）と冒頭の「候補は u2 の StructureResult（MethodUnit のアノテーション・TypeUnit の型の情報）だけから拾い」 | BR3.1 は「型とメソッドのアノテーションの value / path が文字列のリテラルのとき」にパスをつなぐと定めているが、MethodUnit.annotations と TypeUnit.annotations は FQCN の文字列の並びだけで（src/main/java/cherry/fsa/structure/MethodUnit.java:46、TypeUnit.java:39）、属性の値を持たない。値を読むには ParsedSources（構文木）が要るが、規則の冒頭は「StructureResult の MethodUnit・TypeUnit だけ」と書いていて食い違う。また ParsedSources が持つのは構文木からシグネチャを引く向き（signatureOf）と型の宣言を引く向き（typeDeclaration）だけで、シグネチャからメソッドの宣言を引く手段がない。さらに合成アノテーション（@UseCaseMapping など）が付いたメソッドのパスをどこから読むか（合成の定義側の value か、使う側か）が決まっていない。 | BR3.1 に、パスの読み取りは ParsedSources の構文木（onParserThread の上）から行うと明記し、冒頭の記述と合わせる。メソッドの宣言の見つけ方（typeDeclaration の members をたどって signatureOf で照合する、など）、アノテーションの名前を FQCN に解決する方法（resolveTypeName）、合成アノテーションのときのパスの扱い（読まず種類の名前だけにする、など）を決めて書く。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/functional-design/rules.md > BR1.4 | 「その型が抽象でなく」と定めているが、TypeUnit には抽象かどうかの属性がない（TypeUnit.java の項目は fqcn・kind・annotations・supertypes・isInterface・isSpringComponent・enclosingType のみ）。抽象クラスが本体のある run を持つ場合の扱い（BR1.4 は run を宣言したクラス側で1回だけ候補にする）と、判定に使う情報の出どころが決まっていない。 | 抽象の判定を構文木の修飾子から行うのか、run が本体を持つことだけで足りるとするのかを決め、BR1.4 に書く。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/functional-design/rules.md > BR1.5 | 除外の条件に「合成のメソッド」とあるが、MethodUnit.Kind は METHOD・CONSTRUCTOR・COMPACT_CONSTRUCTOR・ANNOTATION_ELEMENT で「合成」を表すものがない。候補にしてよい宣言の種類（Kind が METHOD のものだけ、など）も書かれていない。 | 「合成のメソッド」の意味を、実在する属性（Kind が METHOD 以外、hasBody が false）に置き換えて書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/functional-design/rules.md > BR3.2 | 一時ファイルの名前の決め方（出力先と同じディレクトリでの衝突の避け方）と、失敗したときの一時ファイルの後始末が書かれていない。 | 一時ファイルの名前の付け方（例：出力名に乱数を付ける）と、失敗時に消すことを一文で足す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage functional-design | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 追跡の抜けはない |

### Summary

候補の拾い方・ID の付け方・出力の規則は、既存の u2（MethodUnit・TypeUnit・ParsedSources）と u4 の E2 の読み込み（featureId の形、features が 1 件以上、method の形）と矛盾せず、実装できる水準にある。残る主な懸念は、説明に書くパスを読む手段が「StructureResult だけ」という前提と食い違っていることで、Major 1 件（2 件以内）と Minor 3 件のため READY とする。
