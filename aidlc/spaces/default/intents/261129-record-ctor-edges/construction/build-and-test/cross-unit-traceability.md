# Cross-Unit Traceability — record のコンストラクタの辺の修正

コマンド：`aidlc engine sensor-traceability --stage build-and-test`（2026-11-29T09:26Z に実行。終了コード 0。出力は `build/bt-evidence/traceability.txt`）。結果：`"pass":true`、`"uncovered":[]`。

## 判定

**Pass** です。要件 23 件（FR1.1〜FR7.2、NFR1〜NFR5）は、すべて作られているか、理由つきで `N/A` です。作られていないものはありません。この作業は Unit に分けていないため（units-generation は SKIP）、持ち主はすべて code-generation の段階です。

## ID ごとの対応

| ID | 状態 | 持ち主の段階・Unit | 作ったファイル | この段階での確かめ |
|---|---|---|---|---|
| FR1.1 | 作った | code-generation（Unit なし） | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | 回帰のテストが通過、自己計測で 67 / 68（Met） |
| FR1.2 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | `externalCallsAreCountedExactly` ほかが通過（Met） |
| FR1.3 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordConstructorEdgesTest.java` | 合成のコンストラクタのテストと既存のテストが通過（Met） |
| FR2.1 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | `sourceConstructorsThatCannotBeMappedAreUnresolvedNotExternal` が通過（Met） |
| FR2.2 | 作った | code-generation | `samples/self-analysis/README.md` | 自己計測で 0 件、README に記載（Met） |
| FR3.1 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordConstructorEdgesTest.java` | 入れ子の record の 4 件のテストが通過（Met） |
| FR4.1 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordConstructorEdgesTest.java` | 通過（Met） |
| FR4.2 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordConstructorEdgesTest.java` | 通過（Met） |
| FR4.3 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordConstructorEdgesTest.java` | 通過（Met） |
| FR4.4 | 作った | code-generation | `src/test/java/cherry/fsa/app/CallGraphEndToEndTest.java` | 全体の実行で通過（Met） |
| FR4.5 | 作った | code-generation | `aidlc/spaces/default/intents/261129-record-ctor-edges/construction/code-generation/code-summary.md` | 直す前の失敗の記録（Met） |
| FR4.6 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordConstructorEdgesTest.java` | 通過（Met） |
| FR4.7 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/RecordConstructorEdgesTest.java` | 通過（Met） |
| FR4.8 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/UnmappedConstructorTypeSolver.java` | `sourceConstructorsThatCannotBeMappedAreUnresolvedNotExternal` が通過（Met） |
| FR5 | 作った | code-generation | `aidlc/spaces/default/intents/261129-record-ctor-edges/construction/code-generation/code-summary.md` | 変えた期待値 0 件、全体のテストが通過（Met） |
| FR6 | 作った | code-generation | `build.gradle.kts` | `0.1.2`・`fsa 0.1.2`（Met） |
| FR7.1 | 作った | code-generation | `samples/self-analysis/README.md` | 自己計測の結果がサンプルと一致、`samples/` の grep が 0 件（Met） |
| FR7.2 | 作った | code-generation | `samples/self-analysis/README.md` | README の数字が測り直した値と同じ（Met） |
| NFR1 | 作った | code-generation | `aidlc/spaces/default/intents/261129-record-ctor-edges/construction/code-generation/code-summary.md` | 4 つの基準をこの段階で測り直した（Met） |
| NFR2 | 作った | code-generation | `aidlc/spaces/default/intents/261129-record-ctor-edges/construction/code-generation/code-summary.md` | 手元と 3 OS の CI で `./gradlew check` が通過（Met） |
| NFR3 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | ArchUnit と sandbox（Met） |
| NFR4 | N/A（理由：公開 OSS での性能の測り直しは Build and Test で行う） | build-and-test | — | この段階で測った：最大 10.81 秒・1,031 MB（Met） |
| NFR5 | N/A（理由：同じ入力での再現性は Build and Test で確かめる） | build-and-test | — | サンプルとの一致と、OSS の 2 回の一致（Met） |

## 作られていない要素

None.
