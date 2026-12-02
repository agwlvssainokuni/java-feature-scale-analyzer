# Test Results — JSpecify と NullAway の組み込み（v0.1.6）

上流：`construction/code-generation/unit-test-instructions.md`、`construction/code-generation/code-summary.md`、`build-instructions.md`。

実行した所：手元の macOS（Java 25 の toolchain）、2026-12-03、コミット `81a2ddf`（R-01 の直し `eb5e874` を含む）。各命令は `--rerun-tasks` を付けて、キャッシュに頼らずに実行した。

## ビルド

| 命令 | 終了コード | 結果 |
|---|---|---|
| `./gradlew compileJava compileTestJava bootJar` | 0 | 成功。`-Werror` のまま警告なし（JSpecify は `compileOnly` で、テストのコンパイルでも注釈の型の警告は出ない） |

## テストの命令（`unit-test-instructions.md` の命令を 1 回ずつ）

| 命令 | 終了コード | 結果 |
|---|---|---|
| `./gradlew nullAwayCanary` | 0 | 通過。違反のサンプルが NullAway の誤りでコンパイルに失敗することを確かめた |
| `./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'` | 0 | 通過（`everyMainPackageIsNullMarked` と `coreAndAllocationArePureJava` を含む） |
| `./gradlew test --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.app.*'` | 0 | 通過。1 回目は zsh がパターンを引用符なしで展開しようとして `no matches found` で終了コード 1 になった（命令の書き方の誤りで、テストは動いていない）。引用符で囲んで実行し直して通った |
| `./gradlew checkRuntimeDependencyAllowlist checkNotice bootJarTest` | 0 | 通過。許可した一覧・NOTICE・JAR の中身は変わらない |
| `./gradlew check` | 0 | 通過 |

## 件数とカバレッジ（`./gradlew check`）

| 項目 | 変更の前（0.1.5） | 変更の後 |
|---|---|---|
| `test` | 631 件 | 634 件（失敗 0・エラー 0・飛ばし 0）。増えた 3 件は Code Generation の Step 2 の 2 件と、レビュー R-01 の直しの `everyMainPackageIsNullMarked` 1 件 |
| `bootJarTest` | 10 件 | 10 件 |
| 行カバレッジ（JaCoCo） | 92.87%（7,668 / 8,257） | 92.85%（7,686 / 8,278） |

全体のテストのカバレッジの報告：`build/reports/jacoco/test/jacocoTestReport.xml`。

## 手順で確かめたもの（Code Generation の記録）

- 固定した入力（タグ `v0.1.5` のソース）での 0.1.5 と 0.1.6 の出力の比べ：ツールの版と開始時刻のほかは一致。`--help`・`--version` と誤りの 10 通りの起動で、出力と終了コードが一致（`code-summary.md` の Step 12）。
- NFR5：`./gradlew clean check --no-build-cache` の中央値が 33.37 秒から 39.64 秒（1.19 倍）（`code-summary.md` の NFR5）。
- NullAway の設定を外す・WARN に下げると `check` が失敗すること（Step 9）、`core` に Spring への依存を足すと ArchUnit の規則が失敗すること（Step 4）、`everyMainPackageIsNullMarked` が注釈の名前を変えると失敗すること（R-01 の直し）を、手元で一度ずつ確かめて元に戻した。

## 失敗

なし。

## 3 つの OS の CI

2026-12-03 にご本人が push した `81a2ddf` の CI（run 46923433552）は、check（ubuntu-24.04・macos-15・windows-2025）と dependency-submission がすべて成功した。Windows と Linux でも `nullAwayCanary` を含む `./gradlew check` が通った（レビューの R-02 の実証）。タグを付ける前に、Deployment の段階で最終のコミットの CI をもう一度確かめる。
