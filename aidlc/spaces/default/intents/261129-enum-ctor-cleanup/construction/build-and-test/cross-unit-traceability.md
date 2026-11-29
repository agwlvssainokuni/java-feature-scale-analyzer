# Cross-Unit Traceability — enum の this(...) の修正と互換のコードの片づけ

コマンド：`aidlc engine sensor-traceability --stage build-and-test`（2026-11-29 に実行、終了コード 0）。結果は `"pass":true`、`"uncovered":[]` でした。

## 判定

**Pass** です。要件 20 件（FR1.1〜FR7、NFR1〜NFR5）は、どれも作られているか、理由つきで `N/A` です。作られていないものはありません。この作業は Unit に分けていない（units-generation は SKIP）ため、持ち主はすべて code-generation の段階です。

## ID ごとの対応

| ID | 状態 | 持ち主の段階 | 作ったファイル | この段階での確かめ |
|---|---|---|---|---|
| FR1.1 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | 再発を防ぐテストが通過（Met） |
| FR1.2 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/EnumConstructorEdgesTest.java` | `topLevelEnumsKeepTheirEdges` ほかが通過、OSS の未解決が 0.1.2 と同じ（Met） |
| FR1.3 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/EnumConstructorEdgesTest.java` | `noCallIsUnresolvedOrCountedAsExternal` が通過（Met） |
| FR2.1 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/EnumConstructorEdgesTest.java` | 通過（Met） |
| FR2.2 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/EnumConstructorEdgesTest.java` | 通過（Met） |
| FR2.3 | 作った | code-generation | `construction/code-generation/code-summary.md` | 直す前に 5 件が失敗した記録（Met） |
| FR2.4 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/EnumConstructorEdgesTest.java` | 通過（Met） |
| FR3 | 作った | code-generation | `README.md` | README・README.en に記載（Met） |
| FR4.1 | 作った | code-generation | `src/main/java/cherry/fsa/run/RunStore.java` ほか 15 ファイル | 16 件がなく、`check` が通過（Met） |
| FR4.2 | 作った | code-generation | `construction/code-generation/source-manifest.json` | 書き換えたテストが期待値を変えずに通過（Met） |
| FR4.3 | 作った | code-generation | `construction/code-generation/code-summary.md` | 残すものは残っている（Code Generation のレビュー、Met） |
| FR4.4 | 作った | code-generation | `construction/code-generation/code-summary.md` | JAR の 3 つのコマンドが OSS で終了コード 0（Met） |
| FR5 | 作った | code-generation | `src/test/java/cherry/fsa/ArchitectureRulesTest.java` | ArchUnit が通過（Met） |
| FR6 | 作った | code-generation | `build.gradle.kts` | `fsa 0.1.3`（Met） |
| FR7 | 作った | code-generation | `samples/self-analysis/README.md` | サンプルが再計測と一致、grep は 0 件（Met） |
| NFR1 | 作った | code-generation | `construction/code-generation/code-summary.md` | test-results.md の 5（Met。(3) はご本人の判断で読み替え） |
| NFR2 | 作った | code-generation | `construction/code-generation/code-summary.md` | 3 つの OS の CI が success（Met） |
| NFR3 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | sandbox の中で終了コード 0（Met） |
| NFR4 | N/A（code-generation） | build-and-test | — | test-results.md の 3（Met） |
| NFR5 | N/A（code-generation） | build-and-test | — | test-results.md の 5（Met） |
