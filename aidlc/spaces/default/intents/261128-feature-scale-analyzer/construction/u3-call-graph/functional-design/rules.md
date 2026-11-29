# Business Rules — u3-call-graph（到達解析②の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U3 の範囲：FR3.1〜FR3.11、NFR1 を設計の制約に）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR3・NFR1・NFR3）、`inception/domain-design/components.md`（CallGraphBuilder・ReachabilityAnalyzer、ADR-002）、`inception/contract-design/contract-summary.md`（C3、E5 の callsites / unresolved / reach）。回答は `functional-design-questions.md`（Q1〜Q4、すべて A）。エンティティは `entities.md`。

u1 の最小版（同じモジュールのソースだけ、受け手の型は this・フィールド・引数・ローカル変数から、ラムダなどは NOT_SUPPORTED_YET）を要件どおりに仕上げます。契約 C3 のインターフェース（`CallGraphBuilder.build(StructureResult, ClasspathSpec)`、`ReachabilityAnalyzer.analyze(CallGraph, StructureResult, List<FeatureDefinition>)`、`CallEdgeContributor.contribute(StructureResult, CallGraph)`）は変えません。

## Rules

```yaml
# source-of-truth: u3-call-graph の業務規則
rules:
  # BR1 型の解決（CallGraphBuilder。FR3.1・FR3.11、Q1）
  - id: BR1.1
    statement: 呼び出しの受け手と引数の型は、JavaParser の型の解決の部品で、ソース → JDK → 依存 JAR の順に解決する
    category: calculation
    applies_to: CallSite
    trigger: 呼び出しの式ごと
    logic: >
      ソースの型は、解析したすべてのモジュールのソース（u2 が構文解析したもの）から解決する（モジュールをまたぐ呼び出しを辿るため。FR3.1）。
      JDK の型は、実行中の JDK の標準のクラスから解決する。依存 JAR の型は、--classpath で指定した JAR があるときだけ解決に使う（FR3.11）。
      部品で解決できなかったときは、u1 の自前の解決（this・フィールド・引数・ローカル変数の宣言の型）を試し、それでも決まらなければ未解決（BR6）。
      自前の解決も、すべての引数の型が分かり、候補の引数の型と合うときだけ採用する（名前と引数の数だけでは採用しない。Q4・BR6.1。Code Generation のレビューの指摘）。
    violation: なし
    source: FR3.1、FR3.11、Q1
  - id: BR1.2
    statement: 解決した呼び出し先がソースのメソッドなら呼び出し箇所、ソースの外（JDK・依存 JAR）のメソッドなら外部の呼び出しとする
    category: calculation
    applies_to: CallSite、CallGraph.externalCallCount
    trigger: 呼び出し先が決まったとき
    logic: >
      ソースのメソッドは、u2 の MethodUnit のシグネチャ（または BR3.4 の合成のメソッド）に当てる。
      ソースの外に解決できたメソッド（例：String#length()、依存 JAR の型のメソッド）は、到達には使わず、外部の呼び出しの数（externalCallCount）にだけ数える。未解決にはしない（依存 JAR を指定すれば未解決が減る。FR3.11 の受け入れ基準）。
      ただし、ソースの外の上書きできるメソッド（例：Runnable#run）で、ソースの型がそれを実装・上書きしているときは、BR4.1 のとおりソースの実装へ広げて CallSite にする（ソースに実装がないときだけ外部の呼び出し）。
      受け手の宣言の型が java.lang.Object（範囲のない型変数を含む）のときは広げず、外部の呼び出しとして数える（equals・hashCode・toString などで到達が水増しされないように。Code Generation でご本人が決めた）。
      ただし BR6.2 のリフレクションなどは、ソースの外でも未解決にする。
    violation: なし
    source: FR3.6、FR3.11
  - id: BR1.3
    statement: 同じ FQCN の型がソースに複数あるときは、呼び出し元と同じモジュールのものを選び、なければ未解決（AMBIGUOUS）にする
    category: calculation
    applies_to: CallSite
    trigger: 解決した型の FQCN がソースで重なるとき（u2 のシグネチャの一意化で @<path>:<line> を付けた型）
    logic: 同じモジュールにも複数あれば未解決（AMBIGUOUS）
    violation: なし
    source: FR3.1

  # BR2 呼び出し箇所（FR3.2）
  - id: BR2.1
    statement: 呼び出し箇所は、ソース上の呼び出しの式ごとに、ファイル・行・列つきで記録する
    category: calculation
    applies_to: CallSite
    trigger: 呼び出し先が決まったとき
    logic: >
      呼び出しの式は、メソッドの呼び出し・new・super(...) / this(...)・メソッド参照。callSiteId は <relativePath>:<line>:<column>。
      列は、メソッドの呼び出しではメソッドの名前の位置、それ以外（new・super(...) / this(...)・メソッド参照）は式の始まり（`a.b().c()` の2つの呼び出しの ID が同じにならないように。Code Generation で決めた）。
      1つの式に呼び出し先が複数あるとき（BR4）や、1つの式を複数の呼び出し元が持つとき（BR3.3 の初期化）は、組ごとに1件の CallSite を作り、同じ callSiteId を持たせる。
      CallSite は (callSiteId, caller, callee) で一意、UnresolvedCall は (callSiteId, caller) で一意（契約 C3 の「一意」をこの形に改める）。
    violation: なし
    source: FR3.2
  - id: BR2.2
    statement: 機能ごとの呼び出し回数は、その機能が到達した呼び出し元の中にある、そのメソッドへの呼び出し箇所の数
    category: calculation
    applies_to: FeatureReach.callCount
    trigger: 到達の後
    logic: 呼び出し先が複数ある式は、それぞれの呼び出し先に1つずつ数える。合成のメソッド（BR3.4）の中の呼び出し箇所も、その合成のメソッドが到達していれば数える
    violation: なし
    source: FR3.2

  # BR3 ラムダ・無名クラス・メソッド参照・初期化・コンストラクタ（FR3.3、Q3）
  - id: BR3.1
    statement: ラムダ式・無名クラス・ローカルクラスの中の呼び出しは、それを囲むメソッドからの呼び出しとする
    category: calculation
    applies_to: CallSite.caller
    trigger: 呼び出しの式が、ラムダ・無名クラス・ローカルクラスの中にあるとき
    logic: >
      入れ子になっていても、いちばん外の囲むメソッド（u2 で行の持ち主になるメソッド）を呼び出し元にする。
      囲むものがメソッドでなく、フィールドの初期化か初期化ブロック（static を含む）のときは、BR3.3・BR3.4 の呼び出し元（各コンストラクタか <clinit>()）にする。
    violation: なし
    source: FR3.3
  - id: BR3.2
    statement: メソッド参照は、参照したメソッドへの呼び出しとする
    category: calculation
    applies_to: CallSite
    trigger: Type::m・obj::m・this::m・super::m・Type::new
    logic: >
      参照先は型の解決の部品で、受け取る関数型から1つに決める。決まらなければ未解決（AMBIGUOUS か RECEIVER_UNKNOWN）。名前だけで推測しない（Q4）。
      Type::new は Type#<init>(...) への呼び出し。参照先がインターフェースのメソッドなら BR4 で広げる。
    violation: なし
    source: FR3.3、Q4
  - id: BR3.3
    statement: インスタンスのフィールドの初期化と初期化ブロックの中の呼び出しは、そのクラスの各コンストラクタからの呼び出しとする
    category: calculation
    applies_to: CallSite.caller
    trigger: フィールドの初期化・初期化ブロックの中の呼び出し
    logic: >
      this(...) で別のコンストラクタへ渡すコンストラクタは除く（初期化は渡した先で動くため）。コンストラクタが書かれていなければ、合成の既定のコンストラクタ（BR3.4）からの呼び出しとする。
      1つの式から、コンストラクタの数だけ CallSite ができる（同じ callSiteId、呼び出し元が違う）。
    violation: なし
    source: FR3.3
  - id: BR3.4
    statement: ソースに書かれていない既定のコンストラクタと、static の初期化は、合成のメソッドとしてグラフに置く
    category: calculation
    applies_to: CallGraph
    trigger: 型ごと
    logic: >
      既定のコンストラクタ：コンストラクタが1つも書かれていないクラスに X#<init>() を置く（行は持たない。record の正準コンストラクタも同じ）。
      static の初期化：static のフィールドの初期化と static の初期化ブロックの中の呼び出しは、X#<clinit>() からの呼び出しとする。
      X#<clinit>() は、ある機能が X のメソッドかコンストラクタのどれか（合成を含む）に到達したとき、その機能で到達したものとする（クラスが読み込まれるため）。
      幅優先の中では「X のメンバーから X#<clinit>() への辺（長さ 1）がある」ものとして扱う（CallSite は作らない）。
      X#<clinit>() の距離は「到達した X のメンバー（合成を含む）の最小の距離 + 1」、直前のメソッドは「その最小の距離のメンバーのうちシグネチャの辞書順で最小のもの」。
      例：起点 E（距離 0）が X#m を呼ぶ → X#m は距離 1、X#<clinit>() は距離 2（直前は X#m）、<clinit> の中で呼ぶ Y#n は距離 3 で、経路は E → X#m → X#<clinit>() → Y#n。
      X の親のクラスがソースにあり <clinit>() を持つときは、X#<clinit>() から親の <clinit>() への辺もあるものとする（クラスの初期化は親から行われるため）。インターフェースの <clinit>() はこの辺に含めない。
      合成のメソッドは行を持たないので、FeatureReach と未到達の一覧には出さない（按分に関わらない）。最短経路の途中には出る。
    violation: なし
    source: FR3.3
  - id: BR3.5
    statement: new X(...) は X#<init>(...) への呼び出し、super(...)・this(...) は書かれた位置の呼び出し、書かれていない super() は親の <init>() への呼び出しとする
    category: calculation
    applies_to: CallSite
    trigger: コンストラクタの呼び出し
    logic: >
      書かれていない super() は、そのコンストラクタの宣言の位置（合成の既定のコンストラクタはクラスの宣言の位置）を呼び出し箇所とする。
      親がソースにない（Object・依存 JAR のクラスなど）ときは、記録しない（未解決にも外部の呼び出しにも数えない。Q3）。
      enum と record の暗黙の親（java.lang.Enum・java.lang.Record）も記録しない。
    violation: なし
    source: FR3.1、FR3.3、Q3

  # BR4 インターフェース・親クラス経由（FR3.4、Q2）
  - id: BR4.1
    statement: 上書きできるメソッドへの呼び出しは、受け手の宣言の型のメソッド（本体があるもの）と、ソースの中の子の型で上書きしたすべてのメソッドを呼び出し先とする
    category: calculation
    applies_to: CallSite
    trigger: インスタンスのメソッドの呼び出しで、受け手の型が決まったとき
    logic: >
      子の型は、ソースの中で直接・間接にその型を継承・実装する名前のある型（u2 の TypeUnit.supertypes を推移的にたどる）。
      呼び出し先は、宣言の型 D と D の各子の型 C について「C（または D）のインスタンスで実際に動くメソッド」を集めたもの：C 自身が上書きしていればそれ、していなければ C の親のクラスをたどって最初に見つかる本体のあるメソッド（親から受け継いだ実装がインターフェースのメソッドを満たす場合を含む）。重なりは1つにまとめる。
      上書きの判定：同じ名前・同じ引数の数で、各引数の型が「親の型のメソッドの引数の型に、子の型が親の型に渡した型引数を当てはめて、型引数を消したもの」と同じ（例：`Handler<Order>` を実装した `handle(Order)` は `Handler<T>#handle(T)` を上書きする）。型引数が分からない（raw の継承など）ときは、型変数の引数はどの型とも一致するものとして判定する。判定は型の解決の部品の結果を使い、使えないときにこの規則で行う。
      インターフェースの default メソッドは本体があるものとして含める。呼び出し先の数を dispatchTargetCount に記録する（全 CallSite で同じ値）。
      無名クラスとローカルクラスの実装は呼び出し先に入れない（そのメソッドの行と呼び出しは、囲むメソッドのものとして扱われているため。BR3.1、u2 の帰属の規則）。
      インターフェースでもクラスでも同じ規則（Q2）。
    violation: なし
    source: FR3.4、Q2
  - id: BR4.2
    statement: 呼び出し先を広げないもの
    category: calculation
    applies_to: CallSite
    trigger: 呼び出しの種類
    logic: static のメソッド、private のメソッド、final のメソッドと final のクラスのメソッド、コンストラクタ、super.m() の呼び出しは、決まった1つだけを呼び出し先とする
    violation: なし
    source: FR3.4
  - id: BR4.3
    statement: 広げた結果、本体のある呼び出し先が1つもないときは未解決（NO_IMPLEMENTATION）
    category: calculation
    applies_to: UnresolvedCall
    trigger: BR4.1 の結果が空
    logic: >
      例：インターフェースの実装がソースになく、依存 JAR にあるとき。
      ただし、ソースの中の実装がラムダ・無名クラス・ローカルクラスだけのとき（ソースの関数型インターフェースなど）は、未解決にしない（その本体の行と呼び出しは、作った場所の囲むメソッドからすでにたどられるため。BR3.1）。CallSite も作らない。
    violation: なし
    source: FR3.4、FR3.6

  # BR5 呼び出しを補う差し込み口（FR3.5）
  - id: BR5.1
    statement: CallEdgeContributor が返した呼び出し箇所を、グラフに足す
    category: calculation
    applies_to: CallGraph
    trigger: ソースから作ったグラフができた後
    logic: >
      差し込み口は `CallGraphBuilder.create(List<CallEdgeContributor>)`（C3 への互換のある追加。引数なしの `create()` は空の並びと同じ）。
      差し込んだ CallEdgeContributor を、登録した順に呼ぶ。返した CallSite のうち、呼び出し元と呼び出し先がソースのメソッド（合成を含む）で、(callSiteId, caller, callee) がまだないものだけを足す。
      それ以外は CONTRIBUTION_IGNORED の診断にして捨てる。初版の本番の構成では、CallEdgeContributor を1つも登録しない（差し込み口だけ）。
    violation: なし
    source: FR3.5

  # BR6 未解決（FR3.6、Q4）
  - id: BR6.1
    statement: 呼び出し先を特定できなかった呼び出しは捨てずに、呼び出し箇所と理由つきで未解決として記録する
    category: calculation
    applies_to: UnresolvedCall
    trigger: 型の解決が尽きたとき
    logic: >
      理由：RECEIVER_UNKNOWN（受け手の型が分からない）、NOT_IN_SOURCE（受け手や引数の型がソースにも JDK にも依存 JAR にもない。依存 JAR の指定がないときの外部ライブラリなど）、
      AMBIGUOUS（候補が複数）、NO_IMPLEMENTATION（BR4.3）、DYNAMIC（BR6.2）、RESOLVER_ERROR（型の解決の部品が例外を投げ、自前の解決でも決まらない）、NOT_SUPPORTED_YET（まだ扱わない書き方。u3 の後に残るものは 0 件を目指す）。
      型の解決の部品の例外（解決できない記号・扱わない書き方・そのほかの実行時の例外）は式ごとに捕まえ、自前の解決へ進む。部品の中の StackOverflowError は、その式を RESOLVER_ERROR にする（構文解析の専用スレッドの上で動くため。u2）。OutOfMemoryError などそのほかの Error は捕まえない（終了コード 3）。
      名前と引数の数だけで推測して当てることはしない（Q4）。expressionText は DisplayText で加工する（NFR10.7）。
    violation: なし
    source: FR3.6、Q4
  - id: BR6.2
    statement: リフレクションなどの動的な呼び出しは、ソースの外に解決できても未解決（DYNAMIC）にする
    category: calculation
    applies_to: UnresolvedCall
    trigger: 呼び出し先が決まった一覧のメソッドのとき
    logic: >
      java.lang.reflect.Method#invoke、java.lang.reflect.Constructor#newInstance、java.lang.Class#newInstance、java.lang.Class#forName、
      java.lang.invoke.MethodHandle#invoke・invokeExact・invokeWithArguments。この一覧はルールのバージョンとともに固定する
    violation: なし
    source: FR3.6

  # BR7 到達（ReachabilityAnalyzer。FR3.1・FR3.7〜FR3.9）
  - id: BR7.1
    statement: 機能ごとに、起点から呼び出し箇所を幅優先でたどり、1つのメソッドは1回だけ到達とする
    category: calculation
    applies_to: FeatureReach
    trigger: 機能ごと
    logic: >
      起点は、エントリポイント定義の MethodSelector に当てはまるソースのメソッド（引数を省いた指定は全オーバーロード）。見つからない起点は ENTRYPOINT_NOT_FOUND の警告（u1 のとおり）。
      たどったメソッドは再びたどらないので、再帰・循環でも終わる（FR3.1）。合成のメソッドもたどる。
    violation: なし
    source: FR3.1
  - id: BR7.2
    statement: 呼び出し元がない GETTER_SETTER と INJECT_CONSTRUCTOR は、同じクラスのほかのメソッドに到達した機能へ IMPLICIT_CLASS_FALLBACK で紐づける
    category: calculation
    applies_to: FeatureReach
    trigger: 機能ごとの幅優先の後
    logic: >
      「呼び出し元がない」は、グラフの中にそのメソッドを呼び出し先とする CallSite が、そのメソッド自身からのもの（自己再帰）を除いて1つもないこと（どの機能かによらない）。
      「同じクラス」は declaringType が同じ型（入れ子の型は別の型）。そのクラスのほかのメソッド（合成を除く）に ENTRY_POINT か DIRECT で到達した機能に紐づける。
      紐づけたメソッドの中の呼び出しも、その機能でたどる（たどった先は DIRECT）。新たに到達したクラスがあれば、紐づけをもう一度行い、増えなくなるまで繰り返す。
      手順は決まった順に行う：(1) 幅優先を最後まで行う → (2) 紐づけの候補をシグネチャの辞書順に並べ、各候補の距離を「同じクラスの到達したメソッドの最小の距離 + 1」、直前のメソッドを「その最小の距離のメソッドのうちシグネチャの辞書順で最小のもの」として一度に加える → (3) 加えたメソッドを起点の続きとして幅優先を続ける（すでに到達したメソッドの距離と直前のメソッドは変えない）→ 増えなくなるまで (2)(3) を繰り返す。
      どの機能もそのクラスに到達しなければ未到達（FR3.8 の2つめの受け入れ基準）。
    violation: なし
    source: FR3.8
  - id: BR7.3
    statement: 機能とメソッドの組ごとの到達の種別は1つで、ENTRY_POINT・DIRECT・IMPLICIT_CLASS_FALLBACK の順に先のもの
    category: calculation
    applies_to: FeatureReach.reachKind
    trigger: 到達の後
    logic: 起点は呼ばれていても ENTRY_POINT。幅優先でたどれたものは DIRECT。BR7.2 で紐づけただけのものが IMPLICIT_CLASS_FALLBACK
    violation: なし
    source: FR3.9
  - id: BR7.4
    statement: どの機能からも到達しないメソッドは未到達とする
    category: calculation
    applies_to: ReachResult.unreachedMethods
    trigger: 全機能の後
    logic: ソースのメソッド（MethodUnit。合成を除く）のうち、どの機能の FeatureReach にもないもの
    violation: なし
    source: FR3.7

  # BR8 最短経路（FR3.10、NFR3）
  - id: BR8.1
    statement: 機能ごとに、到達した各メソッドへ、起点からの最短経路を1本記録する。同じ長さなら、呼び出し元のシグネチャの辞書順で先の経路
    category: calculation
    applies_to: FeatureReach.shortestPath
    trigger: 到達の後
    logic: >
      幅優先の距離で、各メソッドの直前のメソッドを「距離が1つ少ない呼び出し元のうちシグネチャの辞書順で最小のもの」に決め、起点までたどって並べる（起点から順に、そのメソッドで終わる）。
      幅優先は、同じ距離のメソッドをシグネチャの辞書順に処理する（直前のメソッドが処理の順に左右されないように）。
      起点が複数あれば、すべて距離 0。起点そのものの経路は、そのメソッド1つ。
      <clinit>() の辺（BR3.4）と、IMPLICIT_CLASS_FALLBACK の紐づけ（BR7.2 の手順）で加えたメソッドも、それぞれの規則で決めた距離と直前のメソッドで同じようにたどる。
      したがって経路は「BR7.2 の手順で決まる距離」での最短で、どのメソッドにも1本だけ決まる。
    violation: なし
    source: FR3.10、NFR3

  # BR10 性能の設計上の制約（NFR1：約10万行を10分以内）
  - id: BR10.1
    statement: グラフは1回だけ作って全機能で使い回し、型の解決は式ごとに1回だけ行う
    category: constraint
    applies_to: CallGraphBuilder、ReachabilityAnalyzer
    trigger: 常に
    logic: >
      型の解決の部品は1つだけ作り、ソースの型・JDK・JAR の解決の結果をその中に貯めて使い回す（型の名前ごとの結果と、メソッドの宣言ごとの結果）。
      構文木は u2 が作った1つだけを使い、作り直さない。子の型の一覧と上書きの判定の結果は、型とメソッドの名前ごとに1回だけ求めて貯める。
      グラフは「呼び出し元 → CallSite の並び」と「呼び出し先 → CallSite の並び」の2つの対応表で持つ。機能ごとの幅優先は O(到達したメソッド + その辺) で、機能の数に比例する。
      計算の時間の目安：約10万行で、グラフ作り（型の解決を含む）を 6 分以内、到達を 1 分以内にする（残りは計測・按分・出力）。Build and Test の性能の確かめで測る。
    violation: なし（目安を超えたら NFR Design で方式を見直す）
    source: NFR1、unit-of-work.md U3 の実装上の注意

  # BR9 並びと再現性（NFR3）
  - id: BR9.1
    statement: 結果は決まった順に並べる
    category: constraint
    applies_to: CallGraph、ReachResult
    trigger: 結果を返すとき
    logic: >
      CallSite と UnresolvedCall は relativePath・line・column・callee のシグネチャの順。FeatureReach は featureId・signature の順。未到達はシグネチャの順。
      型の解決の部品の内部の順（HashMap など）に結果が左右されないようにする。
    violation: なし
    source: NFR3
```

## Assumptions

- BR1.2 で、ソースの外（JDK・依存 JAR）に解決できた呼び出しを「外部の呼び出し」として数だけ数え、未解決にしません。FR3.6 の「外部ライブラリの呼び出しは未解決」は、依存 JAR がなく型が分からない場合（NOT_IN_SOURCE）に当たると解釈しました。JDK の呼び出し（`String#length` など）で未解決があふれないようにし、FR3.11 の「依存 JAR を指定すれば未解決が減る」と両立させるためです。
- BR2.1 で、契約 C3 の CallSite の「callSiteId は一意」を「(callSiteId, caller, callee) で一意」に、UnresolvedCall を「(callSiteId, caller) で一意」に改めます（1つの式に呼び出し先や呼び出し元が複数あるため。FR3.3・FR3.4）。E5 の callsites.jsonl・unresolved.jsonl の行の形は変わりません。
- BR5.1 で、C3 に `CallGraphBuilder.create(List<CallEdgeContributor>)` を足します（互換のある追加）。
- BR3.4 の合成のメソッド（書かれていない既定のコンストラクタと `<clinit>`）は、行を持たないので按分には関わりません。
- 未解決の理由に RECEIVER_UNKNOWN・NO_IMPLEMENTATION・DYNAMIC・RESOLVER_ERROR を、診断に CONTRIBUTION_IGNORED を足します（C7 への互換のある追加）。CallGraph に externalCallCount、FeatureReach に shortestPath を足します（E5 の reach.jsonl の shortestPath に当たる）。
