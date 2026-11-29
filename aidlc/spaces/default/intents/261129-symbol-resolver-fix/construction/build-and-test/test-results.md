# Test Results — 型の解決の不具合の修正（v0.1.1）

実行日：2026-11-29（UTC 07:36〜07:42）。対象：`main` の `31998a4`（push 済み）。機械：Apple M2・16 GB、macOS、Temurin 25.0.5。証拠のファイルは `build/bt-evidence/` と `build/perf/results/` の下（Git には入らず、`./gradlew clean` で消えます）。

結果：**すべてのコマンドが通り、当てはまる目標はすべて Met です。**

## 1. ビルドと全体のテスト

| コマンド | 終了コード | 結果 |
|---|---|---|
| `./gradlew clean check` | 0 | `BUILD SUCCESSFUL in 30s`。Spotless（`spotlessJavaCheck`・`spotlessFixtureJavaCheck`）・Error Prone（`compileJava`）・`checkRuntimeDependencyAllowlist`・`checkNotice`・`test`・`bootJarTest`・`jacocoTestCoverageVerification` がすべて通った（`build/bt-evidence/clean-check.log`） |
| `./gradlew -q printVersion` | 0 | `0.1.1` |
| `java -jar build/libs/feature-scale-analyzer-0.1.1.jar --version` | 0 | `fsa 0.1.1`。JAR の SHA-256 `0076b07b11fbc6a5a970d96af456ff27a86ac389d51196da5a63d8687d5c7f52` |

テストの件数（`build/test-results/` の JUnit XML から）：

| タスク | 合計 | 通過 | 失敗 | エラー | スキップ |
|---|---:|---:|---:|---:|---:|
| `test` | 589 | 589 | 0 | 0 | 0 |
| `bootJarTest` | 10 | 10 | 0 | 0 | 0 |

カバレッジ（JaCoCo、`build/reports/jacoco/test/jacocoTestReport.xml`、`./gradlew clean check` の 1 回の全体の実行）：

| 指標 | 値 | 下限 |
|---|---|---|
| 行（LINE） | **92.69%**（7,580 / 8,178） | 80%（`build.gradle.kts` の `jacocoTestCoverageVerification`、プロジェクト全体） |
| 分岐（BRANCH） | 82.29%（3,131 / 3,805） | なし（参考） |
| メソッド | 96.26%（1,158 / 1,203） | なし（参考） |

## 2. この作業のテストのコマンド（`unit-test-instructions.md`、それぞれ 1 回）

| コマンド | 終了コード | 結果 |
|---|---|---|
| `./gradlew test --tests 'cherry.fsa.callgraph.*'` | 0 | 83 件・失敗 0・スキップ 0。再発を防ぐテスト `RecordAndLambdaResolutionTest`（9 件）を含む（`build/bt-evidence/unit-callgraph.log`） |
| `./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'` | 0 | 14 件・失敗 0。`onlyTypeResolutionAttachesASymbolResolver` を含む（`build/bt-evidence/unit-arch.log`） |
| `./gradlew check` | 0 | 1 の `./gradlew clean check` で実行済み（同じ検証コマンドなので繰り返していない） |

## 3. 3 つの OS の CI（GitHub Actions）

実行 `46238703728`（CI、push、`31998a4e972cbf82f8011775f93cacd22fee8616`）を `gh run watch 46238703728 --exit-status` で待った（終了コード 0。`build/bt-evidence/ci-watch.log`・`ci-run.json`）。

| ジョブ | 結果 | 開始〜終了（UTC） |
|---|---|---|
| `check (ubuntu-24.04)` | success | 07:35:33〜07:37:16 |
| `check (macos-15)` | success | 07:35:34〜07:37:17 |
| `check (windows-2025)` | success | 07:35:34〜07:37:59 |
| `dependency-submission` | success | 07:35:34〜07:36:26（再実行なし） |

成果物：`reports-ubuntu-24.04`（1,394,445 B）・`reports-macos-15`（1,398,642 B）・`reports-windows-2025`（1,402,883 B）・`dependency-graph_ci-dependency-submission.json`。どれも期限切れでない（`build/bt-evidence/ci-artifacts.tsv`）。

Dependabot の開いている警告：**0 件**（`gh api 'repos/{owner}/{repo}/dependabot/alerts?state=open' --jq length`。`build/bt-evidence/dependabot-open.txt`）。

## 4. 性能とメモリ（公開 OSS、NFR4）

手順：`performance-test-instructions.md`。入力：`macrozheng/mall`（`dcaa93b…`）＋`apolloconfig/apollo`（`19ae732…`）、前回と同じコミット（取り直した）。1,044 ファイル・18,303 メソッド・142,971 行（code 103,064・comment 14,745・blank 25,162。前回と同じ）、エントリポイント 456 機能、依存 JAR 36 本、`-Xmx4g`。

| 実行 | 経過時間 | 区間 | ヒープの最大（GC の前） | 常駐メモリの最大 | 終了コード | 前回（guava の作業） |
|---|---|---|---|---|---|---|
| suggest | 4.39 秒 | — | 582 MB | 886 MiB | 0 | 7.65 秒・562 MB |
| analyze1 | **11.89 秒** | ① 4.46・② 6.05・③ 1.40 秒 | **943 MB** | 1,239 MiB | 0 | 12.23 秒・1,229 MB |
| report | 2.52 秒 | — | 332 MB | 673 MiB | 0 | 2.75 秒・332 MB |
| analyze2 | **11.20 秒** | ① 4.40・② 5.71・③ 1.11 秒 | **933 MB** | 1,262 MiB | 0 | 11.46 秒・1,499 MB |

- 基準との比べ：analyze は 2 回とも 10 分以内（NFR4（a））。経過時間は最大 11.89 秒で 18.35 秒（12.23 × 1.5）以内（NFR4（b））。ヒープの最大は最大 943 MB で 2,248 MB（1,499 × 1.5）以内（NFR4（c））。基準を超えていないため、追加の測定は要りませんでした。
- 型の解決が増えても、時間は前回とほぼ同じでした（②の区間 6.05・5.71 秒。前回 6.02・5.71 秒）。
- 標準エラーはどの実行も空（0 バイト）。前の測り方の補足：最初に動かした回はスクリプトの書き方の誤りで `/usr/bin/time` の出力が `.stderr` に入っていたため、出力先を分けるようにスクリプトを直し（この段階の中の直し）、結果のディレクトリを消して測り直しました。上の表は測り直した値です。最初の回の値（analyze1 11.35 秒、ヒープの最大 1,032・1,037 MB、終了コードはすべて 0）も基準の内側でした。
- analyze1 と analyze2 の `result/` は runId を除いて一致しました（NFR5 の参考）。

未解決の呼び出し（`intermediate/unresolved.jsonl`）：

| 理由 | 直す前（前の作業、0.1.0） | 直した後（0.1.1） | 差 |
|---|---:|---:|---:|
| NOT_IN_SOURCE | 3,494 | 3,498 | +4 |
| RECEIVER_UNKNOWN | 903 | 893 | −10 |
| RESOLVER_ERROR | 575 | **118** | −457 |
| NO_IMPLEMENTATION | 501 | 501 | 0 |
| AMBIGUOUS | 60 | 59 | −1 |
| DYNAMIC | 4 | 4 | 0 |
| **合計** | **5,537** | **5,073** | **−464** |

- 呼び出し箇所 18,310 → 18,397（+87。ラムダの本体などの呼び出しが解決されて数えられるようになったとみられる）。明細 `result/shares.jsonl` 42,720 → 42,942 件。総量の整合 OK（code 103,064・comment 14,745・blank 25,162）。
- 結果のファイル：`build/perf/results/<段階>.time`・`.gc.log`・`.stdout`・`.stderr`、`exit-codes.txt`、`out1/`・`out2/`。解析した OSS の作業ツリーは mall・apollo とも `git status --porcelain` が 0 行。

## 5. このプロジェクト自身の計測（NFR1・NFR5）とセキュリティ（NFR3・FR5.5）

### 5.1 自己計測（NFR1）

`build/self-analysis-cp/` に同梱の依存 JAR 36 本を取り出し、`java -jar build/libs/feature-scale-analyzer-0.1.1.jar analyze --config samples/self-analysis/fsa.yaml --output-dir build/bt-self --verbose` を実行（終了コード 0、4.08 秒、最大 RSS 約 660 MiB、実行ID `20261129T073754Z-5709ee1f`。ログ `build/bt-evidence/self-verbose.stdout`・`.stderr`（1,684 行））。

| 基準 | 値 | 判定 |
|---|---|---|
| (1) `Symbol resolution not configured` がログに 0 回 | 標準出力 0 回・標準エラー 0 回 | 満たす |
| (2) ANALYZE の code ＞ REPORT の code | 6,009.64 ＞ 3,186.62 | 満たす |
| (3) UNREACHED の code の割合 ＜ 62% | 1,859.05 / 14,748 = **12.6%** | 満たす |

その他：SUGGEST_ENTRYPOINTS 2,352.68、基盤・共通枠 1,340.00、UNATTRIBUTED・UNPARSED 0、総量の整合 OK（code 14,748・comment 6,153・blank 1,664）。未解決の呼び出し 91 件（RESOLVER_ERROR 36・NOT_IN_SOURCE 20・RECEIVER_UNKNOWN 16・AMBIGUOUS 15・NO_IMPLEMENTATION 4）。サンプルの README の値と同じです。

### 5.2 サンプルとの一致（NFR5）

runId とリポジトリのルートの絶対パス（→ `<repo>`）を置き換えて、コミット済みのサンプル `samples/self-analysis/output/20261129T072919Z-33e18138/` と比べました（`build/bt-evidence/repro/`）。

- `result/` の 8 ファイル：**すべて一致**（`diff -rq` の終了コード 0）。
- `intermediate/` は `run.json` 以外の 9 ファイルが一致。`run.json` と `report.md` の違いは開始時刻と出力先（`outputDir` の値 `<repo>/build/bt-self` ⇔ `<repo>/samples/self-analysis/output`、出どころ `argument` ⇔ `config`）だけで、出力先を変えたことによる正しい違いです。
- 通信を禁じた sandbox の中での実行（5.3）の `result/` も、runId を除いてサンプルと一致しました。

### 5.3 通信しない（NFR3）

| 確かめ | 結果 |
|---|---|
| ArchUnit の規則（`ArchitectureRulesTest`、14 件） | すべて通過（2）。通信の禁止の規則はこの作業で変えていない |
| 通信を禁じた sandbox（`(deny network*)`） | 対照の `curl` は終了コード 6 で失敗。自己計測の `analyze` は終了コード 0、標準エラーは空、総量の整合 OK（`build/bt-evidence/sandbox/`） |

### 5.4 サンプルに手元の PC の情報がない（FR5.5）

`grep -rniF` で `samples/` を探した結果（`build/bt-evidence/privacy-grep.txt`）：

| 探した文字列 | 件数 |
|---|---:|
| `/Users/` | 0 |
| `/home/` | 0 |
| `C:\Users`・`C:\\Users`・`C:/Users` | 0・0・0 |
| OS のユーザー名 | 0 |
| `/private/` | 0 |
| `/var/folders` | 0 |

`git status --porcelain samples` は 0 行（この段階でサンプルは書き換えていない）。

## 6. Target Verification Matrix（確定）

`build-and-test-summary.md` の `## Target Verification Matrix` と同じ内容です。

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
|---|---|---|---|---|---|---|
| TC-REGRESSION | code-generation-plan.md `## Testing Contract`（scope_floor） | 不具合を狙った回帰のテストがある | `RecordAndLambdaResolutionTest` 9 件が通過（直す前に 7 件が失敗したことは code-summary の「直す前の失敗」） | 2・`build/bt-evidence/unit-callgraph.log` | build-and-test | Met |
| TC-SUITE-GREEN | 同（scope_floor）、org.md の Testing Posture（bugfix） | 既存のテストが通ったまま | `test` 589・`bootJarTest` 10、失敗 0 | 1・`build/bt-evidence/clean-check.log` | build-and-test | Met |
| TC-MINIMAL | 同（strategy_volume） | 要件ごとに 1 つの確かめ・部品ごとに 1 つ以上の正常系のテスト | FR1〜FR5・NFR1〜NFR5 のすべてに確かめがある（`cross-unit-traceability.md`、この表の各行） | `cross-unit-traceability.md` | build-and-test | Met |
| TEAM-COV-LINE80 | team.md の Testing Posture（カバレッジ） | JaCoCo の行カバレッジ ≥ 80%（プロジェクト全体） | 92.69%（7,580 / 8,178） | `./gradlew clean check`（終了コード 0）・`build/reports/jacoco/test/jacocoTestReport.xml` | build-and-test | Met |
| TEAM-CI-BEFORE-MERGE | team.md の Testing Posture（CI） | 取り込む前に CI でテストを実行する | 計画に CI Pipeline がない（`ci-pipeline` は SKIP）。参考：既存の CI の実行 `46238703728` は 3 OS とも success | 3 | ci-pipeline | N/A（the plan runs no CI Pipeline） |
| FR1.1 | requirements.md FR1.1 | 呼び出しグラフを作るあいだすべての構文木に SymbolResolver を付け、終わったら外す。2 回続けても残らない | `repeatedAnalysesGiveTheSameGraphAndLeaveNoResolverOnTheTrees` ほかが通過 | 2 | build-and-test | Met |
| FR1.3 | requirements.md FR1.3 | 設計の規則を書き直し、規則を消すだけにしない | `onlyTypeResolutionAttachesASymbolResolver` が通過 | 2・`build/bt-evidence/unit-arch.log` | build-and-test | Met |
| FR1.4 | requirements.md FR1.4 | 解決の途中の例外で内部エラーにならず、`RESOLVER_ERROR` が 1 件記録される | `failuresInsideResolutionAreResolverErrorsNotInternalErrors` が通過 | 2 | build-and-test | Met |
| FR2.1 | requirements.md FR2.1 | record の読み出し・compact constructor・record の読み出しを引数にする呼び出し・入れ子の型・ラムダや stream の JDK の呼び出しが解決される | 対応する 5 件のテストが通過 | 2 | build-and-test | Met |
| FR2.2 | requirements.md FR2.2 | 直す前のコードで FR2.1 のテストが失敗する | 直す前に 81 件中、新しい 7 件だけが失敗（Code Generation で確かめた記録） | `construction/code-generation/code-summary.md`「直す前の失敗」 | code-generation | Met |
| FR2.3 | requirements.md FR2.3 | 2 回続けた解析の結果が同じ | テストが通過。OSS の analyze1・analyze2 の `result/` も一致 | 2・4 | build-and-test | Met |
| FR3 | requirements.md FR3.1・FR3.2 | 症状を期待値にしていたテストだけを直す | 直したのは 1 件（理由をコメントと code-summary に記録）。全体のテストが通過 | code-summary「変えた既存のテストの期待値」・1 | build-and-test | Met |
| FR4 | requirements.md FR4 | `printVersion` が `0.1.1`、JAR ができ `--version` が `fsa 0.1.1` | `0.1.1`・`feature-scale-analyzer-0.1.1.jar`・`fsa 0.1.1`。`bootJarTest` 10 件通過 | 1 | build-and-test | Met |
| FR5.4 | requirements.md FR5.4 | `samples/**` が Spotless・解析の対象に入らない | `spotlessCheck` が通過（対象は `src/**`）。自己計測の対象 150 ファイルに `samples/**` は入らない（`exclude`） | 1・5.1 | build-and-test | Met |
| FR5.5 | requirements.md FR5.5 | `samples/` に手元の PC のパスとユーザー名が 0 件 | すべて 0 件 | 5.4・`build/bt-evidence/privacy-grep.txt` | build-and-test | Met |
| NFR1-1 | requirements.md NFR1 (1) | `Symbol resolution not configured` がログに 0 回 | 0 回 | 5.1・`build/bt-evidence/self-verbose.*` | build-and-test | Met |
| NFR1-2 | requirements.md NFR1 (2) | ANALYZE の code ＞ REPORT の code | 6,009.64 ＞ 3,186.62 | 5.1 | build-and-test | Met |
| NFR1-3 | requirements.md NFR1 (3) | UNREACHED の code の割合 ＜ 62% | 12.6% | 5.1 | build-and-test | Met |
| NFR2 | requirements.md NFR2 | `./gradlew check` が 3 つの OS の CI で通る（基準は下げない） | 手元 BUILD SUCCESSFUL。CI `46238703728` の ubuntu-24.04・macos-15・windows-2025 が success、`reports-<OS>` の成果物あり | 1・3 | build-and-test | Met |
| NFR3 | requirements.md NFR3 | 通信しない・読み込むものを変えない | ArchUnit の規則が通過。sandbox の中で analyze が終了コード 0 | 5.3 | build-and-test | Met |
| NFR4-a | requirements.md NFR4 | mall＋apollo の analyze が 10 分以内（`-Xmx4g`） | 11.89 秒・11.20 秒 | 4・`build/perf/results/analyze{1,2}.time` | build-and-test | Met |
| NFR4-b | requirements.md NFR4 | 経過時間 ≤ 18.35 秒（12.23 秒 × 1.5） | 最大 11.89 秒 | 4・`build/perf/results/analyze{1,2}.time` | build-and-test | Met |
| NFR4-c | requirements.md NFR4 | ヒープの最大 ≤ 2,248 MB（1,499 MB × 1.5） | 最大 943 MB | 4・`build/perf/results/analyze{1,2}.gc.log` | build-and-test | Met |
| NFR5 | requirements.md NFR5 | 同じ入力で 2 回解析し、runId と日時を除いて出力が一致する | 自己計測の `result/` がサンプルと一致。OSS の analyze1・analyze2 も一致 | 5.2・4・`build/bt-evidence/repro/` | build-and-test | Met |
| SEC-DEPENDABOT | security-test-instructions.md 4 | Dependabot の開いている警告 0 件 | 0 件 | 3・`build/bt-evidence/dependabot-open.txt` | build-and-test | Met |

## 7. 失敗とこの段階の中の直し

- 失敗したコマンドはありません。Loop-back もしていません。
- この段階の中の直し（1 回）：性能の測定のスクリプト `build/perf/run-perf.sh`（`build/` の下、リポジトリの外）で、`/usr/bin/time` の出力と java の標準エラーが同じファイルに入っていたのを分けました。ツールのソース・テスト・期待値・基準は何も変えていません。
