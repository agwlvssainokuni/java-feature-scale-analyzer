# Build and Test Summary — 型の解決の不具合の修正（v0.1.1）

スコープ bugfix・深さ Minimal・テスト戦略 Minimal・brownfield。対象：`main` の `31998a4`（push 済み）。

## 全体の結果

- **成功**：失敗したコマンドはなく、当てはまる目標 24 件はすべて `Met`、CI の取り込み前の確かめ 1 件は計画に CI Pipeline がないため `N/A` です（失敗の判定（Failure predicate）に当たるものはありません）。
- ビルド：`./gradlew clean check` が BUILD SUCCESSFUL（終了コード 0）。`test` 589 件・`bootJarTest` 10 件、失敗 0。行カバレッジ 92.69%（下限 80%）。
- 3 つの OS の CI：実行 `46238703728`（`31998a4`）の `check` 3 つ（ubuntu-24.04・macos-15・windows-2025）と `dependency-submission` がすべて success、`reports-<OS>` の成果物あり。Dependabot の開いている警告 0 件。
- NFR1：自己計測で `Symbol resolution not configured` 0 回、ANALYZE 6,009.64 ＞ REPORT 3,186.62、UNREACHED 12.6%（直す前 62.3%）。
- 性能（NFR4）：mall＋apollo の analyze 11.89 秒・11.20 秒（基準 18.35 秒・10 分）、ヒープの最大 943 MB（基準 2,248 MB）。未解決の呼び出し 5,537 → 5,073 件（RESOLVER_ERROR 575 → 118）。
- 再現性（NFR5）：自己計測の `result/` がコミット済みのサンプルと runId を除いて一致。
- FR5.5：`samples/` に手元の PC のパス・ユーザー名 0 件。

## 前提

`build-instructions.md` の 1（Java 25、同梱の Gradle Wrapper 9.9.2、環境変数・サービスは不要）。

## テストの種類（作ったもの）

| 種類 | ファイル | 理由 |
|---|---|---|
| ビルドの手順 | `build-instructions.md` | いつも作る |
| 単体・回帰のテスト | Code Generation の `unit-test-instructions.md`（この段階で実行） | Minimal はこの段階で追加の単体テストの手順を作らない |
| 性能 | `performance-test-instructions.md` | NFR4 に測れる性能の目標があり、performance-validation が SKIP のため、この段階が持つ |
| セキュリティ | `security-test-instructions.md` | NFR3（通信しない）と FR5.5（公開するサンプルの中身）を確かめるため（Minimal でも状況に応じて作ってよい） |
| 結合のテスト | 作らない | テスト戦略が Minimal。end-to-end のテスト（`CallGraphEndToEndTest` など）は `./gradlew check` に入っている |

## カバレッジの期待

- プロジェクト全体：JaCoCo の行カバレッジ 80% 以上（team.md。`./gradlew check` の `jacocoTestCoverageVerification`）。結果 92.69%。
- Unit：この作業は Unit に分けていない（units-generation は SKIP）。Unit ごとのカバレッジの目標はありません。

## Target Verification Matrix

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

判定の数：Met 24・Not Met 0・Unverified 0・N/A 1。

## 準備の状態

| 項目 | 状態 |
|---|---|
| build-ready | はい（手元と 3 つの OS の CI で `./gradlew check` が通る） |
| test-ready | はい（全テスト・回帰のテスト・性能・自己計測・セキュリティの確かめが通る） |
| deployment-ready | はい（`feature-scale-analyzer-0.1.1.jar` ができ、`fsa 0.1.1`。タグ `v0.1.1` とリリースは deployment-pipeline・deployment-execution とご本人の手で行う） |

## 分かっている限りのことと残り

- サンプルの計測のし直しの手順は macOS でだけ動かしました（Windows・Linux の手で動かす手順は未確認。サンプルの README にそう書いてあります。3 つの OS の CI は `./gradlew check` を確かめるもので、サンプルの手順は動かしません）。
- `TypeResolution` の「すでに別の SymbolResolver が付いている構文木を見つけたら止まる」分岐はテストで通っていません（code-summary に記録済み）。
- 性能の測定のスクリプト（`build/perf/run-perf.sh`）は `build/` の下に作り直したもので、リポジトリには入っていません。`./gradlew clean` で消えます。
- タグ・push・GitHub の設定は、この段階では何もしていません。
