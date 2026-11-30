# Build and Test Summary — report --help の説明の修正と依存の更新（v0.1.5）

上流：`construction/code-generation/code-generation-plan.md`（Testing Contract）、`construction/code-generation/unit-test-instructions.md`、`construction/code-generation/code-summary.md`、`inception/requirements-analysis/requirements.md`（NFR1〜NFR4）。

## 全体の状態

- ビルド：成功（`./gradlew check`、終了コード 0）。手順は `build-instructions.md`。
- テスト：test 631 件・bootJarTest 10 件すべて通過。結果は `test-results.md`。
- テストの種類：テスト戦略は Minimal のため、追加のテストの手順（結合・性能・セキュリティ）は作らない。単体の回帰のテスト 1 件と、既存の全体のテスト、ビルドの確かめ（許可した一覧・NOTICE・JAR の中身）で確かめた。
- この計画には NFR Requirements・NFR Design の段階がなく、それらの成果物はない。測れる目標は、Testing Contract（team.md の Testing Posture と bugfix の決まり）と要件の NFR1〜NFR4 から取った。

## カバレッジの期待

- プロジェクト全体：行カバレッジ 80% 以上（JaCoCo、`jacocoTestCoverageVerification`）。全体のテストで確かめた：92.87%。
- この作業は Units に分けていないため、Unit ごとの目標はない。

## Target Verification Matrix

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
|---|---|---|---|---|---|---|
| T-01 | `code-generation-plan.md` の Testing Contract（team.md の Testing Posture：JaCoCo の行カバレッジ） | 行カバレッジ 80% 以上 | 92.87%（7668 / 8257） | `./gradlew check` の `jacocoTestCoverageVerification` と `build/reports/jacoco/test/jacocoTestReport.xml` | build-and-test | Met |
| T-02 | Testing Contract の scope_floor（bugfix：狙いを絞った回帰のテスト） | 直した不具合ごとに再発を防ぐテストがあり、直す前に失敗し直した後に通る | `helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir` が直す前に失敗、直した後に通過（Step 13 の後も、説明を元に戻すと失敗することを確かめた） | `code-summary.md` のテストの結果、`./gradlew test --tests 'cherry.fsa.cli.ReportCommandTest'`（13 件通過） | build-and-test | Met |
| T-03 | Testing Contract の scope_floor（既存のテストが通ったまま） | 既存のテストがすべて通る | test 631 件（変更の前 630 件 + 1）・bootJarTest 10 件、失敗 0 | `./gradlew check` | build-and-test | Met |
| T-04 | team.md の Testing Posture（3 つの OS の CI で通ってから取り込む） | macOS・Windows・Linux の CI で `./gradlew check` が通る | — | — | ci-pipeline | N/A（the plan runs no CI Pipeline。この bugfix の計画には CI Pipeline の段階がない。既存の GitHub Actions の CI は push の後に動き、その結果は Deployment の段階で確かめる） |
| T-05 | `requirements.md` NFR1（同梱するライブラリのライセンス） | 版を上げた同梱のライブラリが Apache License 2.0 と互換で、許可した一覧・NOTICE・JAR の中身が一致 | guava 33.8.0-jre・error_prone_annotations 2.52.0 はどちらも Apache-2.0。一覧・NOTICE・JAR が一致 | `checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`（`--rerun-tasks` で再実行し通過）、`code-summary.md` のライセンスの確かめ | build-and-test | Met |
| T-06 | `requirements.md` NFR2（実行中にネットワークへ接続しない） | ArchUnit の規則が通り、`networkCapable` の記録が正しい | `ArchitectureRulesTest` 通過。guava 33.8.0-jre にもネットワークの API が残ることを確かめ、記録はそのまま | `./gradlew check` の `test`、`gradle/runtime-dependency-allowlist.csv` | build-and-test | Met |
| T-07 | `requirements.md` NFR3（解析の結果・出力の形・オプションを変えない） | 固定した入力（タグ `v0.1.4` のソース）で 0.1.4 と 0.1.5 の出力が、実行ごとに違ってよい項目のほか一致 | 19 ファイルのうち、`toolVersion`・`startedAt` と report.md の版・開始時刻の行のほかは一致 | `code-summary.md` の固定した入力での比べ（Code Generation の Step 9） | build-and-test | Met |
| T-08 | `requirements.md` NFR4（品質の関門を弱めずに通す） | Spotless・Error Prone・JaCoCo 80%・ArchUnit・許可した一覧・NOTICE・`bootJarTest` が通り、閾値を変えていない | すべて通過。閾値と設定の変更はない（`build.gradle.kts` の変更は `version` だけ） | `./gradlew check`、`git diff 26bfe76..HEAD -- build.gradle.kts` | build-and-test | Met |

## 準備の状態

- ビルドの準備：できている（macOS で `./gradlew check` と `bootJar` が通る）。
- テストの準備：できている。
- 配布の準備：手元の確かめは済んでいる。push の後に 3 つの OS の CI が通ることを、Deployment の段階で確かめてからタグを付ける。

## Windows の CI の失敗への対応

1 回目の push の後の CI で、Windows だけ回帰のテストが失敗した（色付けの制御文字で行が見つからなかった。`test-results.md`）。Code Generation に戻ってテストを直し（Step 13）、手元で `./gradlew check --rerun-tasks` を実行し直して通った。上の行列の値は、2 回目の実行でも変わらない。T-04（3 つの OS の CI）は、この計画では対象外（N/A）のままとし、2 回目の push の後の CI の結果は Deployment Execution で確かめる。

## 残っている事項

- 要件の FR7.1・FR7.2（PR #3・#4 を閉じる）は、まだ行っていない。push と 3 つの OS の CI の結果を待つため、Deployment Execution の段階で行う（`cross-unit-traceability.md`）。
- 3 つの OS の CI（T-04）は push の後に動く。
- 作業用のファイル `build/compare-v014/` が残っている（git の対象外）。
