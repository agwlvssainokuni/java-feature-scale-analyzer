# アーキテクチャ

## Architecture Analysis

### System Overview

単一の Gradle プロジェクトから作る、1 プロセスの CLI です。Spring Boot 4.2.0（Web なし）を DI と起動だけに使い、picocli がコマンドを受けます。解析の本体は 12 の部品のパッケージ（`cherry.fsa.*`）に分かれ、各部品はインターフェース（契約）だけを外へ見せます。実装の組み立ては `cherry.fsa.app.FsaConfiguration` の 1 か所だけで行います。

ビルドの側には、配布物の同梱物を管理する仕組み（許可した一覧・lockfile・NOTICE の生成・JAR の中身のテスト）があり、`buildSrc` の純粋な Kotlin の関数がその規則を持ちます。

### Architectural Style

モジュラーモノリス（1 つの JAR、パッケージ単位の部品）で、パイプライン型の処理です。根拠：

- `ArchitectureRulesTest` が部品の依存の向き・循環のなさ・Spring と picocli を `cli`・`app` だけに閉じることを強制する。
- `core` と `allocation` は JDK 以外に依存しない（純粋な Java）。
- `AnalyzeCommand` だけが部品をつなぐ順番を持つ。

### Component Relationships

```mermaid
flowchart LR
    app[app<br/>FsaApplication / FsaConfiguration] --> cli
    cli[cli<br/>analyze / report / suggest-entrypoints] --> scan
    cli --> definition
    cli --> structure
    cli --> callgraph
    cli --> reach
    cli --> allocation
    cli --> run
    cli --> report
    cli --> suggest
    cli --> messages
    linecount --> scan
    structure --> linecount
    structure --> scan
    callgraph --> structure
    reach --> callgraph
    reach --> structure
    reach --> definition
    run --> reach
    run --> callgraph
    run --> definition
    report --> allocation
    report --> messages
    suggest --> structure
    suggest --> scan
    core[(core<br/>共通のモデル)]
```

テキストの代わり：`app` → `cli` → 全部品。`linecount` → `scan`。`structure` → `linecount`・`scan`。`callgraph` → `structure`。`reach` → `callgraph`・`structure`・`definition`。`run` → `scan`・`structure`・`callgraph`・`reach`・`definition`。`report` → `allocation`・`messages`。`suggest` → `structure`・`scan`。`messages` 以外のすべてが `core` に依存する（図では矢印を省略）。

### Data Flow

1. 引数・設定ファイル・既定値 → `SettingsResolver` が実際の設定を決める。
2. 定義ファイル（エントリポイント・基盤コード）→ `definition` が位置つきの木として安全に読み、確かめる。
3. `scan` がモジュールと対象ファイルを列挙 → `linecount` と `structure` が行と型・メソッドを計測（①規模計測）。`structure` が作った構文木（CompilationUnit）は `ParsedSources` に入れて、`callgraph` と `suggest` がそのまま使う（作り直さない）。
4. `callgraph` が呼び出しを解決し、`reach` が機能ごとの到達を求める（②到達解析）。
5. `run` が中間データ（JSON Lines、`run.json` を最後に）を書く。
6. `allocation` が分数で按分し、総量の整合を求める（③按分と合算）。
7. `report` が選んだ形式で書き、`cli.SummaryPrinter` が要約を標準出力へ出す。終了コードは整合が NG なら 2。

`report` コマンドは 5 の中間データを読み直し、6〜7 だけを行います。

### Key Design Decisions

- **ネットワークなし・解析対象を動かさない**：Web の種類を「なし」に固定。ArchUnit でネットワークの API、`URLClassLoader`、`ClassLoaderTypeSolver`、`JavaSymbolSolver.inject`、Guava の `com.google.common.net..` と `com.google.common.io.Resources` の参照を禁じる。
- **型の解決の順番**：ソース（`SourceTypeSolver`）→ 実行中の JDK のシステムのモジュール（`JdkModulePredicate`）→ 依存 JAR（`SafeJarTypeSolver`、javassist でバイト列を読むだけ）。決まらなければ自前の `FallbackResolver`。
- **構文木は 1 回だけ作り、型の解決の部品はグラフ作りのあいだだけ付ける**：CompilationUnit を作るのは `JavaParserStructureAnalyzer` の 1 か所だけ（`ParserConfiguration` は言語の水準 JAVA_25 だけを設定し、SymbolResolver を持たない）。0.1.1（intent symbol-resolver-fix）から、`callgraph.TypeResolution` が組み立てから `close()` までのあいだだけ、すべての構文木に同じ根の部品を使う `JavaSymbolSolver` を `Node.SYMBOL_RESOLVER_KEY` の data として付け、`close()` で外す。式の解決そのものは今も `JavaParserFacade.get(root)` を直接使う。以前の「差し込まない」判断が record などの解決の失敗の原因だった（`code-quality-assessment.md` の「修正済み」の節）。
- **record の正準コンストラクタの表し方**：構造の解析は compact constructor を `X#<init>(成分の型)`（種類 `COMPACT_CONSTRUCTOR`）として記録し、書かれていなければ `callgraph.SyntheticMethods` が同じ形の合成のコンストラクタを置く。JavaParser の解決の部品は compact constructor を持たず `CanonicalRecordConstructor` を返すため、0.1.2（intent record-ctor-edges）から `resolved` がその record の compact constructor へ対応づけ、結び付けられないソースの型のコンストラクタは外部の呼び出しにせず未解決にする（`code-quality-assessment.md` の「修正済み・0.1.2」）。
- **`this(...)` で型の解決の部品を信じる範囲**：JavaParser の `JavaParserFacade#solve(ExplicitConstructorInvocationStmt)` は、いちばん近い `ClassOrInterfaceDeclaration` のコンストラクタから選ぶ。0.1.2 から record の中では部品を使わず自前の解決に任せるが、enum の中では部品を使うため、クラスの中の enum の `this(...)` が外側のクラスのコンストラクタに解決される（`code-quality-assessment.md` の「既知の不具合」。intent enum-ctor-cleanup）。
- **正確な計算**：按分は `core.Fraction`（BigInteger の分数）で行い、丸めは表示だけ。
- **信頼できない入力**：入力のファイルは `core.InputText`（上限つき）だけから読む（ArchUnit で強制）。構文解析・構文木の走査・型の解決は、スタック 64 MB の専用のスレッド（`ParserThread`）で行う。
- **同梱物の管理**：同梱する依存は許可した一覧に限り、lockfile で版を固定し、NOTICE を一覧と解決した依存から生成してリポジトリの NOTICE とバイト列で比べる（`dependencies.md`）。

### Improvement Opportunities

- enum の中の `this(...)` も record と同じく自前の解決に任せる（いちばん近くで囲む型が `ClassOrInterfaceDeclaration` でなければ部品を使わない）。直し方の候補は `code-quality-assessment.md`。
- 本体から呼ばれない互換のコンストラクタ・作り方の補助・使われないメソッドを片付ける（一覧は `code-quality-assessment.md` の「技術的な負債」）。契約 C5 の 7 引数の `RunStore#writeIntermediate` も含む。
- （済み・0.1.2）compact constructor を持つ record の `new` を compact constructor へ対応づけ、ソースの型のコンストラクタを黙って「外部の呼び出し」に数えないようにした。
- （済み・0.1.1）構文木に SymbolResolver がないことで失敗する解決の経路を塞いだ。
- 依存のロックを runtimeClasspath 以外（テスト・ビルドの道具）へ広げるかを決める。
- 大きなクラス（`SymbolSolverCallGraphBuilder` 1,222 行）の分割。
- （済み）推移的に同梱される guava の版は、intent guava-cve-fix で Version Catalog と constraints で明示して管理するようにした。

## Interaction Diagrams

### analyze の流れ

```mermaid
sequenceDiagram
    participant U as 利用者
    participant A as FsaApplication / FsaRunner
    participant C as AnalyzeCommand
    participant D as DefinitionLoader
    participant S as ProjectScanner
    participant ST as StructureAnalyzer
    participant G as CallGraphBuilder
    participant R as ReachabilityAnalyzer
    participant RS as RunStore
    participant AL as AllocationEngine
    participant W as ReportWriter
    U->>A: java -jar ... analyze --project-root ... --entrypoints ...
    A->>C: picocli で実行
    C->>C: SettingsResolver で設定を決める
    C->>D: 定義ファイルを読む
    C->>S: モジュールと対象ファイルを列挙
    C->>RS: 実行のディレクトリを作る
    C->>ST: 行と構造を計測
    C->>G: 呼び出しを解決してグラフを作る
    C->>R: 機能ごとの到達
    C->>RS: 中間データを書く
    C->>AL: 按分と総量の整合
    C->>W: 選んだ形式で書く
    C-->>U: 要約と終了コード 0 / 1 / 2 / 3
```

テキストの代わり：利用者が analyze を実行 → 設定の決定 → 定義ファイルの読み込み → 列挙 → 実行のディレクトリの作成 → 構造の計測 → コールグラフ → 到達 → 中間データの書き出し → 按分 → 出力 → 要約と終了コード。

### 1 つの呼び出しの式の解決（callgraph）

```mermaid
sequenceDiagram
    participant ST as JavaParserStructureAnalyzer
    participant PS as ParsedSources
    participant B as SymbolSolverCallGraphBuilder
    participant TR as TypeResolution
    participant F as JavaParserFacade
    participant FB as FallbackResolver
    ST->>ST: new JavaParser(ParserConfiguration JAVA_25)。SymbolResolver なし
    ST->>PS: CompilationUnit を渡す
    B->>TR: create（CombinedTypeSolver：ソース → JDK → 依存 JAR）
    TR->>PS: すべての構文木に JavaSymbolSolver を付ける（0.1.1）
    alt record の中の this(...)（0.1.2）
        B->>B: 部品を使わない（未解決として扱う）
    else それ以外（enum の中の this(...) を含む）
        B->>F: solve(式)
    end
    alt 解決できて toAst がソースの宣言
        F-->>B: 宣言 → ParsedSources のシグネチャで辺（enum の中の this(...) は外側のクラスのコンストラクタになりうる）
    else 解決できて toAst が空（CanonicalRecordConstructor など）
        F-->>B: 宣言 → 合成のコンストラクタか compact constructor（0.1.2）へ辺。どちらもないソースの型のコンストラクタは未解決
    else 未解決か例外
        F-->>B: 未解決または例外
        B->>FB: 自前の解決（this(...) は ownerType のコンストラクタ。引数の型は F に聞く）
        FB-->>B: 呼び出し先、または未解決の理由
    end
    B->>TR: close（構文木から外す）
```

テキストの代わり：構造の解析が SymbolResolver のない構成で構文木を作り、`ParsedSources` で渡す。グラフ作りは `TypeResolution` が `CombinedTypeSolver` を組み立て、そのあいだだけ構文木に同じ根の `JavaSymbolSolver` を付ける。record の中の `this(...)` は部品を使わずに自前の解決へ進む（0.1.2）。ほかの式は `JavaParserFacade` で解決し、宣言がソースの節を持てばそのシグネチャへの辺にする。enum の中の `this(...)` は部品が外側のクラスのコンストラクタを選びうる（`code-quality-assessment.md` の「既知の不具合」）。節を持たない宣言は、合成のコンストラクタか compact constructor へ辺を作り、どちらもないソースの型のコンストラクタは未解決にする（0.1.2）。未解決か例外なら自前の解決へ進み、それでも決まらなければ未解決の理由を付ける。最後に `close` で構文木から外す。

### 配布物を作るときの同梱物の確かめ（ビルド）

```mermaid
flowchart TD
    toml[gradle/libs.versions.toml] --> rc[runtimeClasspath の解決]
    lock[gradle.lockfile] --> rc
    rc --> chk1[checkRuntimeDependencyAllowlist]
    allow[gradle/runtime-dependency-allowlist.csv] --> chk1
    rc --> gen[generateNotice]
    bl[bootLoader の解決] --> gen
    allow --> gen
    gen --> chk2[checkNotice]
    notice[NOTICE] --> chk2
    rc --> col[collectThirdPartyLicenses]
    gen --> jar[bootJar]
    col --> jar
    jar --> bjt[bootJarTest]
    allow --> bjt
    notice --> bjt
```

テキストの代わり：Version Catalog と lockfile から runtimeClasspath を解決 → 許可した一覧と比べる（`checkRuntimeDependencyAllowlist`）→ 一覧と解決した依存から NOTICE を作り（`generateNotice`）リポジトリの NOTICE と比べる（`checkNotice`）→ 告知のファイルを集め（`collectThirdPartyLicenses`）`bootJar` に入れる → `bootJarTest` が JAR の中身を一覧と NOTICE に照らして確かめる。すべて `./gradlew check` に含まれる。
