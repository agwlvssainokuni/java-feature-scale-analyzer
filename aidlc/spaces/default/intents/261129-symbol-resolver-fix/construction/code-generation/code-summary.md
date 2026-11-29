# Code Summary — 型の解決の不具合の修正（symbol-resolver-fix）

計画：`code-generation-plan.md`（7 ステップ、すべて完了）。テストの決まり：Testing Contract（custom。按分の規則の変更はないので実装の後にテスト。ただし再発を防ぐテストは直す前に書いて失敗を確かめた）。

## 全体の確認（`./gradlew clean check`）

- 結果：BUILD SUCCESSFUL（Spotless（フィクスチャのヘッダーを含む）・Error Prone・`checkRuntimeDependencyAllowlist`・`checkNotice`・`test`・`bootJarTest`・`jacocoTestCoverageVerification` がすべて通った）
- テスト：`test` 587 件（失敗 0・スキップ 0）、`bootJarTest` 10 件（失敗 0）。変える前は `test` 579 件（足したのは再発を防ぐテスト 7 件と ArchUnit の規則 1 件）
- 行カバレッジ：92.6%（7,563 / 8,169 行。下限 80%）。変える前は 93.0%（7,572 / 8,140 行）。品質の目標は何も下げていない

## ステップごとの変更

| Step | 変えたもの | コミット |
|---|---|---|
| 1 | 変える前に `./gradlew check` が通ることを確かめ（579 件・行カバレッジ 93.0%）、直す前の自己計測の数字を控えた。フィクスチャ `src/test/resources/fixtures/callgraph/records/`（`Line`（record、compact constructor、record の中から読み出しを呼ぶ）・`Checks`・`Order`（入れ子の型 `Summary`）・`OrderService`（record の読み出しを引数にする呼び出し、ラムダ・メソッド参照・stream）と `entrypoints.yaml`。ライセンスヘッダー付き）を足した | `9f67151` |
| 2 | `src/test/java/cherry/fsa/callgraph/RecordAndLambdaResolutionTest.java`（7 件）と、その補助の `BrokenTypeSolver.java`（呼び出し先が決まった後で宣言した型を求めると `IllegalStateException` を投げる型を返す包み）を足し、直す前のコードで 7 件すべてが失敗することを確かめた（下の「直す前の失敗」） | `a8e7555`（Step 2〜4 をまとめた） |
| 3 | `TypeResolution`：生成で、`ParsedSources` のすべての CompilationUnit に、いまと同じ `CombinedTypeSolver`（根）を使う `JavaSymbolSolver` を `Node.SYMBOL_RESOLVER_KEY` の data として付け、`close()` で外す（外した後に `JavaParserFacade.clearInstances()`。`finally` で必ず行う）。付ける途中で失敗したら表を手放して投げ直す。すでに別の SymbolResolver が付いている構文木があれば、前の後始末の漏れとして付けたものを外して `IllegalStateException` で止める。Javadoc の「inject しない」を、直した理由（どの解決が構文木の SymbolResolver を要るか、付けるのは呼び出しグラフを作るあいだだけで外すこと、読むものは変わらないこと）とともに書き直した。`SymbolSolverCallGraphBuilder#resolveExpression`：`resolved(...)`（`declaringType()` などを呼ぶ）を try で包み、`RuntimeException`・`StackOverflowError` を未解決の `RESOLVER_ERROR` にした。`ArchitectureRulesTest`：`analysedCodeIsNeverLoadedOrRun` から inject の禁止を外し、新しい規則 `onlyTypeResolutionAttachesASymbolResolver` を足した（`TypeResolution` 以外は、`JavaSymbolSolver.inject`・`ParserConfiguration#setSymbolResolver`・`Node#setData`/`removeData` を呼ばず、`JavaSymbolSolver`・`SymbolResolver` に依存しない。`TypeResolution` の中でも inject は使わない）。規則が違反を見つけることは、除外を一時的に外して `TypeResolution` の 4 か所が違反として出ることで確かめ、元に戻した | `a8e7555` |
| 4 | `./gradlew test` で落ちたのは 1 件だけで、不具合の症状を期待値にしていたものだった（下の「変えた既存のテストの期待値」）。それ以外の既存のテスト（`ResourceUsageTest`・`CallGraphEndToEndTest` を含む）は期待値を変えずに通った | `a8e7555` |
| 5 | `build.gradle.kts` の `version` を `0.1.1` に。`./gradlew -q printVersion` → `0.1.1`、`./gradlew bootJar` → `build/libs/feature-scale-analyzer-0.1.1.jar`、`java -jar … --version` → `fsa 0.1.1`、`bootJarTest`・`checkNotice` が通ることを確かめた。0.1.0 を名指ししていたテストはなかった。README.md・README.en.md のインストールの例の JAR の名前を 0.1.1 にした（「初版は 0.1.0」の文は事実なので残した。`v0.1.0` のタグと下書きは触っていない） | `6077cc2` |
| 6 | 同梱の依存 JAR を `build/self-analysis-cp/` に取り出し直し（36 個）、前の出力を消して `java -jar build/libs/feature-scale-analyzer-0.1.1.jar analyze --config samples/self-analysis/fsa.yaml` を実行（実行ID `20261129T071344Z-85f8e481`、4.13 秒・最大 RSS 約 610 MB）。`--verbose` でも実行し（出力先 `build/self-analysis-verbose/`）、`Symbol resolution not configured` が 0 回であることを確かめた。絶対パスを `<repo>` に置き換え、`samples/self-analysis/README.md` を書いた。`./gradlew spotlessCheck` が通る（`samples/**` は Spotless の対象 `src/**` の外、解析は `exclude: ["samples/**", …]` で外れている） | `0c7e7d7` |
| 7 | README.md・README.en.md の「出力の読み方」の終わりに、サンプルへの短い案内（「サンプル（このツール自身の計測）」）を足した。`./gradlew clean check` を実行した（上）。この code-summary と source-manifest を書いた | Step 7 のコミット |

## 直す前の失敗（FR2.2）

直す前のコードで `./gradlew test --tests 'cherry.fsa.callgraph.*'` を実行し、81 件中、新しい 7 件だけが失敗した（ほかの 74 件は通った）。

| テスト | 直す前の失敗の内容 |
|---|---|
| `recordAccessorsAndLambdasAreNotResolverErrors` | 未解決が空でなく 14 件：`RESOLVER_ERROR Objects.requireNonNull(id, "id")`・`Checks.label(id())`・`id()`・`Checks.label(line.id())`・`line.id()`・`line.quantity()`・`audit(line.id())`・`audit(l.id())`・`l.id()` など 10 件、`AMBIGUOUS Line::id`、`NOT_IN_SOURCE order.lines().stream().map(Line::id).filter(...)`、`RECEIVER_UNKNOWN id.isEmpty()`、`RECEIVER_UNKNOWN ….collect(Collectors.toList())` |
| `compactConstructorComponentReferencesAreResolved` | compact constructor の中の `Objects.requireNonNull(id, "id")` が `RESOLVER_ERROR`（`Checks.positive(quantity)` の辺は自前の解決でできていた） |
| `callsWithRecordAccessorArgumentsHaveEdges` | `place -> audit(String)`・`Line#label() -> Checks#label(String)` の辺がない（`place -> Line#label()` はあった） |
| `callsInsideNestedTypesAreResolved` | 入れ子の型 `Order$Summary#describe -> Checks#label(String)` の辺がない |
| `jdkCallsWithLambdasAndStreamsAreExternalCalls` | ラムダの中の `ids() -> audit(String)` の辺がない |
| `repeatedAnalysesGiveTheSameGraphAndLeaveNoResolverOnTheTrees` | 間に解析した別の入力（record の中で読み出しを呼ぶ）で `RESOLVER_ERROR name()` |
| `failuresInsideResolutionAreResolverErrorsNotInternalErrors` | `builder.build(...)` が `IllegalStateException: broken declaring type` を投げた（`SymbolSolverCallGraphBuilder$Builder.resolved` の 665 行の `declaringType()` から。CLI では終了コード 3 になる） |

直した後は 7 件すべてが通った。

## 変えた既存のテストの期待値（FR3）

| テスト | 変えたこと | 理由 |
|---|---|---|
| `SymbolSolverCallGraphBuilderTest#failuresWithAKnownReceiverAreNotReceiverUnknown` | 未解決の期待値から `RESOLVER_ERROR shapes.stream().map(Shape::area).collect(Collectors.toList())` を除いた（ほかの 4 件はそのまま）。理由をテストのコメントに書いた | 構文木に SymbolResolver がなく、メソッド参照を引数にする呼び出しの型の推論が `Symbol resolution not configured` で失敗するという不具合の症状を期待値にしていた。直した後は JDK の呼び出し（外部の呼び出し）として数えられる |

ほかに期待値を変えたテストはない。

## このプロジェクト自身の計測：直す前と後（NFR1）

| 項目 | 直す前（0.1.0、`20261129T063122Z-dac2ab4c`） | 直した後（0.1.1、`20261129T071344Z-85f8e481`） |
|---|---:|---:|
| 全体総量（code） | 14,688 | 14,735（この修正でソースが 47 行増えた） |
| ANALYZE（code） | 589.60 | 5,996.64 |
| REPORT（code） | 2,463.00 | 3,186.62 |
| SUGGEST_ENTRYPOINTS（code） | 1,148.43 | 2,352.68 |
| 基盤・共通枠（code） | 1,340.00 | 1,340.00 |
| UNREACHED（code） | 9,146.98（62.3%） | 1,859.06（12.6%） |
| 未解決の呼び出し | 2,896 | 91 |
| RESOLVER_ERROR | 2,261 | 36 |
| RECEIVER_UNKNOWN | 368 | 16 |
| NOT_IN_SOURCE | 178 | 20 |
| AMBIGUOUS | 86 | 15 |
| NO_IMPLEMENTATION | 3 | 4 |

NFR1 の 3 つの基準：

1. `Symbol resolution not configured` による RESOLVER_ERROR が 0 件 — **満たす**（`--verbose` のログにこの文字列が 0 回）
2. ANALYZE の code ＞ REPORT の code — **満たす**（5,996.64 ＞ 3,186.62）
3. UNREACHED の code の割合が 62% より下 — **満たす**（12.6%）

再現性（NFR5 の参考）：`--verbose` で出力先を変えたもう 1 回の実行と、runId・日時・出力先を除いて `result/` と `intermediate/` のファイルがすべて一致した（`run.json` は出力先の値と出どころが違うので除く）。

## 残る未解決の理由（91 件）

| 理由 | 件数 | 主な原因（`--verbose` のログから） |
|---|---:|---|
| RESOLVER_ERROR | 36 | JavaParser 3.28.2 の部品が扱えない形：`ResolvedLambdaConstraintType`、`Unknown node type: ExpressionStmt`／`YieldStmt`（ラムダの本体・switch の yield の中の式）、`Comparator.comparing(...).thenComparing(...)` の長い連鎖の型の推論、型変数を含むメソッド参照、`MethodAmbiguityException`、JavaParser の中の `ConcurrentModificationException`（ログの行を例外の種類で分けたもので、1 件の呼び出しが複数の行を出すことがあるため件数は書かない） |
| NOT_IN_SOURCE | 20 | 長い連鎖の途中で型が見つからなくなる（`Comparator.comparing(...)...`）、`call.getArguments()` など |
| RECEIVER_UNKNOWN | 16 | ラムダの引数を受け手にする呼び出し（`m.declaringType()` など） |
| AMBIGUOUS | 15 | メソッド参照の関数型が決まらない（`AllocationShare::signature`・`RatioKey::ruleId`・`Fraction::plus` など） |
| NO_IMPLEMENTATION | 4 | sealed interface `DocumentNode#line()` などを record の暗黙の読み出しが実装している（ソースの中に実装のメソッドがないものとして扱われる）。直す前は 3 件で、解決が増えて 1 件増えた |

見本はサンプルの README（`samples/self-analysis/README.md`）に書いた。

## 絶対パスの置き換え（FR5.5）

- スクリプト：`build/sample-path-replace/replace_repo_path.py`（リポジトリには入れていない。`./gradlew clean` で消えた）。リポジトリのルートの絶対パスを文字列のまま `<repo>` に置き換えた
- `samples/self-analysis/output/20261129T071344Z-85f8e481/report.md`：「使った設定」の表の projectRoot・entrypoints・platform・config・outputDir・classpath（7 か所）
- `samples/self-analysis/output/20261129T071344Z-85f8e481/intermediate/run.json`：`settings` の同じ項目（41 か所）
- 置き換えた後、`grep -rnE '/Users/|/home/|C:\\Users\\' samples/self-analysis/` が 0 件（終了コード 1）。ユーザー名の文字列も残っていない。runId と開始の日時はそのまま

## 計画との違い

- Step 2・3 だけでなく Step 4 も同じコミットにした。直した後に、不具合の症状を期待値にしていた既存のテスト 1 件が落ちるため、Step 3 の時点でコミットすると失敗する状態が `main` に入るから。
- FR1.4 のテストは、CLI の終了コードではなく `SymbolSolverCallGraphBuilder#build` が例外を投げないことと、`RESOLVER_ERROR` が 1 件記録されることで確かめた（CLI は捕まらない例外を終了コード 3 にする）。呼び出し先が決まった後の失敗を作るため、テスト用の包み `BrokenTypeSolver`（`java.lang.reflect.Proxy` で型とメソッドの宣言を作る）を足した。
- 計画に書いていない小さな守り：`TypeResolution` は、すでに SymbolResolver が付いている構文木を見つけたら、付けたものを外して `IllegalStateException` で止める（後始末の漏れを早く見つけるため）。この分岐はテストで通っていない。
- 再発を防ぐテストのほかに、ArchUnit の規則のテストが 1 件増えた（計画の「約 7 件」に加えて）。

## 確かめていないこと

- 3 つの OS の CI（push していない。push・タグ・GitHub には触れていない）。
- NFR4 の性能（mall＋apollo の analyze の時間とヒープ）。Build and Test で測る。このリポジトリ自身の計測は 4.13 秒・最大 RSS 約 610 MB だった（直す前の同じ計測の時間は控えていない）。
- Windows・Linux での自己計測と置き換え（macOS だけで実行した）。
- 直す前の自己計測の呼び出し箇所の数（前の出力は計画どおり消しており、report.md に呼び出し箇所の数がないため）。

## レビューの指摘の直し（承認の後のご本人の依頼）

コードレビュー（READY）で出た Minor の指摘 3 件のうち、ご本人の依頼（message 4d5a570e）と追加の指示（message b40cf229）に従い、R-01 と R-03 を直した。R-02 は直していない。

### R-01：RESOLVER_ERROR の原因の例外を見えるようにする（コミット a405ef5）

- `SymbolSolverCallGraphBuilder` で RESOLVER_ERROR にするところ（呼び出し先が決まる前の失敗・決まった後の失敗・自前の解決でも決まらないとき・`Type::new` の型の解決の失敗・深い再帰）で、原因の例外を記録の関数に渡し、診断のメッセージを `RESOLVER_ERROR(IllegalStateException): 式` の形にした。原因の例外がない RESOLVER_ERROR と、ほかの理由のメッセージは今までの形（`理由: 式`）のまま。
- 出力の項目（`unresolved.jsonl` の列・`diagnostics.jsonl` の項目・csv の列）は変えていない。変わるのは `diagnostics.jsonl` の `message` の文だけ。終了コードも変えていない（部品の失敗は今までどおり RESOLVER_ERROR で、内部エラーにしない）。
- テスト（`RecordAndLambdaResolutionTest`）を 2 件足し、1 件に確認を足した。
  - `resolverErrorsOnTheRegressionFixtureAreNotCausedByMissingResolverOrNulls`：再発を防ぐフィクスチャ `fixtures/callgraph/records/` で、`IllegalStateException`・`NullPointerException` による RESOLVER_ERROR がなく、`Symbol resolution not configured` を含む診断もないこと。
  - `otherReasonsKeepThePlainMessage`：RESOLVER_ERROR 以外の理由のメッセージに括弧の原因を付けないこと。
  - `failuresInsideResolutionAreResolverErrorsNotInternalErrors`：今までの期待値はそのままで、診断のメッセージが `RESOLVER_ERROR(IllegalStateException): broken.call()` になることの確認を足した。
- 既存のテストの期待値で、メッセージの文のために変えたものはない（メッセージの文を確かめている既存のテストがなかった）。
- このプロジェクト自身の計測のサンプルを作り直した（実行ID `20261129T072919Z-33e18138`。前の `20261129T071344Z-85f8e481` は消した）。ツールのソースが増えたため、数は次のとおり少し変わった：全体総量（code）14,735 → 14,748、メソッド 925 → 927、ANALYZE 5,996.64 → 6,009.64、未到達 1,859.06 → 1,859.05、呼び出し箇所 2,337 → 2,339。未解決の呼び出しは 91 件で、理由ごとの件数（RESOLVER_ERROR 36・NOT_IN_SOURCE 20・RECEIVER_UNKNOWN 16・AMBIGUOUS 15・NO_IMPLEMENTATION 4）は変わらない。総量の整合は code・comment・blank のすべてで OK。`samples/self-analysis/README.md` の数を合わせた。
- 絶対パスの置き換えは前と同じく `report.md`（7 か所）と `intermediate/run.json`（41 か所）。`samples/` の中の `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` は 0 件。

RESOLVER_ERROR 36 件の原因の内訳（例外のクラス別。サンプルの README の「直した後も残る未解決の呼び出し」にも書いた）：

| 原因 | 件数 |
|---|---:|
| 例外なし（部品が例外を投げずに「解決できない」と返し、受け手の型は分かるもの） | 12 |
| `UnsupportedOperationException` | 11 |
| `UnsolvedSymbolException` | 9 |
| `MethodAmbiguityException` | 3 |
| `IllegalStateException` | 1 |
| `NullPointerException` | 0 |

`IllegalStateException` の 1 件は `callgraph/TypeHierarchy.java:628`（条件演算子を引数にする呼び出し）で、`--verbose` のログでは `Resolved type is null for node: …`（JavaParser の部品が条件演算子の型を求められない）だった。SymbolResolver の付け忘れ（`Symbol resolution not configured`）ではない。

### R-02：README の次の開発版の例（直していない）

R-02 はご本人の判断で直さない（まだリリースしていないため 0.1.1 のまま）。`README.md`・`README.en.md` の版の例（`0.1.1-SNAPSHOT`）は変えていない。

### R-03：サンプルの計測のし直し方に Windows の手順を足す（コミット c331a5c）

- `samples/self-analysis/README.md` の「計測のし直し方」を「macOS・Linux」「Windows（PowerShell）」「入れ直すとき」に分けた。
- Windows の手順は `Remove-Item -Recurse -Force`・`jar --extract --file … --dir … BOOT-INF/lib/`・`Move-Item` で依存 JAR を `build\self-analysis-cp\` に取り出し、`java -jar build\libs\feature-scale-analyzer-0.1.1.jar analyze --config samples\self-analysis\fsa.yaml` で計測する。`Expand-Archive` を使う別のやり方（JAR を `.zip` の名前で写してから展開）も書いた。
- 確かめたこと：macOS の手順（`./gradlew bootJar`・`unzip`・`java -jar … analyze`）と、`jar --extract … BOOT-INF/lib/` が 36 個の JAR だけを取り出すこと（macOS で実行）。確かめていないこと：Windows での手順のすべて（Windows の環境がないため）と Linux での実行。README にもそう書いた。
- 入れ直すときの絶対パスの `<repo>` への置き換えと、手元の PC のパスが残っていないことの確かめ方を書いた。

### 全体の確認（`./gradlew clean check`、直した後）

- BUILD SUCCESSFUL（Spotless・Error Prone・JaCoCo の下限・NOTICE と同梱ライブラリの確認を含む）。
- テスト：`test` 589 件（失敗 0・スキップ 0。直す前の 587 件に R-01 の 2 件を足した）、`bootJarTest` 10 件（失敗 0）。
- 行カバレッジ：92.7%（7,580 / 8,178 行。下限 80%）。分岐 82.3%（3,131 / 3,805）。品質の目標は何も下げていない。
- 新しい同梱ライブラリはない。実行時にネットワークへ接続する処理もない。3 つの OS の CI は確かめていない（push していない）。
