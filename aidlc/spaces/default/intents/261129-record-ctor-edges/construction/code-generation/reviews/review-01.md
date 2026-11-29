## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T09:04:55Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | src/test/resources/fixtures/callgraph/record-constructors/src/main/java/com/example/recctor/Unit.java と src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > `compactConstructor(...).filter(c -> c.parameterTypes().size() == declaration.getNumberOfParams())` | compact constructor の選び方は「record に compact constructor は 1 つだけ」と「toAst が空なのは暗黙の正準コンストラクタだけ」に頼り、引数の個数だけを見ています。この条件は正しく、書かれたコンストラクタは前段（toAst あり）で別に辺になります。ただしフィクスチャの Unit は引数の個数が違う（3 個と 2 個）ので、「compact constructor と同じ個数で型の違うコンストラクタ」を持つ record（例：`R(int,int)` の compact と `R(String,String)`）は試されていません。 | 同じ個数で型が違うコンストラクタを持つ record のケースをフィクスチャに足し、`new R(1, 2)` が compact に、`new R("a", "b")` が書かれたコンストラクタに辺を持つことを確かめる。足さないなら、個数の絞り込みが安全網にすぎないことを code-summary.md に 1 行残す。 | New |
| R-02 | Minor | src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java > `case ExplicitConstructorInvocationStmt invocation when insideRecord(invocation)` | 部品を飛ばす条件は「いちばん近くで囲む型が record」で、record の入れ子（record の中の record、enum の中の record）やローカル record の `this(...)` も飛ばして自前の解決に回します。クラスの中の record だけがフィクスチャ（Outer$Inner）で確かめられ、それ以外の入れ子の形は確かめられていません（enum・クラスの `this(...)` は最も近い型がレコードでないので今までどおり部品で解決される、とコードの上では確認できます）。 | record の中の record の `this(...)` を 1 件フィクスチャとテストに足すか、未確認の形として code-summary.md に残す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew check` | BUILD SUCCESSFUL（spotless・jacoco 検証・checkNotice・checkRuntimeDependencyAllowlist を含む） | 通る |
| `./gradlew test --tests 'cherry.fsa.callgraph.*' --tests 'cherry.fsa.app.CallGraphEndToEndTest'` | BUILD SUCCESSFUL | 通る |
| 修正を一時的に 3e7e3cc の版へ戻して `RecordConstructorEdgesTest` と `CallGraphEndToEndTest` を実行 | 19 件中 7 件が失敗（`compactConstructorsOfRecordsBelongToTheFeature`、`externalCallsAreCountedExactly`、`componentsWithGenerics…`、`thisAndNewOfARecordNestedInAClassResolveToTheRecord`、`bothFormsOf…`、`newOfARecordWithACompactConstructor…`、`sourceConstructorsThatCannotBeMapped…`）。`recordsWithoutWrittenConstructorsKeepTheSyntheticConstructor` は修正前も通る（今まで正しかったものの退行防止） | 再発を防ぐテストは、修正がなければ落ちる。ファイルは元に戻し、`git diff` が空であることを確かめた |
| `this(...)` の分岐だけを無効にして `RecordConstructorEdgesTest` を実行 | `thisAndNewOfARecordNestedInAClassResolveToTheRecord` の 1 件だけが失敗 | 入れ子の record の修正を独立に検知する。元に戻して確認済み |
| `aidlc engine sensor-traceability --stage code-generation --output-path …/traceability.json` | `{"pass":true,"gaps":[],"orphans":[],…,"findings_count":0}` | 要件との対応に抜けなし |
| `samples/` の grep（`/Users/`、`/home/`、`C:\Users`、`agawa`、`sakura`、`/private/`、`/var/folders`） | すべて 0 件 | サンプルに個人のパスや利用者名はない |
| 版の一貫性 | `build.gradle.kts` が 0.1.2、README.md・README.en.md の JAR 名とサンプルの手順が 0.1.2、report.md の「ツールの版」が 0.1.2。0.1.1 の残りは過去の版を説明する文と `0.1.1-SNAPSHOT` の例だけ | 一貫している |
| README の数字とサンプルの突き合わせ | メソッド 930 件（methods.jsonl 930 行）、ファイル 150（files.jsonl 150 行）、全体総量 code 14,780・ANALYZE 6,497.13・REPORT 3,414.21・SUGGEST_ENTRYPOINTS 2,582.60・未到達 946.05（6.4%）・未解決 91 件（NOT_IN_SOURCE 20）が report.md・reconciliation.json と一致 | 一致。`unmapped source constructor` は成果物のどこにも 0 件で、README の「0 件」と合う |

### 攻撃した点の結論

- **FR2.1 の到達範囲：** 新しい未解決の経路は `sourceTypeOf(declaration.declaringType())` が present で、かつ `ResolvedConstructorDeclaration` のときだけに入ります。JDK・依存 JAR の型（`new IllegalArgumentException` など）はここに入らず、外部の呼び出しのままです。フィクスチャで外部の呼び出しの数を等号（9 = requireNonNull 1 + isBlank・isEmpty 3 + new IllegalArgumentException 4 + List.of 1）で確かめており、FR4.3 は満たしています。自己解析でもソースのコンストラクタで未解決になった例は 0 件で、誤検知は見つかりませんでした。
- **compact constructor の選択：** Java の言語規則で compact constructor は 1 つだけで、書かれたコンストラクタは toAst があり前段で処理されるので、`findFirst()` と個数の絞り込みで誤った辺にはなりません。ジェネリクス・可変長・配列・入れ子の型の名前は `parsed.signatureOf` を通して構造の解析と同じ名前になり、`Bag` のテストで確かめられています。
- **ほかに黙って変わる動作：** 診断の詳細の仕組みを `unresolvedCauses`（RESOLVER_ERROR 専用）から `unresolvedDetails` に一般化しましたが、RESOLVER_ERROR の括弧の出方は同じです（`reason == RESOLVER_ERROR && cause != null` の条件を保っている）。`unresolved(found, reason, (String) null)` のキャストはオーバーロードの曖昧さを避けるためだけです。
- **人の判断との整合：** `IntermediateData$UnparsedFile` の辺なしはラムダの引数の型の推論の制約で、0.1.1 から同じ式が同じ理由で NOT_IN_SOURCE になっています。方針 A の決定どおり samples/self-analysis/README.md に原因と判断が記録されています。

### Summary

修正は FR1〜FR4 の範囲に収まり、再発を防ぐテストは修正を外すと落ち、外部の呼び出しの数も等号になっています。サンプルに個人のパスはなく、数字と版は一貫しています。Critical・Major はなく、Minor の 2 件（個数が同じで型が違うコンストラクタと、record の中の record の `this(...)` が未確認）が残るだけです。
