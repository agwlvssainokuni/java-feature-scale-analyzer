# Code Summary — JSpecify と NullAway の組み込み（refactor、v0.1.6）

計画：`code-generation-plan.md`（Step 1〜14）。テストの進め方：`unit-test-instructions.md`（custom。按分の規則と総量の整合の変更はないので実装の後にその層のテスト。Step 2 の経路を覆うテストは変更の前に足した）。

## 作ったファイル・変えたファイル

| 区分 | ファイル |
|---|---|
| ビルド | `gradle/libs.versions.toml`（`nullaway = "0.14.4"`・`jspecify = "1.0.1"` と `[libraries]` の 2 行）、`build.gradle.kts`（`errorprone(libs.nullaway)`・`compileOnly(libs.jspecify)`、NullAway の設定の定数、`compileJava` に ERROR、`compileTestJava` で外す、検証のタスク `nullAwayCanary` と `check` への組み込み、Spotless の対象、`version = "0.1.6"`）、`.idea/compiler.xml`（IDE が写した NullAway の設定） |
| 新しいファイル（main） | `src/main/java/cherry/fsa/{allocation,app,callgraph,cli,core,definition,linecount,messages,reach,report,run,scan,structure,suggest}/package-info.java`（14 件。`@NullMarked`） |
| 新しいファイル（カナリア） | `src/nullawayCanary/java/cherry/fsa/canary/package-info.java`・`NullReturningSample.java`（どのソースセットにも入れない） |
| 変えたファイル（main） | 67 件（`@Nullable` の付与、`Objects.requireNonNull` による前提の明示、その import とコメント）。v0.1.5 からの差は 81 ファイル・追加 701 行・削除 216 行（削除は整形で宣言が複数行に分かれた分） |
| テスト | `src/test/java/cherry/fsa/cli/SuggestEntrypointsCommandTest.java`・`src/test/java/cherry/fsa/app/InputsEndToEndTest.java`（Step 2 で 1 件ずつ足した）、`src/test/java/cherry/fsa/ArchitectureRulesTest.java`（`coreAndAllocationArePureJava` に `org.jspecify.annotations..` を足した 1 か所） |
| 設計書 | `docs/spec/{ja,en}/18-tech-stack.md`、`docs/spec/{ja,en}/19-development.md` |
| 版と案内 | `README.md`・`README.en.md`（インストールの例）、`docs/report-guide.md`・`docs/report-guide.en.md`（版、サンプルの実行 ID・値・行番号） |
| 自己計測のサンプル | `samples/self-analysis/fsa.yaml`（除外に `src/nullawayCanary/**`）、`samples/self-analysis/README.md`、`samples/self-analysis/output/20261201T234007Z-97bb3370/`（前の `20261130T130149Z-f318c259/` は削除） |

## 主な判断

- **NullAway の対象の決め方**：`OnlyNullMarked=true` と `JSpecifyMode=true`。Step 3 で有効にした時点では違反 0 件で、Step 5〜8 でパッケージごとに `@NullMarked` を足して直した。`-Werror` のまま、どのコミットでも `check` が通る。
- **NullAway 0.14.4** は Error Prone 2.53.0・JDK 25 で追加の javac の引数なしに動いた。`testCompileOnly(libs.jspecify)` は要らなかった（テストのコンパイルで警告なし）。
- **picocli のオプションのフィールド**（指定がないと null のまま）と `@Spec` は `@Nullable` にし、`@Spec` と必須の `--run-dir` は使う所で `Objects.requireNonNull`。初期化子は置いていない。`ExcludedFieldAnnotations` などの除外の指定と `@SuppressWarnings("NullAway")` は使っていない（0 件）。
- **`SettingsResolver#config`**（設定ファイルがないと null）は `ConfigFileReader.@Nullable Config` にし、設定ファイルの値があるときだけ呼ばれる 3 か所で前提を `requireNonNull` で明示。
- **`Messages.text` の埋める値**：`DefaultMessages.format` は null を文字列の `null` として埋める作りなので、要素に `@Nullable` を付けた（`Messages`・`DefaultMessages`・`JapaneseMessages`）。`FsaCommandLine` の `ex.getMessage()` を今までどおり渡せる。
- **`FsaInternalException(String, Throwable)` の原因**は `@Nullable` にした（`ExecutionException#getCause()` を渡す `ParserThread` のため。`RuntimeException` の原因として null を許す今の意味のまま）。
- **`CsvFormulaGuard#guard`** は Javadoc どおり null を null のまま返すので、引数と戻り値を `@Nullable` にし、null でない値を渡す唯一の呼び出し元で `requireNonNull`。
- **カナリア**：`compileJava` の Error Prone の設定（`checks` の NullAway の重さと `checkOptions` の `NullAway:` の値）をそのまま読み、`-XepDisableAllChecks -Xep:NullAway:<重さ> -XepOpt:...` で toolchain の javac を起動する。`compileJava` から NullAway を外すと「設定がない」で、WARN に下げると「誤りにならずにコンパイルされた」で失敗する。javac のパスは `javaToolchains.compilerFor(java.toolchain)` の `executablePath`、クラスパスは `FileCollection.asPath`。出力は `build/nullaway-canary/`。
- 振る舞いを変える直し（null になりうる所で処理を止める確かめ）は無かった。止める条件には当たらなかった。

## パッケージごとの直した件数

初めのコンパイルで NullAway が報告した違反（ファイルと行で数えたもの。javac の数え方では Step 5：36、Step 6：89、Step 7：49、Step 8：44）。直した後に注釈が広がって出た分は「追加」。

| 手順 | パッケージ | 違反 | 追加 |
|---|---|---:|---:|
| 5 | core | 10 | — |
| 5 | allocation | 24 | — |
| 5 | linecount | 1 | — |
| 5 | messages | 0 | 1（Step 8：`JapaneseMessages#text` の可変長引数の注釈を親とそろえた） |
| 6 | definition | 39 | 1 |
| 6 | run | 26 | 7 |
| 6 | scan | 8 | — |
| 6 | structure | 10 | 1 |
| 7 | callgraph | 39 | 2 |
| 7 | reach | 4 | — |
| 8 | cli | 30 | — |
| 8 | report | 4 | 1（`CsvReportWriter`） |
| 8 | suggest | 5 | 1 |
| 8 | app | 1 | — |

付けた `@Nullable` は 191 か所（追加した行に出る数）。

## `requireNonNull` を足した所（HEAD の行番号、`src/main/java/cherry/fsa/` から）

null の確かめの分岐（`if (x == null)` など）は足していない。すべて「今のコードで null にならないことが分かっている所」で、理由のコメントを付けた。

| ファイル | 行 | 前提 |
|---|---|---|
| `allocation/DefaultAllocationEngine.java` | 156・158・178・304・431・436 | `index()` で全機能・全枠の入れ物を作る／`weights()` が全機能に重みを入れる／機能への明細は内訳の種類と機能 ID を持つ |
| `allocation/PlatformMatcher.java` | 75・91 | ファイル単位の規則は filePredicate、ほかは methodPredicate だけを持つ |
| `app/FsaConfiguration.java` | 115 | 動いている文脈はクラスローダーを持つ |
| `callgraph/FallbackResolver.java` | 167 | 受け手の型が決まらない結果は理由を持つ |
| `callgraph/SymbolSolverCallGraphBuilder.java` | 912・1296・1298・1301・1305 | start が null なら external がある／キーの一覧から引く `unresolved.get` |
| `cli/AnalyzeCommand.java` | 232・253・393 | `@Spec` は call の前に入る／analyze では対象ルートと定義がなければ入力の誤り |
| `cli/FsaCommand.java` | 41 | `@Spec` |
| `cli/ReportCommand.java` | 150・329 | `@Spec`／`--run-dir` は picocli の必須 |
| `cli/SettingsResolver.java` | 191・240・424 | 設定ファイルの値があるときだけ呼ぶので config がある |
| `cli/SuggestEntrypointsCommand.java` | 139・156 | `@Spec`／対象ルートがなければ入力の誤り |
| `definition/EntrypointDefinitionReader.java` | 202・203 | 誤りの結果は理由と直し方を持つ |
| `reach/BreadthFirstReachabilityAnalyzer.java` | 116 | paths に足すときに kinds も入れる |
| `reach/ImplicitLinker.java` | 111・119 | best と predecessor は同時に入る |
| `report/CsvReportWriter.java` | 134 | null でない値を守った結果は null でない |
| `report/JsonOutput.java` | 167 | 機能でない行き先は枠を持つ |
| `report/MarkdownReportWriter.java` | 215・230 | 按分の結果は 4 つの枠をすべて持つ |
| `report/ReportRows.java` | 162 | 機能でない行き先は枠を持つ |
| `run/IntermediateDataReader.java` | 173・206 | `RecordException` は理由を持つ |
| `run/IntermediateRecordReader.java` | 206・258 | `RecordException` は理由を持つ |
| `run/IntermediateRecords.java` | 505 | 引数を省いた指定は直前で誤りにした |
| `scan/ModuleResolver.java` | 120・151・172・228 | ルートのモジュールはコンストラクタで入れる／絶対パスのファイルは親を持つ |
| `structure/JavaParserStructureAnalyzer.java` | 116 | 構文木を作れなければ parse() が理由を入れる |
| `suggest/DefaultEntrypointSuggester.java` | 65・66 | 機能 ID と説明は全候補について作る |
| `suggest/MappingDescriber.java` | 301 | 読めた属性は値を持つ |

合わせて 49 か所。どれも、コードの作り（コンストラクタで入れる値、直前の確かめ、picocli の注入と必須のオプション、SettingsResolver の必須の確かめ）で null にならないことが決まっている所。多くは元のコードでもその値を確かめずに使っていた（null なら同じ `NullPointerException`）。元のコードでは null をそのまま渡していたのは `app/FsaConfiguration.java:115`（`getClassLoader()`。文脈は既定のクラスローダーを返すので null にならない）と、`run/IntermediateDataReader.java:173・206`・`run/IntermediateRecordReader.java:206・258`（`RecordException#getMessage()`。コンストラクタで必ず理由を渡す）の 5 か所で、どれも作りの上で null は来ない。

## Step 2 の経路のテスト（FR2.3・FR2.5・NFR1）

変更の前に足したもの（今のコードで通ることを確かめてからコミット `8b6d2cc`）：

- `cli.SuggestEntrypointsCommandTest#omittedOutputWritesTheTemplateToEntrypointsYamlInTheWorkingDirectory`：`--output` を省くと既定の `./entrypoints.yaml` に書く（picocli のフィールドが null のままの経路。作業ディレクトリに同じ名前のファイルがあれば動かさず、終わりに消す）。
- `app.InputsEndToEndTest#projectWithoutJavaFilesIsMeasuredAsZeroAndReconciles`：Java のファイルがないプロジェクト（空の入力）を analyze すると 0 件のまま整合 OK、起点が見つからない警告。

既にあったもの（テストのコードを変えずに、Step 8 の後に `cherry.fsa.cli.*`・`cherry.fsa.app.*` の 114 件がすべて通った）：

| 経路 | テスト |
|---|---|
| オプションを省いた起動（既定値） | `SettingsResolverTest#defaultsWhenNothingIsGiven`、`AnalyzeCommandTest#normalRunExitsZeroWithThreeProgressLinesAndSummary`（必須のものだけを渡す）、`ReportCommandTest#mergeKeepsTheScopeOfTheSourceRunAndDefaultsTheOutputToItsParent`・`#helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir`・`#ngExitsTwoAfterWritingEverythingAndShowsTheDifference`（`--run-dir` だけ）、`AnalyzeEndToEndTest#reconcilesAndExitsZeroWithExpectedReport` |
| 組み合わせ（引数と設定ファイルの優先） | `SettingsResolverTest#argumentWinsOverConfigAndSourceIsRecorded`・`#pathsInConfigAreRelativeToTheConfigFileAndArgumentsToTheWorkingDirectory`・`#listsFromArgumentsReplaceTheConfigListsEntirely`、`AnalyzeCommandTest#settingsFromConfigAndArgumentsReachTheRunWithTheirSources`、`InputsEndToEndTest#argumentsWinOverTheConfigFile`、`ReportCommandTest#platformRulesGivenToReportAreUsedAndRecorded` |
| エラー終了（終了コードとメッセージ） | `AnalyzeCommandTest#inputErrorExitsOneWithExplanationAndCreatesNoRun`・`#unknownOptionOrSpringPropertyExitsOne`・`#missingRequiredOptionOrSubcommandExitsOne`・`#componentFailureExitsThreeAndShowsStackTraceOnlyWhenVerbose`・`#settingsErrorStopsBeforeReadingDefinitions`・`#errorsOfBothDefinitionFilesAreShownTogetherUpToTwenty`・`#moduleErrorAlsoCreatesNoRun`・`#reconciliationNgExitsTwoAfterWritingOutput`、`ReportCommandTest#differentEntrypointDefinitionAsksToRerunAnalyze`・`#brokenMethodLinesInIntermediateDataExitOneInsteadOfReconciliationNg`・`#missingRunDirectoryOrRunJsonIsAnInputError`・`#unknownOrMissingSubcommandListsTheSubcommandsAndExitsOne`、`SuggestEntrypointsCommandTest#existingOutputIsAnInputErrorBeforeAnyAnalysis`・`#missingOutputDirectoryAndMissingProjectRootAreInputErrors`・`#invalidLanguageIsRejectedBySettingsResolver`、`SettingsResolverTest#unknownKeysAndWrongTypesInConfigAreCollectedWithLines`・`#wrongValuesFromArgumentsAndConfigAreCollectedTogether`・`#missingRequiredValuesShowBothArgumentAndConfigForms`・`#brokenOrMissingConfigFileIsReportedInTheSettingsStage`、`InputErrorPrinterTest`（3 件）、`ClasspathExpanderTest#missingPathOrNonJarFileIsInputError`・`#moreJarsThanTheLimitIsInputError`・`#totalSizeOverTheLimitIsInputError`、`AnalyzeEndToEndTest#missingRequiredArgumentExitsOneAndCreatesNothing`・`#yamlWithTagsExitsOne`、`InputsEndToEndTest#missingFeatureIdExitsOneWithFileLineItemAndFixAndCreatesNothing`・`#errorsOfBothDefinitionFilesAreShownTogetherAndNothingIsCreated`・`#pomWithExternalEntityExitsOneWithoutReadingItAndCreatesNothing`、`AllocationEndToEndTest#reportWithAnotherEntrypointDefinitionExitsOne`・`#reconciliationNgWritesEverythingAndExitsTwo`・`#unknownSubcommandExitsOne`、`SuggestEndToEndTest#existingOutputExitsOneAndIsNotOverwritten` |
| 空の入力 | `SuggestEntrypointsCommandTest#noCandidatesPrintNoCandidatesAndWriteTheEmptyTemplate`、`SuggestEndToEndTest#noCandidatesPrintNoCandidatesAndWriteAnEmptyTemplateWithExitZero`、`ClasspathExpanderTest#emptyDirectoryIsAWarning`、`AnalyzeEndToEndTest#unreadableFileIsUnparsedAndTheRunContinues`、`SuggestEntrypointsCommandTest#unparsedFilesAreCountedAndTheRunContinues` |

テストのコードは、Step 2 のコミットの後は `ArchitectureRulesTest` の 1 か所（Step 4）だけを変えた。

## 手元での確かめ（Step 4・Step 9）

- **Step 4（ArchUnit）**：`core/DisplayText.java` に一時的に `org.springframework.core.env.Environment` を引数にするメソッドを足すと、`coreAndAllocationArePureJava` と `onlyCliAndAppDependOnSpring` が失敗した。元に戻して通ることを確かめた（作業ツリーに残していない）。`core`・`allocation` に `@NullMarked`・`@Nullable` を付けた後も規則は通る（Step 5 の `check`）。
- **Step 9（カナリア）**：`./gradlew nullAwayCanary` は通り、`build/nullaway-canary/javac-output.txt` に `NullReturningSample.java:29: エラー: [NullAway] returning @Nullable expression from method with @NonNull return type` が出る。一時的に `compileJava` の NullAway を `CheckSeverity.WARN` に下げると `check` は `nullAwayCanary` で失敗（「誤りにならずにコンパイルされました（終了コード 0）」）。`check(...)` の行を外すと `check` は `nullAwayCanary` で失敗（「compileJava の Error Prone の設定に NullAway がありません」）。どちらも元に戻してから `check` が通ることを確かめた。

## Step 12：固定した入力での 0.1.5 と 0.1.6 の比べ（NFR1）

- **方法**：`git archive v0.1.5` を `build/compare-v015/src/` に取り出してその中で `./gradlew bootJar`（0.1.5 の JAR）。その JAR の `BOOT-INF/lib`（36 件）を `build/compare-v015/src/build/self-analysis-cp/` に取り出し、両方の実行のクラスパスにした。取り出したソースの `samples/self-analysis/fsa.yaml` で、0.1.5 の JAR は `--output-dir build/compare-v015/out-0.1.5`、0.1.6 の JAR（`build/libs/feature-scale-analyzer-0.1.6.jar`）は `out-0.1.6` へ `analyze` し、続けてそれぞれ `report --run-dir <analyze の実行>` を実行した。
- **比べ方**：analyze どうし・report どうしで、ファイルの一覧（19 件）が同じことを確かめ、各ファイルを、実行 ID（`YYYYMMDDTHHMMSSZ-xxxxxxxx`）・開始時刻・ツールの版（`0.1.5`／`0.1.6`）・出力先のディレクトリ名（`out-0.1.5`／`out-0.1.6`）だけを置き換えて `diff` した。置き換える前の差も見て、違う行が `runId`・`sourceRunId`・`toolVersion`・`startedAt`・`outputDir` と、`report.md` の実行 ID・元の実行 ID・ツールの版・開始時刻・`outputDir` の行だけであることを確かめた（`shares.jsonl`・`callsites.jsonl` は `runId` を除くと差 0 行）。
- **結果**：analyze・report とも、置き換えた後で違うファイルは 0 件。両方とも ファイル 150・メソッド 921・呼び出し箇所 2,597・未解決 91・整合 OK。
- **`--help` と誤り**：`--help`、`analyze --help`、`report --help`、`suggest-entrypoints --help`、`--version`、`analyze --no-such-option`、存在しない定義ファイル（`analyze --entrypoints no-such-definition.yaml`）、存在しない `--run-dir`、存在しない出力先のディレクトリ（`suggest-entrypoints --output out-err/x.yaml`）、必須の `--entrypoints` がない `analyze` の 10 通りで、標準出力・標準エラーと終了コードが（版の文字を除いて）一致した（help・version は 0、誤りは 1）。出力先は作られなかった。

## Step 13：0.1.5 のサンプルとの差（リリースノート用）

0.1.6 のサンプル（実行 ID `20261201T234007Z-97bb3370`）は、0.1.5 のサンプル（`20261130T130149Z-f318c259`）と比べ、メソッド 921・到達（機能とメソッドの組）1,402・呼び出し箇所の組 2,597・未解決の呼び出し 91 件（理由・式・呼び出し元が同じで、行の位置だけがずれる）が同じ。違うのは今回足したファイルと行だけ。

| 項目 | 0.1.5 | 0.1.6 | 差 |
|---|---:|---:|---:|
| ファイル | 150 | 164 | +14 |
| 全体総量（code・comment・blank） | 14,773・6,087・1,659 | 14,960・6,353・1,691 | +187・+266・+32 |
| ANALYZE（code） | 6,518.14 | 6,568.69 | +50.55 |
| REPORT（code） | 3,410.27 | 3,451.45 | +41.18 |
| SUGGEST_ENTRYPOINTS（code） | 2,564.81 | 2,578.00 | +13.19 |
| 基盤・共通枠（code） | 2,175.91 | 2,223.73 | +47.82 |
| 未到達（code） | 103.87（0.7%） | 138.13（0.9%） | +34.26 |

- 増えた 14 ファイルは `package-info.java`（1 件 code 3・comment 16・blank 2。合わせて 42・224・28）。メソッドがないので、ファイル単位の基盤の規則に当たる `core`・`messages`・`app` の 3 件（code 9）は基盤・共通枠、ほかの 11 件（code 33）は未到達。
- 既にある 67 ファイルの増分（code 145・comment 42・blank 4）は、`@Nullable`（整形で宣言が複数行に分かれた分を含む）、import（`org.jspecify.annotations.Nullable` 59 件・`java.util.Objects` 16 件）、`requireNonNull` の行と理由のコメント。今までと同じ按分の規則で機能・枠へ入る。
- 未到達の +34.26 は、package-info の 33 行と、メソッドの外の行の比率の変化の 1.26 行。
- 利用者にとっての振る舞いの違いはない（Step 12）。

## テストの件数とカバレッジ

| | 変更の前（Step 1） | 変更の後（Step 14） |
|---|---:|---:|
| `test` のテスト | 631（失敗 0・飛ばし 0） | 633（失敗 0・飛ばし 0。Step 2 で足した 2 件） |
| `bootJarTest` のテスト | 10 | 10 |
| 行カバレッジ（JaCoCo） | 7,668 / 8,257 = 92.87% | 7,686 / 8,278 = 92.85% |
| `nullAwayCanary` | — | 通る |

## NFR5（`./gradlew clean check --no-build-cache`、同じ Mac、温め 1 回の後に 3 回）

| | 1 回目 | 2 回目 | 3 回目 | 中央値 |
|---|---:|---:|---:|---:|
| 変更の前（Step 1） | 33.37 秒 | 33.99 秒 | 32.44 秒 | 33.37 秒 |
| 変更の後（Step 14） | 39.64 秒 | 40.30 秒 | 38.27 秒 | 39.64 秒 |

比は 1.19 倍（上限 1.5 倍の内）。

## 実行していないテストとその理由

- Windows と Linux での `./gradlew check`（`nullAwayCanary` を含む）：手元は macOS だけのため。push の後の GitHub Actions の CI で確かめる（Deployment の段階）。
- 自己計測のサンプルの手順（`samples/self-analysis/README.md`）は macOS で実行した。Linux・Windows の手順は今までどおり手元で確かめていない。

## 計画からの違い

1. **カナリアの Error Prone のクラスパス**：計画は「`errorprone` の構成のクラスパスから」としていたが、`errorprone` は宣言だけの構成（`canBeResolved=false`）で解決できないため、それを受け継ぐ main の `annotationProcessor`（`compileJava` の `-processorpath` と同じもの）を使った。
2. **カナリアが使う NullAway の設定**：定数を直接使うのでなく、`compileJava` に設定された Error Prone の `checks`（NullAway の重さ）と `checkOptions`（`NullAway:` の値）を読んで渡す形にした。定数は `compileJava` の設定に使っているので値は同じで、`compileJava` から外す・WARN に下げるの両方を検出できる。
3. **サンプルの設定 `samples/self-analysis/fsa.yaml`**：計測の対象にカナリア（`src/nullawayCanary/**`）が入り、サンプルの説明（`src/main/java` のソースを計測）と合わなくなるため、除外に足した（足す前の計測ではファイル 166・メソッド 923 だった）。
4. **型の注釈を足した、計画で名指ししていない所**：`Messages.text` の可変長引数の要素、`FsaInternalException` の原因の引数、`CsvFormulaGuard#guard`（上の「主な判断」）。どれも今の null の扱いを型に書いたもので、振る舞いは変えていない。
5. **設計書 18 章**：JSpecify は配布物に入るライブラリなので、「ビルドの時だけ使う道具」の表には入れず、表の下の箇条書きに書いた。19 章には IDE の `compiler.xml` の追加オプションの変化も書き足した。
6. **古い実行 ID**：`20261130T130149Z-f318c259` は、`samples/self-analysis/README.md` の「null の注釈を付ける前（0.1.5）と後（0.1.6）」の比べの相手として 2 か所に残した（前の版のサンプルの実行 ID を比べの相手として書く今までの書き方に合わせた。リンクと「今のサンプル」としての参照は残っていない）。
7. **Step 4 のコミット**：最初のコミットで Spotless の整形の違反が残っていたため、整形して同じコミットに含め直した（push 前。どのコミットでも `check` が通る状態にするため）。
8. **`traceability.json`**：指示どおり書いていない（AI-DLC の道具で作る）。
