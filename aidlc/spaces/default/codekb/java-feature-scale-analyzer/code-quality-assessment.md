# コードの品質の評価

## テスト

- 本体：`src/test/java/cherry/fsa/` に約 70 のテストのクラス（約 15,800 行）。buildSrc：`buildSrc/src/test/kotlin/cherry/fsa/notice/` に 5 クラス。`@Test` は合わせて約 556（intent guava-cve-fix の時点。その intent で `BootJarContentsTest` に guava の版の確かめを足した。その後の intent symbol-resolver-fix・record-ctor-edges で callgraph のテストが増え、0.1.4 で `app/CloseAbstractEndToEndTest` が増えている。全体の数は数え直していない）。
- 種類：パッケージごとの単体テスト、フィクスチャに対して CLI を実行する end-to-end テスト（`app/AnalyzeEndToEndTest`・`AllocationEndToEndTest`・`CallGraphEndToEndTest`・`InputsEndToEndTest`・`SuggestEndToEndTest`・`CloseAbstractEndToEndTest`）、性能（`AllocationPerformanceTest`）、資源の使い方（`callgraph/ResourceUsageTest`）、Java 25 の構文の確かめ（`structure/JavaParserJava25ProbeTest`）、cloc との比較（`cloc/ClocComparisonTest`。CI の Linux では `FSA_REQUIRE_CLOC=true`）、JAR の中身（`packaging/BootJarContentsTest`、`bootJarTest` だけで動く）。
- callgraph のテストは 13 ファイル、2,724 行（intent symbol-resolver-fix で `RecordAndLambdaResolutionTest`・`BrokenTypeSolver`、intent record-ctor-edges（0.1.2）で `RecordConstructorEdgesTest`（292 行）・`UnmappedConstructorTypeSolver`・`CountingTypeSolver` とフィクスチャ `fixtures/callgraph/record-constructors` が増えた）。structure のテストは 3 ファイル、1,018 行。テストの構文木は本番と同じ `StructureAnalyzer.create()` で作る（`callgraph/Sources.java`）。
- record のコンストラクタへの呼び出しは、0.1.2 から `RecordConstructorEdgesTest` が確かめる（compact constructor を持つ record の `new`、委ねる書かれた形との両方、成分の型の名前、合成の正準コンストラクタ、クラス・record・enum の中の入れ子の record とローカルの record の `this(...)` と `new`、`externalCallCount` を等号で、結び付けられないソースのコンストラクタは未解決になること）。
- enum のコンストラクタの `this(...)` は、0.1.3 から `EnumConstructorEdgesTest` が確かめる（0.1.2 まではテストがなく、その不具合が見逃されていた）。
- 上書きへの広げは `SymbolSolverCallGraphBuilderTest#interfaceCallsExpandToImplementationsOrNoImplementation`（421〜447 行）・`#typeNamesAndOverrideListsAreResolvedOnlyOnce`（648〜675 行）・`CallGraphEndToEndTest#interfaceAndParentCallsReachAllImplementations`（239〜268 行）が、**抽象の宣言への辺がないこと（0.1.3 の不具合②の振る舞い）を前提に**、呼び出し箇所の数と `dispatchTargetCount` を等号で確かめていた（0.1.3 の時点。0.1.4 での書き換えは確かめていない）。
- try-with-resources の暗黙の `close()` を確かめるテストは 0.1.3 にはなかった。`fixtures/walking-skeleton`・`allocation`・`inputs` にはインタフェース・抽象メソッドもない。
- `report` のコマンド（intent help-text-deps で確かめた）：`ReportCommandTest#helpListsEveryOptionOfReport`（463〜479 行）は `report --help` にオプションの名前が出ることだけを確かめ、説明の文は確かめない。出力先の既定は `#mergeKeepsTheScopeOfTheSourceRunAndDefaultsTheOutputToItsParent`（482 行〜。`merged.outputDir()` が `--run-dir` の親で、出どころが `SOURCE_RUN`）が確かめる。
- JAR の中身（intent help-text-deps で確かめた）：`BootJarContentsTest` は `BOOT-INF/lib` と一覧の一致、`META-INF/NOTICE` とリポジトリの NOTICE のバイト列の一致、guava が 1 つで 33.7.2 以上（`FIRST_PATCHED_GUAVA`）、判定の関数そのもの（`guava-33.8.0-jre.jar` は真）、`--version`・`--help` の起動を確かめる。guava の版を上げてもテストのコードは変わらない。
- カバレッジ：JaCoCo 0.8.16、行カバレッジ 80% を下回ると `./gradlew check` が失敗。
- 文字コード：テストの JVM に `stdout.encoding`・`stderr.encoding`・`file.encoding` を UTF-8 で渡す（Windows の CI のため）。

## 静的な確かめと設計の規則

- Error Prone 2.53.0（プラグイン `net.ltgt.errorprone` 5.2.0）、`-Werror -Xlint:all,-processing,-serial`（違反でビルドが失敗）。`build.gradle.kts:414-422` の `tasks.withType<JavaCompile>().configureEach` で main とテストのコンパイルに同じに当たり、チェックごとの指定はない（`disableWarningsInGeneratedCode = true` だけ）。NullAway はない（intent jspecify-nullaway で確かめた）。
- Spotless：palantir-java-format、ライセンスヘッダー（フィクスチャの `.java` と buildSrc の `.kt` はヘッダーだけ）、行末の空白、末尾の改行。
- `ArchitectureRulesTest`（ArchUnit 1.5.1）：契約の型だけを公開、Spring と picocli は `cli`・`app` だけ、`core`・`allocation` は純粋な Java（`coreAndAllocationArePureJava`、146〜154 行：`java..` と `core..`・`allocation..` だけに依存）、依存の向き、循環なし、ネットワークの API なし、解析対象を読み込まない・動かさない（`analysedCodeIsNeverLoadedOrRun`：`URLClassLoader`・`ClassLoaderTypeSolver`・`JavaSymbolSolver.inject`・Guava のネットワークまわりを禁止）、`callgraph` で名前からクラスを読み込まない、symbol-solver は `callgraph` だけ、既定の文字コードを使わない、信頼できない入力は `InputText` だけ、多態の型の扱いなし、プロセスやスクリプトを起動しない。読み込むのは本体のクラスだけ（`ImportOption.Predefined.DO_NOT_INCLUDE_TESTS`、91 行）。intent symbol-resolver-fix で、構文木に SymbolResolver を付けてよいのは `callgraph.TypeResolution` だけ、という扱いになった（`TypeResolution` の Javadoc）。

## null 安全性（intent jspecify-nullaway、0.1.5 の時点）

コンパイルはしておらず、件数はソースの文字列の検索と要所の通読からの見込みです（NullAway の実際の報告の数ではない）。根拠の行と例の一覧は `aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/reverse-engineering/developer-scan.md` の「Technical Debt Signals」。

### 今の状態

- 注釈：`package-info.java` は 14 パッケージのどれにもない。`org.jspecify` の import は 0 件。null を許す成分・引数・戻り値は Javadoc に書くだけ（null に触れるコメントは 40 ファイル・83 行。「なければ null」「ほかは null」など）。
- 書き方の傾向：「値がない」を null で表す。`Objects.requireNonNull` が 221 か所（record の compact constructor が中心）、`== null`／`!= null` が約 200 か所。`Optional` は JavaParser の API の戻り値と一部の自前のメソッドだけ（`callgraph` に多い）で、`orElse(null)` で null に戻す所が 8 か所。
- 違反にならない見込みのもの：Spring の注入は `app.FsaConfiguration` の `@Bean` メソッドとコンストラクタの引数だけで、フィールドへの注入はない。Jackson はストリームの読み書きと `CsvMapper` の書き出しだけで、デシリアライズ用のクラスはない。

### NullAway（JSpecifyMode、`@NullMarked`、main だけ、ERROR）を有効にしたときの違反の見込み

| # | 種類 | 量の見込み | 集中しているところ |
|---|---|---|---|
| A | picocli が後から入れるフィールド（`@Spec`・`@Option`）が初期化されない | フィールド 33。報告はコンストラクタごとにまとまり 4 件前後 | `cli` の `AnalyzeCommand`・`ReportCommand`・`SuggestEntrypointsCommand`・`FsaCommand`。オプションは与えなければ null のまま（`defaultValue` なし） |
| B | `@Nullable` のない戻り値で null を返す | `return null` 35 か所と三項演算子・`orElse(null)` の十数か所。メソッドにして約 30 | `definition`（23）、`cli`（`SettingsResolver`・`ConfigFileReader`）、`callgraph`、`run`（`BoundedLineReader#next`）、`scan` |
| C | null の実引数を `@Nullable` のない引数・record の成分へ渡す | 86 か所（30 ファイル） | `callgraph`（27）、`run`（12）、`structure`（12）、`allocation`（8）、`core`（8）。受け手は `core.Diagnostic`・`InputProblem`・`AllocationTarget`・`FsaInputException`・`MethodSelector`、`allocation.AllocationShare`、`structure.TypeUnit`・`FileMeasurement`、`run.EffectiveSettings`・`Run`、`report.ReportModel`、`definition.FeatureDefinition`、`linecount.FileLineProfile` など、Javadoc で null を許す成分 |
| D | null になりうるフィールドの参照 | 10 前後 | `cli.SettingsResolver#config`（`config.file()` を 188・236・418 行で確かめずに使う）、`callgraph.SourceTypeSolver#parent`・`SafeJarTypeSolver#parent`、`definition.SafeDocuments` の `listener` |
| E | `Map#get` の結果をそのまま使う | 10〜30 | `scan.ModuleResolver`（117・169・225 行）、`allocation.DefaultAllocationEngine`（154・175 行） |
| F | JSpecifyMode の総称型の確かめ | 数件 | `callgraph`（`FallbackResolver.java:264` の `List<String>` への null、`SymbolSolverCallGraphBuilder.java:1197` の `Optional#map(sourceTypeNames::get)`） |
| G | JDK のメソッドの戻り値のモデル | 数件〜十数件 | `Path#getParent()`・`getFileName()`（11 か所）、`Throwable#getMessage()`（`cli/FsaCommandLine.java:125`）、`Properties#getProperty`（`cli/ToolVersion.java:41`）、`ThreadLocal#get`（`structure/ParserThread`） |

- 全体の見込み：最初のコンパイルで 120〜200 件（B と C が大半）。`@Nullable` を宣言（record の成分・引数・戻り値・フィールド）に 50〜80 か所付けると、その先で確かめずに使う所が 30〜80 件出てくる。javac の既定では 1 回に 100 件までしか表示しない（`-Xmaxerrs`）。
- 集中の順（見込み）：`callgraph` ＞ `definition` ＞ `cli` ＞ `run`・`structure` ＞ `core`（C の受け手の宣言）。`app`・`messages`・`report`・`linecount`・`reach` は少ない。
- 評価：null の扱いは Javadoc で一貫して書かれており、`@Nullable` を付ける場所の手がかりは揃っている（fair）。一方で、不変条件で守られているだけの参照（D）や、読み込みの「不正なら null」の書き方（B）は、注釈だけでは通らず、確かめの追加か `Objects.requireNonNull` での明示が要る。

### 導入で気をつけること（ビルドとテストの規則）

- **main だけにする**：Error Prone の設定は main とテストのコンパイルに同じに当たる（`build.gradle.kts:414-422`）。NullAway は compileJava だけで有効にし、compileTestJava では明示的に外す必要がある。テストは本体と同じパッケージ名なので、本体の `package-info` の `@NullMarked` がテストのコンパイルにも見える見込みがあり、「`@NullMarked` のコードだけを確かめる」設定だけでは外しきれない。
- **`-Werror`**：WARN の重さでも失敗するので、段階的に入れることはできない。違反の解消と有効化は同じ変更に入る。
- **ArchUnit**：`coreAndAllocationArePureJava` は `core`・`allocation` が `java..` 以外に依存することを禁じる。`package-info` の `@NullMarked` と `org.jspecify.annotations.Nullable` は ArchUnit の依存に数えられる見込みが高く、規則に `org.jspecify.annotations..` を足さないと `./gradlew check` が失敗しうる。
- **JSpecify の宣言**：今は推移的にだけ入っていて、compileClasspath に載るかは確かめていない（`dependencies.md` の「JSpecify と NullAway の扱い」）。
- **Spotless**：新しい `package-info.java` 14 個もライセンスヘッダーと palantir-java-format の対象。
- **振る舞いを変えない**：違反の解消で null の確かめを足すと分岐が変わりうる。null が来ないことが不変条件で決まっている所は `Objects.requireNonNull` で表し、本当に null がありうる所は `@Nullable` を付ける、の区別が要る（scope refactor の約束）。
- **IDE の設定**：`.idea/compiler.xml` は Gradle の注釈処理のパスを写しているので、`errorprone` の構成に NullAway を足すと変わりうる（team.md の約束で `.idea/` もコミットする）。

## CI/CD

- `.github/workflows/ci.yml`：push と pull request（main）で、ubuntu-24.04・macos-15・windows-2025 の `./gradlew check`、`bootJar`、`java -jar ... --version`・`--help`。テストの結果と JaCoCo の報告を保存。main への push では `dependency-submission`（依存の一覧を依存グラフへ送る。書き込みの権限はこのジョブだけ）。
- `.github/workflows/release.yml`：タグ `v*.*.*` で、タグが main の上にあることと版の一致 → 3 OS の check → JAR と SHA-256 → Releases の下書き（公開は手動）。`download-artifact` は v8.0.2、`upload-artifact` は v7.0.2（intent guava-cve-fix）。
- Actions はコミットの識別子で固定し、`persist-credentials: false`、既定の権限は読み取りだけ。
- Dependabot：gradle と github-actions を週 1 回。PR #3（guava）と PR #4（commons-lang3）は 0.1.5 で取り込んだ（intent help-text-deps）。
- リリース：タグ `v0.1.0`〜`v0.1.5`（intent help-text-deps の記録による）。`build.gradle.kts:26` は `0.1.5`。README の手順 6（`README.md:220`）は、次の変更を始めるときにその版（例 `0.1.6`）へ直接上げ、`-SNAPSHOT` は使わないと定める。

## 文書

- `README.md`（日本語）・`README.en.md`：使い方、定義ファイル、出力、終了コード、既知の限界、リリースの手順、ライセンス。0.1.4 の時点で、設定ファイルの見出しは「（YAML / JSON）」（138 行）、出力の表の `reconciliation.json`・`intermediate/` に「`--format` によらず必ず書く」（172 行・174 行）、言語の限界の文に入力の誤り・引数の誤り・内部エラーの文が入っている（208 行）。0.1.3 の時点の誤記 E3・E5・E6 は README では直っている（README.en は同じ行を確かめていない）。report のオプションの表はない。
- 設計書 `docs/spec/ja/`・`docs/spec/en/`（各 21 ファイル）：0.1.4 の後に古い `docs/specification.md`・`.en.md` を置き換えた（コミット `48060f4`）。下の誤記の一覧の E4・E19 は古い仕様書の行を引いているので、設計書の行には合わない。
- `docs/report-guide.md`・`docs/report-guide.en.md`：0.1.4 の振る舞いを書く。
- 本体のクラスは日本語の Javadoc で、要件の ID を引く。null を許す成分・引数・戻り値も Javadoc に書く（上の「null 安全性」）。ただし `core` の enum などに Unit の途中の時点の古い記述が残る（E7〜E17、0.1.3 の時点）。
- `samples/self-analysis/`：このリポジトリ自身を解析するサンプル（intent symbol-resolver-fix で追加）。

## 評価（3 段階）

| 観点 | 評価 | 根拠 |
|---|---|---|
| 命名の明快さ | good | 部品・役割が名前に表れる（`SafeJarTypeSolver`・`BoundedLineReader` など） |
| 関数の大きさ | fair | ほとんどは小さいが、`SymbolSolverCallGraphBuilder`（0.1.5 で 1,316 行）・`TypeHierarchy`（655 行）が大きい |
| 誤りの扱い | fair | 入力の誤り・整合の NG・内部エラーを終了コードで分け、続けられる問題は診断に残す。0.1.2 で、ソースの型のコンストラクタに結び付けられない解決を黙って外部の呼び出しにせず、診断つきの未解決にした（`SymbolSolverCallGraphBuilder.java:775-777`）。0.1.3 の時点では、ラムダで実装されうる型への実装のない呼び出しを、辺にも未解決にもせずに黙って捨てていた（1059〜1063 行。下の不具合②） |
| null の扱い | fair | null を許す場所は Javadoc に一貫して書かれ、null を許さない成分は `Objects.requireNonNull` で確かめる。注釈と機械による確かめはない（上の「null 安全性」） |
| テストの存在 | fair | 全部品に単体テスト、end-to-end、設計の規則、JAR の中身。picocli の `--help` の説明の文を確かめるテストはない（オプションの名前だけ） |
| 重複 | good | jsonl・json・csv が同じ行（`ReportRows`）から書く |
| 使われないコード | good | TODO / FIXME / HACK は 0 件（0.1.3）。本体から呼ばれない互換のコンストラクタなど 16 件は 0.1.3 で消した。`DocumentNode#column()` はどこからも呼ばれていない |
| 文書の正しさ | fair | 設計書・読み方の文書はソースの振る舞いに合わせて書かれているが、0.1.4 の時点で `report --help` の `--output-dir` の説明、`docs/report-guide.md:642` の `--output-dir` の既定、Version Catalog と設計書の版の理由の文がずれていた（下の「intent help-text-deps の変更で気をつけること」。0.1.5 でどこまで直ったかはこの回は確かめていない。Version Catalog の理由の文は 0.1.5 で版から切り離した形になっている） |

## intent help-text-deps の変更で気をつけること（0.1.4 の時点。0.1.5 で取り込み済み）

> 0.1.5 の時点で、Version Catalog（guava 33.8.0-jre・commons-lang3 3.22.0 とその理由の文）・`gradle.lockfile`・許可した一覧・`version` が変わっていることを intent jspecify-nullaway で見た。`ReportCommand` の説明・NOTICE・設計書・README は読み直していない。

### 変更 (1)：`report --help` の `--output-dir` の説明

- 0.1.4 の文：`ReportCommand.java:91` `"出力先（既定：元の実行と同じ出力先）"`。
- 実際の既定：`ReportCommand#merge`（261〜263 行）が、`outputDir` を引数・設定ファイルで与えていなければ `--run-dir` の親のディレクトリ（親がなければ `--run-dir` そのもの）にする。元の実行の `run.json` の `outputDir` は読まない。元の実行のディレクトリを別の場所へ動かすと、0.1.4 の文と食い違う。
- 合わせる先：設計書 `docs/spec/{ja,en}/05-cli.md:66`（「`--run-dir` の親のディレクトリ（元の実行と同じ出力先）」）。
- 同じずれ（計画の外）：`docs/report-guide.md:642`（英語版も）は report で変えられるものに `--output-dir` を挙げ、「指定しなければ元の実行の値を使います」とまとめている。`merge` は与えていない `outputDir` の出どころを `SOURCE_RUN` と記録する（252〜257 行）ので、`run.json` の出どころの記録も「元の実行の値」と読める。
- テスト：説明の文を確かめるテストはない。回帰を確かめるなら `ReportCommandTest#helpListsEveryOptionOfReport` に説明の文を足すのが近い（scope bugfix の「対象の不具合の回帰のテスト」の候補）。

### 変更 (2)：guava 33.8.0-jre（同梱）

- 直す場所の表は `dependencies.md` の「guava を 33.8.0-jre にしたときに直した場所」。要点：Version Catalog・**lockfile（`--write-locks` で作り直す）**・許可した一覧・NOTICE（`generateNotice` の結果を写す）・設計書 18 章。
- `BootJarContentsTest` は変えなくてよい。

### 変更 (3)：commons-lang3 3.22.0（ビルドの時だけ）

- `gradle/libs.versions.toml:16-17` の版と理由の文、設計書 `18-tech-stack.md:113`・`:198` に加え、**`docs/spec/{ja,en}/19-development.md:53` にも 3.21.0 があった**。lockfile・一覧・NOTICE は変わらない。

### 版の 0.1.5

- `build.gradle.kts:26` の `version`、README・README.en のインストールの例（JAR の名前）、`docs/report-guide{,.en}.md` の冒頭の版（5・7・9 行など）が 0.1.4 を書いていた。0.1.5 の時点で `version` は `0.1.5`（ほかは読み直していない）。

## 既知の不具合①：try-with-resources が暗黙に呼ぶ `close()` への辺がない（intent implicit-close-abstract、0.1.3 の時点）

> この節と次の節は 0.1.3 の時点の記録です。`docs/report-guide.md`（0.1.4）は 306 行・702 行で、どちらも 0.1.4 から呼び出しがあれば届くと書いています。intent help-text-deps・jspecify-nullaway ではコードを読み直していません（0.1.5 の `SymbolSolverCallGraphBuilder` に `Kind.IMPLICIT_CLOSE` の分岐があることだけを見た）。

### 症状

0.1.3 の JAR で確かめた（`build/close-abstract-probe/`。`build/` の下の確かめ用で、リポジトリには入っていない）。`try (Res r = new Res()) { ... }`（`Res implements AutoCloseable`）と `try (existing) { ... }` のどちらでも、`Res#close()` への呼び出し箇所はなく、`Res#close()` とその中からだけ呼ばれるメソッドが未到達になる。未解決にも診断にも出ない。自己計測では `TypeResolution#close()`（`SymbolSolverCallGraphBuilder.java:163` の資源）、`CsvReportWriter$Csv#close()`（`CsvReportWriter.java:75`・`:81`・`:88`）、`IntermediateRecordWriter$JsonLines#close()`（`FileSystemRunStore.java:257`・`:338`・`:366`・`:377`）の 3 つ（code 25 行）が UNREACHED。`src/main` の try-with-resources 30 か所のうち、ほかの 22 か所は資源が JDK・依存 JAR の型。

### 原因

1. 呼び出しの式を集めるのは `CallSiteCollector#walk`（`CallSiteCollector.java:291-312`）で、拾う節は `MethodCallExpr`・`ObjectCreationExpr`・`ExplicitConstructorInvocationStmt`・`MethodReferenceExpr` だけ（296〜302 行）。種類 `Kind`（67〜80 行）に暗黙の `close()` にあたるものがない。
2. `TryStmt#getResources()` の資源は、中の `new` などが拾われるだけで、資源そのものは呼び出しとして扱われない。`Builder#handle`（`SymbolSolverCallGraphBuilder.java:288-294`）も集めた式しか解決しない。

### 直し方の候補（選ぶのは要件の段階）

1. **（推奨）種類 `IMPLICIT_CLOSE` を足し（`Kind` の最後。並び順を変えない）、`walk` で `TryStmt` の資源ごとに式を作る。`Builder` で資源の静的な型（宣言の型、`var`・`try (r)` は式の型）を型の解決の部品で求め、引数のない `close` を解決して、明示の `r.close()` と同じ経路（`resolved`→`sourceCallee`／`externalDispatchTargets`／外部の呼び出し）へ渡す。** 呼び出し元は資源の式を囲むメソッド（ラムダ・無名クラスの中なら囲むメソッド）、位置は資源の式の始まり（資源ごとに別の ID）。受け手を見る `isVirtualCall`・`receiverTypeOf`・`isExternalVirtualCall`・`receiverOfExternalCall` は今 `MethodCallExpr`・`MethodReferenceExpr` だけを見るので、新しい種類の分岐が要る。
2. 資源の宣言の型の名前を自前で FQCN にし（`ParsedSources#resolveType`）、`TypeHierarchy` で `close()` を探す。単純だが、`var`・`try (r)`、JDK の型を受け手にしたソースの上書きを取りこぼす。
3. `CallEdgeContributor` で後から足す：本番では登録しない約束で、型の解決の部品が閉じた後に動くので型を決められない。採らない。

決めること：型が見つからない資源（依存 JAR を渡さないときのライブラリの型）を `NOT_IN_SOURCE` の未解決にするか、何も記録しないか。JDK の型の資源は外部の呼び出しの数（`--verbose` のログだけ）を増やす。

## 既知の不具合②：抽象メソッドの宣言が、呼ばれていても到達にならない（intent implicit-close-abstract、0.1.3 の時点）

### 症状

- インタフェース・抽象クラスの抽象メソッドへの呼び出しは、本体のある実装へだけ辺を作る。宣言そのものへの辺はないので、宣言（多くは code 1 行と Javadoc）は UNREACHED に入る。
- 実装が見つからず、その型が「ラムダ・無名クラスで実装されうる」と判定されると、**辺も未解決も記録しない**。0.1.3 の JAR で、抽象メソッドが 1 つのインタフェースをフィールドのラムダだけで実装した `hook.fire()` は、`callsites.jsonl` にも `unresolved.jsonl` にも出なかった（`build/close-abstract-probe/`）。
- 自己計測では、UNREACHED の枠に抽象メソッドの宣言が 30（code 39 行）。`VerboseLogging#enable()`（`FsaConfiguration.java:111` のラムダで実装、`AnalyzeCommand.java:227`・`ReportCommand.java:144` から呼ばれる）、`CallEdgeContributor#contribute(...)`（本体に実装なし、`SymbolSolverCallGraphBuilder.java:199` から呼ばれる）、`TypeHierarchy$Matcher#own(...)`（ラムダだけ、`TypeHierarchy.java:436`・`:451`・`:483`）は「何も記録しない」に当たる。`cli/VerboseLogging.java`・`callgraph/CallEdgeContributor.java` はファイルごと UNREACHED。基盤の枠の中では `Messages#text(...)` も到達しない。

### 原因

1. `Builder#sourceCallee`（`SymbolSolverCallGraphBuilder.java:1045-1066`）は、上書きできる呼び出しで `hierarchy.dispatchTargets(start, callee)` の結果だけを呼び出し先にする（1054〜1058 行）。
2. `TypeHierarchy#dispatchTargets`（`TypeHierarchy.java:376-387`）→ `runsIn`（431〜461 行）は本体のあるメソッドだけを返す（438 行・454 行で抽象を落とし、始まりの型でないインタフェースは 441〜443 行で数えない）。
3. 結果が空のとき、`mayBeImplementedAnonymously`（`TypeHierarchy.java:335-347`）が真なら何も記録せずに戻り（`SymbolSolverCallGraphBuilder.java:1059-1063`）、偽なら `NO_IMPLEMENTATION`（1065 行）。この判定は、無名クラス・ローカルクラスが継承・実装した型に加えて、**ソースのどこかにラムダかメソッド参照が 1 つでもあれば**（`hasLambdas`、245〜248 行）抽象メソッドが 1 つのソースのインタフェースすべてを真にする。
4. `reach` は辺だけをたどる（`BreadthFirstReachabilityAnalyzer$Graph#next`、200〜218 行）。

抽象のクラスの抽象メソッドも同じ。default メソッドは本体があり、受け手の型がそのインタフェースなら始まりの型の default として今も到達する。メソッド参照で抽象のメソッドに解決されたものも `sourceCallee` を通るので同じ。

### 直し方の候補（選ぶのは要件の段階）

1. **（推奨）`sourceCallee` で、仮想の呼び出しの静的な呼び出し先 `callee` が本体のないソースのメソッドなら、`dispatchTargets` の結果に `callee` を足して記録する。** 実装がない・ラムダだけのときも宣言への辺はできる（「何も記録しない」はなくなる）。`dispatchTargetCount` は宣言を含む呼び出し先の数にする（同じ `callSiteId` の行の数と値が合う）。`NO_IMPLEMENTATION` は、(a) 宣言への辺を作ったうえで実装がないときは今までどおり未解決にも残す（推奨。record の暗黙の読み出しで実装されるものが見えたまま。同じ `callSiteId` が `callsites.jsonl` と `unresolved.jsonl` の両方に出るが、それを禁じる確かめはない）か、(b) 出さない。宣言は DIRECT で到達し、その行が機能へ按分され、メソッド外の行の比率（BR3.1）も機能へ寄る。
2. 到達の側で、実装に届いたら上書きされた宣言も到達にする：別の経路で実装に届いたときも宣言が入り、`reach` に型の階層の知識が要る。採らない。
3. 按分の側で抽象の宣言を寄せる：呼び出しの規則でなくなる。採らない。

### 直すときに気をつけること

- 書き換えの要るテスト：上の「テスト」の 3 つ（呼び出し箇所の数 150 → 200、`containsExactly("p.Bank#pay() 2", "p.Card#pay() 2")` と `(2, 2)` に宣言が加わる）。`TypeHierarchyTest` は直しを `Builder` に置けば変わらない。
- 書き換えの要る文書：下の誤記の一覧の E19 と、サンプルの README の「残る未到達」の説明。
- 自己計測の見込み：①で 3 メソッド（code 25）、②で 29 メソッド（code 38。`DocumentNode#column()` はどこからも呼ばれないので残る）が到達になり、抽象メソッドだけのインタフェースのファイルのメソッド外の行も機能へ移る。UNREACHED の code は 216.20 から、おおよそ 110〜125 行になる見込み（直した JAR で計測し直して決める）。呼び出し箇所は 2,490 から増え、未解決の 91 件は (a) なら変わらない。

## 誤記・古い記述（intent implicit-close-abstract で洗い出した。0.1.3 の時点）

0.1.4 の時点の状態：E2 は report の `--config` の説明（`ReportCommand.java:88`）が「YAML / JSON」、E3・E5・E6 は README で直っていることを intent help-text-deps で見た。0.1.5 の時点で、E2 の analyze の `--config` の説明（`AnalyzeCommand.java:124`）も「YAML / JSON」になっていることを intent jspecify-nullaway で見た。ほかの行は確かめ直していない。E4・E19 は古い仕様書 `docs/specification.md` の行で、その文書は設計書 `docs/spec/` に置き換わった。

| # | file:line | 今の文 | 正しい内容 | 根拠のコード |
|---|---|---|---|---|
| E1 | `cli/ConfigFileReader.java:125` | 「設定ファイルは YAML で書き、拡張子 .yaml か .yml を付けてください。」 | YAML（.yaml・.yml）か JSON（.json）で書く、と書く（`DefaultDefinitionLoader.java:51-52` と同じ形） | `ConfigFileReader.java:121-122`、`SafeDocuments.java:119-131` |
| E2 | `cli/AnalyzeCommand.java:124`・`ReportCommand.java:88`・`SuggestEntrypointsCommand.java:85` | `--config` の説明「設定ファイル（YAML）」 | 「設定ファイル（YAML / JSON）」 | 同上 |
| E3 | `README.md:138`・`README.en.md:150` | 見出し「設定ファイル（YAML）」 | 「（YAML / JSON）」 | 同上 |
| E4 | `docs/specification.md:360`（`.en` も） | 「`.yaml`・`.yml` を想定。コードは `.json` も読む」 | `.yaml`・`.yml`・`.json` を読む、`.csv` と知らない拡張子は誤り、と言い切る | 同上 |
| E5 | `README.md:172`・`:174`（`README.en.md:186`・`:188`） | `result/reconciliation.json`・`intermediate/` に書く条件がない | 「`--format` によらず必ず書く」 | `report/ReportWriter.java:24`、`cli/AnalyzeCommand.java:339`、`docs/report-guide.md:530-538` |
| E6 | `README.md:208`・`README.en.md:249` | 「`--help` の文と、入力の誤りの文は日本語だけ」 | 入力の誤り・引数の誤り・内部エラーの文も日本語だけ（仕様 15 章と同じ） | `cli/FsaCommandLine.java:63` |
| E7 | `core/Bucket.java:20` | `PLATFORM`「基盤（u1 では常に 0）。」 | 基盤コード定義の規則に当てはまった行 | `allocation/DefaultAllocationEngine.java:231`・`:279` |
| E8 | `core/ShareKind.java:18` | 「u1 が付けるのは DIRECT と ALLOCATED だけ（BR8.6）。」 | 削る（IMPLICIT も付ける） | `allocation/DefaultAllocationEngine.java:303` |
| E9 | `core/ShareKind.java:24` | `IMPLICIT`「暗黙の紐づけ（u3）。」 | 暗黙の紐づけ（IMPLICIT_CLASS_FALLBACK のメソッドの行） | 同上 |
| E10 | `core/ReachKind.java:18` | 「u1 が付けるのは ENTRY_POINT と DIRECT だけ（BR7.2）。」 | 削る（3 つとも付ける） | `reach/BreadthFirstReachabilityAnalyzer.java:96` |
| E11 | `core/ImplicitRole.java:18`（23・25 行の「（u2）」も） | 「u1 が付けるのは ENTRY_POINT と NORMAL だけ（BR4.5）。」 | 削る（4 つとも付ける） | `structure/ImplicitRoles.java:73`・`:76`・`:82` |
| E12 | `core/AllocationMode.java:18`・`:23` | 「u1 が使うのは EQUAL_REACH だけ（BR8.1）。」、`CALL_COUNT`「（u5）」 | 2 つとも使う（--allocation） | `allocation/DefaultAllocationEngine.java:325-326` |
| E13 | `callgraph/CallSite.java:30` | 「呼び出し先の実装の数（u1 では常に 1）」 | その式の呼び出し先の数（広げなければ 1） | `SymbolSolverCallGraphBuilder.java:1119-1133` |
| E14 | `callgraph/UnresolvedCall.java:43` | `NOT_SUPPORTED_YET`「まだ扱わない書き方（u3 の後に残るものは 0 件を目指す）。」 | 自前の解決の途中の値で、最終の理由としては出ない | `SymbolSolverCallGraphBuilder.java:643-647` |
| E15 | `callgraph/ClasspathSpec.java:22` | 「u1 では常に空。中身は u3 が決める。」 | --classpath を展開した依存 JAR の並び | `cli/ClasspathExpander.java` |
| E16 | `core/AllocationInput.java:30`・`:31`・`:137`・`:181` | 「u1 では常に空」「u1 では使わない」 | 削る（今は使う） | `cli/AnalyzeCommand.java:327`、`allocation/DefaultAllocationEngine.java:93` |
| E17 | `core/FsaSchemaMismatchException.java:21` | 「u1 では型だけを定義し、投げるのは u5（report コマンド）。」 | report が中間データを読み直すときに投げる | `run/IntermediateDataReader.java:178` |
| E18 | `callgraph/CallEdgeContributor.java:23-26` | 「初版の本番の構成では1つも登録しない。」 | 誤りではない（0.1.3 も登録しない）。直さない | `app/FsaConfiguration.java:90` |
| E19 | `docs/report-guide.md:297-298`・`:304`・`:405-408`・`:465-480`・`:625`・`:679`・`:693-694`、`docs/specification.md` 7.1・7.4・7.8・15（英語版も） | 不具合①②の今の振る舞い | 直した後の振る舞い | 上の①② |
| E20 | 版の 0.1.3（`build.gradle.kts:26`、README のコマンドの例、`samples/self-analysis/README.md` のコマンド、`docs/*` の冒頭と版の章） | 0.1.3 | 0.1.4（過去の計測の記録の「0.1.3 で…」は残す） | — |
| E21 | `cli/ReportCommand.java:91`（intent help-text-deps） | `--output-dir`「出力先（既定：元の実行と同じ出力先）」 | 既定は `--run-dir` の親のディレクトリ（設計書 `docs/spec/{ja,en}/05-cli.md:66` と同じ） | `ReportCommand.java:261-263` |
| E22 | `docs/report-guide.md:642`（`.en` も。intent help-text-deps、計画の外） | report で変えられるものに `--output-dir` を挙げ「指定しなければ元の実行の値を使います」 | `--output-dir` の既定は `--run-dir` の親 | 同上 |

E1〜E20 の各行の細かい行番号と正しい文の案は `aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/reverse-engineering/developer-scan.md` にある。E21・E22 は `aidlc/spaces/default/intents/261129-help-text-deps/inception/reverse-engineering/developer-scan.md`。

## （修正済み・0.1.3）入れ子の enum の `this(...)` が、外側のクラスのコンストラクタへの辺になる（intent enum-ctor-cleanup）

0.1.3 で、`this(...)` をいちばん近くで囲む型がクラスでない（record か enum）ときは型の解決の部品を使わず自前の解決に任せるようにした（`SymbolSolverCallGraphBuilder.java:660-661`、`insideClass` 670〜674 行）。回帰のテストは `EnumConstructorEdgesTest`。以下は 0.1.2 の時点の記録。

### 症状

0.1.2 の JAR で確かめた（`build/enum-probe/`・`build/enum-probe2/`。どちらも `build/` の下の確かめ用で、リポジトリには入っていない）。

| 形 | `this(...)` の辺 | 正しいか |
|---|---|---|
| 最上位の enum（`Top(String a) { this(a, 0); }`） | `Top#<init>(String)` → `Top#<init>(String,int)` | 正しい |
| クラスの中の enum（外側の `Outer` に `(String,int)` のコンストラクタがある） | `Outer$Color#<init>(String)` → **`Outer#<init>(String,int)`** | 誤り |
| クラスの中の enum（外側のクラスはコンストラクタを書いておらず、enum は `this()`） | `DefaultOuter$E#<init>(String)` → **`DefaultOuter#<init>()`**（合成の既定のコンストラクタ） | 誤り |
| クラスの中の record の中の enum | `ClassRecordEnum$R$E#<init>(String)` → **`ClassRecordEnum#<init>(String,int)`** | 誤り |
| クラスの中の enum（外側のクラスに引数の合うコンストラクタがない） | enum 自身のコンストラクタ | 正しい |
| record・interface・enum の中の enum | enum 自身のコンストラクタ | 正しい |
| enum の中のクラスの `this(...)` | そのクラスのコンストラクタ | 正しい |
| enum 定数の作成（`RED("r")` など） | enum 自身のコンストラクタ | すべての形で正しい |

誤った辺は、外側のクラスのコンストラクタを到達させ、enum の委ねる先のコンストラクタを未到達にします。辺の向きが違うだけなので、未解決の件数にも診断にも表れません。このリポジトリ自身には `this(...)` で委ねるコンストラクタを持つ入れ子の enum がないため（`grep` で確かめた）、サンプルの自己計測の数は変わらない見込みです。

### 原因（コードと JavaParser 3.28.2 のクラスファイルで確かめたこと）

1. `SymbolSolverCallGraphBuilder.Builder#solve`（`SymbolSolverCallGraphBuilder.java:649-664`）は、`this(...)` をいちばん近くで囲む型が record のとき（`insideRecord`、667〜671 行）だけ型の解決の部品を使わずに未解決にし（657〜658 行）、それ以外は `facade.solve(invocation)`（659 行）を呼ぶ。enum の中の `this(...)` は部品へ行く。
2. `JavaParserFacade#solve(ExplicitConstructorInvocationStmt, boolean)` は `invocation.findAncestor(ClassOrInterfaceDeclaration.class)` で型を探す（`javap -c` で確かめた）。なければ `SymbolReference.unsolved()`、あってもクラスでなければ（interface）`IllegalStateException("Expected to be a class -- cannot call this() or super() within an interface.")`、クラスならその `getConstructors()` から `ConstructorResolutionLogic.findMostApplicable` で選ぶ。`EnumDeclaration` と `RecordDeclaration` は `ClassOrInterfaceDeclaration` ではないので飛ばされ、その外側のクラスが選ばれる。
3. 外側のクラスに引数の合うコンストラクタがあると「解決できた」になり、`resolved`（738〜792 行）が、そのソースの節のシグネチャ（書かれたもの、740〜748 行）か、合成の既定のコンストラクタ（757〜763 行）へ辺を作る。
4. ほかの形（最上位の enum、外側が enum か record だけ、いちばん近いクラス・インターフェースが interface、外側のクラスに合うコンストラクタがない）は、未解決か例外（346〜351 行）で自前の解決 `FallbackResolver#explicitConstructor`（`FallbackResolver.java:187-200`）へ進む。`this(...)` は `target = ownerType` で、`ownerType` は `CallSiteCollector` が型ごとに渡す `TypeUnit#fqcn()`（`CallSiteCollector.java:160-187`）なので、入れ子の enum では `p.Outer$Color` になり、`methodsByType` の鍵（`MethodUnit#declaringType`）と一致する。自前の解決は enum でも正しく当てる。ただし、すべての引数の型が分かるときだけ採用するので、引数の型が分からない `this(...)` は未解決になりうる。
5. 0.1.2（intent record-ctor-edges）で record について同じ問題を直したとき、条件を record に限ったため、enum が残った。

### 直し方の候補（選ぶのは要件の段階）

1. **（推奨）`insideRecord` を「いちばん近くで囲む型が `ClassOrInterfaceDeclaration` でない（record か enum）」に広げ、そのときは部品を使わずに自前の解決に任せる**（657〜671 行）。0.1.2 の record の直し方と同じ形で、上の表の誤りの 3 行がすべて直る。enum の `this(...)` が部品で正しく解決されていた形はもともとないので、悪くなる形はない見込み。
2. 部品の結果を確かめる：返されたコンストラクタの宣言した型が `this(...)` を囲む型と違えば捨てて自前の解決に任せる。原因に依らず外側の型への誤りを防げるが、1 より分岐が増える。
3. enum の中では、囲む `EnumDeclaration` を `resolve()` して `getConstructors()` から `ConstructorResolutionLogic.findMostApplicable` で選ぶ。部品の引数の型の推論を使えるが、部品の内部の API に寄りかかる量が多く、0.1.2 の方針と揃わない。

### 直すときに気をつけること

- 回帰のテストの候補：クラスの中の enum の `this(...)`（外側に引数の合うコンストラクタがある形と、合成の既定のコンストラクタだけの形）、クラスの中の record の中の enum、record・interface・enum の中の enum（今も正しいことの確かめ）、enum 定数の作成が変わらないこと、`externalCallCount` を等号で確かめること。
- ローカルの enum は構文解析の段階でファイル全体が UNPARSED になる（下の「既知の限界」）ので、ローカルの型の扱い（`SymbolSolverCallGraphBuilder.java:327-336` の `isLocal`）には、今は enum の分岐は要らない。

## 既知の限界：ローカルの enum があると、ファイル全体が解析できない（intent enum-ctor-cleanup）

- メソッドの中で `enum Size { ... }` を宣言したファイル（Java 16 から書ける）は、javaparser-core 3.28.2 の文法が受け付けず、`files.jsonl` で `parseStatus: UNPARSED`（`(line 5,col 14) Parse error. Found "{", expected one of "," ";" "=" "@" "["`）になる。そのファイルのすべての行が UNPARSED の枠に入る（`build/enum-probe/src/main/java/p/LocalEnum.java` で確かめた）。javaparser-core 3.28.2 には `LocalClassDeclarationStmt` と `LocalRecordDeclarationStmt` はあるが、enum を宣言の文として受ける形はない。
- ツールの側では直せない（JavaParser の版を上げるのを待つ）。0.1.3 で README・README.en の「既知の限界」に書かれた（0.1.4 の `README.md:204` にある）。ローカルの interface も同じかは確かめていない。

## （修正済み・0.1.2）compact constructor を持つ record の `new` が、辺も未解決も残さずに消える（intent record-ctor-edges）

- 症状だったこと：自己計測で、本体の record のコンストラクタ 77 のうち 68 に呼び出し元の辺がなく、約 930 の code の行が `UNREACHED` に入っていた。JavaParser の `JavaParserRecordDeclaration#getConstructors()` が compact constructor を含めず、`new X(...)` を宣言の位置のない `CanonicalRecordConstructor`（`toAst()` が空）に解決し、`resolved` の最後で黙って外部の呼び出しに数えていたため。
- 直し方（0.1.2）：`resolved` で、ソースの型のコンストラクタが合成の既定のものでなければ、その record の compact constructor（`RecordDeclaration#getCompactConstructors()` の節を `parsed.signatureOf` で引く。構造の解析と名前が必ず一致する）を呼び出し先にする（`SymbolSolverCallGraphBuilder.java:764-771`、`compactConstructor` 795〜801 行）。それでも結び付けられなければ、外部の呼び出しにせず診断つきの `NOT_IN_SOURCE` の未解決にする（772〜774 行）。record の中の `this(...)` は部品を使わずに自前の解決に任せる（`insideRecord`、653〜658 行。クラスの中の入れ子の record で外側のクラスのコンストラクタに解決されていたのを防ぐ）。ローカルの record の `this(...)`・正準コンストラクタは、ローカルのクラスのメンバーと同じく辺を作らない（`isLocal`・`declaredInLocalType`、327〜336 行・750〜755 行）。回帰のテストは `RecordConstructorEdgesTest`。
- 直した後の自己計測（`samples/self-analysis/output/20261129T095921Z-998c33e9/`）：未解決の呼び出しは 91 件（`RESOLVER_ERROR` 36、`NOT_IN_SOURCE` 20、`RECEIVER_UNKNOWN` 16、`AMBIGUOUS` 15、`NO_IMPLEMENTATION` 4）。UNREACHED の枠は code 452.46・comment 955.21・blank 152.53 行で、UNREACHED のメソッドは 84（メソッドの中の code 266 行）。その中身は下の「技術的な負債」の互換のコードと、ツールが見えないだけのもの。
- 残った注意：この直し方は record に限ったため、enum の `this(...)` が残った（上の既知の不具合）。

## （修正済み・0.1.1）構文木に SymbolResolver がなく、record などの解決が失敗する（intent symbol-resolver-fix）

- 症状だったこと：自己計測で未解決の呼び出しが 2,896 件（うち `RESOLVER_ERROR` 2,261 件）、code の行の約 62% が `UNREACHED`。原因は、JavaParser symbol-solver の部品の一部が渡した TypeSolver を使わず構文木の `resolve()` を呼び、構文木に SymbolResolver がないため `IllegalStateException: Symbol resolution not configured` になっていたこと。
- 直し方：0.1.1 で、`callgraph.TypeResolution` が組み立てから `close()` までのあいだだけ、すべての CompilationUnit に同じ根の部品を使う `JavaSymbolSolver` を `Node.SYMBOL_RESOLVER_KEY` の data として付け、`close()` で外す（`TypeResolution.java` の Javadoc と `attach`・`detach`）。`resolved()` で呼び出し先が決まった後の失敗も `RESOLVER_ERROR` にし、診断に原因の例外のクラス名を出す。回帰のテストは `RecordAndLambdaResolutionTest`。

## 技術的な負債と注意

### 本体から呼ばれない互換のコードと補助のメソッド（intent enum-ctor-cleanup で洗い出した。0.1.3 で「消せる」としたもの 16 件を消した）

以下は 0.1.2 の時点の記録。サンプルの UNREACHED のメソッドのうち、本体（`src/main`）から呼ばれないもの。呼び出し元は、0.1.2 の JAR を `--include-tests` で動かした解決済みの呼び出し箇所と `grep` で数えた（候補の型の `new X(...)` に未解決のものはなく、`X::new`・リフレクション・Jackson の databind による組み立て・picocli・Spring の経路もない）。テストの呼び出し元の行の一覧は、intent enum-ctor-cleanup の `inception/reverse-engineering/developer-scan.md` の表にある。

| 候補 | テストの呼び出し元 | 契約か | 判断 |
|---|---|---|---|
| 「u1 の形・u1 との互換」のコンストラクタ 8 つ：`EffectiveSettings`（8 引数）・`MethodUnit`（8）・`AllocationResult`（9）・`ReportModel`（6）・`FileLineProfile`（4）・`Module`（2）・`FeatureReach`（4）・`CallGraph`（3） | 合わせて 38（5・9・2・3・1・7・7・4） | 型は公開の契約の型。コンストラクタは契約に書かれていない（`FileLineProfile`・`CallGraph`・`AllocationResult` は契約の文書の項目がこの古い形と同じ） | テストを正準の形へ書き換えれば消せる |
| `RunStore#writeIntermediate` の 7 引数の default | なし（すべて 8 引数） | **契約 C5 の文書に書かれた形そのもの**（`ArchitectureRulesTest.java:73-74` の注釈も引く） | テストの直しなしで消せる。契約の変更として記録する |
| `Reconciliation#of(FractionalCounts)`（1 引数）・`FeatureTotals#zero`・`DisplayRounding#display`・`CallGraphBuilder#create()`（引数なし）・`ClasspathSpec#empty`・`ScanRequest#of` | 3・2・1・6・12・20 | いいえ | テストの書き換えで消せる（数の多いものはテストの側に同じ補助を置く） |
| `SyntheticMethods#contains`・`ParsedSources#enclosingTypeName`・`AnnotationCatalog#isSourceAnnotation` | なし | いいえ | 呼び出し元がない。そのまま消せる |
| `ParsedSources#empty` | 7 | いいえ | 残す：`ParsedSources` のコンストラクタは package-private で、ほかのパッケージのテストが空のものを作る唯一の方法 |
| `ParserThread#isParserThread`・`ResolutionCache#subtypeComputations`・`targetComputations` | 3・5 | いいえ | 残す：専用のスレッドと資源の使い方を確かめるテストの計器 |
| `PlatformMatcher#packageOf`・`simpleName` | — | — | 本体から使われている（`PlatformMatcher.java:106`・`:109`）。switch の枝で返すラムダの中の呼び出しを、ツールが `RESOLVER_ERROR` の未解決にしているので UNREACHED に見える |
| `IntermediateData$UnparsedFile` のコンストラクタ | — | — | 本体から使われている（`IntermediateDataReader.java:392`）。サンプルでは `NOT_IN_SOURCE` の未解決 |

ツールが見えないだけで負債ではないもの：インスタンスを作らせない private の引数なしのコンストラクタ、`TreeMap` などライブラリが呼ぶ `compareTo`。intent enum-ctor-cleanup の時点でここに入れていた「抽象メソッドの宣言」と「try-with-resources の暗黙の `close()`」は、intent implicit-close-abstract でツールの不具合①②として扱うことになった（上の節）。

0.1.3 の自己計測（`output/20261129T104629Z-c28cc609/`）の UNREACHED の枠は code 216.20 行（メソッドの中 122、外 94.20）、UNREACHED のメソッドは 68。内訳の主なもの：抽象メソッドの宣言 30（code 39）、暗黙の `close()` 3（code 25）、private の引数なしのコンストラクタ 25（各 code 1）、未解決の呼び出しの先（`PlatformMatcher#packageOf`・`simpleName`、`IntermediateData$UnparsedFile#<init>`）、テストの計器（`ResolutionCache#subtypeComputations`・`targetComputations`、`ParserThread#isParserThread`）と `ClasspathSpec#empty`・`ScanRequest#of`・`ParsedSources#empty`、`DefaultAllocationEngine$RatioKey#compareTo`、メソッドのない enum（`report/Format.java`・`suggest/TriggerKind.java`、各 7 行）。

### そのほか

- `@SuppressWarnings` が本体に 5 件（`unchecked` 3、`serial` 2）。intent record-ctor-edges の時点の数で、数え直していない。
- `SymbolSolverCallGraphBuilder.Builder#resolved` の最後の `externalCalls++`（791 行）は、0.1.2 からソースの型のコンストラクタを受けない（772〜774 行で未解決にする）。メソッドは今も、ソースに実装のないもの（enum の `values()`・record の読み出しなど）として数える。
- `this(...)` の扱いは 0.1.3 で「クラスの中だけ部品を使う」（`insideClass`）にまとまった。ローカルの型（辺を作らない）は別の分岐のまま。
- 「ラムダで実装されうる」の判定（`TypeHierarchy#mayBeImplementedAnonymously`）は、0.1.3 の時点で、ソースにラムダかメソッド参照が 1 つでもあれば、抽象メソッドが 1 つのすべてのインタフェースに当たった（不具合②の背景）。
- 範囲の外の取りこぼし（メモだけ。確かめていない）：switch の枝でラムダを返す形（`PlatformMatcher.java:101-117`）のラムダの引数の型が決まらず、中の呼び出しが `RESOLVER_ERROR`・`RECEIVER_UNKNOWN` になる。ラムダの中の `new IntermediateData.UnparsedFile(...)`（修飾した入れ子の型の名前）が `NOT_IN_SOURCE` になる。クラスの中の record の中の enum の定数への呼び出し（`ClassRecordEnum.R.E.A.toString()`）が `RESOLVER_ERROR` になる（`build/enum-probe2/`）。
- （済み）推移的に同梱される guava の版は、intent guava-cve-fix で Version Catalog と constraints により明示した（`dependencies.md`）。
- 依存のロックは runtimeClasspath と bootLoader だけで、compileClasspath・ビルドの道具（Error Prone を含む）・テスト・ビルドスクリプトのクラスパス・buildSrc の版は解決のたびに決まる（commons-lang3 の constraints は「この版以上」を求めるだけ）。
- `gradle/runtime-dependency-allowlist.csv` は `split(",")` で読むため、セルにカンマを書けない（`build.gradle.kts:145`、`Allowlist.kt` の `parse`）。
- 「一覧にあるが使っていない依存」は `checkRuntimeDependencyAllowlist` では警告、`NoticeBuilder`（`checkNotice`）では失敗になり、扱いが揃っていない（結果として `check` は失敗する）。
- 版の「理由」の文は、Dependabot で新しい版を取り込むたびに実際とずれやすい。0.1.5 の Version Catalog（8 行・16 行）は「直った版以上を使う。より新しい版は Dependabot の知らせで取り込む」の形になり、版から切り離された。設計書の側は読み直していない。
- 設計書 18.3 の表は checker-qual の入る理由を「guava」と書くが、この記録の `dependencies.md` は symbol-solver-core としている（どちらも pom で確かめ直していない）。
