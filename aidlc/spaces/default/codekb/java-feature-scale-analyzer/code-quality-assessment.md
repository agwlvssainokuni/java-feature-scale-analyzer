# コードの品質の評価

## テスト

- 本体：`src/test/java/cherry/fsa/` に約 70 のテストのクラス（約 15,800 行）。buildSrc：`buildSrc/src/test/kotlin/cherry/fsa/notice/` に 5 クラス。`@Test` は合わせて約 556（intent guava-cve-fix の時点。その intent で `BootJarContentsTest` に guava の版の確かめを足した）。
- 種類：パッケージごとの単体テスト、フィクスチャに対して CLI を実行する end-to-end テスト（`app/AnalyzeEndToEndTest`・`AllocationEndToEndTest`・`CallGraphEndToEndTest`・`InputsEndToEndTest`・`SuggestEndToEndTest`）、性能（`AllocationPerformanceTest`）、資源の使い方（`callgraph/ResourceUsageTest`）、Java 25 の構文の確かめ（`structure/JavaParserJava25ProbeTest`）、cloc との比較（`cloc/ClocComparisonTest`。CI の Linux では `FSA_REQUIRE_CLOC=true`）、JAR の中身（`packaging/BootJarContentsTest`、`bootJarTest` だけで動く）。
- callgraph のテスト（9 ファイル、1,902 行）と structure のテスト（3 ファイル、1,018 行）は、本番と同じ `StructureAnalyzer.create()` で構文木を作る（`callgraph/Sources.java`）。
- カバレッジ：JaCoCo 0.8.16、行カバレッジ 80% を下回ると `./gradlew check` が失敗。
- 文字コード：テストの JVM に `stdout.encoding`・`stderr.encoding`・`file.encoding` を UTF-8 で渡す（Windows の CI のため）。

## 静的な確かめと設計の規則

- Error Prone 2.53.0、`-Werror -Xlint:all,-processing,-serial`（違反でビルドが失敗）。
- Spotless：palantir-java-format、ライセンスヘッダー（フィクスチャの `.java` と buildSrc の `.kt` はヘッダーだけ）、行末の空白、末尾の改行。
- `ArchitectureRulesTest`（ArchUnit 1.5.1）：契約の型だけを公開、Spring と picocli は `cli`・`app` だけ、`core`・`allocation` は純粋な Java、依存の向き、循環なし、ネットワークの API なし、解析対象を読み込まない・動かさない（`analysedCodeIsNeverLoadedOrRun`：`URLClassLoader`・`ClassLoaderTypeSolver`・`JavaSymbolSolver.inject`・Guava のネットワークまわりを禁止）、`callgraph` で名前からクラスを読み込まない、symbol-solver は `callgraph` だけ、既定の文字コードを使わない、信頼できない入力は `InputText` だけ、多態の型の扱いなし、プロセスやスクリプトを起動しない。

## CI/CD

- `.github/workflows/ci.yml`：push と pull request（main）で、ubuntu-24.04・macos-15・windows-2025 の `./gradlew check`、`bootJar`、`java -jar ... --version`・`--help`。テストの結果と JaCoCo の報告を保存。main への push では `dependency-submission`（依存の一覧を依存グラフへ送る。書き込みの権限はこのジョブだけ）。
- `.github/workflows/release.yml`：タグ `v*.*.*` で、タグが main の上にあることと版の一致 → 3 OS の check → JAR と SHA-256 → Releases の下書き（公開は手動）。`download-artifact` は v8.0.2、`upload-artifact` は v7.0.2（intent guava-cve-fix）。
- Actions はコミットの識別子で固定し、`persist-credentials: false`、既定の権限は読み取りだけ。
- Dependabot：gradle と github-actions を週 1 回。

## 文書

- `README.md`（日本語）・`README.en.md`：使い方、定義ファイル、出力、終了コード、既知の限界、リリースの手順、ライセンス。
- 本体のクラスは日本語の Javadoc で、要件の ID を引く。

## 評価（3 段階）

| 観点 | 評価 | 根拠 |
|---|---|---|
| 命名の明快さ | good | 部品・役割が名前に表れる（`SafeJarTypeSolver`・`BoundedLineReader` など） |
| 関数の大きさ | fair | ほとんどは小さいが、`SymbolSolverCallGraphBuilder`（1079 行）・`TypeHierarchy`（638 行）が大きい |
| 誤りの扱い | fair | 入力の誤り・整合の NG・内部エラーを終了コードで分け、続けられる問題は診断に残す。ただし型の解決の部品の構成の誤り（下の既知の不具合）も式ごとの `RESOLVER_ERROR` に吸収され、`--verbose` の debug のログにしか出ない |
| テストの存在 | fair | 全部品に単体テスト、end-to-end、設計の規則、JAR の中身。ただし record の読み出しの呼び出しの解決を確かめるテストがない |
| 重複 | good | jsonl・json・csv が同じ行（`ReportRows`）から書く |
| 使われないコード | good | TODO / FIXME / HACK は 0 件 |

## 既知の不具合：構文木に SymbolResolver がなく、record などの解決が失敗する（intent symbol-resolver-fix）

### 症状

このリポジトリ自身を解析すると（`samples/self-analysis/`）、未解決の呼び出しが 2,896 件、うち `RESOLVER_ERROR` が 2,261 件（ほかは `RECEIVER_UNKNOWN` 368、`NOT_IN_SOURCE` 178、`AMBIGUOUS` 86、`NO_IMPLEMENTATION` 3）。`--verbose` には `SymbolSolverCallGraphBuilder` から `java.lang.IllegalStateException: Symbol resolution not configured: to configure consider setting a SymbolResolver in the ParserConfiguration` が出る（"argument type unknown" など）。到達が切れて、code の行の約 62% が `UNREACHED` の枠に入る。失敗する式の例：record の compact constructor の中の `Objects.requireNonNull(runId, "runId")`・`List.copyOf(shares)`、record の読み出し `feature.featureId()`・`file.relativePath()`・`totals.allocated()`、それを引数に持つ呼び出し（`featureIds.add(feature.featureId())`・`new PlatformMatcher(input.platformRules(), ...)`）。呼び出し元の内訳は、record の中が 406 件、入れ子の型が 209 件、そのほかが 1,646 件（見本の多くは record の読み出しか、それを引数に持つ呼び出し）。このリポジトリには record の宣言が約 99 ある。

### 原因（コードで確かめたこと）

1. CompilationUnit を作るのは `src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java` の 1 か所だけ（97〜98 行の `new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_25))`、311 行の `parser.parse(text)`）。この構成は SymbolResolver を持たない。ほかに構文解析し直す場所・別の ParserConfiguration・構文木の共有のキャッシュはない（`ParsedSources` が同じ構文木を `callgraph` と `suggest` に渡すだけ）。つまり「一部の構文木だけ解決の部品なしで作られている」のではなく、**すべての構文木に SymbolResolver がない**。
2. これは意図した設計：`src/main/java/cherry/fsa/callgraph/TypeResolution.java` の 52 行の Javadoc「`JavaParserFacade#get(TypeSolver)` を直接使い、u2 の構文木に `JavaSymbolSolver.inject` はしない」、102〜110 行で `CombinedTypeSolver` と `JavaParserFacade.get(root)` を作る。`ArchitectureRulesTest` の `analysedCodeIsNeverLoadedOrRun`（219〜249 行）が `JavaSymbolSolver.inject` の呼び出しを禁じる。
3. ところが JavaParser symbol-solver 3.28.2 の部品の一部は、渡された TypeSolver を使わずに構文木の `resolve()`／`calculateResolvedType()` を呼び、`Node.getSymbolResolver()` が CompilationUnit の `SYMBOL_RESOLVER_KEY` を見つけられずに上の `IllegalStateException` を投げる。record の扱いはほぼこの経路に乗る（`technology-stack.md` の「JavaParser symbol-solver の使い方と限界」に、クラスファイルで確かめた経路の一覧）。
4. `SymbolSolverCallGraphBuilder` は例外を式ごとに捕まえて続ける：式の解決は 323〜328 行、引数の型は 881〜884 行（"argument type unknown"、`ArgumentType.UNKNOWN`）。`reasonOf`（605〜611 行）は `UnsolvedSymbolException` 以外の失敗を `RESOLVER_ERROR` にする。自前の解決（`FallbackResolver`）は JDK のメソッドを知らないので、JDK の呼び出しは「外部の呼び出し」として数えられずに未解決になる。ソースのメソッドへの呼び出しは辺ができず、`reach` の幅優先が先へ進めない。
5. テストで見つからなかった理由：callgraph のテストの record は正準コンストラクタの呼び出し（`new Line("a", 1)`・`Pt::new`）だけで、型の解決が失敗しても `implicitConstructor` の自前の解決（BR3.4）で辺ができる。record の読み出しの呼び出し、compact constructor の中の成分の参照、record の読み出しを引数にする呼び出しを確かめるテストがない。`SymbolSolverCallGraphBuilderTest#failuresWithAKnownReceiverAreNotReceiverUnknown`（209 行）は `shapes.stream().map(Shape::area).collect(Collectors.toList())` を `RESOLVER_ERROR` と期待しており、同じ原因（`MethodCallExprContext` の多相の引数の推論が `calculateResolvedType()` を呼ぶ）の症状を期待値にしている可能性が高い（推測。実行しての確認はしていない）。

### 直し方の候補（選ぶのは要件の段階）

1. **（推奨）`TypeResolution` で構文木に同じ型の解決の部品を付ける**：`create` で `ParsedSources` のすべての CompilationUnit に、同じ `root`（`CombinedTypeSolver`）を使う `JavaSymbolSolver` を `setData(Node.SYMBOL_RESOLVER_KEY, ...)` で付け、`close()` で `removeData` する（同じ JVM の 2 回目の解析に残さない）。型の解決の部品は今と同じ（ソース → JDK のシステムのモジュール → javassist で読むだけの JAR）なので、解析対象を読み込まない・ネットワークに接続しない約束は保てる。`JavaSymbolSolver` の中も `JavaParserFacade.get(typeSolver)` を使うので、同じ `root` を渡せば結果の表も共有される見込み。設計の判断（`TypeResolution` の Javadoc）と ArchUnit の規則を、理由とともに明示的に直す必要がある（`inject` を呼ばずに `setData` で同じことをして規則の文字だけを避けるのは避ける）。
2. structure の ParserConfiguration に SymbolResolver を設定する：structure は symbol-solver に依存できず（ArchUnit）、`SourceTypeSolver` が `StructureResult` を必要とするため順番も合わない。遅延して委ねる部品が要り、1 より複雑。
3. 自前の解決で record の読み出しと成分を扱う：JDK の呼び出しと多相の式の失敗は残るので、部分的な対処にとどまる。

### 直すときに気をつけること

- 解決できる呼び出しが増えると、`externalCallCount`・辺・未解決の件数、フィクスチャの end-to-end の期待値、`ResourceUsageTest` の「部品と名前ごとに 1 回」の確かめが変わりうる。
- `Builder#resolved`（653〜689 行）は `declaration.declaringType()`（665 行）を `resolveExpression` の try（316〜328 行）の外で呼ぶ。いまは record の暗黙の読み出しの宣言が `solve` から返る前に失敗しているので表に出ていないが、構成だけを部分的に直すと、ここで `IllegalStateException` が捕まらずに内部エラー（終了コード 3）になりうる。record の読み出しは 687〜688 行のとおり外部の呼び出しとして数えるだけ（到達には使わない）になる想定。
- 回帰のテストの候補：record の読み出しの呼び出し、compact constructor の中の `Objects.requireNonNull(成分, ...)`、record の読み出しを引数にするソースのメソッドの呼び出し（辺ができること）、入れ子の型の中の呼び出し、ラムダ・メソッド参照を引数にする JDK の呼び出し、2 回続けて解析しても結果が混ざらないこと。

## 技術的な負債と注意

- `@SuppressWarnings` が本体に 5 件（`unchecked` 3、`serial` 2）。
- 型の解決の部品の構成の誤りが、式ごとの `RESOLVER_ERROR` と debug のログに吸収され、利用者には「未解決が多い」としか見えない（上の既知の不具合）。
- （済み）推移的に同梱される guava の版は、intent guava-cve-fix で Version Catalog と constraints により明示した（`dependencies.md`）。
- 依存のロックは runtimeClasspath と bootLoader だけで、ビルドの道具・テスト・buildSrc の版は解決のたびに決まる。
- `gradle/runtime-dependency-allowlist.csv` は `split(",")` で読むため、セルにカンマを書けない。
- 「一覧にあるが使っていない依存」は `checkRuntimeDependencyAllowlist` では警告、`NoticeBuilder`（`checkNotice`）では失敗になり、扱いが揃っていない（結果として `check` は失敗する）。
