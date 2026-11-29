# Developer Code Scan（intent implicit-close-abstract）

- 走査：焦点の走査、深さ Minimal、scope bugfix。スナップショットのコミット `466a53896206972b5f213b1857705e3d65d81fa0`（fsa 0.1.3）。
- コードを読むだけで、ビルド・テストは動かしていない。確かめに、既存の `build/libs/feature-scale-analyzer-0.1.3.jar` を `build/close-abstract-probe/`（`build/` の下の小さなフィクスチャ。リポジトリには入らない）に対して 1 回だけ動かした。自己計測の数は既存の出力 `samples/self-analysis/output/20261129T104629Z-c28cc609/` の集計から出した。

## Developer Code Scan Results

### Scan Coverage
- **Analyzed deeply**:
  - src/main/java/cherry/fsa/callgraph/CallSiteCollector.java
  - src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java
  - src/main/java/cherry/fsa/callgraph/TypeHierarchy.java（`mayBeImplementedAnonymously`・`dispatchTargets`・`externalDispatchTargets`・`runsIn`・`defaults`・`own`・`overrides` と組み立て。型引数の当てはめの細部は浅い）
  - src/main/java/cherry/fsa/callgraph/CallSite.java
  - src/main/java/cherry/fsa/callgraph/UnresolvedCall.java
  - src/main/java/cherry/fsa/callgraph/CallGraph.java
  - src/main/java/cherry/fsa/callgraph/CallEdgeContributor.java
  - src/main/java/cherry/fsa/callgraph/ClasspathSpec.java
  - src/main/java/cherry/fsa/reach/
  - src/main/java/cherry/fsa/core/AllocationMode.java・Bucket.java・ImplicitRole.java・ReachKind.java・ShareKind.java・LineClass.java・ParseStatus.java・Severity.java・SixBucketCounts.java・DiagnosticKind.java・AllocationInput.java
  - src/main/java/cherry/fsa/cli/ConfigFileReader.java・VerboseLogging.java・FsaCommandLine.java
  - README.md
- **Skimmed only**:
  - src/main/java/cherry/fsa/callgraph/ のほかのファイル（`FallbackResolver`・`TypeResolution`・`SourceTypeSolver` は関係する行だけ、`JarInspector`・`SafeJarTypeSolver`・`JdkModulePredicate`・`SyntheticMethods`・`ResolutionCache`・`CallGraphBuilder` は読んでいない）
  - src/main/java/cherry/fsa/core/ のほかのファイル（`FsaSchemaMismatchException`・`FsaInputException` の Javadoc と grep）
  - src/main/java/cherry/fsa/cli/ のほかのファイル（`InputErrorPrinter` の `print`、`AnalyzeCommand`・`ReportCommand`・`SuggestEntrypointsCommand` のオプションの説明と関係する行）
  - src/main/java/cherry/fsa/definition/（`SafeDocuments#Format`・`DefaultDefinitionLoader` の拡張子の誤り・`DocumentNode`・`DefinitionLoader` の Javadoc）
  - README.en.md（対応する行だけ）
  - docs/（`specification.md` の 2・3.4・7・15・16 章、`report-guide.md` の 4・7・8 章と冒頭。英語版は対応する行を grep で照らした）
  - src/main/java/cherry/fsa/run/（`RunStore`・`IntermediateRecordWriter`・`IntermediateRecordReader`・`FileSystemRunStore` の try-with-resources と close の行）
  - src/main/java/cherry/fsa/report/（`CsvReportWriter$Csv#close`・try-with-resources の行）
  - src/main/java/cherry/fsa/suggest/・src/main/java/cherry/fsa/scan/・src/main/java/cherry/fsa/app/・src/main/java/cherry/fsa/allocation/・src/main/java/cherry/fsa/messages/（呼び出しの式と使われ方の grep だけ）
  - src/test/java/cherry/fsa/callgraph/・src/test/java/cherry/fsa/app/CallGraphEndToEndTest.java・src/test/java/cherry/fsa/reach/（今の振る舞いを確かめるアサーションの行だけ）
  - src/test/resources/fixtures/（interface・abstract・try の有無の grep だけ）
  - samples/self-analysis/（README.md と出力 `output/20261129T104629Z-c28cc609/` の jsonl の集計）
  - build.gradle.kts（`version` の行だけ）
- **Left out**:
  - build/（ビルドの出力。確かめ用のフィクスチャを置いただけで中は読んでいない）
  - .gradle/
  - .idea/
  - AI-DLC の導入物（.claude/・aidlc/）

### Packages Found
- `cherry.fsa.callgraph` — 部品（Service／Model）— Java 25 — 呼び出しの式の収集と解決、上書きへの広げ。①②の原因の場所
- `cherry.fsa.reach` — 部品（Service）— Java 25 — 呼び出し箇所の辺だけをたどる幅優先の到達。①②の影響を受ける側（直す場所ではない）
- `cherry.fsa.core` — 共通のモデル — Java 25 — 古い Javadoc（誤記の一覧）
- `cherry.fsa.cli` — コマンド — Java 25 — 設定ファイルの拡張子の誤りの文、`VerboseLogging`
- `cherry.fsa.definition` — 定義ファイルの読み込み — Java 25 — `SafeDocuments.Format`（YAML・JSON・CSV）、`DocumentNode`（NO_IMPLEMENTATION の 4 件の受け手）

### Build System
- **Type**: Gradle（Kotlin DSL）、Wrapper 9.9.2
- **Config Files**: `build.gradle.kts`（26 行 `version = "0.1.3"`）、`gradle/libs.versions.toml`
- **Build Dependencies**: 変更なし（この intent は依存に触れない）

### APIs Discovered
- CLI（picocli）— `cherry.fsa.cli` — 3 コマンド。変更の候補は `--config` の説明の文（`AnalyzeCommand.java:124`・`ReportCommand.java:88`・`SuggestEntrypointsCommand.java:85` の「設定ファイル（YAML）」）だけ
- 中間データ `callsites.jsonl`・`unresolved.jsonl` — 形は変えない。①②で行の数と `dispatchTargetCount` の値が変わる

### Frameworks & Libraries
- JavaParser core・symbol-solver-core — 3.28.2 — 構文木（`TryStmt#getResources()`）と型の解決。新しい依存は要らない

### Test Coverage
- **Test Directories**: `src/test/java/cherry/fsa/callgraph/`（14 ファイル、2,896 行）、`src/test/java/cherry/fsa/app/`、`src/test/java/cherry/fsa/reach/`
- **Test Frameworks**: JUnit Jupiter、AssertJ
- **Coverage Config**: present（JaCoCo、行 80%）

### Code Quality Indicators
- **Linting**: Error Prone（`-Werror`）、Spotless（palantir-java-format・ライセンスヘッダー）
- **CI/CD**: `.github/workflows/ci.yml`（3 OS）、`release.yml`
- **Documentation**: README（日・英）、`docs/specification*.md`・`docs/report-guide*.md`（0.1.3 の振る舞いを書いたもの）、日本語の Javadoc

### Technical Debt Signals
- `CallSiteCollector` は try-with-resources を知らない（呼び出しの式の種類に暗黙の `close()` がない）。
- `SymbolSolverCallGraphBuilder.Builder#sourceCallee` は、ラムダで実装されうる型への呼び出しを「何も記録しない」で捨てる。その判定（`TypeHierarchy#mayBeImplementedAnonymously`）は「ソースのどこかにラムダかメソッド参照が 1 つでもあれば、抽象メソッドが 1 つのすべてのインタフェース」に当たり、範囲が広い。
- core などの Javadoc に、Unit の途中の時点の「u1 では〜」という記述が今の振る舞いとして残っている（下の誤記の一覧）。

---

## ① try-with-resources が暗黙に呼ぶ `close()` への辺がない

### 確かめたこと（0.1.3 の JAR、`build/close-abstract-probe/`）

```java
public void go(Svc svc) {
    try (Res r = new Res()) { svc.run(); }      // Res implements AutoCloseable、close() は Util.after() を呼ぶ
    Res existing = new Res();
    try (existing) { hook.fire(); }
}
```

`callsites.jsonl` は `Main.java:5:22 → p.Res#<init>()`、`6:17 → p.SvcImpl#run()`、`8:24 → p.Res#<init>()`、`Res.java:5:14 → p.Util#after()` の 4 件だけ。`Res#close()` への辺はなく、`Res#close()` と、その中からだけ呼ばれる `Util#after()` は未到達。未解決にも何も出ない。

### 原因（file:line）

1. 呼び出しの式を集めるのは `CallSiteCollector#walk`（`callgraph/CallSiteCollector.java:291-312`）だけで、拾う節は `MethodCallExpr`・`ObjectCreationExpr`・`ExplicitConstructorInvocationStmt`・`MethodReferenceExpr` の 4 種類（296〜302 行）。ほかに `ENUM_CONSTANT`（174〜185 行）と `IMPLICIT_SUPER`（267〜289 行）を別に作る。`Kind`（67〜80 行）に暗黙の `close()` にあたるものがない。
2. `TryStmt#getResources()` の資源の式（`VariableDeclarationExpr`、Java 9 からの `NameExpr`・`FieldAccessExpr`）は、走査の中で中の `new` などは拾われるが、資源そのものは呼び出しの式として扱われない。言語仕様では、try の本体の後（例外のときも）に資源ごとに `close()` が逆の順に呼ばれる。
3. `SymbolSolverCallGraphBuilder.Builder#handle`（`callgraph/SymbolSolverCallGraphBuilder.java:288-294`）は Found の種類で分けるだけなので、集められない式は解決もされない。

### 自己計測で当たるもの

`src/main` の try-with-resources は 30 か所。資源の型がソースの型で `AutoCloseable` を実装するのは 3 つだけ：

| 資源 | 場所 | 呼ばれる close | 今の到達 |
|---|---|---|---|
| `TypeResolution resolution = TypeResolution.create(...)` | `callgraph/SymbolSolverCallGraphBuilder.java:163` | `TypeResolution#close()`（`TypeResolution.java:217-226`、code 8） | UNREACHED |
| `Csv csv = new Csv(...)`（3 か所） | `report/CsvReportWriter.java:75`・`:81`・`:88` | `CsvReportWriter$Csv#close()`（`:140-148`、code 9） | UNREACHED |
| `JsonLines out = IntermediateRecordWriter.create/append(...)`（4 か所） | `run/FileSystemRunStore.java:257`・`:338`・`:366`・`:377` | `IntermediateRecordWriter$JsonLines#close()`（`:111-118`、code 8） | UNREACHED |

ほかの 22 か所（`InputStream`・`OutputStream`・`JsonParser`・`JsonGenerator`・`DirectoryStream`・`Stream`・`FileChannel`・`JarFile`・`ConfigurableApplicationContext`）は JDK・依存 JAR の型で、辺を作れば外部の呼び出しの数（`externalCallCount`、`--verbose` のログだけ）が増えるだけ。複数の資源を持つ文（`JsonReportWriter.java:51`・`:94`、`JsonlReportWriter.java:49`・`:58`・`:68`、`IntermediateRecordWriter.java:156`）もすべて JDK・Jackson の型。既にある変数を資源にする `try (r)` は `src/main` にない（`TemplateFileWriter.java:157` は `try (OutputStream out = stream)` で宣言の形）。

### 決めること（要件の段階）

- **呼び出し元**：資源の式を囲むメソッド（今の `walk` に渡る `callers` と同じ。ラムダ・無名クラス・ローカルクラスの中なら囲むメソッド、BR3.1）。catch・finally の有無と、閉じる順は関係しない（どの資源の close も必ず呼ばれる）。
- **呼び出し箇所の ID（位置）**：資源の式の始まり（`VariableDeclarationExpr` なら型の位置、`try (r)` なら名前の位置）。同じ位置にほかの呼び出しの式は来ない（メソッドの呼び出しは名前の位置、`new` は `new` の位置）ので ID は重ならない。資源が複数なら資源ごとに別の ID。
- **呼び出し先の決め方**：資源の静的な型（宣言の型。`var` なら初期化の式の型、`try (r)` なら式の型）の、引数のない `close()`。
  - ソースの型で、自分か親のクラス・インタフェースが `close()` を宣言していれば、そのメソッドを呼び出し先にし、ふつうのメソッドの呼び出しと同じく上書きへ広げる（`sourceCallee`、BR4）。final のクラスなら広げない。
  - ソースの型だが `close()` をソースの外（JDK の親のクラスなど）から受け継ぐもの、資源の型が JDK・依存 JAR の型のものは、明示の呼び出しと同じく `externalDispatchTargets`（ソースの子の型の上書き）か外部の呼び出し。
  - 型が分からない（依存 JAR を渡さないときのライブラリの型）：明示の呼び出しと同じく未解決（`NOT_IN_SOURCE`、INFO）にするか、何も記録しないか。
- **dispatchTargetCount**：ほかの式と同じく、その式の呼び出し先の数。

### 直し方の候補

1. **（推奨）`CallSiteCollector` に種類 `IMPLICIT_CLOSE`（`Kind` の最後に足して、今の並び順を変えない）を足し、`walk` の中で `TryStmt` の資源ごとに Found を作る。`Builder` に `implicitClose(found)` を足し、資源の静的な型を型の解決の部品で求め（`facade.convertToUsage(宣言の型)`、`var`・`try (r)` は `facade.getType(式)`）、その型から引数のない `close` を解決して（`MethodResolutionLogic.solveMethodInType` など）、今の `resolved`→`sourceCallee`（ソースの宣言）／`externalDispatchTargets`・`externalCalls++`（ソースの外の宣言）へ渡す。** 今の `isVirtualCall`・`receiverTypeOf`・`isExternalVirtualCall`・`receiverOfExternalCall`（1069〜1080 行・1083〜1103 行・807〜817 行・864〜911 行）は Found の節が `MethodCallExpr`・`MethodReferenceExpr` のときだけ受け手を見るので、新しい種類では受け手＝資源の型・仮想の呼び出しとして扱う分岐が要る。長所：明示の `r.close()` と同じ規則（上書き・外部・未解決）になる。短所：`SymbolSolverCallGraphBuilder`（1,225 行）がさらに大きくなる。
2. ソースの型だけを自前で決める：資源の宣言の型の名前を `ParsedSources#resolveType` で FQCN にし、`TypeHierarchy` で `close()` を探す。部品を使わないので速く単純だが、`var`・`try (r)` の型、JDK の型を受け手にしたソースの上書き（例：`try (OutputStream out = new MyStream())`）を取りこぼす。
3. `CallEdgeContributor` で後から辺を足す：差し込み口は本番の構成で 1 つも登録しない約束（`FsaConfiguration.java:90`、spec 7.9 の後の注）で、型の解決の部品が閉じた後に動くので型を決められない。採らない。

### 影響を受けるテスト

- 今のテストとフィクスチャのソースには、ソースの `AutoCloseable` を資源にする try-with-resources がない（`src/test/resources/fixtures/` に `try (` は 0 件。`Sources` で作るソースの文字列にもない）。今のアサーションは変わらない見込み。新しい回帰のテストが要る（宣言の形・`var`・`try (r)`・`try (this.f)`・複数の資源・catch／finally つき・ラムダの中・JDK の型の資源・ソースの子の型が上書きする close・型が見つからない資源）。
- JDK の型の資源を含むソースで `externalCallCount` を等号で確かめるテストは、資源の分だけ数が増える。今の callgraph のテストの `Sources` に try-with-resources はないので、当たるものは見つからなかった。

---

## ② 抽象メソッドの宣言が、呼ばれていても到達にならない

### 確かめたこと（同じフィクスチャ）

- `svc.run()`（`Svc` はインタフェース、実装は `SvcImpl`）：辺は `p.SvcImpl#run()` だけで、`p.Svc#run()` は未到達。
- `hook.fire()`（`Hook` は抽象メソッドが 1 つのインタフェース、実装はフィールドのラムダ `() -> {}` だけ）：**辺も未解決も記録されない**（`unresolved.jsonl` は空、要約は「未解決の呼び出し 0 件」）。

### 原因（file:line）

1. 上書きできるソースのメソッドへの呼び出しは `Builder#sourceCallee`（`callgraph/SymbolSolverCallGraphBuilder.java:1045-1066`）が扱い、`hierarchy.dispatchTargets(start, callee)`（1054 行）の結果だけを呼び出し先にする（1055〜1058 行）。静的に決まった宣言 `callee` そのものは、本体がなければ呼び出し先に入らない。
2. `TypeHierarchy#dispatchTargets`（`callgraph/TypeHierarchy.java:376-387`）→ `runsIn`（431〜461 行）は「その型のインスタンスで実際に動く本体のあるメソッド」だけを集める。抽象の宣言は `own.get().hasBody() ? ... : Set.of()`（438 行）・親のクラスの抽象で止まる（454 行）で落ちる。始まりの型でないインタフェースは数えない（441〜443 行）。
3. 本体のある呼び出し先が 1 つもないとき（1059〜1065 行）：始まりの型か宣言の型が `hierarchy.mayBeImplementedAnonymously(...)` なら **何も記録せずに return**（1061〜1063 行）、そうでなければ `NO_IMPLEMENTATION` の未解決。
4. `TypeHierarchy#mayBeImplementedAnonymously`（335〜347 行）は、無名クラス・ローカルクラスが継承・実装した型（とその親。`markAnonymous`、252〜262 行）か、**ソースのどこかにラムダかメソッド参照が 1 つでもあれば**（`hasLambdas`、245〜248 行）抽象メソッドが 1 つだけのソースのインタフェースすべてを真にする。`VerboseLogging`（`cli/VerboseLogging.java:24-28`、`FsaConfiguration.java:111` のラムダで実装）への `verboseLogging.enable()`（`cli/AnalyzeCommand.java:227`・`cli/ReportCommand.java:144`）、`CallEdgeContributor`（実装は本体になくテストのラムダだけ）への `contributor.contribute(...)`（`SymbolSolverCallGraphBuilder.java:199`）、`TypeHierarchy$Matcher`（ラムダだけ）への `matcher.own(...)`（`TypeHierarchy.java:436`・`:451`・`:483`）がここで黙って捨てられる。
5. `reach` の側（`BreadthFirstReachabilityAnalyzer$Graph#next`、`reach/BreadthFirstReachabilityAnalyzer.java:200-218`）は呼び出し箇所の辺と `<clinit>` の辺しかたどらないので、宣言への辺がなければ宣言は到達しない。直すのはグラフ（callgraph）の側。

### 抽象のクラス・default メソッド・ラムダだけの実装

- 抽象のクラスの抽象メソッド：同じ経路（`MethodUnit#hasBody` が偽）で、宣言は呼び出し先に入らない。
- default メソッド：本体があるので、受け手の型がそのインタフェースなら `runsIn(start=interface, isStart=true)` がその default を返し、今も到達する（フィクスチャ `dispatch` の `PaymentService#name()` は到達している）。どの実装もそれを上書きするときも、始まりの型の default として入る。変える必要はない。
- 実装がラムダ・メソッド参照だけ：上の 3・4 のとおり、呼び出しは辺にも未解決にもならない。ラムダの本体の行は作った場所の囲むメソッドの行としてたどられるので、失われるのは宣言の行（と Javadoc）だけ。
- メソッド参照 `Shape::area` が抽象のメソッドに解決されたときも `resolved`→`sourceCallee` を通るので、同じ扱い。
- ソースの外の型（`Runnable#run` など）の宣言への呼び出しは `externalDispatchTargets`（784〜791 行）で、宣言はソースにないので関係しない。

### 直し方の候補

1. **（推奨）`sourceCallee` で、仮想の呼び出しの静的な呼び出し先 `callee` がソースのメソッドで本体がない（抽象・インタフェースの抽象）とき、`dispatchTargets` の結果に `callee` そのものを足して記録する。** 実装がない・ラムダだけのときも、宣言への辺は必ずできる（1059〜1064 行の「何も記録しない」はなくなる）。
   - `dispatchTargetCount`：その式の呼び出し先の数（宣言を含む）にする（推奨。仕様 7.4 の「同じ `callSiteId` の行が N 行、どれも N」が保たれる）。実装の数だけにする案は、行の数と値が合わなくなる。
   - `NO_IMPLEMENTATION`：(a) 宣言への辺を作ったうえで、実装がない（ラムダで実装されうるものを除く）ときは今までどおり未解決にも残す（推奨。サンプルの 4 件のような「record の暗黙の読み出しで実装される」ものが見えたまま。同じ `callSiteId` が `callsites.jsonl` と `unresolved.jsonl` の両方に出ることになるが、それを禁じる確かめは `IntermediateDataReader` にない）、(b) 辺ができるので `NO_IMPLEMENTATION` は出さない（理由の値は形式に残る）。
   - 按分：宣言は到達し（DIRECT）、宣言の行（多くは code 1 と Javadoc）が機能へ按分される。メソッド外の行の比率（BR3.1）も機能の側へ寄る。CALL_COUNT では宣言の `callCount` も数えられる。
2. 到達の側で、実装に到達したら上書きされた抽象の宣言も到達にする：実装へ別の経路で届いたときにも宣言が入り「呼ばれた」の意味がずれる。`reach` に型の階層の知識が要る。採らない。
3. 按分の側で抽象の宣言を基盤や実装の機能へ寄せる：呼び出しの規則ではなくなる。採らない。

あわせて決めること：ラムダで実装されうるとして捨てていた呼び出しに、宣言への辺のほかに何かを残すか（推奨：残さない。ラムダの本体はすでにたどられている）。

### 影響を受けるテストと文書

テスト（今の振る舞いを確かめているもの）：

| テスト | 行 | 変わること |
|---|---|---|
| `SymbolSolverCallGraphBuilderTest#interfaceCallsExpandToImplementationsOrNoImplementation` | `callgraph/SymbolSolverCallGraphBuilderTest.java:421-447` | `containsExactly("p.Bank#pay() 2", "p.Card#pay() 2")` に `p.PaymentService#pay()` が入り数が 3 に。`gateway.send()` に `p.Gateway#send() 1` の辺。`NO_IMPLEMENTATION` は (a) なら残る |
| `SymbolSolverCallGraphBuilderTest#typeNamesAndOverrideListsAreResolvedOnlyOnce` | 同 `:648-675` | `callSites()).hasSize(150)` が 200 に（`payment.pay()` 50 回に宣言への辺） |
| `CallGraphEndToEndTest#interfaceAndParentCallsReachAllImplementations` | `app/CallGraphEndToEndTest.java:239-268` | `pay` の `dispatchTargetCount` の `containsExactly(2, 2)` が `(3, 3, 3)` に。`PaymentService#pay(int)`・`Handler#handle(T)`・`Greeter#greet()` が到達に加わる（`contains` なので落ちない） |
| `TypeHierarchyTest`（`:175-194`） | — | 直しを `Builder` に置けば変わらない |
| `ResourceUsageTest#resolutionCountsStayWithinTheNumberOfTypesAndDeclarations` | `callgraph/ResourceUsageTest.java:126` | `hasSizeGreaterThan` なので落ちない |

`fixtures/walking-skeleton`・`fixtures/allocation`・`fixtures/inputs` にインタフェース・抽象メソッド・try-with-resources はないので、按分の end-to-end の期待値（`AnalyzeEndToEndTest`・`AllocationEndToEndTest`）は変わらない見込み。`fixtures/callgraph/enum-constructors` の `abstract int sides()` は呼ばれていない。

文書（今の振る舞いを書いているので直す）：

- `docs/specification.md`（と `.en`）：7.1 の式の表（暗黙の `close()` の行を足す）、7.4 の 2 と 4・5（宣言への辺、何も記録しない例外の扱い）、7.8 の `NO_IMPLEMENTATION` の行、15 章の既知の限界、16 章の版。
- `docs/report-guide.md`（と `.en`）：4 章の表の 297 行（抽象メソッドの宣言）・298 行（try-with-resources の `close()`）・304 行（`cli/VerboseLogging.java` の例）、7.2 の 405〜408 行、`NO_IMPLEMENTATION` の 465〜480 行、8 章の 625 行（`AllocationEngine#allocate(...)` の例は到達になる）、679 行・693〜694 行、冒頭の版（5・7・9 行）と 412・422・698 行の版。
- `samples/self-analysis/README.md`：28 行・140 行の「残る未到達」の説明、結果の表、新しい前と後の節（出力を 0.1.4 で入れ直す）。
- README（日・英）の「既知の限界」には①②の記述はないので、足すものはない。

### 自己計測（`samples/self-analysis/`）への影響の見込み

今（0.1.3）：メソッド 917、到達しないメソッド 126（うち UNREACHED の枠に入るもの 68、ほかは基盤の規則に当たる）、UNREACHED の code 216.20（メソッドの中 122、外 94.20）。

- ①で到達になる：`TypeResolution#close()`（ANALYZE）、`CsvReportWriter$Csv#close()`（ANALYZE・REPORT）、`IntermediateRecordWriter$JsonLines#close()`（ANALYZE・REPORT）。メソッドの中の code 25。
- ②で到達になる（UNREACHED の 30 メソッド・39 行のうち 29 メソッド・38 行）：`AllocationEngine#allocate`、`CallEdgeContributor#contribute`、`CallGraphBuilder#build`、`FallbackResolver$ArgumentTypes#isAssignable`・`#typeOf`、`TypeHierarchy$Matcher#own`、`VerboseLogging#enable`、`DefinitionLoader#loadEntrypoints`・`#loadPlatformRules`、`DocumentNode#line()`、`LineClassifier#classify`、`ReachabilityAnalyzer#analyze`、`ReportWriter#write`、`IntermediateRecordReader$RecordFactory#create`、`IntermediateRecordWriter$RecordBody#write`、`RunStore#createRun`・`#readIntermediate`・`#writeDiagnostics`・`#writeIntermediate`（9 行）・`#writeIntermediateFrom`、`ProjectScanner#scan`、`StructureAnalyzer#analyze`（2 行）、`EntrypointSuggester#suggest`・`#writeTemplate`、`FileOps#createFile`・`#createLink`・`#delete`・`#newOutputStream`・`#write`。呼び出しの式はどれも解決済み（`unresolved.jsonl` に当たる行はない）で、呼び出し元は到達している。
- ②でも残る：`DocumentNode#column()`（どこからも呼ばれていない）。
- 基盤の枠の中で到達に変わるだけのもの（UNREACHED の値は変わらない）：`Messages#text(...)`（`messages` のファイル単位の規則）。
- メソッド外の行：`cli/VerboseLogging.java`（4）・`callgraph/CallEdgeContributor.java`（5）はファイルごと機能へ。ほかに抽象メソッドだけのインタフェース（`AllocationEngine`・`CallGraphBuilder`・`DefinitionLoader`・`LineClassifier`・`ReachabilityAnalyzer`・`ReportWriter`・`ProjectScanner`・`StructureAnalyzer`・`EntrypointSuggester`・`FileOps` など）のメソッド外の行も、残るメソッドがなければ機能へ移る。
- 見込み：UNREACHED の code は 216.20 から、メソッドの中で 63 行、メソッドの外でおよそ 30〜40 行減り、おおよそ 110〜125 行（約 0.8%）。正確な値は直した JAR で計測し直して決める。未解決の 91 件は (a) なら変わらない（`NO_IMPLEMENTATION` 4 件が残る。うち 1 件 `ConfigFileReader.java:137 root.line()` などは辺もできる）。呼び出し箇所は 2,490 から増える（宣言への辺と close の辺）。

---

## 誤記・古い記述の一覧

| # | file:line | 今の文 | 正しい内容 | 根拠のコード |
|---|---|---|---|---|
| E1 | `src/main/java/cherry/fsa/cli/ConfigFileReader.java:125` | 「設定ファイルは YAML で書き、拡張子 .yaml か .yml を付けてください。」 | 「設定ファイルは YAML（.yaml・.yml）か JSON（.json）で書き、その拡張子を付けてください。」（`DefaultDefinitionLoader.java:51-52` と同じ書き方） | `ConfigFileReader.java:121-122`（`SafeDocuments.Format.of(file)` から CSV だけを除く）、`definition/SafeDocuments.java:119-131`（.yaml・.yml・.json・.csv） |
| E2 | `cli/AnalyzeCommand.java:124`、`cli/ReportCommand.java:88`、`cli/SuggestEntrypointsCommand.java:85` | `--config` の説明「設定ファイル（YAML）。引数が優先する」 | 「設定ファイル（YAML / JSON）。引数が優先する」 | E1 と同じ |
| E3 | `README.md:138`（`README.en.md:150`） | 見出し「設定ファイル（YAML）」 | 「設定ファイル（YAML / JSON）」（エントリポイント定義の見出し `README.md:98` と同じ書き方） | E1 と同じ |
| E4 | `docs/specification.md:360`（`.en.md:360`） | 「拡張子は `.yaml`・`.yml` を想定しています。コードは `.json` の設定ファイルも同じ形として読みます」 | 「拡張子は `.yaml`・`.yml`（YAML）か `.json`（JSON）。大文字と小文字を区別しない。`.csv` と知らない拡張子は誤り」 | E1 と同じ |
| E5 | `README.md:166-174`（`README.en.md` の 186〜188 行の表） | `result/reconciliation.json` と `intermediate/` の行に、書く条件がない（ほかの行は「`--format` に〜があるとき」がある） | `reconciliation.json` は「（`--format` によらず必ず書く）」、`intermediate/` は「（`--format` によらず必ず書く）」 | `report/ReportWriter.java:24`、`report/JsonReportWriter.java:31`、`cli/AnalyzeCommand.java:339`、`docs/report-guide.md:530-538`、`docs/specification.md:904` |
| E6 | `README.md:208`（`README.en.md:249` の段落） | 「`--help` の文と、入力の誤りの文は日本語だけ」 | 「`--help` の文と、入力の誤り・引数の誤り・内部エラーの文は日本語だけ」（仕様 15 章と同じ） | `cli/FsaCommandLine.java:63`（`Language language = Language.JA` に固定し、`printParameterError`・`printInputError`・`printInternalError` に渡す） |
| E7 | `core/Bucket.java:20` | 「基盤（u1 では常に 0）。」 | 「基盤・共通枠（基盤コード定義の規則に当てはまった行）。」 | `allocation/DefaultAllocationEngine.java:231`・`:279`、`allocation/AllocationShare.java:75` |
| E8 | `core/ShareKind.java:18` | 「u1 が付けるのは DIRECT と ALLOCATED だけ（BR8.6）。」 | 削る（IMPLICIT も付ける） | `allocation/DefaultAllocationEngine.java:303`（`ShareKind.IMPLICIT`） |
| E9 | `core/ShareKind.java:24` | `IMPLICIT`「暗黙の紐づけ（u3）。」 | 「暗黙の紐づけ（IMPLICIT_CLASS_FALLBACK のメソッドの行）。」 | 同上 |
| E10 | `core/ReachKind.java:18` | 「u1 が付けるのは ENTRY_POINT と DIRECT だけ（BR7.2）。」 | 削る（IMPLICIT_CLASS_FALLBACK も付ける） | `reach/BreadthFirstReachabilityAnalyzer.java:96` |
| E11 | `core/ImplicitRole.java:18` | 「u1 が付けるのは ENTRY_POINT と NORMAL だけ（BR4.5）。」、23・25 行の「（u2）」 | 削る（4 つすべてを付ける） | `structure/ImplicitRoles.java:73`・`:76`・`:82` |
| E12 | `core/AllocationMode.java:18`・`:23` | 「u1 が使うのは EQUAL_REACH だけ（BR8.1）。」、`CALL_COUNT`「（u5）」 | 「按分方式（--allocation）。」、CALL_COUNT は「呼び出し回数の比で分ける（起点と暗黙の紐づけは 1 を足す）。」 | `allocation/DefaultAllocationEngine.java:325-326`、`messages/JapaneseMessages.java:133` |
| E13 | `callgraph/CallSite.java:30` | 「@param dispatchTargetCount 呼び出し先の実装の数（u1 では常に 1）」 | 「その式の呼び出し先の数（1 以上。上書きへ広げなければ 1）」（②の後は宣言を含む数） | `SymbolSolverCallGraphBuilder.java:1119-1133`（`callees.size()`） |
| E14 | `callgraph/UnresolvedCall.java:43` | `NOT_SUPPORTED_YET`「まだ扱わない書き方（u3 の後に残るものは 0 件を目指す）。」 | 「自前の解決の途中の値。最終の理由としては出ない（受け手が分かれば NOT_IN_SOURCE、分からなければ RECEIVER_UNKNOWN に読み替える）。」 | `SymbolSolverCallGraphBuilder.java:643-647`（`reasonOf`）、`FallbackResolver.java:215`・`:227`・`:234`・`:236`・`:314` |
| E15 | `callgraph/ClasspathSpec.java:22` | 「依存 JAR の場所の並び（FR3.11）。u1 では常に空。中身は u3 が決める。」 | 「依存 JAR の場所の並び（--classpath を展開したもの。FR3.11）。」 | `cli/ClasspathExpander.java`、`SymbolSolverCallGraphBuilder.java:157` |
| E16 | `core/AllocationInput.java:30`・`:31`・`:137`・`:181` | 「基盤コード定義（u1 では常に空。u4・u5）」「型のアノテーション（u1 では常に空）」「（… u1 では使わない）」 | 「u1 では…」を削る（今は使う） | `cli/AnalyzeCommand.java:327`、`cli/ReportCommand.java:181-185`、`allocation/DefaultAllocationEngine.java:93`・`:139` |
| E17 | `core/FsaSchemaMismatchException.java:21` | 「u1 では型だけを定義し、投げるのは u5（report コマンド）。」 | 「report が中間データを読み直すときに投げる。」 | `run/IntermediateDataReader.java:178` |
| E18 | `callgraph/CallEdgeContributor.java:23-26` | 「初版の本番の構成では1つも登録しない。」 | 誤りではない（0.1.3 も登録しない、`app/FsaConfiguration.java:90`）。②の後に `contribute` が到達になっても文は正しい。直さない | — |
| E19 | `docs/report-guide.md:297-298`・`:304`・`:405-408`・`:465-480`・`:625`・`:679`・`:693-694`、`docs/specification.md` 7.1・7.4・7.8・15（英語版も同じ行） | ①②の今の振る舞い | ①②を直した後の振る舞いに書き換える | 上の①②の節 |
| E20 | `docs/*.md` の版（`report-guide.md:5`・`:7`・`:9`・`:412`・`:422`、`specification.md:5`・`:77`・`:719`・`:743`・`:918`・`:1226`・`:1293`・`:1346`・`:1360`、英語版も） | 0.1.3 | 0.1.4（14.4 の性能の記録「0.1.3 で…」と 698 行の「0.1.2 → 0.1.3」は過去の事実なので残す） | `build.gradle.kts:26` |

版を 0.1.4 にする場所：`build.gradle.kts:26`、`README.md:28`・`:30`・`:35`・`:36`・`:42`、`README.en.md:35`・`:37`・`:42`・`:43`・`:49`、`samples/self-analysis/README.md:44`・`:49`・`:52`・`:60`・`:67`・`:72`・`:75`（コマンドの JAR の名前）と、計測し直した後の 3・85 行などの値。

見つからなかったもの：TODO・FIXME・HACK は対象の範囲に 0 件。`AnalyzeCommand`・`SymbolSolverCallGraphBuilder`・`FallbackResolver`・`DefaultDefinitionLoader` の「u1 の〜を置き換える」「u1 のとおり」は、置き換えの経緯の記述で、今の振る舞いと食い違わないので一覧に入れていない（直すかはご本人の判断）。`DiagnosticKind` の「（u5）」「（u4、…C7 への互換のある追加）」も経緯の記述。

## Handoff Summary
- **Intent-relevant finding**: ① `CallSiteCollector#walk`（`callgraph/CallSiteCollector.java:291-312`）が try-with-resources の資源を呼び出しの式として集めないため、暗黙の `close()` への辺がない（自己計測で当たるのはソースの `AutoCloseable` 3 つ、code 25）。② `SymbolSolverCallGraphBuilder.Builder#sourceCallee`（`callgraph/SymbolSolverCallGraphBuilder.java:1045-1066`）が `TypeHierarchy#dispatchTargets`（本体のあるものだけ、`TypeHierarchy.java:431-461`）の結果だけを辺にするため抽象の宣言に辺がなく、実装がないときは `mayBeImplementedAnonymously`（`TypeHierarchy.java:335-347`、ソースに 1 つでもラムダかメソッド参照があれば抽象メソッドが 1 つのインタフェースすべて）で黙って捨てる（1059〜1063 行）。推奨の直し方は、①は種類 `IMPLICIT_CLOSE` を足して資源の静的な型の `close()` を明示の呼び出しと同じ規則で解決する、②は仮想の呼び出しで静的な呼び出し先が本体のないソースのメソッドなら、その宣言も呼び出し先に足す（`dispatchTargetCount` は宣言を含む数、`NO_IMPLEMENTATION` は残す）。誤記は E1〜E20。
- **Risks / follow-up**: ②は `dispatchTargetCount` と `NO_IMPLEMENTATION` の意味（同じ `callSiteId` が辺と未解決の両方に出ること）を変えるので、要件で決めて仕様 7.4・7.8 と report-guide を同じ変更で直す。①で型が分からない資源を未解決にするか（新しい `NOT_IN_SOURCE` が増える）は要件で決める。①②とも按分の結果（機能の値・UNREACHED）が増減するので、自己計測を 0.1.4 で計測し直してサンプルと README の値を入れ直す。`SymbolSolverCallGraphBuilderTest` の 2 つと `CallGraphEndToEndTest` の 1 つのアサーションは書き換えが要る。設定ファイルの拡張子（E1〜E4）は「.json も読む」に文書と文をそろえる前提で書いた（.json を拒む方へそろえる案もある）。
