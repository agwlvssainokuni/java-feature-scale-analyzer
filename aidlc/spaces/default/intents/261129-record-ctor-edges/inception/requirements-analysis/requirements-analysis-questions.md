# Requirements Analysis の質問 — record のコンストラクタの辺の修正（bugfix）

元の依頼：このプロジェクト自身の計測（v0.1.1）で、compact constructor を持つ record への `new` が、呼び出しの辺にも未解決の呼び出しにもならず消えている。原因を直し、再発を防ぐテストを足し、サンプルを計測し直して v0.1.2 として出す。

原因（`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md` の「既知の不具合」）：JavaParser は compact constructor をコンストラクタとして扱わず、`new R(...)` を暗黙の正規のコンストラクタ（ソースの位置なし）に解決する。`SymbolSolverCallGraphBuilder` の `resolved()`（663〜699 行）はそれをソースのメソッドに結び付けられず、698 行で黙って「外部の呼び出し」に数えている。

決まっていること：版は `0.1.2`（ご本人）。直した後、サンプル（`samples/self-analysis/`）を計測し直す（絶対パスは `<repo>` に置き換える。前の作業と同じ）。

### Q1. どう直しますか？

A. `resolved()` で、ソースの record の暗黙の正規のコンストラクタへの解決を、その record の compact constructor（`<init>(部品の型)`）に結び付ける。あわせて、ソースの型のコンストラクタに結び付けられなかったときは、黙って外部の呼び出しにせず、診断つきの未解決の呼び出しにする（同じ種類の取りこぼしを今後も見えるようにする）
B. A の結び付けだけを行う（結び付けられなかったときは、いまと同じく外部の呼び出しに数える）
C. ソースの record のコンストラクタへの解決は、自前の解決（FallbackResolver）に任せる
X. Other (please specify)

AI の推奨：**A**。理由：結び付けで不具合そのものが直り、取りこぼしを未解決として見せることで、今回のように黙って消える形の不具合を次から見つけられる。C は引数の型が決まらないと AMBIGUOUS になりうる。

[Answer]: A

### Q2. 調べの途中で見つかった「入れ子の record の `this(...)` が、外側のクラスのコンストラクタに解決されるおそれ」（未確認）はどうしますか？

A. この作業で確かめるテストを足し、外側のクラスに解決されていたら一緒に直す
B. この作業では扱わない（別の作業にする）
X. Other (please specify)

AI の推奨：**A**。理由：同じ record のコンストラクタの辺の話で、確かめるテストは小さく済む。外れていれば何も直さなくてよい。

[Answer]: A
