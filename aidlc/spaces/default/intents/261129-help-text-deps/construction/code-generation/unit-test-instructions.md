# Unit Test Instructions — report --help の説明の修正と依存の更新

計画は `code-generation-plan.md` です。テストは次の決まりに従います。

- **team.md の Testing Posture（custom）：** この作業には按分の規則と総量の整合の変更がないため、実装の後にその層のテストを書く側に当たります。ただし設計書 19 章の約束どおり、不具合（`--help` の説明）の再発を防ぐテストは先に書き、直す前のコードで失敗することを確かめます。
- **テスト戦略：** Minimal（要件ごとに 1 つの確かめ）。
- **bugfix の決まり：** 狙いを絞った回帰のテストを足し、既存のテストは通ったままにします。

## テストの道具と設定

既存のまま使います（JUnit Jupiter・AssertJ・ArchUnit・JaCoCo、Gradle の `test` タスク）。新しい道具は入れません。

## この作業のテストの実行のしかた

`--help` の回帰のテストと、report のコマンドのテスト（FR1）：

```bash
./gradlew test --tests 'cherry.fsa.cli.ReportCommandTest'
```

依存の更新の確かめ（FR3・FR4。許可した一覧、NOTICE、配布する JAR の中身）：

```bash
./gradlew checkRuntimeDependencyAllowlist checkNotice bootJarTest
```

全体の確かめ（この作業の完了の確認に使う検証コマンド）：

```bash
./gradlew check
```

## 要件とテストの対応

| 要件 | 確かめ |
|---|---|
| FR1.1・FR1.3 | `ReportCommandTest` に足す回帰のテスト（`--output-dir` の説明が「`--run-dir`」と「親」を含み、「元の実行と同じ出力先」を含まない） |
| FR1.2 | 既存の `ReportCommandTest#mergeKeepsTheScopeOfTheSourceRunAndDefaultsTheOutputToItsParent`（変えない） |
| FR3.2〜FR3.4・NFR1 | `checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`（`BootJarContentsTest`） |
| FR3.5・NFR3 | 計画の Step 9（固定した入力での 0.1.4 と 0.1.5 の出力の比べ。テストのコードではなく手順で確かめ、結果を `code-summary.md` に書く） |
| FR4.3 | `bootJarTest`（JAR に commons-lang3 が入っていない） |
| NFR2 | 既存の `ArchitectureRulesTest`（`./gradlew check` に含まれる） |
| FR6.2・FR6.3（Step 12） | テストのコードではなく、文字列の検索で確かめる：`git grep -n 20261129T134614Z-7ed5aec3 -- ':!aidlc'` が何も見つけないこと、ガイドが引くサンプルの値が `samples/self-analysis/output/20261130T130149Z-f318c259/` の出力と一致すること |

## 3 つの OS での確かめ（Step 13）

回帰のテストは、ヘルプの出力の色付けの制御文字（ANSI のエスケープ）や行の頭の字下げに左右されないように書きます。手元（macOS）では上の命令で確かめ、Windows と Linux では push の後の GitHub Actions の CI（`./gradlew check`）で確かめます。

## 期待するカバレッジ

行カバレッジ 80% 以上（JaCoCo、`./gradlew check` の `jacocoTestCoverageVerification`）。プロジェクト全体の下限で、全体のテストで Build and Test が確かめます。下げたり外したりしません。

## モックとテストのデータ

- 回帰のテストは、既存の `ReportCommandTest` の `run(...)` と出力の取り込み（`out`）をそのまま使います。モックは使いません。
- 固定した入力の比べ（Step 9）は、タグ `v0.1.4` のソースを `build/compare-v014/` の下に取り出して使います。作業ツリーのファイルは変えません。
