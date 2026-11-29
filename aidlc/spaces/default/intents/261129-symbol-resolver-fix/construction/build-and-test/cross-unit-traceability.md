# Cross-Unit Traceability — 型の解決の不具合の修正

コマンド：`aidlc engine sensor-traceability --stage build-and-test`（2026-11-29T07:41Z に実行）。結果：`"pass":true`、`"uncovered":[]`。

## 判定

**Pass**：要件 20 件（FR1.1〜FR5.5、NFR1〜NFR5）がすべて作られているか、理由つきで `N/A` です。作られていないものはありません。この作業は Unit に分けていないため（units-generation は SKIP）、持ち主はすべて code-generation の段階です。

## ID ごとの対応

| ID | 状態 | 持ち主の段階・Unit | 作ったファイル | この段階での確かめ |
|---|---|---|---|---|
| FR1.1 | 作った | code-generation（Unit なし） | `src/main/java/cherry/fsa/callgraph/TypeResolution.java` | 回帰のテストが通過（Met） |
| FR1.2 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/TypeResolution.java` | 全テストが通過。型の解決の部品は変えていない |
| FR1.3 | 作った | code-generation | `src/test/java/cherry/fsa/ArchitectureRulesTest.java` | `onlyTypeResolutionAttachesASymbolResolver` が通過（Met） |
| FR1.4 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | `failuresInsideResolutionAreResolverErrorsNotInternalErrors` が通過（Met） |
| FR2.1 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordAndLambdaResolutionTest.java` | 9 件が通過（Met） |
| FR2.2 | 作った | code-generation | `aidlc/spaces/default/intents/261129-symbol-resolver-fix/construction/code-generation/code-summary.md` | 直す前の失敗の記録（Met） |
| FR2.3 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordAndLambdaResolutionTest.java` | テストと OSS の 2 回の解析が一致（Met） |
| FR3.1 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilderTest.java` | 全テストが通過（Met） |
| FR3.2 | 作った | code-generation | `aidlc/spaces/default/intents/261129-symbol-resolver-fix/construction/code-generation/code-summary.md` | ほかに期待値を変えたテストはない（Met） |
| FR4 | 作った | code-generation | `build.gradle.kts` | `0.1.1`・`fsa 0.1.1`（Met） |
| FR5.1 | 作った | code-generation | `samples/self-analysis/fsa.yaml` | 自己計測の結果がサンプルと一致 |
| FR5.2 | 作った | code-generation | `samples/self-analysis/README.md` | README の数が測り直した値と同じ |
| FR5.3 | 作った | code-generation | `README.md` | （文書。この段階で数える確かめはない） |
| FR5.4 | 作った | code-generation | `samples/self-analysis/fsa.yaml` | `spotlessCheck` 通過・解析の対象外（Met） |
| FR5.5 | 作った | code-generation | `samples/self-analysis/README.md` | `samples/` の grep が 0 件（Met） |
| NFR1 | 作った | code-generation | `aidlc/spaces/default/intents/261129-symbol-resolver-fix/construction/code-generation/code-summary.md` | 3 つの基準をこの段階で測り直した（Met） |
| NFR2 | 作った | code-generation | `aidlc/spaces/default/intents/261129-symbol-resolver-fix/construction/code-generation/code-summary.md` | 手元と 3 OS の CI で `./gradlew check` が通過（Met） |
| NFR3 | 作った | code-generation | `src/test/java/cherry/fsa/ArchitectureRulesTest.java` | ArchUnit と sandbox（Met） |
| NFR4 | N/A（理由：公開 OSS での性能の測り直しは Build and Test で行う） | build-and-test | — | この段階で測った：11.89 秒・943 MB（Met） |
| NFR5 | 作った | code-generation | `aidlc/spaces/default/intents/261129-symbol-resolver-fix/construction/code-generation/code-summary.md` | サンプルとの一致（Met） |

## 作られていない要素

None.
