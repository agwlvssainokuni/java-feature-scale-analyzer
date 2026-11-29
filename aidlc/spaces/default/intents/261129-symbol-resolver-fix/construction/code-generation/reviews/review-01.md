## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T07:22:29Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > buildOnParserThread 内の `resolved(found, declaration.get())` を包む try/catch（327 行付近） | `RuntimeException \| StackOverflowError` をすべて飲み込み、ログは `LOG.debug` だけです。resolved の中の本当の不具合（自分のコードのバグ）も RESOLVER_ERROR に見え、通常の実行では原因が残りません。今回の不具合（`Symbol resolution not configured`）は、まさにこの種の失敗が静かに 2,261 件の辺の欠落になっていたものです。 | 例外の種類ごとの件数を診断（Diagnostic）か `--verbose` のログに残すか、少なくとも「RESOLVER_ERROR のうち IllegalStateException が 0 件」を確かめるテストを 1 つ足す（サンプルの README に書いた「0 件」の根拠を、再現できる形にする）。必須ではない。 | New |
| R-02 | Minor | README.md > リリースの手順 6（216 行付近）の「`version` を次の版（例：`0.1.1-SNAPSHOT`）にしたコミット」 | 0.1.1 を出す版にしたので、例の `0.1.1-SNAPSHOT` は今の版と同じ番号を指していて紛らわしくなりました。 | 例を `0.1.2-SNAPSHOT` などに改める（README.en.md に同じ記述があれば同様に）。 | New |
| R-03 | Minor | samples/self-analysis/README.md > 計測のし直し方 | `rm -rf` と `unzip` を使う手順が macOS・Linux 限りです（見出しに「macOS・Linux の例」とは書いてあります）。このプロジェクトは 3 つの OS を対象にしています。 | Windows の手順を足すか、「Windows は未確認」と一言添える。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew check` | BUILD SUCCESSFUL（`test`・`jacocoTestCoverageVerification`・`spotlessCheck`・`checkNotice` を含む。最初の実行は UP-TO-DATE、一時的に戻した後の再実行は 20 秒で成功） | 本体・テスト・カバレッジの下限・整形・ライセンス表記が通っています。 |
| 一時的に `setData` を外す（付けてすぐ `removeData`） | `RecordAndLambdaResolutionTest` の 7 件中 6 件、`SymbolSolverCallGraphBuilderTest#failuresWithAKnownReceiverAreNotReceiverUnknown` が FAILED（29 件中 7 件） | 回帰テストは、修正なしでは失敗します。変えた期待値も、修正が前提です。 |
| 一時的に catch を `UnsupportedOperationException` だけにする | `failuresInsideResolutionAreResolverErrorsNotInternalErrors` が FAILED（7 件中 1 件） | FR1.4 のテストは、catch の囲みがないと失敗します。上の 2 つとも元の内容に戻したことを `git status` で確かめました（変更は audit のログだけ）。 |
| `aidlc engine sensor-traceability`（`--write-upstream` なし） | `pass: true`、gaps・orphans・invalid すべて空 | 要件との対応に漏れはありません。 |
| `grep` で samples/ の `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`sakura`・`/private/`・`/var/folders` | 該当 0 件 | 絶対パス・ユーザー名・ホスト名は含まれていません。`<repo>` は report.md 7 か所（README の記載と一致）、run.json 41 行（5＋依存 JAR 36）です。 |

### Summary

SymbolResolver は `TypeResolution.create` で、解析した構文木（`ParsedSources` のすべての CompilationUnit）に付け、`close()` の `finally` で外してから `JavaParserFacade.clearInstances()` します。付ける途中で失敗した場合も、付けた分を外して静的な表を捨てます。呼び出しグラフを作るのはこの 1 か所だけで、suggest-entrypoints は通りません。ArchUnit の規則は、`TypeResolution` 以外の `setData`・`removeData`・`inject`・`setSymbolResolver` と `JavaSymbolSolver`・`SymbolResolver` への依存を禁じ、`TypeResolution` 自身の `inject` も禁じています。サンプルは `exclude` で `samples/**` を解析から外し、Spotless の対象は `src` だけです。READY とします。残るのは Minor 3 件で、どれもマージを止めるものではありません。
