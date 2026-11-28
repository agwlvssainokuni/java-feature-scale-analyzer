## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T15:42:24Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR2.1, BR6.1, BR6.4; entities.md > MethodUnit.signature (unique: true) | MethodUnit.signature は一意（unique: true）とされているが、一意になる保証がない。(1) enum 定数の本体は無名クラスで、BR6.4 は無名クラスを TypeUnit にしない。そのため BR6.1 の declaringType に使う FQCN が定まらない。declaringType を外側の enum にすると、定数ごとの同名のオーバーライドや、enum 自身の同じシグネチャのメソッドと衝突する。(2) 同じ FQCN のクラスが複数のファイルやモジュールにあるとき（例：モジュールごとの同名クラス）も、シグネチャと TypeUnit.fqcn が重なる。この識別子は C1 の AllocationInput.methods、到達解析（u3）、中間データ（u5）の結合キーとして使われるため、重なると行が二重に数えられるか落ちる。 | enum 定数の本体のメソッドの declaringType と、重なったときの扱い（定数名を含む区別、または診断を残して先のものを採る、など）を規則として定める。同じ FQCN が複数ファイルに現れるときの扱いと診断も決め、フィクスチャに加える。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR2.3, BR3.1; entities.md > MethodUnit.startLine / endLine | BR2.3 は「後のメソッドの範囲は、その次の行から数える」とするが、後のメソッドの startLine / endLine をどう記録するかを書いていない。1行に2つの本体が収まる場合（フィクスチャ「1行に2つのメソッド」）、後のメソッドの範囲は空になり、startLine が endLine より大きくなる。u1 の規則には「endLine は startLine 以上」の制約があり、BR3.1 の「メソッドの範囲の最初の行」も定まらない。呼び出し箇所から囲むメソッドを行番号で探す u3 の処理や、後のメソッドの前にあるコメントの帰属も、この値に依存する。 | 重なったときの MethodUnit の startLine・endLine・inMethod（空の範囲を含む）を明記する。BR3.1 の「範囲の最初の行」の定義も、重なりの場合を含めて決める。フィクスチャに期待値（行数と帰属）を書く。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/functional-spec.md > 6章（フィクスチャ：CRLF・CR・BOM・Shift_JIS）、「team.md の Code Style のとおりライセンスヘッダーを付け、整形はしない」 | 改行コード・BOM・文字コードを検証する目的のフィクスチャが、team.md の Code Style（改行を LF に統一する `.gitattributes`、Spotless の licenseHeader、UTF-8 前提）に壊されうる。CRLF や CR のファイルは checkout や整形で LF に変わる。先頭に付くライセンスヘッダーは、BOM を先頭でなくす。Shift_JIS のファイルは UTF-8 で読み書きされて壊れる。そのため、3つの OS で NFR4 の境界を検証するテストが成立するか、設計から判断できない。 | フィクスチャのディレクトリを、改行の変換（`-text` など）と Spotless の整形・ヘッダー付与の対象から外すこと、BOM・Shift_JIS・CR のファイルはヘッダーを付けずに作ることを、設計に明記する。cloc の保存した結果の期待値も、その形のファイルに対して作ると書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR1.3、aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/requirements-analysis/requirements.md > FR2.1 | BR1.3（テキストブロック内の空行は BLANK。Q1 の回答 A）は、FR2.1 の本文と受け入れ基準（同じ行を CODE とする）と食い違う。仮定 A-01 に従った判断だが、BR1.3 の出典が FR2.1 のままで、要件側が直っていない。Code Generation が要件の受け入れ基準を読むと、CODE を期待するテストを書いてしまう。 | 要件の FR2.1 と A-01 を BLANK に更新する（または、更新が済むまで BR1.3 に「要件の受け入れ基準からの意図した変更」と明記し、期待値の正を rules.md にすると書く）。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR6.1, BR6.2 | 型の名前の解決が単純名だけを対象にしている。ソースに書かれた限定名（`Map.Entry`、`java.util.List` と書いた完全修飾名）、基本型、配列の要素の型、record のコンパクトコンストラクタの引数の型（成分から作る）の扱いがない。「決まらなければ書かれた名前のまま」だと、`Map.Entry` が正規形（`java.util.Map$Entry`）にならず、FR1.7 の指定と照合できない。 | BR6.2 に、限定名の先頭を解決して入れ子を `$` でつなぐ規則、完全修飾名と基本型をそのまま使う規則、コンパクトコンストラクタの引数の型の作り方を加える。フィクスチャ「総称型・可変長・入れ子の型の引数」に限定名を含める。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/functional-spec.md > WF1 手順1、rules.md > BR5.2 | ファイルの読み込みに失敗したときに、FileLineProfile と FileMeasurement を誰が作るかが決まっていない。C2 の `classify` はバイト列を受け取るため、読み込みは呼び出し側（Cli）の責務のはずである。StructureAnalyzer.analyze が受け取る `Map<relativePath, FileLineProfile>` に、読めなかったファイルのエントリがあるのか、ないのかも書かれていない。 | 読めなかったファイルの FileLineProfile（空の行の分類・totals 0・PARSE_FAILED の診断）を誰がどの形で作り、StructureAnalyzer がそれをどう UNPARSED にするかを、BR5.2 と WF1 に書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR6.3, BR4.3 | Spring の標準の印が6つに限られ、`@ControllerAdvice`・`@RestControllerAdvice`・`@SpringBootApplication` など、実際の Spring Boot のアプリでコンストラクタ注入を受けるクラスの印が入っていない。これらのクラスの引数つきコンストラクタは NORMAL になり、FR3.8 の暗黙の紐づけから漏れる。record のコンパクトコンストラクタについても、「引数を持つ」を成分の数で判定するのかが書かれていない。 | 標準の印の範囲を決める（上の3つを含めるか、含めない理由を書く）。コンパクトコンストラクタの引数の有無の判定を、record の成分の数と書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage functional-design | PASS（`{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}`） | 追跡表は上流の要件 ID と対応している。意味の整合（上の指摘）は、このツールでは検出されない。 |

### Summary

要件の骨格（行の分類、範囲、帰属、整合の式、u1 の型への互換のある追加）は、上流の契約と矛盾せず、u1 の規則の拡張として筋が通っている。ただし、シグネチャの一意性（enum 定数の本体・同じ FQCN）、重なったメソッドの範囲の記録、境界のフィクスチャを 3 つの OS で壊さない設計の 3 点（Major）は、開発者が推測なしに実装できる水準に達していない。
