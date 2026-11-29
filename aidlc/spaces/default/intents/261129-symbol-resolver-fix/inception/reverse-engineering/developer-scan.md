# 開発者のコードの走査（intent symbol-resolver-fix）

- 走査の幅：焦点の走査（既存の codekb は STALE。前回は guava-cve-fix の全体の走査）。深さ Minimal。
- 基準のコミット：cb0fdd22e3b21515337e6d6fc1e4bd48352f9efa
- ビルド・テスト・プログラムは動かしていない。JDK の `javap` で、同梱の `javaparser-symbol-solver-core-3.28.2.jar`（`build/self-analysis-cp/`）のクラスファイルを読んだだけ。
- 不具合の再現の出力（`samples/self-analysis/output/20261129T063122Z-dac2ab4c/`）は、ソースではなく診断の材料として読んだ。

## Developer Code Scan Results

### Scan Coverage
- **Analyzed deeply**:
  - src/main/java/cherry/fsa/structure/
  - src/main/java/cherry/fsa/callgraph/
  - src/test/java/cherry/fsa/callgraph/
  - src/test/java/cherry/fsa/structure/
- **Skimmed only**:
  - src/main/java/cherry/fsa/reach/（型の宣言、`BreadthFirstReachabilityAnalyzer` の到達の手順、`ImplicitLinker`）
  - src/main/java/cherry/fsa/run/（型の宣言、`FileSystemRunStore` が `unresolved.jsonl` を書くところ）
  - src/main/java/cherry/fsa/scan/（型の宣言、`DefaultProjectScanner.scan`）
  - src/main/java/cherry/fsa/suggest/（型の宣言、`DefaultEntrypointSuggester`、`MappingDescriber` が構文木を読むところ）
  - `src/main/java/cherry/fsa/cli/AnalyzeCommand.java` の 290〜305 行（呼び出しの順番）、`src/test/java/cherry/fsa/ArchitectureRulesTest.java` の 219〜249 行（`JavaSymbolSolver.inject` の禁止）
  - 前回の intent が変えた版（`gradle/libs.versions.toml`、`build.gradle.kts` の constraints、`gradle/wrapper/gradle-wrapper.properties`、`gradle.lockfile`、`gradle/runtime-dependency-allowlist.csv`、`NOTICE`、`.github/workflows/`）
- **Left out**:
  - build/（ビルドの出力。ただし同梱の依存 JAR を `javap` で読むためだけに `build/self-analysis-cp/` の JAR を開き、`build/self-analysis-verbose/` の出力を診断として見た）
  - .gradle/、buildSrc/build/
  - AI-DLC 自身の導入物（.claude/、aidlc/）

### Packages Found
- cherry.fsa.structure — 部品 — Java 25 — JavaParser で構文解析し、型・メソッド・6区分を決める。構文木を `ParsedSources` で後ろの部品へ渡す
- cherry.fsa.callgraph — 部品 — Java 25 — 呼び出しの式を集め、型の解決（ソース → JDK → 依存 JAR）と自前の解決で呼び出し先を決める
- cherry.fsa.reach — 部品 — Java 25 — 幅優先の到達（skimmed）
- cherry.fsa.run — 部品 — Java 25 — 中間データの書き出しと読み直し（skimmed）
- cherry.fsa.scan — 部品 — Java 25 — モジュールと対象ファイルの列挙（skimmed）
- cherry.fsa.suggest — 部品 — Java 25 — エントリポイントの候補（skimmed）

### Build System
- **Type**: Gradle 9.9.2（Wrapper、Kotlin DSL）
- **Config Files**: `build.gradle.kts`、`gradle/libs.versions.toml`、`gradle.lockfile`、`gradle/wrapper/gradle-wrapper.properties`
- **Build Dependencies**: callgraph → structure（`StructureResult`・`ParsedSources`）、reach → callgraph・structure、run → callgraph・structure・reach、suggest → structure・scan（前回の記録から変わらない）

### APIs Discovered
- Java の内部の契約 — `structure.StructureAnalyzer#analyze`、`structure.ParsedSources`（`compilationUnit(path)`・`signatureOf`・`typeDeclaration`・`onParserThread`）、`callgraph.CallGraphBuilder#build(StructureResult, ClasspathSpec)` — 外部の API の変更はない

### Frameworks & Libraries
- JavaParser core — 3.28.2 — 構文解析（言語の水準 JAVA_25）
- JavaParser symbol-solver-core — 3.28.2 — 型の解決（`JavaParserFacade`・`CombinedTypeSolver`・`ReflectionTypeSolver`・`JarTypeSolver`）
- guava — 33.7.2-jre（前回の intent が constraints で上げた）— symbol-solver の推移的な依存
- javassist — 3.31.0-GA — 依存 JAR のクラスファイルの読み込み

### Test Coverage
- **Test Directories**: `src/test/java/cherry/fsa/callgraph/`（9 ファイル、1,902 行）、`src/test/java/cherry/fsa/structure/`（3 ファイル、1,018 行）
- **Test Frameworks**: JUnit Jupiter、AssertJ
- **Coverage Config**: present（JaCoCo、行 80%）

### Code Quality Indicators
- **Linting**: Error Prone（`build.gradle.kts`）、Spotless
- **CI/CD**: `.github/workflows/ci.yml`、`.github/workflows/release.yml`（download-artifact は v8.0.2、upload-artifact は v7.0.2）
- **Documentation**: 日本語の Javadoc。`TypeResolution` の Javadoc が「構文木に `JavaSymbolSolver.inject` はしない」と設計の判断を書いている

### Technical Debt Signals
- 構文木に SymbolResolver がない（下の Handoff Summary）。record と多相の式の解決が系統的に失敗し、`RESOLVER_ERROR` に入る。
- `SymbolSolverCallGraphBuilder.Builder#resolved`（653〜689 行）は `declaration.declaringType()`（665 行）を `resolveExpression` の try（316〜328 行）の外で呼ぶ。record の暗黙の読み出しの宣言（`ImplicitGetterMethod`）が返ると、`declaringType()` が `RecordDeclaration.resolve()` を呼んで IllegalStateException になり、捕まらずに内部エラー（終了コード 3）になりうる。いまは `facade.solve` の中で先に失敗しているので表に出ていない。
- テストに、record の読み出しの呼び出し（`line.id()`）、compact constructor の中で成分を引数にする呼び出し、record の読み出しを引数にする呼び出しの確かめがない。record のテストは正準コンストラクタ（`new Line("a", 1)`）だけで、これは型の解決が失敗しても `implicitConstructor` の自前の解決で通る。
- `SymbolSolverCallGraphBuilderTest#failuresWithAKnownReceiverAreNotReceiverUnknown`（209 行）は `shapes.stream().map(Shape::area).collect(...)` を `RESOLVER_ERROR` と期待する。同じ原因（`MethodCallExprContext.inferTypeVariablesFromPolyExpressionArguments` → `Expression.calculateResolvedType()`）の症状を期待値にしている可能性が高い（未確認の推測）。
- `SymbolSolverCallGraphBuilder` 1079 行、`TypeHierarchy` 638 行（前回から変わらない）。

## Handoff Summary
- **Intent-relevant finding**: CompilationUnit を作るのは `src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java` の 1 か所だけです（97〜98 行の `new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_25))`、311 行の `parser.parse(text)`）。この ParserConfiguration には SymbolResolver がなく、ほかに読み直し・別の構成・共有のキャッシュはありません。「一部の CompilationUnit だけ解決の部品なしで解析されている」という仮説は当たらず、**すべての CompilationUnit が SymbolResolver なし**です。callgraph はその構文木をそのまま使い、`TypeResolution.create`（`TypeResolution.java` 102〜110 行）が作る `JavaParserFacade.get(root)` を直接呼びます（52 行の Javadoc のとおり意図した設計で、`ArchitectureRulesTest` 219〜249 行が `JavaSymbolSolver.inject` を禁じる）。ところが symbol-solver 3.28.2 の一部の経路は TypeSolver を受け取らず、構文木の `Node.resolve()`／`Type.resolve()`／`calculateResolvedType()` を呼び、それが `Node.getSymbolResolver()` で CompilationUnit の `SYMBOL_RESOLVER_KEY` を探して、なければ `IllegalStateException: Symbol resolution not configured ...` を投げます。javap で確かめたその経路：record の `JavaParserRecordDeclaration$ImplicitGetterMethod.getReturnType()`（`Parameter.getType().resolve()`）と `declaringType()`（`RecordDeclaration.resolve()`）、成分のフィールド `JavaParserRecordDeclaration$2.getType()`、`CanonicalRecordConstructor.getParam()`・`declaringType()`、`RecordDeclarationContext.fieldsExposedToChild()`、`ClassOrInterfaceDeclarationContext.fieldsExposedToChild()`、`MethodCallExprContext.inferTypeVariablesFromPolyExpressionArguments()`、`TypeExtractor` のラムダ・メソッド参照、`LambdaExprContext.solveSymbolAsValue()`、`JavaParserTypeAdapter.containerType()`・`getDeclaredAnnotations()`、`JavaParserFacade.solve(ExplicitConstructorInvocationStmt, boolean)`。例外は `SymbolSolverCallGraphBuilder` の 323〜328 行（式）と 881〜884 行（引数の型、"argument type unknown"）で捕まり、`reasonOf`（605〜611 行）が UnsolvedSymbolException 以外の失敗を `RESOLVER_ERROR` にします。JDK の呼び出し（`Objects.requireNonNull(runId, ...)`）も外部の呼び出しとして数えられず未解決になり、ソースのメソッドへの呼び出しは辺がなくなって到達が切れます。自己解析の `unresolved.jsonl` では 2,261 件の `RESOLVER_ERROR` のうち、呼び出し元が record の中のものが 406 件、入れ子の型が 209 件、残り 1,646 件も見本の多くが record の読み出し（`feature.featureId()`・`file.relativePath()`）か、それを引数に持つ呼び出しでした（このリポジトリは record の宣言が約 99）。
- **Risks / follow-up**:
  - 直し方の候補（どれを選ぶかは要件の段階で決める）：
    1. （推奨）`TypeResolution.create` で、`ParsedSources` のすべての CompilationUnit に、同じ `root`（`CombinedTypeSolver`）を使う `JavaSymbolSolver` を `setData(Node.SYMBOL_RESOLVER_KEY, ...)` で付け、`close()` で `removeData` する。型の解決の部品は今と同じ安全なもの（ソース → JDK のシステムのモジュール → javassist で読むだけの JAR）なので、クラスの読み込みやネットワークの禁止は保てる。ただし「構文木に型の解決の部品を差し込まない」という設計の判断（`TypeResolution` の Javadoc、ArchUnit の `analysedCodeIsNeverLoadedOrRun`）を、理由とともに見直す必要がある。`inject` を呼ばずに `setData` で同じことをするのは、規則の文字は守っても趣旨を変えるので、規則の側を明示的に直すべき。
    2. structure の ParserConfiguration に SymbolResolver を設定する。structure は symbol-solver に依存できない（ArchUnit）うえ、`SourceTypeSolver` が `StructureResult` を必要とするので順番が合わない。遅延して委ねる SymbolResolver を挟む必要があり、1 より複雑。
    3. 自前の解決（`FallbackResolver`）で record の読み出しと成分を扱う。JDK の呼び出しと多相の式の失敗は残るので、部分的な対処にとどまる。
  - 直すと解決できる呼び出しが増え、`externalCallCount`・辺・未解決の件数が変わる。既存のテストの期待値（とくに 209 行の `RESOLVER_ERROR`）と、`ResourceUsageTest` の「部品と名前ごとに 1 回」の確かめが変わりうる。`JavaSymbolSolver` も `JavaParserFacade.get(typeSolver)` を使うので、同じ `root` を渡せば表は共有される見込み。
  - `resolved()` の 665 行が try の外で `declaringType()` を呼ぶ件（上の負債）は、直した後に record の読み出しが解決されるようになったときの通り道になる。`declaringType()` が成功するようになるので例外の心配は減るが、record の読み出しは 687〜688 行のとおり外部の呼び出しとして数えるだけ（到達には使わない）になることを、期待値として確かめる。
  - 回帰のテストに要るもの：record の読み出しの呼び出し、compact constructor の中の `Objects.requireNonNull(成分, ...)`、record の読み出しを引数にするソースのメソッドの呼び出し（辺ができること）、入れ子の型の中の呼び出し、ラムダ・メソッド参照を引数にする JDK の呼び出し。
