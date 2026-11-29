# コードの構成

## ディレクトリの構成

| パス | 分類 | 内容 |
|---|---|---|
| `build.gradle.kts`・`settings.gradle.kts` | Configuration | ビルドの定義（プロジェクト名 `feature-scale-analyzer`、版 0.1.0） |
| `gradle/libs.versions.toml` | Configuration | Version Catalog（版の置き場） |
| `gradle.lockfile`・`settings-gradle.lockfile` | Configuration | 依存のロック（runtimeClasspath と bootLoader） |
| `gradle/runtime-dependency-allowlist.csv` | Configuration | 同梱を許可した依存の一覧 |
| `gradle/licenses/` | Static/Asset | 選んだライセンスの本文（Apache-2.0・EPL-2.0・MIT） |
| `gradle/license-header.txt` | Configuration | Spotless のライセンスヘッダー |
| `gradle/wrapper/` | Configuration | Gradle Wrapper（9.9.2。intent guava-cve-fix で 9.9.0 から上げた） |
| `buildSrc/` | Utility（ビルドの道具） | `cherry.fsa.notice`：NOTICE の組み立ての関数とテスト（Kotlin） |
| `src/main/java/cherry/fsa/` | 本体 | 14 パッケージ、約 150 ファイル、約 22,500 行 |
| `src/main/resources/` | Configuration | `application.yml`、`logback-spring.xml`、`fsa-version.properties` |
| `src/test/java/cherry/fsa/` | Test | 単体・end-to-end・設計の規則・JAR の中身のテスト（約 15,800 行） |
| `src/test/resources/fixtures/` | Test（フィクスチャ） | 解析の入力にする小さな Java のプロジェクトと定義ファイル（allocation・callgraph・inputs・measurement・suggest・walking-skeleton） |
| `src/test/resources/cloc/` | Test | cloc 2.12 の期待値と既知の差 |
| `.github/` | Configuration | CI・リリースのワークフロー、Dependabot |
| `NOTICE`・`LICENSE`・`README.md`・`README.en.md` | Static/Asset | 告知・ライセンス・説明 |
| `.editorconfig`・`.gitattributes`・`.gitignore` | Configuration | UTF-8・LF の固定（NOTICE も LF）、除外 |
| `.idea/` | Configuration（IDE） | IntelliJ IDEA の共有の設定（コミットする約束） |

## 本体のパッケージ

部品ごとの責務と依存は `component-inventory.md` に一度だけまとめています。ここではファイルの分類の傾向だけを書きます。

| パッケージ | 行数 | 主な分類 |
|---|---|---|
| `app` | 373 | Configuration（起動・Bean の登録） |
| `cli` | 2,673 | Controller/Handler（コマンド）、Service（設定の解決） |
| `core` | 1,916 | Model/Entity（record・enum）、例外、Utility |
| `scan` | 1,255 | Service、Model |
| `linecount` | 438 | Service（状態機械） |
| `structure` | 1,950 | Service、Model |
| `callgraph` | 3,928 | Service（型の解決）、Model |
| `reach` | 591 | Service、Model |
| `definition` | 1,677 | Service（安全な読み込み）、Model |
| `allocation` | 1,177 | Service、Model |
| `run` | 2,903 | Repository/DAO（ファイルシステムの実行のディレクトリと中間データ） |
| `report` | 1,535 | Service（書き出し） |
| `messages` | 638 | Static（文言） |
| `suggest` | 1,511 | Service、Utility（ファイル操作） |

## structure と callgraph のファイル（intent record-ctor-edges で 0.1.1 の時点に読み直したもの）

| ファイル | 行数 | 分類 | 役割 |
|---|---|---|---|
| `structure/JavaParserStructureAnalyzer.java` | 437 | Service | 唯一の構文解析（`new JavaParser(new ParserConfiguration().setLanguageLevel(JAVA_25))`、97〜98 行。`parser.parse(text)`、311 行）、2 段の走査、型とシグネチャの一意化 |
| `structure/ParsedSources.java` | 154 | Model | 構文木の受け渡し（相対パス → CompilationUnit、宣言 → シグネチャ、FQCN → 型の宣言、`onParserThread`） |
| `structure/ParserThread.java` | 88 | Utility | スタック 64 MB の 1 本のスレッド。同じスレッドからの呼び出しはそのまま動かす（入れ子にしてよい） |
| `structure/TypeNameResolver.java`・`TypeCollector.java`・`MethodCollector.java`・`ImplicitRoles.java`・`NestingDepth.java` | 277・160・210・201・104 | Utility | 自前の名前の解決、型とメソッドの収集（compact constructor は `X#<init>(成分の型)`、種類 `COMPACT_CONSTRUCTOR`。`MethodCollector` 147〜158 行）、暗黙の役割、括弧の入れ子の事前の確かめ |
| `callgraph/SymbolSolverCallGraphBuilder.java` | 1,109 | Service | グラフ作りの本体。式ごとに `JavaParserFacade.solve` → 宣言をソースのシグネチャへ対応づける（`resolved`、663〜699 行。対応づけられなければ外部の呼び出しとして数える）→ 未解決・失敗なら自前の解決 → 未解決の理由 |
| `callgraph/TypeResolution.java` | 283 | Configuration | `CombinedTypeSolver`（ソース → JDK → JAR）と `JavaParserFacade` の組み立て、すべての構文木への `JavaSymbolSolver` の付け外し（0.1.1）、`close()` で `clearInstances` |
| `callgraph/SourceTypeSolver.java` | 231 | Service | 構文木から型を引く TypeSolver。同じ FQCN は呼び出し元のモジュールで選ぶ |
| `callgraph/SafeJarTypeSolver.java`・`JarInspector.java`・`JdkModulePredicate.java` | 109・148・61 | Service | 依存 JAR の包みと事前の確かめ、JDK のシステムのモジュールだけを通す述語 |
| `callgraph/FallbackResolver.java` | 465 | Service | 自前の解決（受け手と引数の型が決まる候補が 1 つのときだけ） |
| `callgraph/TypeHierarchy.java`・`SyntheticMethods.java`・`ResolutionCache.java` | 638・158・97 | Service | 型の階層と上書き、合成のメソッド（既定のコンストラクタ・`<clinit>`）、結果の表 |
| `callgraph/CallSiteCollector.java` | 313 | Service | 呼び出しの式の収集 |
| `callgraph/CallGraph.java`・`CallSite.java`・`UnresolvedCall.java`・`ClasspathSpec.java`・`CallGraphBuilder.java`・`CallEdgeContributor.java` | — | Model／契約 | 公開する型 |

テストは `src/test/java/cherry/fsa/callgraph/`（11 ファイル、2,288 行。`SymbolSolverCallGraphBuilderTest` 727 行、0.1.1 で増えた `RecordAndLambdaResolutionTest` 242 行と失敗する型の解決の部品の偽物 `BrokenTypeSolver`。フィクスチャは `src/test/resources/fixtures/callgraph/records/`）と `src/test/java/cherry/fsa/structure/`（3 ファイル、1,018 行）。テストの構文木は本番と同じ `StructureAnalyzer.create()` で作る（`callgraph/Sources.java`）。

## コードの型

- **契約と実装の分離**：各部品は `public interface`（例：`CallGraphBuilder`）と `public record`（結果の型）だけを公開し、実装は package-private の `final class`（例：`SymbolSolverCallGraphBuilder`）。ArchUnit の `componentsExposeOnlyContractTypes` が強制する。
- **不変のデータ**：結果やモデルは `record` で表す（本体の record の宣言は約 99、そのうち compact constructor を持つものが 68）。compact constructor で成分を確かめる書き方を多く使うことが、compact constructor の呼び出しが消える不具合の影響を大きくしている（`code-quality-assessment.md`）。
- **Spring を部品に入れない**：アノテーションと登録は `app.FsaConfiguration` だけ。
- **例外の分類**：`FsaInputException`（終了コード 1）、`FsaSchemaMismatchException`（1）、`FsaInternalException`（3）。続けられる問題は `Diagnostic` として記録する。
- **Javadoc**：日本語で、要件・業務規則の ID（`BR*`・`NFR*`・`FR*`）を引く。
- **ライセンスヘッダー**：すべての `.java`・`.kt`（フィクスチャを含む）の先頭に Apache License 2.0（Copyright 2026 agwlvssainokuni）。
