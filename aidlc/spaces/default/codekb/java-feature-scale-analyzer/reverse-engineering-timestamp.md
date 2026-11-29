# Reverse Engineering Timestamp

## Run Record

- Date: 2026-11-29
- Commit: 6d98ab8744d7e59a7a5637a1cad7e07c61948d8a
- 走査：焦点の走査、深さ Minimal、intent enum-ctor-cleanup（scope bugfix）。前回の記録（2026-11-29、コミット d6497674397422da349b6dc04c2321f1853fabd4、intent record-ctor-edges の焦点の走査）は STALE だったため、その本文を引き継ぎ、深く読んだ範囲はこの回の分だけを記録した。前回の深い範囲（`cherry.fsa.structure` と `cherry.fsa.callgraph` の本体とテストのディレクトリ）は、この回に読み直したファイルを除いて浅い範囲へ移した。
- ビルド・テストは動かしていない。根拠は、ソース、既存のサンプルの出力（`samples/self-analysis/output/20261129T095921Z-998c33e9/`）の集計、キャッシュ済みの JavaParser 3.28.2 の JAR に対する `javap`、0.1.2 の JAR を `build/` の下に出力して動かした確かめ（`build/enum-probe/`・`build/enum-probe2/`・`--include-tests` の自己計測 `build/self-probe-tests/`）。
- 深く読んだもの：`cherry.fsa.callgraph` の `this(...)` と式の解決にかかわるファイルと、本体から呼ばれない互換のコードの候補のあるファイル。テストは呼び出し元の行だけを読んだ。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: enum-ctor-cleanup
fingerprint: dff268dd0d0c210bdb9e020787ef69ca96de5b79
analyzed:
  paths:
    - src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java
    - src/main/java/cherry/fsa/callgraph/CallSiteCollector.java
    - src/main/java/cherry/fsa/callgraph/FallbackResolver.java
    - src/main/java/cherry/fsa/callgraph/SyntheticMethods.java
    - src/main/java/cherry/fsa/callgraph/CallGraph.java
    - src/main/java/cherry/fsa/callgraph/CallGraphBuilder.java
    - src/main/java/cherry/fsa/callgraph/ClasspathSpec.java
    - src/main/java/cherry/fsa/callgraph/ResolutionCache.java
    - src/main/java/cherry/fsa/structure/MethodUnit.java
    - src/main/java/cherry/fsa/structure/ParsedSources.java
    - src/main/java/cherry/fsa/structure/ParserThread.java
    - src/main/java/cherry/fsa/run/RunStore.java
    - src/main/java/cherry/fsa/run/EffectiveSettings.java
    - src/main/java/cherry/fsa/allocation/AllocationResult.java
    - src/main/java/cherry/fsa/allocation/FeatureTotals.java
    - src/main/java/cherry/fsa/allocation/PlatformMatcher.java
    - src/main/java/cherry/fsa/allocation/DisplayRounding.java
    - src/main/java/cherry/fsa/allocation/Reconciliation.java
    - src/main/java/cherry/fsa/report/ReportModel.java
    - src/main/java/cherry/fsa/linecount/FileLineProfile.java
    - src/main/java/cherry/fsa/scan/Module.java
    - src/main/java/cherry/fsa/scan/ScanRequest.java
  components:
    - cherry.fsa.callgraph
shallow:
  paths:
    - ./
    - src/test/resources/fixtures/
    - .idea/
    - src/main/java/cherry/fsa/reach/
    - src/main/java/cherry/fsa/run/
    - src/main/java/cherry/fsa/scan/
    - src/main/java/cherry/fsa/suggest/
    - samples/self-analysis/
    - src/main/java/cherry/fsa/structure/
    - src/main/java/cherry/fsa/callgraph/
    - src/test/java/cherry/fsa/callgraph/
    - src/test/java/cherry/fsa/structure/
    - src/main/java/cherry/fsa/allocation/
    - src/main/java/cherry/fsa/report/
    - src/main/java/cherry/fsa/linecount/
    - src/test/java/cherry/fsa/
```
