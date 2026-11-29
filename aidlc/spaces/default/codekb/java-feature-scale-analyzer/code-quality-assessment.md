# コードの品質の評価

## テスト

- 本体：`src/test/java/cherry/fsa/` に約 70 のテストのクラス（約 15,800 行）。buildSrc：`buildSrc/src/test/kotlin/cherry/fsa/notice/` に 5 クラス。`@Test` は合わせて約 556（intent guava-cve-fix の時点。その intent で `BootJarContentsTest` に guava の版の確かめを足した。その後の intent symbol-resolver-fix・record-ctor-edges で callgraph のテストが増えている。全体の数は数え直していない）。
- 種類：パッケージごとの単体テスト、フィクスチャに対して CLI を実行する end-to-end テスト（`app/AnalyzeEndToEndTest`・`AllocationEndToEndTest`・`CallGraphEndToEndTest`・`InputsEndToEndTest`・`SuggestEndToEndTest`）、性能（`AllocationPerformanceTest`）、資源の使い方（`callgraph/ResourceUsageTest`）、Java 25 の構文の確かめ（`structure/JavaParserJava25ProbeTest`）、cloc との比較（`cloc/ClocComparisonTest`。CI の Linux では `FSA_REQUIRE_CLOC=true`）、JAR の中身（`packaging/BootJarContentsTest`、`bootJarTest` だけで動く）。
- callgraph のテストは 13 ファイル、2,724 行（intent symbol-resolver-fix で `RecordAndLambdaResolutionTest`・`BrokenTypeSolver`、intent record-ctor-edges（0.1.2）で `RecordConstructorEdgesTest`（292 行）・`UnmappedConstructorTypeSolver`・`CountingTypeSolver` とフィクスチャ `fixtures/callgraph/record-constructors` が増えた）。structure のテストは 3 ファイル、1,018 行。テストの構文木は本番と同じ `StructureAnalyzer.create()` で作る（`callgraph/Sources.java`）。
- record のコンストラクタへの呼び出しは、0.1.2 から `RecordConstructorEdgesTest` が確かめる（compact constructor を持つ record の `new`、委ねる書かれた形との両方、成分の型の名前、合成の正準コンストラクタ、クラス・record・enum の中の入れ子の record とローカルの record の `this(...)` と `new`、`externalCallCount` を等号で、結び付けられないソースのコンストラクタは未解決になること）。
- **enum のコンストラクタの `this(...)` を確かめるテストはない**（`thisAndNewOfARecordNestedInAnEnumResolveToTheRecord` は「enum の中の record」で、「クラスの中の enum」ではない）。下の既知の不具合はここで見逃された。
- カバレッジ：JaCoCo 0.8.16、行カバレッジ 80% を下回ると `./gradlew check` が失敗。
- 文字コード：テストの JVM に `stdout.encoding`・`stderr.encoding`・`file.encoding` を UTF-8 で渡す（Windows の CI のため）。

## 静的な確かめと設計の規則

- Error Prone 2.53.0、`-Werror -Xlint:all,-processing,-serial`（違反でビルドが失敗）。
- Spotless：palantir-java-format、ライセンスヘッダー（フィクスチャの `.java` と buildSrc の `.kt` はヘッダーだけ）、行末の空白、末尾の改行。
- `ArchitectureRulesTest`（ArchUnit 1.5.1）：契約の型だけを公開、Spring と picocli は `cli`・`app` だけ、`core`・`allocation` は純粋な Java、依存の向き、循環なし、ネットワークの API なし、解析対象を読み込まない・動かさない（`analysedCodeIsNeverLoadedOrRun`：`URLClassLoader`・`ClassLoaderTypeSolver`・`JavaSymbolSolver.inject`・Guava のネットワークまわりを禁止）、`callgraph` で名前からクラスを読み込まない、symbol-solver は `callgraph` だけ、既定の文字コードを使わない、信頼できない入力は `InputText` だけ、多態の型の扱いなし、プロセスやスクリプトを起動しない。intent symbol-resolver-fix で、構文木に SymbolResolver を付けてよいのは `callgraph.TypeResolution` だけ、という扱いになった（`TypeResolution` の Javadoc。`ArchitectureRulesTest` の中身は intent enum-ctor-cleanup でも読み直していない。`ArchitectureRulesTest.java:73-74` の注釈が契約 C5 の 7 引数の `writeIntermediate` を引いていることだけ確かめた）。

## CI/CD

- `.github/workflows/ci.yml`：push と pull request（main）で、ubuntu-24.04・macos-15・windows-2025 の `./gradlew check`、`bootJar`、`java -jar ... --version`・`--help`。テストの結果と JaCoCo の報告を保存。main への push では `dependency-submission`（依存の一覧を依存グラフへ送る。書き込みの権限はこのジョブだけ）。
- `.github/workflows/release.yml`：タグ `v*.*.*` で、タグが main の上にあることと版の一致 → 3 OS の check → JAR と SHA-256 → Releases の下書き（公開は手動）。`download-artifact` は v8.0.2、`upload-artifact` は v7.0.2（intent guava-cve-fix）。
- Actions はコミットの識別子で固定し、`persist-credentials: false`、既定の権限は読み取りだけ。
- Dependabot：gradle と github-actions を週 1 回。

## 文書

- `README.md`（日本語）・`README.en.md`：使い方、定義ファイル、出力、終了コード、既知の限界、リリースの手順、ライセンス。**ローカルの enum を含むファイルが解析できない（UNPARSED になる）ことは、「既知の限界」に書かれていない**（下の「既知の限界」）。
- 本体のクラスは日本語の Javadoc で、要件の ID を引く。
- `samples/self-analysis/`：このリポジトリ自身を解析するサンプル（intent symbol-resolver-fix で追加。最新の出力は 0.1.2 で計測し直した `output/20261129T095921Z-998c33e9/`）。

## 評価（3 段階）

| 観点 | 評価 | 根拠 |
|---|---|---|
| 命名の明快さ | good | 部品・役割が名前に表れる（`SafeJarTypeSolver`・`BoundedLineReader` など） |
| 関数の大きさ | fair | ほとんどは小さいが、`SymbolSolverCallGraphBuilder`（1,222 行）・`TypeHierarchy`（638 行）が大きい |
| 誤りの扱い | fair | 入力の誤り・整合の NG・内部エラーを終了コードで分け、続けられる問題は診断に残す。0.1.2 で、ソースの型のコンストラクタに結び付けられない解決を黙って外部の呼び出しにせず、診断つきの未解決にした（`SymbolSolverCallGraphBuilder.java:772-774`）。ただし下の enum の不具合は「解決できた」の形で誤った辺を作るので、未解決にも診断にも出ない |
| テストの存在 | fair | 全部品に単体テスト、end-to-end、設計の規則、JAR の中身。record のコンストラクタは 0.1.2 で厚くなったが、enum のコンストラクタの `this(...)` のテストがない |
| 重複 | good | jsonl・json・csv が同じ行（`ReportRows`）から書く |
| 使われないコード | fair | TODO / FIXME / HACK は 0 件。ただし本体から呼ばれない互換のコンストラクタ・作り方の補助・本当に使われないメソッドが残る（下の「技術的な負債」） |

## 既知の不具合：入れ子の enum の `this(...)` が、外側のクラスのコンストラクタへの辺になる（intent enum-ctor-cleanup）

### 症状

0.1.2 の JAR で確かめた（`build/enum-probe/`・`build/enum-probe2/`。どちらも `build/` の下の確かめ用で、リポジトリには入っていない）。

| 形 | `this(...)` の辺 | 正しいか |
|---|---|---|
| 最上位の enum（`Top(String a) { this(a, 0); }`） | `Top#<init>(String)` → `Top#<init>(String,int)` | 正しい |
| クラスの中の enum（外側の `Outer` に `(String,int)` のコンストラクタがある） | `Outer$Color#<init>(String)` → **`Outer#<init>(String,int)`** | 誤り |
| クラスの中の enum（外側のクラスはコンストラクタを書いておらず、enum は `this()`） | `DefaultOuter$E#<init>(String)` → **`DefaultOuter#<init>()`**（合成の既定のコンストラクタ） | 誤り |
| クラスの中の record の中の enum | `ClassRecordEnum$R$E#<init>(String)` → **`ClassRecordEnum#<init>(String,int)`** | 誤り |
| クラスの中の enum（外側のクラスに引数の合うコンストラクタがない） | enum 自身のコンストラクタ | 正しい |
| record・interface・enum の中の enum | enum 自身のコンストラクタ | 正しい |
| enum の中のクラスの `this(...)` | そのクラスのコンストラクタ | 正しい |
| enum 定数の作成（`RED("r")` など） | enum 自身のコンストラクタ | すべての形で正しい |

誤った辺は、外側のクラスのコンストラクタを到達させ、enum の委ねる先のコンストラクタを未到達にします。辺の向きが違うだけなので、未解決の件数にも診断にも表れません。このリポジトリ自身には `this(...)` で委ねるコンストラクタを持つ入れ子の enum がないため（`grep` で確かめた）、サンプルの自己計測の数は変わらない見込みです。

### 原因（コードと JavaParser 3.28.2 のクラスファイルで確かめたこと）

1. `SymbolSolverCallGraphBuilder.Builder#solve`（`SymbolSolverCallGraphBuilder.java:649-664`）は、`this(...)` をいちばん近くで囲む型が record のとき（`insideRecord`、667〜671 行）だけ型の解決の部品を使わずに未解決にし（657〜658 行）、それ以外は `facade.solve(invocation)`（659 行）を呼ぶ。enum の中の `this(...)` は部品へ行く。
2. `JavaParserFacade#solve(ExplicitConstructorInvocationStmt, boolean)` は `invocation.findAncestor(ClassOrInterfaceDeclaration.class)` で型を探す（`javap -c` で確かめた）。なければ `SymbolReference.unsolved()`、あってもクラスでなければ（interface）`IllegalStateException("Expected to be a class -- cannot call this() or super() within an interface.")`、クラスならその `getConstructors()` から `ConstructorResolutionLogic.findMostApplicable` で選ぶ。`EnumDeclaration` と `RecordDeclaration` は `ClassOrInterfaceDeclaration` ではないので飛ばされ、その外側のクラスが選ばれる。
3. 外側のクラスに引数の合うコンストラクタがあると「解決できた」になり、`resolved`（738〜792 行）が、そのソースの節のシグネチャ（書かれたもの、740〜748 行）か、合成の既定のコンストラクタ（757〜763 行）へ辺を作る。
4. ほかの形（最上位の enum、外側が enum か record だけ、いちばん近いクラス・インターフェースが interface、外側のクラスに合うコンストラクタがない）は、未解決か例外（346〜351 行）で自前の解決 `FallbackResolver#explicitConstructor`（`FallbackResolver.java:187-200`）へ進む。`this(...)` は `target = ownerType` で、`ownerType` は `CallSiteCollector` が型ごとに渡す `TypeUnit#fqcn()`（`CallSiteCollector.java:160-187`）なので、入れ子の enum では `p.Outer$Color` になり、`methodsByType` の鍵（`MethodUnit#declaringType`）と一致する。自前の解決は enum でも正しく当てる。ただし、すべての引数の型が分かるときだけ採用するので、引数の型が分からない `this(...)` は未解決になりうる。
5. 0.1.2（intent record-ctor-edges）で record について同じ問題を直したとき、条件を record に限ったため、enum が残った。

### 直し方の候補（選ぶのは要件の段階）

1. **（推奨）`insideRecord` を「いちばん近くで囲む型が `ClassOrInterfaceDeclaration` でない（record か enum）」に広げ、そのときは部品を使わずに自前の解決に任せる**（657〜671 行）。0.1.2 の record の直し方と同じ形で、上の表の誤りの 3 行がすべて直る。enum の `this(...)` が部品で正しく解決されていた形はもともとないので、悪くなる形はない見込み。
2. 部品の結果を確かめる：返されたコンストラクタの宣言した型が `this(...)` を囲む型と違えば捨てて自前の解決に任せる。原因に依らず外側の型への誤りを防げるが、1 より分岐が増える。
3. enum の中では、囲む `EnumDeclaration` を `resolve()` して `getConstructors()` から `ConstructorResolutionLogic.findMostApplicable` で選ぶ。部品の引数の型の推論を使えるが、部品の内部の API に寄りかかる量が多く、0.1.2 の方針と揃わない。

### 直すときに気をつけること

- 回帰のテストの候補：クラスの中の enum の `this(...)`（外側に引数の合うコンストラクタがある形と、合成の既定のコンストラクタだけの形）、クラスの中の record の中の enum、record・interface・enum の中の enum（今も正しいことの確かめ）、enum 定数の作成が変わらないこと、`externalCallCount` を等号で確かめること。
- ローカルの enum は構文解析の段階でファイル全体が UNPARSED になる（下の「既知の限界」）ので、ローカルの型の扱い（`SymbolSolverCallGraphBuilder.java:327-336` の `isLocal`）には、今は enum の分岐は要らない。

## 既知の限界：ローカルの enum があると、ファイル全体が解析できない（intent enum-ctor-cleanup）

- メソッドの中で `enum Size { ... }` を宣言したファイル（Java 16 から書ける）は、javaparser-core 3.28.2 の文法が受け付けず、`files.jsonl` で `parseStatus: UNPARSED`（`(line 5,col 14) Parse error. Found "{", expected one of "," ";" "=" "@" "["`）になる。そのファイルのすべての行が UNPARSED の枠に入る（`build/enum-probe/src/main/java/p/LocalEnum.java` で確かめた）。javaparser-core 3.28.2 には `LocalClassDeclarationStmt` と `LocalRecordDeclarationStmt` はあるが、enum を宣言の文として受ける形はない。
- ツールの側では直せない（JavaParser の版を上げるのを待つ）。README・README.en の「既知の限界」にまだ書かれていない。ローカルの interface も同じかは確かめていない。

## （修正済み・0.1.2）compact constructor を持つ record の `new` が、辺も未解決も残さずに消える（intent record-ctor-edges）

- 症状だったこと：自己計測で、本体の record のコンストラクタ 77 のうち 68 に呼び出し元の辺がなく、約 930 の code の行が `UNREACHED` に入っていた。JavaParser の `JavaParserRecordDeclaration#getConstructors()` が compact constructor を含めず、`new X(...)` を宣言の位置のない `CanonicalRecordConstructor`（`toAst()` が空）に解決し、`resolved` の最後で黙って外部の呼び出しに数えていたため。
- 直し方（0.1.2）：`resolved` で、ソースの型のコンストラクタが合成の既定のものでなければ、その record の compact constructor（`RecordDeclaration#getCompactConstructors()` の節を `parsed.signatureOf` で引く。構造の解析と名前が必ず一致する）を呼び出し先にする（`SymbolSolverCallGraphBuilder.java:764-771`、`compactConstructor` 795〜801 行）。それでも結び付けられなければ、外部の呼び出しにせず診断つきの `NOT_IN_SOURCE` の未解決にする（772〜774 行）。record の中の `this(...)` は部品を使わずに自前の解決に任せる（`insideRecord`、653〜658 行。クラスの中の入れ子の record で外側のクラスのコンストラクタに解決されていたのを防ぐ）。ローカルの record の `this(...)`・正準コンストラクタは、ローカルのクラスのメンバーと同じく辺を作らない（`isLocal`・`declaredInLocalType`、327〜336 行・750〜755 行）。回帰のテストは `RecordConstructorEdgesTest`。
- 直した後の自己計測（`samples/self-analysis/output/20261129T095921Z-998c33e9/`）：未解決の呼び出しは 91 件（`RESOLVER_ERROR` 36、`NOT_IN_SOURCE` 20、`RECEIVER_UNKNOWN` 16、`AMBIGUOUS` 15、`NO_IMPLEMENTATION` 4）。UNREACHED の枠は code 452.46・comment 955.21・blank 152.53 行で、UNREACHED のメソッドは 84（メソッドの中の code 266 行）。その中身は下の「技術的な負債」の互換のコードと、ツールが見えないだけのもの。
- 残った注意：この直し方は record に限ったため、enum の `this(...)` が残った（上の既知の不具合）。

## （修正済み・0.1.1）構文木に SymbolResolver がなく、record などの解決が失敗する（intent symbol-resolver-fix）

- 症状だったこと：自己計測で未解決の呼び出しが 2,896 件（うち `RESOLVER_ERROR` 2,261 件）、code の行の約 62% が `UNREACHED`。原因は、JavaParser symbol-solver の部品の一部が渡した TypeSolver を使わず構文木の `resolve()` を呼び、構文木に SymbolResolver がないため `IllegalStateException: Symbol resolution not configured` になっていたこと。
- 直し方：0.1.1 で、`callgraph.TypeResolution` が組み立てから `close()` までのあいだだけ、すべての CompilationUnit に同じ根の部品を使う `JavaSymbolSolver` を `Node.SYMBOL_RESOLVER_KEY` の data として付け、`close()` で外す（`TypeResolution.java` の Javadoc と `attach`・`detach`）。`resolved()` で呼び出し先が決まった後の失敗も `RESOLVER_ERROR` にし、診断に原因の例外のクラス名を出す。回帰のテストは `RecordAndLambdaResolutionTest`。

## 技術的な負債と注意

### 本体から呼ばれない互換のコードと補助のメソッド（intent enum-ctor-cleanup で洗い出した）

サンプルの UNREACHED のメソッドのうち、本体（`src/main`）から呼ばれないもの。呼び出し元は、0.1.2 の JAR を `--include-tests` で動かした解決済みの呼び出し箇所と `grep` で数えた（候補の型の `new X(...)` に未解決のものはなく、`X::new`・リフレクション・Jackson の databind による組み立て・picocli・Spring の経路もない）。テストの呼び出し元の行の一覧は、intent enum-ctor-cleanup の `inception/reverse-engineering/developer-scan.md` の表にある。

| 候補 | テストの呼び出し元 | 契約か | 判断 |
|---|---|---|---|
| 「u1 の形・u1 との互換」のコンストラクタ 8 つ：`EffectiveSettings`（8 引数）・`MethodUnit`（8）・`AllocationResult`（9）・`ReportModel`（6）・`FileLineProfile`（4）・`Module`（2）・`FeatureReach`（4）・`CallGraph`（3） | 合わせて 38（5・9・2・3・1・7・7・4） | 型は公開の契約の型。コンストラクタは契約に書かれていない（`FileLineProfile`・`CallGraph`・`AllocationResult` は契約の文書の項目がこの古い形と同じ） | テストを正準の形へ書き換えれば消せる |
| `RunStore#writeIntermediate` の 7 引数の default | なし（すべて 8 引数） | **契約 C5 の文書に書かれた形そのもの**（`ArchitectureRulesTest.java:73-74` の注釈も引く） | テストの直しなしで消せる。契約の変更として記録する |
| `Reconciliation#of(FractionalCounts)`（1 引数）・`FeatureTotals#zero`・`DisplayRounding#display`・`CallGraphBuilder#create()`（引数なし）・`ClasspathSpec#empty`・`ScanRequest#of` | 3・2・1・6・12・20 | いいえ | テストの書き換えで消せる（数の多いものはテストの側に同じ補助を置く） |
| `SyntheticMethods#contains`・`ParsedSources#enclosingTypeName`・`AnnotationCatalog#isSourceAnnotation` | なし | いいえ | 呼び出し元がない。そのまま消せる |
| `ParsedSources#empty` | 7 | いいえ | 残す：`ParsedSources` のコンストラクタは package-private で、ほかのパッケージのテストが空のものを作る唯一の方法 |
| `ParserThread#isParserThread`・`ResolutionCache#subtypeComputations`・`targetComputations` | 3・5 | いいえ | 残す：専用のスレッドと資源の使い方を確かめるテストの計器 |
| `PlatformMatcher#packageOf`・`simpleName` | — | — | 本体から使われている（`PlatformMatcher.java:106`・`:109`）。switch の枝で返すラムダの中の呼び出しを、ツールが `RESOLVER_ERROR` の未解決にしているので UNREACHED に見える |
| `IntermediateData$UnparsedFile` のコンストラクタ | — | — | 本体から使われている（`IntermediateDataReader.java:392`）。サンプルでは `NOT_IN_SOURCE` の未解決 |

ツールが見えないだけで負債ではないもの：抽象メソッドの宣言（契約のインターフェースの 20 余り。呼び出しは実装へ向かう）、インスタンスを作らせない private の引数なしのコンストラクタ 25、try-with-resources の暗黙の `close()` 3 つ、`TreeMap` が呼ぶ `compareTo` 1 つ。

### そのほか

- `@SuppressWarnings` が本体に 5 件（`unchecked` 3、`serial` 2）。intent record-ctor-edges の時点の数で、数え直していない。
- `SymbolSolverCallGraphBuilder.Builder#resolved` の最後の `externalCalls++`（791 行）は、0.1.2 からソースの型のコンストラクタを受けない（772〜774 行で未解決にする）。メソッドは今も、ソースに実装のないもの（enum の `values()`・record の読み出しなど）として数える。
- `this(...)` の扱いが、record（部品を飛ばす）・enum（部品へ行く）・ローカルの型（辺を作らない）で分かれ、どの型で部品を信じてよいかが 1 か所にまとまっていない（上の enum の不具合の背景）。
- 範囲の外の取りこぼし（メモだけ。確かめていない）：switch の枝でラムダを返す形（`PlatformMatcher.java:101-117`）のラムダの引数の型が決まらず、中の呼び出しが `RESOLVER_ERROR`・`RECEIVER_UNKNOWN` になる。ラムダの中の `new IntermediateData.UnparsedFile(...)`（修飾した入れ子の型の名前）が `NOT_IN_SOURCE` になる。クラスの中の record の中の enum の定数への呼び出し（`ClassRecordEnum.R.E.A.toString()`）が `RESOLVER_ERROR` になる（`build/enum-probe2/`）。
- （済み）推移的に同梱される guava の版は、intent guava-cve-fix で Version Catalog と constraints により明示した（`dependencies.md`）。
- 依存のロックは runtimeClasspath と bootLoader だけで、ビルドの道具・テスト・buildSrc の版は解決のたびに決まる。
- `gradle/runtime-dependency-allowlist.csv` は `split(",")` で読むため、セルにカンマを書けない。
- 「一覧にあるが使っていない依存」は `checkRuntimeDependencyAllowlist` では警告、`NoticeBuilder`（`checkNotice`）では失敗になり、扱いが揃っていない（結果として `check` は失敗する）。
