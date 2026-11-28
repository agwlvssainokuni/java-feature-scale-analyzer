## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T15:46:43Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR2.1, BR6.1, BR6.4; entities.md > MethodUnit.signature (unique: true) | MethodUnit.signature は一意（unique: true）とされているが、一意になる保証がない。(1) enum 定数の本体は無名クラスで、BR6.4 は無名クラスを TypeUnit にしない。そのため BR6.1 の declaringType に使う FQCN が定まらない。declaringType を外側の enum にすると、定数ごとの同名のオーバーライドや、enum 自身の同じシグネチャのメソッドと衝突する。(2) 同じ FQCN のクラスが複数のファイルやモジュールにあるとき（例：モジュールごとの同名クラス）も、シグネチャと TypeUnit.fqcn が重なる。この識別子は C1 の AllocationInput.methods、到達解析（u3）、中間データ（u5）の結合キーとして使われるため、重なると行が二重に数えられるか落ちる。 | enum 定数の本体のメソッドの declaringType と、重なったときの扱い（定数名を含む区別、または診断を残して先のものを採る、など）を規則として定める。同じ FQCN が複数ファイルに現れるときの扱いと診断も決め、フィクスチャに加える。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR2.3, BR3.1; entities.md > MethodUnit.startLine / endLine | BR2.3 は「後のメソッドの範囲は、その次の行から数える」とするが、後のメソッドの startLine / endLine をどう記録するかを書いていない。1行に2つの本体が収まる場合（フィクスチャ「1行に2つのメソッド」）、後のメソッドの範囲は空になり、startLine が endLine より大きくなる。u1 の規則には「endLine は startLine 以上」の制約があり、BR3.1 の「メソッドの範囲の最初の行」も定まらない。呼び出し箇所から囲むメソッドを行番号で探す u3 の処理や、後のメソッドの前にあるコメントの帰属も、この値に依存する。 | 重なったときの MethodUnit の startLine・endLine・inMethod（空の範囲を含む）を明記する。BR3.1 の「範囲の最初の行」の定義も、重なりの場合を含めて決める。フィクスチャに期待値（行数と帰属）を書く。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/functional-spec.md > 6章（フィクスチャ：CRLF・CR・BOM・Shift_JIS）、「team.md の Code Style のとおりライセンスヘッダーを付け、整形はしない」 | 改行コード・BOM・文字コードを検証する目的のフィクスチャが、team.md の Code Style（改行を LF に統一する `.gitattributes`、Spotless の licenseHeader、UTF-8 前提）に壊されうる。CRLF や CR のファイルは checkout や整形で LF に変わる。先頭に付くライセンスヘッダーは、BOM を先頭でなくす。Shift_JIS のファイルは UTF-8 で読み書きされて壊れる。そのため、3つの OS で NFR4 の境界を検証するテストが成立するか、設計から判断できない。 | フィクスチャのディレクトリを、改行の変換（`-text` など）と Spotless の整形・ヘッダー付与の対象から外すこと、BOM・Shift_JIS・CR のファイルはヘッダーを付けずに作ることを、設計に明記する。cloc の保存した結果の期待値も、その形のファイルに対して作ると書く。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR1.3、aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/requirements-analysis/requirements.md > FR2.1 | BR1.3（テキストブロック内の空行は BLANK。Q1 の回答 A）は、FR2.1 の本文と受け入れ基準（同じ行を CODE とする）と食い違う。仮定 A-01 に従った判断だが、BR1.3 の出典が FR2.1 のままで、要件側が直っていない。Code Generation が要件の受け入れ基準を読むと、CODE を期待するテストを書いてしまう。 | 要件の FR2.1 と A-01 を BLANK に更新する（または、更新が済むまで BR1.3 に「要件の受け入れ基準からの意図した変更」と明記し、期待値の正を rules.md にすると書く）。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR6.1, BR6.2 | 型の名前の解決が単純名だけを対象にしている。ソースに書かれた限定名（`Map.Entry`、`java.util.List` と書いた完全修飾名）、基本型、配列の要素の型、record のコンパクトコンストラクタの引数の型（成分から作る）の扱いがない。「決まらなければ書かれた名前のまま」だと、`Map.Entry` が正規形（`java.util.Map$Entry`）にならず、FR1.7 の指定と照合できない。 | BR6.2 に、限定名の先頭を解決して入れ子を `$` でつなぐ規則、完全修飾名と基本型をそのまま使う規則、コンパクトコンストラクタの引数の型の作り方を加える。フィクスチャ「総称型・可変長・入れ子の型の引数」に限定名を含める。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/functional-spec.md > WF1 手順1、rules.md > BR5.2 | ファイルの読み込みに失敗したときに、FileLineProfile と FileMeasurement を誰が作るかが決まっていない。C2 の `classify` はバイト列を受け取るため、読み込みは呼び出し側（Cli）の責務のはずである。StructureAnalyzer.analyze が受け取る `Map<relativePath, FileLineProfile>` に、読めなかったファイルのエントリがあるのか、ないのかも書かれていない。 | 読めなかったファイルの FileLineProfile（空の行の分類・totals 0・PARSE_FAILED の診断）を誰がどの形で作り、StructureAnalyzer がそれをどう UNPARSED にするかを、BR5.2 と WF1 に書く。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR6.3, BR4.3 | Spring の標準の印が6つに限られ、`@ControllerAdvice`・`@RestControllerAdvice`・`@SpringBootApplication` など、実際の Spring Boot のアプリでコンストラクタ注入を受けるクラスの印が入っていない。これらのクラスの引数つきコンストラクタは NORMAL になり、FR3.8 の暗黙の紐づけから漏れる。record のコンパクトコンストラクタについても、「引数を持つ」を成分の数で判定するのかが書かれていない。 | 標準の印の範囲を決める（上の3つを含めるか、含めない理由を書く）。コンパクトコンストラクタの引数の有無の判定を、record の成分の数と書く。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR3.3 と BR2.3 | BR3.3 は「範囲の中の行は、分類にかかわらずそのメソッドの inMethod に数える」と書く。しかし BR2.3 では、1行に2つのメソッドがかかるとき、その行を数えるのは持ち主のメソッドだけである。BR3.3 を文字どおり読むと、重なった行が両方のメソッドに数えられ、BR2.5 の合計が崩れる。 | BR3.3 に「持ち主の行に限る（BR2.3）」と書き足し、BR2.3 と同じ意味にそろえる。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/functional-spec.md > 6章 冒頭 | LF・UTF-8 のフィクスチャにはライセンスヘッダーを付けるとある。build.gradle.kts の fixtureJava は、区切りを `package ` として `src/test/resources/fixtures/**/*.java` にヘッダーを付ける。`package ` の行がないフィクスチャ（package のない小さなもの、構文エラーのもの、先頭がコメントのものなど）は、この区切りが見つからず Spotless が失敗するおそれがある。ヘッダーの行は cloc の保存した結果にも含める必要があるが、それも書かれていない。 | 計測用のフィクスチャはすべて `package` 宣言を持つと決める。または計測用のフィクスチャを fixtureJava の対象から外す。cloc の保存した結果は、ヘッダーを含めた内容から作ると明記する。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/functional-design/rules.md > BR5.2 と entities.md の FileLineProfile | BR5.2 は、Cli が「理由つき」の行のない FileLineProfile を作ると書く。しかし FileLineProfile の持ち主は LineClassifier で、理由を入れる項目は diagnostics だけである。PARSE_FAILED の診断を Cli と StructureAnalyzer のどちらが残すか、parseFailureReason の「行・列と説明」を読み込みの失敗でどう埋めるかが決まっていない。 | 読み込みの失敗では、理由を diagnostics の1件（PARSE_FAILED）として Cli が FileLineProfile に入れる。StructureAnalyzer はそれを parseFailureReason に写す（行・列は不要）。この流れを BR5.2 に1文で書く。 | New |

> R-01 Reviewer note: BR6.5 が追加された。重なったシグネチャは、relativePath・startLine の順で最初のものを残し、後のものに `@<relativePath>:<startLine>` を付けて区別し、DUPLICATE_SIGNATURE を残す。enum 定数の本体の declaringType（BR6.1）と、同じ FQCN が複数ファイルにある場合のフィクスチャ（6章）もある。entities.md の unique の注記とも一致する。

> R-02 Reviewer note: BR2.3 が、構文上の範囲（startLine ≦ endLine）と行の持ち主（開始が最も前のメソッド）を分けて定義した。持ち主の行がないメソッドは inMethod が 0 になり、BR3.1 の「最初の行」は持ち主である最初の行になる。フィクスチャもある。BR3.3 の文言との小さなずれは新規の指摘に書く。

> R-03 Reviewer note: BR7.3 と6章で、CRLF・CR・混在・BOM・Shift_JIS はテスト内でバイト列として作り、一時ディレクトリに書き出す設計になった。`.gitattributes` は `* text=auto eol=lf`。build.gradle.kts の Spotless（java 用と fixtureJava 用）はどちらも改行を変えない。実際の設定と矛盾しない。LF・UTF-8 のフィクスチャにヘッダーを付ける点の補足は新規の指摘に書く。

> R-04 Reviewer note: BR1.3 に、FR2.1 本文・受け入れ基準との食い違いを認めること、仮定 A-01 による意図した変更であること、テストでは BLANK を期待値とすることが明記された。

> R-05 Reviewer note: BR6.2 に、基本型とその配列、完全修飾名、限定名（Map.Entry を java.util.Map$Entry）の扱いが入った。BR6.1 にコンパクトコンストラクタの引数の型（record の成分の型）も入った。

> R-06 Reviewer note: BR5.2 と WF1 の手順1で、Cli が行のない FileLineProfile（totals 0）を作り、StructureAnalyzer が totals 0 の UNPARSED にすることが決まった。診断の持ち主の細部は新規の指摘に書く。

> R-07 Reviewer note: BR6.3 の標準の印に ControllerAdvice・RestControllerAdvice・SpringBootApplication が入った。BR4.3 に、コンパクトコンストラクタは record の成分が1つ以上なら「引数を持つ」と書かれた。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability（functional-design） | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 追跡の抜け・孤立・無効な参照はない。 |

### Summary

前回の指摘 R-01〜R-07 はすべて解消された。シグネチャの一意性、重なったメソッドの範囲、改行・BOM・文字コードのフィクスチャの扱いは、`.gitattributes` と build.gradle.kts の実際の設定とも矛盾しない。残るのは BR3.3 の文言、フィクスチャのヘッダーの区切り、読み込み失敗時の診断の持ち主という Minor 3件で、実装を妨げない。
