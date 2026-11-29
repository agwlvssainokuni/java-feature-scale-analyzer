# Cross-Unit Traceability — Build and Test（3.6、Step 10）

コマンド：`aidlc engine sensor-traceability --stage build-and-test`（2026-11-29T04:52Z、終了コード 0、出力は `build/bt-evidence/sensor-traceability.txt`）。

## 判定

**PASS**（`"pass": true`、`"uncovered": []`）。追った 52 個の ID（FR 42・NFR 10）がすべて作られている。

## 直したこと（再実行の前の記録の食い違い）

1回目の実行（2026-11-29T04:52Z）は `"pass": false` で、`NFR5` が未カバーだった。センサーの理由（原文）：

```text
u1-walking-skeleton: NFR5.5: target file does not exist: src/main/java/cherry/fsa/definition/YamlDefinitionLoader.java
```

- 原因：u4-inputs の Code Generation の Step 4（コミット `f059ebb`「u1 の YamlDefinitionLoader を置き換える」）でこのファイルを消し、`DefaultDefinitionLoader.java`・`SafeDocuments.java` に置き換えたが、u1 の `code-generation/traceability.json` の target が古いまま残っていた。振る舞い（定義ファイルの YAML を決まった型だけに読み、タグによる任意のクラスの生成を許さない）は作られていて、`SafeDocumentsTest.rejectsTagsAnywhere`・`DefaultDefinitionLoaderTest.yamlWithTagsAliasesOrSyntaxErrorsIsRejected`・`AnalyzeEndToEndTest.yamlWithTagsExitsOne` が成功している。記録の食い違いで、要件の欠けではない。
- 直し：u1 の `code-generation/traceability.json` の `NFR5.5` の `target` を `src/main/java/cherry/fsa/definition/SafeDocuments.java` にした（JSON の1か所。コードとテストは変えていない）。Code Generation（u1）への差し戻しは、コードの変更がないのに u1 のレビューと承認を取り直すことになるため選ばなかった。
- 再実行：`aidlc engine sensor-traceability --stage build-and-test` が `"pass": true`・`"uncovered": []`。`NFR5` は u1 の NFR5.1〜NFR5.7、u2 の NFR5.1・NFR5.2、u3 の NFR5.1・NFR5.3〜NFR5.5、u4 の NFR5.1・NFR5.2、u5 の NFR5.6・NFR5.7 を通してカバーされる。

## ID ごとのカバー

| ID | 判定 | 作った Unit とファイル（NFR はそれを具体にした Unit の要件） | 作られていないもの |
|---|---|---|---|
| `FR1.1` | covered | u4-inputs: `src/main/java/cherry/fsa/scan/ModuleResolver.java` | |
| `FR1.2` | covered | u4-inputs: `src/main/java/cherry/fsa/definition/EntrypointDefinitionReader.java` | |
| `FR1.3` | covered | u4-inputs: `src/main/java/cherry/fsa/definition/PlatformRuleReader.java` | |
| `FR1.4` | covered | u4-inputs: `src/main/java/cherry/fsa/cli/SettingsResolver.java` | |
| `FR1.5` | covered | u4-inputs: `src/main/java/cherry/fsa/scan/DefaultProjectScanner.java` | |
| `FR1.6` | covered | u4-inputs: `src/main/java/cherry/fsa/cli/InputErrorPrinter.java` | |
| `FR1.7` | covered | u1-walking-skeleton: `src/main/java/cherry/fsa/core/MethodSignature.java`、u4-inputs: `src/main/java/cherry/fsa/definition/SignatureText.java` | |
| `FR2.1` | covered | u2-size-measurement: `src/main/java/cherry/fsa/linecount/StateMachineLineClassifier.java` | |
| `FR2.2` | covered | u2-size-measurement: `src/main/java/cherry/fsa/linecount/FileLineProfile.java` | |
| `FR2.3` | covered | u2-size-measurement: `src/main/java/cherry/fsa/structure/MethodCollector.java` | |
| `FR2.4` | covered | u2-size-measurement: `src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java` | |
| `FR2.5` | covered | u2-size-measurement: `src/main/java/cherry/fsa/structure/ImplicitRoles.java` | |
| `FR2.6` | covered | u2-size-measurement: `src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java` | |
| `FR3.1` | covered | u3-call-graph: `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java` | |
| `FR3.2` | covered | u3-call-graph: `src/main/java/cherry/fsa/callgraph/CallSiteCollector.java` | |
| `FR3.3` | covered | u3-call-graph: `src/main/java/cherry/fsa/callgraph/CallSiteCollector.java` | |
| `FR3.4` | covered | u3-call-graph: `src/main/java/cherry/fsa/callgraph/TypeHierarchy.java` | |
| `FR3.5` | covered | u3-call-graph: `src/main/java/cherry/fsa/callgraph/CallEdgeContributor.java` | |
| `FR3.6` | covered | u3-call-graph: `src/main/java/cherry/fsa/callgraph/UnresolvedCall.java` | |
| `FR3.7` | covered | u3-call-graph: `src/main/java/cherry/fsa/reach/BreadthFirstReachabilityAnalyzer.java` | |
| `FR3.8` | covered | u3-call-graph: `src/main/java/cherry/fsa/reach/ImplicitLinker.java` | |
| `FR3.9` | covered | u3-call-graph: `src/main/java/cherry/fsa/reach/BreadthFirstReachabilityAnalyzer.java` | |
| `FR3.10` | covered | u3-call-graph: `src/main/java/cherry/fsa/reach/ShortestPaths.java` | |
| `FR3.11` | covered | u3-call-graph: `src/main/java/cherry/fsa/callgraph/TypeResolution.java` | |
| `FR4.1` | covered | u5-allocation-output: `src/main/java/cherry/fsa/allocation/PlatformMatcher.java` | |
| `FR4.2` | covered | u5-allocation-output: `src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java` | |
| `FR4.3` | covered | u5-allocation-output: `src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java` | |
| `FR4.4` | covered | u5-allocation-output: `src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java` | |
| `FR4.5` | covered | u5-allocation-output: `src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java` | |
| `FR4.6` | covered | u1-walking-skeleton: `src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java`、u5-allocation-output: `src/main/java/cherry/fsa/allocation/DisplayRounding.java` | |
| `FR4.7` | covered | u5-allocation-output: `src/main/java/cherry/fsa/allocation/FeatureTotals.java` | |
| `FR4.8` | covered | u5-allocation-output: `src/main/java/cherry/fsa/allocation/Reconciliation.java` | |
| `FR4.9` | covered | u5-allocation-output: `src/main/java/cherry/fsa/cli/ReportCommand.java` | |
| `FR5.1` | covered | u5-allocation-output: `src/main/java/cherry/fsa/run/RunDirectories.java` | |
| `FR5.2` | covered | u5-allocation-output: `src/main/java/cherry/fsa/report/CompositeReportWriter.java` | |
| `FR5.3` | covered | u5-allocation-output: `src/main/java/cherry/fsa/run/IntermediateRecordWriter.java` | |
| `FR5.4` | covered | u5-allocation-output: `src/main/java/cherry/fsa/report/CsvReportWriter.java` | |
| `FR5.5` | covered | u5-allocation-output: `src/main/java/cherry/fsa/report/MarkdownReportWriter.java` | |
| `FR5.6` | covered | u5-allocation-output: `src/main/java/cherry/fsa/cli/SummaryPrinter.java` | |
| `FR6.1` | covered | u6-entrypoint-suggester: `src/main/java/cherry/fsa/suggest/DefaultEntrypointSuggester.java` | |
| `FR7.1` | covered | u5-allocation-output: `src/main/java/cherry/fsa/cli/FsaCommand.java` | |
| `FR7.2` | covered | u5-allocation-output: `src/main/java/cherry/fsa/cli/FsaCommandLine.java` | |
| `NFR1` | covered | u3-call-graph: NFR1.1・NFR1.2・NFR1.3、u5-allocation-output: NFR1.4・NFR1.5・NFR1.6・NFR1.2 | |
| `NFR2` | covered | u2-size-measurement: NFR2.1・NFR2.2・NFR2.3 | |
| `NFR3` | covered | u3-call-graph: NFR3.1、u5-allocation-output: NFR3.2・NFR3.3 | |
| `NFR4` | covered | u2-size-measurement: NFR4.1・NFR4.2、u4-inputs: NFR4.1・NFR4.2・NFR4.3 | |
| `NFR5` | covered | u1-walking-skeleton: NFR5.1〜NFR5.7、u2-size-measurement: NFR5.1・NFR5.2、u3-call-graph: NFR5.1・NFR5.3・NFR5.4・NFR5.5、u4-inputs: NFR5.1・NFR5.2、u5-allocation-output: NFR5.6・NFR5.7 | |
| `NFR6` | covered | u7-packaging: NFR6.1〜NFR6.11 | |
| `NFR7` | covered | u1-walking-skeleton: NFR7.1〜NFR7.11 | |
| `NFR8` | covered | u1-walking-skeleton: NFR8.1〜NFR8.4、u2-size-measurement: NFR8.1・NFR8.3 | |
| `NFR9` | covered | u2-size-measurement: NFR9.1〜NFR9.4、u3-call-graph: NFR9.6・NFR9.7・NFR9.8 | |
| `NFR10` | covered | u3-call-graph: NFR10.7、u4-inputs: NFR10.1〜NFR10.8、u5-allocation-output: NFR10.1・NFR10.7・NFR10.9〜NFR10.12 | |

## 補足

- 追跡のセンサーは、要件定義の FR・NFR から各 Unit の `code-generation/traceability.json` をたどり、target のファイルがあるかを見る。u2 の NFR9.5・NFR4.3、u6 の NFR1〜NFR10 の当てはめと NFR11.1〜NFR11.4 は、このたどり方の上に出てこないため、この表には出ない。それらの実際の確かめは `build-and-test-summary.md` の Target Verification Matrix にある。
- 振る舞いの確かめ（テストの実行）では、NFR5 を具体にした 17 行を含め、すべての目標が Met だった（`build-and-test-summary.md`）。
