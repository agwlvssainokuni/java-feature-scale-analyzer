# 部品の一覧

依存の向きは `ArchitectureRulesTest` の `ALLOWED` が強制します（`cli` と `app` は全部品を参照できる）。外部ライブラリは本体のコードが直接 import するものだけを書きます。版は `technology-stack.md` を参照。

### cherry.fsa.app
- 責務：起動の入口（`FsaApplication`。Web なし・ロゴなし・コマンドの引数を Spring の設定値にしない）、全部品の Bean の登録（`FsaConfiguration`）、picocli の実行（`FsaRunner`）、終了コードの受け渡し（`ExitCodeHolder`）。
- 依存：全部品、Spring Boot、picocli-spring-boot-starter。

### cherry.fsa.cli
- 責務：`fsa`・`analyze`・`report`・`suggest-entrypoints` のコマンド、処理の順番（`AnalyzeCommand` だけが持つ）、設定の解決（`SettingsResolver`・`ConfigFileReader`）、依存 JAR の展開（`ClasspathExpander`）、誤りと要約の表示、版（`ToolVersion`）。
- 依存：全部品、picocli、SLF4J。

### cherry.fsa.core
- 責務：共通のモデル（`Fraction`・`LineCounts`・`MethodSignature`・`MethodSelector`・`AllocationInput`・`AllocationTarget`・`Diagnostic` など）、例外（`FsaInputException`・`FsaInternalException`・`FsaSchemaMismatchException`）、信頼できない入力の唯一の入口（`InputText`）、`Glob`、`DisplayText`。
- 依存：JDK だけ。

### cherry.fsa.scan
- 責務：Maven（`pom.xml` の `<modules>`）と Gradle（`settings.gradle(.kts)` の `include`）のモジュール検出、選択と除外、対象ファイルの列挙。ビルドは実行しない。
- 依存：core。

### cherry.fsa.linecount
- 責務：状態機械による行の分類（code / comment / blank）。
- 依存：core、scan。

### cherry.fsa.structure
- 責務：JavaParser（Java 25）による型とメソッドの収集、暗黙の役割、入れ子の深さの事前の確かめ、専用スレッドでの構文解析。
- 依存：core、scan、linecount、JavaParser core。

### cherry.fsa.callgraph
- 責務：呼び出し箇所の収集と呼び出し先の解決（ソース → JDK → 依存 JAR、自前の解決）、型の階層と上書きの判定、依存 JAR の事前の確かめ（`JarInspector`）。
- 依存：core、structure、JavaParser symbol-solver-core（推移的に guava・javassist）、javassist（`TypeResolution` が直接 import）。ArchUnit により symbol-solver を使えるのはこのパッケージだけ。

### cherry.fsa.reach
- 責務：幅優先の到達、暗黙の紐づけ、最短の経路。
- 依存：core、callgraph、structure、definition。

### cherry.fsa.definition
- 責務：エントリポイント定義と基盤コード定義の安全な読み込みと確かめ（`SafeDocuments`・`TreeChecks`・`EntrypointDefinitionReader`・`PlatformRuleReader`）。
- 依存：core、Jackson（databind・dataformat-yaml・dataformat-csv）。

### cherry.fsa.allocation
- 責務：基盤コード定義の当てはめ、分数による按分（`EQUAL_REACH`・`CALL_COUNT`）、総量の整合、表示の丸めの注記。
- 依存：core だけ（純粋な Java）。

### cherry.fsa.run
- 責務：実行のディレクトリの作成、中間データ（JSON Lines）の書き出しと、上限つきの読み直し、エントリポイント定義の digest。
- 依存：core、scan、structure、callgraph、reach、definition、Jackson core。

### cherry.fsa.report
- 責務：共通の内部データ（`ReportModel`）から jsonl・json・csv・md を書く。csv の式の防止、md の値の加工。
- 依存：core、allocation、messages、Jackson core。

### cherry.fsa.messages
- 責務：日本語と英語の文言、言語の選択。
- 依存：なし。

### cherry.fsa.suggest
- 責務：アノテーションの対応表、エントリポイントの候補の抽出、仮の機能 ID、説明、上書きしないひな形の書き出し。
- 依存：core、structure、scan、JavaParser core。

### buildSrc cherry.fsa.notice
- 責務：許可した一覧の読み込み（`Allowlist`、選べるライセンスは Apache-2.0・EPL-2.0・MIT）、NOTICE の組み立て（`NoticeBuilder`）、告知のファイルの選び方と写す先（`NoticeFiles`）、pom の安全な読み込み（`PomInfo`、DTD なし）、MIT の著作権の表示の決め方（`MitCopyright`）。配布物には含まれない。
- 依存：Kotlin の標準ライブラリと JDK（テストは JUnit・AssertJ）。

### build-config
- 責務：`build.gradle.kts` の確かめと生成のタスク（`checkRuntimeDependencyAllowlist`・`generateNotice`・`collectThirdPartyLicenses`・`checkNotice`・`bootJar`・`bootJarTest`・`printVersion`）、Version Catalog、lockfile、許可した一覧。
- 依存：buildSrc cherry.fsa.notice、Gradle のプラグイン（Spring Boot・Spotless・Error Prone）。

### ci-workflows
- 責務：`.github/workflows/ci.yml`（3 つの OS の check・JAR の起動、依存グラフへの送信）、`.github/workflows/release.yml`（タグからの下書き）、`.github/dependabot.yml`。
- 依存：GitHub Actions（コミットの識別子で固定）。

### test-suite
- 責務：単体テスト、end-to-end テスト（`app/*EndToEndTest`、フィクスチャに対して CLI を実行）、設計の規則（`ArchitectureRulesTest`）、JAR の中身（`packaging/BootJarContentsTest`、タグ `bootJar`）、cloc との比較（`cloc/ClocComparisonTest`）、buildSrc のテスト。
- 依存：JUnit Jupiter、AssertJ、ArchUnit、spring-boot-test、`src/test/resources/`。
