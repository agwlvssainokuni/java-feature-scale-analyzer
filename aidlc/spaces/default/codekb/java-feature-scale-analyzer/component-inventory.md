# 部品の一覧

依存の向きは `ArchitectureRulesTest` の `ALLOWED` が強制します（`cli` と `app` は全部品を参照できる）。外部ライブラリは本体のコードが直接 import するものだけを書きます。版は `technology-stack.md` を参照。

どのパッケージにも `package-info.java` はなく、JSpecify の注釈（`@NullMarked`・`@Nullable`）もまだ使っていません（0.1.5。intent jspecify-nullaway）。パッケージごとの null の扱いの傾向は `code-quality-assessment.md` の「null 安全性」。

### cherry.fsa.app
- 責務：起動の入口（`FsaApplication`。Web なし・ロゴなし・コマンドの引数を Spring の設定値にしない）、全部品の Bean の登録（`FsaConfiguration`。`@Bean` メソッド 19、コンストラクタの引数で渡す）、picocli の実行（`FsaRunner`）、終了コードの受け渡し（`ExitCodeHolder`）。
- 依存：全部品、Spring Boot、picocli-spring-boot-starter。

### cherry.fsa.cli
- 責務：`fsa`・`analyze`・`report`・`suggest-entrypoints` のコマンド、処理の順番（`AnalyzeCommand` だけが持つ。グラフ作りは `structure.parsed().onParserThread(...)` の中で呼ぶ）、設定の解決（`SettingsResolver`・`ConfigFileReader`。設定ファイルは YAML と JSON を読む）、依存 JAR の展開（`ClasspathExpander`）、誤りと要約の表示（`FsaCommandLine` が入力の誤り・引数の誤り・内部エラーの言語を日本語に固定する、63 行）、版（`ToolVersion`）、`--verbose` の切り替えの契約（`VerboseLogging`。実装は `app.FsaConfiguration` のラムダ）。
- `ReportCommand`（intent help-text-deps で 0.1.4 の時点に読み直した）：picocli の `@Option` の説明（`--help` の文）と、与えていない設定を元の実行の値で埋める `merge` を持つ。出力先の既定は `--run-dir` の親（`ReportCommand.java:261-263`）。説明を確かめるテストはない（`api-documentation.md` の表）。
- picocli が値を入れるフィールド（`@Spec` と `@Option`）は 4 クラスで参照型 33。与えなければ null のまま（intent jspecify-nullaway）。
- 依存：全部品、picocli、SLF4J。

### cherry.fsa.core
- 責務：共通のモデル（`Fraction`・`LineCounts`・`MethodSignature`・`MethodSelector`・`AllocationInput`・`AllocationTarget`・`Diagnostic` など。enum の `Bucket`・`ShareKind`・`ReachKind`・`ImplicitRole`・`AllocationMode` の Javadoc に「u1 では〜」の古い記述がある（0.1.3 の時点））、例外（`FsaInputException`・`FsaInternalException`・`FsaSchemaMismatchException`）、信頼できない入力の唯一の入口（`InputText`）、`Glob`、`DisplayText`。
- 依存：JDK だけ（`ArchitectureRulesTest#coreAndAllocationArePureJava` が強制。JSpecify の注釈を置くとこの規則に触れる見込み）。

### cherry.fsa.scan
- 責務：Maven（`pom.xml` の `<modules>`）と Gradle（`settings.gradle(.kts)` の `include`）のモジュール検出、選択と除外、対象ファイルの列挙（`DefaultProjectScanner`。既定の除外 `**/build/**`・`**/target/**`、記号リンクと循環の扱い）。ビルドは実行しない。
- 依存：core。

### cherry.fsa.linecount
- 責務：状態機械による行の分類（code / comment / blank）。
- 依存：core、scan。

### cherry.fsa.structure
- 責務：JavaParser（Java 25）による型とメソッドの収集、暗黙の役割、入れ子の深さの事前の確かめ、専用スレッドでの構文解析。**ツールの中で CompilationUnit を作る唯一の部品**（`JavaParserStructureAnalyzer`、`ParserConfiguration` は言語の水準 JAVA_25 だけで SymbolResolver なし）。作った構文木を `ParsedSources`（相対パス → CompilationUnit、宣言 → シグネチャ、FQCN → 型の宣言、自前の型の名前の解決 `TypeNameResolver`、`onParserThread`）で `callgraph` と `suggest` に渡す。record の compact constructor は `MethodUnit.Kind.COMPACT_CONSTRUCTOR` で、シグネチャは正準コンストラクタと同じ `X#<init>(成分の型)`（`MethodCollector`）。
- 主なクラス：`JavaParserStructureAnalyzer`（package-private）、`ParsedSources`、`ParserThread`、`TypeNameResolver`、`TypeCollector`、`MethodCollector`、`ImplicitRoles`、`NestingDepth`。公開の型は `StructureAnalyzer`・`StructureResult`・`FileMeasurement`・`MethodUnit`・`TypeUnit`・`ParsedSources`。
- 依存：core、scan、linecount、JavaParser core。

### cherry.fsa.callgraph
- 責務（0.1.3 の時点の記録）：呼び出し箇所の収集（`CallSiteCollector`）と呼び出し先の解決（`SymbolSolverCallGraphBuilder`：ソース → JDK → 依存 JAR、決まらなければ `FallbackResolver`）、型の階層と上書きの判定（`TypeHierarchy`）、合成のメソッド（`SyntheticMethods`）、依存 JAR の事前の確かめ（`JarInspector`）。型の解決の部品は `TypeResolution` が 1 回の実行に 1 つ組み立て（`CombinedTypeSolver` に `SourceTypeSolver`・`ReflectionTypeSolver`＋`JdkModulePredicate`・`SafeJarTypeSolver`）、`JavaParserFacade.get(root)` を直接使い、0.1.1 からグラフ作りのあいだだけ構文木に同じ根の `JavaSymbolSolver` を付けて `close()` で外す。解決した宣言は、ソースの節があればそのシグネチャ、なければ合成のコンストラクタか record の compact constructor（0.1.2）へ対応づけ、どちらもないソースの型のコンストラクタは未解決、それ以外は外部の呼び出しとして数える（`resolved`）。`this(...)` は record・enum の中では部品を使わず自前の解決に任せる（0.1.2・0.1.3）。上書きできるソースのメソッドへの呼び出しは、`TypeHierarchy#dispatchTargets` の本体のある実装だけへ辺を作り、抽象の宣言そのものへは作らない。実装がなく、ラムダ・無名クラスで実装されうる型なら何も記録せず、そうでなければ `NO_IMPLEMENTATION`（`sourceCallee`）。try-with-resources の暗黙の `close()` は呼び出しの式として集めない（`CallSiteCollector`）。この 2 つが intent implicit-close-abstract の不具合（`code-quality-assessment.md`。0.1.4 で直ったと `docs/report-guide.md` に書かれている。未確認）。
- 未解決の理由：部品の例外のうち `UnsolvedSymbolException` 以外と深い再帰は `RESOLVER_ERROR`（`reasonOf`・`knownReceiverReason`）。
- 依存：core、structure、JavaParser symbol-solver-core（推移的に guava・javassist）、javassist（`TypeResolution` が直接 import）。ArchUnit により symbol-solver を使えるのはこのパッケージだけ。本体のコードは guava（`com.google.common.*`）を import しないので、guava の版を上げても本体のコードは変わらない。

### cherry.fsa.reach
- 責務：幅優先の到達（`BreadthFirstReachabilityAnalyzer`：距離とシグネチャの辞書順の待ち行列、`<clinit>` への辺）、暗黙の紐づけ（`ImplicitLinker`：呼び出し元のない GETTER_SETTER と INJECT_CONSTRUCTOR）、最短の経路（`ShortestPaths`）。グラフにない辺（未解決の呼び出し、0.1.3 の時点の抽象の宣言・暗黙の `close()`）の先は到達しない。型の階層は知らず、辺だけをたどる。
- 依存：core、callgraph、structure、definition。

### cherry.fsa.definition
- 責務：エントリポイント定義と基盤コード定義の安全な読み込みと確かめ（`SafeDocuments`・`TreeChecks`・`EntrypointDefinitionReader`・`PlatformRuleReader`）。形式は拡張子で決める（`SafeDocuments.Format#of`：`.yaml`・`.yml`・`.json`・`.csv`）。位置つきの木 `DocumentNode` は sealed interface で、record（`ObjectNode`・`ArrayNode`・`ScalarNode`）の暗黙の読み出しが `line()`・`column()` を実装する（`node.line()` の 4 か所が `NO_IMPLEMENTATION` になる理由）。不正な項目は null を返して問題を集める書き方（`return null` が 23 か所。intent jspecify-nullaway）。
- 依存：core、Jackson（databind・dataformat-yaml・dataformat-csv）。

### cherry.fsa.allocation
- 責務：基盤コード定義の当てはめ、分数による按分（`EQUAL_REACH`・`CALL_COUNT`）、総量の整合、表示の丸めの注記。
- 依存：core だけ（純粋な Java。`core` と同じ ArchUnit の規則）。

### cherry.fsa.run
- 責務：実行のディレクトリの作成、中間データ（JSON Lines）の書き出しと、上限つきの読み直し、エントリポイント定義の digest。未解決の呼び出しは `FileSystemRunStore` が並べ替えて `unresolved.jsonl` に書く。出力先を作れないときの誤りは `--output-dir` を名指しする（`RunDirectories.java:75`・`:94`）。
- 依存：core、scan、structure、callgraph、reach、definition、Jackson core。

### cherry.fsa.report
- 責務：共通の内部データ（`ReportModel`）から jsonl・json・csv・md を書く。csv の式の防止、md の値の加工。
- 依存：core、allocation、messages、Jackson core。

### cherry.fsa.messages
- 責務：日本語と英語の文言、言語の選択。
- 依存：なし。

### cherry.fsa.suggest
- 責務：アノテーションの対応表、エントリポイントの候補の抽出、仮の機能 ID、説明（`MappingDescriber` は `ParsedSources` の構文木を読むが、型の解決は使わない）、上書きしないひな形の書き出し。
- 依存：core、structure、scan、JavaParser core。

### docs
- 責務：利用者と開発者向けの設計書（`docs/spec/ja/`・`docs/spec/en/`、各 21 ファイル。0.1.4 の後に古い `docs/specification.md`・`.en.md` を置き換えた）と出力の読み方（`docs/report-guide.md`・`.en.md`、0.1.4）。README から案内する。設計書の 18 章（技術の選択）は同梱物と道具の版（guava・error_prone_annotations・commons-lang3 など）と脆弱性への方針を、19 章は `BootJarContentsTest` のテストの一覧と commons-lang3 の版を、20 章はリリースの確かめを書く。
- 依存：`src/main/java/cherry/fsa/` の振る舞いと、ビルドの定義（Version Catalog・lockfile・許可した一覧）の版。振る舞いや版を変えるときは、日本語版と英語版を同じ変更で直す。

### buildSrc cherry.fsa.notice
- 責務：許可した一覧の読み込み（`Allowlist`：見出し 7 列、`split(",")` なのでセルにカンマを書けない、座標の形と重複の確かめ、選べるライセンスは Apache-2.0・EPL-2.0・MIT）、NOTICE の組み立て（`NoticeBuilder`：一覧と解決した依存の食い違いをまとめて失敗、依存を座標の辞書順に、名前は pom の `<name>`、入手先は pom の `<url>`→`<scm><url>`→Maven Central の座標、jar の告知のファイルの一覧）、告知のファイルの選び方と写す先（`NoticeFiles`）、pom の安全な読み込み（`PomInfo`、DTD なし）、MIT の著作権の表示の決め方（`MitCopyright`）。配布物には含まれない。
- 依存：Kotlin の標準ライブラリと JDK（テストは JUnit・AssertJ）。`buildSrc/settings.gradle.kts` が本体と同じ Version Catalog を読む。

### build-config
- 責務：`build.gradle.kts` の確かめと生成のタスク（`checkRuntimeDependencyAllowlist`・`generateNotice`・`collectThirdPartyLicenses`・`checkNotice`・`bootJar`・`bootJarTest`・`printVersion`）、Version Catalog（`gradle/libs.versions.toml`）、lockfile（`gradle.lockfile`、runtimeClasspath と bootLoader）、許可した一覧、依存の版の constraints（同梱の guava は `dependencies { constraints }`、ビルドスクリプトのクラスパスの commons-lang3 は `buildscript { dependencies { constraints } }`。どちらも理由を `because` に書く）、ツールの版（`version`、26 行、0.1.5）、コンパイルの設定（`tasks.withType<JavaCompile>().configureEach` で `-Werror -Xlint:all,-processing,-serial` と Error Prone。main とテストのコンパイルに同じに当たる。414〜422 行）。
- 依存：buildSrc cherry.fsa.notice、Gradle のプラグイン（Spring Boot・Spotless・Error Prone）。

### ci-workflows
- 責務：`.github/workflows/ci.yml`（3 つの OS の check・JAR の起動、依存グラフへの送信）、`.github/workflows/release.yml`（タグからの下書き）、`.github/dependabot.yml`。
- 依存：GitHub Actions（コミットの識別子で固定）。

### test-suite
- 責務：単体テスト、end-to-end テスト（`app/*EndToEndTest`、フィクスチャに対して CLI を実行）、設計の規則（`ArchitectureRulesTest`）、JAR の中身（`packaging/BootJarContentsTest`、タグ `bootJar`。`BOOT-INF/lib` と一覧の一致、`META-INF/NOTICE` とリポジトリの NOTICE の一致、guava 33.7.2 以上の同梱を名指しで確かめる。判定の関数は `guava-33.8.0-jre.jar` を真とする）、cloc との比較（`cloc/ClocComparisonTest`）、buildSrc のテスト。
- 依存：JUnit Jupiter、AssertJ、ArchUnit、spring-boot-test、`src/test/resources/`。
