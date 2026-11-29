# Code Summary — 暗黙の close() と抽象メソッドの宣言の修正（bugfix、v0.1.4）

計画：`code-generation-plan.md`（9 ステップ、Testing Contract sha256:18a8399b…）。テストの決まり：`unit-test-instructions.md`。

## 全体の確かめ（Step 9）

`./gradlew clean check` は **BUILD SUCCESSFUL**（Spotless（フィクスチャのヘッダーを含む）・Error Prone・`checkRuntimeDependencyAllowlist`・`checkNotice`・全テスト・`bootJarTest`・ArchUnit（規則は変えていない）・JaCoCo の下限）。

| 項目 | 値 |
|---|---|
| `test` | 630 件（失敗 0・エラー 0・スキップ 0）。この作業で 22 件を足した |
| `bootJarTest` | 10 件（失敗 0） |
| 行カバレッジ（JaCoCo） | 92.87%（7,668 / 8,257 行。下限 80%） |
| 分岐カバレッジ | 83.00%（3,212 / 3,870） |
| 命令カバレッジ | 93.19%（38,851 / 41,689） |

コミット（すべて `main`、push はしていない）：

| コミット | ステップ |
|---|---|
| `93de028` | Step 1〜3（①のテストと修正） |
| `c090394` | Step 4・5（②のテスト・総量の整合のテスト・修正・既存の期待値 3 か所） |
| `4e0fb7e` | Step 6（ソースの誤記） |
| `0666ab9` | Step 7（README・docs・版） |
| `a68bfd2` | Step 8（サンプルの計測し直し） |
| （この記録のコミット） | Step 9 |

## Step 1：いまの状態

- 変える前の `./gradlew check` は通った（キャッシュが効いた状態での実行。`clean` はしていない）。
- 0.1.3 のサンプル（`samples/self-analysis/output/20261129T104629Z-c28cc609/`、0.1.3 のソース）の数字：全体総量 code 14,678、ANALYZE 6,357.53、REPORT 3,381.71、SUGGEST_ENTRYPOINTS 2,546.66、基盤・共通枠 2,175.91、UNREACHED 216.20（1.5%）。ファイル 150、メソッド 917、呼び出し箇所 2,490 行（ID 2,461）、到達 1,348 組、未解決 91 件。

## 各ステップの変更

### Step 2・3：①暗黙の close()（FR1.1〜FR1.4）

- `CallSiteCollector`
  - `Kind` の最後に `IMPLICIT_CLOSE` を足した（今の並び順は変えていない）。
  - `walk` で `TryStmt` の資源（`getResources()` の各式）ごとに `Found` を作る。位置は資源の節の始まり（JavaParser の begin。`final`・注釈を含む）。
  - Javadoc に資源の扱いを足した。
- `SymbolSolverCallGraphBuilder.Builder`
  - `handle` に `IMPLICIT_CLOSE -> implicitClose(found)` を足した。
  - `implicitClose`：資源の静的な型の宣言を求め、`MethodResolutionLogic.solveMethodInType(型, "close", [])` で引数のない `close()` を決め、書かれた呼び出しと同じ `resolved(...)` に渡す。
    - `UnsolvedSymbolException` なら `NOT_IN_SOURCE`（重なりなら `AMBIGUOUS`）。
    - ほかの例外・`StackOverflowError` なら `RESOLVER_ERROR`。
    - 参照の型でなければ `RECEIVER_UNKNOWN`。
  - `resourceType`：宣言の形は宣言の型（`convertToUsage`）、`var` は初期化の式の型、`try (r)`・`try (this.f)` は式の型（`facade.getType`）。
  - `resourceTypeDeclaration`：型変数は `erasure()` で範囲の型にする。
  - `isVirtualCall`・`isExternalVirtualCall`・`receiverTypeOf`・`receiverOfExternalCall` に、`IMPLICIT_CLOSE` を「資源を受け手にした仮想の呼び出し」として扱う分岐を足した。
- 型の解決の部品で資源の型と `close()` を決められない形は、テストの範囲ではなかった（止まる必要はなかった）。

### Step 4・5：②抽象メソッドの宣言（FR2.1〜FR2.5、FR3.6）

- `TypeHierarchy#isAbstract(MethodSignature)` を足した。本体がなく、static でも native でもない通常のメソッド（インターフェース・抽象クラス・enum の抽象メソッド）なら真。
- `Builder#sourceCallee`：静的に決まった呼び出し先が `isAbstract` なら、`dispatchTargets` の結果に宣言を足して記録する（`dispatchTargetCount` は宣言を含む数）。
  - 本体のある実装がないときは、`mayBeImplementedAnonymously` なら未解決にしない（宣言への辺だけ）。そうでなければ `NO_IMPLEMENTATION` も記録する。
- 新しいテストとフィクスチャ
  - `AbstractDeclarationEdgesTest`（8 件）
  - `CloseAbstractEndToEndTest`（3 件）
  - `src/test/resources/fixtures/allocation/close-abstract/`（8 ファイル・ライセンスヘッダーつき）
- 既存のテストの期待値は 3 か所だけ直した（下の表）。按分の end-to-end（`AnalyzeEndToEndTest`・`AllocationEndToEndTest`）の期待値は変わらなかった。

### Step 6：ソースの誤記（FR4.1〜FR4.4）

- E1：`ConfigFileReader` の直し方の文を「設定ファイルは YAML（.yaml・.yml）か JSON（.json）で書き、その拡張子を付けてください。」にした。
- E2：`--config` の説明（analyze・report・suggest-entrypoints）を「設定ファイル（YAML / JSON）。引数が優先する」にした。
- この文を確かめるテストはなかったので、テストの期待値は変えていない。
- E7〜E17 と `u1`〜`u7` は下の節のとおり。いずれもコメントだけの変更。

### Step 7：README・docs・版（FR5、FR6）

- `build.gradle.kts` の `version` を `0.1.4` にした。確かめた結果：
  - `printVersion` は `0.1.4` を出す。
  - `build/libs/feature-scale-analyzer-0.1.4.jar` ができ、`--version` は `fsa 0.1.4` を出す。
- 文書の変更は下の「文書の変更」の節。

### Step 8：サンプル（FR7、NFR1）

- 0.1.3 の JAR と 0.1.4 の JAR で同じ 0.1.4 のソースを計測して比べた。
- サンプルを 0.1.4 の出力（実行ID `20261129T134614Z-7ed5aec3`）に入れ替え、前の出力を消した。
- `samples/self-analysis/README.md` を直した。

## 直す前に失敗したテスト（FR3.5）

**Step 2 の後**（①を直す前。`./gradlew test --tests 'cherry.fsa.callgraph.*'`、112 件中 11 件が失敗）。失敗したのは `ImplicitCloseEdgesTest` のすべて：

- `declaredResourceCallsTheCloseOfItsType`
- `varResourceUsesTheTypeOfItsInitializer`
- `existingVariableAndFieldResourcesUseTheTypeOfTheExpression`
- `eachResourceIsACallSiteWithCatchAndFinally`
- `resourceInALambdaBelongsToTheEnclosingMethod`
- `closeOverriddenBySourceSubtypesExpandsToTheOverrides`
- `typeVariableResourcesUseTheirBound`
- `abstractCloseOfASourceInterfaceReachesTheImplementation`（Step 4 で `...ReachesTheDeclarationAndTheImplementation` に名前を変え、宣言への辺も確かめるようにした）
- `positionOfFinalAndAnnotatedResourcesIncludesTheModifiers`
- `jdkResourcesAreExternalCalls`
- `resourcesOfUnknownTypesAreUnresolved`

**Step 4 の後**（①を直した後、②を直す前。`./gradlew test --tests 'cherry.fsa.callgraph.*' --tests 'cherry.fsa.app.CloseAbstractEndToEndTest'`、123 件中 11 件が失敗）。

- 総量の整合のテスト（FR3.7）と analyze から report までのテスト（FR3.4）
  - `CloseAbstractEndToEndTest#equalReachPutsTheDeclarationsAndCloseIntoTheFeatures`
  - `CloseAbstractEndToEndTest#callCountPutsTheDeclarationsAndCloseIntoTheFeatures`
  - `CloseAbstractEndToEndTest#sameCallSiteInEdgesAndNoImplementationIsReadBackByReport`
- ②の再発を防ぐテスト
  - `AbstractDeclarationEdgesTest#interfaceCallReachesTheDeclarationAndEveryImplementation`
  - `AbstractDeclarationEdgesTest#interfaceWithoutImplementationGetsAnEdgeAndStaysNoImplementation`
  - `AbstractDeclarationEdgesTest#interfaceImplementedOnlyByLambdasGetsAnEdgeAndIsNotUnresolved`
  - `AbstractDeclarationEdgesTest#abstractClassMethodsAndMethodReferencesReachTheDeclaration`
  - `AbstractDeclarationEdgesTest#inheritedAbstractMethodReachesTheParentDeclaration`
  - `AbstractDeclarationEdgesTest#abstractMethodOfAnEnumReachesTheDeclaration`
  - `AbstractDeclarationEdgesTest#objectMethodRedeclaredInAnInterfaceReachesTheDeclaration`
  - `ImplicitCloseEdgesTest#abstractCloseOfASourceInterfaceReachesTheDeclarationAndTheImplementation`
- `AbstractDeclarationEdgesTest#defaultMethodsAndExternalDeclarationsAreUnchanged` は「変わらないこと」を確かめるテストなので、直す前も通った（予定どおり）。
- 総量の整合のテストの期待値（正確な分数）は、フィクスチャの行と按分の規則から手で求めて先に書いた。②を直した後、そのまま通った。
  - EQUAL_REACH：OPEN `135/7 551/14 13/2`、SAVE `423/14 933/14 10`、UNREACHED `17/2 24 7/2`
  - CALL_COUNT：OPEN `761/42 767/21 6`、SAVE `659/21 1459/21 21/2`
  - 宣言と `close()` の行の期待値：`Session#close()` は各機能 `2 0 1/2`、`Store#load()` は EQUAL_REACH で各 `1/2`、CALL_COUNT で `1/3`・`2/3` など

失敗している状態はコミットしていない（Step 2・3、Step 4・5 をそれぞれ 1 つのコミットにした）。

## 期待値を変えた既存のテスト（FR3.6）

| テスト | 直す前 | 直した後 | 理由 |
|---|---|---|---|
| `SymbolSolverCallGraphBuilderTest#interfaceCallsExpandToImplementationsOrNoImplementation` | `containsExactly("p.Bank#pay() 2", "p.Card#pay() 2")` | `containsExactly("p.Bank#pay() 3", "p.Card#pay() 3", "p.PaymentService#pay() 3", "p.Gateway#send() 1")`（`NO_IMPLEMENTATION` 1 件は変わらない） | ②：抽象メソッドの宣言 `PaymentService#pay()` が呼び出し先に入り、数が 3 になった。実装のない `Gateway#send()` には宣言への辺ができ、`NO_IMPLEMENTATION` も残る（FR2.3） |
| `SymbolSolverCallGraphBuilderTest#typeNamesAndOverrideListsAreResolvedOnlyOnce` | `callSites()).hasSize(150)` | `hasSize(200)` | ②：`payment.pay()` 50 回それぞれに宣言 `PaymentService#pay()` への辺が足された。ほかのアサーション（外部の呼び出し 100、名前の解決 1 回、上書きの一覧 2 回）は変わらない |
| `CallGraphEndToEndTest#interfaceAndParentCallsReachAllImplementations` | `pay` の `dispatchTargetCount` が `containsExactly(2, 2)` | `containsExactly(3, 3, 3)`（コメントも「2つの実装と宣言で 3」に直した） | ②：宣言 `PaymentService#pay(int)` への行が足され、数は宣言を含めた 3。到達の `contains` のアサーションは変えていない |

## 誤記の一覧 E7〜E17（FR4.2）

| # | ファイル | 扱い | 直した後 |
|---|---|---|---|
| E7 | `core/Bucket.java` | 直した | `PLATFORM`：「基盤・共通枠（基盤コード定義の規則に当てはまった行）。」 |
| E8 | `core/ShareKind.java`（型の Javadoc） | 直した | 「u1 が付けるのは DIRECT と ALLOCATED だけ（BR8.6）。」を削った |
| E9 | `core/ShareKind.java`（`IMPLICIT`） | 直した | 「暗黙の紐づけ（IMPLICIT_CLASS_FALLBACK のメソッドの行）。」 |
| E10 | `core/ReachKind.java` | 直した | 「u1 が付けるのは…」を削った。あわせて `IMPLICIT_CLASS_FALLBACK` の「（u3）」を、紐づけの説明（BR7.2・FR3.8）に書き換えた |
| E11 | `core/ImplicitRole.java` | 直した | 「u1 が付けるのは…」と、`INJECT_CONSTRUCTOR`・`GETTER_SETTER` の「（u2）」を削った |
| E12 | `core/AllocationMode.java` | 直した | 型は「按分方式（--allocation）。」、`CALL_COUNT` は「呼び出し回数の比で分ける（起点と暗黙の紐づけは 1 を足す）。」 |
| E13 | `callgraph/CallSite.java` | 直した | `@param dispatchTargetCount`：「その式の呼び出し先の数（1 以上。同じ呼び出し箇所の行の数と同じ。上書きへ広げなければ 1。抽象メソッドの宣言への辺を含む）」 |
| E14 | `callgraph/UnresolvedCall.java`（`NOT_SUPPORTED_YET`） | 直した | 「自前の解決の途中の値。最終の理由としては出ない（受け手が分かれば NOT_IN_SOURCE、分からなければ RECEIVER_UNKNOWN に読み替える）。」 |
| E15 | `callgraph/ClasspathSpec.java` | 直した | 「依存 JAR の場所の並び（--classpath を展開したもの。FR3.11）。」 |
| E16 | `core/AllocationInput.java`（30・31・137・181 行） | 直した | 30 行は「基盤コード定義（--platform を読んだもの。指定がなければ空）」、31 行は「型のアノテーション（クラス単位の基盤指定に使う）」。137・181 行は「u1 では使わない」を削った |
| E17 | `core/FsaSchemaMismatchException.java` | 直した | 「…終了コードは 1。report が中間データを読み直すときに投げる。」 |
| E18 | `callgraph/CallEdgeContributor.java` | 直さない | 誤りではない（FR4.3） |

## `u1`〜`u7` の grep（FR4.4）

`grep -rnE '(^|[^A-Za-z0-9_])u[1-7]([^0-9]|$)' src/main/java`：

- 直す前：127 行（55 ファイル）
- 直した後：**0 件**

段階の名前は削るか、今の振る舞いの説明に書き換えた。書き換えの例：

- 「u2 の FQCN」は「構造の解析の FQCN」にした。
- 「u1 の自前の解決」は「自前の解決」にした。
- `DiagnosticKind` の「（u4、BR1.2…）」は「（BR1.2…）」にした。
- `SymbolSolverCallGraphBuilder` の型の Javadoc の「u1 の SourceOnlyCallGraphBuilder を置き換える」は「型の解決の部品で決まらない式は、自前の解決（FallbackResolver）に任せる」にした。

`src/test` にも段階の名前は残っているが、合否の対象（`src/main/java`）の外なので触れていない。

## 文書の変更

README（日・英）：

- E3：設定ファイルの見出しを「YAML / JSON」にした。
- E5：出力の表の `result/reconciliation.json` と `intermediate/` に「`--format` によらず必ず書く」を足した。
- E6：日本語だけの文の範囲を「`--help` の文と、入力の誤り・引数の誤り・内部エラーの文」にした。
- インストールの例の JAR の名前を 0.1.4 にした。リリースの手順の「次の版の例」（`0.1.1-SNAPSHOT`）は変えていない。

`docs/specification.md`・`.en.md`：

- E4（3.4）：拡張子を「`.yaml`・`.yml`（YAML）か `.json`（JSON）、大文字と小文字を区別しない、`.csv` と知らない拡張子は誤り」にした。
- 7.1：式の表に暗黙の `close()` の行を足した。暗黙の `close()` の決め方の段落も足した。
- 7.4：手順に、抽象メソッドの宣言を加える 4 を足した。5 の `dispatchTargetCount` は宣言を含む数とした。6 に、`mayBeImplementedAnonymously` のときは宣言への辺だけが残ることと、`NO_IMPLEMENTATION` のときは同じ呼び出し箇所が両方のファイルに出ること（`dispatchTargetCount` は 1）を書いた。
- 7.8：`NO_IMPLEMENTATION` の行を、手順の番号 6 への参照にし、併存と `dispatchTargetCount` 1 を書いた（FR5.2b）。
- 版の表記を 0.1.4 にした（5・77・`NOT_SUPPORTED_YET`・7.9・`toolVersion` の例・ひな形の例・`CONTRIBUTION_IGNORED`・15 章・16 章）。サンプルのメソッドの数は 921 にした。
- 14.4 の性能の記録（「0.1.3 で…」）は過去の事実なので変えていない。

`docs/report-guide.md`・`.en.md`：

- 冒頭の版とサンプルのリンクを 0.1.4 の実行ID にした。
- 3.2：辺の説明に、宣言への辺と暗黙の `close()` を足した。
- 4 章の UNREACHED
  - 原因の表から「抽象メソッドの宣言」と「try-with-resources の close()」の行を削り、「どこからも呼ばれないメソッド（`DocumentNode#column()`）」の行を足した。
  - 「抽象メソッドだけのインターフェース（`cli/VerboseLogging.java`）も同じ」を削った。
  - 0.1.4 から届くことを表の後に書いた。
  - サンプルの値を 103.87 行（0.7%）にした。
- 7.2：宣言への辺、`dispatchTargetCount` は宣言を含む数、実装がないときの 2 つの扱い（宣言への辺だけ／宣言への辺と `NO_IMPLEMENTATION`）、try-with-resources の扱いを書いた。
- 7.3
  - 版を 0.1.4 にした。
  - `NO_IMPLEMENTATION` の表の行・例・ただし書きを直した。サンプルの行番号は `ConfigFileReader.java:141` にした。
- 7.4：`NO_IMPLEMENTATION` には宣言への辺があることを足した。
- 8.6：サンプルの数字（`AllocationEngine.java` の明細、`allocate(...)` が届くこと、メソッド外の計算）を 0.1.4 の値にした。
- 11 章・12 章（よくある質問）：try-with-resources と抽象メソッドの宣言を「届かない原因」から外した。12 章の「0.1.2 → 0.1.3」の記述は過去の事実なので残した。
- 7.3 の `NO_IMPLEMENTATION` の例と 3.7 の計算の例は、0.1.4 の JAR で `build/probe-014/` を解析して確かめた。
  - 宣言 `Node#line()` への辺と `NO_IMPLEMENTATION` が同じ呼び出し箇所に出る。
  - 3.7 の明細は文書と同じ値になる。

確かめたこと：

- 日英で、表の行の数（report-guide 161 行・specification 451 行・README 36 行）と見出しの数（46・93）がそろっている。
- アンカーは既存の見出しのものだけを使った（見出しは変えていない）。
- サンプルへのリンク先は、コミットした出力のディレクトリにある。
- 受け付ける拡張子の書き方が、エラーの文・3 つの `--config` の説明・README の見出し（日英）・仕様書 3.4（日英）でそろっていることを grep で確かめた。
- 3 つの README に `feature-scale-analyzer-0.1.3.jar` は残っていない（0 件）。

## 0.1.3 の JAR と 0.1.4 の JAR の比べ（NFR1）

比べの元の JAR：

- `gh release download v0.1.3 --pattern '*.jar' --dir build/baseline` で落とした。
- SHA-256 は `4cc7fbabdd5c09475b3e4bc0a9e08b37c1a682a34c98b43844caca1bd5a93b4e` で、指定と一致した。
- Step 9 の `./gradlew clean` で `build/` が消えたため、7.3 の例を比べるときに同じコマンドでもう一度落とした。SHA-256 は同じだった。

計測のしかた：

- 依存 JAR は 0.1.4 の JAR から `build/self-analysis-cp/` に取り出し直した（36 本）。
- 同じ 0.1.4 のソースを `samples/self-analysis/fsa.yaml` で計測した。出力先は `build/compare/v013/`・`build/compare/v014/`。
- 確かめに使ったスクリプトは `build/compare/check_nfr1.py`。置き換えのスクリプトとともに、Step 9 の `./gradlew clean` で消えている。

| # | 合否の基準 | 結果 |
|---|---|---|
| (2) | ①の 3 メソッドと付録の 29 メソッドが 0.1.4 の `reach.jsonl` にある | **OK**（32 項目すべて。0.1.3 の JAR では、`RunStore#createRun` の別の形を除いてどれもない） |
| (3) | `DocumentNode#column()` は `reach.jsonl` にも `callsites.jsonl` の呼び出し先にもない | **OK** |
| (4) | UNREACHED の code が 63 行以上減る | **OK**：216.1870 → 103.8719、**112.3150 行減**。メソッドの中は 122 → 59 で 63 行減。残りはメソッドの外の行 |
| (5) | 0.1.3 の JAR の到達（機能とシグネチャの組）がすべて残る | **OK**：1,352 組 → 1,402 組（50 組増、消えたもの 0） |
| (6) | 0.1.4 の JAR の `reconciliation.json` の差が正確に 0 | **OK**：status OK、code・comment・blank の差は正確な分数で 0 |

そのほかの比べ（同じ 0.1.4 のソース）：

| 項目 | 0.1.3 の JAR | 0.1.4 の JAR |
|---|---:|---:|
| ANALYZE（code） | 6,449.87 | 6,518.14 |
| REPORT（code） | 3,383.04 | 3,410.27 |
| SUGGEST_ENTRYPOINTS（code） | 2,547.99 | 2,564.81 |
| PLATFORM（code） | 2,175.91 | 2,175.91 |
| UNREACHED（code／comment／blank） | 216.19／572.45／120.09 | 103.87／170.71／70.85 |
| 到達したメソッド | 795 | 828（33 件増） |
| 到達しないメソッド | 126 | 93 |
| 呼び出し箇所（行／ID） | 2,517／2,488 | 2,597／2,510 |
| 外部の呼び出し（`--verbose`） | 4,815 | 4,843 |
| 呼び出しの式（`--verbose`） | 8,793 | 8,829 |
| 未解決 | 91 | 91（理由・式・位置が同じ） |

新しく到達した 33 件の内訳：①の 3 件、付録の 29 件、`Messages#text(...)`（ファイル単位の基盤の規則 `messages` に当てはまるので値は PLATFORM のまま）。

## サンプルの数字（0.1.4、実行ID 20261129T134614Z-7ed5aec3）

| 項目 | 値 |
|---|---|
| 全体総量（code） | 14,773 |
| ANALYZE | 6,518.14 |
| REPORT | 3,410.27 |
| SUGGEST_ENTRYPOINTS | 2,564.81 |
| 基盤・共通枠 | 2,175.91 |
| UNREACHED | 103.87（0.7%） |
| UNATTRIBUTED・UNPARSED | 0 |
| ファイル／メソッド | 150／921 |
| 呼び出し箇所 | 2,597 |
| 未解決 | 91 |
| 整合 | OK |

- `samples/self-analysis/README.md` の表の値は、出力の `result/features.csv`・`result/buckets.csv` の `codeDisplay` と一致する。`reconciliation.json` は `status: OK`。
- サンプルの出力は、比べに使った `build/compare/v014/` の出力と、runId と日時を除いて同じだった。中間データ 5 種類を runId を除いて比べ、result は runId を除いて比べた。
- 絶対パスの置き換え：`report.md` は 7 か所、`intermediate/run.json` は 41 か所（0.1.3 と同じ数）。スクリプトは `build/compare/replace_repo.py`（使う直前に作った）。
- `samples/` を `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` で grep した結果は 0 件。

## 計画からのずれ

1. **Step 8 の計測を Step 7 のコミットの前にした。**
   - 読み方ガイドの 8.6 の例・4 章のサンプルの値・サンプルの実行ID のリンクを、0.1.4 の値で書くためにこうした。
   - 計測したソース（`src/main`）は Step 6 の後から変わっていないので、結果は同じ。
   - コミットの順は計画のとおり（Step 7 → Step 8）。Step 7 のコミットの docs は、Step 8 のコミットで入るサンプルのディレクトリを指す。
2. **②の判定の部品を `TypeHierarchy#isAbstract` として足した**（計画の「必要なら `TypeHierarchy.java`」）。`MethodUnit#hasBody` が偽でも、native のメソッドとアノテーション型の要素は対象にしない。
3. **FR3.4 の「`callsites.jsonl` の呼び出し箇所 ID の数」は、ID を持つ記録（行）の数として確かめた。**
   - 要約の「呼び出し箇所 N 件」は、呼び出しグラフの呼び出し箇所の数（= 行の数）を出している。
   - 重なりのない ID の数とは違う（サンプルでは行 2,597、ID 2,510）。
4. **型が分からない資源（FR1.2）の理由**：
   - 型の解決の部品が `UnsolvedSymbolException` を投げたら `NOT_IN_SOURCE`（重なりなら `AMBIGUOUS`）。
   - ほかの失敗は `RESOLVER_ERROR`。
   - 参照の型でないものは `RECEIVER_UNKNOWN`。
   - テストで確かめたのは `NOT_IN_SOURCE` だけ。
5. **`Object` のメソッドを再宣言したインターフェース（FR2.5）**：テストは宣言への辺があることだけを確かめている。実装がソースにないとき、`NO_IMPLEMENTATION` が足されるかどうかは確かめていない。
6. **サンプルの README の値**：0.1.3 の JAR の UNREACHED は、0.1.4 のソースでは 216.19 になる。今までのサンプル（0.1.3 のソース）では 216.20 だった。比べの表には、同じソースで比べた値（216.19）を書いた。

## 確かめていないこと

- 3 つの OS の CI（push はしていない。Build and Test で行う）。Windows・Linux での実行。
- NFR4 の性能（mall＋apollo の analyze の時間とヒープ）。Build and Test で測る。
- サンプルの README の `TypeHierarchy.java:645` の `IllegalStateException` について、`--verbose` のログの文（`Resolved type is null for node: …`）を測り直していない。例外のクラスと式は同じであることだけを確かめた。
- 読み方ガイド 7.3 の例（サンプルから取った `RESOLVER_ERROR` を除く）は、`build/probe-014/`・`build/probe-014b/` で 0.1.4 の JAR で動かした。`NOT_IN_SOURCE`・`AMBIGUOUS`・`RECEIVER_UNKNOWN`・`DYNAMIC` の例は、0.1.3 の JAR でも動かし、2 つの JAR の未解決の結果が同じであることを確かめた（①②の影響はない）。
- そのとき見つけた、前からある食い違い（この作業では直していない。0.1.3 の JAR でも同じ結果）：
  - `NOT_IN_SOURCE` の例の `client.send("hi")` は、手元の書き方では未解決に出なかった。出たのは `new Client()` だけ。
  - `DYNAMIC` の例の `Class.forName("demo.Main")` も未解決に出なかった。出たのは `m.invoke(this)` だけ。
  - `AMBIGUOUS` の例では、`Item::id` に加えて、外側の `items.sort(...)` が `RESOLVER_ERROR` になった。
  - 例を確かめたときのソースの書き方（record の部品やクラスの形）が、手元の写しと違う可能性がある。文書を直すかは、ご本人の判断に委ねる。
- `.idea/` の変更はなかった。
- レビューの指摘の修正（承認の後）：R-01 は `src/test` のコメント（Java のテストと、フィクスチャの settings.gradle(.kts)・pom.xml・YAML のコメント行。30 ファイル）から作った途中の段階の名前 u1〜u7 を取り除き、`grep -rnE '(^|[^A-Za-z0-9_])u[1-7]([^0-9]|$)' src/test` が 0 行になった（コード・期待値・データ行は変えていない）。R-02 は読み方ガイド 7.3 の `AMBIGUOUS` の例に、外側の `items.sort(...)` も `RESOLVER_ERROR` で出ることがある旨を ja・en の両方に 1 行足した（`build/r02-check/` で 0.1.4 の JAR を動かして確かめた）。`./gradlew check` は通り、行カバレッジは 92.9%。
