# Code Summary — record のコンストラクタの辺の修正（bugfix、0.1.2）

計画：`code-generation-plan.md`（Step 1〜7 すべて完了）。要件：`inception/requirements-analysis/requirements.md`。

## 全体の確認（Step 7、NFR2）

`./gradlew clean check`：**BUILD SUCCESSFUL**

- Spotless（Java と、ライセンスヘッダーを含むフィクスチャ）・Error Prone・依存の一覧の確認（checkRuntimeDependencyAllowlist）・checkNotice がすべて通りました。
- テスト：`test` は 597 件（失敗 0・エラー 0・飛ばし 0、59 クラス）、`bootJarTest` は 10 件（失敗 0）です。
- 行カバレッジ：92.8%（7,608 / 8,200 行）。下限は 80% で、変えていません。
- ArchUnit（`onlyTypeResolutionAttachesASymbolResolver` を含む）は変えずに通っています。型の解決の部品と、それが読むものは変えていません（NFR3）。新しい同梱のライブラリはありません。

## ステップごとの変更

| Step | コミット | 変更 |
|---|---|---|
| 1 | `615ec71` | 新しいフィクスチャ `src/test/resources/fixtures/callgraph/record-constructors/` を作りました（ライセンスヘッダーあり）。中身は Money（compact constructor）、Unit（compact constructor と、`this(...)` で委ねる短い形。MethodUnit の形）、Bag（`List<String>`・型変数 `T`・入れ子の型 `Holder.Tag`・`int[]`・可変長引数）、Plain（コンストラクタを書いていない）、Outer と Outer.Inner（クラスの中の record。外側にも同じ引数の形のコンストラクタがある）、Validate（compact constructor からだけ呼ばれる）、Factory（入口）です。変える前に `./gradlew check` が通ることを確かめました。 |
| 2〜4 | `fa34a1e` | テスト `RecordConstructorEdgesTest`（7 件）と、テスト用の部品 `UnmappedConstructorTypeSolver` を足し、`CallGraphEndToEndTest#compactConstructorsOfRecordsBelongToTheFeature` を足しました。`SymbolSolverCallGraphBuilder` を直しました（下の「修正の中身」）。 |
| 5 | `8f9d644` | `build.gradle.kts` の版を 0.1.2 にしました。README.md・README.en.md・`samples/self-analysis/README.md` のインストールと計測のコマンドの JAR の名前も 0.1.2 にしました。リリースの手順の「次の版の例（`0.1.1-SNAPSHOT`）」は、前の作業でのご本人の判断どおり変えていません。`printVersion` が `0.1.2` を出し、`build/libs/feature-scale-analyzer-0.1.2.jar` ができ、`java -jar … --version` が `fsa 0.1.2` を出すことを確かめました。 |
| 6 | `6be9a35` | 同梱の依存 JAR（36 個）を `build/self-analysis-cp/` に取り出し直しました。前の出力 `20261129T081210Z-9ba47b4e` を消し、0.1.2 で計測し直しました（新しい出力は `20261129T085630Z-d1988a3c`）。絶対パスを `<repo>` に置き換え（report.md 7 か所、run.json 41 か所。スクリプトは `build/self-analysis-redact/`）、サンプルの README を書き直しました。 |
| 7 | （このコミット） | `./gradlew clean check` を実行し、この要約と source-manifest.json を書きました。 |

## 修正の中身（`src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java`）

1. **compact constructor への結び付け（FR1.1・FR1.2）**
   - 対象：`Builder#resolved` で、宣言した型がソースの型で、`toAst()` が空のコンストラクタに解決され、合成の既定のコンストラクタもないとき。
   - そのとき：`RecordDeclaration#getCompactConstructors()` の節を `parsed.signatureOf` で引き、引数の数が同じなら、その辺を記録します。仮想の呼び出しとしては扱いません。
   - 名前の付け方は構造の解析と同じです（FR4.6 のテストで確かめました）。
2. **取りこぼしを見えるようにする（FR2.1）**
   - 上のどれにも結び付けられないソースの型のコンストラクタは、`externalCalls++` に進めず、`NOT_IN_SOURCE` の未解決として記録します。
   - 診断のメッセージは **`NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): 式`** です。
   - 括弧の中の文を持つ表は、`unresolvedCauses` から `unresolvedDetails` に名前を変え、RESOLVER_ERROR の原因の例外の名前と共用にしました。出力の項目と種類は増やしていません。
3. **入れ子の record の this(...)（FR3.1）**：`solve()` を直しました（下の「入れ子の record の this(...) について分かったこと」）。

`FallbackResolver.java` は変えていません。

## 再発を防ぐテストが、直す前のコードで失敗したこと（FR4.5）

Step 2 で、直す前のコードに対して `./gradlew test --tests 'cherry.fsa.callgraph.RecordConstructorEdgesTest' --tests 'cherry.fsa.app.CallGraphEndToEndTest'` を実行しました。新しい 8 件のうち 7 件が失敗しました。失敗したテストだけのコミットは作っていません。

| テスト | 要件 | 直す前の結果 |
|---|---|---|
| `newOfARecordWithACompactConstructorCallsTheCompactConstructor` | FR4.1 | 失敗：`Factory#money() -> Money#<init>(java.lang.String,long)` の辺がない |
| `bothFormsOfARecordWithADelegatingConstructorHaveTheirOwnEdges` | FR4.2 | 失敗：`Factory#canonicalUnit() -> Unit#<init>(java.lang.String,int,boolean)` の辺がない。短い形の `new` と、そこからの `this(...)` の辺はあった |
| `externalCallsAreCountedExactly` | FR4.3 | 失敗：9 件のはずが 13 件（正準の形の `new` 4 つが外部の呼び出しに数えられていた） |
| `componentsWithGenericsVarargsArraysAndNestedTypesAreNamedLikeTheStructureAnalysis` | FR4.6 | 失敗：`Factory#bag() -> Bag#<init>(…)` の辺がない。構造の解析の名前は正しかった |
| `recordsWithoutWrittenConstructorsKeepTheSyntheticConstructor` | FR4.7 | 直す前から通った（想定どおり） |
| `thisAndNewOfARecordNestedInAClassResolveToTheRecord` | FR3.1 | 失敗：`Factory#inner()` の辺がなく、`Outer$Inner#<init>(java.lang.String) -> Outer#<init>(java.lang.String,int)` という**誤った辺**があった |
| `sourceConstructorsThatCannotBeMappedAreUnresolvedNotExternal` | FR4.8 | 失敗：外部の呼び出しが 0 件のはずが 1 件で、未解決にならなかった |
| `CallGraphEndToEndTest#compactConstructorsOfRecordsBelongToTheFeature` | FR4.4 | 失敗：`Money#<init>(java.lang.String,long)` が機能 MAKE に到達しない |

直した後は、8 件すべてと既存のテストがすべて通りました。

## 入れ子の record の this(...) について分かったこと

- Reverse Engineering の推測どおりでした。
  - JavaParser の `JavaParserFacade#solve(ExplicitConstructorInvocationStmt)` は、囲む `ClassOrInterfaceDeclaration` のコンストラクタから呼び出し先を探します。
  - そのため、クラスの中に入れ子になった record の `this(...)` は、外側のクラスに同じ引数の形のコンストラクタがあると、そこへの（誤った）辺になっていました。
  - 入れ子でない record では、部品は「解決できない」を返し、自前の解決が正しく当てていました。
- 直し方：`solve()` で、文をいちばん近くで囲む型の宣言が `RecordDeclaration` のときは、部品を使わずに「解決できない」として、自前の解決（`FallbackResolver#explicitConstructor`。その record のコンストラクタから探す）に任せます。
  - 入れ子でない record では、今までと同じ経路・同じ結果です（FR1.3）。
- **確かめていない懸念**：クラスの中に入れ子になった **enum** の `this(...)` も、JavaParser の同じ探し方のせいで外側のクラスのコンストラクタに解決されるおそれがあります。今回の範囲の外なので、確かめも修正もしていません。

## 既存のテストの期待値の変更（FR5）

**変えた期待値はありません（0 件）。**

既存のテストは、外部の呼び出しの数を下限（例：`RecordAndLambdaResolutionTest` の `isGreaterThanOrEqualTo(10)`）でしか見ていませんでした。また、既存の end-to-end のフィクスチャの record には、`new` される compact constructor がありませんでした。そのため、修正の後も既存のテストはすべてそのまま通りました。

## 自己計測の前と後（Step 6、FR7・NFR1）

| 項目 | 0.1.1（実行ID 20261129T081210Z-9ba47b4e） | 0.1.2（実行ID 20261129T085630Z-d1988a3c） |
|---|---:|---:|
| ファイル / メソッド | 150 / 927 | 150 / 930 |
| 全体総量（code） | 14,748 | 14,780 |
| ANALYZE（code） | 6,120.51 | 6,497.13 |
| REPORT（code） | 3,234.04 | 3,414.21 |
| SUGGEST_ENTRYPOINTS（code） | 2,423.01 | 2,582.60 |
| 基盤・共通枠（code） | 1,340.00 | 1,340.00 |
| UNREACHED（code） | 1,630.44（11.1%） | 946.05（6.4%） |
| 呼び出しの式 | 8,701 | 8,729 |
| 呼び出し箇所 | 2,339 | 2,498 |
| externalCallCount | 4,911 | 4,779 |
| 未解決（RESOLVER_ERROR / NOT_IN_SOURCE / RECEIVER_UNKNOWN / AMBIGUOUS / NO_IMPLEMENTATION） | 91（36 / 20 / 16 / 15 / 4） | 91（36 / 20 / 16 / 15 / 4） |
| `new` から compact constructor への辺がある record | 0 / 68 | 67 / 68 |

- 0.1.1 の externalCallCount は出力のファイルにないため、0.1.1 の JAR を `--verbose` で同じ設定で実行し直し、ログの `call graph:` の行から取りました（出力先は build/ の下）。
- 未解決 91 件は、理由と式の組で比べて 0.1.1 と同じです。RESOLVER_ERROR の例外のクラス別の内訳も同じで、例外なし 12、UnsupportedOperationException 11、UnsolvedSymbolException 9、MethodAmbiguityException 3、IllegalStateException 1、NullPointerException 0 です。
- 総量の整合は code・comment・blank のすべてで OK です。

### NFR1 の 4 つの基準

1. **ソースの中で `new` されている compact constructor のすべてに辺がある**：ご本人の判断で満たしたものとして扱います（下の説明）。
   - compact constructor を持つ record 68 個は、すべて `new` されています。
   - `new` の式 154 か所のうち 152 か所に辺があり、record 単位では 67 / 68 です。直す前は 0 / 68（0 / 154）でした。確かめには `build/nfr1-check/Nfr1Check.java`（作業用）を使いました。
   - 残る 1 個 `cherry.fsa.run.IntermediateData$UnparsedFile` は、これを `new` する唯一の式 `run/IntermediateDataReader.java:392:37` が `NOT_IN_SOURCE` の見える未解決のままです。同じラムダの中の `:388:35`（`AllocationInput$FileInput`）も同じです。
   - 原因は、ラムダ `(r, line) -> {...}` の引数 `r` の型を JavaParser が推論できないという、0.1.1 からある別の制約です。0.1.1 でも同じ式が同じ理由で未解決でした。
   - Step 6 でいったん止めて報告し、**ご本人の判断（2026-11-29、案 A）**を受けました。この基準は「今回の不具合（暗黙の正準コンストラクタへの解決が外部の呼び出しに数えられて消えること）で辺が消えていないこと」と読み、この 1 件は別の原因による見える未解決として記録する、というものです。サンプルの README にも、このことを書きました。
2. **FR2.1 の未解決が 0 件**：満たしています。`diagnostics.jsonl` に `unmapped source constructor` を含むものは 0 件です。
3. **UNREACHED の code が 500 行以上減る**：満たしています。1,630.44 から 946.05 になり、684.39 行減りました。
4. **README に 0 件を書く**：満たしています。`samples/self-analysis/README.md` の「record のコンストラクタの辺の不具合を直す前（0.1.1）と後（0.1.2）」と、未解決の内訳の表に書きました。

### 手元の情報が残っていないことの確かめ

コミットの前に `samples/` を `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` で grep し、0 件を確かめました。

## 計画・要件からの違い

- **既存のテストの期待値の変更が 0 件**：計画は「直す」ことを想定していましたが、症状を期待値にしていたテストがありませんでした。
- **FR4.4 の end-to-end**：既存のフィクスチャに足すのではなく、新しいフィクスチャ（record-constructors）を `CallGraphEndToEndTest` で使いました。到達の種類が DIRECT であることと、最短経路を確かめています（暗黙の紐づけで紛れないようにするため）。
- **FR4.8**：テスト用の部品を Proxy で作りました。型の宣言の位置は本物のままにし、コンストラクタの `toAst()` だけを空にしています。
- **Step 6 で止めて判断を受けた**：上の NFR1 (1) のとおりです。
- **テスト用の部品の equals**：Error Prone の ReferenceEquality を避けるため、参照で比べる集合（IdentityHashMap）を使いました。抑止の注釈は使っていません。

## 確かめていないこと

- NFR4（mall＋apollo での性能。前回の 1.5 倍以内）と NFR5（同じ入力で同じ結果）は、Build and Test で確かめます。
- 3 つの OS の CI（push していないため、まだ動いていません）。
- サンプルの計測は macOS だけで実行しました。
- 入れ子の enum の `this(...)`（上の懸念）。
