# 9. コールグラフ

[目次](00-README.md)

この章は、構造の解析（[構造とメソッドのシグネチャ](08-signatures.md)）の結果から、メソッドどうしの呼び出しの辺（呼び出し箇所）を作る規則を定める。作ったグラフは到達の解析（[到達](10-reach.md)）の入力になる。シグネチャの形（`declaringType#name(型,...)`）、合成のメソッド（書かれていない既定・正準のコンストラクタと `X#<clinit>()`）、型の記録と重なりの区別は 8 章で定めたものを使う。

例のシグネチャは、パッケージ `p` の型を `p.Use#go()` のように書く。「つなぐ辺」は呼び出し箇所として記録するもの、「つながない辺」は記録しないもの（未解決にも外部の呼び出しにも数えないものを含む）を表す。

## 9.1 役割と全体の流れ

- コールグラフは 1 回の実行で全メソッドについて 1 回だけ作り、すべての機能の到達の解析で使い回す。機能ごとにグラフを作ることはしない（機能の数に比例して時間が増え、性能の目標（[機能以外の要件](16-non-functional.md)）を満たしにくいため）。
- 呼び出し元から呼び出し先への呼び出しを、ソース上の呼び出しの式（呼び出し箇所）ごとに、ファイル・行・列つきで記録する。呼び出しの回数（実行時の回数）ではなく、呼び出し箇所の数を数えられる形にする。
- モジュールをまたぐ呼び出しも解決してたどる。型の解決は、解析したすべてのモジュールのソースを参照先にする。
- 呼び出し先を特定できなかった呼び出しは捨てずに、呼び出し箇所と理由とともに「未解決」として記録する（9.10）。推測で辺を作らない。
- グラフ作り（構文木の走査・型の解決・上書きの判定）は、構文解析の専用スレッド（スタック 64 MB。[機能以外の要件](16-non-functional.md)）の上で、並列にせずに行う。

処理の順は次のとおり。

1. 依存 JAR を確かめ、使ってよい JAR を選ぶ（確かめの規則は [入力の形式](06-inputs.md) と [機能以外の要件](16-non-functional.md)）。
2. 型の階層（9.5）と合成のメソッド（8 章）を決める。
3. 呼び出しの式を集め、呼び出し元を決める（9.2）。
4. 型の解決の部品を組み立て（9.3）、式を 1 つずつ 1 回だけ解決して、呼び出し箇所・未解決の呼び出し・外部の呼び出しの数を記録する（9.4〜9.10）。部品を閉じる。
5. 差し込み口の呼び出し箇所を足す（9.12）。
6. 決まった順に並べる（9.11）。

コールグラフ（`CallGraph`）は次のものを持つ。

| 項目 | 内容 |
|---|---|
| `callSites` | 呼び出し箇所（`CallSite`）の並び |
| `unresolved` | 未解決の呼び出し（`UnresolvedCall`）の並び。到達には使わない |
| `syntheticMethods` | 合成のメソッド（シグネチャの辞書順） |
| `externalCallCount` | 外部の呼び出し（9.9）の式の数 |
| `diagnostics` | 診断（未解決ごとの `CALL_UNRESOLVED`、依存 JAR の `CLASSPATH_ENTRY_SKIPPED`、差し込み口の `CONTRIBUTION_IGNORED`） |

呼び出し箇所（`CallSite`）の項目：

| 項目 | 内容 |
|---|---|
| `callSiteId` | `<relativePath>:<line>:<column>`（9.2 の位置） |
| `caller` | 呼び出し元のシグネチャ（ソースのメソッドか合成のメソッド） |
| `callee` | 呼び出し先のシグネチャ（ソースのメソッドか合成のメソッド） |
| `relativePath` | 対象ルートからの相対パス（`/` 区切り） |
| `line`・`column` | 1 から数える |
| `dispatchTargetCount` | その式の呼び出し先の数（1 以上。9.5） |

未解決の呼び出し（`UnresolvedCall`）の項目：`callSiteId`・`caller`・`expressionText`（9.10）・`reason`（9.10）・`relativePath`・`line`。

1 つの式に呼び出し先や呼び出し元が複数あるときは、組ごとに 1 件の呼び出し箇所を作り、すべて同じ `callSiteId` を持たせる。呼び出し箇所は (`callSiteId`, `caller`, `callee`) で、未解決の呼び出しは (`callSiteId`, `caller`) で一意とする。`callSiteId` だけでは一意にならない。中間データのファイルの形は [出力](12-outputs.md) で定める。

## 9.2 呼び出しの式の集め方と呼び出し元

構文解析できたファイルの、記録した型（8 章。enum 定数の本体は enum の中で扱う）ごとに、構文木をたどって呼び出しの式を集める。走査は再帰を使わず、JavaParser の `Node.walk(TreeTraversal.PREORDER, ...)`（内部は明示のスタック）で行う。30,000 項の文字列の連結のような深い式でも `StackOverflowError` にしないためである。

### 9.2.1 集める式と位置

| 式の種類 | 位置（行・列） |
|---|---|
| メソッドの呼び出し `a.m()` | メソッド名の始まり |
| `new X(...)` | 式の始まり |
| `this(...)`・`super(...)` | 文の始まり |
| メソッド参照 `X::m`・`X::new` | 式の始まり |
| enum 定数の作成 `A(1)` | 定数の始まり |
| 書かれていない `super()` | コンストラクタの宣言の始まり。合成の既定のコンストラクタなら型の宣言の始まり |
| try-with-resources の資源が暗黙に呼ぶ `close()`（資源ごとに 1 つ） | 資源の節の始まり（`final` や注釈を含む）。`try (r)`・`try (this.f)` なら式の始まり |

メソッドの呼び出しの位置を名前の始まりにするのは、`a.b().c()` の `b()` と `c()` が同じ位置（式の始まり）にならないようにするためである。

```java
package p;
public class X {
    void a() {
        y();
        this.y();     // 5 行目。callSiteId は p/X.java:5:14（名前 y の位置）
    }
    void y() {}
}
```

- つなぐ辺：`p.X#a()` → `p.X#y()`（`p/X.java:4:9`）、`p.X#a()` → `p.X#y()`（`p/X.java:5:14`）。同じ呼び出し先でも呼び出し箇所は 2 つ。

### 9.2.2 呼び出し元

| 式のある場所 | 呼び出し元 |
|---|---|
| メソッド・コンストラクタ・コンパクトコンストラクタの本体 | そのメソッド |
| アノテーション型の要素の既定値 | その要素 |
| ラムダ式・無名クラス・ローカルクラス（ローカルの record を含む）の中。入れ子になっていても同じ | いちばん外の囲むメソッド |
| インスタンスのフィールドの初期化・インスタンスの初期化ブロック | `this(...)` で始まらない各コンストラクタとコンパクトコンストラクタ。どちらも書かれていなければ合成の既定のコンストラクタ。1 つの式が複数の呼び出し元を持ちうる |
| static のフィールドの初期化・static の初期化ブロック・インターフェースのフィールドの初期化 | その型の `X#<clinit>()` |
| enum 定数の作成とその引数、enum 定数の本体のフィールドの初期化 | enum の `E#<clinit>()` |
| enum 定数の本体のメソッドの本体 | そのメソッド（`E$C#m()`） |

- ラムダ式そのものは呼び出し箇所にならない。ラムダの本体の中の呼び出しが、囲むメソッドの呼び出し箇所になる。
- 呼び出し元が 1 つも決まらない場所の式（例：アノテーション型の定数の初期化）は集めない。
- 式は 1 つずつ 1 回だけ解決し、呼び出し元ごとに呼び出し箇所（または未解決の呼び出し）を記録する。

```java
package p;
public class Batch {
    private static final Registry REGISTRY = Registry.create();
    private final Helper helper = new Helper();
    { helper.prepare(); }
    static { Registry.boot(); }
    public Batch(Service service) { ... }
    public Batch() { this(new Service()); }
    public void run(List<String> ids) {
        ids.forEach(id -> service.handle(id));
        Runnable task = new Runnable() {
            public void run() { service.finish(); }
        };
    }
}
```

- つなぐ辺：`p.Batch#<clinit>()` → `p.Registry#create()`、`p.Batch#<clinit>()` → `p.Registry#boot()`。
- つなぐ辺：`p.Batch#<init>(p.Service)` → `p.Helper#<init>()`、`p.Batch#<init>(p.Service)` → `p.Helper#prepare()`。
- つながない辺：`p.Batch#<init>()` → `p.Helper#prepare()`（`this(...)` で始まるコンストラクタは、委ねた先のコンストラクタが初期化を動かす）。
- つなぐ辺：`p.Batch#run(java.util.List)` → `p.Service#handle(java.lang.String)`（ラムダの中）、`p.Batch#run(java.util.List)` → `p.Service#finish()`（無名クラスの中）。

## 9.3 型の解決

呼び出しの受け手と引数の型、呼び出し先の宣言は、JavaParser の symbol solver（javaparser-symbol-solver-core。版は [技術の選択](18-tech-stack.md)）で解決する。型の解決はソースを参照先とするのを基本とし、外部ライブラリの型は、依存 JAR（`--classpath`。[コマンドライン](05-cli.md)、[入力の形式](06-inputs.md)）を指定したときだけ、それを使って特定する。指定しなければ、外部ライブラリの型への呼び出しは未解決（`NOT_IN_SOURCE`）になる。

### 9.3.1 部品の組み立て

型の解決の部品（`TypeResolution`）は 1 回の実行に 1 つだけ作る。`CombinedTypeSolver`（例外は握りつぶさない `IGNORE_NONE`）に次の順で入れる。

1. **ソースの型**（`SourceTypeSolver`）：構造の解析で作った構文木から型を引く自前の部品。ディレクトリのソースを読み直す `JavaParserTypeSolver` は使わない（構文木を作り直さないため）。名前は JavaParser の形（入れ子の型も `.` 区切り）で受け取る。区別の印（`@<path>:<line>`）を除き `$` を `.` にした名前で引く。解析対象の `module-info` は使わない（モジュールの境界は呼び出しの解決に関わらない）。
2. **JDK の型**：`ReflectionTypeSolver` に自前の述語（`JdkModulePredicate`）を渡したもの。起動時のモジュールの層（`ModuleLayer.boot()`）のうち、名前が `java.` か `jdk.` で始まるモジュールのパッケージを、クラスを読み込まずに `Module#getPackages()` で集め、そのパッケージの型だけを通す。型の名前は末尾から 1 つずつ削ってパッケージの候補を作る（`java.util.Map.Entry` → `java.util.Map` → `java.util`）。入れ子の JDK の型を解決するためである。モジュールの名前そのもの（`java.base` など）も通す。
3. **依存 JAR の型**：使ってよい JAR ごとに、`--classpath` の並びの順で `JarTypeSolver` を作り、`SafeJarTypeSolver` で包んで入れる。`JarTypeSolver` は javassist でクラスファイルのバイト列を読むだけで、クラスローダーには読み込まない。マニフェストの `Class-Path` はたどらない。

JDK の型の述語の例：

| 名前 | 通すか |
|---|---|
| `java.lang.String`・`java.util.Map.Entry`・`java.lang.Thread.State` | 通す |
| `javax.annotation.processing.Processor`（`java.compiler` モジュール）・`jdk.jfr.Event`・`java.base` | 通す |
| `javax.inject.Inject`・`com.google.common.collect.ImmutableList`・`org.springframework.context.ApplicationContext` | 通さない |

ツール自身のクラスパス（無名のモジュール）にある型（Spring・Jackson・Guava・JavaParser・fsa 自身など）は JDK の型として通さない。解析対象のソースがそうした名前を参照しても、外部の呼び出しにはならず、依存 JAR を指定しなければ `NOT_IN_SOURCE` になる。

- **同じ FQCN の型がソースに複数あるとき**：呼び出し元と同じモジュールのものを選ぶ。そのモジュールにないか、そのモジュールにも複数あれば「見つからない」を返し、その式を `AMBIGUOUS` にする。ここでのモジュールは、ファイルのパスからパッケージのディレクトリを除き、末尾の `src/<ソースセット>/java` を除いたものとする（根が対象ルートなら `.`）。

  | ファイルのパス | パッケージ | モジュール |
  |---|---|---|
  | `web/api/src/main/java/com/example/A.java` | `com.example` | `web/api` |
  | `src/main/java/com/example/A.java` | `com.example` | `.` |
  | `core/src/test/java/com/example/ATest.java` | `com.example` | `core` |
  | `lib/com/example/A.java` | `com.example` | `lib` |
  | `other/A.java`（パッケージとディレクトリが合わない） | `com.example` | `other` |
  | `A.java` | なし | `.` |

- **依存 JAR の中の失敗**：`SafeJarTypeSolver` は内側の部品の実行時の例外を「見つからない」に変え、後ろの JAR を探し続ける。その JAR とクラスの名前を 1 回だけ `CLASSPATH_ENTRY_SKIPPED` の警告（例外のクラスの名前つき）にする。開けない JAR も同じ警告にして使わない。
- **開いたままのファイルを増やさない**：javassist の `ClassPool.cacheOpenedJarFile` を、部品を初めて作るときに 1 回だけ `false` にする。クラスファイルを読むたびに JAR を開いて閉じ、開いたままのファイルの数を JAR の本数によらず抑える（macOS の既定の上限 256 に触れないため）。
- **前もって読まない**：依存 JAR のクラスは解決に要ったものだけを読む。JAR の全クラスを前もって読まない。
- 部品が読むのは、ソース・指定した依存 JAR・JDK の型だけである。解析対象のコードを読み込んで動かすことはなく、ネットワークへ接続しない（[機能以外の要件](16-non-functional.md)）。

### 9.3.2 解決の間だけ SymbolResolver を付けて外す

- 呼び出しの式の解決は `JavaParserFacade.get(combinedTypeSolver)` を直接使う。
- あわせて、部品の組み立てから `close()` までの間だけ、構造の解析のすべての構文木（`CompilationUnit`）に、同じ根（`CombinedTypeSolver`）を使う `JavaSymbolSolver` を SymbolResolver として付ける（`Node.SYMBOL_RESOLVER_KEY` の data）。JavaParser の symbol solver の一部（record の暗黙の読み出しと正準コンストラクタ、record の成分、ラムダ・メソッド参照を引数にする呼び出しの型の推論、入れ子の型の解決など）は、渡した TypeSolver ではなく構文木の SymbolResolver を経て解決するため、付けないとこれらの呼び出しが `IllegalStateException`（Symbol resolution not configured）で解決できない。付ける部品は解決の部品の根と同じもので、読むものは変わらない。
- 付けるのは `JavaSymbolSolver.inject` ではなく `Node#setData` で行い、付けた構文木を覚えておく。
- `close()` では、付けた SymbolResolver を `finally` で必ず外し、続けて `JavaParserFacade.clearInstances()` で部品ごとの静的な表を手放す。同じ JVM で続けて解析しても、前の解析の仕組みが残らず、結果が混ざらない。構文木を後で使う部品にも SymbolResolver は残らない。
- 付ける途中で失敗したら、型の表を手放して（`clearInstances()`）例外を投げ直す。すでに別の SymbolResolver が付いている構文木があれば、前の解析の後始末の漏れなので、ここまでに付けたものを外して `IllegalStateException` で止める（内部の誤り。終了コード 3。[コマンドライン](05-cli.md)）。
- 構文木に SymbolResolver を付けてよいのは `TypeResolution` だけとし、ArchUnit の規則 `onlyTypeResolutionAttachesASymbolResolver` で守る（ほかの部品は `JavaSymbolSolver`・`SymbolResolver` に依存せず、`inject`・`ParserConfiguration#setSymbolResolver`・`Node#setData`・`Node#removeData` を呼ばない。`TypeResolution` の中でも `inject` は呼ばない）。

### 9.3.3 解決の失敗の扱い

- 部品の例外（解決できない記号の `UnsolvedSymbolException`、扱わない書き方の `UnsupportedOperationException`・`IllegalStateException`、そのほかの実行時の例外）は式ごとに捕まえ、自前の解決（9.4）へ進む。
- 部品の中で `StackOverflowError` が起きたら、その式を `RESOLVER_ERROR` の未解決にして続ける。
- 呼び出し先が決まった後の処理（宣言した型・名前を求めるところ）で部品が失敗しても（`RuntimeException`・`StackOverflowError`）、内部の誤りにせず、その式を `RESOLVER_ERROR` の未解決にして続ける。
- `OutOfMemoryError` などのほかの `Error` は捕まえない（内部の誤り。終了コード 3）。

## 9.4 自前の解決

型の解決の部品で呼び出し先が決まらなかった式のうち、メソッドの呼び出し・`new`・`this(...)`・`super(...)` にだけ使う（`FallbackResolver`）。名前と引数の数だけで推測して決めることはしない。候補が 1 つでも、引数の型が分からなければ採らない（ソースの外の親の型から受け継ぐ同じ名前のメソッドが本当の呼び出し先でありうるため）。

1. **受け手の型**（メソッドの呼び出し）：
   - 受け手なし・`this.` なら、式を持つ名前のある型。
   - 名前なら、次の順で最初に見つかったもの：使う場所より前に宣言された、内側のローカル変数・引数・ラムダの引数・パターンの変数（`var` は `new` かキャストで初期化したものだけ型が決まる。型の書かれていないラムダの引数は決まらない）→ 式を持つ型のフィールドか record の成分 → 型の名前（[構造とメソッドのシグネチャ](08-signatures.md) の型の名前の解決）。どれにもなく、名前が大文字で始まればソースの外の型とみなして `NOT_IN_SOURCE`、そうでなければ `NOT_SUPPORTED_YET`。
   - `this.f` ならそのフィールドの型。
   - ほかの式（メソッドの呼び出しの戻り値など）は決めない（`NOT_SUPPORTED_YET`）。
2. **呼び出す型**：`new X(...)` は `X` の `<init>`。`this(...)` は式を持つ型の `<init>`。`super(...)` は式を持つクラスの `extends` の型の `<init>`（`extends` がなければ `NOT_IN_SOURCE`）。
3. 型がソースの型でない（配列を含む）なら `NOT_IN_SOURCE`。
4. **候補**：その型が宣言した、同じ名前・同じ引数の数のメソッド。候補がなければ、メソッドの呼び出しで、型がインターフェースか `extends` を持つクラスなら `NOT_SUPPORTED_YET`（親の型から受け継ぐもので、部品が扱うべきもの）、それ以外（暗黙のコンストラクタ・record の読み出しなど）は `NOT_IN_SOURCE`。
5. **引数の型**：リテラル（`null`・文字列・テキストブロック・`int`・`long`・`boolean`・`char`・`float`・`double`）、`new` とキャストの型、変数・フィールドの宣言の型（可変長の引数は配列）。決まらなければ型の解決の部品に式の型を聞く（ソースの型ならそのシグネチャの名前、ほかは型を消した名前）。部品が「見つからない」（`UnsolvedSymbolException`）なら、その引数の型はソースにも JDK にも依存 JAR にもない。
   - どれかの引数の型が見つからなければ `NOT_IN_SOURCE`。
   - どれかの引数の型が分からなければ `AMBIGUOUS`。
6. **選び方**（すべての引数の型が分かったとき）：
   - 引数の型が完全に一致する候補が 1 つならそれ。
   - 完全に一致するものがなく、渡せる候補が 1 つならそれ。渡せるとは、各引数で、同じ型・`null` を参照の型へ・ボクシングで同じ型・`java.lang.Object` へ（基本の型はボクシングして）・ソースの親の型へ（型の階層とソースの型の親の一覧）・JDK と依存 JAR の親の型へ、のどれかに当たること。
   - ほかは `AMBIGUOUS`。基本の型を広げる変換（`int` → `long` など）は扱わない。

`NOT_SUPPORTED_YET` は自前の解決の途中の値で、最終の理由には出さない（9.10 で読み替える）。

```java
public class Canvas {
    public void draw(Shape shape) {}
    public void draw(Thing thing) {}     // Thing はソースにも JDK にもない型
    public void keep(Object value) {}
    public void keep(Thing thing) {}
    public void count(long n) {}
    public void count(Thing thing) {}
}
void run(Canvas canvas, Square square) {  // Square implements Shape
    canvas.draw(square);
    canvas.keep(2);
    canvas.count(3);
}
```

部品は候補の引数の型 `Thing` を解決できずに決められないので、自前の解決に進む。

- つなぐ辺：`run` → `p.Canvas#draw(p.Shape)`（ソースの親の型へ渡せる）、`run` → `p.Canvas#keep(java.lang.Object)`（`int` をボクシングして `Object` へ渡せる）。
- つながない辺：`canvas.count(3)` は `AMBIGUOUS` の未解決（`int` → `long` の広げは扱わない）。

```java
public class S extends java.util.ArrayList<String> {
    public boolean add(int x) { return true; }
}
void run(S s, org.lib.Lib lib) {
    s.add(Lib.name());     // Lib は依存 JAR を指定しないと見つからない
}
```

- つながない辺：`run` → `p.S#add(int)`。候補は名前と引数の数で 1 つだが、引数の型が見つからないので採らず、`NOT_IN_SOURCE` の未解決にする（本当の呼び出し先は親の `add(String)` でありうる）。

## 9.5 上書きへの広げと抽象メソッドの宣言への辺と dispatchTargetCount

インターフェースや親クラスのメソッドへの呼び出しは、ソースの中のすべての実装（上書き）メソッドへの到達とみなし、実装が複数あることを呼び出し箇所に記録する（`dispatchTargetCount`）。インターフェースでもクラスでも同じ規則で扱う。

採らなかった案：実装が 1 つならそれを、複数なら未解決にする案（よく使う「インターフェースに実装が複数」の形で到達が切れる）。インターフェースのメソッドまでで止める案（実装のメソッドに到達しない）。

### 9.5.1 型の階層

子の型は、構造の解析の型（8 章の型の記録）の親の型（`extends`・`implements`。enum 定数の本体は enum）を推移的にたどって決める。無名クラスとローカルクラスは型として記録しないので入らない。次のものは final として扱う（上書きされない）：`final` のクラス、record、本体を持つ定数のない enum。

### 9.5.2 広げない呼び出し

次の呼び出しは広げず、決まった 1 つだけを呼び出し先とする（`dispatchTargetCount` は 1）。

- static・private・final のメソッド。
- final として扱う型（9.5.1）のメソッド。
- コンストラクタ・コンパクトコンストラクタ・アノテーション型の要素。
- `super.m()`・`super::m`。
- `new`・`this(...)`・`super(...)`・書かれていない `super()`・enum 定数の作成（コンストラクタの呼び出しは仮想の呼び出しではない）。

### 9.5.3 広げ方（呼び出し先がソースのメソッド）

1. **始まりの型**：受け手の宣言の型がソースの型で、その型が呼び出し先を宣言した型を親に持てばその型。そうでなければ呼び出し先を宣言した型。受け手の宣言の型は、メソッドの呼び出しでは受け手の式の型（受け手なし・`this` なら式を持つ型）、暗黙の `close()` では資源の型（9.7）とする。メソッド参照では呼び出し先を宣言した型とする。
2. 始まりの型と、その子の型（直接・間接）のそれぞれで、その型のインスタンスで呼び出したときに実際に動くメソッドを決める。
   - その型が呼び出し先を上書きする（またはそのものの）メソッドを宣言していれば、本体があればそれ、抽象なら無し。
   - 始まりの型でないインターフェースなら無し（インターフェースのインスタンスはない）。
   - クラスなら親のクラスを順にたどり、最初に見つかった上書き（本体があればそれ、抽象なら無し）。親のクラスがメソッドの型を継承していなくても、子の型から見て同じメソッドならインターフェースのメソッドを満たすものとする。
   - 見つからなければ、自分と親のクラスが実装するインターフェースの default メソッドのうち、最も具体的なもの（見つかったほかの default メソッドを宣言するインターフェースの祖先でないインターフェースのもの）。
3. **上書きの判定**：同じ名前・同じ引数の数で、各引数の型が、親の型のメソッドの引数の型に、子の型が親の型に渡した型引数を当てはめて消したものと同じであること。型引数が分からないとき（raw の継承・ワイルドカード・子の型の型変数を渡したとき）は、型変数の引数はどの型とも一致するとみなす。判定は常にこの規則（構文木と構造の解析のシグネチャ）で行い、型の解決の部品の判定は使わない。
   - 例：`Handler<Order>` を実装した `handle(Order)` は `Handler<T>#handle(T)` を上書きする。
4. **抽象メソッドの宣言への辺**：静的に決まった呼び出し先が本体のないソースのメソッド（インターフェースの抽象メソッド、抽象クラス・enum の抽象メソッド。static・native のメソッドとアノテーション型の要素は除く）なら、2 で集めたメソッドにその宣言を加える。メソッドの呼び出しでもメソッド参照でも暗黙の `close()` でも同じとする。本体のある実装への辺はそのまま残す。
   - 加えるのは静的に解決された宣言である。受け手の型が親のインターフェースのメソッドを受け継いでいるだけなら、親の宣言を加える。
   - `Object` のメソッド（`equals` など）を再宣言したインターフェースへの呼び出しは、そのインターフェースの宣言を加える。
   - default メソッド・本体のあるメソッド・ソースの外の型の宣言（`Runnable#run` など）には、宣言への辺を足さない。
5. 集めたメソッドを重なりなくシグネチャの辞書順に並べ、呼び出し元ごとに、それぞれへの呼び出し箇所を記録する。
6. **本体のある呼び出し先がないとき**：2 で本体のあるメソッドが 1 つも見つからなければ、次のどちらかなら未解決にしない（作った場所の囲むメソッドからたどられるため）。4 の宣言への呼び出し箇所だけが残る。
   - 始まりの型か呼び出し先を宣言した型が、無名クラス・ローカルクラス（ローカルの record を含む）が継承・実装した型、またはその親の型である。
   - 始まりの型か呼び出し先を宣言した型が、抽象のメソッドがちょうど 1 つのソースのインターフェースで、ソースのどこかにラムダかメソッド参照が 1 つでもある（範囲をそれ以上狭めない）。

   どちらでもなければ `NO_IMPLEMENTATION` の未解決にする。呼び出し先が抽象メソッドなら 4 の宣言への呼び出し箇所もあるので、同じ呼び出し箇所が呼び出し箇所と未解決の両方に出る。

**dispatchTargetCount**：その式の呼び出し先の数（4 の宣言を含む。広げなければ 1）とし、同じ `callSiteId` のすべての呼び出し箇所で同じ値にする。同じ呼び出し箇所の行の数と一致する。暗黙の `close()` も同じ。宣言を数えない案は採らない（宣言への辺がある以上、行の数と一致させる）。

例 1：インターフェースと 2 つの実装。

```java
public interface PaymentService { void pay(); }
public class Card implements PaymentService { public void pay() {} }
public class Bank implements PaymentService { public void pay() {} }
public class Use {
    private PaymentService payment;
    public void run() { payment.pay(); }     // 5 行目
}
```

- つなぐ辺：`p.Use#run()` → `p.Bank#pay()`、→ `p.Card#pay()`、→ `p.PaymentService#pay()`（3 件とも同じ `callSiteId`、`dispatchTargetCount` は 3）。未解決はない。

例 2：実装のないインターフェース。

```java
public interface Gateway { void send(); void stop(); }
public class Use {
    private Gateway gateway;
    public void run() { gateway.send(); }
}
```

- つなぐ辺：`p.Use#run()` → `p.Gateway#send()`（`dispatchTargetCount` 1）。
- あわせて、同じ `callSiteId` の `NO_IMPLEMENTATION` の未解決を記録する。

例 3：ラムダだけで実装されるインターフェース。

```java
public interface Hook { void fire(); }
public class Use {
    private final Hook hook = () -> {};
    public void run() { hook.fire(); }
}
```

- つなぐ辺：`p.Use#run()` → `p.Hook#fire()`（1）。未解決にしない。

例 4：親のインターフェースから受け継いだ抽象メソッド。

```java
public interface Named { String name(); }
public interface Person extends Named { int age(); }
public class Bob implements Person { public String name() {...} public int age() {...} }
void run() { person.name(); }     // person は Person 型
```

- つなぐ辺：`run` → `p.Bob#name()`、→ `p.Named#name()`（2）。`p.Person` に `name()` の宣言はないので、静的に決まる親の宣言 `p.Named#name()` を加える。

例 5：抽象クラスとメソッド参照、enum の抽象メソッド。

```java
public abstract class Shape { abstract int area(); }
public class Square extends Shape { int area() { return 1; } }
public enum Op { ADD { int apply() { return 1; } }; abstract int apply(); }
void run() {
    shape.area();                         // 6 行目
    IntSupplier size = shape::area;       // 7 行目
    op.apply();
}
```

- つなぐ辺：6 行目 `run` → `p.Shape#area()`、→ `p.Square#area()`（2）。7 行目も同じ 2 件（2）。
- つなぐ辺：`run` → `p.Op#apply()`、→ `p.Op$ADD#apply()`（2）。

例 6：default メソッド・ソースの外の宣言・本体のあるメソッド。

```java
public interface Greeter { default String greet() { return "hi"; } }
public class Loud implements Greeter {}
public class Job implements Runnable { public void run() {} }
void run() { greeter.greet(); job.run(); plain.go(); }   // job は Runnable 型
```

- つなぐ辺：→ `p.Greeter#greet()`（1）、→ `p.Job#run()`（1。9.5.4）、→ `p.Plain#go()`（1）。宣言への辺は足さない。

### 9.5.4 ソースの外のメソッドへの広げ

呼び出し先が JDK・依存 JAR の型のメソッドで、static でも private でもなく、`super` 経由でないとき（メソッドの呼び出し・メソッド参照・暗黙の `close()`）は、ソースの中の上書きへ広げる。

- 受け手の宣言の型がソースの型なら、その型と子の型をインスタンスの型とする。ソースの外の型なら、その型を継承・実装するソースの型（ソースの外の親の型を部品でたどった先で当たるものを含む）をインスタンスの型とする。受け手の型が分からなければ、メソッドを宣言した型を受け手の型とする。
- 受け手の宣言の型が `java.lang.Object` なら広げない。型変数は型を消したもの（範囲があればその型、なければ `java.lang.Object`）とするので、範囲のない型変数は広げず、範囲のある型変数は範囲の型を受け手として広げる。
- 各インスタンスの型で実際に動くソースのメソッドを 9.5.3 の 2 と同じ規則で集める。上書きの判定は、ソースの外のメソッドの引数の型を、ソースの型から見た型引数で当てはめて消したものと比べる（型変数のままの引数はどの型とも一致する）。
- 見つかればそれらへの呼び出し箇所（宣言への辺は足さない）、なければ外部の呼び出し（9.9）とする。

```java
public class Job implements Runnable { public void run() {} }
public abstract class Base implements Runnable {}
public class Impl extends Base { public void run() { help(); } void help() {} }
public class Names extends ArrayList<String> {
    @Override public boolean add(String s) { return super.add(s.trim()); }
    public boolean add(int x) { return false; }
}
void run(Base b, Names names, List<String> list) {
    Runnable r = new Job();
    r.run();          // Runnable の実装：Impl と Job
    b.run();          // Base とその子の型：Impl
    names.add("x");
    list.add("y");    // List<String> を実装するソースの型：Names の add(String)
}
```

- つなぐ辺：`r.run()` → `p.Impl#run()`、→ `p.Job#run()`（2）。`b.run()` → `p.Impl#run()`（1）。`list.add("y")` → `p.Names#add(java.lang.String)`（1。`add(int)` は上書きでない）。
- 外部の呼び出し：`super.add(...)`・`s.trim()`。

受け手が `Object` の例：

```java
public class Foo {
    @Override public boolean equals(Object other) { return false; }
    @Override public String toString() { return "foo"; }
}
void run(Object x) { Object o = new Foo(); o.equals(x); }
<T> void f(T t) { t.toString(); }
<R extends Runnable> void g(R job) { job.run(); }
```

- つながない辺：`o.equals(x)` → `p.Foo#equals(java.lang.Object)`、`t.toString()` → `p.Foo#toString()`（どちらも外部の呼び出し）。
- つなぐ辺：`g` → `p.Job#run()`（範囲の型 `Runnable` を受け手として広げる）。

`Object` の型でしか呼ばれない上書き（`toString`・`equals`・`hashCode` など）は未到達になる。未解決にも診断にも出ない。`Object` の受け手をすべての上書きへ広げると、ほとんどの型の `toString` などがあらゆる機能に到達し、按分を歪めるため、この扱いとする。

## 9.6 コンストラクタの呼び出し

コンストラクタの呼び出しは仮想の呼び出しとして扱わず、子の型へ広げない（`dispatchTargetCount` は 1）。

| 書き方 | 呼び出し先 |
|---|---|
| `new X(...)`（`X` はソースの型） | 型の解決の部品が決めたコンストラクタ。書かれたコンストラクタならそれ。部品が宣言の位置のない既定のコンストラクタを返したら、`X` の合成の既定のコンストラクタ（record なら合成の正準コンストラクタ）。合成のものがなく `X` が record なら、引数の数が同じコンパクトコンストラクタ（シグネチャは構造の解析のもの）。どれにも結び付けられなければ `NOT_IN_SOURCE` の未解決（9.6.1） |
| `new X(...)` で部品が決められないとき | `X` に合成の既定のコンストラクタ（record の合成の正準コンストラクタを含む）があり、引数の数が合い、同じ数の引数の書かれたコンストラクタがなければ、その合成のコンストラクタ。そうでなければ自前の解決（9.4） |
| `this(...)`・`super(...)`（いちばん近くで囲む型の宣言がクラス） | 型の解決の部品で解決する。決まらなければ自前の解決 |
| `this(...)`（いちばん近くで囲む型の宣言が record か enum） | 部品を使わず、自前の解決でその型のコンストラクタから選ぶ（9.6.2） |
| ローカルの型のコンストラクタ（9.6.3） | 辺を作らない |
| 書かれていない `super()` | 9.6.4 |
| enum 定数の作成 | 9.6.5 |
| `X::new` | 9.8 |
| `T[]::new`・`new T[n]` | 呼び出しではない（何も記録しない） |

部品の選んだコンストラクタは、ソースのメソッドに当たれば外部の呼び出しにはならない。JDK・依存 JAR の型のコンストラクタは外部の呼び出しとする。

### 9.6.1 record の正準コンストラクタとコンパクトコンストラクタ

JavaParser はコンパクトコンストラクタをコンストラクタとして持たず、`new R(...)` に対して宣言の位置のない正準コンストラクタを返す。この正準コンストラクタを、その record のコンパクトコンストラクタ（構造の解析と同じシグネチャ `R#<init>(成分の型,...)`）に結び付ける。引数の数だけでなく型でも選ぶので、引数の数が同じでも型の違う書かれたコンストラクタとは取り違えない。

```java
public record Money(String currency, long amount) {
    public Money { Objects.requireNonNull(currency, "currency"); Validate.nonNegative(amount); }
}
public record Unit(String name, int size, boolean flag) {
    public Unit { Validate.notBlank(name); }
    public Unit(String name, int size) { this(name, size, false); }
}
public record Plain(String name, int size) {}
public record Pair(String name, int n) {
    public Pair { Mark.pair(name); }
    public Pair(int n, String name) { this(name, n); }
    public Pair(String name, long n) { this(name, (int) n); }
}
Money money()          { return new Money("JPY", 100L); }
Unit canonicalUnit()   { return new Unit("a", 1, true); }
Unit shortUnit()       { return new Unit("b", 2); }
Plain plain()          { return new Plain("p", 3); }
Pair longPair()        { return new Pair("k", 3L); }
```

- つなぐ辺：`money` → `Money#<init>(java.lang.String,long)`（コンパクトコンストラクタ。1）、`Money#<init>(java.lang.String,long)` → `Validate#nonNegative(long)`。
- つなぐ辺：`canonicalUnit` → `Unit#<init>(java.lang.String,int,boolean)`、`shortUnit` → `Unit#<init>(java.lang.String,int)`、`Unit#<init>(java.lang.String,int)` → `Unit#<init>(java.lang.String,int,boolean)`（`this(...)`）。
- つなぐ辺：`plain` → `Plain#<init>(java.lang.String,int)`（合成の正準コンストラクタ）。
- つなぐ辺：`longPair` → `Pair#<init>(java.lang.String,long)` だけ。コンパクトコンストラクタへはつながない。

成分の型の書き方は構造の解析のシグネチャと同じ（型を消した FQCN、型変数は上限か `java.lang.Object`、可変長の引数は配列、入れ子の型は `$`）とする。例：`record Bag<T>(List<T> items, T first, Holder.Tag tag, int[] sizes, String... labels)` のコンパクトコンストラクタは `Bag#<init>(java.util.List,java.lang.Object,p.Holder$Tag,int[],java.lang.String[])`。

部品が選んだのがソースの型のコンストラクタなのに、ソースのシグネチャ（合成のものを含む）に結び付けられないときは、外部の呼び出しに数えず、`NOT_IN_SOURCE` の未解決とする。理由の種類は足さず、診断の文を `NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): <式>` とする。ソースのコンストラクタの呼び出しが黙って外部の呼び出しに紛れないようにするためである。

### 9.6.2 enum・record の this(...)

JavaParser は `this(...)` の呼び出し先を、いちばん近くで囲むクラス（`ClassOrInterfaceDeclaration`）のコンストラクタから探す。そのため、クラスの中に入れ子になった record・enum の `this(...)` を、外側のクラスの引数の合うコンストラクタ（合成の既定のコンストラクタを含む）に誤って解決する。いちばん近くで囲む型の宣言がクラスでない（record か enum）ときは部品を使わず、自前の解決（9.4。その型のコンストラクタから、引数の型の合うものだけを選ぶ）に任せる。record と enum のコンストラクタは `super(...)` を書けないので、`super(...)` はクラスの中だけで扱う。

- 自前の解決で引数の型が決まらず解決できなければ未解決とし、誤った辺を作らない。
- 次の形の `this(...)` と `new` は、その型自身のコンストラクタへの辺とする：最上位の enum、クラス・record・インターフェース・enum の中の enum、クラスの中の record の中の enum、record・enum の中の record、enum の中のクラス。引数の数が同じコンストラクタが複数あれば、型の合うものだけに辺を作る。
- 返ったコンストラクタの型を見て捨てる案は採らない（捨てた後の呼び出し先が残らない）。

```java
public class Outer {
    public Outer(String name) { Mark.outer(name); }
    public Outer(String name, int rank) { Mark.outer(name); }
    public enum Color {
        RED("r"), GREEN("g", 1);
        Color(String name) { this(name, 0); }
        Color(String name, int rank) { Mark.color(name); }
    }
}
```

- つなぐ辺：`Outer$Color#<clinit>()` → `Outer$Color#<init>(java.lang.String)`、→ `Outer$Color#<init>(java.lang.String,int)`（定数の作成）。
- つなぐ辺：`Outer$Color#<init>(java.lang.String)` → `Outer$Color#<init>(java.lang.String,int)`（`this(name, 0)`）。
- つながない辺：`Outer$Color#<init>(java.lang.String)` → `Outer#<init>(java.lang.String,int)`。

```java
public record Shell(String name, int n) {
    public Shell(String name) { this(name, 0); }
    public record Core(String name, int n) {
        public Core { Mark.core(name); }
        public Core(String name) { this(name, 0); }
    }
}
```

- つなぐ辺：`Shell$Core#<init>(java.lang.String)` → `Shell$Core#<init>(java.lang.String,int)`、`Shell#<init>(java.lang.String)` → `Shell#<init>(java.lang.String,int)`。
- つながない辺：`Shell$Core#<init>(java.lang.String)` → `Shell#<init>(java.lang.String,int)`。

### 9.6.3 ローカルの型

メソッドの中で宣言するローカルのクラス・record（とその中に入れ子になった型）は、構造の解析では型として記録せず、その行と中の呼び出しは囲むメソッドのものになる（9.2.2）。そのため、次の呼び出しは辺を作らず、外部の呼び出しにも未解決にも数えない（どれも debug のログを残す）。名前のある型（入れ子の型を含む）は、9.6 の表のとおりに扱う。

- ソースの中のローカルの型・無名クラスが宣言するメソッド・コンストラクタへの呼び出し（宣言の位置のない暗黙のメンバー、たとえばローカルの record の正準コンストラクタを含む）。
- ローカルの record の中の `this(...)`。自前の解決に任せると、囲む名前のある型のコンストラクタに誤って当てるため、解決しない。

```java
public class Locals {
    public Locals(String name, int n) { ... }
    public static void points() {
        record Point(String name, int n) {
            Point { Mark.point(name); }
            Point(String name) { this(name, 0); }
        }
        new Point("p", 1);
        new Point("q");
    }
}
```

- つなぐ辺：`Locals#points()` → `Mark#point(java.lang.String)`（ローカルの record の中の呼び出しは囲むメソッドから）。
- つながない辺：`Locals#points()` → `Locals#<init>(java.lang.String,int)`（`this(name, 0)` を囲むクラスのコンストラクタに当てない）。`new Point(...)` も辺・未解決・外部の呼び出しのどれにもならない。

### 9.6.4 書かれていない super()

- 書かれたコンストラクタのうち最初の文が `this(...)`・`super(...)` でないものと、クラスの合成の既定のコンストラクタから、ソースにある親のクラスの引数なしのコンストラクタ（書かれたものか合成のもの）への呼び出し箇所を記録する。
- 親がソースにない（`Object`・JDK・依存 JAR のクラス）、親に引数なしのコンストラクタがない、enum・record（暗黙の親）のときは記録しない。未解決にも外部の呼び出しにも数えない。
- 親のクラスは、`extends` に書いた型がソースのクラスのときだけとする。

```java
class Parent { Parent() {} }
class Child extends Parent { Child() {} }
class Kid extends Parent {}
class Grand extends Kid { Grand(int a) { super(); } }
class Ext extends java.util.ArrayList<String> { Ext() {} }
```

- つなぐ辺：`Child#<init>()` → `Parent#<init>()`（位置はコンストラクタの宣言）、`Kid#<init>()`（合成）→ `Parent#<init>()`（位置はクラスの宣言）。
- `Grand` の `super()` は書かれた `super(...)` として扱い、`Grand#<init>(int)` → `Kid#<init>()`（合成）。
- つながない辺：`Ext#<init>()` から `ArrayList` のコンストラクタへは何も記録しない。

### 9.6.5 enum 定数の作成

- enum 定数 `A(1)`（本体を持つ定数 `A("a") { ... }` を含む）は、enum の `E#<clinit>()` から、引数の数が合う enum のコンストラクタへの呼び出しとする。ちょうど 1 つならそれ、0 か 2 以上なら `AMBIGUOUS` の未解決にする。
- 書かれたコンストラクタがなく、引数が 0 なら合成の既定のコンストラクタへの呼び出しとする。引数があれば何も記録しない。
- 定数の引数の中の呼び出しも `E#<clinit>()` からの呼び出しとする。

```java
public enum Top {
    ALPHA("a"), BETA("b", 2), GAMMA;
    Top(String name) { this(name, 0); }
    Top(String name, int rank) { Mark.top(name); }
    Top() { this("default"); }
}
```

- つなぐ辺：`Top#<clinit>()` → `Top#<init>(java.lang.String)`、→ `Top#<init>(java.lang.String,int)`、→ `Top#<init>()`。
- つなぐ辺：`Top#<init>(java.lang.String)` → `Top#<init>(java.lang.String,int)`、`Top#<init>()` → `Top#<init>(java.lang.String)`。

## 9.7 try-with-resources の暗黙の close()

try-with-resources の資源ごとに、資源の静的な型の引数のない `close()` への呼び出しを 1 つ記録する。

- 資源が複数なら、資源ごとに別の呼び出し箇所にする。catch・finally の有無と閉じる順は関係しない。
- 呼び出し元は資源を囲むメソッドとする（ラムダ・無名クラス・ローカルクラスの中なら、その囲むメソッド。9.2.2）。
- 位置は資源の節の始まり（JavaParser の節の begin。`final`・注釈などの修飾子を含む）とする。`try (r)`・`try (this.f)` なら式の始まり。
- 資源の静的な型：宣言の形なら宣言の型、`var` なら初期化の式の型、`try (r)`・`try (this.f)` なら式の型。型変数なら型を消した後の型（範囲の型。なければ `java.lang.Object`）。
- 型と `close()` は型の解決の部品で決め、その後は書かれた `r.close()` と同じ規則で扱う（資源を受け手にした仮想の呼び出し）。
  - `close()` がソースの宣言なら 9.5.3 の広げ（final のクラスなら広げない。抽象メソッドなら宣言への辺も）。
  - `close()` がソースの外の宣言（JDK・依存 JAR）なら、ソースの子の型の上書きがあればその上書きへの辺（9.5.4）、なければ外部の呼び出し（9.9）。
- 決められないとき：
  - 資源の型が参照の型でなければ `RECEIVER_UNKNOWN`。
  - 資源の型に引数のない `close()` が見つからなければ `NOT_IN_SOURCE`。
  - 部品が `UnsolvedSymbolException` を投げたら `NOT_IN_SOURCE`（型の重なりで決められなければ `AMBIGUOUS`）。
  - ほかの実行時の例外・`StackOverflowError` は `RESOLVER_ERROR`。

採らなかった案：資源の型がソースの型のときだけ辺を作り、ほかは何も記録しない案（JDK の型を親に持つソースの資源の `close()` に到達しない）。

```java
public class Res implements AutoCloseable {
    @Override public void close() { Util.after(); }
}
void go() throws Exception {
    try (Res r = new Res()) { Util.work(); }                 // 4 行目
}
```

- つなぐ辺：`p.Use#go()` → `p.Res#close()`（`p/Use.java:4:14`、1）。`new Res()`（`4:22`）とは別の呼び出し箇所。`p.Res#close()` → `p.Util#after()` もつながる。

```java
try (final Res a = new Res(); @SuppressWarnings("all") Res b = new Res()) { ... }   // 4 行目
```

- つなぐ辺：→ `p.Res#close()`（`4:14`。`final` の位置）、→ `p.Res#close()`（`4:39`。注釈の位置）。

```java
public class Base implements AutoCloseable { public void close() {} }
public class Sub extends Base { @Override public void close() {} }
public class MyStream extends InputStream { public int read() {...} @Override public void close() {} }
public final class Sealed implements AutoCloseable { public void close() {} }
public interface Conn extends AutoCloseable { @Override void close(); }
public class SqlConn implements Conn { public void close() {} }
void go() throws Exception {
    try (Base b = new Sub()) { ... }
    try (InputStream in = new MyStream()) { ... }
    try (Sealed s = new Sealed()) { ... }
    try (Conn c = new SqlConn()) { ... }
}
```

- つなぐ辺：`Base` の資源 → `p.Base#close()`、→ `p.Sub#close()`（2）。
- つなぐ辺：`InputStream` の資源 → `p.MyStream#close()`（1。JDK の `close()` をソースの子の型の上書きへ広げる）。
- つなぐ辺：`Sealed` の資源 → `p.Sealed#close()`（1。final のクラスは広げない）。
- つなぐ辺：`Conn` の資源 → `p.Conn#close()`、→ `p.SqlConn#close()`（2。抽象メソッドの宣言と実装）。

```java
try (StringReader r = new StringReader("x")) {}
void go(org.missing.Thing source) throws Exception { try (Thing t = source) { ... } }
```

- `StringReader#close()` は外部の呼び出しとして 1 つ数える（辺にも未解決にもならない）。
- `Thing t = source` は `NOT_IN_SOURCE` の未解決（式の文は `Thing t = source`）。

## 9.8 メソッド参照とラムダ

- ラムダ式・無名クラス・メソッド参照の中の呼び出しは、それを囲むメソッドからの呼び出しとし（9.2.2）、到達が途切れないようにする。ラムダそのものは呼び出し箇所にならない。
- `X::m` などのメソッド参照は、型の解決の部品が受け取る関数型から参照先を 1 つに決める。決まればメソッドの呼び出しと同じ扱い（9.5 の広げと宣言への辺を含む。`super::m` は広げない）。
- 決まらなければ、型の重なり（9.3.1）があるか、受け手が分かる（`this`・`super`・型の式・ソースの型の名前）なら `AMBIGUOUS`、そうでなければ `RECEIVER_UNKNOWN` の未解決にする。名前だけで推測しない。
- 無名クラス・ローカルクラスのメンバーへの呼び出しは、辺も未解決も作らない（9.6.3）。無名クラスとローカルクラスの実装は上書きの呼び出し先に入れない（型として記録しないため。その中の行と呼び出しは囲むメソッドのものとしてたどられる）。

**`X::new`**：

1. 受け手が型の式でなければ `RECEIVER_UNKNOWN`。配列の型（`T[]::new`）なら何も記録しない。
2. 型を部品で決める。参照の型の宣言でなければ `RECEIVER_UNKNOWN`。見つからなければ `NOT_IN_SOURCE`（型の重なりなら `AMBIGUOUS`）。部品のほかの失敗は `RESOLVER_ERROR`。
3. JDK・依存 JAR の型なら外部の呼び出し。
4. ソースの型なら `X#<init>(...)` への呼び出しとし、その型のコンストラクタ（書かれたもの・コンパクトコンストラクタ・合成のもの）から 1 つ選ぶ。受け取る関数型のメソッドの引数（型引数を当てはめて消したもの。範囲のあるワイルドカードは範囲の型）を使い、引数の数が合うものが 1 つならそれ、複数なら引数の型が同じものが 1 つのときそれ、なければボクシングで合うものがちょうど 1 つのときそれ。関数型は部品で求め、求められなければ書かれた型（変数の宣言・キャスト）から求める。関数型が分からなければ、コンストラクタがちょうど 1 つのときに限りそれを選ぶ。
5. 決まらなければ `AMBIGUOUS`。可変長の引数のコンストラクタは選ばない（引数の数で合わせるため）。

```java
public class A { public A() { init(); } void init() {} }
public class B {}
public record Pt(int x) {}
public class C { public C(int a) {} public C(String s) {} }
void run() {
    Supplier<A> a = A::new;
    Supplier<B> b = B::new;
    Function<Integer, Pt> pt = Pt::new;
    Supplier<List<String>> list = ArrayList::new;
    Function<String, C> c = C::new;
    Stream.of(1, 2).map(C::new).toList();
    Function<Integer, String[]> array = String[]::new;
    Supplier<Missing> missing = Missing::new;      // Missing はどこにもない型
}
```

- つなぐ辺：→ `p.A#<init>()`、→ `p.B#<init>()`（合成）、→ `p.Pt#<init>(int)`（合成の正準）、→ `p.C#<init>(java.lang.String)`、→ `p.C#<init>(int)`（`Integer` をボクシングで `int` に合わせる）。`p.A#<init>()` → `p.A#init()` もつながる。
- 外部の呼び出し：`ArrayList::new`・`Stream.of`・`map`・`toList`。
- つながない辺：`String[]::new`（呼び出しではない）。`Missing::new` は `NOT_IN_SOURCE` の未解決。

```java
public void run(List<String> ids) {
    ids.forEach(id -> service.validate(id));
    ids.forEach(this::process);
}
void process(String id) {}
```

- つなぐ辺：`run` → `p.Service#validate(java.lang.String)`、`run` → `p.Batch#process(java.lang.String)`。`forEach` の 2 件は外部の呼び出し。

## 9.9 外部の呼び出し

呼び出し先が決まり、それがソースのメソッドにも合成のメソッドにも結び付かず、ソースへ広げる先（9.5.4）もないものを外部の呼び出しとする。JDK・依存 JAR のメソッドとコンストラクタ、ソースの型の暗黙のメンバー（record の成分の読み出し、enum の `values()`・`valueOf(String)` など）がこれに当たる。

- 外部の呼び出しは数えるだけで、到達には使わず、未解決にもしない。呼び出し箇所としても書かない。
- 数は式ごとに 1 とする（初期化の呼び出し元の数は掛けない）。
- 件数は出力のファイルに書かず、`--verbose` のログにだけ出す（[コマンドライン](05-cli.md)）。
- ソースの型のコンストラクタは外部の呼び出しにしない（9.6.1）。

**動的な呼び出し**：呼び出し先が次のどれかなら、ソースの外に解決できても外部の呼び出しにせず、`DYNAMIC` の未解決にする。この一覧はルールのバージョン（`rulesetVersion`。[入力の形式](06-inputs.md)）とともに固定し、一覧を変えるときはルールのバージョンを改める。

- `java.lang.reflect.Method#invoke`
- `java.lang.reflect.Constructor#newInstance`
- `java.lang.Class#newInstance`
- `java.lang.Class#forName`
- `java.lang.invoke.MethodHandle#invoke`・`#invokeExact`・`#invokeWithArguments`

```java
public class Dyn {
    private org.external.Client client;
    public void run() throws Exception {
        Class<?> type = Class.forName("a.Dyn");
        type.getMethod("run").invoke(this);
        client.send();
        Factory.create().start();      // Factory は org.external の型
    }
}
```

未解決（依存 JAR を指定しないとき）：`DYNAMIC Class.forName("a.Dyn")`、`DYNAMIC type.getMethod("run").invoke(this)`、`NOT_IN_SOURCE client.send()`、`NOT_IN_SOURCE Factory.create()`、`RECEIVER_UNKNOWN Factory.create().start()`。`type.getMethod("run")` は外部の呼び出し。

## 9.10 未解決の理由

| 理由 | 診断の重さ | 条件 |
|---|---|---|
| `NOT_IN_SOURCE` | INFO | 受け手や引数の型がソースにも JDK にも依存 JAR にもない（依存 JAR を指定しないときの外部ライブラリなど）。自前の解決で、受け手の型がソースの型でない、候補がない（暗黙のコンストラクタなど）、`super(...)` の親がない。`X::new` の型が見つからない。ソースの型のコンストラクタに解決されたがソースのシグネチャに結び付けられない。受け手の型は部品で分かるが、引数の型が見つからない |
| `AMBIGUOUS` | WARNING | 同じ FQCN の型をソースの中で 1 つに決められない。自前の解決で引数の型が分からない、または候補を 1 つに決められない。enum 定数で引数の数が合うコンストラクタが 1 つでない。メソッド参照・`X::new` を 1 つに決められない（受け手は分かる） |
| `RECEIVER_UNKNOWN` | WARNING | 受け手の型が分からない（自前の解決でも部品でも）。メソッド参照の受け手が分からない。`X::new` の受け手が型の式でない・型の宣言がない。資源の型が参照の型でない |
| `NO_IMPLEMENTATION` | WARNING | 上書きへ広げた結果、本体のある呼び出し先が 1 つもない（9.5.3 の 6 の例外を除く）。呼び出し先が抽象メソッドなら、同じ呼び出し箇所に宣言への辺もある |
| `DYNAMIC` | WARNING | 呼び出し先が 9.9 の動的な呼び出しの一覧にある |
| `RESOLVER_ERROR` | WARNING | 部品の中で `StackOverflowError` が起きた。部品が `UnsolvedSymbolException` 以外の例外を投げ、自前の解決でも決まらない。呼び出し先が決まった後の処理で部品が失敗した。受け手の型は部品で分かるのに、自前の解決では受け手が分からず、引数の型も見つかる |
| `NOT_SUPPORTED_YET` | — | 自前の解決の途中の値。最終の理由としては出さない |

理由の列挙は上の 7 つとする。`NOT_SUPPORTED_YET` は値として定義するが、最終の理由として出さないことを守る。

部品で呼び出し先が決まらなかった式の理由は、次の順で決める。

1. メソッド参照なら 9.8 のとおり（`AMBIGUOUS` か `RECEIVER_UNKNOWN`）。
2. 型の重なり（モジュールで決められない）があれば `AMBIGUOUS`。自前の解決は FQCN だけで引くので使わない。
3. `new` で合成のコンストラクタに決まれば（9.6 の表の 2 行目）、それへの呼び出し箇所。
4. 自前の解決で決まれば、それ（9.5 の広げを含む）。
5. そうでなければ：部品の例外が `UnsolvedSymbolException` 以外なら `RESOLVER_ERROR`。自前の解決の理由が `NOT_SUPPORTED_YET` なら、受け手の型が決まっていれば `NOT_IN_SOURCE`、決まっていなければ `RECEIVER_UNKNOWN`。ほかは自前の解決の理由（理由がなければ `RECEIVER_UNKNOWN`）。
6. 5 の結果が `RECEIVER_UNKNOWN` で、受け手を書いたメソッドの呼び出しで、受け手の型が部品で分かる（受け手の式の型が求まる。または受け手がメソッドの呼び出しでその宣言が決まる）なら、引数の型が 1 つでも見つからなければ `NOT_IN_SOURCE`、そうでなければ `RESOLVER_ERROR`。

型の解決を尽くしても受け手の型が分からない呼び出しは推測せず、理由をつけて未解決として記録し、到達には使わない。

```java
void run(List<Shape> shapes, StringBuilder text) {
    text.append(Lib.name());        // org.lib.Lib は見つからない型
    Lib.create().start();
}
```

- `NOT_IN_SOURCE text.append(Lib.name())`（受け手 `StringBuilder` は分かるが、引数の型が見つからない）、`NOT_IN_SOURCE Lib.name()`、`NOT_IN_SOURCE Lib.create()`、`RECEIVER_UNKNOWN Lib.create().start()`（受け手は見つからない型の戻り値で、本当に分からない）。

**記録と診断**：

- 未解決の呼び出しは呼び出し元ごとに 1 件とし、`CALL_UNRESOLVED` の診断を 1 件ずつ残す（[診断](15-diagnostics.md)）。重さは `NOT_IN_SOURCE` なら INFO、ほかは WARNING。
- 診断の文は `<理由>: <式>` とする。`RESOLVER_ERROR` で原因の例外が分かるときは `RESOLVER_ERROR(<例外のクラスの単純名>): <式>`（単純名が空なら完全な名前）とし、部品の失敗とツールの誤りによる例外を見分けられるようにする。結び付けられないソースのコンストラクタは `NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): <式>`。括弧の中の文は診断の文にだけ出し、出力の項目は増やさない。
- 式の文（`expressionText`）は構文木の字句から作る（深い式でも再帰の印字を使わない）。空白とコメントを 1 つの空白にまとめ、前後の空白を除き、約 1,000 文字で打ち切ったうえで、信頼できない入力の表示の加工（`DisplayText`。200 コードポイントまで。[機能以外の要件](16-non-functional.md)）をする。字句の範囲がなければ節の種類の名前とする。

## 9.11 解決の結果の表と上限

- 各呼び出しの式は 1 回だけ解決し、呼び出し元ごとに記録する（初期化の式を呼び出し元の数だけ解決し直さない）。
- `ResolutionCache` に「型 → 子の型の一覧」と「(始まりの型, メソッドの宣言) → 実際に動くメソッドの一覧」を、1 回の実行の間だけ貯める。同じものを二度求めないことをテストで確かめる（求めた回数を数える）。
- ソースの外のメソッドの広げの結果、ソースの外の型の親の一覧、ソースの型の親の一覧（型引数を当てはめたもの）、型の引数の当てはめも、1 回の実行の間だけ貯める。
- 型の名前の解決の結果（失敗を含む）は、強い参照で持つ自前の表を `CombinedTypeSolver` に渡して貯める。JavaParser の既定の表（`WeakHashMap`）では消えて同じ名前を解き直すためである。ソースに複数ある名前は、呼び出し元のモジュールで結果が変わるので貯めない。
- 表の大きさに上限は設けない。表は 1 回の実行の間だけ持ち、実行を終えれば手放す。実行の終わりに解決の部品の静的な表を手放す（9.3.2）。
- **並び**：呼び出し箇所は `relativePath`・`line`・`column`・`callee`・`caller` の順、未解決の呼び出しは `relativePath`・`line`・`column`・`caller` の順に、最後に並べ替える。型の解決の部品の内部の順（`HashMap` など）や JAR の中の項目の順に左右されず、同じ入力からは同じグラフを作る。

## 9.12 差し込み口 CallEdgeContributor

`Stream`・`Optional`・Spring のテンプレートやリスナーのように、型の解決だけではたどれない呼び出しを補うルールを後から足せるよう、差し込み口（`CallEdgeContributor`）を設ける。

```java
public interface CallEdgeContributor {
    List<CallSite> contribute(StructureResult structure, CallGraph graph);
}
```

- 登録は `CallGraphBuilder.create(List<CallEdgeContributor>)` で行い、登録した順に呼ぶ。`graph` には、ソースから作ったグラフに、それより前に登録した部品の結果を足したものを渡す。
- 返した呼び出し箇所のうち、呼び出し元と呼び出し先がソースのメソッド（合成を含む）で、(`callSiteId`, `caller`, `callee`) がまだないものだけを足す。
- それ以外は `CONTRIBUTION_IGNORED`（INFO）の診断にして捨てる。診断の文は `contributed call <callSiteId> <caller> -> <callee> was ignored: <理由>` とし、理由は `caller is not a source method`・`callee is not a source method`・`call site already exists` のどれか。
- 足した後も 9.11 の並びに並べ直す。
- 本番の構成では `CallEdgeContributor` を 1 つも登録しない（`CallGraphBuilder.create(List.of())`）。したがって `CONTRIBUTION_IGNORED` は出ない。差し込み口はテストで確かめる。

## 9.13 扱わない形と限界

次の形は扱わず、上の規則のとおりの結果になる。利用者向けの説明（README・読み方ガイド）にも書く。

- **enum 定数の本体の型**：本体の型（`E$C`）のメンバーから enum の `E#<clinit>()` への辺はつながない（[到達](10-reach.md) の `<clinit>` への辺は、`<clinit>()` を持つ型のメンバーだけ）。
- **`Object` の受け手**：`Object` の型でしか呼ばれない上書きは未到達になる（9.5.4）。
- **JDK の版**：JDK の型は実行中の JDK 25 の API で解決する。解析対象が古い Java の版でも、JDK 25 にあるメソッドとして扱う。
- **基本の型を広げる変換**：自前の解決は `int` → `long` などを扱わず `AMBIGUOUS` にする。`Type::new` は可変長の引数のコンストラクタを選ばない。
- **record の暗黙の読み出し**：record の成分の読み出しは合成しないので、それがインターフェースのメソッドを実装していても（sealed interface の `Node#line()` を record の成分 `line` が実装するなど）、ソースに実装のメソッドがないものとして扱い、宣言への辺と `NO_IMPLEMENTATION` を記録する。
- **部品が扱えない形**：選んだ JavaParser の symbol solver が扱えない形は `RESOLVER_ERROR` として残る。例：`ResolvedLambdaConstraintType` になる型の推論、ラムダの本体や `switch` の `yield` の中の式、`Comparator.comparing(...).thenComparing(...)` のような長い連鎖の型の推論、型変数を含むメソッド参照、`MethodAmbiguityException`、部品の中の `ConcurrentModificationException`、条件演算子を引数にする呼び出し。
- **ラムダの引数の型の推論**：推論できないとき、その引数を受け手にする呼び出しは `RECEIVER_UNKNOWN`、ラムダの中の `new` は `NOT_IN_SOURCE` の未解決になる。メソッド参照の関数型が決まらないときは `AMBIGUOUS` になる。
- **ローカルの enum**：メソッドの中で宣言した enum は構文解析できず、そのファイルは解析できない（[プロジェクトの走査と行の計測](07-scan-and-measure.md)）。
