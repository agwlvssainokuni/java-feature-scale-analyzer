# Cross-Unit Traceability — report --help の説明の修正と依存の更新（v0.1.5）

`aidlc engine sensor-traceability --stage build-and-test` の結果から書いた。この作業は Units に分けていないため、すべて Code Generation の段階で作った。

**判定：未達（FR7.1・FR7.2 が未作成）。** どちらも、push と 3 つの OS の CI の結果を待つ作業のため、計画で Deployment Execution の段階に回したもの（`code-generation-plan.md` の「この段階で扱わないもの」）。この段階の承認の場で示す。

| ID | 状態 | 段階 | 作ったファイル・理由 |
|---|---|---|---|
| FR1.1 | 作成 | code-generation | `src/main/java/cherry/fsa/cli/ReportCommand.java` |
| FR1.2 | 作成 | code-generation | `src/test/java/cherry/fsa/cli/ReportCommandTest.java` |
| FR1.3 | 作成 | code-generation | `src/test/java/cherry/fsa/cli/ReportCommandTest.java` |
| FR2.1 | 作成 | code-generation | `docs/report-guide.md` |
| FR3.1 | 作成 | code-generation | `gradle/libs.versions.toml` |
| FR3.2 | 作成 | code-generation | `gradle.lockfile` |
| FR3.3 | 作成 | code-generation | `gradle/runtime-dependency-allowlist.csv` |
| FR3.4 | 作成 | code-generation | `NOTICE` |
| FR3.5 | N/A | code-generation | テストのコードではなく手順で確かめた（固定した入力で 0.1.4 と 0.1.5 の出力が一致。`code-summary.md`） |
| FR3.6 | 作成 | code-generation | `samples/self-analysis/README.md` |
| FR4.1 | 作成 | code-generation | `gradle/libs.versions.toml` |
| FR4.2 | 作成 | code-generation | `gradle/libs.versions.toml` |
| FR4.3 | 作成 | code-generation | `src/test/java/cherry/fsa/packaging/BootJarContentsTest.java` |
| FR5.1 | 作成 | code-generation | `docs/spec/ja/18-tech-stack.md` |
| FR5.2 | 作成 | code-generation | `docs/spec/ja/19-development.md` |
| FR5.3 | 作成 | code-generation | `docs/spec/en/18-tech-stack.md` |
| FR5.4 | 作成 | code-generation | `docs/spec/ja/18-tech-stack.md` |
| FR6.1 | 作成 | code-generation | `build.gradle.kts` |
| FR6.2 | 作成 | code-generation | `README.md` |
| FR6.3 | 作成 | code-generation | `samples/self-analysis/README.md` |
| FR7.1 | **未作成** | deployment-execution（予定） | PR #3・#4 を閉じる。push と 3 つの OS の CI の結果を待つ |
| FR7.2 | **未作成** | deployment-execution（予定） | CI が失敗したときは閉じない。PR を閉じる段階で扱う |
| NFR1 | 作成 | code-generation | `gradle/runtime-dependency-allowlist.csv` |
| NFR2 | 作成 | code-generation | `src/test/java/cherry/fsa/ArchitectureRulesTest.java` |
| NFR3 | N/A | code-generation | FR3.5 と同じ手順で確かめた |
| NFR4 | 作成 | code-generation | `build.gradle.kts` |

ほかの Unit へ渡したまま作られていない ID（handed_off）はない。
