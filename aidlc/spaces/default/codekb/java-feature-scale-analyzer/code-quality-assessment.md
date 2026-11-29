# コードの品質の評価

## テスト

- 本体：`src/test/java/cherry/fsa/` に約 70 のテストのクラス（約 15,800 行）。buildSrc：`buildSrc/src/test/kotlin/cherry/fsa/notice/` に 5 クラス。`@Test` は合わせて約 556（intent guava-cve-fix の時点。その intent で `BootJarContentsTest` に guava の版の確かめを足した。その後の intent symbol-resolver-fix で callgraph のテストが増えている。全体の数は数え直していない）。
- 種類：パッケージごとの単体テスト、フィクスチャに対して CLI を実行する end-to-end テスト（`app/AnalyzeEndToEndTest`・`AllocationEndToEndTest`・`CallGraphEndToEndTest`・`InputsEndToEndTest`・`SuggestEndToEndTest`）、性能（`AllocationPerformanceTest`）、資源の使い方（`callgraph/ResourceUsageTest`）、Java 25 の構文の確かめ（`structure/JavaParserJava25ProbeTest`）、cloc との比較（`cloc/ClocComparisonTest`。CI の Linux では `FSA_REQUIRE_CLOC=true`）、JAR の中身（`packaging/BootJarContentsTest`、`bootJarTest` だけで動く）。
- callgraph のテスト（11 ファイル、2,288 行。intent symbol-resolver-fix で `RecordAndLambdaResolutionTest`・`BrokenTypeSolver` とフィクスチャ `fixtures/callgraph/records` が増えた）と structure のテスト（3 ファイル、1,018 行）は、本番と同じ `StructureAnalyzer.create()` で構文木を作る（`callgraph/Sources.java`）。
- record のコンストラクタへの呼び出しのテストは、コンストラクタを書いていない record（合成の正準コンストラクタ）の `new` と `Type::new` だけ。compact constructor を持つ record の `new` を確かめるテストはない（下の既知の不具合）。
- カバレッジ：JaCoCo 0.8.16、行カバレッジ 80% を下回ると `./gradlew check` が失敗。
- 文字コード：テストの JVM に `stdout.encoding`・`stderr.encoding`・`file.encoding` を UTF-8 で渡す（Windows の CI のため）。

## 静的な確かめと設計の規則

- Error Prone 2.53.0、`-Werror -Xlint:all,-processing,-serial`（違反でビルドが失敗）。
- Spotless：palantir-java-format、ライセンスヘッダー（フィクスチャの `.java` と buildSrc の `.kt` はヘッダーだけ）、行末の空白、末尾の改行。
- `ArchitectureRulesTest`（ArchUnit 1.5.1）：契約の型だけを公開、Spring と picocli は `cli`・`app` だけ、`core`・`allocation` は純粋な Java、依存の向き、循環なし、ネットワークの API なし、解析対象を読み込まない・動かさない（`analysedCodeIsNeverLoadedOrRun`：`URLClassLoader`・`ClassLoaderTypeSolver`・`JavaSymbolSolver.inject`・Guava のネットワークまわりを禁止）、`callgraph` で名前からクラスを読み込まない、symbol-solver は `callgraph` だけ、既定の文字コードを使わない、信頼できない入力は `InputText` だけ、多態の型の扱いなし、プロセスやスクリプトを起動しない。intent symbol-resolver-fix で、構文木に SymbolResolver を付けてよいのは `callgraph.TypeResolution` だけ、という扱いになった（`TypeResolution` の Javadoc。`ArchitectureRulesTest` の中身はこの回は読み直していない）。

## CI/CD

- `.github/workflows/ci.yml`：push と pull request（main）で、ubuntu-24.04・macos-15・windows-2025 の `./gradlew check`、`bootJar`、`java -jar ... --version`・`--help`。テストの結果と JaCoCo の報告を保存。main への push では `dependency-submission`（依存の一覧を依存グラフへ送る。書き込みの権限はこのジョブだけ）。
- `.github/workflows/release.yml`：タグ `v*.*.*` で、タグが main の上にあることと版の一致 → 3 OS の check → JAR と SHA-256 → Releases の下書き（公開は手動）。`download-artifact` は v8.0.2、`upload-artifact` は v7.0.2（intent guava-cve-fix）。
- Actions はコミットの識別子で固定し、`persist-credentials: false`、既定の権限は読み取りだけ。
- Dependabot：gradle と github-actions を週 1 回。

## 文書

- `README.md`（日本語）・`README.en.md`：使い方、定義ファイル、出力、終了コード、既知の限界、リリースの手順、ライセンス。
- 本体のクラスは日本語の Javadoc で、要件の ID を引く。
- `samples/self-analysis/`：このリポジトリ自身を解析するサンプル（intent symbol-resolver-fix で追加。出力 `output/20261129T081210Z-9ba47b4e/` を含む）。下の既知の不具合はこの出力から見つかった。

## 評価（3 段階）

| 観点 | 評価 | 根拠 |
|---|---|---|
| 命名の明快さ | good | 部品・役割が名前に表れる（`SafeJarTypeSolver`・`BoundedLineReader` など） |
| 関数の大きさ | fair | ほとんどは小さいが、`SymbolSolverCallGraphBuilder`（1,109 行）・`TypeHierarchy`（638 行）が大きい |
| 誤りの扱い | fair | 入力の誤り・整合の NG・内部エラーを終了コードで分け、続けられる問題は診断に残す。0.1.1 で `RESOLVER_ERROR` の診断に原因の例外のクラス名を出すようにした。ただし `SymbolSolverCallGraphBuilder.Builder#resolved` の最後の `externalCalls++`（698 行）は、どこにも当てはまらない解決を黙って「外部の呼び出し」に数える受け皿で、下の既知の不具合はここで消える |
| テストの存在 | fair | 全部品に単体テスト、end-to-end、設計の規則、JAR の中身。ただし compact constructor を持つ record の `new` を確かめるテストがなく、`externalCallCount` を下限でしか見ないテストがある |
| 重複 | good | jsonl・json・csv が同じ行（`ReportRows`）から書く |
| 使われないコード | good | TODO / FIXME / HACK は 0 件 |

## 既知の不具合：compact constructor を持つ record の `new` が、辺も未解決も残さずに消える（intent record-ctor-edges）

### 症状

このリポジトリ自身を解析すると（`samples/self-analysis/output/20261129T081210Z-9ba47b4e/`）、本体の record のコンストラクタ 77（compact constructor 68、書かれたコンストラクタ 9）のうち 68 に呼び出し元の辺がありません。内訳は compact constructor 60 と、本体から呼ばれていない互換のための書かれたコンストラクタ 8（後者は正しい結果と見られる）。辺のある compact constructor 8 は、すべて書かれた別のコンストラクタの `this(...)` からの辺です（例：`MethodUnit.java:98:9`）。`new X(...)` から compact constructor への辺は 1 本もありません。

例：到達するメソッドの中の `src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java:225` の `new MethodUnit(...)`（11 引数、正準の形）は、`callsites.jsonl` にも `unresolved.jsonl` にも出ません。その結果、約 930 の code の行が `UNREACHED` の枠に入ります（未解決の呼び出しの件数は 91 で、この取りこぼしは件数に表れない）。

### 原因（コードと JavaParser 3.28.2 のクラスファイルで確かめたこと）

1. 構造の解析は compact constructor を正準コンストラクタと同じ形で記録する：`src/main/java/cherry/fsa/structure/MethodCollector.java:147-158`（成分の型を引数の型にした `X#<init>(…)`、種類 `COMPACT_CONSTRUCTOR`）。構文木の節からシグネチャへの対応は `JavaParserStructureAnalyzer.java:240` で `ParsedSources` に入る。名前の付け方は一貫していて正しい（`JavaParserStructureAnalyzerTest.java:388` が確かめる）。
2. `callgraph/SyntheticMethods.java` は、compact を含む書かれたコンストラクタが正準の形と等しければ合成のコンストラクタを置かない。compact constructor のある record では `synthetic.defaultConstructor(type)` が空。
3. JavaParser の `JavaParserRecordDeclaration#getConstructors()` は `ConstructorDeclaration` だけを集め（`CompactConstructorDeclaration` は `ConstructorDeclaration` の子ではない）、正準の形の書かれたコンストラクタがなければ `JavaParserRecordDeclaration$CanonicalRecordConstructor` を足す。compact constructor は解決の部品から見えず、`new X(...)` はいつも `CanonicalRecordConstructor` に解決される。これは `toAst()` を上書きしないので、既定の `Optional.empty()` を返す。
4. 0.1.1 で構文木に SymbolResolver を付けたため（`callgraph/TypeResolution.java:128` と `attach`）、`facade.solve(ObjectCreationExpr)`（`SymbolSolverCallGraphBuilder.java:632`）も `CanonicalRecordConstructor.declaringType()` も成功するようになった。
5. `SymbolSolverCallGraphBuilder.Builder#resolved`（663〜699 行）で、`toAst()` が空なので 664〜673 行のソースのシグネチャへの対応づけを通らず、675〜683 行の合成のコンストラクタも 2. のとおり無く、DYNAMIC でもメソッドでもないので **698 行の `externalCalls++`** で終わる。辺も未解決の記録も診断も残らず、`externalCallCount` がその分だけ多くなる。
6. `this(...)` が違う結果になるのは、`JavaParserFacade#solve(ExplicitConstructorInvocationStmt, boolean)` が `ClassOrInterfaceDeclaration` の祖先を探し、record の中では見つからずに（例外ではなく）未解決を返すため。`resolveExpression`（332〜365 行）が自前の解決（`FallbackResolver#explicitConstructor`）へ進み、compact constructor の `<init>(成分の型)` を当てる。
7. 影響しない形：`Type::new`（`constructorReference` と `constructorsOf`、433〜494 行。`COMPACT_CONSTRUCTOR` を含めて選ぶ）、書かれた正準コンストラクタ（`ConstructorDeclaration`）を持つ record、コンストラクタを書いていない record（合成のコンストラクタへつながる）。
8. 0.1.0 では 4. の段階で `IllegalStateException` になって自前の解決に回るか `RESOLVER_ERROR` として見えていたと見られ、0.1.1 で見えない形に変わった可能性が高い（推測。0.1.0 のサンプルの出力はなく、実行しての確かめはしていない）。

### テストで見つからなかった理由

- `SymbolSolverCallGraphBuilderTest#recordCanonicalConstructorIsSynthetic`（680〜692 行）の `new Line("a", 1)` と `constructorReferencesCallTheMatchingConstructor`（242〜290 行）の `Pt::new` は、どちらもコンストラクタを書いていない record。
- フィクスチャ `fixtures/callgraph/records` の `Line` は compact constructor を持つが、どこからも `new Line(...)` されない。`RecordAndLambdaResolutionTest#compactConstructorComponentReferencesAreResolved`（88〜98 行）は compact constructor から**出る**辺だけを確かめる。
- 確かめ方が「未解決が空」（`RecordAndLambdaResolutionTest.java:81-84`・`136-138`）と「外部の呼び出しが 10 以上」（139 行）なので、黙って外部の呼び出しに数えられても通る。
- end-to-end のフィクスチャの record（walking-skeleton の `OrderLine`、suggest の `OrderForm`）はコンストラクタを書いていない。

### 直し方の候補（選ぶのは要件の段階）

1. **（推奨）`resolved()` で `CanonicalRecordConstructor` を compact constructor へ対応づける**：675 行の分岐で、宣言した型がソースの record で、`toAst()` が空のコンストラクタのとき、合成のコンストラクタが無ければ compact constructor（record に 1 つだけ）のシグネチャを引いて記録する（仮想の呼び出しではない）。引き方は、`declaringType().toAst()` の `RecordDeclaration#getCompactConstructors()` の節を `parsed.signatureOf(...)` で引く方法（構造の解析と名前が必ず一致する）か、`hierarchy.methodsOf(type)` から種類 `COMPACT_CONSTRUCTOR` を探す方法。
2. **（1 と合わせて推奨）ソースの型のコンストラクタを黙って外部の呼び出しにしない**：698 行の前で、宣言した型がソースの型のコンストラクタなのにソースのシグネチャへつなげなかったら、診断つきの未解決にする。同じ種類の取りこぼしが今後あっても見える。
3. 自前の解決に回す：ソースの record のコンストラクタに解決されたら `fallback.creation` に任せる。引数の型が決まらないと `AMBIGUOUS` になりうるので 1 より弱い。

### 直すときに気をつけること

- 辺・到達・`externalCallCount`（減る）・`SymbolSolverCallGraphBuilderTest` の件数の期待値（`externalCallCount` を等号で確かめているもの）・end-to-end の期待値・サンプルの自己計測の結果（未到達が減る）が変わる。
- 回帰のテストの候補：compact constructor を持つ record の `new`（引数の型が record・総称の型のものを含む）、compact constructor と `this(...)` で委ねる書かれた別の形の両方を持つ record（`MethodUnit` の形）の 2 つの `new`、入れ子の record の `new` と `this(...)`、`externalCallCount` を等号で確かめること、到達の end-to-end で compact constructor の行が機能に入ること。
- クラスの中に入れ子になった record の `this(...)` は、6. の `findAncestor(ClassOrInterfaceDeclaration)` が外側のクラスを見つけ、外側のコンストラクタに解決されるおそれがある（クラスファイルからの推測。確かめていない）。回帰のテストで一緒に確かめる。

## （修正済み・0.1.1）構文木に SymbolResolver がなく、record などの解決が失敗する（intent symbol-resolver-fix）

- 症状だったこと：自己計測で未解決の呼び出しが 2,896 件（うち `RESOLVER_ERROR` 2,261 件）、code の行の約 62% が `UNREACHED`。原因は、JavaParser symbol-solver の部品の一部が渡した TypeSolver を使わず構文木の `resolve()` を呼び、構文木に SymbolResolver がないため `IllegalStateException: Symbol resolution not configured` になっていたこと。
- 直し方：0.1.1 で、`callgraph.TypeResolution` が組み立てから `close()` までのあいだだけ、すべての CompilationUnit に同じ根の部品を使う `JavaSymbolSolver` を `Node.SYMBOL_RESOLVER_KEY` の data として付け、`close()` で外す（`TypeResolution.java` の Javadoc と `attach`・`detach`）。`resolved()` で呼び出し先が決まった後の失敗も `RESOLVER_ERROR` にし（335〜340 行）、診断に原因の例外のクラス名を出す（1034〜1053 行）。回帰のテストは `RecordAndLambdaResolutionTest`。
- 直した後の自己計測：未解決の呼び出しは 91 件（`RESOLVER_ERROR` 36、`NOT_IN_SOURCE` 20、`RECEIVER_UNKNOWN` 16、`AMBIGUOUS` 15、`NO_IMPLEMENTATION` 4）。残った大きな取りこぼしが上の既知の不具合。

## 技術的な負債と注意

- `@SuppressWarnings` が本体に 5 件（`unchecked` 3、`serial` 2）。
- `SymbolSolverCallGraphBuilder.Builder#resolved` の最後の `externalCalls++` が、ソースに本体のあるメソッドへの呼び出しも含めて、対応づけられなかった解決を黙って吸収しうる（上の既知の不具合）。
- record の正準コンストラクタの表し方が、構造の解析（`COMPACT_CONSTRUCTOR` の `<init>(成分の型)`）・`SyntheticMethods`（書かれていなければ同じ形の合成）・JavaParser（`CanonicalRecordConstructor`）の 3 つに分かれ、3 つ目と前の 2 つの対応づけが 1 か所にまとまっていない。
- （済み）推移的に同梱される guava の版は、intent guava-cve-fix で Version Catalog と constraints により明示した（`dependencies.md`）。
- 依存のロックは runtimeClasspath と bootLoader だけで、ビルドの道具・テスト・buildSrc の版は解決のたびに決まる。
- `gradle/runtime-dependency-allowlist.csv` は `split(",")` で読むため、セルにカンマを書けない。
- 「一覧にあるが使っていない依存」は `checkRuntimeDependencyAllowlist` では警告、`NoticeBuilder`（`checkNotice`）では失敗になり、扱いが揃っていない（結果として `check` は失敗する）。
