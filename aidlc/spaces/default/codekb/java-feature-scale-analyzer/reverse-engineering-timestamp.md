# Reverse Engineering Timestamp

## Run Record

- Date: 2026-11-30
- Commit: eeabe9b65e35220d86aa58852ff692cdbe271eeb
- 走査：焦点の走査、深さ Minimal、intent help-text-deps（scope bugfix）。前回の記録（2026-11-29、コミット 466a53896206972b5f213b1857705e3d65d81fa0、intent implicit-close-abstract の焦点の走査）は STALE だったため、その本文を引き継ぎ、深く読んだ範囲はこの回の分だけを記録した。前回の深い範囲（`cherry.fsa.callgraph`・`reach`・`core`・`cli` のファイルと `README.md`）は、この回に読み直したファイルを除いて浅い範囲へ移した。
- ビルド・テスト・プログラムは動かしていない。根拠はソース・ビルドの定義・Version Catalog・lockfile・許可した一覧・NOTICE・README・設計書 `docs/spec/` を読んだこと。
- 深く読んだもの：`report` のオプションと既定の決め方（`cli/ReportCommand.java`）、同梱物の管理の仕組み（`build.gradle.kts`、`buildSrc` の設定と `Allowlist`・`NoticeBuilder`）、Version Catalog と許可した一覧、`NOTICE`、`BootJarContentsTest`、`README.md`、設計書の 18 章（日本語・英語）。`gradle.lockfile`・`docs/report-guide{,.en}.md`・`ReportCommandTest` はスナップショットの範囲の外なので、読んだが浅い範囲に記録した。
- 開発者の走査の結果：`aidlc/spaces/default/intents/261129-help-text-deps/inception/reverse-engineering/developer-scan.md`。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: help-text-deps
fingerprint: ff82b64e49a4173d5f3913675ed1859cc4e70cd4
analyzed:
  paths:
    - src/main/java/cherry/fsa/cli/ReportCommand.java
    - build.gradle.kts
    - buildSrc/build.gradle.kts
    - buildSrc/settings.gradle.kts
    - buildSrc/src/main/kotlin/cherry/fsa/notice/NoticeBuilder.kt
    - buildSrc/src/main/kotlin/cherry/fsa/notice/Allowlist.kt
    - gradle/libs.versions.toml
    - gradle/runtime-dependency-allowlist.csv
    - NOTICE
    - README.md
    - docs/spec/ja/18-tech-stack.md
    - docs/spec/en/18-tech-stack.md
    - src/test/java/cherry/fsa/packaging/BootJarContentsTest.java
  components:
    - cherry.fsa.cli
    - buildSrc cherry.fsa.notice
    - build-config
    - docs
    - test-suite
shallow:
  paths:
    - ./
    - src/main/java/cherry/fsa/cli/
    - buildSrc/src/main/kotlin/cherry/fsa/notice/
    - buildSrc/src/test/kotlin/cherry/fsa/notice/
    - README.en.md
    - docs/spec/
    - docs/report-guide.md
    - docs/report-guide.en.md
    - gradle.lockfile
    - src/test/java/cherry/fsa/cli/ReportCommandTest.java
    - src/main/java/cherry/fsa/callgraph/
    - src/main/java/cherry/fsa/core/
    - src/main/java/cherry/fsa/definition/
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
    - src/main/java/cherry/fsa/reach/
    - src/test/java/cherry/fsa/callgraph/
    - src/test/java/cherry/fsa/app/CallGraphEndToEndTest.java
    - src/test/java/cherry/fsa/reach/
    - src/test/java/cherry/fsa/structure/
    - src/test/java/cherry/fsa/
    - src/test/resources/fixtures/
    - samples/self-analysis/
    - .idea/
    - src/main/java/cherry/fsa/callgraph/CallSiteCollector.java
    - src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java
    - src/main/java/cherry/fsa/callgraph/TypeHierarchy.java
    - src/main/java/cherry/fsa/callgraph/CallSite.java
    - src/main/java/cherry/fsa/callgraph/UnresolvedCall.java
    - src/main/java/cherry/fsa/callgraph/CallGraph.java
    - src/main/java/cherry/fsa/callgraph/CallEdgeContributor.java
    - src/main/java/cherry/fsa/callgraph/ClasspathSpec.java
    - src/main/java/cherry/fsa/callgraph/FallbackResolver.java
    - src/main/java/cherry/fsa/callgraph/SyntheticMethods.java
    - src/main/java/cherry/fsa/callgraph/CallGraphBuilder.java
    - src/main/java/cherry/fsa/callgraph/ResolutionCache.java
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
