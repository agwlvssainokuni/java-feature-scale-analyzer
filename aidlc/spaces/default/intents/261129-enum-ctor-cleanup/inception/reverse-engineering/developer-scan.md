# 開発者の走査の結果（intent enum-ctor-cleanup）

- リポジトリ：`java-feature-scale-analyzer`（コミット 6d98ab8744d7e59a7a5637a1cad7e07c61948d8a、版 0.1.2）
- 走査：焦点の走査（記録は STALE。intent record-ctor-edges の記録を引き継ぐ）、深さ Minimal、scope bugfix
- ビルドとテストは動かしていない。0.1.2 の JAR（`build/libs/feature-scale-analyzer-0.1.2.jar`）を、出力を `build/` の下に置いて次の 3 回だけ動かした：
  1. 既存の確かめ `build/enum-probe/`（出力 `out/20261129T100542Z-2e6ccf5c/`）を読んだ。
  2. 新しい確かめ `build/enum-probe2/`（入れ子の enum の 7 つの形。出力 `out/20261129T101046Z-6a58a671/`）。
  3. このリポジトリ自身を `--include-tests` で計測（`build/self-probe-tests/20261129T101209Z-74f59cca/`）。テストからの呼び出し元を、解決できた呼び出し箇所で数えるため（JUnit・AssertJ は classpath にないので、テストの未解決は 5,247 件と多いが、下の候補の `new X(...)` はすべて解決できていた）。

## Developer Code Scan Results

### Scan Coverage
- **Analyzed deeply**:
  - src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java（200〜815 行：式の解決、record と enum の `this(...)` の扱い、`resolved`）
  - src/main/java/cherry/fsa/callgraph/CallSiteCollector.java（`Found#ownerType` の決め方、enum 定数の扱い）
  - src/main/java/cherry/fsa/callgraph/FallbackResolver.java（`explicitConstructor`・`resolve`）
  - src/main/java/cherry/fsa/callgraph/SyntheticMethods.java
  - src/main/java/cherry/fsa/callgraph/CallGraph.java
  - src/main/java/cherry/fsa/callgraph/CallGraphBuilder.java
  - src/main/java/cherry/fsa/callgraph/ClasspathSpec.java
  - src/main/java/cherry/fsa/callgraph/ResolutionCache.java
  - src/main/java/cherry/fsa/structure/MethodUnit.java
  - src/main/java/cherry/fsa/structure/ParsedSources.java
  - src/main/java/cherry/fsa/structure/ParserThread.java
  - src/main/java/cherry/fsa/run/RunStore.java
  - src/main/java/cherry/fsa/run/EffectiveSettings.java
  - src/main/java/cherry/fsa/allocation/AllocationResult.java
  - src/main/java/cherry/fsa/allocation/FeatureTotals.java
  - src/main/java/cherry/fsa/allocation/PlatformMatcher.java
  - src/main/java/cherry/fsa/allocation/DisplayRounding.java
  - src/main/java/cherry/fsa/allocation/Reconciliation.java
  - src/main/java/cherry/fsa/report/ReportModel.java
  - src/main/java/cherry/fsa/linecount/FileLineProfile.java
  - src/main/java/cherry/fsa/scan/Module.java
  - src/main/java/cherry/fsa/scan/ScanRequest.java
- **Skimmed only**:
  - src/main/java/cherry/fsa/（ほかのファイル。使われないメソッドの候補ごとの呼び出し元を grep で確かめ、private のコンストラクタ・抽象メソッドの宣言を見ただけ）
  - src/main/java/cherry/fsa/reach/FeatureReach.java（互換のコンストラクタだけ。焦点の範囲の外）
  - src/main/java/cherry/fsa/suggest/AnnotationCatalog.java（`isSourceAnnotation` だけ。焦点の範囲の外）
  - src/test/java/cherry/fsa/（呼び出し元の行を、上の 3. の呼び出し箇所と grep で特定し、その行の前後だけを読んだ。`RecordConstructorEdgesTest` はテストの名前だけ）
  - samples/self-analysis/output/20261129T095921Z-998c33e9/（intermediate の methods・callsites・reach・unresolved と result の shares・buckets を集計）
  - aidlc/spaces/default/intents/261128-feature-scale-analyzer/inception/contract-design/contract-summary.md（契約 C1〜C7・E1〜E6）
  - ~/.gradle の javaparser-symbol-solver-core 3.28.2 の `JavaParserFacade` を `javap -c` で（`solve(ExplicitConstructorInvocationStmt, boolean)`）、javaparser-core 3.28.2 の中身の一覧（`Local*DeclarationStmt`）
- **Left out**:
  - build/（確かめの JAR の出力を読んだほかは開いていない）
  - .gradle/
  - .idea/
  - AI-DLC の install と `aidlc/` の作業場（上の契約の文書 1 つを除く）

### Packages Found
- 変更なし（`component-inventory.md` のとおり）。この回の対象は `cherry.fsa.callgraph`（不具合）と、`structure`・`run`・`allocation`・`report`・`linecount`・`scan`（と範囲の外の `reach`・`suggest`）の使われない互換のコード。

### Build System
- **Type**: Gradle 9.9.2（Kotlin DSL）。版 `0.1.2`（`build.gradle.kts:26`）。変更なし。
- **Config Files**: 変更なし（`technology-stack.md`・`dependencies.md`）。
- **Build Dependencies**: 変更なし。

### APIs Discovered
- 変更なし。互換のコンストラクタ・`RunStore` の 7 引数の `writeIntermediate` は公開の契約の型の公開のメンバーだが、使う側は同じ JAR の中の `cli` とテストだけ（下の表）。

### Frameworks & Libraries
- JavaParser 3.28.2（core・symbol-solver-core）。この回の不具合は symbol-solver の `JavaParserFacade#solve(ExplicitConstructorInvocationStmt, boolean)` の振る舞いに由来する。ローカルの enum は javaparser-core 3.28.2 が構文として受け付けない（`LocalClassDeclarationStmt`・`LocalRecordDeclarationStmt` はあるが、enum を宣言の文として受ける形がない）。

### Test Coverage
- **Test Directories**: src/test/java/cherry/fsa/（焦点のパッケージのテストは 29 ファイル、8,051 行。callgraph は 0.1.2 で `RecordConstructorEdgesTest`（292 行）と `UnmappedConstructorTypeSolver`・`CountingTypeSolver` が増えた）
- **Test Frameworks**: JUnit Jupiter、AssertJ、ArchUnit
- **Coverage Config**: present（JaCoCo、行 80%）
- enum の `this(...)` を確かめるテストはない。`RecordConstructorEdgesTest#thisAndNewOfARecordNestedInAnEnumResolveToTheRecord` は「enum の中の record」で、「クラスの中の enum」ではない。

### Code Quality Indicators
- **Linting**: 変更なし（Error Prone・Spotless）
- **CI/CD**: 変更なし
- **Documentation**: README の「既知の限界」に、ローカルの enum で 1 ファイル全体が解析できない（UNPARSED）ことは書かれていない（`grep` で確かめた。`samples/self-analysis/README.md` にもない）。

### Technical Debt Signals

#### 1. 入れ子の enum の `this(...)` が、外側のクラスのコンストラクタへの辺になる（不具合）

確かめたこと（0.1.2 の JAR、`build/enum-probe/`・`build/enum-probe2/`）：

| 形 | `this(a, 0)` の辺 | 正しいか |
|---|---|---|
| 最上位の enum `Top` | `Top#<init>(String)` → `Top#<init>(String,int)` | 正しい |
| クラスの中の enum `Outer$Color`（`Outer` に `(String,int)` がある） | → **`Outer#<init>(String,int)`** | 誤り |
| クラスの中の enum（外側のクラスは書かれたコンストラクタがなく、`this()`） | → **`DefaultOuter#<init>()`**（合成の既定のコンストラクタ） | 誤り |
| クラスの中の enum（外側のクラスに引数の合うコンストラクタがない `NoMatch`） | → `NoMatch$E#<init>(String,int)` | 正しい |
| record の中の enum `InRecord$E` | → `InRecord$E#<init>(String,int)` | 正しい |
| interface の中の enum `InInterface$E` | → `InInterface$E#<init>(String,int)` | 正しい |
| enum の中の enum `InEnum$E` | → `InEnum$E#<init>(String,int)` | 正しい |
| クラスの中の record の中の enum `ClassRecordEnum$R$E` | → **`ClassRecordEnum#<init>(String,int)`** | 誤り |
| enum の中のクラスの `this(1)`（`ClassInEnum$E$K`） | → `ClassInEnum$E$K#<init>(int)` | 正しい |
| enum 定数の作成（`RED("r")` など、すべての形） | enum 自身のコンストラクタ | 正しい |

原因：

1. `SymbolSolverCallGraphBuilder.java:657-659`（`Builder#solve`）：`this(...)` は、いちばん近くで囲む型が record のとき（`insideRecord`、667〜671 行）だけ部品を使わずに未解決にし、それ以外は `facade.solve(invocation)` を呼ぶ。enum の中の `this(...)` は record ではないので部品へ行く。
2. JavaParser 3.28.2 の `JavaParserFacade#solve(ExplicitConstructorInvocationStmt, boolean)`（`javap -c` で確かめた）は、`invocation.findAncestor(ClassOrInterfaceDeclaration.class)` で型を探し、なければ `SymbolReference.unsolved()`、あれば `resolve()` して `isClass()` でなければ `IllegalStateException("Expected to be a class -- cannot call this() or super() within an interface.")`、クラスならその `getConstructors()` から `ConstructorResolutionLogic.findMostApplicable` で選ぶ。`EnumDeclaration` と `RecordDeclaration` は `ClassOrInterfaceDeclaration` ではないので飛ばされ、その外側のクラスが選ばれる。
3. 外側のクラスに引数の合うコンストラクタがあると「解決できた」になり、`resolved()`（738〜792 行）がそのソースの節のシグネチャ（書かれたもの）か合成の既定のコンストラクタ（757〜763 行）へ辺を作る。辺の向きが違うだけで、未解決にも診断にも出ない。
4. 外側がない（最上位の enum）、外側が enum か record だけ、外側のいちばん近いクラス・インターフェースが interface（例外 → 346〜351 行で自前の解決へ）、外側のクラスに合うコンストラクタがない（未解決）のときは、`FallbackResolver#explicitConstructor`（`FallbackResolver.java:187-200`）へ進む。`this(...)` では `target = ownerType` で、`ownerType` は `CallSiteCollector` が型ごとに渡す `TypeUnit#fqcn()`（`CallSiteCollector.java:160-187`）なので、入れ子の enum では `p.Outer$Color` になり、`methodsByType` の鍵（`MethodUnit#declaringType`）と一致する。自前の解決は enum に対しても正しく働く（上の表の正しい行がその結果）。ただし、すべての引数の型が分かるときだけ採用するので、引数の型が分からない `this(...)` は未解決（`AMBIGUOUS` など）になりうる。

影響：誤った辺は、enum のコンストラクタから外側のクラスのコンストラクタを「到達する」ことにし、enum の委ねる先のコンストラクタ（`Outer$Color#<init>(String,int)`）を未到達にする（`build/enum-probe/` の結果）。このリポジトリ自身のソースには、`this(...)` で委ねるコンストラクタを持つ入れ子の enum はない（`grep` で確かめた）ので、サンプルの自己計測の数は変わらない見込み。

直し方の候補：

- A（推奨）：`insideRecord` を「いちばん近くで囲む型が `ClassOrInterfaceDeclaration` でない（record か enum）」に広げ、そのときは部品を使わずに自前の解決に任せる（`SymbolSolverCallGraphBuilder.java:657-671`）。0.1.2 の record の直し方と同じ形で、上の表の誤りの 3 行がすべて直る。interface の中の enum は今も例外の経路で自前の解決に進んでいるので、変わらない。弱いところは、自前の解決が引数の型を決められない `this(...)` を未解決にすること（今まで部品が偶然正しく解決していた形はないので、悪くなる形はない見込み）。
- B：部品の結果を確かめる：`facade.solve(invocation)` が返したコンストラクタの宣言した型（`declaringType()`）が、`this(...)` を囲む型と違えば捨てて自前の解決に任せる。原因に依らず、外側の型への誤りを防げるが、A より分岐が増える。
- C：enum の中では、囲む `EnumDeclaration` を `resolve()` して `getConstructors()` から `ConstructorResolutionLogic.findMostApplicable` で選ぶ（部品の引数の型の推論を使える）。部品の内部の API に寄りかかる量が多く、0.1.2 の方針（record では部品を使わない）と揃わない。
- ローカルの enum は構文解析の段階でファイル全体が UNPARSED になるので（下の 2.）、ローカルの型の扱い（327〜336 行の `isLocal`）には、今は enum の分岐は要らない。

回帰のテストの候補：クラスの中の enum の `this(...)`（外側に引数の合うコンストラクタがある形と、合成の既定のコンストラクタだけの形）、クラスの中の record の中の enum、record・interface・enum の中の enum（今も正しいことの確かめ）、enum 定数の作成が変わらないこと、`externalCallCount` を等号で確かめること。置き場所は `RecordConstructorEdgesTest` と同じ形の新しいテストか、そのフィクスチャ `fixtures/callgraph/record-constructors` の隣。

#### 2. ローカルの enum があると、ファイル全体が解析できない（既知の限界、README に未記載）

- `build/enum-probe/src/main/java/p/LocalEnum.java`（メソッドの中の `enum Size { ... }`）は、`files.jsonl` で `parseStatus: UNPARSED`、`parseFailureReason: "(line 5,col 14) Parse error. Found \"{\", expected one of  \",\" \";\" \"=\" \"@\" \"[\""`。そのファイルのすべての行が UNPARSED の枠に入る。
- 原因は javaparser-core 3.28.2 の文法（ローカルの enum を宣言の文として受け付けない）。ツールの側では直せない（JavaParser の版を上げるか、構文を書き換えるしかない）。ローカルの interface も同じかは確かめていない。
- 対処の候補：README・README.en の「既知の限界」に、ローカルの enum（Java 16 から書ける）を含むファイルは UNPARSED になることを書く。

#### 3. 本体から呼ばれない互換のコードと小さな補助のメソッド（後片付けの候補）

サンプル（`samples/self-analysis/output/20261129T095921Z-998c33e9/`）の UNREACHED のメソッドは 84（メソッドの中の code 266 行。UNREACHED の枠の code は合わせて 452.46 行）。そのうち、本当に「本体から呼ばれない」ものと、ツールが見えないだけのものを分けた。

呼び出し元は、`build/self-probe-tests/` の解決できた呼び出し箇所（`callsites.jsonl`）と `grep` で数えた。候補の型の `new X(...)` に未解決のものはなく（`unresolved.jsonl` を確かめた）、`X::new`・リフレクション・Jackson の databind による組み立て（`readValue`・`convertValue` など）・picocli・Spring の経路もない（`grep` で確かめた）ので、表の数で漏れはない。契約は `contract-summary.md`（intent 261128-feature-scale-analyzer）で確かめた。

| # | 候補（宣言） | src/main の呼び出し元 | src/test の呼び出し元 | 契約か | 消してよいか | テストの直し |
|---|---|---|---|---|---|---|
| 1 | `EffectiveSettings` の 8 引数のコンストラクタ（`run/EffectiveSettings.java:120`、「u1 との互換」） | なし | 5：`cli/ReportCommandTest.java:473`、`run/FileSystemRunStoreTest.java:65`、`run/IntermediateReadTest.java:102`・`:629`、`run/IntermediateWriteTest.java:91` | いいえ（型は E5 の settings の元だが、コンストラクタは契約に書かれていない） | はい | 5 か所を正準の 16 引数へ（同じ既定値：`null, null, DEFAULT_FORMATS, false, List.of()×4`）か、テストの側の作り方の補助へ |
| 2 | `MethodUnit` の 8 引数（`structure/MethodUnit.java:89`、「u1 の形。テストの偽物などに使う」） | なし | 9：`cli/AnalyzeCommandTest.java:133`、`cli/ReportCommandTest.java:143`・`:152`、`reach/BreadthFirstReachabilityAnalyzerTest.java:54`、`run/IntermediateReadTest.java:141`・`:150`・`:159`、`run/IntermediateWriteTest.java:131`・`:140` | いいえ（C2 は `methods: [MethodUnit]` だけ） | はい | 9 か所を 11 引数へ。種類はシグネチャから決めていた（`<init>` なら CONSTRUCTOR、ほかは METHOD）、本体あり、static でない。この既定に頼るテストは値を明示する |
| 3 | `AllocationResult` の 9 引数（`allocation/AllocationResult.java:90`） | なし（本体は 10 引数） | 2：`cli/AnalyzeCommandTest.java:343`、`cli/ReportCommandTest.java:362` | 型は C5 の `AllocationResult`（文書の項目は 9 つでこの形と同じ）。コンストラクタは契約ではない | はい | 2 か所に `Map.of()` を足す |
| 4 | `ReportModel` の 6 引数（`report/ReportModel.java:134`、「u1 との互換」） | なし | 3：`report/MarkdownReportWriterTest.java:73`、`report/MarkdownSectionsTest.java:141`、`report/ReportFormatsTest.java:124` | いいえ | はい | 3 か所を 12 引数へ（`null, List.of(), Map.of(), List.of(), List.of(), false`） |
| 5 | `FileLineProfile` の 4 引数（`linecount/FileLineProfile.java:81`、「u1 の形」） | なし | 1：`cli/AnalyzeCommandTest.java:152` | 型は C2（文書の項目はこの 4 つ）。コンストラクタは契約ではない | はい | 1 か所を 8 引数へ（`false, Set.of(), "", …, null`） |
| 6 | `Module` の 2 引数（`scan/Module.java:66`、「u1 との互換」） | なし | 7：`cli/AnalyzeCommandTest.java:145`・`:570`、`cli/ReportCommandTest.java:132`、`run/IntermediateReadTest.java:219`、`run/IntermediateWriteTest.java:120`、`scan/DefaultProjectScannerTest.java:108`・`:290` | いいえ | はい | 7 か所を 4 引数へ（`NONE` なら `Set.of()`、ほかは `Set.of(buildSystem)`、`false`） |
| 7 | `FeatureReach` の 4 引数（`reach/FeatureReach.java:60`、「u1 の形」。焦点の範囲の外） | なし | 7：`cli/AnalyzeCommandTest.java:158`、`cli/ReportCommandTest.java:176`・`:177`・`:178`、`run/IntermediateReadTest.java:206`・`:208`、`run/IntermediateWriteTest.java:172` | いいえ | はい | 7 か所に `List.of(signature)` を足す |
| 8 | `CallGraph` の 3 引数（`callgraph/CallGraph.java:55`、「u1 の形」） | なし | 4：`cli/AnalyzeCommandTest.java:138`、`cli/ReportCommandTest.java:164`、`run/IntermediateReadTest.java:190`、`run/IntermediateWriteTest.java:160` | 型は C3（文書の項目はこの 3 つ）。コンストラクタは契約ではない | はい | 4 か所に `List.of(), 0` を足す |
| 9 | `RunStore#writeIntermediate` の 7 引数の default（`run/RunStore.java:92`） | なし（`cli/AnalyzeCommand.java:328` は 8 引数） | なし（`cli/ReportCommandTest.java:129`・`run/IntermediateReadTest.java:216`・`run/IntermediateWriteTest.java:117` は 8 引数。`cli/AnalyzeCommandTest.java:176` は 8 引数を上書き） | **はい**：C5 の文書に書かれた形そのもの（`writeIntermediate(Run, ScanResult, StructureResult, CallGraph, ReachResult, List<FeatureDefinition>, List<Diagnostic>)`）。`ArchitectureRulesTest.java:73` の注釈も引く | はい（使う側は同じ JAR の中だけ。外の利用者はいない） | テストの直しなし。`ArchitectureRulesTest.java:73-74` の注釈を 8 引数の形に直す。契約の文書は古い intent の記録なので書き換えず、この intent の記録に「C5 は 8 引数の形だけになった」と書く |
| 10 | `FeatureTotals#zero`（`allocation/FeatureTotals.java:56`） | なし | 2：`allocation/AllocationRulesTest.java:793`、`allocation/DefaultAllocationEngineTest.java:354` | いいえ | はい | 2 か所を `new FeatureTotals(id, ZERO, ZERO, ZERO, ZERO, 0)` か、テストの側の補助へ |
| 11 | `Reconciliation#of(FractionalCounts)` の 1 引数（`allocation/Reconciliation.java:82`） | なし（本体は 3 引数、`allocation/DefaultAllocationEngine.java:191`） | 3：`app/AllocationEndToEndTest.java:398`、`cli/AnalyzeCommandTest.java:350`、`cli/ReportCommandTest.java:369` | いいえ | はい | 3 か所を 3 引数へ |
| 12 | `SyntheticMethods#contains`（`callgraph/SyntheticMethods.java:143`） | なし | なし | いいえ（package-private） | **はい（本当に使われない）** | なし |
| 13 | `ParsedSources#enclosingTypeName`（`structure/ParsedSources.java:140`） | なし（中で使う `TypeNameResolver#enclosingTypeNames` は `TypeNameResolver.java:112` が使う） | なし | いいえ（C2 は `ParsedSources` を不透明な型とする） | **はい（本当に使われない）** | なし |
| 14 | `AnnotationCatalog#isSourceAnnotation`（`suggest/AnnotationCatalog.java:189`。焦点の範囲の外） | なし | なし | いいえ（package-private） | **はい（本当に使われない）** | なし |
| 15 | `DisplayRounding#display`（`allocation/DisplayRounding.java:57`、package-private） | なし（`report/MarkdownReportWriter` の `display` は別のメソッド） | 1：`allocation/AllocationRulesTest.java:665` | いいえ | はい | 1 か所を `round(...).toPlainString()` へ |
| 16 | `CallGraphBuilder#create()` の引数なし（`callgraph/CallGraphBuilder.java:38`） | なし（`app/FsaConfiguration.java:91` は `create(List.of())`） | 6：`app/AnalyzeEndToEndTest.java:241`、`app/CallGraphEndToEndTest.java:138`、`callgraph/RecordAndLambdaResolutionTest.java:66`、`callgraph/RecordConstructorEdgesTest.java:65`、`callgraph/ResourceUsageTest.java:74`、`callgraph/SymbolSolverCallGraphBuilderTest.java:43` | C3 の `CallGraphBuilder` の静的な作り方（文書には作り方は書かれていない） | はい | 6 か所を `create(List.of())` へ |
| 17 | `ClasspathSpec#empty`（`callgraph/ClasspathSpec.java:37`） | なし | 12：`app/AnalyzeEndToEndTest.java:241`、`callgraph/RecordAndLambdaResolutionTest.java:66`・`:186`、`callgraph/RecordConstructorEdgesTest.java:65`・`:279`、`callgraph/ResourceUsageTest.java:123`、`callgraph/SymbolSolverCallGraphBuilderTest.java:39`・`:577`・`:610`・`:669`・`:725`（2 つ） | いいえ | はい（`new ClasspathSpec(List.of())` で置き換えられる） | 12 か所 |
| 18 | `ScanRequest#of`（`scan/ScanRequest.java:51`） | なし | 20：`app/AnalyzeEndToEndTest.java:227`、`app/CallGraphEndToEndTest.java:124`、`scan/DefaultProjectScannerTest.java` の 18 か所（105〜448 行） | いいえ | はい（公開のコンストラクタで置き換えられる） | 20 か所（数が多いので、テストの側に同じ補助を置くのがよい） |
| 19 | `ParsedSources#empty`（`structure/ParsedSources.java:56`、「テストの偽物などに使う」） | なし | 7：`cli/AnalyzeCommandTest.java:136`、`cli/ReportCommandTest.java:162`、`reach/BreadthFirstReachabilityAnalyzerTest.java:85`、`run/IntermediateReadTest.java:187`、`run/IntermediateWriteTest.java:158`、`structure/ParserThreadTest.java:33`、`suggest/MappingDescriberTest.java:215` | いいえ（不透明な型） | **いいえ（残す）**：`ParsedSources` のコンストラクタは package-private（44 行）で、ほかのパッケージのテストが空のものを作る方法はこれだけ | 消すなら、各テストが本物の `StructureAnalyzer` で空の解析をする必要がある |
| 20 | `ParserThread#isParserThread`（`structure/ParserThread.java:85`、「テストで使う」） | なし | 3：`structure/ParserThreadTest.java:31`・`:32`・`:33` | いいえ | 残すのがよい（専用のスレッドで動くことを確かめる唯一の手段） | 消すなら `ParserThreadTest` を書き直す |
| 21 | `ResolutionCache#subtypeComputations`・`targetComputations`（`callgraph/ResolutionCache.java:85`・`:94`） | なし | 5：`callgraph/ResourceUsageTest.java:132`・`:133`、`callgraph/TypeHierarchyTest.java:207`・`:208`、`callgraph/SymbolSolverCallGraphBuilderTest.java:676` | いいえ | **いいえ（残す）**：資源の使い方（NFR）を確かめるテストの計器 | — |
| 22 | `PlatformMatcher#packageOf`・`simpleName`（`allocation/PlatformMatcher.java:130`・`:136`） | **あり**：`allocation/PlatformMatcher.java:106`・`:109`（`methodPredicate` の switch の枝のラムダの中） | なし | いいえ（private） | **いいえ（使われている）**。ツールがラムダの引数 `m` の型を決められず、この 2 つの呼び出しを `RESOLVER_ERROR` の未解決にしているため UNREACHED に見える | — |
| 23 | `IntermediateData$UnparsedFile` のコンストラクタ（`run/IntermediateData.java:62`） | **あり**：`run/IntermediateDataReader.java:392`（`new IntermediateData.UnparsedFile(...)`。サンプルでは `NOT_IN_SOURCE` の未解決） | 1：`run/IntermediateReadTest.java:316` | — | **いいえ（使われている）** | — |

ツールが見えないだけで、候補にしないもの（UNREACHED の残り）：

- 抽象メソッドの宣言（呼び出しは実装へ向かい、宣言の行は到達しない）：`AllocationEngine#allocate`、`CallGraphBuilder#build`、`CallEdgeContributor#contribute`（FR3.5 の差し込み口、契約 C3）、`DefinitionLoader#loadEntrypoints`・`loadPlatformRules`、`LineClassifier#classify`、`ProjectScanner#scan`、`ReachabilityAnalyzer#analyze`、`ReportWriter#write`、`StructureAnalyzer#analyze`、`RunStore` の抽象メソッド 5 つ（`createRun(…, String)`・8 引数の `writeIntermediate`・`writeDiagnostics`・`readIntermediate`・`writeIntermediateFrom`）、`EntrypointSuggester#suggest`・`writeTemplate`、`cli.VerboseLogging#enable`、`suggest.FileOps` の 5 つ、`DocumentNode#line`・`column`、`FallbackResolver$ArgumentTypes` の 2 つ、`TypeHierarchy$Matcher#own`、`IntermediateRecordReader$RecordFactory#create`、`IntermediateRecordWriter$RecordBody#write`。
- インスタンスを作らせないための private の引数なしのコンストラクタ 25（`DisplayRounding`・`ParserThread`・`ImplicitRoles`・`NestingDepth`・`CsvReportWriter`・`JsonOutput` など。すべて `private X() {}` を確かめた）。
- try-with-resources の暗黙の `close()`：`TypeResolution#close`（`SymbolSolverCallGraphBuilder.java:162`）、`CsvReportWriter$Csv#close`、`IntermediateRecordWriter$JsonLines#close`。
- `TreeMap` が呼ぶ `DefaultAllocationEngine$RatioKey#compareTo`。

## Handoff Summary
- **Intent-relevant finding**: 入れ子の enum の `this(...)` は、`SymbolSolverCallGraphBuilder.java:657-659` で record のときだけ部品を飛ばしているため、enum では `JavaParserFacade#solve(ExplicitConstructorInvocationStmt)` へ行き、その `findAncestor(ClassOrInterfaceDeclaration)` が外側のクラスを選ぶ。外側のクラスに引数の合うコンストラクタ（合成の既定のものを含む）があると誤った辺になる（`Outer$Color#<init>(String)` → `Outer#<init>(String,int)`、`DefaultOuter$E#<init>(String)` → `DefaultOuter#<init>()`、クラスの中の record の中の enum も同じ）。自前の解決（`FallbackResolver#explicitConstructor`）は `ownerType` に `p.Outer$Color` を受け取り、enum でも正しく当てる。直し方は `insideRecord` を「いちばん近い型が ClassOrInterfaceDeclaration でない」に広げるのが推奨（0.1.2 の record と同じ形）。後片付けは、互換のコンストラクタ 8 つ・`RunStore` の 7 引数・`Reconciliation#of` の 1 引数・`FeatureTotals#zero`・`DisplayRounding#display`・`CallGraphBuilder#create()`・`ClasspathSpec#empty`・`ScanRequest#of` はテストの書き換えで消せ、`SyntheticMethods#contains`・`ParsedSources#enclosingTypeName`・`AnnotationCatalog#isSourceAnnotation` は呼び出し元がなくそのまま消せる。`ParsedSources#empty`・`ParserThread#isParserThread`・`ResolutionCache` の計器は残すのがよく、`PlatformMatcher#packageOf`・`simpleName` と `IntermediateData$UnparsedFile` は本体から使われている。
- **Risks / follow-up**:
  - 7 引数の `writeIntermediate` は契約 C5 の文書に書かれた形。消すなら、この intent の要件か設計の記録で契約の変更として残す（古い intent の文書は書き換えない）。
  - 互換のコンストラクタを消すと、テストの書き換えは合わせて約 40 か所（表の 1〜8）、作り方の補助（表の 15〜18）まで消すと約 80 か所になる。数の多い `ScanRequest#of`・`ClasspathSpec#empty` は、テストの側に同じ補助を置くと書き換えが少ない。
  - 消すと UNREACHED が減り、サンプルの自己計測（`samples/self-analysis/output/`）の数が変わる（計測し直しが要る）。
  - 別の取りこぼし（この intent の範囲の外、メモだけ）：switch の枝でラムダを返す形（`PlatformMatcher.java:103-114`）のラムダの引数の型が決まらず、中の呼び出しが `RESOLVER_ERROR`・`RECEIVER_UNKNOWN` になる。`new IntermediateData.UnparsedFile(...)`（ラムダの中、修飾した入れ子の型の名前）が `NOT_IN_SOURCE` になる（原因は確かめていない）。`build/enum-probe2/` の `ClassRecordEnum.R.E.A.toString()`（クラスの中の record の中の enum の定数の呼び出し）が `RESOLVER_ERROR` になる。
  - ローカルの enum のファイルが UNPARSED になることは README に書かれていない。
