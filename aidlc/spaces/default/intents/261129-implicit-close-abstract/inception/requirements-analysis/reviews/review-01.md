## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-11-29
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/requirements-analysis/requirements.md > NFR1 (4)(5) | R-01: 基準の 216.20 行と「0.1.3 で到達していたメソッド」は 0.1.3 のソースの木の値です。0.1.4 のソースは ①② の実装・テスト・誤記の修正で変わるため、メソッド名の変更や削除があると (5) は成り立たず、(4) の「63 行減る」はソースの差分が混ざった比べになります。63 行は scan の ① の 25 行と ② の 38 行の合計です。 | 同じ 0.1.4 のソースの木を 0.1.3 の JAR と 0.1.4 の JAR で計測して比べる、と書く。または (5) を「0.1.4 にも存在する 0.1.3 の到達メソッドはすべて到達」に直す。(4) の「行」が UNREACHED の code の合計（小数あり）であることを明記する。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/requirements-analysis/requirements.md > FR5.2 と FR4.1 | R-02: FR5.2 の見出しは E4 を挙げていますが、本文は ①② の書き換えだけです。E4（`specification*.md:360` の「拡張子は .yaml・.yml を想定」）は ①② と関係ありません。FR4.1 はソースの文だけが対象です。Q3 の A で決めた「仕様書をそろえる」作業を実施・検証する要件がありません。 | E4 を独立した項目として FR5.1 か FR5.2 に足す。日英の該当行を `.yaml`・`.yml`・`.json` に直し、エラーの文・`--config` の説明と文言が一致することを grep で確かめる合否を付ける。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/requirements-analysis/requirements.md > FR2.2 と FR2.3 | R-03: 同じ呼び出し箇所が `callsites.jsonl` と `unresolved.jsonl` の両方に出る状態は新しく、影響の確認がありません。`report` の読み直し、要約と `--verbose` の件数の二重計上、仕様 7.4 の「同じ callSiteId の行が N 行、どれも N」の不変条件、宣言だけのときの `dispatchTargetCount` が 1 になる意味が、要件にもテストにも入っていません。 | FR3.4 に、実装がない呼び出しで analyze から report までを通し、要約の件数と reconciliation が変わらないことを確かめるテストを足す。仕様 7.4・7.8 に併存と `dispatchTargetCount` の意味を明記する合否を FR5.2 に足す。 | New |
| R-04 | Major | aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/requirements-analysis/requirements.md > NFR1 と FR7 | R-04: ② で抽象メソッドの宣言が DIRECT で到達になり、宣言の行が機能へ按分されます。「各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量」が 0.1.4 のサンプルで成り立つことが、NFR1 にも FR7 にも合否としてありません。 | NFR1 に、0.1.4 の自己計測で reconciliation の差が 0（許容誤差を明記）を足す。①②を含む小さなフィクスチャで EQUAL_REACH と CALL_COUNT の総量が一致するテストを FR3 に足し、team.md の方針どおり先に書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/requirements-analysis/requirements.md > FR1.2、FR2.1、FR3.1、FR3.3 | R-05: 端のケースが、要件にも前提にも範囲の外にも書かれていません。①は、型変数の資源、ソースのインタフェースの抽象 `close()`（FR1 と FR2 の組み合わせ）、`final` や注釈つき資源の位置（FR1.1 は「資源の式の始まり」、scan は「型の位置」）。②は、親のインタフェースの宣言（足すのが静的に解決された宣言か親の宣言か）、抽象メソッドを持つ enum、Object のメソッドを再宣言したインタフェース。 | 各ケースを要件・前提（理由つき）・範囲の外のどれかに振り分ける。少なくとも親のインタフェースの宣言とソースの抽象 `close()` は FR3 のテストに入れる。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/requirements-analysis/requirements.md > FR4.2 と FR4.4 | R-06: E7〜E17 が「対象の例」としか書かれず、対応が検証できません。FR4.4 の grep の式もありません。scan が除いた「u1 の〜を置き換える」や `DiagnosticKind` の「(u4)」「(u5)」は grep に当たるため、残すか直すかが未決です。 | E7〜E17 のファイルと行を表に並べるか、scan の表を参照すると明記する。FR4.4 の grep の正規表現を書き、当たった経緯の記述の扱いを一括で決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/requirements-analysis/requirements.md > NFR1 (2)(3)、NFR4、FR7 | R-07: (2) の「29 メソッド」が scan にしかなく、(3) の「確かめる」は合否が定まりません。NFR4 に計測の環境・回数・基準を取った機械がなく、FR7 にサンプルの README の数字と出力の照合の合否がありません。 | 29 メソッドは scan の節の名前で参照を固定するか付録にする。(3) は「`reach.jsonl` に含まれず、`callsites.jsonl` に呼び出し先として現れない」と書く。NFR4 に計測の手順を足す。FR7 に README の数字と出力の集計の照合を足す。 | New |

### Summary

Q1〜Q3 と scan の内容は要件に反映され、FR2.2 と FR2.3 の間に矛盾はなく、E18 を除く誤記もほぼ網羅されています。ただし、E4 の割り当て漏れ、NFR1 の基準のずれ、辺と未解決の併存の影響、総量の整合が合否にない点の 4 つの Major が、着手前に直すべき点です。
