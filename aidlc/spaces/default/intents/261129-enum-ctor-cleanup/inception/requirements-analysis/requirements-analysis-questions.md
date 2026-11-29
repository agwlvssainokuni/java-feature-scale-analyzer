# Requirements Analysis の質問 — enum の this(...) の修正と互換のコードの片づけ（bugfix）

元の依頼：クラスの中に入れ子になった enum の `this(...)` が外側のクラスのコンストラクタに誤って解決されるのを直し、再発を防ぐテストを足す。ローカルの enum は README の既知の限界に書く。あわせて、`src/main` から呼ばれない互換用のコンストラクタ・メソッドを片づける。サンプルを計測し直して v0.1.3 として出す。

調べ（`inception/reverse-engineering/developer-scan.md`、コードの資料の `code-quality-assessment.md`）で分かったこと：enum の誤りは `SymbolSolverCallGraphBuilder.java` 657〜659 行（record だけ型の解決の部品を飛ばしている）。片づけの候補は developer-scan.md の表のとおり。

### Q1. enum の `this(...)` はどう直しますか？

A. 0.1.2 の record と同じく、`this(...)` をいちばん近くで囲む型がクラス（`ClassOrInterfaceDeclaration`）でない（record か enum）ときは、型の解決の部品を使わず、自前の解決に任せる
B. 部品が返したコンストラクタの宣言した型が、`this(...)` を囲む型と違えば捨てて、自前の解決に回す
X. Other (please specify)

AI の推奨：**A**。理由：0.1.2 で record を直したのと同じ形で、変える範囲が小さい。部品が enum の `this(...)` を正しく解決していた形はもともとないので、悪くなる形がない。

[Answer]: A

### Q2. 互換のコードの片づけは、どこまで行いますか？

A. 推奨の範囲：`src/main` から呼ばれない互換用のコンストラクタ 8 つ（`EffectiveSettings`・`MethodUnit`・`AllocationResult`・`ReportModel`・`FileLineProfile`・`Module`・`FeatureReach`・`CallGraph` の引数の少ない形）、`RunStore#writeIntermediate` の 7 引数の形、`Reconciliation#of` の 1 引数の形、`FeatureTotals#zero`、`DisplayRounding#display`、`CallGraphBuilder#create()` の引数なしの形、本当に使われない 3 つ（`SyntheticMethods#contains`・`ParsedSources#enclosingTypeName`・`AnnotationCatalog#isSourceAnnotation`）を消し、テストを新しい形に書き換える（約 40 か所）。`ClasspathSpec#empty`・`ScanRequest#of` はテストの側の補助へ移す（約 40 か所）。`ParsedSources#empty`・`ParserThread#isParserThread`・`ResolutionCache` の計器は、テストの手段なので残す
B. A のうち、テストの側の補助へ移す 2 つ（`ClasspathSpec#empty`・`ScanRequest#of`）は残す（書き換えは約 40 か所で済む）
C. 本当に使われない 3 つだけを消す（テストの書き換えなし）
X. Other (please specify)

AI の推奨：**B**。理由：自己計測の未到達に効くのは互換のコンストラクタとメソッドで、A と B で未到達の減り方はほぼ同じ。`ClasspathSpec#empty`・`ScanRequest#of` は短い作り方の補助で、テストの 30 か所以上を書き換えるほどの得がない。

[Answer]: B

### Q3. `RunStore#writeIntermediate` の 7 引数の形は、最初の作業で決めた公開の取り決め（C5）に載っている形です。消すとき、取り決めの記録はどうしますか？

A. 消して、取り決めの変更として記録する（`ArchitectureRulesTest` の注釈を直し、この作業の要件と code-summary に「C5 の `writeIntermediate` は 8 引数の形だけになる」と書く。最初の作業の記録は直さない）
B. 7 引数の形は残す（取り決めは変えない）
X. Other (please specify)

AI の推奨：**A**。理由：7 引数の形は `src/main` からもテストからも呼ばれておらず、8 引数の形がそれを含む。このツールは外から使われる部品（ライブラリ）として配っていないので、取り決めを変えても影響を受ける利用者はいない。変更の経緯は、この作業の記録に残せば追える。

[Answer]: A
