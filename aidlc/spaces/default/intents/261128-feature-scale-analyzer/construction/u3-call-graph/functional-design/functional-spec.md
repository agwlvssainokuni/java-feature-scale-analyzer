# Functional Specification — u3-call-graph（到達解析②の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U3 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR3.1〜FR3.11・NFR1・NFR3）、`inception/domain-design/components.md`（CallGraphBuilder・ReachabilityAnalyzer、ADR-002）、`inception/contract-design/contract-summary.md`（C3・E5）。回答は `functional-design-questions.md`（Q1〜Q4）。規則は `rules.md`、エンティティは `entities.md`。

## 1. この Unit で仕上げるもの

| 部品 | u1 の最小版 | u3 で仕上げる |
|---|---|---|
| CallGraphBuilder | 同じモジュールのソースだけ、受け手は this・フィールド・引数・ローカル変数から。ラムダ・メソッド参照・インターフェース経由は NOT_SUPPORTED_YET | 型の解決の部品（BR1）、モジュールをまたぐ解決、ラムダ・無名・メソッド参照・初期化・暗黙の super()（BR3）、上書きへの広げ（BR4）、差し込み口（BR5）、未解決の理由（BR6） |
| ReachabilityAnalyzer | 幅優先、ENTRY_POINT と DIRECT、呼び出し回数 | 暗黙の紐づけ（BR7.2）、合成のメソッド、最短経路（BR8） |

## 2. ワークフロー

### WF1 グラフを作る（CallGraphBuilder）

1. 型の解決の部品を用意する：すべてのモジュールのソースの型、実行中の JDK の型、`--classpath` の JAR の型（BR1.1）。
2. 型ごとに、子の型の一覧（ソースの中で継承・実装する型を推移的に）と、合成のメソッド（BR3.4）を用意する。
3. ファイルごとに、構文木の各呼び出しの式について：呼び出し元を決める（BR3.1・BR3.3・BR3.4）→ 呼び出し先を解決する（BR1）→ 上書きへ広げる（BR4）→ CallSite か外部の呼び出しか未解決にする（BR1.2・BR6）。暗黙の super() を足す（BR3.5）。
4. 差し込んだ CallEdgeContributor の結果を足す（BR5.1）。
5. 決まった順に並べて返す（BR9.1）。

### WF2 到達をたどる（ReachabilityAnalyzer）

1. 機能ごとに、起点を決める（BR7.1）。
2. 幅優先でたどり、各メソッドの距離と直前のメソッドを記録する（同じ距離はシグネチャの辞書順に処理。BR7.1・BR8.1）。クラスのメンバーに初めて到達したら、そのメンバーから `<clinit>()` への辺があるものとしてたどる（BR3.4）。
3. 暗黙の紐づけの候補を辞書順に加え（距離は同じクラスの最小の距離 + 1）、加えたものから幅優先を続ける。増えなくなるまで繰り返す（BR7.2）。
4. 到達の種別・呼び出し回数・最短経路を決める（BR7.3・BR2.2・BR8.1）。
5. 全機能の後で、未到達を決める（BR7.4）。

## 3. 状態の移り変わり

### ST1 1つの呼び出しの式の扱い（BR1・BR4・BR6）

```mermaid
stateDiagram-v2
    [*] --> Resolve
    Resolve --> Dynamic: 一覧のリフレクションの API
    Resolve --> External: ソースの外のメソッド
    Resolve --> Source: ソースのメソッド
    Resolve --> Fallback: 部品で解決できない
    Fallback --> Source: 自前の解決で決まった
    Fallback --> Unresolved: 決まらない（RECEIVER_UNKNOWN・NOT_IN_SOURCE・AMBIGUOUS）
    Source --> Dispatch: 上書きできるメソッド
    Source --> Recorded: 広げないメソッド（BR4.2）
    Dispatch --> Recorded: 呼び出し先が1つ以上
    Dispatch --> Unresolved: 本体のある呼び出し先がない（NO_IMPLEMENTATION）
    Dynamic --> Unresolved
    External --> Counted: externalCallCount に数える
    Recorded --> [*]
    Unresolved --> [*]
    Counted --> [*]
```

テキストでの説明：呼び出しの式は、まず型の解決の部品で呼び出し先を決めます。リフレクションの API なら未解決（DYNAMIC）、ソースの外のメソッドなら外部の呼び出しとして数えるだけです。ソースのメソッドなら、上書きできるものは子の型の上書きへ広げて CallSite にします。部品で決まらなければ u1 の自前の解決を試し、それでも決まらなければ理由つきの未解決にします。

## 4. エンティティの関係（entities.md からの写し）

```mermaid
erDiagram
    MethodUnit ||--o{ CallSite : "caller / callee"
    CallGraph ||--o{ CallSite : "callSites"
    CallGraph ||--o{ UnresolvedCall : "unresolved"
    FeatureDefinition ||--o{ FeatureReach : "featureId"
    MethodUnit ||--o{ FeatureReach : "signature"
```

テキストでの説明：呼び出し箇所はソースのメソッドどうしを結び、グラフが呼び出し箇所と未解決を持ちます。到達は、機能とソースのメソッドの組です。

## 5. 規則の要約（rules.md からの写し）

| 群 | 内容 |
|---|---|
| BR1 | 型の解決はソース → JDK → 依存 JAR、だめなら u1 の解決。ソースの外は外部の呼び出しとして数える。同じ FQCN は同じモジュールを選ぶ |
| BR2 | 呼び出し箇所は式ごと、呼び出し先が複数なら同じ ID で複数件。呼び出し回数は到達した呼び出し元の中の箇所の数 |
| BR3 | ラムダ・無名・ローカルは囲むメソッド、メソッド参照は参照先、初期化は各コンストラクタ、合成の <init>()・<clinit>()、暗黙の super() |
| BR4 | 宣言の型＋子の型の上書きすべて（広げないものもある）、なければ NO_IMPLEMENTATION |
| BR5 | 差し込み口の結果を足す（初版は登録なし） |
| BR6 | 推測しない。理由つきの未解決、リフレクションは DYNAMIC |
| BR7 | 幅優先、暗黙の紐づけは増えなくなるまで、種別の優先、未到達 |
| BR8 | 最短経路は距離と呼び出し元の辞書順で1本 |
| BR9 | 決まった並び |
| BR10 | グラフは1回作って使い回し、型の解決は式ごとに1回、結果を貯める。約10万行でグラフ 6 分・到達 1 分を目安 |

## 6. テストのフィクスチャ

| フィクスチャ | 中身 | 確かめること |
|---|---|---|
| `multi-module` | モジュール A の Controller がモジュール B の Service を呼ぶ | B の Service のメソッドが到達する（FR3.1） |
| `cycle` | 互いに呼び合う2つのメソッド | 解析が終わり、どちらも1回ずつ（FR3.1） |
| `call-sites` | X の中で y() を2か所から呼ぶ | 2件・行つき・呼び出し回数 2（FR3.2） |
| `lambda-ref-init` | `list.forEach(x -> service.handle(x))`、`this::process`、フィールドの初期化、初期化ブロック、static の初期化、無名クラス | 囲むメソッド・各コンストラクタ・`<clinit>` からの呼び出し（FR3.3） |
| `dispatch` | `PaymentService` に実装2つ、具象クラスの継承と上書き、default メソッド、final・static・private、総称型の `Handler<T>` を `handle(Order)` で実装、親のクラスから受け継いだ実装でインターフェースを満たすクラス | 2つの実装に到達し dispatchTargetCount 2、広げないもの、総称型と受け継いだ実装を取りこぼさない（FR3.4） |
| `constructors` | new、super(...)、this(...)、書かれていない super()、既定のコンストラクタ、親が Object | 親の <init>() への呼び出し、Object への呼び出しは記録しない（Q3） |
| `unresolved` | リフレクション、外部ライブラリの型の呼び出し、型の分からない受け手 | DYNAMIC・NOT_IN_SOURCE・RECEIVER_UNKNOWN（FR3.6） |
| `implicit` | 機能 F が `OrderService.place` に到達、呼び出し元のない DI コンストラクタと getter、どこからも到達しないクラスの getter | IMPLICIT_CLASS_FALLBACK と未到達（FR3.7・FR3.8） |
| `paths` | E → A → C と E → B → C、起点でもあり呼ばれもするメソッド、static の初期化から呼ぶメソッド、暗黙の紐づけの getter | C の最短経路は E → A → C、ENTRY_POINT、`<clinit>` と紐づけの経路が1本に決まる（例：E → X#m → X#<clinit>() → Y#n で、Y#n の距離は 3。FR3.9・FR3.10・NFR3） |
| `classpath` | 外部ライブラリの型を引数に取るオーバーロード、小さな JAR（テストの中で作る） | JAR を指定すると呼び出し先が1つに決まり、未解決が減る（FR3.11） |

到達の規則（BR7・BR8）は、手で作った小さなグラフ（CallGraph を直接組み立てたもの）でもテストします（ADR-002）。差し込み口は、呼び出し元→呼び出し先の組を1つ足すだけのテスト用の CallEdgeContributor で確かめます（FR3.5）。フィクスチャの `.java` にはライセンスヘッダーと `package` の行を付け、整形はしません。

## 7. この Unit で作らないもの

- 呼び出しを補う具体的なルール（Stream・Optional・Spring のテンプレートなど）。差し込み口だけ（FR3.5、intent-backlog.md B-08）。
- 中間データ（callsites.jsonl・unresolved.jsonl・reach.jsonl）を書くこと（u5 の RunStore）。u3 は項目を揃えて渡すまで。
- 按分（u5）。
