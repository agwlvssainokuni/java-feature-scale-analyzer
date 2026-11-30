# Test Results — report --help の説明の修正と依存の更新（v0.1.5）

実行：2026-11-30、macOS（Apple M2）、JDK 25。

- 1 回目：コミット `e9942fe`（`main`、Code Generation の 1 回目の承認の後）。下の表の値は、2 回目でも同じだった。
- 2 回目：コミット `d94cdd8`（Windows の CI の失敗を受けて Code Generation に戻り、回帰のテストを直した後）。`./gradlew check --rerun-tasks` で、すべてのタスクを実行し直した。

## Windows の CI の失敗（1 回目の push の後）

- 1 回目の push（`6ca094f`）の CI（run 46435331893）で、Windows だけ `ReportCommandTest#helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir` が失敗した。macOS・Linux は成功した。
- 原因：picocli が Windows で色付け（ANSI）を有効にし、オプションの行が制御文字で始まったため、テストが `--output-dir` の行を見つけられなかった。ツール本体の説明の文は正しかった。
- 対応：ご本人の判断で Code Generation に戻り、テストの側で制御文字を取り除いてから行を探すように直した（Step 13、コミット `340e469`）。Windows で通るかは、2 回目の push の後の CI で確かめる（Deployment Execution）。

## ビルド

| 命令 | 結果 |
|---|---|
| `./gradlew check`（2 回目は `--rerun-tasks`） | 成功（終了コード 0）。`BUILD SUCCESSFUL`。コンパイル（Error Prone）、`spotlessCheck`、`test`、`jacocoTestCoverageVerification`、`checkRuntimeDependencyAllowlist`、`checkNotice`、`bootJarTest` を含む |
| `./gradlew bootJar` | 成功（`check` に含まれる）。`build/libs/feature-scale-analyzer-0.1.5.jar` |

## テスト

| 命令 | 合計 | 通過 | 失敗 | スキップ |
|---|---|---|---|---|
| `./gradlew check` の `test` | 631 | 631 | 0 | 0 |
| `./gradlew check` の `bootJarTest` | 10 | 10 | 0 | 0 |
| `./gradlew test --tests 'cherry.fsa.cli.ReportCommandTest'`（この作業の範囲） | 13 | 13 | 0 | 0 |
| `./gradlew checkRuntimeDependencyAllowlist checkNotice bootJarTest --rerun-tasks`（依存の更新の確かめ） | — | 成功（終了コード 0） | — | — |

- 回帰のテスト `ReportCommandTest#helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir` は、直す前のコードで失敗し（Code Generation の Step 2 で記録）、直した後に通った。Step 13 で行の探し方を直した後も、説明の文を元に戻すと失敗することを確かめた。色付けを有効にした出力でも説明を読めることを、手元で確かめた（`code-summary.md`）。
- 変更の前の `./gradlew check` は test 630 件（Code Generation の Step 1）。1 件増えて、ほかは通ったまま。

## カバレッジ

`./gradlew check` の JaCoCo（`build/reports/jacoco/test/jacocoTestReport.xml`、全体のテスト）：

| 指標 | 値 |
|---|---|
| 行 | 7668 / 8257 = 92.87%（下限 80%、変更の前と同じ） |
| 分岐 | 3212 / 3870 = 83.0% |

## そのほかの確かめ

| 確かめ | 結果 |
|---|---|
| `java -jar build/libs/feature-scale-analyzer-0.1.5.jar --version` | `fsa 0.1.5` |
| `report --help` の `--output-dir` | `出力先（既定：--run-dir の親のディレクトリ）` |
| JAR の `BOOT-INF/lib` | `guava-33.8.0-jre.jar`・`error_prone_annotations-2.52.0.jar`。commons-lang3 は無い |
| `./gradlew buildEnvironment` | ビルドスクリプトのクラスパスの commons-lang3 は 3.22.0 |
| 固定した入力での 0.1.4 と 0.1.5 の比べ（FR3.5・NFR3） | Code Generation の Step 9 で実施。版と開始時刻のほかは 19 ファイルが一致（`code-summary.md`） |

## Target Verification Matrix

`build-and-test-summary.md` の行列と同じ。最終の判定は次のとおり。

| Target ID | Verdict |
|---|---|
| T-01 行カバレッジ 80% | Met |
| T-02 回帰のテスト | Met |
| T-03 既存のテストが通ったまま | Met |
| T-04 3 つの OS の CI（取り込みの前） | N/A |
| T-05 ライセンス（NFR1） | Met |
| T-06 ネットワークへ接続しない（NFR2） | Met |
| T-07 解析の結果が変わらない（NFR3） | Met |
| T-08 品質の関門（NFR4） | Met |

失敗した命令はない。Loop-Back は起きていない。
