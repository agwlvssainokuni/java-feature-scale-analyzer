# Security Design — u3-call-graph（到達解析②の完成）

上流の成果物：`construction/u3-call-graph/nfr-requirements/security-requirements.md`（NFR5.1・NFR5.3〜NFR5.5・NFR9.6〜NFR9.8・NFR10.7・NFR1.1〜NFR1.3・NFR3.1）・`tech-stack-decisions.md`、`construction/u3-call-graph/functional-design/functional-spec.md`（WF1・WF2）・`rules.md`、`inception/contract-design/contract-summary.md`（C3・C7）。部品の置き場所は `logical-components.md`。

## 1. 型の解決の部品の組み立て（NFR5.3〜NFR5.5、BR1.1）

`cherry.fsa.callgraph.TypeResolution` が、1回の実行に1つだけ `CombinedTypeSolver` を作ります。入れる順は次のとおりです。

1. **ソースの型**：u2 の `ParsedSources` が持つ構文木から型を引く自前の `TypeSolver`（`SourceTypeSolver`）。JavaParser の `JavaParserTypeSolver` はディレクトリを読み直すので使わない（構文木を作り直さない。NFR1.3）。同じ FQCN が複数あるときは BR1.3 のとおり。
2. **JDK の型**：`ReflectionTypeSolver(Predicate<String>)` に、自前の述語 `JdkModulePredicate` を渡す。述語は、型の名前のパッケージを持つモジュールを `ModuleLayer.boot().modules()` から探し（`Module.getPackages()`。クラスは読み込まない）、名前が `java.` か `jdk.` で始まるモジュールのときだけ通す。ツール自身のクラスパスの `javax.*`（無名のモジュール）・Spring・Jackson などは通らない（NFR5.4）。`ClassLoaderTypeSolver` は述語を完全な名前（例：`java.util.Map.Entry`）で最初に呼び、false なら入れ子の型を探さずに未解決で返すため、述語は名前を末尾から1つずつ削ってパッケージの候補を作り（`java.util.Map` → `java.util`）、どれかが JDK のモジュールのパッケージなら通す（入れ子の JDK の型 `java.util.Map.Entry` が解決されることをテストで確かめる）。述語を渡す形なので、`ReflectionTypeSolver` の親（`getRoot()`）と `tryToSolveTypeInModule` も同じ絞り込みを通る（包みのクラスを作らない）。
3. **依存 JAR の型**：`JarInspector`（2）が通した JAR ごとに `JarTypeSolver` を1つ作り、`SafeJarTypeSolver` で包む。JAR はクラスファイルのバイト列として javassist で読むだけで、クラスローダーには読み込まない（NFR5.3）。マニフェストの Class-Path は辿らない（`JarTypeSolver` は辿らないことを、Class-Path を持つ JAR のテストで確かめる。NFR5.5）。
   - `SafeJarTypeSolver` は、内側の `JarTypeSolver` が投げた実行時の例外（壊れたクラスファイル、読めなくなった JAR など）を「見つからない」（`SymbolReference.unsolved()`）に変え、その JAR とクラスの名前を1回だけ CLASSPATH_ENTRY_SKIPPED の警告（理由つき）に記録する。これで `CombinedTypeSolver`（既定の例外の扱いは投げ直す）が後ろの JAR を探し続け、「見つからない」を自分の表（`InMemoryCache`）に貯める（二度試さない。NFR1.3）。
4. **JAR を開いたままにしない**：javassist の `ClassPool.cacheOpenedJarFile`（static、既定は true で、JDK が開いた JAR を共有の表に持ち続ける）を、`TypeResolution` を初めて作るときに1回だけ false にする。クラスファイルを読むたびに JAR を開いて閉じるので、開いたままのファイルの数は JAR の本数によらず抑えられる（macOS の既定の上限 256 に触れない）。この設定は処理全体に効くが、ツールの中で javassist を使うのは型の解決だけなので影響はない（理由をコードのコメントに書く）。`JarTypeSolver` には閉じる手段がないため、閉じる処理はこの設定に任せる。
5. **解決の呼び出し方**：`JavaParserFacade.get(combinedTypeSolver)` を直接使う。u2 の構文木に `JavaSymbolSolver.inject` はしない（共有の構文木に `setData` しない。u2 の読み取り専用の前提を守る）。グラフ作りが終わったら `JavaParserFacade.clearInstances()` を呼び、型の解決の部品ごとの静的な表を手放す（同じ JVM で2回目の解析をするテストでも結果が混ざらない）。

使わないもの（ArchUnit で禁じる）：`ClassLoaderTypeSolver`、`java.net.URLClassLoader`、`cherry.fsa.callgraph` の中での `Class.forName` と `ClassLoader.loadClass`、`JavaSymbolSolver.inject`、`com.google.common.net`、`com.google.common.io.Resources`。u1 の `java.net` の禁止はそのまま。

## 2. 依存 JAR の事前の確かめ（NFR9.6・NFR9.7）

`cherry.fsa.callgraph.JarInspector.inspect(Path)` が、型の解決の部品に渡す前に JAR を1本ずつ確かめます。

- 実際にクラスを読む `JarTypeSolver`（javassist の `JarClassPath`）と同じ見方で数える：`java.util.jar.JarFile` で中央ディレクトリを開き、(1) 項目の数が 100,000 を超えれば使わない、(2) 各項目を `getInputStream` で読んで実際に展開したバイト数を数え、1つの項目が 64 MB、合計が 1 GB を超えた時点で読むのをやめて使わない（中央ディレクトリに書かれた大きさは信じない）。
- 中央ディレクトリの複数の項目が同じ展開データを指す重なり型の zip bomb も、(2) で項目ごとに読んだバイト数を合計するので、合計の上限 1 GB で止まる（重なりそのものを見分ける必要はない）。
- 使わない JAR は CLASSPATH_ENTRY_SKIPPED の警告にする（理由に超えた上限を書く）。zip として読めない・権限がない JAR も同じ。
- 本数と合計の大きさの上限（1,000 本・4 GB）は、u4 の `ClasspathExpander` が設定を決める段階で確かめ、超えれば入力の誤り（終了コード 1）にする（この Unit で `ClasspathExpander` に足す）。
- 確かめた後でも、型の解決の途中で javassist が壊れたクラスファイルに出会ったときは、1 の 3 の `SafeJarTypeSolver` がその型を「見つからない」にする（式の未解決にはしない。理由は CLASSPATH_ENTRY_SKIPPED の警告に残る）。
- テスト：重なり型の zip と、中央ディレクトリの大きさを偽装した zip をテストの中で作り、使われないことを確かめる。壊れたクラスを持つ JAR の後ろに、同じ名前の正常なクラスを持つ JAR を置き、後ろの JAR のクラスで解決されることを確かめる。

## 3. 構文木の走査と型の解決をどのスレッドで行うか（NFR9.8）

- グラフ作り（構文木の走査・型の解決・上書きの判定）は、すべて `ParsedSources.onParserThread(...)`（u2 で作った、スタック 64 MB の専用スレッド）の上で行う。
- 構文木の走査は再帰を使わない。JavaParser の `Node.walk(TreeTraversal.PREORDER, ...)`（内部は明示のスタックで回る）で呼び出しの式を集める。u1 の `SourceOnlyCallGraphBuilder$Collector.visit` の再帰はやめる（u2 のコードのレビューの Major：30,000 項の連結式で StackOverflowError になり、実行全体が終了コード 3 で止まった）。
- 型の解決の部品の中の再帰（深い式）で StackOverflowError が起きたら、その式を RESOLVER_ERROR にして続ける（BR6.1）。OutOfMemoryError などは捕まえない。

## 4. 例外の扱い（BR6.1、C7）

| 起きること | 扱い |
|---|---|
| 型の解決の部品の `UnsolvedSymbolException`・`UnsupportedOperationException`・`IllegalStateException`・そのほかの `RuntimeException` | 式ごとに捕まえて u1 の自前の解決へ。決まらなければ RESOLVER_ERROR（例外の型の名前を理由の文に入れる） |
| 部品の中の `StackOverflowError` | その式を RESOLVER_ERROR |
| JAR の読み込みの失敗（事前の確かめ） | 2 のとおり、その JAR を使わずに CLASSPATH_ENTRY_SKIPPED |
| 型を探すとき（`tryToSolveType` の中）の、依存 JAR の中の壊れたクラスファイル | 1 の 3 の `SafeJarTypeSolver` が「見つからない」に変える（式の未解決にはしない。CLASSPATH_ENTRY_SKIPPED を1回記録） |
| 型を受け取った後（メソッドや親の型を読むとき）に遅れて出る、壊れたクラスファイルの例外 | `SafeJarTypeSolver` では包めないので、上の「型の解決の部品の例外」と同じく式ごとに捕まえ、自前の解決でも決まらなければ RESOLVER_ERROR |
| `OutOfMemoryError`・不変条件の破れ | 捕まえない（`FsaInternalException`、終了コード 3） |

## 5. 性能（NFR1.1〜NFR1.3、BR10.1）

- **貯める表**：型の名前の解決の結果（失敗を含む）は、`CombinedTypeSolver` が持つ表（`InMemoryCache`）にそのまま任せ、自前では持たない。`ResolutionCache` が持つのは、メソッドの宣言 → 子の型の実装の一覧（BR4.1）と、型 → 子の型の一覧だけ。各呼び出しの式は、走査で1回だけ解決する（同じ式を二度解決しない）。NFR1.3 の単体のテストは、同じメソッドの宣言に対する上書きの一覧を求める回数と、同じ型の名前で内側の解決の部品が呼ばれる回数（数える包みをテストで差し込む）を数える。
- **JAR のクラス**：javassist の `ClassPool` は、解決に要ったクラスだけを読み込む（前もって全クラスを読まない）。JAR の中のクラス名の一覧だけは最初に作る（`JarTypeSolver` の作り）。
- **グラフ**：`CallGraph` の作成後、`ReachabilityAnalyzer` は「呼び出し元 → CallSite」と「呼び出し先 → CallSite」の2つの対応表を1回だけ作り、全機能で使い回す。
- **測り方**：Build and Test で、約10万行の公開 OSS に対して `-Xmx4g` で `analyze` を動かし、グラフ作り 6 分・到達 1 分・全体 10 分の目安と比べる。超えたら、型の解決の結果の貯め方と、ソースの型の引き方を見直す。

## 6. 値の加工と再現性（NFR10.7・NFR3.1）

- 未解決の `expressionText` と、診断の文に入れるソースの断片・型の名前は、`DisplayText.quote` を通す（u4 のとおり）。
- 結果の並びは BR9.1 のとおりに最後に並べ替える。型の解決の部品の内部の順（`HashMap` など）や、JAR の中の項目の順に左右されないようにする。同じ FQCN のクラスが複数の JAR にあれば、`--classpath` の並びで最初の JAR のものを使う（`CombinedTypeSolver` に入れる順で決まる）。

## 要件との対応

| 要件 | 設計 |
|---|---|
| NFR5.1 | 1（ネットワークの API の禁止、Class-Path を辿らない） |
| NFR5.3 | 1 の 3（クラスローダーに読み込まない）、ArchUnit |
| NFR5.4 | 1 の 2（JdkModuleTypeSolver） |
| NFR5.5 | 1 の 3（Class-Path を辿らない） |
| NFR9.6 | 2（読めない JAR） |
| NFR9.7 | 2（流し読みで数える、本数と合計の上限） |
| NFR9.8 | 3（専用スレッド、再帰を使わない走査）、4 |
| NFR10.7 | 6 |
| NFR1.1 | 5（測り方） |
| NFR1.2 | 5（JAR のクラスは要るものだけ） |
| NFR1.3 | 5（ResolutionCache） |
| NFR3.1 | 6 |
