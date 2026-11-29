# Reverse Engineering Timestamp

## Run Record

- Date: 2026-11-29
- Commit: 466a53896206972b5f213b1857705e3d65d81fa0
- 走査：焦点の走査、深さ Minimal、intent implicit-close-abstract（scope bugfix）。前回の記録（2026-11-29、コミット 6d98ab8744d7e59a7a5637a1cad7e07c61948d8a、intent enum-ctor-cleanup の焦点の走査）は STALE だったため、その本文を引き継ぎ、深く読んだ範囲はこの回の分だけを記録した。前回の深い範囲（`cherry.fsa.callgraph`・`structure`・`run`・`allocation`・`report`・`linecount`・`scan` のファイル）は、この回に読み直したファイルを除いて浅い範囲へ移した。
- ビルド・テストは動かしていない。根拠は、ソース、README・`docs/`、既存のサンプルの出力（`samples/self-analysis/output/20261129T104629Z-c28cc609/`）の集計、0.1.3 の JAR を `build/close-abstract-probe/`（`build/` の下の小さなフィクスチャ）に対して動かした確かめ。
- 深く読んだもの：try-with-resources と上書きへの広げにかかわる `cherry.fsa.callgraph` のファイル、`cherry.fsa.reach` の全体、古い Javadoc のある `cherry.fsa.core` の enum と `AllocationInput`、設定ファイルと誤りの表示の `cherry.fsa.cli` のファイル、`README.md`。`docs/` と `README.en.md` は関係する章と行だけを読んだ（浅い範囲）。
- 開発者の走査の結果：`aidlc/spaces/default/intents/261129-implicit-close-abstract/inception/reverse-engineering/developer-scan.md`。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: implicit-close-abstract
fingerprint: be02057c04cb753961b987f00a13a3b68ab0da71
analyzed:
  paths:
    - src/main/java/cherry/fsa/callgraph/CallSiteCollector.java
    - src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java
    - src/main/java/cherry/fsa/callgraph/TypeHierarchy.java
    - src/main/java/cherry/fsa/callgraph/CallSite.java
    - src/main/java/cherry/fsa/callgraph/UnresolvedCall.java
    - src/main/java/cherry/fsa/callgraph/CallGraph.java
    - src/main/java/cherry/fsa/callgraph/CallEdgeContributor.java
    - src/main/java/cherry/fsa/callgraph/ClasspathSpec.java
    - src/main/java/cherry/fsa/reach/
    - src/main/java/cherry/fsa/core/AllocationMode.java
    - src/main/java/cherry/fsa/core/Bucket.java
    - src/main/java/cherry/fsa/core/ImplicitRole.java
    - src/main/java/cherry/fsa/core/ReachKind.java
    - src/main/java/cherry/fsa/core/ShareKind.java
    - src/main/java/cherry/fsa/core/LineClass.java
    - src/main/java/cherry/fsa/core/ParseStatus.java
    - src/main/java/cherry/fsa/core/Severity.java
    - src/main/java/cherry/fsa/core/SixBucketCounts.java
    - src/main/java/cherry/fsa/core/DiagnosticKind.java
    - src/main/java/cherry/fsa/core/AllocationInput.java
    - src/main/java/cherry/fsa/cli/ConfigFileReader.java
    - src/main/java/cherry/fsa/cli/VerboseLogging.java
    - src/main/java/cherry/fsa/cli/FsaCommandLine.java
    - README.md
  components:
    - cherry.fsa.callgraph
    - cherry.fsa.reach
    - cherry.fsa.core
    - cherry.fsa.cli
shallow:
  paths:
    - ./
    - src/main/java/cherry/fsa/callgraph/
    - src/main/java/cherry/fsa/core/
    - src/main/java/cherry/fsa/cli/
    - src/main/java/cherry/fsa/definition/
    - README.en.md
    - docs/
    - src/main/java/cherry/fsa/run/
    - src/main/java/cherry/fsa/report/
    - src/main/java/cherry/fsa/suggest/
    - src/main/java/cherry/fsa/scan/
    - src/main/java/cherry/fsa/app/
    - src/main/java/cherry/fsa/allocation/
    - src/main/java/cherry/fsa/messages/
    - src/main/java/cherry/fsa/structure/
    - src/main/java/cherry/fsa/linecount/
    - src/test/java/cherry/fsa/callgraph/
    - src/test/java/cherry/fsa/app/CallGraphEndToEndTest.java
    - src/test/java/cherry/fsa/reach/
    - src/test/java/cherry/fsa/structure/
    - src/test/java/cherry/fsa/
    - src/test/resources/fixtures/
    - samples/self-analysis/
    - build.gradle.kts
    - .idea/
    - src/main/java/cherry/fsa/callgraph/FallbackResolver.java
    - src/main/java/cherry/fsa/callgraph/SyntheticMethods.java
    - src/main/java/cherry/fsa/callgraph/CallGraphBuilder.java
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
```
