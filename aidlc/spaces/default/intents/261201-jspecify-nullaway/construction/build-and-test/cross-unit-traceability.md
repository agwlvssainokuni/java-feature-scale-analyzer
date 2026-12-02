# Cross-Unit Traceability — JSpecify と NullAway の組み込み（v0.1.6）

`aidlc engine sensor-traceability --stage build-and-test` の結果から書いた。この作業は Units に分けていないため、すべて Code Generation の段階で作った。

**判定：未達（FR5.2 が未作成）。** FR5.2（タグ `v0.1.6` を付けてリリースを公開する）は、push と 3 つの OS の CI の結果を待つため、計画で Deployment の段階に回したもの（`code-generation-plan.md` の「この段階で扱わないもの」）。この段階の承認の場で示す。

| ID | 状態 | 段階 | 作ったファイル・理由 |
|---|---|---|---|
| FR1.1 | 作成 | code-generation | `gradle/libs.versions.toml` |
| FR1.2 | 作成 | code-generation | `build.gradle.kts` |
| FR1.3 | 作成 | code-generation | `build.gradle.kts` |
| FR1.4 | 作成 | code-generation | `build.gradle.kts` |
| FR1.5 | 作成 | code-generation | `src/test/java/cherry/fsa/packaging/BootJarContentsTest.java` |
| FR1.6 | 作成 | code-generation | `src/nullawayCanary/java/cherry/fsa/canary/NullReturningSample.java` |
| FR2.1 | 作成 | code-generation | `build.gradle.kts` |
| FR2.2 | 作成 | code-generation | `src/main/java/cherry/fsa/core/package-info.java` |
| FR2.3 | 作成 | code-generation | `src/test/java/cherry/fsa/cli/SuggestEntrypointsCommandTest.java` |
| FR2.4 | 作成 | code-generation | `src/main/java/cherry/fsa/cli/package-info.java` |
| FR2.5 | 作成 | code-generation | `src/test/java/cherry/fsa/app/InputsEndToEndTest.java` |
| FR3.1 | 作成 | code-generation | `src/test/java/cherry/fsa/ArchitectureRulesTest.java` |
| FR4.1 | 作成 | code-generation | `docs/spec/ja/18-tech-stack.md` |
| FR4.2 | 作成 | code-generation | `docs/spec/ja/19-development.md` |
| FR4.3 | 作成 | code-generation | `docs/spec/en/19-development.md` |
| FR5.1 | 作成 | code-generation | `build.gradle.kts` |
| FR5.2 | **未作成** | deployment（予定） | タグ `v0.1.6` と Releases の公開。push と 3 つの OS の CI の結果を待つ |
| FR5.3 | 作成 | code-generation | `samples/self-analysis/README.md` |
| NFR1 | 作成 | code-generation | `src/test/java/cherry/fsa/app/InputsEndToEndTest.java` |
| NFR2 | 作成 | code-generation | `build.gradle.kts` |
| NFR3 | 作成 | code-generation | `src/test/java/cherry/fsa/packaging/BootJarContentsTest.java` |
| NFR4 | 作成 | code-generation | `src/test/java/cherry/fsa/ArchitectureRulesTest.java` |
| NFR5 | 作成 | code-generation | `build.gradle.kts` |

ほかの Unit へ渡したまま作られていない ID（handed_off）はない。
