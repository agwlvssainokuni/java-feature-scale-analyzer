# Requirements — enum の this(...) の修正と互換のコードの片づけ（bugfix）

元の依頼：クラスの中に入れ子になった enum の `this(...)` が外側のクラスのコンストラクタに誤って解決されるのを直し、再発を防ぐテストを足す。ローカルの enum は JavaParser 3.28.2 が構文を受け付けずファイルごと解析不可になるので、README の既知の限界に書く。あわせて、自己計測で UNREACHED に残る、`src/main` から呼ばれない互換用のコンストラクタ・メソッドを片づける。サンプルを計測し直して v0.1.3 として出す（`project-description`）。
答え：`requirements-analysis-questions.md`（Q1：A、Q2：B、Q3：A）。
コードの資料：`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md`、`inception/reverse-engineering/developer-scan.md`（原因と片づけの候補の表）。

## 依頼の分析

- **目的**：入れ子の enum のコンストラクタの呼び出しを正しくたどる。`src/main` で使われない互換のコードを消して、コードと自己計測の未到達を本当に使われていないものに近づける。
- **種類**：不具合の修正と、使われないコードの片づけ（振る舞いは変えない）。
- **範囲**：`callgraph/SymbolSolverCallGraphBuilder.java`、片づけの対象のクラス（`run`・`structure`・`allocation`・`report`・`linecount`・`scan`・`reach`・`callgraph`・`suggest`）と、それを使うテスト、`ArchitectureRulesTest` の注釈、README・README.en、版（`build.gradle.kts`）、`samples/self-analysis/`。
- **原因（enum）**：`SymbolSolverCallGraphBuilder#solve`（657〜659 行）は、`this(...)` をいちばん近くで囲む型が record のときだけ型の解決の部品を使わない。JavaParser の `JavaParserFacade#solve(ExplicitConstructorInvocationStmt)` は `findAncestor(ClassOrInterfaceDeclaration.class)` で型を探すため、enum の中では外側のクラスのコンストラクタを選ぶ。

## 機能の要件

- **FR1 入れ子の enum の `this(...)` を直す**（Q1：A）
  - **FR1.1** `this(...)` をいちばん近くで囲む型の宣言が `ClassOrInterfaceDeclaration` でない（record か enum）ときは、型の解決の部品を使わず、自前の解決（`FallbackResolver#explicitConstructor`）に任せる。その enum の正しいコンストラクタへの辺になる。
  - **FR1.2** これまで正しかった形（最上位の enum、record・interface・enum の中の enum、enum の中のクラス、enum の定数の作成、record とクラスの `this(...)`・`super(...)`）の結果は変えない。
  - **FR1.3** 自前の解決で引数の型が決まらず解決できないときは、いまの決まりどおり未解決として記録する（誤った辺を作らない）。
- **FR2 再発を防ぐテスト**（bugfix の決まり）
  - **FR2.1** 次の形の `this(...)` が、その enum のコンストラクタへの辺になることを確かめる：クラスの中の enum（外側に同じ引数の形のコンストラクタがある）、クラスの中の enum（外側が既定のコンストラクタだけ）、クラスの中の record の中の enum。
  - **FR2.2** FR1.2 の形のうち代表（最上位の enum、enum の定数の作成）が変わらないことを確かめる。
  - **FR2.3** 直す前のコードで FR2.1 のテストが失敗することを確かめる。確かめ方：再発を防ぐテストを書いた後、直す前のコードのまま `./gradlew test --tests 'cherry.fsa.callgraph.*'` を実行し、失敗したテストの名前と誤った辺（呼び出し元 → 呼び出し先）を code-summary に書く。失敗している状態はコミットしない（テストと修正を 1 つのコミットにする）。
  - **FR2.4** 角の形も確かめる：本体を持つ enum の定数（`A("a") { ... }`）の作成、引数のあるコンストラクタから `this(...)` で委ねる enum と、委ねられる側が既定の形のもの。これまで正しかった形は変わらないこと、誤っていた形は正しくなることを確かめる。
- **FR3 ローカルの enum の限界を README に書く**：`README.md`・`README.en.md` の既知の限界に、「メソッドの中で宣言した enum（ローカルの enum）は、解析器（JavaParser 3.28.2）が構文を受け付けず、そのファイルはすべての行が解析不可（UNPARSED）になる」ことを書く。
- **FR4 互換のコードを片づける**（Q2：B）
  - **FR4.1** 次を消す（`src/main` から呼ばれない。developer-scan.md の表で確かめた）：`EffectiveSettings`（8 引数）・`MethodUnit`（8 引数）・`AllocationResult`（9 引数）・`ReportModel`（6 引数）・`FileLineProfile`（4 引数）・`Module`（2 引数）・`FeatureReach`（4 引数）・`CallGraph`（3 引数）のコンストラクタ、`RunStore#writeIntermediate` の 7 引数の形、`Reconciliation#of` の 1 引数の形、`FeatureTotals#zero`、`DisplayRounding#display`、`CallGraphBuilder#create()` の引数なしの形、`SyntheticMethods#contains`、`ParsedSources#enclosingTypeName`、`AnnotationCatalog#isSourceAnnotation`。
  - **FR4.2** 消したものを使っていたテストは、新しい形（正準の形・残る形）に書き換える。テストの確かめる中身（期待値）は変えない。書き換えで期待値が変わるなら止まって原因を調べる。
  - **FR4.3** 次は残す：`ClasspathSpec#empty`・`ScanRequest#of`（テストの作り方の補助、Q2：B）、`ParsedSources#empty`・`ParserThread#isParserThread`・`ResolutionCache` の計器（テストの手段）、`PlatformMatcher#packageOf`・`simpleName` と `IntermediateData$UnparsedFile` のコンストラクタ（`src/main` で使われている。未到達に見えるのはツールが呼び出しをたどれないため）。
  - **FR4.4** 消す前に、もう一度 `src/main` で呼ばれていないことを grep とビルドで確かめる（消してコンパイルが通ること）。消した後に、実行したときにだけ使われる経路（Jackson による中間データの読み書き、メソッド参照、リフレクション、picocli、Spring）でも使われていないことを、全テスト（end-to-end を含む）と、実行可能 JAR で `analyze`・`report`・`suggest-entrypoints` を実際に動かすこと（`report` は `analyze` の中間データを読む）で確かめる。
- **FR5 取り決め C5 の変更を記録する**（Q3：A）：`RunStore#writeIntermediate` は 8 引数の形だけになる。`ArchitectureRulesTest` の注釈（73 行付近）を直し、この作業の code-summary に「C5 の `writeIntermediate` は 8 引数の形だけになった（7 引数の形は src/main からもテストからも呼ばれていなかった）」と書く。最初の作業（261128-feature-scale-analyzer）の記録は直さない。
- **FR6 版を 0.1.3 にする**：`build.gradle.kts` の `version` を `0.1.3` にし、`printVersion`・JAR の名前・`--version`（`fsa 0.1.3`）で確かめる。README とサンプルの README のコマンドの版を 0.1.3 にする（リリースの手順の「次の版の例」は変えない）。合否：`README.md`・`README.en.md`・`samples/self-analysis/README.md` のコマンドとインストールの例に `0.1.2` の JAR の名前（`feature-scale-analyzer-0.1.2.jar`）が残らないことを grep で確かめる（過去の版を比べる表の版の表記と、リリースの手順の「次の版の例」は除く）。
- **FR7 サンプルを計測し直す**：0.1.3 の JAR でサンプル（定義はいまのまま）を計測し直し、前の出力を消して入れ替える。絶対パスを `<repo>` に置き換え、手元のパス・ユーザー名が残らないことを確かめる。`samples/self-analysis/README.md` の数字を直し、0.1.2 との違い（片づけで減った未到達）を書く。

## 非機能の要件

- **NFR1 直ったことの合否**：(1) FR2.1 の 3 つの形が、その enum のコンストラクタへの辺になる（テスト）。(2) 自己計測で、FR4.1 で消したコンストラクタとメソッドが `methods.jsonl` からなくなり、UNREACHED の code が 0.1.2 のサンプル（452.46 行）より減る。(3) 片づけで振る舞いが変わっていない：自己計測の `reach.jsonl` の到達したメソッドの集合（機能とシグネチャの組）が、0.1.2 のサンプルから消したメソッドを除いて同じで、新しく到達したメソッドがない（今回の修正で変わったメソッドの行の増減は除く）。機能別の値と基盤・共通枠の code は、0.1.2 のサンプルより増えない（今回の修正で `SymbolSolverCallGraphBuilder` などが増えた行の分を除く。増えた分は code-summary に書く）。
- **NFR2 既存の品質の関門がすべて通る**：`./gradlew check`（Spotless・Error Prone・依存の一覧・checkNotice・全テスト・bootJarTest・行カバレッジ 80%）が 3 OS の CI で通る。基準は下げない。
- **NFR3 通信しない・読み込まない**：型の解決の部品と読むものは変えない。ArchUnit の規則は、注釈の直し以外は変えずに通る。
- **NFR4 性能が大きく悪くならない**：公開 OSS（mall＋apollo）の analyze で、経過時間とヒープの最大が前回（10.81 秒・1,031 MB）の 1.5 倍以内（16.22 秒・1,547 MB 以内）。
- **NFR5 同じ入力で同じ結果**：同じ入力で 2 回解析し、runId と日時を除いて出力が一致する。

## 制約

- Java 25、JavaParser 3.28.2、Gradle 9.9.2。新しい同梱のライブラリは足さない。
- コミットは日本語で `main` へこまめに。失敗するテストだけのコミットは `main` に入れない。push は確かめの区切りの後。

## 前提

- 自前の解決は、enum の中の `this(...)` でも `ownerType`（`p.Outer$Color` の形）で正しいコンストラクタを選べる（Reverse Engineering の確かめ）。
- 片づけの対象は `src/main` から呼ばれていない（Reverse Engineering で grep と自己計測で確かめた。FR4.4 で消す前にもう一度確かめる）。

## 範囲の外

- ローカルの enum を解析できるようにすること（JavaParser の版の更新が要る）。
- 未到達のそのほかの要因（private コンストラクタ、暗黙の `close()`、ラムダの中の未解決）。

## 要件の出どころ

| ID | 出どころ |
|---|---|
| FR1・FR1.1〜FR1.3 | 元の依頼、Q1（A）、コードの資料の「既知の不具合」 |
| FR2・FR2.1〜FR2.4 | 元の依頼（再発を防ぐテスト）、org.md の Testing Posture |
| FR3 | 元の依頼（ローカルの enum） |
| FR4・FR4.1〜FR4.4 | 元の依頼（⑤⑥）、Q2（B）、developer-scan.md の表 |
| FR5 | Q3（A） |
| FR6 | 元の依頼（v0.1.3） |
| FR7 | 元の依頼（サンプルの計測し直し）、前の作業の絶対パスの決まり |
| NFR1 | 元の依頼 |
| NFR2 | team.md の Testing Posture・Code Style |
| NFR3 | project.md の Forbidden、前の作業の設計の規則 |
| NFR4 | 前の作業の性能の要件と測った値 |
| NFR5 | 最初の作業の要件（再現性） |
