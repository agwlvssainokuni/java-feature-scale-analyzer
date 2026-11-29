# Build and Test Summary — Feature Scale Analyzer（fsa）0.1.0

対象：u1-walking-skeleton・u2-size-measurement・u3-call-graph・u4-inputs・u5-allocation-output・u6-entrypoint-suggester・u7-packaging（コミット `654ca25`）。スコープ `mvp`、テスト戦略 `Standard`、Construction Autonomy Mode `autonomous`。

## 1. 全体の状態

| 項目 | 結果 |
|---|---|
| ビルド（`./gradlew clean check`） | **成功**（終了コード 0、32 秒） |
| テスト | 579 件（`test`）＋ 8 件（`bootJarTest`）＋ 37 件（`buildSrc`）、**失敗 0・飛ばし 0**（macOS） |
| 行カバレッジ（JaCoCo、プロジェクト全体） | **93.02%**（下限 80%） |
| 各 Unit のテストのコマンド（重複を除いた 17 個） | すべて終了コード 0 |
| 性能（公開 OSS、142,971 行、`-Xmx4g`） | analyze **12.30 秒**（目標 10 分）、ヒープの最大 997 MB |
| cloc との一致（公開 OSS） | 1,044 / 1,044 ファイルが一致 |
| 通信を禁じた sandbox での実行 | analyze・report・suggest-entrypoints がすべて終了コード 0 |
| 実行可能 JAR | `--version`・`--help`・analyze・report・suggest-entrypoints が期待どおり |
| Target Verification Matrix | **112 行：Met 111・Not Met 0・Unverified 0・N/A 1** |
| 段階の失敗の条件（コマンドの失敗、Not Met、Unverified） | **当たらない（成功）** |
| 段階をまたぐ追跡（Step 10） | **PASS**（52 個の ID がすべてカバー）。1回目は `NFR5` が未カバー（u1 の traceability.json の NFR5.5 の target が u4 で消えたファイルを指す記録の食い違い）で、target を `SafeDocuments.java` に直して再実行した（`cross-unit-traceability.md`） |

前提：JDK 25（Temurin 25.0.5+8 で確かめた）、同梱の Gradle Wrapper 9.9.0、依存は Gradle のキャッシュ。詳しくは `build-instructions.md`。

## 2. 作ったテストの手順の一覧

| ファイル | 種類 | 作った理由 |
|---|---|---|
| `build-instructions.md` | ビルド | 常に作る |
| `integration-test-instructions.md` | 結合・end-to-end | テスト戦略 Standard |
| `performance-test-instructions.md` | 性能・メモリ | NFR1 の性能の目標があり、performance-validation（4.6）が SKIP のため、この段階で測る |
| `security-test-instructions.md` | セキュリティ（静的な規則・悪意のある入力・通信しないこと・ライセンス・リリースのワークフロー） | NFR5・NFR6・NFR9・NFR10 のセキュリティの目標があり、後の段階に持ち主がいない |
| `test-results.md` | 実行の結果 | 常に作る |
| `cross-unit-traceability.md` | 段階をまたぐ追跡 | 常に作る |

テストの種類：単体（部品ごと、Spring なし）・ArchUnit（部品の境界とセキュリティの規則）・結合と end-to-end（Spring を起動し CLI から出力まで）・cloc との比較・小さな性能のテスト・JAR の中身のテスト・buildSrc の NOTICE の規則のテスト。手で動かした確かめ：公開 OSS での性能・メモリ・再現性・cloc、sandbox、実行可能 JAR、release.yml の守りのステップ。

## 3. カバレッジの見込みと実際

- 下限はプロジェクト全体に1つ（team.md の Testing Posture・mvp の下限・Testing Contract の `Meet an 80% line-coverage floor.`）：行カバレッジ 80%。`./gradlew check` の `jacocoTestCoverageVerification` が確かめる。実際は 93.02%。
- Unit ごとの下限はない（Testing Contract にも team.md にもない）。参考のパッケージごとの値（`test-results.md` の 2.1）：u2 の linecount 96.1%・structure 94.4%、u3 の callgraph 85.1%・reach 98.5%、u4 の scan 93.3%・definition 98.0%・core 96.0%、u5 の allocation 95.4%・run 93.0%・report 94.5%・messages 99.3%、u6 の suggest 95.3%、cli 94.1%、app 86.2%。u7 の buildSrc（Kotlin）は JaCoCo の外で、37 件のテストで確かめる。

## 4. 目標の一覧（Step 1）の作り方

次の資料から、測れる品質の目標をすべて集めた。同じ番号が Unit ごとに別の意味で使われているため、目標の ID は `<Unit>/<ID>` にした（例 `u1/NFR5.1` と `u4/NFR5.1` は別の目標）。

- `inception/requirements-analysis/requirements.md` の NFR1〜NFR10 → `REQ/NFR<n>`
- 7 つの Unit の `nfr-requirements/*.md` の表（u1：26 行、u2：11 行、u3：11 行、u4：13 行、u5：11 行、u6：14 行、u7：11 行）。u6 の `NFR2 cloc との一致` は資料が「当てはまらない（行の数を出力しない）」としているため目標にしない
- 7 つの Unit の `nfr-design/*.md`（測り方の決め：u3 の security-design 5、u5 の security-design 6、u2 の security-design 3 の「公開 OSS での一致の実測は Build and Test」）と `infrastructure-design/cicd-pipeline.md`（u3・u5 の「ご本人の PC で1回測る」）
- 7 つの `code-generation-plan.md` の `## Testing Contract`（7 つとも同じ `contract_sha256:31f11c5f…`）→ `TC/…`
- team.md の Code Style・Testing Posture（Spotless・Error Prone・JaCoCo・3 OS の CI）→ `TEAM/…`（ほかの行と重なるものは、その行にまとめた）、project.md の Forbidden・Mandated（通信しない・ライセンス）→ `REQ/NFR5`・`REQ/NFR6` にまとめた

CI の「マージの前に CI で動かす」は、CI Pipeline（3.7）がこの計画の後にあり（`[ ]`）、その段階が持つ目標のため N/A にした（Step 1 の定め）。性能の目標は、持ち主になりうる performance-validation（4.6）が SKIP のため、すべてここで測った。

## Target Verification Matrix

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
|---|---|---|---|---|---|---|
| REQ/NFR1 | requirements.md NFR1 | 約10万行の公開 Spring Boot マルチモジュール OSS の analyze が開発者の PC で 10 分以内 | 142,971 行（code 103,064）・1,044 ファイルの mall＋apollo で 12.30 秒（2回目 12.05 秒）、Apple M2・16 GB・`-Xmx4g` | `test-results.md` 4、`build/perf/results/analyze1.time`・`analyze1.stdout` | build-and-test | Met |
| REQ/NFR2 | requirements.md NFR2 | フィクスチャと公開 OSS の両方で、ファイルごとの code / comment / blank が cloc と一致 | フィクスチャ：`ClocComparisonTest` 5 件成功（cloc 2.12 の実物を含む）。公開 OSS：1,044 / 1,044（テスト込み 1,301 / 1,301）が一致、一覧にない違い 0 | U04、`build/perf/results/cloc-main/cloc-compare.txt`・`cloc-tests/cloc-compare.txt` | build-and-test | Met |
| REQ/NFR3 | requirements.md NFR3 | 同じ入力なら runId と日時を除いて同じ出力、決まった並び順 | 公開 OSS で2回の analyze の 19 ファイルが runId・startedAt の行を除いてバイト列で一致。`AllocationEndToEndTest`・`CallGraphEndToEndTest`・`SuggestEndToEndTest` の再現性のテストが成功 | `test-results.md` 6、`build/perf/results/out1/` | build-and-test | Met |
| REQ/NFR4 | requirements.md NFR4 | macOS・Windows・Linux で同じ結果。パスは `/`、LF・CRLF・BOM を正しく数える | 3 OS の CI で同じ 579 件が成功（飛ばしは理由つきの OS 依存のものだけ）。`StateMachineLineClassifierTest` の改行・BOM のテストが成功 | `gh run view 46225211687`、`build/bt-evidence/ci-reports/` | build-and-test | Met |
| REQ/NFR5 | requirements.md NFR5、project.md Forbidden | 実行時にネットワークへ接続しない、外部へ送らない | ArchUnit の `noNetworkApis` が成功。通信を禁じた sandbox で analyze・report・suggest-entrypoints が終了コード 0 | `test-results.md` 7、`build/perf/results/sandbox/` | build-and-test | Met |
| REQ/NFR6 | requirements.md NFR6、project.md Mandated | Apache-2.0 で配布し、同梱するライブラリは Apache-2.0 と互換のものだけ | 選んだライセンスは Apache-2.0 33・EPL-2.0 3・MIT 3。`checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest` が成功、JAR に LICENSE と NOTICE | `test-results.md` 2・7 | build-and-test | Met |
| REQ/NFR7 | requirements.md NFR7 | 行カバレッジ 80% 以上、3 OS の check が通る、按分と総量の整合のテストを先に書く | 93.02%、3 OS の CI 成功、テストのコミット `f469f91`・`dcd0463` が実装の `21a015f`・`ac41626` より前 | `test-results.md` 2.1・8、`git log` | build-and-test | Met |
| REQ/NFR8 | requirements.md NFR8 | 計測・到達解析・按分と集計・出力・CLI を疎結合な部品に分ける | ArchUnit の部品の規則 13 件が成功 | `ArchitectureRulesTest` | build-and-test | Met |
| REQ/NFR9 | requirements.md NFR9 | 1つのファイルが解析できない・文字コードが不正でも続け、記録する | u2/NFR9.1〜9.5・u3/NFR9.6〜9.8 のテストが成功。公開 OSS の 1,044 ファイルで内部エラーなし | 下の u2・u3 の行 | build-and-test | Met |
| REQ/NFR10 | requirements.md NFR10 | 定義ファイルと設定ファイルを任意の型を生成しない安全な設定で読む | u4/NFR10.1〜10.8・u5/NFR10.9〜10.12 のテストが成功 | 下の u4・u5 の行 | build-and-test | Met |
| TC/coverage-floor | Testing Contract `scope_floor`、team.md Testing Posture | 行カバレッジ 80% 以上（プロジェクト全体、下げない） | 93.02%（7,572 / 8,140）。`./gradlew clean check` の終了コード 0 | `build/bt-evidence/full/reports/jacoco/test/jacocoTestReport.xml`、`test-results.md` 2.1 | build-and-test | Met |
| TC/ci-before-merge | Testing Contract `scope_floor`「Run the selected tests in CI before merge.」 | 選んだテストをマージの前に CI で動かす | CI Pipeline, later in this plan, sets up CI to run these tests before merge（参考：`ci.yml` の 3 OS の実行 46225211687 は成功） | aidlc-state.md の `- [ ] ci-pipeline — EXECUTE` | ci-pipeline | N/A |
| TC/strategy-volume | Testing Contract `strategy_volume`（Standard） | 部品ごとに 5〜8 件以上、単体＋主な境界の結合、要件があれば E2E・性能・セキュリティ | 579＋8＋37 件。部品のパッケージ 14 個はどれも 11 件以上（最少は messages の 11 件）。end-to-end 5 クラス（`cherry.fsa.app.*EndToEndTest`）と JAR の中身のテスト、性能 2 クラス、セキュリティの規則と悪意のある入力のテスト | `test-results.md` 2、`integration-test-instructions.md` 2 | build-and-test | Met |
| TC/ordering | Testing Contract `methodology: custom`・`ordering` | 按分の規則と総量の整合はテストを先に書いて失敗を確かめてから実装 | u1：`f469f91`（13 件が UnsupportedOperationException で失敗）→ `21a015f`。u5：`dcd0463` → `ac41626` | `git log`、u1 の code-summary.md | build-and-test | Met |
| TEAM/spotless | team.md Code Style | Spotless（palantir-java-format・Apache-2.0 のヘッダー）を check に含め、違反で失敗 | `spotlessJavaCheck`・`spotlessFixtureJavaCheck` が check で成功 | `build/bt-evidence/full/clean-check.log` | build-and-test | Met |
| TEAM/errorprone | team.md Code Style | Error Prone をコンパイル時に有効にし、違反でビルドを失敗 | `-Werror` と Error Prone で `compileJava`・`compileTestJava` が成功 | `build.gradle.kts`、`clean-check.log` | build-and-test | Met |
| u1/NFR5.1 | u1 security-requirements.md | ネットワークの API を使わない（違反で check が失敗） | `ArchitectureRulesTest.noNetworkApis` 成功 | U01・U17 | build-and-test | Met |
| u1/NFR5.2 | u1 security-requirements.md | Web サーバーを起動しない、Web 系の依存を入れない | `AnalyzeEndToEndTest.doesNotStartAWebServer` 成功、JAR に Web・HTTP 系の項目 0 件、sandbox（待ち受けも禁止）で終了コード 0 | `test-results.md` 7 | build-and-test | Met |
| u1/NFR5.3 | u1 security-requirements.md | 実行ディレクトリの外にファイルを作らない、更新の確認や送信をしない | `AnalyzeEndToEndTest.writesNothingOutsideTheRunDirectory` 成功、解析した OSS の作業ツリーの変更 0 | `test-results.md` 7 | build-and-test | Met |
| u1/NFR5.4 | u1 security-requirements.md | ログはファイルに書かず `--verbose` のときだけ詳しく出す | `AnalyzeEndToEndTest.verboseKeepsStandardOutputAndLogsToStandardErrorOnly`・`AnalyzeCommandTest.verboseDoesNotChangeStandardOutput` 成功 | U01 | build-and-test | Met |
| u1/NFR5.5 | u1 security-requirements.md | YAML のタグで任意のクラスを作らせず、入力の誤り（終了コード 1） | `AnalyzeEndToEndTest.yamlWithTagsExitsOne`・`SafeDocumentsTest.rejectsTagsAnywhere`・`DefaultDefinitionLoaderTest.yamlWithTagsAliasesOrSyntaxErrorsIsRejected` 成功（実装は u4 の `DefaultDefinitionLoader`・`SafeDocuments` に移った。追跡の記録の食い違いは `cross-unit-traceability.md`） | U01 | build-and-test | Met |
| u1/NFR5.6 | u1 security-requirements.md | ルートの外を指す記号リンクを辿らず、循環しても終わる | `DefaultProjectScannerTest.doesNotFollowSymlinkOutsideRoot`・`stopsOnSymlinkCycle` 成功（macOS・Linux） | U06・U07 | build-and-test | Met |
| u1/NFR5.7 | u1 security-requirements.md | runId はツールが作り、出力先の下にだけ書く（`..` を含む値） | `FileSystemRunStoreTest` 成功 | U09・U12 | build-and-test | Met |
| u1/NFR5.8 | u1 observability-requirements.md | 進み具合（1段階1行）と要約を標準出力に出す | `AnalyzeEndToEndTest.standardOutputIsThreeProgressLinesAndSummary` 成功、JAR と公開 OSS の実行でも3行＋要約 | `test-results.md` 4・5 | build-and-test | Met |
| u1/NFR5.9 | u1 observability-requirements.md | 続けられる問題を診断に集め、要約の件数が診断の数と一致 | `CallGraphEndToEndTest.unresolvedCallsAreRecordedWithReasons` 成功。公開 OSS：要約の未解決 5,537 件＝`diagnostics.jsonl` の CALL_UNRESOLVED 5,537 件 | `build/perf/results/out1/*/intermediate/diagnostics.jsonl` | build-and-test | Met |
| u1/NFR5.10 | u1 observability-requirements.md | `--verbose` のときだけ詳しいログ、ファイルは作らない | `AnalyzeEndToEndTest.verboseKeepsStandardOutputAndLogsToStandardErrorOnly` 成功 | U01 | build-and-test | Met |
| u1/NFR5.11 | u1 observability-requirements.md | エラーは標準エラーに何が・なぜ・どう直すか、スタックトレースは `--verbose` のときだけ | `AnalyzeCommandTest.componentFailureExitsThreeAndShowsStackTraceOnlyWhenVerbose`・`inputErrorExitsOneWithExplanationAndCreatesNoRun` 成功、JAR の誤りの表示 | `test-results.md` 5 | build-and-test | Met |
| u1/NFR7.1 | u1 reliability-requirements.md | 按分の規則と総量の整合のテストのコミットが実装より前 | `f469f91`（23:38:44）が `21a015f`（23:39:29）の祖先 | `git merge-base --is-ancestor f469f91 21a015f` | build-and-test | Met |
| u1/NFR7.2 | u1 reliability-requirements.md | 行カバレッジ 80% 以上、下回れば check が失敗 | 93.02%、`jacocoTestCoverageVerification`（minimum 0.80）が check に入って成功 | `build.gradle.kts`、`test-results.md` 2 | build-and-test | Met |
| u1/NFR7.3 | u1 reliability-requirements.md | GitHub Actions で 3 OS の check が成功 | ubuntu-24.04・windows-2025・macos-15 のすべてが成功（`654ca25`） | `gh run view 46225211687` | build-and-test | Met |
| u1/NFR7.4 | u1 reliability-requirements.md | 引数を Spring の設定値として読ませない | `AnalyzeCommandTest.unknownOptionOrSpringPropertyExitsOne` 成功 | U01 | build-and-test | Met |
| u1/NFR7.5 | u1 reliability-requirements.md | 既定では標準出力は進み具合3行と要約だけ、ロゴ・起動ログ・スタックトレースなし | `AnalyzeEndToEndTest.standardOutputIsThreeProgressLinesAndSummary` 成功、JAR の analyze の標準エラーは 0 バイト | `test-results.md` 5 | build-and-test | Met |
| u1/NFR7.6 | u1 reliability-requirements.md | 終了コード 0・1・2・3 | `AnalyzeCommandTest` の normalRun（0）・inputError（1）・reconciliationNg（2）・componentFailure（3）、`AllocationEndToEndTest.reconciliationNgWritesEverythingAndExitsTwo` 成功、JAR で 0 と 1 | U01、`test-results.md` 5 | build-and-test | Met |
| u1/NFR7.7 | u1 reliability-requirements.md | 構文解析できないファイルがあっても続け、UNPARSED と診断 | `JavaParserStructureAnalyzerTest.syntaxErrorMakesFileUnparsedWithAllLinesOutside` 成功 | U03 | build-and-test | Met |
| u1/NFR7.8 | u1 reliability-requirements.md | 入力の誤りのとき実行ディレクトリを作らない | `AnalyzeEndToEndTest.missingRequiredArgumentExitsOneAndCreatesNothing` 成功、JAR で出力先ができない | `test-results.md` 5 | build-and-test | Met |
| u1/NFR7.9 | u1 reliability-requirements.md | 同じ入力なら実行ID以外は同じ report.md | `AnalyzeEndToEndTest.sameInputGivesSameOutputExceptRunIdLines` 成功、公開 OSS でも report.md が一致 | `test-results.md` 6 | build-and-test | Met |
| u1/NFR7.10 | u1 performance-requirements.md | end-to-end のテスト1回が CI の各 OS で 30 秒以内 | 1件の最長：ubuntu 2.73 秒・macos 2.36 秒・windows 1.85 秒 | `build/bt-evidence/ci-reports/*/test-results/test/` | build-and-test | Met |
| u1/NFR7.11 | u1 performance-requirements.md | `./gradlew check` 全体が CI の各 OS で 10 分以内 | ジョブ全体で ubuntu 2 分 34 秒・windows 2 分 10 秒・macos 3 分 25 秒 | `gh run view 46225211687` | build-and-test | Met |
| u1/NFR8.1 | u1 scalability-requirements.md | 部品ごとのパッケージ、外に見せるのは契約の型だけ | `ArchitectureRulesTest.componentsExposeOnlyContractTypes` 成功 | U01 | build-and-test | Met |
| u1/NFR8.2 | u1 scalability-requirements.md | CoreModel と AllocationEngine は Spring に依存しない | `coreAndAllocationArePureJava`・`onlyCliAndAppDependOnSpring` 成功 | U01 | build-and-test | Met |
| u1/NFR8.3 | u1 scalability-requirements.md | 依存の向きに反する参照を禁じる | `componentsFollowTheDependencyDirections`・`componentsAreFreeOfCycles` 成功 | U01 | build-and-test | Met |
| u1/NFR8.4 | u1 scalability-requirements.md | 按分の部品を手で作った AllocationInput だけでテストできる | `DefaultAllocationEngineTest`・`AllocationRulesTest`（Spring なし）成功 | U02 | build-and-test | Met |
| u2/NFR2.1 | u2 security-requirements.md | 境界のフィクスチャで保存した cloc の結果と一致（一覧にない違い 0） | `ClocComparisonTest` 成功 | U04 | build-and-test | Met |
| u2/NFR2.2 | u2 security-requirements.md | 手元に cloc があれば実物とも一致 | cloc 2.12 があり `FSA_REQUIRE_CLOC=true` で実物との比較が成功（飛ばし 0）。CI の Linux でも成功 | U04、`ci-reports/reports-ubuntu-24.04` | build-and-test | Met |
| u2/NFR2.3 | u2 security-requirements.md | 既知の違いの一覧は理由つき | `ClocComparisonTest`（理由が空・ないファイル・不要な行で失敗する確かめ）成功 | U04、`src/test/resources/cloc/known-differences.csv` | build-and-test | Met |
| u2/NFR4.1 | u2 security-requirements.md | LF・CRLF・CR・混在・BOM で同じ分類 | `StateMachineLineClassifierTest.crCrlfAndMixedTerminatorsGiveTheSameResultAsLf`・`bomIsSkippedAndGivesTheSameResultAsWithoutBom` が 3 OS で成功 | U03、CI | build-and-test | Met |
| u2/NFR4.2 | u2 security-requirements.md | 計測の部品が OS の既定の文字コードを使わない（違反 0） | `ArchitectureRulesTest.measurementDoesNotUseThePlatformDefaultCharset` 成功 | U03 | build-and-test | Met |
| u2/NFR4.3 | u2 security-requirements.md | 計測の部品はバイト列で受け取り OS の既定の文字コードを使わない | 同じ ArchUnit の規則（NFR4.2・NFR4.3）成功 | U03 | build-and-test | Met |
| u2/NFR9.1 | u2 security-requirements.md | UTF-8 として読めないバイトでも続け、ENCODING_INVALID を1件 | `StateMachineLineClassifierTest.invalidUtf8IsReplacedWithOneDiagnosticAndTheSameLineCount` 成功 | U03 | build-and-test | Met |
| u2/NFR9.2 | u2 security-requirements.md | 構文解析できないファイルは UNPARSED にして続ける | `JavaParserStructureAnalyzerTest.syntaxErrorMakesFileUnparsedWithAllLinesOutside` 成功 | U03 | build-and-test | Met |
| u2/NFR9.3 | u2 security-requirements.md | 数千段の入れ子でも止まらず UNPARSED（終了コード 3 にしない） | `tooDeepNestingMakesOnlyThatFileUnparsed`・`ParserThreadTest.deepRecursionThatOverflowsTheDefaultStackSucceeds` 成功 | U03 | build-and-test | Met |
| u2/NFR9.4 | u2 security-requirements.md | 読めないファイルはそのファイルだけ UNPARSED（totals 0） | `AnalyzeEndToEndTest.unreadableFileIsUnparsedAndTheRunContinues`・`unreadableFileBecomesUnparsedWithZeroTotalsAndTheReason` 成功（Windows では理由つきで飛ばす） | U01、CI | build-and-test | Met |
| u2/NFR9.5 | u2 security-requirements.md | ファイルの例外・スタックの溢れは UNPARSED、不変条件の破れは内部エラー | `ParserThreadTest.stackOverflowIsRethrownAsIsAndTheThreadKeepsWorking`・`runtimeExceptionsAndOtherErrorsAreRethrownUnwrapped` 成功 | U03 | build-and-test | Met |
| u3/NFR1.1 | u3 security-requirements.md | 約10万行でグラフ作り 6 分以内・到達 1 分以内 | ②の区間（グラフ作り＋到達）6.18 秒（2回目 5.69 秒） | `build/perf/results/analyze1.stdout` | build-and-test | Met |
| u3/NFR1.2 | u3 security-requirements.md | JVM の既定の最大ヒープ（約 4 GB）のまま動く | `-Xmx4g` でヒープの最大 997 MB（2回目 1,226 MB）、既定のヒープ（4 GB）でテスト込み 1,330 MB。OOM なし | `build/perf/results/*.gc.log` | build-and-test | Met |
| u3/NFR1.3 | u3 security-requirements.md | 解決の結果を貯めて二度行わない | `ResourceUsageTest.resolutionCountsStayWithinTheNumberOfTypesAndDeclarations` 成功 | U05 | build-and-test | Met |
| u3/NFR3.1 | u3 security-requirements.md | グラフと到達が同じ入力で同じ、JAR の並びで最初の JAR を使う | `CallGraphEndToEndTest.sameInputGivesTheSameResults` 成功、公開 OSS の `callsites.jsonl`・`reach.jsonl`・`unresolved.jsonl` が2回で一致 | `test-results.md` 6 | build-and-test | Met |
| u3/NFR5.3 | u3 security-requirements.md | 依存 JAR のクラスを読み込まない・初期化しない | `ArchitectureRulesTest.analysedCodeIsNeverLoadedOrRun`・`TypeResolutionTest` 成功 | U05 | build-and-test | Met |
| u3/NFR5.4 | u3 security-requirements.md | JDK の型はシステムのモジュールのクラスだけで解決 | `JdkModulePredicateTest` 成功 | U05 | build-and-test | Met |
| u3/NFR5.5 | u3 security-requirements.md | 型の解決でネットワークに接続しない、Class-Path を辿らない | `TypeResolutionTest`・`noNetworkApis` 成功、sandbox で `--classpath` つきの analyze が終了コード 0 | U05、`test-results.md` 7 | build-and-test | Met |
| u3/NFR9.6 | u3 security-requirements.md | 読めない JAR は使わずに警告して続ける | `JarInspectorTest` 成功（Windows では権限の1件を理由つきで飛ばす） | U05 | build-and-test | Met |
| u3/NFR9.7 | u3 security-requirements.md | zip bomb の上限（64 MB・100,000 項目・1 GB、1,000 本・4 GB） | `JarInspectorTest`（偽装した中央ディレクトリを含む）成功 | U05 | build-and-test | Met |
| u3/NFR9.8 | u3 security-requirements.md | 型の解決の例外と StackOverflowError を式ごとに未解決にして続ける | `CallSiteCollectorTest`・`AnalyzeCommandTest.callGraphIsBuiltOnTheParserThreadWithTheExpandedClasspath` 成功、公開 OSS で RESOLVER_ERROR 575 件を記録して終了コード 0 | U05、`test-results.md` 4 | build-and-test | Met |
| u3/NFR10.7 | u3 security-requirements.md | 未解決の式と診断の断片を DisplayText で加工 | `DisplayTextTest`・`AnalyzeCommandTest.controlCharactersAndLongValuesAreEscapedWhenShown` 成功 | U07 | build-and-test | Met |
| u4/NFR4.1 | u4 security-requirements.md | パスは相対で `/`、ルートの外のモジュールは辿らず警告 | `DefaultProjectScannerTest.modulesOutsideTheRootAreSkippedWithWarnings`・`pathsUseSlashAndAreSorted` 成功 | U07 | build-and-test | Met |
| u4/NFR4.2 | u4 security-requirements.md | 除外の glob は OS によらず同じ | `GlobTest` が 3 OS で成功 | U07、CI | build-and-test | Met |
| u4/NFR4.3 | u4 security-requirements.md | パスの解き方（`\`・`;` を含む）、依存 JAR のディレクトリの直下だけ | `ClasspathExpanderTest` 成功 | U07 | build-and-test | Met |
| u4/NFR5.1 | u4 security-requirements.md | Maven・Gradle を実行しない（`ProcessBuilder`・`Runtime.exec` を禁止） | `ArchitectureRulesTest.noProcessesOrScripts` 成功 | U07 | build-and-test | Met |
| u4/NFR5.2 | u4 security-requirements.md | 足す依存は `jackson-dataformat-csv`（Apache-2.0）だけで一覧に行がある | `checkRuntimeDependencyAllowlist` 成功 | `clean-check.log` | build-and-test | Met |
| u4/NFR10.1 | u4 security-requirements.md | 多態の型の指定を使わない | `ArchitectureRulesTest.noPolymorphicTypeHandling` 成功 | U07 | build-and-test | Met |
| u4/NFR10.2 | u4 security-requirements.md | タグ・アンカー・別名・マージキー・重複キー・2つめの文書は入力の誤り、膨張しない | `SafeDocumentsTest.rejectsAnchorsAliasesAndMergeKeys`・`billionLaughsDoesNotExpand`・`rejectsSecondDocumentOnce`・`rejectsDuplicateKeysAndKeepsTheFirst` 成功 | U07 | build-and-test | Met |
| u4/NFR10.3 | u4 security-requirements.md | 10 MB・64 段の上限、特殊なファイルは入力の誤り | `InputTextTest`・`SafeDocumentsTest.depthSixtyFourIsReadAndSixtyFiveIsRejected` 成功（名前付きパイプは Windows で理由つきで飛ばす） | U07 | build-and-test | Met |
| u4/NFR10.4 | u4 security-requirements.md | pom.xml の DTD・外部の実体を読まない（XXE） | `MavenModuleReaderTest`・`InputsEndToEndTest.pomWithExternalEntityExitsOneWithoutReadingItAndCreatesNothing` 成功 | U07・U08 | build-and-test | Met |
| u4/NFR10.5 | u4 security-requirements.md | settings.gradle をコードとして実行しない | `ArchitectureRulesTest.noProcessesOrScripts` 成功 | U07 | build-and-test | Met |
| u4/NFR10.6 | u4 security-requirements.md | UTF-8 だけ、読めないバイトは入力の誤り | `InputTextTest` 成功 | U07 | build-and-test | Met |
| u4/NFR10.7 | u4 security-requirements.md | 信頼できない値は 200 文字で切り制御文字を見える形に | `DisplayTextTest`・`InputErrorPrinterTest` 成功 | U07 | build-and-test | Met |
| u4/NFR10.8 | u4 security-requirements.md | 入力の誤りのとき出力ディレクトリにも一時ファイルにも書かない | `InputsEndToEndTest.missingFeatureIdExitsOneWithFileLineItemAndFixAndCreatesNothing`・`AnalyzeCommandTest.moduleErrorAlsoCreatesNoRun` 成功 | U08 | build-and-test | Met |
| u5/NFR1.4 | u5 security-requirements.md | 約10万行で按分と全形式の出力が 1 分以内（小さなテストは数秒） | ③の区間 1.11 秒（2回目 1.34 秒、明細 42,720 件）。`AllocationPerformanceTest` 成功 | `build/perf/results/analyze1.stdout`、U02 | build-and-test | Met |
| u5/NFR1.5 | u5 security-requirements.md | 分母ごとにまとめて足す、200 機能に分かれるメソッドでも正しく時間内 | `AllocationPerformanceTest` 成功、公開 OSS（456 機能）で総量の整合 OK・差 0 | U02、`reconciliation.json` | build-and-test | Met |
| u5/NFR1.6 | u5 security-requirements.md | report が約10万行の中間データで 1 分以内、`-Xmx4g` のまま | report 2.57 秒、ヒープの最大 329 MB | `build/perf/results/report.time`・`report.gc.log` | build-and-test | Met |
| u5/NFR3.2 | u5 security-requirements.md | 同じ入力なら runId・startedAt を除いて全ファイルが同じバイト列 | `AllocationEndToEndTest.twoAnalysesMakeTwoDirectoriesWithTheSameBytesExceptRunIdAndStartedAt` 成功、公開 OSS で 19 / 19 が一致 | `test-results.md` 6 | build-and-test | Met |
| u5/NFR3.3 | u5 security-requirements.md | report を2回で同じ、analyze と同じ方式の report で値が同じ | `callCountReportMatchesCallCountAnalyzeAndRepeatsByteForByte` 成功、公開 OSS で features・buckets・shares・reconciliation が一致 | `test-results.md` 6 | build-and-test | Met |
| u5/NFR5.6 | u5 security-requirements.md | 実行ディレクトリを新しく作る、CREATE_NEW、run.json を最後に | `IntermediateWriteTest`・`FileSystemRunStoreTest`・`AnalyzeCommandTest.failureAfterTheRunIsCreatedKeepsTheRunDirectoryAndExitsThree` 成功 | U09・U12 | build-and-test | Met |
| u5/NFR5.7 | u5 security-requirements.md | 値をファイルの名前に使わない | `IntermediateWriteTest` 成功 | U12 | build-and-test | Met |
| u5/NFR10.9 | u5 security-requirements.md | 中間データを上限つきで1行ずつ読み、2 MB の行などで終了コード 1 | `IntermediateReadTest` 成功 | U12 | build-and-test | Met |
| u5/NFR10.10 | u5 security-requirements.md | 中間データの中のパスでファイルを開かない | `IntermediateReadTest` 成功 | U12 | build-and-test | Met |
| u5/NFR10.11 | u5 security-requirements.md | 壊れた値は按分の前に入力の誤り（最大 20 件） | `IntermediateReadTest` 成功 | U12 | build-and-test | Met |
| u5/NFR10.12 | u5 security-requirements.md | md の `|`・改行の逃がし、csv の式の無害化、json は Jackson で書く | `MarkdownSectionsTest`・`ReportFormatsTest` 成功 | U09 | build-and-test | Met |
| u6/NFR1 | u6 security-requirements.md | 約10万行で analyze より短く、5 分以内 | suggest-entrypoints 7.07 秒（analyze 12.30 秒より短い） | `build/perf/results/suggest.time` | build-and-test | Met |
| u6/NFR3 | u6 security-requirements.md | 同じ入力でひな形が1バイトも違わない | `SuggestEndToEndTest.sameInputWritesTheSameBytesTwice` 成功 | U11 | build-and-test | Met |
| u6/NFR4 | u6 security-requirements.md | ひな形は UTF-8・LF でどの OS でも同じバイト列 | `SuggestEndToEndTest` が 3 OS の CI で成功 | CI | build-and-test | Met |
| u6/NFR5 | u6 security-requirements.md | ネットワークに接続しない | `noNetworkApis` 成功、sandbox で suggest-entrypoints が終了コード 0 | `test-results.md` 7 | build-and-test | Met |
| u6/NFR6 | u6 security-requirements.md | 新しい依存なし | `checkRuntimeDependencyAllowlist` 成功（一覧の 39 行） | `clean-check.log` | build-and-test | Met |
| u6/NFR7 | u6 security-requirements.md | 行カバレッジ 80% 以上、3 OS の check | 93.02%（suggest 95.3%）、3 OS の CI 成功 | `test-results.md` 2.1・8 | build-and-test | Met |
| u6/NFR8 | u6 security-requirements.md | `suggest` は core・structure・scan だけに依存、使うのは cli と app だけ | `componentsFollowTheDependencyDirections` 成功 | U10 | build-and-test | Met |
| u6/NFR9 | u6 security-requirements.md | 解析できないファイルがあっても続け、その数を表示 | `SuggestEndToEndTest.edgeFixtureNumbersCutsAndSkipsAndCountsTheBrokenFile` 成功 | U11 | build-and-test | Met |
| u6/NFR10 | u6 security-requirements.md | ひな形は u4 の安全な読み込みで読める形 | `SuggestEndToEndTest.basicFixtureGivesAllFiveKindsAndTheTemplateGoesStraightIntoAnalyze` 成功、公開 OSS のひな形（456 機能）をそのまま analyze に渡して終了コード 0 | U11、`test-results.md` 4 | build-and-test | Met |
| u6/NFR11.1 | u6 security-requirements.md | ひな形の値が YAML として壊れず、読み戻して同じ値 | `TemplateWriterTest` 成功 | U10 | build-and-test | Met |
| u6/NFR11.2 | u6 security-requirements.md | 既存のファイル・記号リンクを上書きしない | `TemplateFileWriterTest.existingFileAndDirectoryAreNotOverwritten`・`symbolicLinkToAnExistingFileIsNotFollowedOrReplaced`・`danglingSymbolicLinkIsTreatedAsAnExistingName` 成功、JAR で2回目が終了コード 1 | U10、`test-results.md` 5 | build-and-test | Met |
| u6/NFR11.3 | u6 security-requirements.md | 書き込みの途中で止まっても壊れたファイルを残さない | `TemplateFileWriterTest.writeFailureLeavesNeitherTheTemporaryFileNorTheOutput` 成功 | U10 | build-and-test | Met |
| u6/NFR11.4 | u6 security-requirements.md | 出力のファイルの権限は umask に従う既定 | `TemplateFileWriterTest.outputPermissionsAreThoseOfAnOrdinaryNewFile` 成功（macOS・Linux。Windows は POSIX でないため理由つきで飛ばす） | U10、CI | build-and-test | Met |
| u7/NFR6.1 | u7 security-requirements.md | JAR に LICENSE と NOTICE | `BootJarContentsTest.licenseNoticeAndLicenseTextsAreInMetaInf` 成功、`META-INF/LICENSE`・`META-INF/NOTICE` がある | U14（`--rerun`） | build-and-test | Met |
| u7/NFR6.2 | u7 security-requirements.md | NOTICE を一覧から作り、リポジトリの NOTICE とバイト列で比べて違えば check が失敗 | `checkNotice` 成功、`NoticeBuilderTest`（一覧の行を1つ変えると NOTICE が変わる・LF・辞書順）成功、3 OS の CI で成功 | U13・U15 | build-and-test | Met |
| u7/NFR6.3 | u7 security-requirements.md | 依存の jar の告知のファイルをすべて写す（spring-core の notice.txt を含む） | `BootJarContentsTest.noticeFilesOfDependenciesAreCopied`・`NoticeFilesTest` 成功 | U13・U14 | build-and-test | Met |
| u7/NFR6.4 | u7 security-requirements.md | ライセンスの本文（Apache-2.0・EPL-2.0・MIT）を JAR に入れる、MIT の著作権の表示 | `META-INF/licenses/*.txt` の 3 つがある、`MitCopyrightTest` 成功 | U13・U14、`test-results.md` 7 | build-and-test | Met |
| u7/NFR6.5 | u7 security-requirements.md | 許可していないライセンス（GPL など）の行で失敗 | `AllowlistTest`・`NoticeBuilderTest.GPL を選んだ行があれば失敗する` 成功 | U13 | build-and-test | Met |
| u7/NFR6.6 | u7 security-requirements.md | `feature-scale-analyzer-0.1.0.jar` が `java -jar` で起動し、`--version` がビルドの版と一致 | `fsa 0.1.0` と `printVersion` の `0.1.0` が一致、`--help` 終了コード 0。3 OS の CI の起動の確かめも成功 | `test-results.md` 5・8 | build-and-test | Met |
| u7/NFR6.7 | u7 security-requirements.md | テストとビルドだけの依存を入れない、5 つの場所の外に項目がない、BOOT-INF/lib が一覧と一致 | `entriesAreOnlyInTheFiveAllowedPlaces`・`bootInfLibMatchesTheAllowlistWithoutTheLoaderRow` 成功、JUnit などの項目 0 | U14、`test-results.md` 7 | build-and-test | Met |
| u7/NFR6.8 | u7 security-requirements.md | タグの push で main の祖先と版を確かめ、3 OS の check、JAR と SHA-256、下書き。違えば失敗（確かめ方：ワークフローの中の確かめ） | `verify`→`check`→`build`→`draft` の `needs` の鎖を確かめた。守りのステップの本文を手元で動かし、main の上 0・外 1、版の一致 0・違い 1 | `build/bt-evidence/release-sim/`、`test-results.md` 7 | build-and-test | Met |
| u7/NFR6.9 | u7 security-requirements.md | 書き込みの権限は draft だけ、draft はビルドしない、Actions は SHA で固定、秘密は GITHUB_TOKEN だけ（確かめ方：ファイルのレビュー） | 既定 `contents: read`、`draft` だけ `contents: write`、`draft` の `uses` は `download-artifact` だけ、すべての Actions が 40 桁の SHA、`secrets.GITHUB_TOKEN` だけ | `.github/workflows/release.yml` | build-and-test | Met |
| u7/NFR6.10 | u7 security-requirements.md | 同じタグの下書きがあれば上書きせずに失敗（確かめ方：ワークフローの中の確かめ） | `draft` の確かめのステップを、タグの一覧を返す偽物の `gh` で動かし、既にあるとき 1・ないとき 0 | `build/bt-evidence/release-sim/draft-dup.sh` | build-and-test | Met |
| u7/NFR6.11 | u7 security-requirements.md | spring-boot-loader を一覧と NOTICE に載せ、版が Spring Boot と一致しなければ失敗 | `loaderClassesAreAtTheRootAndStartTheJar` 成功、`NoticeBuilderTest.起動の部品の版が Spring Boot の版と違えば失敗する` 成功 | U13・U14 | build-and-test | Met |

数え：112 行（REQ 10・TC 4・TEAM 2・u1 26・u2 11・u3 11・u4 13・u5 11・u6 13・u7 11）。**Met 111・Not Met 0・Unverified 0・N/A 1**（TC/ci-before-merge、ci-pipeline が持つ）。

ブラウザの振る舞いを要する目標はない（CLI のため）。

## 5. 準備の状態

| 観点 | 判定 | 理由 |
|---|---|---|
| build-ready | **はい** | `./gradlew clean check` が成功し、実行可能 JAR ができる |
| test-ready | **はい** | 579＋8＋37 件が成功、行カバレッジ 93.02%、各 Unit のコマンドがすべて成功、性能・セキュリティの確かめが Met |
| deployment-ready（配布の準備） | **条件つきではい** | 配布物（JAR・LICENSE・NOTICE）は揃い、3 OS の CI で起動を確かめた。残り：(1) 段階をまたぐ追跡の記録の食い違い（u1 の NFR5.5）の直し、(2) CI Pipeline（3.7）での「マージの前の CI」の整え、(3) release.yml の初回の実行は最初のタグ `v0.1.0` のときになる |

## 6. 既知の限界と残る課題

### 6.1 この段階で見つけたこと

- **段階をまたぐ追跡の記録の食い違い（直した）**：u1 の `code-generation/traceability.json` の NFR5.5 の target が、u4 で消えた `YamlDefinitionLoader.java` を指していた。target を `SafeDocuments.java` に直し、再実行で PASS（`cross-unit-traceability.md`）。
- 性能の測定は Apple M2（8 コア・16 GB）での1回。仮定 A-02 の一般的なノート PC より速い可能性があるが、10 分の目標に対し約 50 倍の余裕がある。
- 性能の測定の依存 JAR は、解析対象の OSS が使う版ではなくツール自身の 36 本で、未解決の呼び出し（5,537 件）は実際の依存を渡したときより多い。
- 依存の既知の脆弱性の照合（CVE）は、どの Unit の目標にもなく、この段階では行っていない。

### 6.2 u7 のコードのレビューの Minor（引き継ぎ）

- **R-01**：NOTICE のツール自身の著作権の年が `build.gradle.kts` の `ToolNotice("Feature Scale Analyzer", "Copyright 2026 agwlvssainokuni")` で 2026 に固定されている。年が変わっても NOTICE は変わらず、`checkNotice` も気づけない（生成と比較が同じ固定値を使う）。
- **R-02**：release.yml は、最初のタグ `v0.1.0` を push するまで実物では一度も動いていない（この段階では守りのステップの本文を手元で動かしただけ）。3 OS の `./gradlew check` は push 後の CI（46225211687）で確かめ済み。
- **R-03**：release.yml の `check` のジョブで起動を確かめた JAR と、`build` のジョブで配る JAR は別々にビルドしており、バイト列が同じことは確かめていない（SHA-256 は配る側の JAR のもの）。

### 6.3 README の「既知の限界」（引き継ぎ）

- 呼び出しの解決：受け手の型が `Object`（範囲のない型変数を含む）の呼び出しはソースの上書きへ広げない。JDK の型は実行中の JDK 25 の API で解決する。基本の型を広げる変換を扱わず AMBIGUOUS にする。`Type::new` は可変長の引数のコンストラクタを選ばない。enum 定数の本体の型から enum の static 初期化への呼び出しはつながない。
- モジュールの検出：Maven・Gradle を実行しない。Gradle は `include` の文字列の値だけを拾い、`projectDir` の付け替え・変数やループ・`includeFlat` は拾わない（警告して続ける）。
- suggest-entrypoints：インターフェースのメソッドのリクエストマッピング、`@Bean` のメソッドがラムダで返す Runner、解析できなかったファイルのメソッドは拾わない。メッセージのリスナーなどは手で書く。
- ひな形の書き出し：ハードリンクを作れないファイルシステムでは出力先へ直接書くため、強制終了のときだけ途中までのファイルが残りうる。
- 言語：`--lang en` でも `--help` と入力の誤りの文は日本語だけ。
- cloc との違い：単独の CR を行の終わりとして数える（cloc は数えない）。今回の公開 OSS（1,301 ファイル）では cloc との違いは 0 だった。
- 値の表示：誤りの表示の値は 200 文字で切る。
- YAML の空の値：`key:` は空の文字列として読む。

### 6.4 後の段階に残るもの

- CI Pipeline（3.7）：「選んだテストをマージの前に CI で動かす」（TC/ci-before-merge）。`ci.yml` は既にあり 3 OS で成功している。
