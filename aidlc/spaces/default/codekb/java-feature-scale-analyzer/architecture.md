# アーキテクチャ

## Architecture Analysis

### System Overview

単一の Gradle プロジェクトから作る、1 プロセスの CLI です。Spring Boot 4.2.0（Web なし）を DI と起動だけに使い、picocli がコマンドを受けます。解析の本体は 12 の部品のパッケージ（`cherry.fsa.*`）に分かれ、各部品はインターフェース（契約）だけを外へ見せます。実装の組み立ては `cherry.fsa.app.FsaConfiguration` の 1 か所だけで行います（`@Bean` メソッド 19。コンストラクタへの注入だけで、フィールドへの注入はない）。

ビルドの側には、配布物の同梱物を管理する仕組み（許可した一覧・lockfile・NOTICE の生成・JAR の中身のテスト）があり、`buildSrc` の純粋な Kotlin の関数がその規則を持ちます。intent help-text-deps（0.1.4 の時点）で、この仕組みと Version Catalog・constraints を読み直しました。intent jspecify-nullaway（0.1.5 の時点）で、Error Prone の設定と依存の構成を読み直しました（`technology-stack.md`）。

### Architectural Style

モジュラーモノリス（1 つの JAR、パッケージ単位の部品）で、パイプライン型の処理です。根拠：

- `ArchitectureRulesTest` が部品の依存の向き・循環のなさ・Spring と picocli を `cli`・`app` だけに閉じることを強制する。
- `core` と `allocation` は JDK 以外に依存しない（純粋な Java。`ArchitectureRulesTest#coreAndAllocationArePureJava` が `java..` と自分たちだけへの依存を求める。注釈のライブラリも例外にしていない）。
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

`report` コマンドは 5 の中間データを読み直し、6〜7 だけを行います。設定は `ReportCommand#merge` が「引数・設定ファイルで与えた値 ＞ 元の実行の値」で決めます。ただし出力先だけは元の実行の値（`run.json` の `outputDir`）を使わず、`--run-dir` の親のディレクトリを既定にします（`ReportCommand.java:261-263`。`run.json` の中のパスは開くのに使わない、NFR10.10）。

### Key Design Decisions

- **ネットワークなし・解析対象を動かさない**：Web の種類を「なし」に固定。ArchUnit でネットワークの API、`URLClassLoader`、`ClassLoaderTypeSolver`、`JavaSymbolSolver.inject`、Guava の `com.google.common.net..` と `com.google.common.io.Resources` の参照を禁じる。
- **型の解決の順番**：ソース（`SourceTypeSolver`）→ 実行中の JDK のシステムのモジュール（`JdkModulePredicate`）→ 依存 JAR（`SafeJarTypeSolver`、javassist でバイト列を読むだけ）。決まらなければ自前の `FallbackResolver`。
- **構文木は 1 回だけ作り、型の解決の部品はグラフ作りのあいだだけ付ける**：CompilationUnit を作るのは `JavaParserStructureAnalyzer` の 1 か所だけ（`ParserConfiguration` は言語の水準 JAVA_25 だけを設定し、SymbolResolver を持たない）。0.1.1（intent symbol-resolver-fix）から、`callgraph.TypeResolution` が組み立てから `close()` までのあいだだけ、すべての構文木に同じ根の部品を使う `JavaSymbolSolver` を `Node.SYMBOL_RESOLVER_KEY` の data として付け、`close()` で外す。式の解決そのものは今も `JavaParserFacade.get(root)` を直接使う。以前の「差し込まない」判断が record などの解決の失敗の原因だった（`code-quality-assessment.md` の「修正済み」の節）。
- **record の正準コンストラクタの表し方**：構造の解析は compact constructor を `X#<init>(成分の型)`（種類 `COMPACT_CONSTRUCTOR`）として記録し、書かれていなければ `callgraph.SyntheticMethods` が同じ形の合成のコンストラクタを置く。JavaParser の解決の部品は compact constructor を持たず `CanonicalRecordConstructor` を返すため、0.1.2（intent record-ctor-edges）から `resolved` がその record の compact constructor へ対応づけ、結び付けられないソースの型のコンストラクタは外部の呼び出しにせず未解決にする（`code-quality-assessment.md` の「修正済み・0.1.2」）。
- **`this(...)` で型の解決の部品を信じる範囲**：JavaParser の `JavaParserFacade#solve(ExplicitConstructorInvocationStmt)` は、いちばん近い `ClassOrInterfaceDeclaration` のコンストラクタから選ぶ。0.1.3（intent enum-ctor-cleanup）から、`this(...)` をいちばん近くで囲む型がクラスでない（record か enum）ときは部品を使わず自前の解決に任せる（`SymbolSolverCallGraphBuilder.java:660-661`、`insideClass` 670〜674 行）。
- **呼び出しの辺は「ソースに書かれた呼び出しの式」だけから作る**（0.1.3 の時点）：`CallSiteCollector` が集める式は、メソッドの呼び出し・`new`・`this(...)`／`super(...)`・メソッド参照と、enum 定数の作成・書かれていない `super()` だけ。try-with-resources が暗黙に呼ぶ `close()` は集めない（intent implicit-close-abstract の不具合①。`docs/report-guide.md` は 0.1.4 で直ったと書くが、この記録では確かめ直していない）。
- **上書きへの広げは「実際に動く本体」だけを呼び出し先にする**（0.1.3 の時点）：`TypeHierarchy#dispatchTargets` は本体のあるメソッドだけを返し、`sourceCallee` はその結果だけを辺にするので、静的に決まった抽象の宣言には辺がない。実装が見つからず、ラムダで実装されうる型（`mayBeImplementedAnonymously`）なら何も記録しない（不具合②。同上）。到達（`reach`）は辺だけをたどるので、宣言は未到達になる。原因と直し方の候補は `code-quality-assessment.md`。
- **正確な計算**：按分は `core.Fraction`（BigInteger の分数）で行い、丸めは表示だけ。
- **信頼できない入力**：入力のファイルは `core.InputText`（上限つき）だけから読む（ArchUnit で強制）。構文解析・構文木の走査・型の解決は、スタック 64 MB の専用のスレッド（`ParserThread`）で行う。
- **「値がない」の表し方**（intent jspecify-nullaway で確かめた、0.1.5 の時点）：null を広く使い、null を許す場所は Javadoc（「なければ null」など）で示す。注釈（JSpecify の `@Nullable`・`@NullMarked`）はなく、NullAway もない。`Optional` は JavaParser の API の戻り値と一部の自前のメソッドだけ。record の compact constructor が `Objects.requireNonNull` で null を拒む成分を確かめる（本体で 221 か所）。定義ファイルの読み込み（`definition`）は「不正な項目は null を返し、問題は別に集める」書き方。詳しくは `code-quality-assessment.md` の「null 安全性」。
- **同梱物の管理**：同梱する依存は許可した一覧に限り、lockfile で版を固定し、NOTICE を一覧と解決した依存から生成してリポジトリの NOTICE とバイト列で比べる（`dependencies.md`）。推移的な依存の版は直接の依存の宣言を変えず `constraints` で上げ、版は Version Catalog に置く（guava は `dependencies { constraints }`、ビルドスクリプトのクラスパスの commons-lang3 は `buildscript { dependencies { constraints } }`）。Error Prone のプラグイン（`errorprone(...)` の構成）は runtimeClasspath に入らず、この管理の外にある。

### Improvement Opportunities

- JSpecify の `@NullMarked` を 14 パッケージに置き、NullAway で main のコードの null の扱いを確かめる（intent jspecify-nullaway。見込みと気をつけることは `code-quality-assessment.md` の「null 安全性」）。
- try-with-resources の資源ごとに暗黙の `close()` の呼び出しを集め、明示の `r.close()` と同じ規則（上書き・外部・未解決）で解決する（不具合①。0.1.4 で直ったと `docs/report-guide.md` に書かれている。未確認）。
- 仮想の呼び出しで、静的な呼び出し先が本体のないソースのメソッドなら、その宣言も呼び出し先に入れる（不具合②。同上）。
- （済み・0.1.5）`fsa report --help` の `--output-dir` の説明を、`merge` の実際の既定（`--run-dir` の親）に合わせた（intent help-text-deps の変更 (1)。この回は文を読み直していない）。
- （済み・0.1.3）enum の中の `this(...)` も record と同じく自前の解決に任せるようにした。本体から呼ばれない互換のコンストラクタ・作り方の補助・使われないメソッド 16 件を片付けた（契約 C5 の 7 引数の `RunStore#writeIntermediate` を含む）。
- （済み・0.1.2）compact constructor を持つ record の `new` を compact constructor へ対応づけ、ソースの型のコンストラクタを黙って「外部の呼び出し」に数えないようにした。
- （済み・0.1.1）構文木に SymbolResolver がないことで失敗する解決の経路を塞いだ。
- 依存のロックを runtimeClasspath 以外（テスト・ビルドの道具・ビルドスクリプトのクラスパス）へ広げるかを決める。
- 大きなクラス（`SymbolSolverCallGraphBuilder`。0.1.3 で 1,225 行、0.1.5 で約 1,300 行）の分割。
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

### 引数の値の受け渡しと null（intent jspecify-nullaway）

```mermaid
sequenceDiagram
    participant P as picocli
    participant C as AnalyzeCommand
    participant SR as SettingsResolver
    participant CF as ConfigFileReader
    P->>C: @Option のフィールドへ値を入れる（与えなければ null のまま）
    C->>C: arguments()：putIfPresent が null を捨てて Map を作る
    C->>SR: resolve(command, arguments, 作業ディレクトリ)
    opt arguments に config がある
        SR->>CF: read(設定ファイル)
        CF-->>SR: Config（フィールド config に入れる。なければ null のまま）
    end
    SR->>SR: 値ごとに 引数 ＞ 設定ファイル ＞ 既定。値がなければ null を返し、誤りは problems に集める
    SR-->>C: Result（EffectiveSettings。platformPath・configPath などは null がありうる）
```

テキストの代わり：picocli は与えられたオプションだけをフィールドへ入れ、ほかは null のまま残す。`AnalyzeCommand#arguments` は `putIfPresent` で null を捨てた Map を `SettingsResolver` に渡す。`SettingsResolver` は設定ファイルがあればフィールド `config` に読み込み（なければ null）、キーごとに引数・設定ファイル・既定から値を選ぶ。値がない・誤りのときは null を返して問題を別に集める。結果の `EffectiveSettings` は、Javadoc で null を許す成分（`platformPath`・`configPath` など）を持つ。

### report の流れと出力先の決め方（intent help-text-deps）

```mermaid
sequenceDiagram
    participant U as 利用者
    participant C as ReportCommand
    participant SR as SettingsResolver
    participant RS as RunStore
    participant D as DefinitionLoader
    participant AL as AllocationEngine
    participant W as ReportWriter
    U->>C: report --run-dir DIR [--output-dir OUT]
    C->>SR: 引数と設定ファイルから決める（outputDir の既定は ./fsa-out、出どころは既定）
    C->>RS: readIntermediate(DIR の正規化した絶対パス)
    C->>D: 渡された定義を読む（entrypoints は digest を比べる）
    C->>C: merge：引数・設定ファイルの値 ＞ 元の実行の値。outputDir が与えられていなければ DIR の親（親がなければ DIR）
    C->>RS: createRun（出力先の下に新しい実行のディレクトリ）と中間データの写し
    C->>AL: 按分と総量の整合
    C->>W: 選んだ形式で書く
    C-->>U: 要約と終了コード 0 / 1 / 2 / 3
```

テキストの代わり：`report` は引数と設定ファイルから設定を決め、`--run-dir` の中間データを読み、渡された定義を読んでエントリポイント定義の digest を比べる。`merge` で、与えていない設定を元の実行の値で埋めるが、出力先だけは `--run-dir` の親のディレクトリ（親がなければ `--run-dir` そのもの）を既定にする。その下に新しい実行のディレクトリを作り、按分して書く。

### 1 つの呼び出しの式の解決（callgraph、0.1.3 の時点）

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
    alt record・enum の中の this(...)（0.1.2・0.1.3）
        B->>B: 部品を使わない（未解決として扱う）
    else それ以外
        B->>F: solve(式)
    end
    alt 解決できて toAst がソースの宣言
        F-->>B: 宣言 → ParsedSources のシグネチャ。上書きできれば TypeHierarchy で本体のある実装へ広げて辺（抽象の宣言そのものへの辺は作らない）
    else 解決できて toAst が空（CanonicalRecordConstructor など）
        F-->>B: 宣言 → 合成のコンストラクタか compact constructor（0.1.2）へ辺。どちらもないソースの型のコンストラクタは未解決
    else 未解決か例外
        F-->>B: 未解決または例外
        B->>FB: 自前の解決（this(...) は ownerType のコンストラクタ。引数の型は F に聞く）
        FB-->>B: 呼び出し先、または未解決の理由
    end
    B->>TR: close（構文木から外す）
```

テキストの代わり：構造の解析が SymbolResolver のない構成で構文木を作り、`ParsedSources` で渡す。グラフ作りは `TypeResolution` が `CombinedTypeSolver` を組み立て、そのあいだだけ構文木に同じ根の `JavaSymbolSolver` を付ける。record・enum の中の `this(...)` は部品を使わずに自前の解決へ進む（0.1.2・0.1.3）。ほかの式は `JavaParserFacade` で解決し、宣言がソースの節を持てばそのシグネチャにし、上書きできる呼び出しなら本体のある実装へ広げて辺にする（抽象の宣言そのものへの辺はない。`code-quality-assessment.md` の不具合②）。節を持たない宣言は、合成のコンストラクタか compact constructor へ辺を作り、どちらもないソースの型のコンストラクタは未解決にする（0.1.2）。未解決か例外なら自前の解決へ進み、それでも決まらなければ未解決の理由を付ける。最後に `close` で構文木から外す。

### 上書きできる呼び出しの記録と到達（0.1.3。intent implicit-close-abstract）

```mermaid
flowchart TD
    walk["CallSiteCollector.walk<br/>呼び出し・new・this/super・メソッド参照"] --> solve[解決：ソースのメソッド callee]
    tryres[try-with-resources の資源] -. 集めない（不具合①） .-> walk
    solve --> virt{上書きできる呼び出しか}
    virt -- いいえ --> edge1[callee への辺]
    virt -- はい --> dt["TypeHierarchy.dispatchTargets<br/>本体のある実装だけ"]
    dt -- 1 つ以上 --> edgeN[実装への辺（宣言への辺はない：不具合②）]
    dt -- 0 --> anon{mayBeImplementedAnonymously}
    anon -- 真 --> drop[何も記録しない（不具合②）]
    anon -- 偽 --> noimpl[未解決 NO_IMPLEMENTATION]
    edge1 --> reach[reach：辺だけをたどる]
    edgeN --> reach
```

テキストの代わり：`CallSiteCollector#walk` が書かれた呼び出しの式を集める（try-with-resources の暗黙の `close()` は集めない）。解決した呼び出し先がソースのメソッドで、上書きできる呼び出しでなければその宣言へ辺を作る。上書きできる呼び出しなら `TypeHierarchy#dispatchTargets` の本体のある実装だけへ辺を作り、抽象の宣言そのものへの辺は作らない。実装が 0 なら、ラムダ・無名クラスで実装されうる型は何も記録せず、そうでなければ `NO_IMPLEMENTATION` の未解決にする。到達は辺だけをたどる。（0.1.3 の時点の図。0.1.4 以降の変化は確かめ直していない。）

### 配布物を作るときの同梱物の確かめ（ビルド）

```mermaid
flowchart TD
    toml[gradle/libs.versions.toml] --> cons[build.gradle.kts の constraints（guava）]
    cons --> rc[runtimeClasspath の解決]
    lock[gradle.lockfile] --> rc
    rc --> chk1[checkRuntimeDependencyAllowlist]
    allow[gradle/runtime-dependency-allowlist.csv] --> chk1
    rc --> gen[generateNotice（buildSrc の NoticeBuilder）]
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
    ep[errorprone の構成（error_prone_core）] -. コンパイルだけ。runtimeClasspath に入らない .-> javac[compileJava / compileTestJava]
```

テキストの代わり：Version Catalog の版を constraints が当て、lockfile と合わせて runtimeClasspath を解決 → 許可した一覧と比べる（`checkRuntimeDependencyAllowlist`）→ 一覧と解決した依存の pom・jar から NOTICE を作り（`generateNotice`）リポジトリの NOTICE と比べる（`checkNotice`）→ 告知のファイルを集め（`collectThirdPartyLicenses`）`bootJar` に入れる → `bootJarTest` が JAR の中身を一覧と NOTICE に照らして確かめる。すべて `./gradlew check` に含まれる。同梱の依存の版を上げるときは、Version Catalog・lockfile・一覧・NOTICE の 4 か所を同じ変更でそろえないと、このどこかで失敗する。ビルドスクリプトのクラスパス（commons-lang3）と Error Prone の構成（`errorprone(...)`。NullAway を足すならここ）はこの流れに入らない（ロックも一覧もない）。
