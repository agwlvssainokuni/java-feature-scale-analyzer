# 17. 部品の構成と設計の判断

[目次](00-README.md)

この章は、fsa の内部をどの部品に分け、部品どうしをどうつなぐかを定める。外から見える振る舞いは 5〜15 章、機能以外の要件は [機能以外の要件](16-non-functional.md)、使うライブラリと道具は [技術の選択](18-tech-stack.md) で定める。

## 17.1 方針

- 計測（①）・到達解析（②）・按分と集計（③）・出力の形式・CLI を、互いに疎結合な部品に分ける。
- 部品は 1 つの実行可能 JAR の中にあり、部品のインターフェースはすべて同じ JVM の中の同期呼び出しとする。ネットワーク越しの API は持たない。
- 部品の間で共有するのは不変の値の型（record・enum）だけとし、変更できる状態を共有しない。
- 読むもの（解析の対象のリポジトリ、定義ファイル、依存 JAR）と書くもの（実行のディレクトリ、ひな形の出力先）を分ける。解析の対象のディレクトリには書かない。
- どの部品をどの順で呼ぶか（解析の流れ）は Cli だけが持つ。部品どうしは Cli を通さずに呼び合わない。
- 部品の境界と依存の向きは、ArchUnit のテスト（`cherry.fsa.ArchitectureRulesTest`）で `./gradlew check` のたびに確かめる（17.5）。

## 17.2 部品の一覧

部品ごとに Java のパッケージを 1 つ分ける。パッケージのルートは `cherry.fsa` とする。

| パッケージ | 部品 | 受け持つこと |
|---|---|---|
| `cherry.fsa.core` | CoreModel | 全部品が共有する不変の値の型と例外の型。処理（規則）は持たない。等しさ・並び順・分数の計算はここで定める。glob の変換（`Glob`）、信頼できない入力の上限つきの読み込み（`InputText`）、表示の前の値の加工（`DisplayText`）もここに置く |
| `cherry.fsa.cli` | Cli | サブコマンドと引数の解釈、設定の優先順位の適用（[コマンドライン](05-cli.md)）、各部品を呼ぶ順番の組み立て、進み具合・要約・エラーの表示と終了コード。規則は持たない |
| `cherry.fsa.app` | 起動 | Spring Boot の起動の入口、部品の実装の Spring への登録、picocli へのつなぎ、終了コードの受け渡し |
| `cherry.fsa.definition` | DefinitionLoader | エントリポイント定義と基盤コード定義の読み込みと検証、機能とエントリポイントの多対多の関係、基盤コードの指定（[入力の形式](06-inputs.md)） |
| `cherry.fsa.scan` | ProjectScanner | モジュールの検出と選択・除外、対象ファイルの列挙とパスの正規化（[プロジェクトの走査と行の計測](07-scan-and-measure.md)） |
| `cherry.fsa.linecount` | LineClassifier | 構文木を使わない状態機械による行ごとの分類（cloc 互換）とファイルの合計 |
| `cherry.fsa.structure` | StructureAnalyzer | Java ソースの構文解析、メソッドの範囲と 6 区分、コメント・空行の帰属、暗黙の役割の判定、型の情報の収集（[構造とメソッドのシグネチャ](08-signatures.md)）。LineClassifier の結果を受け取って振り分ける |
| `cherry.fsa.callgraph` | CallGraphBuilder | 呼び出し先の解決と呼び出し箇所の記録、未解決の呼び出しの記録、呼び出しを補う差し込み口（[コールグラフ](09-call-graph.md)） |
| `cherry.fsa.reach` | ReachabilityAnalyzer | 機能ごとの到達の判定、暗黙の紐づけ、到達の種別、呼び出し回数、最短経路、未到達のメソッドの判定（[到達](10-reach.md)） |
| `cherry.fsa.allocation` | AllocationEngine | 基盤コード定義の当てはめ、按分方式の適用、総量の整合の判定と機能ごとの内訳（[按分と総量の整合](11-allocation.md)） |
| `cherry.fsa.run` | RunStore | 実行 ID と実行のディレクトリの管理、中間データの形の定義と書き出し・読み直し、読み直した中間データからの按分の入力の組み立て（17.6） |
| `cherry.fsa.report` | ReportWriter | 按分の結果と中間データの要約を、選ばれた形式ごとに書き出す。表示用の丸めの注記、csv の式の無害化、md の値の加工を受け持つ（[出力](12-outputs.md)） |
| `cherry.fsa.suggest` | EntrypointSuggester | StructureAnalyzer の結果（型とメソッドのアノテーション）から候補を拾い、エントリポイント定義のひな形を作る（[suggest-entrypoints](14-suggest-entrypoints.md)） |
| `cherry.fsa.messages` | Messages | ターミナル表示と md レポートの文言を日本語と英語で持つ（17.7） |

### 17.2.1 部品の持ち物

各部品が外に見せる型（公開の型）と、部品の中の要素（package-private）を次のとおりとする。

| パッケージ | 公開の型 | 部品の中の要素 |
|---|---|---|
| `core` | `MethodSignature`（declaringType・name・parameterTypes）、`MethodSelector`、`LineClass`、`LineCounts`（code・comment・blank）、`SixBucketCounts`（inMethod・outsideMethod）、`Fraction`、`FractionalCounts`、`Bucket`、`AllocationTarget`（機能か枠のどちらか 1 つ）、`ImplicitRole`、`ReachKind`、`AllocationMode`（`EQUAL_REACH`・`CALL_COUNT`）、`ShareKind`（`DIRECT`・`ALLOCATED`・`IMPLICIT`）、`ParseStatus`、`Severity`、`Diagnostic`、`DiagnosticKind`、`AllocationInput`、`InputProblem`、例外 `FsaInputException`・`FsaSchemaMismatchException`・`FsaInternalException`、公開のクラス `InputText`・`DisplayText`・`Glob` | なし |
| `cli` | コマンド `FsaCommand`・`AnalyzeCommand`・`ReportCommand`・`SuggestEntrypointsCommand`、`FsaCommandLine`、`ToolVersion`、`VerboseLogging` | `SettingsResolver`・`ConfigFileReader`・`ClasspathExpander`・`InputErrorPrinter`・`SummaryPrinter`・`ReportModels` |
| `app` | `FsaApplication`（起動の入口） | `FsaConfiguration`・`FsaRunner`・`ExitCodeHolder` |
| `definition` | `DefinitionLoader`、`FeatureDefinition`、`PlatformRule`、`DocumentNode`、公開のクラス `SafeDocuments` | `DefaultDefinitionLoader`・`EntrypointDefinitionReader`・`PlatformRuleReader`・`SignatureText`・`TreeChecks` |
| `scan` | `ProjectScanner`、`ScanRequest`、`ScanResult`、`Module`、`SourceFile` | `DefaultProjectScanner`・`ModuleResolver`・`MavenModuleReader`・`GradleSettingsReader` |
| `linecount` | `LineClassifier`、`FileLineProfile` | `StateMachineLineClassifier` |
| `structure` | `StructureAnalyzer`、`StructureResult`、`FileMeasurement`、`MethodUnit`、`TypeUnit`、公開のクラス `ParsedSources` | `JavaParserStructureAnalyzer`・`MethodCollector`・`TypeCollector`・`TypeNameResolver`・`ImplicitRoles`・`NestingDepth`・`ParserThread` |
| `callgraph` | `CallGraphBuilder`、`CallEdgeContributor`、`CallGraph`、`CallSite`、`UnresolvedCall`、`ClasspathSpec`（依存 JAR の場所の並び） | `SymbolSolverCallGraphBuilder`・`TypeResolution`・`SourceTypeSolver`・`JdkModulePredicate`・`SafeJarTypeSolver`・`JarInspector`・`ResolutionCache`・`TypeHierarchy`・`CallSiteCollector`・`SyntheticMethods`・`FallbackResolver` |
| `reach` | `ReachabilityAnalyzer`、`ReachResult`、`FeatureReach` | `BreadthFirstReachabilityAnalyzer`・`ImplicitLinker`・`ShortestPaths` |
| `allocation` | `AllocationEngine`、`AllocationResult`、`AllocationShare`、`FeatureTotals`、`Reconciliation` | `DefaultAllocationEngine`・`PlatformMatcher`・`FractionAccumulator`・`DisplayRounding` |
| `run` | `RunStore`、`Run`、`EffectiveSettings`、`IntermediateData`、公開のクラス `EntrypointDigest` | `FileSystemRunStore`・`RunDirectories`・`BoundedLineReader`・`IntermediateRecordReader`・`IntermediateRecordWriter`・`IntermediateRecords`・`IntermediateDataReader` |
| `report` | `ReportWriter`、`ReportModel`（report.md を書くための入力：按分の結果・実行の情報・診断の件数・要確認の値）、`Format` | `CompositeReportWriter`・`JsonlReportWriter`・`JsonReportWriter`・`CsvReportWriter`・`MarkdownReportWriter`・`JsonOutput`・`ReportRows`・`CsvFormulaGuard`・`MarkdownText` |
| `suggest` | `EntrypointSuggester`、`EntrypointCandidate`、`TriggerKind` | `DefaultEntrypointSuggester`・`AnnotationCatalog`・`CandidateFinder`・`FeatureIdNamer`・`MappingDescriber`・`TemplateWriter`・`TemplateFileWriter`・`FileOps` |
| `messages` | `Messages`、`MessageKey`、`Language` | `DefaultMessages`・`JapaneseMessages`・`EnglishMessages` |

- `EffectiveSettings`（1 回の実行で実際に使った設定）の持ち主は Cli だが、RunStore の入力の型なので `run` に置く。
- `ExitCodeHolder` は、コマンドが決めた終了コードを Spring Boot の終了の仕組み（`ExitCodeGenerator`）へ渡す入れ物である。
- `AllocationInput` は、runId、allocationMode、機能の一覧（featureId・description）、ファイル（relativePath・parseStatus・totals・outsideMethod・unattributed）、メソッド（signature・relativePath・declaringType・annotations・implicitRole・inMethod）、到達（featureId・signature・reachKind・callCount）、基盤の規則（`PlatformRuleInput`：ruleId・granularity・pattern・matchBy）、型のアノテーション（fqcn・relativePath・annotations）を持つ。どれも値（featureId・シグネチャ・パス・ruleId）で持ち、ほかの部品の型を参照しない（ADR-005）。

### 17.2.2 公開の決まり

- 部品のパッケージの外に見せる最上位の型は、インターフェース・record・enum・例外（`RuntimeException` の子）だけとする。そのほかのクラスは package-private にする。
- 例外として公開してよいクラスは次の 6 つに限る：`structure.ParsedSources`、`core.InputText`、`core.DisplayText`、`core.Glob`、`definition.SafeDocuments`、`run.EntrypointDigest`。
- 部品の実装は、インターフェースの `static create(...)` で作る。Cli と起動はインターフェースだけを受け取り、実装のクラスを知らない。
- `src/main` には、`src/main` から使わない互換用のコンストラクタ・メソッド（引数の少ない別の形、使われない補助）を置かない。各 record は正準の形を使う。ただし、テストの手段（`ParsedSources#empty`・`ParserThread#isParserThread`・`ResolutionCache` の計器）と短い作り方の補助（`ClasspathSpec#empty`・`ScanRequest#of`）は置いてよい。

## 17.3 部品のインターフェース

| 部品 | 作り方 | 操作 |
|---|---|---|
| ProjectScanner | `create()` | `ScanResult scan(ScanRequest request)` |
| DefinitionLoader | `create()` | `List<FeatureDefinition> loadEntrypoints(Path path)`、`List<PlatformRule> loadPlatformRules(Path path)` |
| LineClassifier | `create()` | `FileLineProfile classify(SourceFile file, byte[] content)` |
| StructureAnalyzer | `create()` | `StructureResult analyze(List<SourceFile> files, Map<String, FileLineProfile> profiles, Set<MethodSelector> entrypoints)` |
| CallGraphBuilder | `create(List<CallEdgeContributor> contributors)` | `CallGraph build(StructureResult structure, ClasspathSpec classpath)` |
| ReachabilityAnalyzer | `create()` | `ReachResult analyze(CallGraph callGraph, StructureResult structure, List<FeatureDefinition> features)` |
| AllocationEngine | `create()` | `AllocationResult allocate(AllocationInput input)` |
| RunStore | `create(Clock clock, RandomGenerator random, String toolVersion)` | `Run createRun(EffectiveSettings settings, String sourceRunId)`（`sourceRunId` なしの default の形あり）、`void writeIntermediate(Run, ScanResult, StructureResult, CallGraph, ReachResult, List<FeatureDefinition>, List<PlatformRuleInput>, List<Diagnostic>)`、`void writeDiagnostics(Run, List<Diagnostic>)`、`IntermediateData readIntermediate(Path runDirectory)`、`void writeIntermediateFrom(Run, IntermediateData source, List<PlatformRuleInput> platformRules)` |
| ReportWriter | `create(Messages messages)` | `List<Path> write(ReportModel model, Set<Format> formats, Language language, Path runDirectory)` |
| Messages | `create()` | `String text(MessageKey key, Language language, Object... args)`、`List<MessageKey> fallbackKeys()`（default） |
| EntrypointSuggester | `create(String toolVersion)` | `List<EntrypointCandidate> suggest(StructureResult structure)`、`void writeTemplate(List<EntrypointCandidate> candidates, Path output)` |
| CallEdgeContributor（差し込み口） | 利用者が実装する | `List<CallSite> contribute(StructureResult structure, CallGraph graph)` |

- StructureAnalyzer は起点の指定を、展開前のセレクタの集合（`Set<MethodSelector>`）で受け取る。引数を省いた指定は、メソッドの一覧ができるまで展開できないためである。
- `RunStore#writeIntermediate` は基盤コード定義を含む上の 8 引数の形だけとする。
- `StructureResult` の構文木への参照（`parsed`）は不透明な型 `ParsedSources` で渡し、使うのは CallGraphBuilder と EntrypointSuggester だけとする。`ParsedSources` は、構文解析の専用スレッドで仕事を動かす `onParserThread(Supplier<T>)` を持つ。
- EntrypointSuggester が書くひな形の先頭のツールの版は、`create(String toolVersion)` で Cli（`ToolVersion`）から渡す。suggest から cli へは依存しない。

### 17.3.1 Spring への登録

- 部品の実装を Spring に登録するのは `cherry.fsa.app.FsaConfiguration` だけとし、部品の中には Spring のアノテーションを書かない。各 `@Bean` はインターフェースの `create(...)` を呼ぶ。
- `AnalyzeCommand`・`ReportCommand`・`SuggestEntrypointsCommand` は、picocli がオプションの値を書き込むので、1 回の実行ごとに作り直す（prototype の scope）。
- picocli には `PicocliSpringFactory` でコマンドの作り方を渡す。
- 入口の `FsaRunner`（`ApplicationRunner`）は、引数を `FsaCommandLine` に渡して終了コードを `ExitCodeHolder` に入れるだけで、例外を外へ出さない。
- 時計は `Clock.systemUTC()`、実行 ID の乱数は `SecureRandom` を RunStore に渡す。

## 17.4 データの流れ

### 17.4.1 analyze

```mermaid
flowchart TD
  S[設定の確定<br/>SettingsResolver] --> D[定義の読み込み<br/>DefinitionLoader]
  D --> P[対象ファイルの列挙<br/>ProjectScanner]
  P --> R0[実行の作成<br/>RunStore.createRun]
  R0 --> L[行の分類<br/>LineClassifier]
  L --> T[構造の解析<br/>StructureAnalyzer]
  T --> C[コールグラフ<br/>CallGraphBuilder]
  C --> RA[到達<br/>ReachabilityAnalyzer]
  RA --> W[中間データの保存<br/>RunStore.writeIntermediate]
  W --> I[按分の入力の組み立て<br/>Cli]
  I --> A[按分<br/>AllocationEngine]
  A --> O[出力<br/>ReportWriter]
  O --> E[要約と終了コード<br/>Cli]
```

文字による流れ：設定の確定 → 定義の読み込み → 対象ファイルの列挙 → 実行の作成 → ①行の分類（ファイルごと）と構造の解析 → ②コールグラフと到達 → 中間データの保存 → 按分の入力の組み立て → ③按分 → 出力 → 要約と終了コード。

- 入力の確かめは 設定 → 定義ファイル → モジュール の順に行い、すべて通ってから RunStore に実行を作らせて `Run`（runId と実行のディレクトリ）を受け取る（[コマンドライン](05-cli.md)）。入力の誤りがあれば実行のディレクトリを作らない。
- StructureAnalyzer には、全機能のエントリポイントのセレクタを合わせた集合を渡す。
- コールグラフ作り（構文木の走査と型の解決）は `structure.parsed().onParserThread(() -> callGraphBuilder.build(structure, classpath))` として、構文解析の専用スレッドの上で呼ぶ。`ClasspathSpec` は Cli が `--classpath` を展開したもの。
- 見つからない起点の警告は、到達の後で Cli が出す。
- 中間データは ①② の後で書く（`run.json` を最後に。[出力](12-outputs.md)）。
- 按分の入力（`AllocationInput`）は、Cli が各部品の結果（行の分類・構造・到達・定義）から組み立てる。
- ③ の段階の診断は `RunStore#writeDiagnostics` で足す。
- 出力の入力（`ReportModel`）は Cli（`ReportModels`）が、実行・按分の結果・診断・要確認の値から作る。analyze と report で同じ作り方にする。
- 途中で失敗したときは、実行のディレクトリを消さずに残し、そのパスを示す。

### 17.4.2 report

```mermaid
flowchart TD
  S[設定の確定] --> RI[中間データの読み込み<br/>RunStore.readIntermediate]
  RI --> D[定義の読み込みと digest の照合<br/>DefinitionLoader・EntrypointDigest]
  D --> R0[新しい実行の作成と中間データの写し<br/>RunStore.createRun・writeIntermediateFrom]
  R0 --> A[按分<br/>AllocationEngine]
  A --> O[出力<br/>ReportWriter]
  O --> E[要約と終了コード]
```

文字による流れ：設定の確定 → 中間データの読み込みと確かめ → 渡された定義の読み込み（エントリポイント定義の digest を元の実行と照らす）→ 新しい実行の作成と中間データの写し → 按分 → 出力 → 要約と終了コード。

- report は解析の部品（ProjectScanner・LineClassifier・StructureAnalyzer・CallGraphBuilder・ReachabilityAnalyzer）を呼ばない。使うのは DefinitionLoader・RunStore・AllocationEngine・ReportWriter・Messages だけである。
- 按分の入力は RunStore が中間データから組み立てる（`IntermediateData#allocationInput`）。Cli はそれに、新しい runId・按分方式・基盤コード定義を当てはめる。
- 詳しくは [report による出力のやり直し](13-report-command.md) で定める。

### 17.4.3 suggest-entrypoints

文字による流れ：設定の確定 → 対象ファイルの列挙（ProjectScanner）→ 行の分類（LineClassifier）→ 構造の解析（StructureAnalyzer。起点のセレクタは空の集合）→ 候補の抽出（`EntrypointSuggester#suggest`）→ ひな形の書き出し（`EntrypointSuggester#writeTemplate`）。

- 到達解析・按分・出力・RunStore・DefinitionLoader は使わない。実行のディレクトリも作らない。

## 17.5 依存の向き

### 17.5.1 許す依存

部品のパッケージが参照してよいほかの部品を次の表に限る。表にない依存は禁じる。

| パッケージ | 参照してよい部品 |
|---|---|
| `core` | なし |
| `messages` | なし |
| `allocation` | `core` |
| `scan` | `core` |
| `definition` | `core` |
| `linecount` | `core`・`scan` |
| `structure` | `core`・`scan`・`linecount` |
| `callgraph` | `core`・`structure` |
| `reach` | `core`・`callgraph`・`structure`・`definition` |
| `run` | `core`・`scan`・`structure`・`callgraph`・`reach`・`definition` |
| `report` | `core`・`allocation`・`messages` |
| `suggest` | `core`・`structure`・`scan` |
| `cli`・`app` | すべての部品 |

- 部品のパッケージ（`cli`・`app` 以外）は、`cli` と `app` を参照しない。
- `scan` と `definition` は互いに依存しない。
- 解析の部品どうしの依存は、データを使う向き（StructureAnalyzer → LineClassifier、CallGraphBuilder → StructureAnalyzer、ReachabilityAnalyzer → CallGraphBuilder、EntrypointSuggester → StructureAnalyzer）と、インターフェースの引数と結果の型が要る向き（LineClassifier と StructureAnalyzer が受け取る `SourceFile`、ReachabilityAnalyzer が受け取る `StructureResult` と `FeatureDefinition`、`ReportModel` が持つ `AllocationResult`）に限る。
- `run` は、`writeIntermediate` の引数の型を読むので、`scan`・`structure`・`callgraph`・`reach`・`definition` に依存する。`run.json` は `core.InputText` で読み、`definition.SafeDocuments` は使わない。
- `suggest` は到達解析・按分・出力・文言・定義・Spring に依存しない。`suggest` を使ってよいのは `cli` と `app` だけである。
- AllocationEngine と ReportWriter は値だけを受け取り、ソースや解析の部品に依存しない。
- 部品のあいだに循環を作らない。

```mermaid
flowchart LR
  linecount --> scan
  structure --> scan
  structure --> linecount
  callgraph --> structure
  reach --> callgraph
  reach --> structure
  reach --> definition
  run --> scan
  run --> structure
  run --> callgraph
  run --> reach
  run --> definition
  report --> allocation
  report --> messages
  suggest --> structure
  suggest --> scan
```

文字による図：上の表と同じ。`core` への矢印（`core`・`messages` 以外のすべての部品から出る）と、`cli`・`app` からすべての部品への矢印は図では省く。

### 17.5.2 外のライブラリへの依存

| 決まり | 対象 |
|---|---|
| Spring（`org.springframework`）と picocli に依存してよいのは `cli` と `app` だけ | すべての部品 |
| `core` と `allocation` は、Java の標準ライブラリ（`java..`）と `core`・`allocation` だけに依存する純粋な Java とする | `core`・`allocation` |
| JavaParser の symbol solver（`com.github.javaparser.symbolsolver`）を使うのは `callgraph` だけ | すべての部品 |
| 構文木に SymbolResolver を付け外しするのは `callgraph.TypeResolution` だけ（ADR-013） | すべての部品 |

### 17.5.3 守り方

`cherry.fsa.ArchitectureRulesTest` に次の規則を置き、`src/main` のクラス（テストを除く）に当てる。

| 規則 | 確かめること |
|---|---|
| `componentsExposeOnlyContractTypes` | 17.2.2 の公開の決まり |
| `componentsFollowTheDependencyDirections` | 17.5.1 の許す依存の表（表にない部品と、`cli`・`app` を参照しない） |
| `componentsAreFreeOfCycles` | `cherry.fsa.(*)` の切り分けに循環がない |
| `onlyCliAndAppDependOnSpring` | Spring と picocli に依存するのは `cli`・`app` だけ |
| `coreAndAllocationArePureJava` | `core` と `allocation` は Java の標準ライブラリだけに依存する |
| `onlyCallGraphUsesTheSymbolSolver` | symbol solver を使うのは `callgraph` だけ |
| `onlyTypeResolutionAttachesASymbolResolver` | `TypeResolution` 以外は `JavaSymbolSolver.inject`・`ParserConfiguration#setSymbolResolver`・`Node#setData`／`removeData` を呼ばず、`JavaSymbolSolver`・`SymbolResolver` に依存しない。`TypeResolution` の中でも `inject` を呼ばない |

ネットワーク・クラスの読み込み・プロセス・文字コード・入力の読み方の規則（`noNetworkApis`・`analysedCodeIsNeverLoadedOrRun`・`callGraphDoesNotLoadClassesByName`・`noProcessesOrScripts`・`measurementDoesNotUseThePlatformDefaultCharset`・`untrustedInputFilesAreReadOnlyThroughInputText`・`noPolymorphicTypeHandling`）も同じテストに置く。中身は [機能以外の要件](16-non-functional.md) で定める。

規則は、その文字だけを逃れる書き方（たとえば別の名前の補助を経て同じ API を呼ぶ）で破らない。

## 17.6 中間データを RunStore に集める

- 中間データ（`intermediate/` の `run.json` と各 jsonl）の形（項目の構成）を知るのは RunStore だけとする。ほかの部品は中間データの形を知らない。
- 書くときと読むときの 1 件の形は `IntermediateRecords` 1 か所で定め、analyze の書き出し、report の読み直し、report の写し（`writeIntermediateFrom`）で同じ形を使う。
- RunStore は ①② の結果（`ScanResult`・`StructureResult`・`CallGraph`・`ReachResult`・`FeatureDefinition`・基盤コード定義・診断）を受け取り、中間データの形へ詰め替える。
- 読み直しでは、中間データを信頼できない入力として決まった項目の形にだけ読み（`IntermediateRecordReader`、1 行の上限つきの `BoundedLineReader`）、確かめたうえで `IntermediateData` と按分の入力（`AllocationInput`）を組み立てる（`IntermediateDataReader`）。
- 実行 ID と実行のディレクトリの作り方は `RunDirectories` が持つ。
- エントリポイント定義の digest（`EntrypointDigest`）は、analyze で RunStore が `run.json` に書き、report で Cli が渡された定義と比べる。
- 中間データの項目と上限は [出力](12-outputs.md)、読み直しの決まりは [report による出力のやり直し](13-report-command.md) で定める。

## 17.7 文言を Messages に集める

- ターミナル表示（進み具合・要約・見つからない起点の警告・実行のディレクトリを残した旨）と `report.md` の見出しと説明文の文言は、`Messages` だけが日本語と英語で持つ。Cli と ReportWriter は `MessageKey` と `Language` で文言を取る。
- 日本語（`JapaneseMessages`）と英語（`EnglishMessages`）は同じ鍵と同じ引数の並びを持つ。
- ある言語の文言が欠けていれば、もう一方の言語（英語が欠けていれば日本語）を使い、その鍵を一度だけ覚える（`fallbackKeys()`）。Cli がそれを診断にする。Messages は `core` にも依存しない。
- 入力の誤り・引数の誤り・内部エラーの文、`--help` の文、ひな形の先頭のコメントは日本語だけで、`Messages` を通さない（[出力](12-outputs.md)）。

## 17.8 差し込み口と差し替え

- 各部品は、インターフェースの実装として登録する。Cli はインターフェースだけを受け取るので、`FsaConfiguration` の登録を変えれば部品を差し替えられる。
- コールグラフには、呼び出しを補う差し込み口 `CallEdgeContributor` を置く。`CallGraphBuilder.create(List<CallEdgeContributor>)` で渡し、各 contributor は構造とコールグラフを受け取って足す呼び出し箇所を返す。扱いの規則は [コールグラフ](09-call-graph.md) で定める。
- 本番の構成では、`CallEdgeContributor` を 1 つも登録しない（`CallGraphBuilder.create(List.of())`）。

## 17.9 スレッドと資源

- 構文解析と構文木の走査は、スタックの大きさを決めた専用のスレッド（`ParserThread`）で動かす。コールグラフ作りも `ParsedSources#onParserThread` でこのスレッドの上で動かし、`TypeResolution` はこのスレッドの上だけで使う。
- 按分と出力は、すべて主のスレッドで行う。
- ファイル・JAR・Spring のコンテキストは、どれも try-with-resources で閉じる。`TypeResolution` は `AutoCloseable` とし、`close()` で構文木から SymbolResolver を外し、型の解決の部品の静的な表を手放す。
- スレッドの大きさと資源の上限は [機能以外の要件](16-non-functional.md) で定める。

## 17.10 部品の境目の変え方

- 部品のインターフェースと、部品の間で受け渡す型（`core` の型と各部品の結果の型）、ファイル形式を「契約」とし、その型を持つ部品を持ち主とする。
- 互換のある変更（項目・列・任意のキー・enum の値の追加、インターフェースへの default メソッドの追加）は、持ち主だけで行える。
- 互換のない変更（項目の削除・名前の変更・意味の変更、インターフェースの操作の形の変更）は、使う側と合わせて行い、ファイル形式なら `schemaVersion` の大きい方の番号を上げる（[出力](12-outputs.md)）。
- 17.3 のインターフェースの形は、互換のある追加のほかは変えない。

## 17.11 設計の判断

各判断を、背景・決定・結果・採らなかった案の形で書く。

### ADR-001 規模計測を「行の分類」と「構造の解析」に分ける

- **背景**：規模計測には、行を CODE／COMMENT／BLANK に分ける処理と、構文木でメソッドの範囲を見つけて 6 区分に振り分ける処理がある。cloc との一致は前者だけで決まる。構文解析のライブラリが Java 25 の構文のすべてを読めるとは限らず、構文解析できないファイルでも行の分類は必ず行う必要がある。
- **決定**：LineClassifier（構文木を使わない状態機械）と StructureAnalyzer（構文木でメソッドの範囲・6 区分・帰属・暗黙の役割を決める）の 2 つの部品に分ける。StructureAnalyzer は LineClassifier の結果を受け取って振り分ける。
- **結果**：cloc との一致を構文木と無関係にテストできる。構文解析が失敗しても、行の分類と総量は必ず出る。同じファイルを 2 つの部品で読むので、読む回数は増える。
- **採らなかった案**：1 つの部品にまとめる（構文解析の失敗に行の分類まで巻き込まれやすい）。

### ADR-002 到達解析を「コールグラフの構築」と「到達の判定」に分ける

- **背景**：到達解析には、型を解決して呼び出し箇所ごとの関係を作る処理と、機能ごとにエントリポイントからたどって到達・暗黙の紐づけ・最短経路を決める処理がある。前者は難しい型の解決を含み、後者は規則の組み合わせである。
- **決定**：CallGraphBuilder（全メソッドのコールグラフ）と ReachabilityAnalyzer（機能ごとの到達）に分ける。グラフは 1 回だけ作り、全体をメモリに持って、すべての機能で使い回す。
- **結果**：到達の規則を、手で作った小さなグラフでテストできる。機能が増えてもグラフを作り直さない。グラフ全体をメモリに持つ必要がある。
- **採らなかった案**：1 つの部品にまとめる（型の解決の失敗と到達の規則の誤りを切り分けにくい）。機能ごとにグラフを作る（同じ解決を機能の数だけ繰り返し、解析時間の目標を満たしにくい）。

### ADR-003 基盤コード定義の当てはめを按分で行う

- **背景**：基盤コード定義を変えて、解析をやり直さずに `report` で出し直せる必要がある。到達解析の時点で基盤コードを外すと、定義を変えたときに ② をやり直すことになる。
- **決定**：到達解析は基盤コードも含めてすべて行い、AllocationEngine が按分のときに基盤コード定義を当てはめて基盤の枠に入れる。
- **結果**：基盤コード定義の見直しを速く試せる。中間データに基盤の判断が混ざらない。基盤コードを経由する到達も記録されるので、中間データは少し大きくなる。
- **採らなかった案**：到達解析で基盤コードを外す（`report` で基盤コード定義を変えられない）。

### ADR-004 中間データの形と読み書きを RunStore に集める

- **背景**：①② の中間データは analyze で書き、report で読み直す。実行 ID を全レコードに付ける必要がある。
- **決定**：RunStore が実行 ID と実行のディレクトリを作り、中間データの形を定め、書き出しと読み直しを受け持つ。ほかの部品は中間データの形を知らない（17.6）。
- **結果**：analyze と report が必ず同じ形を使う。形を変えるときは RunStore だけを直せばよい。①② の結果を RunStore の形へ詰め替える処理が要り、RunStore は ①② の結果の型を持つ部品に依存する。中間データにはソースの断片（未解決の呼び出しの式）が入りうるが、書くのは手元の出力先だけで、外へは送らない。
- **採らなかった案**：各部品が自分の結果を書き出す（analyze と report で形がずれる）。

### ADR-005 共通の値の型を CoreModel に置く

- **背景**：シグネチャ、行数の組、分数の行数、枠の種類、implicitRole、到達の種別は、ほぼすべての部品で使う。出力の形式は共通の内部データから作る必要がある。
- **決定**：処理を持たない共通の部品 CoreModel（`core`）に、これらの不変の値の型を置く。等しさ・並び順・分数の計算もここで定める。按分の入力 `AllocationInput` も CoreModel の値の型とし、featureId・シグネチャ・パス・ruleId を値として持って、ほかの部品の型を参照しない。analyze では Cli が各部品の結果から、report では RunStore が中間データから、同じ `AllocationInput` を組み立てる。
- **結果**：シグネチャの正規形と分数の計算が 1 か所で決まり、部品の間でずれない。AllocationEngine は CoreModel だけに依存する。CoreModel を変えると多くの部品に響くので、値の型だけを置き、規則は入れない。
- **採らなかった案**：各部品が自分用の型を持ち、境目で変換する（変換が増え、シグネチャの比較や分数の扱いがずれる）。按分の入力の型を RunStore に持たせる（AllocationEngine が RunStore に依存し、按分の規則のテストに中間データの形が入り込む）。

### ADR-006 エントリポイント候補の抽出を独立した部品にする

- **背景**：`suggest-entrypoints` は到達解析も按分も使わず、アノテーションの付いたメソッドを拾うだけである。拾う対象のアノテーションは増えうる。
- **決定**：EntrypointSuggester（`suggest`）を独立した部品にし、StructureAnalyzer の結果（型とメソッドのアノテーション）から候補を拾う。到達解析・按分・出力・文言・定義・Spring に依存しない。
- **結果**：拾う対象を増やすときは、この部品だけを直せばよい。部品が 1 つ増える。
- **採らなかった案**：CLI の中に置く（CLI がアノテーションの規則まで持ち、変わる理由が混ざる）。

### ADR-007 表示の文言を Messages に集める

- **背景**：md レポートとターミナル表示は、同じ指定（`--lang`）で日本語と英語を切り替える。
- **決定**：Messages が言語ごとの文言を持ち、Cli と ReportWriter がそこから文言を取る。ある言語の文言が欠けていれば、もう一方の言語を使ってその件を記録する（17.7）。
- **結果**：表示の言語が必ずそろう。言語の追加は 1 か所で済む。文言を変えるときは、Cli と ReportWriter の両方の表示を確かめる必要がある。
- **採らなかった案**：各部品が自分の文言を持つ（同じ言葉の訳がずれる）。

### ADR-008 解析の流れの組み立てを Cli が持つ

- **背景**：analyze と report では、呼ぶ部品と順番が違う（report は中間データから按分と出力だけを行う）。部品は疎結合にする必要がある。
- **決定**：どの部品をどの順で呼ぶかは Cli（各コマンドのクラス）だけが決める。起動の `ApplicationRunner` は引数を picocli に渡すだけにする。解析の部品どうしの依存は、データを使う向きとインターフェースの型が要る向き（17.5.1）だけにし、循環を作らない。
- **結果**：report は解析の部品を使わずに動く。各部品は単独でテストできる。Cli は多くの部品に依存するので、Cli には流れの組み立てと表示だけを置き、規則は入れない。
- **採らなかった案**：流れを組み立てる専用の部品を Cli と別に作る（コマンドが 3 つの規模では部品が増えるだけで利点が小さい）。各部品が次の部品を呼ぶ数珠つなぎにする（report のように途中から始める流れが作りにくく、部品が密に結びつく）。

### ADR-009 部品の境界をパッケージと ArchUnit で守る

- **背景**：17.5 の依存の向きと 17.2.2 の公開の決まりを、作っている間ずっと守る必要がある。
- **決定**：部品ごとに 1 つの Gradle プロジェクトの中で Java のパッケージを分け、実装を package-private にし、境界の違反は ArchUnit のテストで `./gradlew check` のたびに検出する。
- **結果**：ビルドは 1 つのプロジェクトのまま単純に保てる。違反はコンパイルではなくテストで見つかる。
- **採らなかった案**：Gradle のサブプロジェクトに分ける（ビルドの設定が部品の数だけ増える）。JPMS（`module-info.java`）で強制する（Spring Boot と依存ライブラリをモジュールとして扱う手間が大きい）。

### ADR-010 Spring Boot と picocli の上で動かす

- **背景**：fsa は手元で手動実行する CLI である。サブコマンド・`--help`・引数の検証が要る。部品の組み立て、ログの切り替え、終了コードの受け渡しの仕組みも要る。
- **決定**：ツール自体を Spring Boot（Web サーバーなし、`spring-boot-starter` だけ）の上で作り、`ApplicationRunner`（`FsaRunner`）をツールの入口にする。引数の解釈は picocli に任せ（`PicocliSpringFactory` でつなぐ）、引数を Spring の設定値としては読ませない（`setAddCommandLineProperties(false)`）。Web の種類は「なし」に固定し、起動のロゴと起動時のログを出さない。Spring に依存してよいのは `cli` と `app` だけとし、部品の中には Spring のアノテーションを書かない。
- **結果**：部品の組み立てと終了コードを Spring Boot の仕組みで扱える。部品は Spring を知らないので、単独でテストできる。同梱するライブラリが Spring の分だけ増え、通信の仕組みを持つものもあるので、使わない・無効にする条件つきで同梱する（[技術の選択](18-tech-stack.md)）。
- **採らなかった案**：Spring Boot の `ApplicationArguments` だけで引数を扱う（サブコマンド・`--help`・検証がない）。Spring を使わず、picocli と自前の組み立てだけにする（部品の登録・ログの切り替え・終了コードの受け渡しを自前で作ることになる）。

### ADR-011 Java ソースの構文解析に JavaParser を使う

- **背景**：Java 25 の構文を読める、同梱できるライセンスの構文解析のライブラリが要る。
- **決定**：JavaParser（言語の水準 `JAVA_25`）を使う。LGPL-3.0 と Apache-2.0 の二重ライセンスのうち Apache-2.0 の側を選ぶ。Java 25 の構文を読めることを、構文解析の部品を作る前にテストで確かめる。
- **結果**：構文木と、同じ作者の型の解決の部品（symbol solver）を合わせて使える。
- **採らなかった案**：javac の構文木の API（利用者の環境に JDK が要り、API が低い水準である）。Eclipse JDT（EPL-2.0 で、同梱に注意が要る）。Spoon（JavaParser が Java 25 に対応できないときの代わりの候補にとどめる）。

### ADR-012 呼び出し先の型の解決に symbol solver を使い、決まらないときだけ自前の解決に戻す

- **背景**：呼び出し先を正しく決めるには、受け手と引数の型の解決が要る。型の解決を自前で作ると、作る量が多く精度も下がる。
- **決定**：呼び出し先の型の解決には JavaParser の symbol solver（ソース → JDK → 依存 JAR の順の `CombinedTypeSolver`）を使い、決まらない式（メソッドの呼び出し・`new`・`this(...)`・`super(...)`）だけ自前の解決（`FallbackResolver`）に戻す。依存 JAR はクラスファイルのバイト列として読むだけで、クラスローダーに読み込まない。
- **結果**：ラムダ・ジェネリクスを含む呼び出しも解決できる。部品の失敗は未解決の理由（`RESOLVER_ERROR`）として見える。
- **採らなかった案**：自前の解決を広げてすべてを扱う（作る量が多く精度が下がる）。依存 JAR を渡したときだけ symbol solver を使う（ソースの中の型の解決の精度が上がらない）。

### ADR-013 型の解決の部品を TypeResolution に閉じ込める

- **背景**：JavaParser の symbol solver の一部（record の暗黙の読み出しと正準コンストラクタ、record の成分のフィールド、ラムダ・メソッド参照を引数にする呼び出しの型の推論など）は、渡した TypeSolver を使わず、構文木の `Node#getSymbolResolver()` を経て解決する。構文木に SymbolResolver が付いていないと、これらの解決が失敗する。一方で、構文木は構造の解析と候補の抽出も使い、型の解決の部品（通信をせず、クラスを読み込まないもの）を限った場所で組み立てる必要がある。
- **決定**：型の解決の部品の組み立ては `callgraph.TypeResolution` 1 か所で行う。`TypeResolution` は、組み立ててから `close()` までのあいだだけ、構造の解析の全構文木（すべての CompilationUnit）に、同じ根の部品を使う `JavaSymbolSolver` を SymbolResolver として付ける（`Node#SYMBOL_RESOLVER_KEY` の data）。付けた構文木を覚えて `close()` で外すので、`JavaSymbolSolver.inject` は使わない。構文木に SymbolResolver を付け外しできるのは `TypeResolution` だけとし、`onlyTypeResolutionAttachesASymbolResolver` で守る。1 回の実行で 1 つだけ作り、構文解析の専用スレッドの上だけで使う。
- **結果**：record・ラムダ・入れ子の型を含む呼び出しも解決できる。付ける部品は解決の部品の根と同じなので、読むものは変わらない。外すので、構文木を後で使う部品にも、同じ JVM の次の解析にも残らない。
- **採らなかった案**：構文を読む側（`structure`）の構文解析の設定に SymbolResolver を付ける（作る順番が合わず、型の解決の部品の作り方も変わる）。record の読み出しと成分だけを自前の解決で扱う（ラムダ・stream・入れ子の型の失敗が残る）。

### ADR-014 上書きへの広げは、ソースの中の子の型の上書きすべてを到達先とする

- **背景**：インターフェース・親クラス経由の呼び出しは、実行時にどの実装が動くかが静的には決まらない。
- **決定**：受け手の宣言の型と、ソースの中のその子の型の上書きすべてを呼び出し先とする（[コールグラフ](09-call-graph.md)）。
- **結果**：実装の取りこぼしで機能の規模が小さく出ることを防ぐ。到達先は多めに出る。
- **採らなかった案**：抽象メソッド・インターフェースのときだけ広げる（具体のクラスの上書きを取りこぼす）。実装が 1 つのときだけ到達とする（実装が複数あると到達が消える）。

### ADR-015 たどれなかった呼び出しは黙って捨てない

- **背景**：呼び出し先が決まらない式を黙って捨てると、到達の取りこぼしが利用者に見えない。
- **決定**：たどれなかった呼び出しは、外部の呼び出しか未解決の呼び出し（理由つき）として必ず数える。書かれていない呼び出し（try-with-resources の暗黙の `close()`、record の暗黙の正準コンストラクタ）と、抽象メソッドの宣言への呼び出しにも同じ方針を当てる。個々の扱いは ADR-016〜ADR-019 とする。
- **結果**：`report.md` の要確認と `unresolved.jsonl` で、たどれなかった箇所をすべて確かめられる。
- **採らなかった案**：外部の呼び出しかどうか分からないものを外部の呼び出しとして数える（取りこぼしが見えない）。

### ADR-016 record の暗黙の正準コンストラクタ

- **背景**：型の解決の部品は、`new R(...)` の呼び出し先として、ソースに書かれていない record の正準コンストラクタを返すことがある。
- **決定**：コールグラフの結び付けで、その record のコンパクトコンストラクタ（引数の数が合うとき）に結び付ける。結び付けられないソースのコンストラクタは、`NOT_IN_SOURCE` の未解決（診断の文に `unmapped source constructor <型>`）にして見えるようにする。
- **結果**：record の生成からコンパクトコンストラクタへの到達が取れる。取りこぼしは未解決として見える。
- **採らなかった案**：結び付けだけ行い、結び付けられないものは記録しない（取りこぼしが見えない）。自前の解決に任せる（引数の型が決まらないと `AMBIGUOUS` になりうる）。

### ADR-017 抽象メソッドの宣言への辺

- **背景**：呼び出し先が本体のないソースのメソッド（インターフェースの抽象メソッドなど）のとき、上書きへの広げだけでは、宣言そのものが到達先に入らず、実装がソースにない場合に呼び出しが消える。
- **決定**：静的に決まった呼び出し先が本体のないソースのメソッドなら、広げた先にその宣言を加える。本体のある実装が 1 つもなければ、`NO_IMPLEMENTATION` の未解決も出す（ラムダ・無名クラスなどの例外は [コールグラフ](09-call-graph.md) で定める）。`dispatchTargetCount` は宣言を含めて数える（[コールグラフ](09-call-graph.md)）。
- **結果**：宣言のメソッドにも到達が記録される。実装がソースにないことが利用者に見える。
- **採らなかった案**：実装がないときも `NO_IMPLEMENTATION` を出さない（実装がソースにないことは利用者が知りたい）。`dispatchTargetCount` に宣言を数えない（辺の数とずれる）。

### ADR-018 暗黙の close() の型が決まらないとき

- **背景**：try-with-resources は、資源ごとに書かれていない `close()` を呼ぶ。資源の型が決まらないことがある。
- **決定**：資源の静的な型の、引数のない `close()` への呼び出しとして扱い、書かれた `r.close()` と同じ規則を当てる。型が見つからなければ `NOT_IN_SOURCE`（重なりなら `AMBIGUOUS`）、部品が失敗すれば `RESOLVER_ERROR` の未解決にする。
- **結果**：資源の `close()` の実装への到達が取れ、取りこぼしは未解決として見える。
- **採らなかった案**：資源の型がソースの型のときだけ辺を作り、ほかは記録しない（取りこぼしが見えない）。

### ADR-019 record・enum の中の this(...)・super(...)

- **背景**：record・enum（入れ子のものを含む）の中の `this(...)` に対して、型の解決の部品は、囲む型と違う型のコンストラクタを返すことがある。
- **決定**：囲む型がクラスでなければ（record・enum の中では）、型の解決の部品を使わず、自前の解決でその型のコンストラクタを決める（[コールグラフ](09-call-graph.md)）。
- **結果**：record・enum のコンストラクタの間の呼び出しが、囲む型のコンストラクタに正しく結び付く。
- **採らなかった案**：部品が返したコンストラクタの型が囲む型と違うときだけ捨てて、自前の解決に回す（部品の返す値を確かめる手順が増え、囲む型がクラスでないときの扱いが 2 通りに分かれる）。

### ADR-020 行数を正確な分数で按分する

- **背景**：按分では行数を機能の数や呼び出し回数で割る。小数で計算すると誤差で「各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量」の整合が崩れる。
- **決定**：按分の値は `core.Fraction`（`BigInteger` の分子と分母、既約）で持ち、計算の途中で丸めない。`double` は使わない。丸めは表示のときだけ行い（`DisplayRounding`）、整合の判定は正確な値で行う（[按分と総量の整合](11-allocation.md)）。分数は Java の標準ライブラリだけで作り、追加の依存を使わない。
- **結果**：総量の整合を厳密に判定できる。出力には正確な分数と表示の値の両方を持たせる。
- **採らなかった案**：`double` で計算して最後に丸める（誤差で整合が崩れる）。`BigDecimal` で桁を決めて計算する（割り切れない値で丸めが要る）。

### ADR-021 glob の変換を core に置く

- **背景**：除外の glob（`scan`）と、基盤コード定義の `FILE`・`GLOB` の当てはめ（`allocation`）は、同じ glob の書き方を使う。`scan` と `allocation` は互いに依存しない。
- **決定**：glob の変換（`Glob`）を `core` に置き、両方から使う。glob は自前で正規表現に変換する（[入力の形式](06-inputs.md)）。
- **結果**：glob の解釈が 1 か所で決まり、除外と基盤の当てはめでずれない。
- **採らなかった案**：`scan` に置いて `allocation` から使う（`allocation` が純粋な `core` だけへの依存でなくなる）。
