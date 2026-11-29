# 開発者のコードの走査（intent record-ctor-edges）

- リポジトリ：`java-feature-scale-analyzer`（コミット d6497674397422da349b6dc04c2321f1853fabd4）
- 走査の幅：焦点の走査（`cherry.fsa.structure` と `cherry.fsa.callgraph` の本体とテスト）。深さ Minimal。
- ビルド・テスト・プログラムは動かしていない。根拠に使ったのは、ソース、既存のサンプルの出力（`samples/self-analysis/output/20261129T081210Z-9ba47b4e/`）、キャッシュ済みの JavaParser 3.28.2 の JAR に対する `javap` だけ。

## Developer Code Scan Results

### Scan Coverage
- **Analyzed deeply**:
  - src/main/java/cherry/fsa/structure/
  - src/main/java/cherry/fsa/callgraph/
  - src/test/java/cherry/fsa/callgraph/
  - src/test/java/cherry/fsa/structure/
- **Skimmed only**:
  - src/test/resources/fixtures/（callgraph/records・measurement・walking-skeleton・suggest の record の宣言と `new` の有無だけ）
  - samples/self-analysis/output/20261129T081210Z-9ba47b4e/（methods.jsonl・callsites.jsonl・unresolved.jsonl・reach.jsonl・report.md を証拠として集計）
  - src/main/java/ のほかのパッケージ（compact constructor と record の宣言を数える grep、`new Module(`・`new FeatureReach(` などの呼び出し元の確かめだけ）
  - キャッシュ済みの javaparser-core・javaparser-symbol-solver-core 3.28.2 の JAR（`javap` でのクラスファイルの確かめ）
- **Left out**:
  - build/
  - .gradle/
  - .idea/
  - AI-DLC の導入物（.claude/ と aidlc/）

### Packages Found
- `cherry.fsa.structure` — 部品（Service・Model）— Java 25 — 構文解析（唯一の CompilationUnit の作り手）と型・メソッドの収集。13 ファイル、1,950 行。
- `cherry.fsa.callgraph` — 部品（Service・Model）— Java 25 — 呼び出し先の解決。17 ファイル、3,928 行（`SymbolSolverCallGraphBuilder` 1,109 行、`TypeResolution` 283 行）。

### Build System
- **Type**: Gradle（Kotlin DSL）。この回は確かめ直していない（既存の記録を引き継ぐ）。
- **Config Files**: `build.gradle.kts`・`gradle/libs.versions.toml`（この回は読んでいない）
- **Build Dependencies**: `callgraph` → `structure` → `linecount`・`scan`・`core`（ArchUnit が強制）

### APIs Discovered
- 内部の契約 — `structure.StructureAnalyzer`・`StructureResult`・`MethodUnit`・`ParsedSources` と `callgraph.CallGraphBuilder`・`CallGraph`・`CallSite`・`UnresolvedCall`。変更なし。

### Frameworks & Libraries
- JavaParser core / symbol-solver-core — 3.28.2 — 構文解析と型の解決。この不具合の直接の関係者（`JavaParserRecordDeclaration#getConstructors` と `CanonicalRecordConstructor`）。

### Test Coverage
- **Test Directories**: `src/test/java/cherry/fsa/callgraph/`（11 ファイル、2,288 行。0.1.1 で `RecordAndLambdaResolutionTest`・`BrokenTypeSolver` が増えた）、`src/test/java/cherry/fsa/structure/`（3 ファイル、1,018 行）
- **Test Frameworks**: JUnit Jupiter、AssertJ
- **Coverage Config**: present（JaCoCo、行 80%。既存の記録のとおり）

### Code Quality Indicators
- **Linting**: Error Prone・Spotless（既存の記録のとおり。この回は確かめ直していない）
- **CI/CD**: `.github/workflows/`（この回は読んでいない）
- **Documentation**: 日本語の Javadoc が要件の ID を引く。`resolved()` の 697 行のコメントは「ソースの型の暗黙のメンバー……は外部の呼び出しとして数える」としており、ソースに本体のある compact constructor もここに落ちることは想定していない。

### Technical Debt Signals
- `SymbolSolverCallGraphBuilder.Builder#resolved`（663〜699 行）の最後の `externalCalls++` は「どこにも当てはまらなかったもの」をすべて黙って外部の呼び出しとして数える受け皿になっている。ソースの型のコンストラクタがここに落ちても、辺も未解決の記録も診断も残らない。
- record の正準コンストラクタの表し方が 3 か所で別々：構造の解析（compact constructor を `X#<init>(成分の型)`、種類 `COMPACT_CONSTRUCTOR`）、`SyntheticMethods`（書かれていなければ同じ形の合成のコンストラクタ）、JavaParser（compact constructor を宣言として持たず、`CanonicalRecordConstructor` を返す）。3 つ目と前の 2 つの対応づけが `resolved()` にない。
- `JavaParserFacade#solve(ExplicitConstructorInvocationStmt)` は `ClassOrInterfaceDeclaration` の祖先を探すため、record の中の `this(...)` はいつも「未解決」で返り、自前の解決に回る（今はそれで正しく辺ができる）。record がクラスの中に入れ子になっていると、外側のクラスを見に行く可能性がある（クラスファイルからの推測。確かめていない）。

## 根本の原因（この intent の不具合）

### 症状の確かめ（サンプルの出力から集計）

- このリポジトリの本体の record は 99、record のコンストラクタは 77（compact constructor 68、書かれたコンストラクタ 9）。
- 呼び出し先として辺を持つのは、compact constructor 8・書かれたコンストラクタ 1 だけ。**辺のない 68 は compact constructor 60 と書かれたコンストラクタ 8**。
- 辺のある compact constructor 8 は、すべて**書かれた別のコンストラクタの `this(...)` から**の辺（例：`src/main/java/cherry/fsa/structure/MethodUnit.java:98:9` の `this(...)` → `MethodUnit#<init>(…11 個…)`）。`new X(...)` から compact constructor への辺は 1 本もない。
- 辺のない書かれたコンストラクタ 8 は、互換のための別の形（例：`Module(String, BuildSystem)`、`MethodUnit` の 8 引数の形）で、本体のコードからは呼ばれていない（`new Module(` は `Module.java:81` の正準の形だけ）。こちらは正しい結果と見られる。
- `JavaParserStructureAnalyzer.java:225` の `new MethodUnit(...)`（11 引数、正準）は `callsites.jsonl` にも `unresolved.jsonl` にもない。

### 何が起きているか（コードとクラスファイルで確かめたこと）

1. 構造の解析は compact constructor を正準コンストラクタと同じ名前で記録する：`src/main/java/cherry/fsa/structure/MethodCollector.java:147-158`（成分の型を引数の型にして `X#<init>(…)`、種類 `COMPACT_CONSTRUCTOR`）。`JavaParserStructureAnalyzerTest.java:388` が `MethodKindsRecord#<init>(java.lang.String,int) COMPACT_CONSTRUCTOR` を確かめている。宣言の節（`CompactConstructorDeclaration`）→ シグネチャの対応は `JavaParserStructureAnalyzer.java:240` で `ParsedSources` に入る。**名前の付け方そのものは一貫していて正しい。**
2. `SyntheticMethods.of`（`src/main/java/cherry/fsa/callgraph/SyntheticMethods.java` の record の分岐）は、書かれたコンストラクタ（compact を含む）のどれかが正準の形と等しければ合成のコンストラクタを置かない。compact constructor がある record では `synthetic.defaultConstructor(type)` は空。
3. JavaParser 3.28.2 の `JavaParserRecordDeclaration#getConstructors()`（javap）：`AstResolutionUtils.getConstructors` は `NodeWithMembers#getConstructors()`（`ConstructorDeclaration` だけ。`CompactConstructorDeclaration` は `ConstructorDeclaration` の子ではない）を包み、空なら `DefaultConstructorDeclaration` を返す。record はそれを取り除き、正準の形の書かれたコンストラクタがなければ `CanonicalRecordConstructor` を足す。**compact constructor は解決の部品から見えず、`new X(...)` はいつも `CanonicalRecordConstructor` に解決される。** `CanonicalRecordConstructor` は `toAst()` を上書きしないので、既定の `ResolvedDeclaration#toAst()` の `Optional.empty()` を返す。
4. 0.1.1（intent symbol-resolver-fix）で構文木に SymbolResolver を付けたので（`TypeResolution.java:128`・`attach` 145〜157 行）、`facade.solve(ObjectCreationExpr)`（`SymbolSolverCallGraphBuilder.java:632`）は引数の型の推論も含めて成功し、`CanonicalRecordConstructor.declaringType()`（中で `RecordDeclaration.resolve()` を呼ぶ）も失敗しなくなった。
5. `SymbolSolverCallGraphBuilder.Builder#resolved`（663〜699 行）の流れ：
   - 664〜665 行：`declaration.toAst()` が空なので、`parsed.signatureOf(body)` で compact constructor のシグネチャへつなぐ分岐に入らない。
   - 675〜683 行：宣言した型はソースの record で、`ResolvedConstructorDeclaration` なので `synthetic.defaultConstructor(...)` を見るが、2. のとおり空。
   - 684〜688 行：`DYNAMIC_METHODS` ではない。689 行：`ResolvedMethodDeclaration` ではない。
   - **698 行：`externalCalls++`。辺も未解決の記録も作らずに終わる。** これが「黙って消える」正体。外部の呼び出しの数（`externalCallCount`）がその分だけ多くなっている。
6. 仮説の確かめ：「`new Record(...)` が JavaParser の暗黙の正準コンストラクタ（`CanonicalRecordConstructor`）に解決され、それをソースのメソッドへ対応づけられずに落とす」は**正しい**。ただし落とすのは `implicitConstructor`（414〜426 行）ではなく `resolved()` の 675〜698 行。`implicitConstructor` は `solve` が失敗したときだけ通る経路で、0.1.1 以降は record の `new` ではほぼ通らない（また compact constructor があると `synthetic.defaultConstructor` が空なので、通っても効かない）。
7. `this(...)` が違う結果になる理由：`JavaParserFacade#solve(ExplicitConstructorInvocationStmt, boolean)`（javap）は `findAncestor(ClassOrInterfaceDeclaration.class)` で囲む型を探し、record（`RecordDeclaration`）の中では見つからないので `SymbolReference.unsolved()` を返す（例外ではない）。`resolveExpression` は 332 行で宣言なし・失敗なしとして自前の解決（`FallbackResolver#explicitConstructor` → `resolve`、`methodsByType` には compact constructor の `<init>(成分の型)` がある）へ進み、引数の型が合えば compact constructor への辺ができる。これが辺のある 8 本。
8. `Type::new`（`constructorReference`、433〜481 行）は `constructorsOf`（484〜494 行）が `COMPACT_CONSTRUCTOR` を含めて選ぶので、compact constructor への辺ができる（影響なし）。書かれた正準コンストラクタ（`ConstructorDeclaration`）を持つ record は `JavaParserConstructorDeclaration` に解決され `toAst()` があるので影響なし。書かれたコンストラクタのない record は合成のコンストラクタへつながるので影響なし。

### 0.1.1 との関係（推測）

0.1.0 では `solve` の段階（引数の型の推論や `declaringType()`）で `IllegalStateException` になり、自前の解決が compact constructor を当てるか、`RESOLVER_ERROR` として見える形で残っていたと見られる。0.1.1 で `solve` が成功するようになったため、同じ呼び出しが**見えない形で**外部の呼び出しに数えられるようになった可能性が高い（0.1.0 のサンプルの出力がないため、実行しての確かめはしていない）。

### テストで見つからなかった理由

- `SymbolSolverCallGraphBuilderTest#recordCanonicalConstructorIsSynthetic`（680〜692 行）の `new Line("a", 1)` は、**コンストラクタを書いていない** record（`record Line(String id, int quantity) {}`）なので合成のコンストラクタへつながる。
- `constructorReferencesCallTheMatchingConstructor`（242〜290 行）の `Pt::new` も書かれたコンストラクタのない record で、しかもメソッド参照の経路（`constructorsOf` が compact を含む）。
- 0.1.1 で入れたフィクスチャ `fixtures/callgraph/records` の `Line`（`Line.java:21-26`）は compact constructor を持つが、**どこからも `new Line(...)` されていない**。`RecordAndLambdaResolutionTest#compactConstructorComponentReferencesAreResolved`（88〜98 行）は compact constructor **から出る**辺だけを確かめ、compact constructor **へ入る**辺を確かめていない。
- 確かめ方が「未解決が空」（`RecordAndLambdaResolutionTest.java:81-84`・`136-138`）と「外部の呼び出しが 10 以上」（139 行、下限だけ）なので、呼び出しが黙って外部の呼び出しに数えられても通ってしまう。
- structure のテストは名前の付け方（`COMPACT_CONSTRUCTOR` の `<init>(成分の型)`）を確かめるだけで、callgraph の解決とつないでいない。end-to-end のフィクスチャ（walking-skeleton の `OrderLine`、suggest の `OrderForm`）の record はコンストラクタを書いていない。

### 直し方の候補（選ぶのは要件の段階）

1. **（推奨）`resolved()` で `CanonicalRecordConstructor` を compact constructor へ対応づける**：675 行の分岐で、宣言した型がソースの record で、`declaration.toAst()` が空のコンストラクタなら、合成のコンストラクタが無いときに `hierarchy.methodsOf(type)` から種類 `COMPACT_CONSTRUCTOR`（または正準の形と等しい書かれたコンストラクタ）を引き、その呼び出しとして記録する（`record`、仮想の呼び出しではない）。record の compact constructor は 1 つしかないので一意に決まる。対応づけには、`declaringType().toAst()` の `RecordDeclaration#getCompactConstructors()` の節を `parsed.signatureOf(...)` で引く方法と、`SyntheticMethods` と同じやり方で成分の型から正準のシグネチャを作り `hierarchy.methodsOf(type)` で一致を探す方法がある（前者は名前の付け方が構造の解析と必ず一致する）。
2. **（1 と合わせて推奨）ソースの型のコンストラクタを黙って外部の呼び出しにしない**：698 行に来る前に、宣言した型がソースの型で、宣言がコンストラクタなのにソースのシグネチャへつなげなかったら、外部の呼び出しではなく未解決（理由は `RESOLVER_ERROR` か `NOT_SUPPORTED_YET`、診断つき）にする。同じ種類の取りこぼしが今後あっても見えるようになる。
3. 自前の解決に任せる：ソースの record のコンストラクタに解決されたら、`fallback.creation` に回す。引数の型が決まらないと `AMBIGUOUS` になりうるので、1 より弱い。

### 直すときに気をつけること

- 辺が増えると、`callsites.jsonl` と到達、`externalCallCount`（その分だけ減る）、`SymbolSolverCallGraphBuilderTest` の件数の期待値（`externalCallCount` を等号で確かめているもの）、フィクスチャの end-to-end の期待値、サンプルの自己計測の結果（未到達の約 930 行が減る見込み）が変わる。
- 回帰のテストの候補：compact constructor を持つ record の `new`（引数あり・成分が record や総称の型のもの）、compact constructor と書かれた別の形（`this(...)` で委ねる）の両方を持つ record（`MethodUnit` の形）の `new` の 2 つの形、入れ子の record の `new` と `this(...)`、`externalCallCount` を等号で確かめて黙って数えないこと、到達の end-to-end で compact constructor の行が機能に入ること。
- クラスの中に入れ子になった record の `this(...)` が外側のクラスのコンストラクタに解決されないかを、回帰のテストで一緒に確かめる（7. の推測）。

## Handoff Summary
- **Intent-relevant finding**: `new R(...)`（R は compact constructor を持つソースの record）は JavaParser 3.28.2 では `JavaParserRecordDeclaration$CanonicalRecordConstructor` に解決され（compact constructor は `getConstructors()` に出ない）、その `toAst()` が空なので `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java:664-665` のソースのシグネチャへの対応づけを通らず、675〜683 行の合成のコンストラクタも（compact があるので）無く、698 行の `externalCalls++` で辺も未解決も残さず消える。compact constructor 68 のうち 60 が辺なしで、辺のある 8 は `this(...)` から（`solve` が `ClassOrInterfaceDeclaration` を探して未解決を返し、自前の解決が compact constructor を当てる）。名前の付け方（`MethodCollector.java:147-158`）は正しい。テストは書かれたコンストラクタのない record の `new` と、compact constructor から出る辺だけを確かめ、`externalCallCount` を下限でしか見ていない。
- **Risks / follow-up**: 直すと `externalCallCount` と辺・到達・end-to-end の期待値が変わる。`resolved()` の最後の `externalCalls++` は他の取りこぼしも黙って吸収しうる。入れ子の record の `this(...)` は外側のクラスへ解決されるおそれがある（推測）。0.1.1 で見えない形に変わった可能性（推測）。
