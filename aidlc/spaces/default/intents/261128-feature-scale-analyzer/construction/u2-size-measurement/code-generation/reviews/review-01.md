## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T16:34:31Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | src/main/java/cherry/fsa/structure/NestingDepth.java > maxDepth、src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java > MAX_NESTING_DEPTH と parse | 入れ子の上限 1000 は括弧（丸・波・角）の深さしか数えないため、括弧のない深い構文木（`"x" + "x" + ...` の長い連結）は上限を通り抜ける。構文解析と u2 の走査は 64 MB の専用スレッドで成功するが、その後 u1 の `SourceOnlyCallGraphBuilder$Collector.visit` がメインのスレッドで再帰して `StackOverflowError` になり、実行全体が終了コード 3 で止まる。実測：生成した 1 ファイル（連結 3,000 項と 10,000 項は終了コード 0、30,000 項と 100,000 項は終了コード 3、`--verbose` で SourceOnlyCallGraphBuilder.java:182-183 の再帰を確認）。NFR9.3「深い入れ子でも実行全体が止まらず、そのファイルが UNPARSED」を満たさない場合がある。テスト（`tooDeepNestingMakesOnlyThatFileUnparsed`、`nestingWithinTheLimitIsParsedNormally`）は括弧の入れ子だけで、括弧のない深い式は確かめていない。code-summary の課題は「u3 で移す」としているが、NFR9.3 の保証は u2 の成果物として主張されている。 | 次のどれかを行う。(a) 解析後の構文木の深さを反復（再帰なし）で測り、上限を超えるファイルを UNPARSED にする。(b) 構文木を再帰で辿る u1 の `SourceOnlyCallGraphBuilder` を `ParsedSources.onParserThread` の上へ今回移す。(c) いずれも u3 へ送るなら、NFR9.3 が括弧のない深い式では未達であることを code-summary の課題と security-design に明記し、u3 の計画に括弧のない連結式のテストを入れる。いずれの場合も括弧のない連結（例：30,000 項）を入れた e2e またはユニットテストを足す。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u2-size-measurement/nfr-design/security-design.md > 1 の「極端な入れ子（NFR9.3）」の行 | 設計は「入れ子の深さの上限は設けない」「入れ子が 10,000 段の式をテストの中で作る」としているが、実装は括弧の深さ 1000 の上限を持ち、テストは 2,000 段と 500 段を使う（code-generation-plan の Assumptions による変更）。承認済みの設計文書と実装が食い違ったままで、読み手が誤解する。 | security-design.md を、上限 1000 と括弧の深さを数える方式、その理由、テストの深さ（2,000・500）に合わせて直す。 | New |
| R-03 | Minor | src/test/java/cherry/fsa/cloc/ClocComparisonTest.java > liveClocMatchesExceptKnownDifferences | 実物の cloc の版が保存した結果の版（`expected.csv` の 1 行目）と違っても、標準出力に書くだけで失敗にしない。CI の Linux は版を固定しているので今は問題ないが、`FSA_REQUIRE_CLOC=true` のときも版の違いを見逃す。固定した版が将来ずれた場合に、保存した結果と実物の比較の前提が黙って崩れる。 | `FSA_REQUIRE_CLOC=true` のときは、版の違いをテストの失敗にする。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage code-generation | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 要件との対応に欠けも孤立もない。 |
| ./gradlew check --rerun-tasks | BUILD SUCCESSFUL（12 tasks executed。Spotless のフィクスチャ検査、JaCoCo 検証、依存の許可一覧の確認を含む）。cloc 2.12 が手元（macOS）にあり、`liveClocMatchesExceptKnownDifferences` は飛ばされず実行された | 手元で全体が通る。CI の 3 OS 実行は未確認（code-summary のとおり push 前）。 |
| ci.yml の cloc の SHA-256 | 公開の `cloc-2.12.pl` を取得して照らした結果 `621592d3...f03e`。ci.yml の `CLOC_SHA256` と一致 | 固定の値は正しい。 |
| 実行の追加確認（生成した小さなプロジェクトに対する CLI） | 括弧のない 30,000 項の連結で終了コード 3（上の Major）。`\u000a` を含むコメントのファイルは終了コード 0、重複した FQCN を持つ 2 モジュールは終了コード 0 で総量の整合 OK | 括弧のない深い式だけが未保護。そのほかの入力は継続できた。 |

### Summary

行の分類、メソッドの範囲と帰属、型の名前の解決、シグネチャの一意化、cloc との比較（保存した結果と実物の両方）は設計どおりで、`./gradlew check` は通り、C2 のインターフェースも保たれている。主な懸念は、入れ子の上限が括弧の深さしか見ないため、括弧のない深い式では NFR9.3 の保証が崩れ、実行全体が終了コード 3 で止まることである（Major 1 件、READY の範囲内。ただし対処か明示的な先送りが望ましい）。
