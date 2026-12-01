# コードの構成

## ディレクトリの構成

| パス | 分類 | 内容 |
|---|---|---|
| `build.gradle.kts`・`settings.gradle.kts` | Configuration | ビルドの定義（プロジェクト名 `feature-scale-analyzer`、`version = "0.1.5"`（26 行）、ビルドスクリプトのクラスパスの constraints（7〜15 行）、同梱の依存と guava の constraints・Error Prone・テストの依存（38〜68 行）、同梱物の確かめのタスク、コンパイルの設定（`-Werror` と Error Prone、414〜422 行）、Spotless（432〜445 行）） |
| `gradle/libs.versions.toml` | Configuration | Version Catalog（版の置き場。guava 9 行、Error Prone 10・11 行、commons-lang3 17 行と、guava・commons-lang3 の理由のコメント 8 行・16 行。JSpecify と NullAway の項目はない） |
| `gradle.lockfile`・`settings-gradle.lockfile` | Configuration | 依存のロック（runtimeClasspath と bootLoader。`./gradlew :dependencies --write-locks` で作り直し、手で書かない） |
| `gradle/runtime-dependency-allowlist.csv` | Configuration | 同梱を許可した依存の一覧（39 行と見出し） |
| `gradle/licenses/` | Static/Asset | 選んだライセンスの本文（Apache-2.0・EPL-2.0・MIT） |
| `gradle/license-header.txt` | Configuration | Spotless のライセンスヘッダー |
| `gradle/wrapper/` | Configuration | Gradle Wrapper（9.9.2。intent guava-cve-fix で 9.9.0 から上げた） |
| `buildSrc/` | Utility（ビルドの道具） | `cherry.fsa.notice`：許可した一覧の読み込みと NOTICE の組み立ての関数（`Allowlist`・`NoticeBuilder`・`NoticeFiles`・`PomInfo`・`MitCopyright`・`NoticeException`）とテスト（Kotlin、5 ファイル）。`buildSrc/settings.gradle.kts` が本体の Version Catalog を読み、`jar` の後に `check` を続けて動かす（`buildSrc/build.gradle.kts`）。Error Prone は当たらない |
| `src/main/java/cherry/fsa/` | 本体 | 14 パッケージ、150 ファイル、22,519 行（0.1.5）。`package-info.java` は 1 つもない |
| `src/main/resources/` | Configuration | `application.yml`、`logback-spring.xml`、`fsa-version.properties` |
| `src/test/java/cherry/fsa/` | Test | 単体・end-to-end・設計の規則・JAR の中身のテスト（約 15,800 行）。本体と同じパッケージ名 |
| `src/test/resources/fixtures/` | Test（フィクスチャ） | 解析の入力にする小さな Java のプロジェクトと定義ファイル（allocation・callgraph・inputs・measurement・suggest・walking-skeleton） |
| `src/test/resources/cloc/` | Test | cloc 2.12 の期待値と既知の差 |
| `.github/` | Configuration | CI・リリースのワークフロー、Dependabot |
| `NOTICE`・`LICENSE`・`README.md`・`README.en.md` | Static/Asset | 告知（`generateNotice` の結果を写したもの）・ライセンス・説明 |
| `docs/spec/ja/`・`docs/spec/en/` | Static/Asset（文書） | 設計書（各 21 ファイル：`00-README.md` の目次と 1〜20 章。5 章がコマンドライン、13 章が report、18 章が技術の選択、19 章が開発の約束とテスト、20 章がリリース）。0.1.4 の後に古い仕様書 `docs/specification.md`・`.en.md` を置き換えた（コミット `48060f4`）。README から案内する |
| `docs/report-guide.md`・`docs/report-guide.en.md` | Static/Asset（文書） | 出力の読み方（0.1.4 の振る舞い） |
| `samples/self-analysis/` | Static/Asset（サンプル） | 自己計測の設定・定義ファイルと出力 |
| `.editorconfig`・`.gitattributes`・`.gitignore` | Configuration | UTF-8・LF の固定（NOTICE も LF）、除外 |
| `.idea/` | Configuration（IDE） | IntelliJ IDEA の共有の設定（コミットする約束） |

## 本体のパッケージ

部品ごとの責務と依存は `component-inventory.md` に一度だけまとめています。ここではファイルの分類の傾向だけを書きます。行数とファイルの数は intent jspecify-nullaway（0.1.5）で数え直しました。

| パッケージ | ファイル | 行数 | 主な分類 |
|---|---|---|---|
| `app` | 4 | 373 | Configuration（起動・Bean の登録） |
| `cli` | 13 | 2,677 | Controller/Handler（コマンド）、Service（設定の解決） |
| `core` | 25 | 1,916 | Model/Entity（record・enum）、例外、Utility |
| `scan` | 9 | 1,245 | Service、Model |
| `linecount` | 3 | 425 | Service（状態機械） |
| `structure` | 13 | 1,904 | Service、Model |
| `callgraph` | 17 | 4,135 | Service（型の解決）、Model |
| `reach` | 6 | 579 | Service、Model |
| `definition` | 10 | 1,677 | Service（安全な読み込み）、Model |
| `allocation` | 9 | 1,105 | Service、Model |
| `run` | 12 | 2,841 | Repository/DAO（ファイルシステムの実行のディレクトリと中間データ） |
| `report` | 12 | 1,503 | Service（書き出し） |
| `messages` | 6 | 638 | Static（文言） |
| `suggest` | 11 | 1,501 | Service、Utility（ファイル操作） |

（`cli` の 2,677 行は `wc -l` の数え方。前回の記録の 3,290 行は別の数え方で、比べられない。）

## cli のファイル（intent help-text-deps で 0.1.4 の時点に `ReportCommand` を読み直した）

| ファイル | 行数 | 分類 | 役割 |
|---|---|---|---|
| `cli/ReportCommand.java` | 355 | Controller/Handler | `fsa report`。picocli の `@Option` が 10（75〜107 行。`--output-dir` の説明は 91 行）と `mixinStandardHelpOptions`。`call`（142〜196 行）が設定の決定 → 中間データの読み直し → 定義の digest の比べ → `merge` → 新しい実行 → 按分と書き出し。`merge`（243〜281 行）が元の実行の値で埋め、出力先の既定を `--run-dir` の親にする（261〜263 行） |
| `cli/AnalyzeCommand.java` | 521 | Controller/Handler | `fsa analyze`（`--output-dir` の説明は 127 行「既定：./fsa-out」）。`@Spec` と `@Option` のフィールド（103〜170 行）は与えなければ null のまま、`arguments()`（426 行〜）の `putIfPresent`（447 行）が null を捨てる（intent jspecify-nullaway） |
| `cli/SettingsResolver.java` | 454 | Service | 引数 ＞ 設定ファイル ＞ 既定値。既定の出力先 `./fsa-out`（52 行・112〜114 行）と値ごとの出どころ（`ValueSource`）。値がない・誤りのときは null を返す（intent jspecify-nullaway） |
| `cli/SuggestEntrypointsCommand.java`・`ConfigFileReader.java`・`ClasspathExpander.java`・`FsaCommandLine.java`・`SummaryPrinter.java`・`ReportModels.java`・`InputErrorPrinter.java`・`ToolVersion.java`・`FsaCommand.java`・`VerboseLogging.java` | 266・229・237・154・108・163・67・55・40・28 | Controller／Service／Utility | 行数は 0.1.4 の時点（前回の intent implicit-close-abstract で `ConfigFileReader`・`VerboseLogging`・`FsaCommandLine` を読んだ） |

## structure と callgraph のファイル（intent record-ctor-edges で 0.1.1 の時点に読み直したもの。intent enum-ctor-cleanup で `SymbolSolverCallGraphBuilder`・`CallSiteCollector`・`FallbackResolver` を 0.1.2 の時点に読み直した）

| ファイル | 行数 | 分類 | 役割 |
|---|---|---|---|
| `structure/JavaParserStructureAnalyzer.java` | 437 | Service | 唯一の構文解析（`new JavaParser(new ParserConfiguration().setLanguageLevel(JAVA_25))`、97〜98 行。`parser.parse(text)`、311 行）、2 段の走査、型とシグネチャの一意化 |
| `structure/ParsedSources.java` | 154 | Model | 構文木の受け渡し（相対パス → CompilationUnit、宣言 → シグネチャ、FQCN → 型の宣言、`onParserThread`） |
| `structure/ParserThread.java` | 88 | Utility | スタック 64 MB の 1 本のスレッド。同じスレッドからの呼び出しはそのまま動かす（入れ子にしてよい） |
| `structure/TypeNameResolver.java`・`TypeCollector.java`・`MethodCollector.java`・`ImplicitRoles.java`・`NestingDepth.java` | 277・160・210・201・104 | Utility | 自前の名前の解決、型とメソッドの収集（compact constructor は `X#<init>(成分の型)`、種類 `COMPACT_CONSTRUCTOR`。`MethodCollector` 147〜158 行）、暗黙の役割、括弧の入れ子の事前の確かめ |
| `callgraph/SymbolSolverCallGraphBuilder.java` | 1,225（0.1.3）、1,316（0.1.5） | Service | グラフ作りの本体。式ごとに `JavaParserFacade.solve`（`solve`、650〜667 行。record・enum の中の `this(...)` は部品を使わない、0.1.3）→ 宣言をソースのシグネチャ・合成のコンストラクタ・compact constructor へ対応づける（`resolved`、741〜795 行。ソースの型のコンストラクタで結び付けられなければ未解決、それ以外は外部の呼び出しとして数える）→ 上書きできるソースのメソッドは `sourceCallee`（1045〜1066 行）で `TypeHierarchy#dispatchTargets` の実装へ広げる（抽象の宣言への辺は作らず、実装がなくラムダで実装されうる型なら何も記録しない）→ 未解決・失敗なら自前の解決 → 未解決の理由。intent implicit-close-abstract で全体を読み直した（行番号は 0.1.3 の時点） |
| `callgraph/TypeResolution.java` | 283 | Configuration | `CombinedTypeSolver`（ソース → JDK → JAR）と `JavaParserFacade` の組み立て、すべての構文木への `JavaSymbolSolver` の付け外し（0.1.1）、`close()` で `clearInstances` |
| `callgraph/SourceTypeSolver.java` | 231 | Service | 構文木から型を引く TypeSolver。同じ FQCN は呼び出し元のモジュールで選ぶ |
| `callgraph/SafeJarTypeSolver.java`・`JarInspector.java`・`JdkModulePredicate.java` | 109・148・61 | Service | 依存 JAR の包みと事前の確かめ、JDK のシステムのモジュールだけを通す述語 |
| `callgraph/FallbackResolver.java` | 465 | Service | 自前の解決（受け手と引数の型が決まる候補が 1 つのときだけ） |
| `callgraph/TypeHierarchy.java`・`SyntheticMethods.java`・`ResolutionCache.java` | 638（0.1.5 で 655）・147・97 | Service | 型の階層と上書き（`dispatchTargets` 376〜387 行・`runsIn` 431〜461 行は本体のあるメソッドだけを返す。`mayBeImplementedAnonymously` 335〜347 行）、合成のメソッド（既定のコンストラクタ・`<clinit>`）、結果の表 |
| `callgraph/CallSiteCollector.java` | 313 | Service | 呼び出しの式の収集（種類 `Kind`：METHOD_CALL・OBJECT_CREATION・EXPLICIT_CONSTRUCTOR・METHOD_REFERENCE・ENUM_CONSTANT・IMPLICIT_SUPER。`walk` 291〜312 行。try-with-resources の資源は集めない） |
| `reach/BreadthFirstReachabilityAnalyzer.java`・`ImplicitLinker.java`・`ShortestPaths.java` | 220・122・105 | Service | 呼び出し箇所の辺と `<clinit>` の辺だけをたどる幅優先（`Graph#next` 200〜218 行）、暗黙の紐づけ、最短経路 |
| `callgraph/CallGraph.java`・`CallSite.java`・`UnresolvedCall.java`・`ClasspathSpec.java`・`CallGraphBuilder.java`・`CallEdgeContributor.java` | — | Model／契約 | 公開する型 |

上の表の行番号は 0.1.3 の時点のもの。0.1.4 で callgraph は変わっているはず（`docs/report-guide.md` の 0.1.4 の記述。0.1.5 の `SymbolSolverCallGraphBuilder` には `Kind.IMPLICIT_CLOSE` の分岐がある）だが、この記録では読み直していない。

テストは `src/test/java/cherry/fsa/callgraph/`（0.1.3 の時点で 14 ファイル、2,896 行。0.1.3 で `EnumConstructorEdgesTest` が増えた。以下は 0.1.2 の時点の内訳：13 ファイル、2,724 行。`SymbolSolverCallGraphBuilderTest` 727 行、0.1.1 で増えた `RecordAndLambdaResolutionTest` 242 行と失敗する型の解決の部品の偽物 `BrokenTypeSolver`、0.1.2 で増えた `RecordConstructorEdgesTest` 292 行と `UnmappedConstructorTypeSolver`・`CountingTypeSolver`。フィクスチャは `src/test/resources/fixtures/callgraph/records/`・`record-constructors/` など）と `src/test/java/cherry/fsa/structure/`（3 ファイル、1,018 行）。テストの構文木は本番と同じ `StructureAnalyzer.create()` で作る（`callgraph/Sources.java`）。0.1.4 で `app/CloseAbstractEndToEndTest` が増えている（ファイルがあることだけを見た）。

## ビルドの道具のファイル（intent help-text-deps で読み直した）

| ファイル | 分類 | 役割 |
|---|---|---|
| `buildSrc/src/main/kotlin/cherry/fsa/notice/Allowlist.kt` | Utility | 一覧の読み込み（見出し 7 列、`split(",")`、座標の形と重複の確かめ）、選べるライセンス `ALLOWED_LICENSES`（Apache-2.0・EPL-2.0・MIT）、`BOOT_LOADER_MODULE` |
| `buildSrc/src/main/kotlin/cherry/fsa/notice/NoticeBuilder.kt` | Utility | `build`：一覧と解決した依存の食い違いを集めて失敗（`checkConsistency`）、依存を座標の辞書順に並べて項目を作る（名前・ライセンス・本文の場所・入手先・写したファイル。EPL-2.0 と MIT は追加の行） |
| `src/test/java/cherry/fsa/packaging/BootJarContentsTest.java` | Test | 実行可能 JAR の中身。`BOOT-INF/lib` = 一覧（loader とスターターを除く）、guava 33.7.2 以上（`FIRST_PATCHED_GUAVA`、61 行。`isPatchedGuavaJar`、216〜227 行）、`META-INF/NOTICE` = リポジトリの NOTICE、`--version`・`--help` |

## コードの型

- **契約と実装の分離**：各部品は `public interface`（例：`CallGraphBuilder`）と `public record`（結果の型）だけを公開し、実装は package-private の `final class`（例：`SymbolSolverCallGraphBuilder`）。ArchUnit の `componentsExposeOnlyContractTypes` が強制する。
- **不変のデータ**：結果やモデルは `record` で表す（本体の record の宣言は約 99、そのうち compact constructor を持つものが 68。intent jspecify-nullaway で `record ` の文字列を数えると 131 で、入れ子の record を含む）。compact constructor で成分を確かめる書き方を多く使うことが、0.1.1 までの compact constructor の呼び出しが消える不具合の影響を大きくしていた（0.1.2 で修正。`code-quality-assessment.md`）。
- **null の扱い**（intent jspecify-nullaway）：null を許す成分・引数・戻り値は Javadoc に「なければ null」などと書くだけで、注釈はない。null を許さない成分は compact constructor の `Objects.requireNonNull` で確かめる。傾向と箇所は `code-quality-assessment.md` の「null 安全性」。
- **互換のコンストラクタ**：項目を足した record に、前の Unit の形（Javadoc に「u1 の形」「u1 との互換」と書く）のコンストラクタを残す書き方があった（`EffectiveSettings`・`MethodUnit`・`AllocationResult`・`ReportModel`・`FileLineProfile`・`Module`・`FeatureReach`・`CallGraph`）。0.1.3 で消した。
- **Unit の途中の時点の記述**：`core` の enum などの Javadoc に「u1 では常に 0」「u1 が付けるのは〜だけ」のような、作る途中の時点の振る舞いが今の説明として残る（一覧は `code-quality-assessment.md` の「誤記・古い記述」）。「u3 で追加」「C7 への互換のある追加」のような経緯の記述は、今の振る舞いと食い違わない。
- **picocli のオプションの説明**：`@Option(description = "...")` に日本語で「意味（既定：値）」の形で書く。説明の文を確かめるテストはなく（`ReportCommandTest#helpListsEveryOptionOfReport` はオプションの名前だけ）、既定の振る舞いはコードとテスト（`merge` のテスト）が持つので、説明と振る舞いがずれうる。
- **Spring を部品に入れない**：アノテーションと登録は `app.FsaConfiguration` だけ。
- **例外の分類**：`FsaInputException`（終了コード 1）、`FsaSchemaMismatchException`（1）、`FsaInternalException`（3）。続けられる問題は `Diagnostic` として記録する。
- **Javadoc**：日本語で、要件・業務規則の ID（`BR*`・`NFR*`・`FR*`）を引く。
- **ライセンスヘッダー**：すべての `.java`・`.kt`（フィクスチャを含む）の先頭に Apache License 2.0（Copyright 2026 agwlvssainokuni）。新しく置く `package-info.java` も Spotless の対象（`build.gradle.kts:434`）。
- **ビルドの定義のコメント**：`build.gradle.kts`・`libs.versions.toml` の版や constraints には、なぜその版か（脆弱性の ID、BOM との関係）を日本語のコメントと `because` で書く。版を上げるときはこの理由の文も直す。
