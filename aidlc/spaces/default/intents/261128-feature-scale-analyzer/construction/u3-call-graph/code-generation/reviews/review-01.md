## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T00:57:22Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > resolveExpression の METHOD_REFERENCE 分岐（`facade.solve(MethodReferenceExpr)`）、CallSiteCollector.java（Kind.METHOD_REFERENCE） | コンストラクタ参照（`Type::new`）が一度も解決されない。使い捨てのプロジェクトで再現：`Supplier<A> s = A::new`、`Function<Integer,Pt> f = Pt::new`（ソースの record）、`ArrayList::new`（JDK）の 4 件がすべて `AMBIGUOUS` の未解決になり、`Type#<init>` への CallSite が作られない。規則 BR3.2 は「`Type::new` は `Type#<init>(...)` への呼び出し」と定めている。さらに候補が 1 つもないのに理由が `AMBIGUOUS`（`referenceReceiverKnown` が型名なら常に真）で、JDK の型でも同じなので、利用者への理由の表示も誤る。`Type::new` を含むテストとフィクスチャが 1 つもない（`grep "::new" src/test` が 0 件）。ソースのコンストラクタ（とその中の呼び出し、フィールド初期化）が未到達になり、行が UNREACHED 枠へ入る。 | `Type::new` を専用に扱う：受け取る関数型の引数の数が合うソースのコンストラクタ（書かれていなければ合成の `<init>`）を呼び出し先にし、決まらなければ `AMBIGUOUS`、JDK・依存 JAR の型なら外部の呼び出しに数える。`Type::new`（ソースの class・record・enum 以外・既定コンストラクタ・JDK の型）の単体テストと、end-to-end のフィクスチャを足す。 | New |
| R-02 | Major | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > Builder.resolved（ソースの外へ解決したら `externalCalls++` で終える箇所）と sourceCallee | 呼び出し先が JDK のインターフェース・親クラスのメソッドに解決されると、ソース中の実装へ一切広げず「外部の呼び出し」で終わる。再現：`class Job implements Runnable {run()}`・`Runnable r = new Job(); r.run();` では `Job#run` が未到達。さらに受け手の宣言の型がソースの抽象クラスで（`abstract class Base implements Runnable`、`Base b = new Impl(); b.run();`）、メソッドを JDK のインターフェースからしか受け継がない場合も、`Impl#run` とその先の呼び出しがすべて未到達（UNREACHED）になる。enum の定数本体が JDK のインターフェースを実装する場合（`Op.ADD.applyAsInt(1,2)`）も同様。未解決にも記録されないので、利用者には欠落が見えない。FR3.4 の「インターフェースや親クラスのメソッドへの呼び出しは、ソース中にあるすべての実装メソッドへの到達」と BR4.1（宣言の型のメソッドと、ソース中の子の型で上書きしたすべて）に反する。code-summary の「BR1.2 のとおり」は誤りで、BR1.2 はソースの外の呼び出しを数えるだけと書き、実装への広がりを禁じていない。受け手がソースの型のときの扱いは BR1.2 と BR4.1 の間で決まっていない。 | JDK・依存 JAR 側のメソッドに解決されても、受け手の型（またはその宣言の型）がソースの型で、そのメソッドを上書きするソースの子の型があるなら、BR4.1 の広がりを適用する。JDK 側の型を受け手とする呼び出し（`Runnable r`）は、ソースの子の型が実際に存在する範囲で同様に広げるか、広げない方針を BR1.2 / BR4.1 に明記して未解決（または診断）として見えるようにする。いずれの場合も上の再現（`Runnable`・抽象クラス経由・enum 定数本体）をテストにする。 | New |
| R-03 | Major | src/main/java/cherry/fsa/callgraph/FallbackResolver.java > resolve（名前と引数の数が合う候補が 1 つなら採用） | 型の解決の部品が失敗したときの自前の解決が、名前と引数の数だけで呼び出し先を決めている。BR6.1 は「名前と引数の数だけで推測して当てることはしない」、Q4 も同趣旨。再現：`class S extends ArrayList<String> { boolean add(int x) }`、`s.add(Lib.name())`（`Lib` は classpath にない）→ `S#add(int)` への CallSite が作られ、未解決にならない。実際に呼ばれるのは親の `add(String)` で、誤った辺が到達と按分を増やす。引数の型が 1 つも分からないのに、候補が 1 つなら通る。 | 候補が 1 つでも、引数の型を確かめられるもの（`argumentType` が分かるもの）は型が合うときだけ採用し、引数の型が分からない・親から受け継ぐ同名のメソッドがありうる（親がソースの外）ときは `AMBIGUOUS` か `RESOLVER_ERROR` の未解決にする。BR1.1 の「自前の解決」と BR6.1 のどちらを優先するかを rules.md に書き直す。再現のテストを足す。 | New |
| R-04 | Minor | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > reasonOf と graph（JDK の呼び出しの未解決） | 型の解決の部品が JDK の連鎖でつまずくと、受け手の型が分かっているのに理由が `RECEIVER_UNKNOWN` になり、`CALL_UNRESOLVED` の警告になる。再現：`shapes.stream().map(Shape::area).collect(Collectors.toList())` → 「RECEIVER_UNKNOWN」（受け手は `Stream`）。警告の理由が実際の原因（部品の失敗）と合わず、利用者が直し方を判断できない。 | 受け手が JDK の型に解決できているときは理由を `RESOLVER_ERROR` か専用の理由にし、診断の重さも見直す。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/functional-design/rules.md > BR2.1（callSiteId は式の始まり）と code-summary.md「設計から外れた点」 | 実装は callSiteId の列を式の始まりではなくメソッド名の位置にしている（`CS 15:12` など）。理由（`a.b().c()` の ID の衝突）は正当だが、設計の規則 BR2.1 は書き換えられておらず、契約・規則と実装がずれたまま残る。後続の Unit・利用者が列を式の始まりと読む。 | rules.md の BR2.1 と、callsites の列の意味を使う文書（契約・出力の説明）を実装に合わせて書き直す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage code-generation | pass: true、gaps・orphans・invalid_entries すべて空 | 要件との対応は成立している。 |
| ./gradlew check | BUILD SUCCESSFUL（Spotless、Error Prone、依存の確認、JaCoCo の検証を含む。すべて実行済みか UP-TO-DATE） | 品質の関門は通っている。ただし上の 3 件の Major はテストが取り上げていない形で、関門では見つからない。 |
| 使い捨ての再現（テストから CallGraphBuilder と ReachabilityAnalyzer を直接実行。作ったファイルは削除済み） | 初期化・ラムダ・無名クラス・内部クラス・ジェネリックの上書き・default メソッド・合成のコンストラクタ・`<clinit>` の辺・400 段の連鎖・4000 項の連結（再現を試みた形のうち動作したもの）は期待どおり。`Type::new`、JDK の親から受け継ぐメソッドの広がり、名前と引数の数での推測は上の 3 件のとおり失敗 | 実装の大部分は堅い。失敗は上の Major 3 件に集約される。 |

### Summary

型の解決・到達・最短経路・実行時の安全性（クラスを読み込まない、再帰を使わない、上限）の骨格は堅く、検証の道具も通っている。ただし `Type::new` が常に未解決になること、JDK のインターフェース・親から受け継ぐメソッドがソースの実装へ広がらず黙って未到達になること、名前と引数の数だけで呼び出し先を決める自前の解決が規則 BR6.1 に反することの 3 件の Major があり、NOT-READY とする。
