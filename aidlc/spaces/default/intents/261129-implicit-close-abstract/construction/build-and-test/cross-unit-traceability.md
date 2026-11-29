# Cross-Unit Traceability — 暗黙の close() と抽象メソッドの宣言の修正

- **実行したコマンド**：`aidlc engine sensor-traceability --stage build-and-test`（2026-11-30 に実行。終了コード 0）
- **出力**：`"pass":true`、`"uncovered":[]`、対象の ID は 33 件

## 判定

**Pass** です。

- 要件の 33 件（FR1.1〜FR7、NFR1〜NFR5）は、どれも作られているか、理由を付けて `N/A` にしています。作られていないものはありません。
- この作業は Unit に分けていません（units-generation は SKIP）。そのため、持ち主はすべて code-generation の段階です。

## ID ごとの対応

| ID | 状態 | 持ち主の段階 | 作ったファイル | この段階での確かめ |
|---|---|---|---|---|
| FR1.1〜FR1.3 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/CallSiteCollector.java`・`SymbolSolverCallGraphBuilder.java` | `ImplicitCloseEdgesTest` が通過（Met） |
| FR1.4 | 作った | code-generation | `src/test/java/cherry/fsa/callgraph/ImplicitCloseEdgesTest.java` | 型変数・抽象 `close()`・注釈つきの資源のテストが通過（Met） |
| FR2.1〜FR2.4 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | `AbstractDeclarationEdgesTest` が通過（Met） |
| FR2.5 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/TypeHierarchy.java` | 親の宣言・enum・Object のメソッドのテストが通過（Met） |
| FR3.1〜FR3.7 | 作った | code-generation | `ImplicitCloseEdgesTest`・`AbstractDeclarationEdgesTest`・`CloseAbstractEndToEndTest` | 22 件が通過。直す前の失敗の記録あり（Met） |
| FR4.1〜FR4.4 | 作った | code-generation | `cli/ConfigFileReader.java` ほか、`core`・`callgraph` の Javadoc | u1〜u7 の grep は 0 件（Met） |
| FR5.1〜FR5.4 | 作った | code-generation | `README.md`・`README.en.md`・`docs/*.md` | 日英の対応を確かめた（Met） |
| FR6 | 作った | code-generation | `build.gradle.kts` | `fsa 0.1.4`（Met） |
| FR7 | 作った | code-generation | `samples/self-analysis/README.md` | サンプルが再計測と一致し、grep は 0 件（Met） |
| NFR1 | 作った | code-generation | `construction/code-generation/code-summary.md` | test-results.md の 5（Met） |
| NFR2 | 作った | code-generation | `construction/code-generation/code-summary.md` | 3 つの OS の CI が success（Met） |
| NFR3 | 作った | code-generation | `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | sandbox の中で終了コード 0（Met） |
| NFR4 | N/A（code-generation） | build-and-test | — | test-results.md の 3（Met） |
| NFR5 | N/A（code-generation） | build-and-test | — | test-results.md の 5（Met） |
