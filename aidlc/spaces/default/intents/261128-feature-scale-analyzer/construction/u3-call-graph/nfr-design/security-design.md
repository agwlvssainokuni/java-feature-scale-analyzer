# Security Design — u3-call-graph（到達解析②の完成）

上流の成果物：`construction/u3-call-graph/nfr-requirements/security-requirements.md`（NFR5.1・NFR5.3〜NFR5.5・NFR9.6〜NFR9.8・NFR10.7・NFR1.1〜NFR1.3・NFR3.1）・`tech-stack-decisions.md`、`construction/u3-call-graph/functional-design/functional-spec.md`（WF1・WF2）・`rules.md`、`inception/contract-design/contract-summary.md`（C3・C7）。部品の置き場所は `logical-components.md`。

## 1. 型の解決の部品の組み立て（NFR5.3〜NFR5.5、BR1.1）

`cherry.fsa.callgraph.TypeResolution` が、1回の実行に1つだけ `CombinedTypeSolver` を作ります。入れる順は次のとおりです。

1. **ソースの型**：u2 の `ParsedSources` が持つ構文木から型を引く自前の `TypeSolver`（`SourceTypeSolver`）。JavaParser の `JavaParserTypeSolver` はディレクトリを読み直すので使わない（構文木を作り直さない。NFR1.3）。同じ FQCN が複数あるときは BR1.3 のとおり。
2. **JDK の型**：`ReflectionTypeSolver(true)` を包む `JdkModuleTypeSolver`。見つけたクラスの `Class.getModule()` が名前付きで、起動時の層（`ModuleLayer.boot()`）にあり、名前が `java.` か `jdk.` で始まるときだけ返す。それ以外（ツール自身のクラスパスの `javax.*`・Spring・Jackson など）は「見つからない」とする（NFR5.4）。
3. **依存 JAR の型**：`JarInspector`（2）が通した JAR ごとに `JarTypeSolver` を1つ。JAR はクラスファイルのバイト列として javassist で読むだけで、クラスローダーには読み込まない（NFR5.3）。マニフェストの Class-Path は辿らない（`JarTypeSolver` は辿らないことを、Class-Path を持つ JAR のテストで確かめる。NFR5.5）。

使わないもの（ArchUnit で禁じる）：`ClassLoaderTypeSolver`、`java.net.URLClassLoader`、`Class.forName` に利用者の JAR を渡すこと、`com.google.common.net`、`com.google.common.io.Resources`。u1 の `java.net` の禁止はそのまま。

## 2. 依存 JAR の事前の確かめ（NFR9.6・NFR9.7）

`cherry.fsa.callgraph.JarInspector.inspect(Path)` が、型の解決の部品に渡す前に JAR を1本ずつ確かめます。

- `ZipInputStream` で項目を順に流し読みし、実際に展開したバイト数を数える（中央ディレクトリの大きさは見ない）。1つの項目が 64 MB、項目の数が 100,000、展開後の合計が 1 GB を超えた時点で読むのをやめ、その JAR を使わない（CLASSPATH_ENTRY_SKIPPED の警告。理由に超えた上限を書く）。
- zip として読めない・権限がない JAR も同じ警告にして使わない。
- 本数と合計の大きさの上限（1,000 本・4 GB）は、u4 の `ClasspathExpander` が設定を決める段階で確かめ、超えれば入力の誤り（終了コード 1）にする（この Unit で `ClasspathExpander` に足す）。
- 確かめた後でも、型の解決の途中で javassist が壊れたクラスファイルに出会えば、その型を「見つからない」として扱う（例外は式ごとに捕まえる。4）。

## 3. 構文木の走査と型の解決をどのスレッドで行うか（NFR9.8）

- グラフ作り（構文木の走査・型の解決・上書きの判定）は、すべて `ParsedSources.onParserThread(...)`（u2 で作った、スタック 64 MB の専用スレッド）の上で行う。
- 構文木の走査は再帰を使わない。JavaParser の `Node.walk(TreeTraversal.PREORDER, ...)`（内部は明示のスタックで回る）で呼び出しの式を集める。u1 の `SourceOnlyCallGraphBuilder$Collector.visit` の再帰はやめる（u2 のコードのレビューの Major：30,000 項の連結式で StackOverflowError になり、実行全体が終了コード 3 で止まった）。
- 型の解決の部品の中の再帰（深い式）で StackOverflowError が起きたら、その式を RESOLVER_ERROR にして続ける（BR6.1）。OutOfMemoryError などは捕まえない。

## 4. 例外の扱い（BR6.1、C7）

| 起きること | 扱い |
|---|---|
| 型の解決の部品の `UnsolvedSymbolException`・`UnsupportedOperationException`・`IllegalStateException`・そのほかの `RuntimeException` | 式ごとに捕まえて u1 の自前の解決へ。決まらなければ RESOLVER_ERROR（例外の型の名前を理由の文に入れる） |
| 部品の中の `StackOverflowError` | その式を RESOLVER_ERROR |
| JAR の読み込みの失敗 | 2 のとおり CLASSPATH_ENTRY_SKIPPED |
| `OutOfMemoryError`・不変条件の破れ | 捕まえない（`FsaInternalException`、終了コード 3） |

## 5. 性能（NFR1.1〜NFR1.3、BR10.1）

- **貯める表**：`ResolutionCache` が、型の名前 → 解決の結果（失敗も「失敗」として貯める）、メソッドの宣言 → 子の型の実装の一覧、を持つ。同じ式は1回だけ解決する。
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
