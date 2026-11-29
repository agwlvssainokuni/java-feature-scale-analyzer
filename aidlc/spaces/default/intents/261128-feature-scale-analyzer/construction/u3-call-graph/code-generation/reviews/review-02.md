## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T01:25:05Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > resolveExpression の METHOD_REFERENCE 分岐（`facade.solve(MethodReferenceExpr)`）、CallSiteCollector.java（Kind.METHOD_REFERENCE） | コンストラクタ参照（`Type::new`）が一度も解決されない。使い捨てのプロジェクトで再現：`Supplier<A> s = A::new`、`Function<Integer,Pt> f = Pt::new`（ソースの record）、`ArrayList::new`（JDK）の 4 件がすべて `AMBIGUOUS` の未解決になり、`Type#<init>` への CallSite が作られない。規則 BR3.2 は「`Type::new` は `Type#<init>(...)` への呼び出し」と定めている。さらに候補が 1 つもないのに理由が `AMBIGUOUS`（`referenceReceiverKnown` が型名なら常に真）で、JDK の型でも同じなので、利用者への理由の表示も誤る。`Type::new` を含むテストとフィクスチャが 1 つもない（`grep "::new" src/test` が 0 件）。ソースのコンストラクタ（とその中の呼び出し、フィールド初期化）が未到達になり、行が UNREACHED 枠へ入る。 | `Type::new` を専用に扱う：受け取る関数型の引数の数が合うソースのコンストラクタ（書かれていなければ合成の `<init>`）を呼び出し先にし、決まらなければ `AMBIGUOUS`、JDK・依存 JAR の型なら外部の呼び出しに数える。`Type::new`（ソースの class・record・enum 以外・既定コンストラクタ・JDK の型）の単体テストと、end-to-end のフィクスチャを足す。 | Resolved (reviewer) |
| R-02 | Major | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > Builder.resolved（ソースの外へ解決したら `externalCalls++` で終える箇所）と sourceCallee | 呼び出し先が JDK のインターフェース・親クラスのメソッドに解決されると、ソース中の実装へ一切広げず「外部の呼び出し」で終わる。再現：`class Job implements Runnable {run()}`・`Runnable r = new Job(); r.run();` では `Job#run` が未到達。さらに受け手の宣言の型がソースの抽象クラスで（`abstract class Base implements Runnable`、`Base b = new Impl(); b.run();`）、メソッドを JDK のインターフェースからしか受け継がない場合も、`Impl#run` とその先の呼び出しがすべて未到達（UNREACHED）になる。enum の定数本体が JDK のインターフェースを実装する場合（`Op.ADD.applyAsInt(1,2)`）も同様。未解決にも記録されないので、利用者には欠落が見えない。FR3.4 の「インターフェースや親クラスのメソッドへの呼び出しは、ソース中にあるすべての実装メソッドへの到達」と BR4.1（宣言の型のメソッドと、ソース中の子の型で上書きしたすべて）に反する。code-summary の「BR1.2 のとおり」は誤りで、BR1.2 はソースの外の呼び出しを数えるだけと書き、実装への広がりを禁じていない。受け手がソースの型のときの扱いは BR1.2 と BR4.1 の間で決まっていない。 | JDK・依存 JAR 側のメソッドに解決されても、受け手の型（またはその宣言の型）がソースの型で、そのメソッドを上書きするソースの子の型があるなら、BR4.1 の広がりを適用する。JDK 側の型を受け手とする呼び出し（`Runnable r`）は、ソースの子の型が実際に存在する範囲で同様に広げるか、広げない方針を BR1.2 / BR4.1 に明記して未解決（または診断）として見えるようにする。いずれの場合も上の再現（`Runnable`・抽象クラス経由・enum 定数本体）をテストにする。 | Resolved (reviewer) |
| R-03 | Major | src/main/java/cherry/fsa/callgraph/FallbackResolver.java > resolve（名前と引数の数が合う候補が 1 つなら採用） | 型の解決の部品が失敗したときの自前の解決が、名前と引数の数だけで呼び出し先を決めている。BR6.1 は「名前と引数の数だけで推測して当てることはしない」、Q4 も同趣旨。再現：`class S extends ArrayList<String> { boolean add(int x) }`、`s.add(Lib.name())`（`Lib` は classpath にない）→ `S#add(int)` への CallSite が作られ、未解決にならない。実際に呼ばれるのは親の `add(String)` で、誤った辺が到達と按分を増やす。引数の型が 1 つも分からないのに、候補が 1 つなら通る。 | 候補が 1 つでも、引数の型を確かめられるもの（`argumentType` が分かるもの）は型が合うときだけ採用し、引数の型が分からない・親から受け継ぐ同名のメソッドがありうる（親がソースの外）ときは `AMBIGUOUS` か `RESOLVER_ERROR` の未解決にする。BR1.1 の「自前の解決」と BR6.1 のどちらを優先するかを rules.md に書き直す。再現のテストを足す。 | Resolved (reviewer) |
| R-04 | Minor | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > reasonOf と graph（JDK の呼び出しの未解決） | 型の解決の部品が JDK の連鎖でつまずくと、受け手の型が分かっているのに理由が `RECEIVER_UNKNOWN` になり、`CALL_UNRESOLVED` の警告になる。再現：`shapes.stream().map(Shape::area).collect(Collectors.toList())` → 「RECEIVER_UNKNOWN」（受け手は `Stream`）。警告の理由が実際の原因（部品の失敗）と合わず、利用者が直し方を判断できない。 | 受け手が JDK の型に解決できているときは理由を `RESOLVER_ERROR` か専用の理由にし、診断の重さも見直す。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR2.1（callSiteId は式の始まり）と code-summary.md「設計から外れた点」 | 実装は callSiteId の列を式の始まりではなくメソッド名の位置にしている（`CS 15:12` など）。理由（`a.b().c()` の ID の衝突）は正当だが、設計の規則 BR2.1 は書き換えられておらず、契約・規則と実装がずれたまま残る。後続の Unit・利用者が列を式の始まりと読む。 | rules.md の BR2.1 と、callsites の列の意味を使う文書（契約・出力の説明）を実装に合わせて書き直す。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR1.2 と SymbolSolverCallGraphBuilder.java の java.lang.Object の扱い | 受け手が Object の `equals`・`toString` などを外部の呼び出しとして数える方針は決定どおりに実装されている。しかし、ソースの型が `toString` を上書きし、受け手の宣言の型が Object のときは、ソースの実装は到達しない。利用者に見える形（未解決や診断）にはならない。 | 次の Unit か利用者向けの説明に「Object 型の受け手はソースの上書きへ広げない」と書き残す。今回はこのままで差し支えない。 | New |

> R-01 Reviewer note: `SymbolSolverCallGraphBuilder` にコンストラクタ参照の専用の処理（`Type::new`、約 419〜460 行）が入った。`SymbolSolverCallGraphBuilderTest`（238〜309 行）に A::new・record の Pt::new・`ArrayList::new`（JDK は外部の呼び出し）・`String[]::new`・`Missing::new`（NOT_IN_SOURCE）の例が追加され、`AMBIGUOUS C::new` も期待値に書かれている。

> R-02 Reviewer note: JDK のインターフェース・親クラス側のメソッドは、ソースの実装へ広げる。Runnable・抽象クラス経由・範囲つきの型変数のテスト（450〜554 行）がある。java.lang.Object が受け手の宣言の型のときだけ広げず外部の呼び出しにする（BR1.2 に明記され、ご本人の決定どおり。実装は 714 行付近）。

> R-03 Reviewer note: `FallbackResolver.resolve` は、候補が 1 つでも、すべての引数の型が分かって型が合うときだけ採用する。クラスのコメントにも BR6.1・Q4 が書かれている。

> R-04 Reviewer note: `knownReceiverReason` を追加した。受け手の型が分かるときは `RECEIVER_UNKNOWN` にせず、`RESOLVER_ERROR` または `NOT_IN_SOURCE` にする。`Shape::area` の連鎖のテストは `RESOLVER_ERROR` を期待している。

> R-05 Reviewer note: rules.md の BR2.1 を実装に合わせて書き直した。メソッドの呼び出しは名前の位置、それ以外は式の始まりと書かれている。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability | pass: true、gaps・orphans・invalid が空 | 追跡の抜けはない。 |
| ./gradlew check | BUILD SUCCESSFUL（test、jacocoTestCoverageVerification、spotlessCheck を含む） | カバレッジの下限と整形の検査も通っている。 |

### Summary

前回の Major 3 件と Minor 2 件は、コードとテスト（`Type::new`、JDK 側のメソッドからソースの実装への広がり、引数の型の確認、理由の見直し）と rules.md の書き直しで直っている。新たな Critical・Major はなく、Object の受け手についての Minor が 1 件残るだけなので READY とする。
