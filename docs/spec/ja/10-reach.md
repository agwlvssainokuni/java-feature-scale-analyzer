# 10. 到達

[目次](00-README.md)

この章は、コールグラフ（[コールグラフ](09-call-graph.md)）と機能の定義（エントリポイント定義。[入力の形式](06-inputs.md)）から、機能ごとにどのメソッドに到達するかを決める規則を定める。結果は按分（[按分と総量の整合](11-allocation.md)）の入力になり、`reach.jsonl` として書き出す（[出力](12-outputs.md)）。

## 10.1 役割と全体の流れ

- 機能ごとに、エントリポイント（起点）からメソッドの呼び出しを直接・推移的にたどり、到達したメソッドの一覧を作る。再帰や循環があっても、1 つのメソッドは 1 回だけ到達として数える。
- 機能とメソッドの組ごとに、到達の種別（`reachKind`）・その機能の中での呼び出し回数（`callCount`）・起点からの最短経路（`shortestPath`）を 1 つずつ記録する。
- どの機能からも到達しないメソッドは「未到達」とする（按分で `UNREACHED` の枠に入る）。
- 到達の情報として、呼び出し箇所ごとの「呼び出し元 → 呼び出し先」の組（ファイル・行つき。9 章の呼び出し箇所。`CALL_COUNT` の重みの計数と検証に使う）と、各メソッドへの最短経路 1 本（差異の理由の説明に使う）の両方を出す。すべての経路は出さない。
  - 採らなかった案：すべての経路を出す（経路の数が爆発し、性能の目標と両立しない）。最短経路だけを出す（呼び出し箇所の数を数えられない）。辺だけを出す（なぜ到達したかを説明できない）。
- 到達の解析は主のスレッドで行う（構文木を使わない）。
- 「呼び出し元 → 呼び出し箇所の並び」と「呼び出し元 → たどる先の並び」の対応表は 1 回だけ作り、全機能で使い回す。暗黙の紐づけの候補もグラフ全体で 1 回だけ決める（10.5）。機能ごとの幅優先は、その機能が到達したメソッドとその辺の数に比例する。

入力と出力（`ReachabilityAnalyzer#analyze(CallGraph, StructureResult, List<FeatureDefinition>)` → `ReachResult`）：

| 項目 | 内容 |
|---|---|
| `reaches` | 到達の記録（`FeatureReach`）の並び。`featureId`・`signature` の順 |
| `unreachedMethods` | 未到達のメソッド。シグネチャの辞書順 |
| `diagnostics` | 診断（到達の解析そのものは出さない） |

## 10.2 起点の当てはめ

機能ごとに、各セレクタ（`MethodSelector`。書き方は [入力の形式](06-inputs.md)）をソースのメソッドに当てる。

- 当てるのはソースのメソッドだけとし、合成のメソッドは当てない。重なりを区別したメソッド（宣言した型が `型@<相対パス>:<開始行>` のもの。[構造とメソッドのシグネチャ](08-signatures.md)）も当てはまらない。
- 宣言した型とメソッド名が完全に一致すること。
- 引数の並びを書いたセレクタは、引数の型の並びが完全に一致すること。省いたセレクタは、その名前のすべてのオーバーロード（コンストラクタの `#<init>` ならすべてのコンストラクタ）に当たる。
- 当てはまったメソッドが、その機能の起点（距離 0、`ENTRY_POINT`）である。1 つの機能に起点が複数あれば、すべて距離 0 とする。1 つのメソッドが複数の機能の起点であってもよい。
- どのメソッドにも当てはまらないセレクタは、`analyze` が `ENTRYPOINT_NOT_FOUND` の警告にし、標準エラーにも書く（[診断](15-diagnostics.md)）。その機能のほかの起点と、ほかの機能の解析は続ける。起点が 1 つも当てはまらない機能は、何にも到達しない。この扱いを end-to-end のテストで確かめる（[開発の約束とテスト](19-development.md)）。

## 10.3 幅優先のたどり方

機能ごとに次を行う（`BreadthFirstReachabilityAnalyzer`）。

1. 待ち行列を「距離、シグネチャの辞書順」の優先度つきの列にし、起点を距離 0 で入れる。
2. 列から取り出したメソッド m の「たどる先」を、シグネチャの辞書順に見る。まだ到達していなければ、距離 ＝ m の距離 ＋ 1、直前のメソッド ＝ m、種別 `DIRECT` として加え、列に入れる。たどる先は次のとおり（重なりは 1 つにまとめる）。
   - m を呼び出し元とする呼び出し箇所の呼び出し先（合成のメソッドを含む）。
   - m が `<clinit>` でなく、m を宣言した型に `X#<clinit>()`（合成のメソッド）があれば、それ。クラスのメンバー（合成を含む）を使えば、そのクラスの static の初期化が動くためである。
   - m が `X#<clinit>()` なら、ソースにある親のクラスの `<clinit>()`。クラスの初期化は親から行われるためである。親のクラスは、`X` がクラスか enum 定数の本体で、型の記録の `supertypes` の先頭（`extends` の型）がソースのクラス（インターフェースでもアノテーション型でもない型）のときだけとする。インターフェースの `<clinit>()` はこの辺に含めない。
3. 列が空になったら、暗黙の紐づけ（10.5）で加えるメソッドを一度に決めて加え、列に入れて 2 を続ける。加えるものがなくなるまでくり返す。

`<clinit>()` への 2 つの辺は、呼び出し箇所を作らずにたどるだけの長さ 1 の辺である（`callCount` に数えない）。合成のメソッドもたどるので、最短経路の途中に合成のメソッドが入ることがある。

同じ距離のメソッドはシグネチャの辞書順に処理するので、直前のメソッドは「距離が 1 少ない呼び出し元のうち、シグネチャの辞書順で最小のもの」になる。距離と直前のメソッドは最初に加えたときに決め、後から変えない。たどったメソッドは再びたどらないので、再帰・循環でも終わる。

```mermaid
flowchart LR
  S[起点を距離 0 で列に入れる] --> T[列が空になるまで幅優先でたどる]
  T --> L{暗黙の紐づけで加えるものがあるか}
  L -- ある --> A[一度に加えて列に入れる] --> T
  L -- ない --> R[記録を作る]
```

文字による説明：起点を列に入れる → 列が空になるまでたどる → 暗黙の紐づけで加えるものがあれば一度に加えてたどりを続ける → なくなれば到達の記録を作る。

## 10.4 到達の記録

機能が到達したメソッドのうち、ソースのメソッド（合成を除く）について、1 件ずつ記録する（`FeatureReach`）。合成のメソッドは行を持たないので記録しない。

| 項目 | 内容 |
|---|---|
| `featureId` | 機能の ID |
| `signature` | 到達したメソッドのシグネチャ |
| `reachKind` | 最初に加えたときの種別。`ENTRY_POINT`（起点）・`DIRECT`（呼び出し箇所か `<clinit>()` の辺をたどった）・`IMPLICIT_CLASS_FALLBACK`（暗黙の紐づけで加えた） |
| `callCount` | その機能が到達した呼び出し元（合成のメソッドと紐づけたメソッドを含む）を呼び出し元とし、このメソッドを呼び出し先とする呼び出し箇所のレコードの数（0 以上） |
| `shortestPath` | 起点からこのメソッドまでのシグネチャの並び（直前のメソッドを起点までたどって逆に並べたもの）。起点から始まり、このメソッドで終わる。起点そのものは自分 1 つ。途中に合成のメソッドを含みうる |

- **種別の優先**：1 つの組に当てはまる種別が複数あるときは `ENTRY_POINT` ＞ `DIRECT` ＞ `IMPLICIT_CLASS_FALLBACK` の順で先のものとする。起点は、ほかのメソッドから呼ばれていても `ENTRY_POINT` で、経路は自分 1 つである。種別は最初に加えたときに決まり、この順はたどり方から自然に成り立つ（起点を最初に入れ、紐づけは幅優先が終わった後だけ行う）。
- **callCount**：呼び出し先が複数ある式（9 章の上書きへの広げ）は、それぞれの呼び出し先に 1 つずつ数える。同じ式でも呼び出し元が複数（初期化の式）なら、到達した呼び出し元のレコードごとに数える。起点でも 0 とは限らない。到達していない呼び出し元からの呼び出し箇所は数えない。
- 並びは `featureId`・`signature` の順とする。
- **未到達**：どの機能の到達の記録にもないソースのメソッド（合成を除く）を未到達とし、シグネチャの辞書順に並べる。どこからも呼ばれないメソッドは、到達にも呼び出し先にも現れない。
- 抽象メソッドの宣言への辺と暗黙の `close()` の呼び出し先（9 章）も、辺を通して到達する。宣言の行は呼ばれているので、到達として機能に入る。コンパクトコンストラクタの行は、`new` した機能に `DIRECT` の到達として入る。

例 1：呼び出し回数。

```text
entry → target（呼び出し箇所 2 つ）
outsider → target（呼び出し箇所 1 つ。outsider には到達しない）
起点：entry
```

- `target` の `callCount` は 2、`entry` の `callCount` は 0。

例 2：起点が 2 つ。

```text
one → shared、two → shared
起点：one と two
```

- `shared` の経路は `one` → `shared`（`one` のほうがシグネチャの辞書順で小さい）、`callCount` は 2。

## 10.5 暗黙の紐づけ（IMPLICIT_CLASS_FALLBACK）

フレームワークから呼ばれるため、ソースの中に呼び出し元がない getter・setter と DI のコンストラクタを、同じクラスを使う機能へ紐づける（`ImplicitLinker`）。

採らなかった案：基盤・共通の枠に回す案（そのクラスを使う機能の規模から抜け落ちる）。設定で切り替える案（初版では要らない）。

1. **候補**（グラフ全体で 1 回だけ決める）：暗黙の役割（`implicitRole`。[構造とメソッドのシグネチャ](08-signatures.md)）が `GETTER_SETTER` か `INJECT_CONSTRUCTOR` で、自分自身からの呼び出しを除いて、そのメソッドを呼び出し先とする呼び出し箇所がグラフ全体に 1 つもないメソッド。どこかに呼び出し元があれば、その呼び出し元が到達していなくても候補にしない。
2. **加える条件**（機能ごと、10.3 の手順 3）：宣言した型（`declaringType` が同じ型。入れ子の型は別のクラスとして扱う）ごとに、まだ到達していない候補があり、その型のほかのメソッド（合成を除く）のどれかにこの機能が `ENTRY_POINT` か `DIRECT` で到達していれば、それらの候補を `IMPLICIT_CLASS_FALLBACK` で加える。紐づけで加えただけのメソッドは、型に到達した印にならない。
   - 距離 ＝ その型の `ENTRY_POINT`・`DIRECT` のメソッドの最小の距離 ＋ 1。
   - 直前のメソッド ＝ 最小の距離のもののうち、シグネチャの辞書順で最小のもの。
   - 距離と直前のメソッドは、加える前の状態から一度に決める。加える順はシグネチャの辞書順。
3. 紐づけたメソッドの中の呼び出しもその機能でたどる（たどった先は `DIRECT`）。新たに到達したクラスがあれば紐づけをくり返し、加えるものがなくなるまで続ける。
4. どの機能もその型に到達しなければ、候補は未到達のままとする。

例 1：DI のコンストラクタと getter。

```java
@RestController
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service) { this.service = service; }
    public void order() { service.place(); }
}
@Service
public class OrderService {
    private final OrderRepository repository;
    private String name;
    public OrderService(OrderRepository repository) { this.repository = repository; }
    public void place() {}
    public String getName() { return name; }
}
public class Report {
    private String title;
    public String getTitle() { return title; }
}
```

起点を `OrderController#order()` とする機能 `ORDER`：

- `OrderService#place()` は `DIRECT`（距離 1）。
- `OrderController#<init>(OrderService)`（`INJECT_CONSTRUCTOR`）は `IMPLICIT_CLASS_FALLBACK`（距離 1、直前は `OrderController#order()`）。
- `OrderService#<init>(OrderRepository)`・`OrderService#getName()` は `IMPLICIT_CLASS_FALLBACK`（距離 2、直前は `OrderService#place()`）。
- `Report#getTitle()` は、どの機能も `Report` に到達しないので未到達。

例 2：呼び出し元のある getter と、自分を呼ぶ getter。

```text
Controller#order() → OrderService#place()
Batch#run() → OrderService#getId()        （Batch には到達しない）
OrderService#getNext() → OrderService#getNext()
起点：Controller#order()
```

- `OrderService#getId()` は呼び出し元があるので候補にならず、この機能には入らない。
- `OrderService#getNext()` は自分からの呼び出しを除けば呼び出し元がないので候補になり、`IMPLICIT_CLASS_FALLBACK` で入る。紐づけたメソッドの中の自分への呼び出しも数えるので、`callCount` は 1。

例 3：紐づけのくり返し。

```text
Controller#order() → OrderService#place()
OrderService#setRepository()（GETTER_SETTER、呼び出し元なし）→ Repository#save()
Repository#<init>()（INJECT_CONSTRUCTOR、呼び出し元なし）
起点：Controller#order()
```

- 1 回目の紐づけで `OrderService#setRepository()` を加え、その先の `Repository#save()` は `DIRECT`。
- 2 回目の紐づけで `Repository#<init>()` を `IMPLICIT_CLASS_FALLBACK` で加える。経路は `Controller#order()` → `OrderService#place()` → `OrderService#setRepository()` → `Repository#save()` → `Repository#<init>()`。

## 10.6 例：最短経路と static の初期化

```java
public class Entry {
    public void e() {
        B.b();
        A.a();
        X.m();
        new Holder().use();
    }
}
class A { static void a() { C.c(); } }
class B { static void b() { C.c(); } }
class C { static void c() {} }
class X {
    static final int VALUE = Y.n();
    static void m() {}
}
class Y { static int n() { return 1; } }
class Holder {
    private int value;
    void use() {}
    public int getValue() { return value; }
}
```

機能 `PATHS`（起点 `Entry#e()`）と、機能 `BOTH`（起点 `Entry#e()` と `C#c()`）：

| メソッド | 機能 | 種別 | 最短経路 |
|---|---|---|---|
| `C#c()` | `PATHS` | `DIRECT` | `Entry#e()` → `A#a()` → `C#c()`（`A#a()` と `B#b()` のうち辞書順で小さいほう） |
| `Y#n()` | `PATHS` | `DIRECT` | `Entry#e()` → `X#m()` → `X#<clinit>()` → `Y#n()`（距離 3。`X#<clinit>()` は合成なので記録しない） |
| `Holder#getValue()` | `PATHS` | `IMPLICIT_CLASS_FALLBACK` | `Entry#e()` → `Holder#use()` → `Holder#getValue()`（合成の `Holder#<init>()` は型に到達した印にならない） |
| `C#c()` | `BOTH` | `ENTRY_POINT` | `C#c()`（呼ばれてもいるが起点。`callCount` は 2） |

`Y#n()` の `callCount` は 1（到達した `X#<clinit>()` からの呼び出し箇所）。`X#m()` → `X#<clinit>()` の辺は呼び出し箇所ではないので、`X#<clinit>()` への呼び出しとしては数えない。

親のクラスの static の初期化：`X extends P implements I` で `X`・`P`・`I` がそれぞれ `<clinit>()` を持つとき、`X` のメンバーに到達すると `X#<clinit>()` → `P#<clinit>()` とたどる。`I#<clinit>()` へはたどらないので、`I#<clinit>()` からしか呼ばれないメソッドは未到達になる。
