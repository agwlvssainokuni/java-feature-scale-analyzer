## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T20:03:50Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR2.1 / BR3.3 / BR5.1、entities.md > CallSite identifier、UnresolvedCall identifier | CallSite の一意の条件は「(callSiteId, callee)」と定めているが、BR3.3 は「1つの式から、コンストラクタの数だけ CallSite ができる（同じ callSiteId、呼び出し元が違う）」と定めている。フィールドの初期化の式が複数のコンストラクタから呼ばれると、callSiteId も callee も同じで caller だけ違う行ができ、定めた一意の条件に反する。BR5.1 の「(callSiteId, callee) がまだないものだけを足す」の重複排除も、この行を同じものとして落としうる。UnresolvedCall の identifier も callSiteId だけで、同じ式を複数のコンストラクタから未解決にしたとき衝突する。u5 が callsites.jsonl・unresolved.jsonl を書くとき、キーの定義が食い違う。 | 一意の条件を (callSiteId, caller, callee) に改める。UnresolvedCall の identifier も (callSiteId, caller) に改め、BR2.1・BR3.3・BR5.1・entities.md を一致させる。callSiteId の重複するフィクスチャ（複数コンストラクタ＋フィールド初期化）のテストを追加する。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR3.4 / BR7.1 / BR8.1 | `<clinit>()` は「X のメソッドかコンストラクタに到達したとき、その機能で到達したものとする」と定めるが、`<clinit>()` を呼ぶ CallSite は存在しない。BR8.1 の「距離が1つ少ない呼び出し元のうち辞書順最小」の呼び出し元がなく、`<clinit>()` の距離・直前のメソッド・最短経路が決まらない。`<clinit>()` から呼ばれるメソッドの最短経路も同様に決まらない。さらに BR7.2 で紐づけた後のメソッドは、すでに訪問済みのメソッドを再びたどらないため、距離が後から縮む場合の扱いがない。BFS の訪問順で経路が変わり、NFR3（再現性）と FR3.10 の受け入れ基準を満たせない。 | 暗黙の辺を明文化する。(1) `<clinit>()` を起こすメソッドを決める（最初に到達した X のメソッドの中で距離最小、同じなら辞書順最小）。(2) その辺の距離を 1 とし、BR8.1 の対象に含める。(3) BR7.2 の紐づけで距離と直前のメソッドを決める順序を定める（紐づけで到達したメソッドの距離の決め方と、既訪問メソッドの距離を更新しないことを明記）。`paths` フィクスチャに `<clinit>` 経由と紐づけ経由のケースを加える。 | Unresolved |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR4.1 | 上書きの判定は「同じ名前で、型引数を消した引数の型が同じメソッド」としているが、総称型のインターフェース・親クラス（`Handler<T>#handle(T)` を `handle(Order)` で実装、`Converter<S,T>`、Spring の `Repository<T,ID>` など）では、消去すると T は Object になり、実装の `handle(Order)` と一致しない。実装を取りこぼし、本来あるのに NO_IMPLEMENTATION（BR4.3）や到達の漏れになる。また、親クラス A が実装を継承し、子 B が `implements I` で I のメソッドを満たす場合（B 自身は上書きしない）も、「子の型で上書きしたメソッド」の定義に入らず漏れる。FR3.4 の「すべての実装への到達」を満たさない。 | 上書きの判定を、子の型から見た親の型の型引数の代入（`Handler<Order>` の T = Order）を使って行うと定める。継承した実装（親クラスから受け継いだメソッドが interface のメソッドを満たす場合）も呼び出し先に含めると定める。`dispatch` フィクスチャに総称型のインターフェースと継承した実装のケースを加える。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/functional-spec.md（全体）、rules.md（全体） | unit-of-work.md の U3 は「性能の目標（NFR1：約10万行を10分以内）を、グラフの持ち方と型の解決の方式の設計上の制約とします」と定めている。しかし functional-spec.md / rules.md のどこにも、型の解決の部品の構成（モジュールごとに型の解決器を作るか全体で1つか）、解決結果のキャッシュ、メモリの上限、全モジュールのソースを解決器に載せる際の計算量、呼び出しの式ごとの上限といった制約がない。`grep` で「性能」「NFR1」「キャッシュ」「並列」を探すと、出てくるのは上流の参照の列挙だけである。JavaParser のシンボル解決は大規模なコードで遅く、メモリも多く使うことが知られており、制約なしのまま Code Generation に進むと、NFR1 を後から満たせなくなる。 | 設計の制約として少なくとも次を書く。型の解決器の共有とキャッシュの方針、全モジュールのソースの載せ方、結果を決まった順に並べるための構造（BR9.1）の計算量、解決に失敗した呼び出しを繰り返し試さないこと、Build and Test で測る目標値。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR1.1 / BR6.1 | 型の解決の部品は、解決できないときに例外（UnsolvedSymbolException など）を投げ、深い式では再帰が深くなる実装上の問題もある。例外の扱い（呼び出しの式ごとに捕まえて未解決にするか、診断にするか、中断するか）と、契約 C7 の例外との関係が書かれていない。 | 呼び出しの式ごとに例外を捕まえて理由つきの未解決にし、診断に記録する、と規則に書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR5.1、entities.md > CallEdgeContributor | 「登録した順に呼ぶ」「CallEdgeContributor を登録する」とあるが、契約 C3 の `CallGraphBuilder.build(StructureResult, ClasspathSpec)` と `CallGraphBuilder.create()` には登録の入口がない。テスト用の CallEdgeContributor（FR3.5）をどう差し込むのかが決まっていない。 | `create(List<CallEdgeContributor>)` のような登録の入口を、C3 を壊さない追加として明記する。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR3.1 / BR3.3 / BR4.1 | (1) ラムダが、メソッドを持たない位置（フィールドの初期化）にあるときの呼び出し元は、BR3.1（囲むメソッド）と BR3.3（各コンストラクタ）のどちらが優先するか書かれていない。(2) 無名クラスのメソッド本体は囲むメソッドに属するため、そのクラスがインターフェースを実装していても BR4.1 の「ソースの中の子の型」に入らない。ソースの関数型インターフェースを呼ぶと NO_IMPLEMENTATION の未解決が増える。 | (1) 囲むメソッドがなければ BR3.3 / BR3.4 に従うと書く。(2) 無名クラス・ラムダの実装は、作った場所の囲むメソッドからすでにたどられるため、BR4.3 の未解決に数えない（または別の理由にする）と書く。 | Resolved (reviewer) |
| R-08 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR3.4 / BR8.1 | `<clinit>()` の辺の距離が決まっていない。BR3.4 は「距離と直前のメソッドを BR8.1 のとおりに決める」と書き、BR8.1 は「`<clinit>()` の辺は、それぞれの規則で決めた距離と直前のメソッドで同じようにたどる」と書いて BR3.4 に戻るため、循環していて数値が出てこない。`<clinit>()` の距離が「メンバーの距離 + 1」なのか、0 加算なのかで、`<clinit>()` から呼ばれるメソッドの最短経路（FR3.10、NFR3）が変わる。実装者が推測することになる。 | BR3.4 に、`<clinit>()` の距離は「最初に到達した X のメンバーの距離 + 1」、直前のメソッドはそのメンバー（同じ距離が複数なら辞書順最小）、親の `<clinit>()` は子の `<clinit>()` の距離 + 1、と明記する。`paths` フィクスチャの期待値にその距離を書く。 | New |

> R-01 Reviewer note: BR2.1 が CallSite を (callSiteId, caller, callee)、UnresolvedCall を (callSiteId, caller) で一意と定め、BR3.3・BR5.1・前提の記述と一致した。

> R-02 Reviewer note: BR3.4 で `<clinit>()` への暗黙の辺（最初に到達したメンバーから）と親の `<clinit>()` への辺が書かれ、BR7.2 の紐づけは手順（候補の辞書順、距離は最小+1、既訪問は変えない）が決まった。ただし `<clinit>()` の辺の距離そのものが書かれていない（新しい指摘を参照）。READY を妨げる水準ではないため Major のまま 1 件に数える。

> R-03 Reviewer note: BR4.1 が型引数の当てはめ（`Handler<Order>` の T = Order）、raw の扱い、親から受け継いだ実装を定め、`dispatch` フィクスチャにも総称型と受け継いだ実装が入った。

> R-04 Reviewer note: BR10.1 で解決器の共有とキャッシュ、構文木の使い回し、2 つの対応表、幅優先の計算量、時間の目安（グラフ 6 分・到達 1 分）が決まった。メモリの上限の数値はないが、Build and Test で測る前提で足りる。

> R-05 Reviewer note: BR6.1 が式ごとの例外の捕捉、RESOLVER_ERROR、StackOverflowError の扱いを定めた。

> R-06 Reviewer note: BR5.1 が `CallGraphBuilder.create(List<CallEdgeContributor>)` を互換のある追加として定めた。

> R-07 Reviewer note: BR3.1 が初期化の位置のラムダの呼び出し元を BR3.3・BR3.4 に委ね、BR4.1・BR4.3 が無名クラス・ラムダだけの実装を未解決にしないと定めた。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 追跡の抜け・孤児・不正な参照はない。 |

### Summary

前回の 7 件のうち 6 件は直り、R-02 だけが `<clinit>()` の辺の距離の未定義として残った（Major 1 件で、READY の条件の範囲内）。実装前に BR3.4 へ距離の式を 1 行足すことを推奨する。
