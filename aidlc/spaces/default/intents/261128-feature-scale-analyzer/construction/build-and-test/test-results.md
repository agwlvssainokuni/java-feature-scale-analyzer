# Test Results — Build and Test（3.6）

実行日：2026-11-29（UTC 04:42〜04:53）。コミット `654ca25`（作業ツリーの変更は AI-DLC の記録だけで、`src/`・`buildSrc/`・ビルドの記述は変更なし）。
証跡は `build/bt-evidence/`・`build/perf/`（Git には入らない。`./gradlew clean` で消える）。

## 1. 環境

| 項目 | 値 |
|---|---|
| PC | Apple M2（`sysctl -n machdep.cpu.brand_string`）、8 コア、メモリ 17,179,869,184 バイト（16 GB。`hw.memsize`） |
| OS | macOS 27.2（26B123） |
| JDK | Temurin 25.0.5+8（`MaxHeapSize` の既定 4,294,967,296 バイト = 4 GB） |
| Gradle | Wrapper 9.9.0（依存は Gradle のキャッシュから） |
| cloc | 2.12（`/opt/homebrew/bin/cloc`。CI の Linux のジョブと同じ版） |

## 2. ビルドと全体のテスト（プロジェクト全体のカバレッジの確かめ）

| 項目 | 値 |
|---|---|
| コマンド | `./gradlew clean check --console=plain` |
| 終了コード | **0**（`BUILD SUCCESSFUL in 32s`、29 タスク） |
| ログ | `build/bt-evidence/full/clean-check.log` |
| `test` | 579 件：成功 579・失敗 0・エラー 0・飛ばし 0（57 クラス、`build/bt-evidence/full/test-results/test/`） |
| `bootJarTest` | 8 件：成功 8・失敗 0・飛ばし 0（`BootJarContentsTest`） |
| `buildSrc` のテスト | 37 件：成功 37・失敗 0（`AllowlistTest` 4・`MitCopyrightTest` 5・`NoticeBuilderTest` 9・`NoticeFilesTest` 15・`PomInfoTest` 4） |
| Error Prone・`-Werror` | 違反 0（`compileJava`・`compileTestJava` が成功） |
| `spotlessCheck` | 成功（`spotlessJavaCheck`・`spotlessFixtureJavaCheck`） |
| `checkRuntimeDependencyAllowlist` | 成功 |
| `checkNotice` | 成功 |
| `jacocoTestCoverageVerification` | 成功（下限：LINE の COVEREDRATIO 0.80） |

### 2.1 JaCoCo（`build/reports/jacoco/test/jacocoTestReport.xml`、写し：`build/bt-evidence/full/reports/jacoco/`）

| 指標 | 通った / 全体 | 割合 |
|---|---|---|
| **LINE** | 7,572 / 8,140 | **93.02%**（下限 80%） |
| BRANCH | 3,126 / 3,789 | 82.50% |
| INSTRUCTION | 38,368 / 41,173 | 93.19% |
| METHOD | 1,160 / 1,199 | 96.75% |
| CLASS | 258 / 258 | 100.00% |

パッケージごとの行カバレッジ（参考。下限はプロジェクト全体に1つだけで、Unit ごとの下限はない）：

| パッケージ | 主な Unit | 行 |
|---|---|---|
| core | u1・u4 | 96.0% |
| scan | u1・u4 | 93.3% |
| definition | u1・u4 | 98.0% |
| linecount | u2 | 96.1% |
| structure | u2 | 94.4% |
| callgraph | u3 | 85.1% |
| reach | u3 | 98.5% |
| allocation | u1・u5 | 95.4% |
| run | u1・u5 | 93.0% |
| report | u1・u5 | 94.5% |
| messages | u1・u5 | 99.3% |
| cli | u1〜u6 | 94.1% |
| suggest | u6 | 95.3% |
| app | u1 | 86.2% |

`buildSrc`（u7 の NOTICE の規則、Kotlin）は JaCoCo の対象の外で、37 件のテストで確かめている。

テストの件数のパッケージごとの内訳：ArchitectureRulesTest 13・ToolchainSmokeTest 2・allocation 42・app 47・callgraph 74・cli 60・cloc 5・core 77・definition 35・linecount 19・messages 11・reach 16・report 20・run 35・scan 39・structure 40・suggest 44。

## 3. 各 Unit のテストのコマンド（重複を除いて1回ずつ）

7 つの `unit-test-instructions.md` のコマンドを集め、同じ文字列のものを1つにまとめた（`./gradlew jacocoTestCoverageVerification` と `./gradlew check` は 7 つすべてにあり、各1回）。スクリプト：`build/bt-evidence/run-unit-commands.sh`、結果：`build/bt-evidence/unit/summary.tsv` と `U<番号>.log`。各コマンドの前に `build/test-results/test` を消し、そのコマンドが動かしたテストだけを数えた。

| # | コマンド | 出てくる Unit | 終了コード | 件数（成功 / 全体） |
|---|---|---|---|---|
| U01 | `./gradlew test --tests 'cherry.fsa.*'` | u1 | 0 | 579 / 579 |
| U02 | `./gradlew test --tests 'cherry.fsa.allocation.*'` | u1・u5 | 0 | 42 / 42 |
| U03 | `./gradlew test --tests 'cherry.fsa.linecount.*' --tests 'cherry.fsa.structure.*' --tests 'cherry.fsa.cloc.*' --tests 'cherry.fsa.ArchitectureRulesTest'` | u2 | 0 | 77 / 77 |
| U04 | `FSA_REQUIRE_CLOC=true ./gradlew test --tests 'cherry.fsa.cloc.*'` | u2 | 0 | 5 / 5（cloc の実物との比較を含む） |
| U05 | `./gradlew test --tests 'cherry.fsa.callgraph.*' --tests 'cherry.fsa.reach.*' --tests 'cherry.fsa.ArchitectureRulesTest'` | u3 | 0 | 103 / 103 |
| U06 | `./gradlew test --tests 'cherry.fsa.app.*' --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.scan.*' --tests 'cherry.fsa.cloc.*'` | u3 | 0 | 151 / 151 |
| U07 | `./gradlew test --tests 'cherry.fsa.core.*' --tests 'cherry.fsa.scan.*' --tests 'cherry.fsa.definition.*' --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.ArchitectureRulesTest'` | u4 | 0 | 224 / 224 |
| U08 | `./gradlew test --tests 'cherry.fsa.app.*'` | u4・u5 | 0 | 47 / 47 |
| U09 | `./gradlew test --tests 'cherry.fsa.allocation.*' --tests 'cherry.fsa.run.*' --tests 'cherry.fsa.report.*' --tests 'cherry.fsa.messages.*' --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.ArchitectureRulesTest'` | u5 | 0 | 181 / 181 |
| U10 | `./gradlew test --tests 'cherry.fsa.suggest.*' --tests 'cherry.fsa.ArchitectureRulesTest'` | u6 | 0 | 57 / 57 |
| U11 | `./gradlew test --tests 'cherry.fsa.app.*' --tests 'cherry.fsa.cli.*'` | u6 | 0 | 107 / 107 |
| U12 | `./gradlew test --tests 'cherry.fsa.run.*'` | u7 | 0 | 35 / 35 |
| U13 | `./gradlew -p buildSrc test` | u7 | 0 | 37 / 37（`buildSrc/build/test-results/test/`） |
| U14 | `./gradlew bootJarTest` | u7 | 0 | UP-TO-DATE だったため `--rerun` を付けて再実行：8 / 8（`U14-rerun.log`） |
| U15 | `./gradlew checkNotice` | u7 | 0 | 成功（`--rerun` でも成功） |
| U16 | `./gradlew jacocoTestCoverageVerification` | u1〜u7 | 0 | 579 / 579、行 93.02% |
| U17 | `./gradlew check` | u1〜u7 | 0 | 579 / 579、行 93.02%（最後に動かし、`build/reports` を全体の結果に戻した） |

すべてのコマンドが終了コード 0。下限だけが原因の非 0 の終了はなかった。件数は Unit ごとの絞り込みの結果で、重なりがあるため足し合わせない（全体の件数は 2 の 579 件）。

## 4. 性能とメモリ（約10万行の公開 OSS）

手順：`performance-test-instructions.md` の 2。スクリプト：`build/perf/run-perf.sh`。結果：`build/perf/results/`。

入力：`macrozheng/mall`（`dcaa93b3150352e5044708d7211b5bed0af4509f`）と `apolloconfig/apollo`（`19ae732d53c9f1e577f27cb99f6f0d95e257147a`）を集約の pom でまとめた `build/perf/oss`。既定で 1,044 ファイル・18,303 メソッド・**142,971 行（code 103,064・comment 14,745・blank 25,162）**、エントリポイント 456 機能（suggest-entrypoints のひな形）、依存 JAR 36 本（`build/perf/cp`）。

| 実行 | コマンド（要点） | ヒープ | 経過時間 | 区間 | ヒープの最大（GC の前） | 常駐メモリの最大 | 終了コード |
|---|---|---|---|---|---|---|---|
| suggest | `java -Xmx4g -jar $J suggest-entrypoints --project-root build/perf/oss` | 4 GB | **7.07 秒** | 構造の解析 6.90 秒 | 572 MB | 858 MiB | 0 |
| analyze1 | `java -Xmx4g -jar $J analyze --project-root build/perf/oss --entrypoints … --classpath build/perf/cp --format jsonl,json,csv,md` | 4 GB | **12.30 秒** | ① 4.99 秒・② 6.18 秒・③ 1.11 秒 | 997 MB | 1,289 MiB | 0 |
| report | `java -Xmx4g -jar $J report --run-dir <analyze1> --format jsonl,json,csv,md` | 4 GB | **2.57 秒** | ③ 2.57 秒 | 329 MB | 668 MiB | 0 |
| analyze2 | analyze1 と同じ（出力先だけ別） | 4 GB | 12.05 秒 | ① 4.99 秒・② 5.69 秒・③ 1.34 秒 | 1,226 MB | 1,573 MiB | 0 |
| analyze（テスト込み） | `java -jar $J analyze … --include-tests`（`-Xmx` なし＝既定の 4 GB） | 既定 4 GB | 13.93 秒 | — | 1,330 MB | 1,719 MiB | 0 |

- analyze1 の結果：機能 456・呼び出し箇所 18,310・未解決の呼び出し 5,537（NOT_IN_SOURCE 3,494・RECEIVER_UNKNOWN 903・RESOLVER_ERROR 575・NO_IMPLEMENTATION 501・AMBIGUOUS 60・DYNAMIC 4）・解析不可 0・総量の整合 OK（差 0/0/0）。明細（`result/shares.jsonl`）**42,720 件**、`result.json` 23.7 MB。
- テスト込み：1,301 ファイル・20,442 メソッド・190,979 行（code 138,152）、呼び出し箇所 26,926、総量の整合 OK。
- どの実行も OutOfMemoryError・内部エラー（終了コード 3）はなく、標準エラーは空だった。
- ②の区間はグラフ作り（型の解決を含む）と到達の両方を含む。6.18 秒は、グラフ作りの上限 6 分・到達の上限 1 分のどちらよりも短い。

## 5. 実行可能 JAR での確かめ

証跡：`build/bt-evidence/jar-e2e/`。JAR：`build/libs/feature-scale-analyzer-0.1.0.jar`（SHA-256 `6f211220230b0f7970ca6dfe19aa31c31dc77cffcdc50623ed9632dee5940e32`）。

| 確かめ | 結果 |
|---|---|
| `java -jar $J --version` | `fsa 0.1.0`、終了コード 0（`./gradlew -q printVersion` は `0.1.0`） |
| `java -jar $J --help` | 終了コード 0（10 行） |
| `analyze`（walking-skeleton、`--format jsonl,json,csv,md`） | 終了コード 0。標準出力は進み具合3行・要約・モジュールの1行、標準エラーは空。全体 code 46・comment 51・blank 13、ORDER_CANCEL・ORDER_PLACE、総量の整合 OK（差 0）。19 ファイル（中間データ 10・report.md・結果 8） |
| `report --allocation CALL_COUNT --format json,md --lang en` | 終了コード 0、`(3) Allocation and output finished (reconciliation OK)` |
| `suggest-entrypoints` | 終了コード 0、候補 2 件のひな形 |
| 同じ出力先へもう一度 `suggest-entrypoints` | 終了コード 1、上書きしない |
| `--project-root` を欠いた `analyze` | 終了コード 1、説明つきの誤り、出力先のディレクトリを作らない |

## 6. 再現性と cloc との一致（公開 OSS）

- 同じ設定の analyze を2回（`build/perf/results/out1/` の2つの実行のディレクトリ）比べ、runId と `startedAt`・「開始時刻」の行を除いて、**19 ファイルすべてがバイト列で一致**した（REQ/NFR3・u5/NFR3.2）。出力先だけを変えた analyze2 との違いは、`startedAt` と設定の `outputDir` の行だけだった。
- analyze1 と、その中間データからの report（同じ EQUAL_REACH）で、`features.jsonl`・`buckets.jsonl`・`shares.jsonl`・`reconciliation.json` が runId を除いて一致した（u5/NFR3.3）。
- cloc 2.12 との比較（`build/perf/cloc-compare.py`、結果 `build/perf/results/cloc-main/cloc-compare.txt`・`cloc-tests/cloc-compare.txt`）：既定の範囲 **1,044 ファイル中 1,044 ファイルが一致**（違い 0、合計も一致：code 103,064・comment 14,745・blank 25,162）。テスト込みでも **1,301 / 1,301 が一致**。基準「既知の違いの一覧にない違いが 0 件」を満たす（REQ/NFR2）。

## 7. セキュリティの確かめ

手順：`security-test-instructions.md`。

| 確かめ | 結果 |
|---|---|
| ArchUnit の 13 件・悪意のある入力のテスト | 2 の全体の実行で成功 |
| 通信を禁じた sandbox（`(deny network*)`）での実行 | 対照の `curl` は終了コード 6 で失敗。`analyze`（1,044 ファイル、`--classpath` つき）・`report`・`suggest-entrypoints` はすべて終了コード 0、標準エラーは空（`build/perf/results/sandbox/`） |
| 解析した OSS の作業ツリー | `git status --porcelain` が mall・apollo とも 0 行（対象ルートに書かない） |
| JAR の中の Web・HTTP 系の項目 | 0 件。`BOOT-INF/lib` は 36 本、テストとビルドだけの道具（JUnit・ArchUnit・AssertJ・Error Prone・JaCoCo）は入っていない |
| 許可した一覧の選んだライセンス | Apache-2.0 33・EPL-2.0 3・MIT 3（39 行）。`networkCapable` は 32 行が `no`、7 行（logback-classic・logback-core・guava・spring-boot・spring-boot-autoconfigure・spring-context・spring-core）が `yes` で、どれも「その機能を使わない・設定で無効・ArchUnit で参照を禁じる」の条件つき。実際に通信しないことは sandbox の実行で確かめた |
| JAR の告知 | `META-INF/LICENSE`・`META-INF/NOTICE`・`META-INF/licenses/Apache-2.0.txt`・`EPL-2.0.txt`・`MIT.txt` がある |
| release.yml の守りのステップ（手元で本文を動かす） | main の履歴の上 → 0、main の外のコミット → 1、版の一致 v0.1.0 → 0、版の違い v0.1.1 → 1、同じタグの Release あり → 1、なし → 0（`build/bt-evidence/release-sim/`） |
| release.yml の権限と Actions | 既定 `contents: read`、`draft` のジョブだけ `contents: write`。`draft` はソースの取得・Gradle・キャッシュを使わず、`download-artifact` と `gh` だけ。Actions はすべてコミットの SHA で固定 |

## 8. 3 OS の CI（参考の証跡）

`gh run view 46225211687`（`654ca25` の push で動いた `CI`）：

| ジョブ | 時間 | テスト（`gh run download` の報告） |
|---|---|---|
| check (ubuntu-24.04) | 2 分 34 秒 | 579 件、飛ばし 0（cloc の実物との比較を含む） |
| check (windows-2025) | 2 分 10 秒 | 579 件、飛ばし 5（POSIX の権限 3・名前付きパイプ 1・`FSA_CLOC_LIVE=false` 1。どれも理由つき） |
| check (macos-15) | 3 分 25 秒 | 579 件、飛ばし 1（`FSA_CLOC_LIVE=false`） |

end-to-end のテストの1件あたりの最長は、ubuntu 2.73 秒・macos 2.36 秒・windows 1.85 秒（`AllocationEndToEndTest`）。`AnalyzeEndToEndTest` の 10 件の合計は 0.66〜0.86 秒（Spring の起動は同じテストのクラスの中で使い回される）。報告は `build/bt-evidence/ci-reports/`。

## 9. 失敗

ビルドとテストのコマンドの失敗：**なし**。

段階をまたぐ確かめの指摘（Step 10、`cross-unit-traceability.md`）：`aidlc engine sensor-traceability --stage build-and-test` が `pass: false`。u1 の `code-generation/traceability.json` の NFR5.5 の target が、u4 で置き換えて消えた `src/main/java/cherry/fsa/definition/YamlDefinitionLoader.java` を指したままのため、NFR5 が「作られていない」と判定された。振る舞い（YAML のタグを入力の誤りにする）は `DefaultDefinitionLoader`・`SafeDocuments` が持ち、`SafeDocumentsTest.rejectsTagsAnywhere`・`DefaultDefinitionLoaderTest.yamlWithTagsAliasesOrSyntaxErrorsIsRejected`・`AnalyzeEndToEndTest.yamlWithTagsExitsOne` が通っている。記録の食い違いで、コードの欠けではない。直しは Code Generation（u1）の成果物の変更のため、この段階では直さず、承認の場で示す。
