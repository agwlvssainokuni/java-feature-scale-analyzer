# Code Summary — enum の this(...) の修正と互換のコードの片づけ（bugfix）

計画：`code-generation-plan.md`（8 ステップ、Testing Contract sha256:18a8399b…）。テストの決まり：`unit-test-instructions.md`。

## 状態：Step 1〜8 が終わりました

- Step 1〜8 をすべて終え、`main` にコミットしました（push はしていません）。
- Step 7（サンプルの計測し直し）で、NFR1 (3) の「機能別の値の code は 0.1.2 より増えない（今回の修正で増えた行の分を除く）」が文字どおりには満たされませんでした。計画のとおりいったん止まって原因を調べ、ご本人に判断を求めました。
- **ご本人の判断（2026-11-29、message bebc4719）：案 A「読み替えて受け入れる」。** NFR1 (3) を「メソッドの中の按分と到達の集合は変わらない。メソッドの外の行は、BR3.1 の比率の変化の分だけ機能へ移る」と読み替えます。この読み替えのもとで、NFR1 (1)(2)(3) はすべて満たしています（下の「Step 7 の結果」）。
- その後、`samples/self-analysis/README.md` を直して Step 7 をコミットし（64bb0ed）、Step 8 で `./gradlew clean check` を実行し直しました。

## `./gradlew clean check` の結果（Step 8、Step 7 のコミットの後）

- 結果：BUILD SUCCESSFUL（Spotless の `spotlessCheck`（フィクスチャのライセンスヘッダーを含む）、Error Prone を有効にした `compileJava`、`checkRuntimeDependencyAllowlist`、`checkNotice`、`test`、`bootJarTest`、`jacocoTestCoverageVerification` がすべて通った）。
- テスト：608 件（テストのクラス 60）、失敗 0、エラー 0、飛ばし 0。0.1.2 の 601 件に、この作業の再発を防ぐテスト 7 件を足した数です（消したテストはありません）。
- 行カバレッジ：7,615 / 8,191 行 = **92.97%**（下限 80% は変えていません）。
- ArchUnit：`onlyTypeResolutionAttachesASymbolResolver` を含む規則はそのまま通りました（変えたのは C5 の注釈だけ）。

## ステップごとの変更

| Step | コミット | 変えたこと |
|---|---|---|
| 1 | c501390 | 変更前の `./gradlew check` が通ることを確かめた。0.1.2 のサンプル（実行ID 20261129T095921Z-998c33e9）の数字を控えた（下の表）。`src/test/resources/fixtures/callgraph/enum-constructors/` に enum のフィクスチャ 8 ファイル（ライセンスヘッダーつき）を作った |
| 2・3 | dca4bb9 | 再発を防ぐテスト `EnumConstructorEdgesTest`（7 件）を書き、直す前のコードで 5 件が失敗することを確かめてから（コミットせず）、`SymbolSolverCallGraphBuilder` を直した。1 つのコミット |
| 4 | 7659e84 | 互換のコンストラクタ 8 つを消し、テスト 38 か所を正準の形に書き換えた |
| 5 | 94dfcc5 | 使われないメソッド 8 つを消し、テスト 12 か所（と Step 2 の新しいテスト 1 か所）を残る形に書き換えた。`ArchitectureRulesTest` の C5 の注釈を直した。実行可能 JAR で 3 つのコマンドを動かした |
| 6 | 87f7257 | 版を 0.1.3 に。README・README.en に既知の限界（ローカルの enum）を書き、3 つの README のコマンドとインストールの例の版を 0.1.3 にした |
| 7 | 64bb0ed | 0.1.3 でサンプルを計測し直して出力を入れ替え、`samples/self-analysis/README.md` に 0.1.2 との違いを書いた（NFR1 (3) の読み替えはご本人の判断） |
| 8 | （この記録のコミット） | `./gradlew clean check` を実行し直し、code-summary と source-manifest を書いた |

### Step 1：フィクスチャ（`com.example.enumctor`）

| ファイル | 形 | 要件 |
|---|---|---|
| `Outer.java` | クラスの中の enum `Outer$Color`。外側に同じ引数の形 `Outer(String,int)` がある | FR2.1 |
| `DefaultOuter.java` | コンストラクタを書いていないクラスの中の enum `DefaultOuter$Size`（`this()` で引数のない形へ委ねる） | FR2.1・FR2.4 |
| `Holder.java` | クラスの中の record の中の enum `Holder$Slot$Level`。外側のクラスに `Holder(String,int)` | FR2.1 |
| `Shapes.java` | 本体を持つ定数（`SQUARE("s") { ... }`）の enum `Shapes$Shape`。外側に `Shapes(String,int)` | FR2.4 |
| `Plain.java` | 明示した引数のないコンストラクタ `Plain()` を持つクラスの中の enum `Plain$Mode`（`this()` で委ねる） | FR2.4 |
| `Top.java` | 最上位の enum（`this(name, 0)` と、引数のない形からの `this("default")`） | FR2.2・FR2.4 |
| `Mark.java` | どのコンストラクタが呼ばれたかを辺で見分ける目印 | — |
| `Use.java` | 各 enum の定数を使う起点 | — |

### Step 2・3：enum の `this(...)` の修正（FR1・FR2）

- 修正：`SymbolSolverCallGraphBuilder$Builder#solve` で、`this(...)`・`super(...)` をいちばん近くで囲む型の宣言がクラス（`ClassOrInterfaceDeclaration`）でない（record か enum）ときは、型の解決の部品を使わず「解決できない」とし、自前の解決（`FallbackResolver#explicitConstructor`）に任せるようにした。`insideRecord(Node)` を `insideClass(Node)`（真偽は逆）に置き換え、`ClassOrInterfaceDeclaration` の import を足した。ローカルの型の扱い（`isLocal`）は変えていない（FR1.1・NFR3）。
- 再発を防ぐテスト（`src/test/java/cherry/fsa/callgraph/EnumConstructorEdgesTest.java`、7 件）：
  - `thisOfAnEnumNestedInAClassWithAMatchingConstructorResolvesToTheEnum`（FR2.1）
  - `thisOfAnEnumNestedInAClassWithOnlyTheDefaultConstructorResolvesToTheEnum`（FR2.1・FR2.4）
  - `thisOfAnEnumNestedInARecordInAClassResolvesToTheEnum`（FR2.1）
  - `enumConstantsWithBodiesCreateTheEnumAndItsThisResolvesToTheEnum`（FR2.4。本体を持つ定数の作成）
  - `thisWithoutArgumentsOfAnEnumNestedInAClassResolvesToTheEnum`（FR2.4。既定の形へ委ねる `this()`）
  - `topLevelEnumsKeepTheirEdges`（FR2.2・FR2.4。変わらない形）
  - `noCallIsUnresolvedOrCountedAsExternal`（FR1.3。未解決 0・外部の呼び出し 0 を等号で確かめる）
- 各テストは、その enum に関わる辺を `containsExactlyInAnyOrder` で確かめ、外側の型のコンストラクタへの辺がないこと（`noneMatch`）も確かめる。

#### 直す前のコードでの失敗（FR2.3）

`./gradlew test --tests 'cherry.fsa.callgraph.*'` を直す前のコードで実行した結果：101 件中 5 件が失敗（`topLevelEnumsKeepTheirEdges` と `noCallIsUnresolvedOrCountedAsExternal` は直す前から通った。これまで正しかった形と、未解決・外部の呼び出しが 0 のこと）。

| 失敗したテスト | 誤った辺（呼び出し元 → 呼び出し先） | 正しい辺 |
|---|---|---|
| `thisOfAnEnumNestedInAClassWithAMatchingConstructorResolvesToTheEnum` | `Outer$Color#<init>(java.lang.String)` → `Outer#<init>(java.lang.String,int)` | → `Outer$Color#<init>(java.lang.String,int)` |
| `thisOfAnEnumNestedInAClassWithOnlyTheDefaultConstructorResolvesToTheEnum` | `DefaultOuter$Size#<init>(java.lang.String)` → `DefaultOuter#<init>()`（合成の既定のコンストラクタ） | → `DefaultOuter$Size#<init>()` |
| `thisOfAnEnumNestedInARecordInAClassResolvesToTheEnum` | `Holder$Slot$Level#<init>(java.lang.String)` → `Holder#<init>(java.lang.String,int)` | → `Holder$Slot$Level#<init>(java.lang.String,int)` |
| `enumConstantsWithBodiesCreateTheEnumAndItsThisResolvesToTheEnum` | `Shapes$Shape#<init>(java.lang.String)` → `Shapes#<init>(java.lang.String,int)` | → `Shapes$Shape#<init>(java.lang.String,int)` |
| `thisWithoutArgumentsOfAnEnumNestedInAClassResolvesToTheEnum` | `Plain$Mode#<init>(java.lang.String)` → `Plain#<init>()` | → `Plain$Mode#<init>()` |

（型の名前はパッケージ `com.example.enumctor.` を除いたもの。）本体を持つ定数の作成（`Shapes$Shape#<clinit>() -> Shapes$Shape#<init>(...)`）は直す前から正しく、直した後も変わりません。直した後、callgraph のテストと全テストが通りました。

### Step 4・5：消したものと書き換えたテスト（FR4）

消す前に、`src/main` で `::new`・リフレクション（`getConstructor`・`getDeclaredConstructor`）・メソッド参照での呼び出しがないことを grep で確かめ、消した後に `compileJava` が通ることを確かめました（FR4.4）。消せずに残したものはありません。

| # | 消したもの | 書き換えたテスト（か所） |
|---|---|---|
| 1 | `EffectiveSettings` の 8 引数のコンストラクタ | 5：`ReportCommandTest`・`FileSystemRunStoreTest`・`IntermediateReadTest`（2）・`IntermediateWriteTest`。16 引数へ（`null, null, DEFAULT_FORMATS, false, List.of()×4`） |
| 2 | `MethodUnit` の 8 引数 | 9：`AnalyzeCommandTest`・`ReportCommandTest`（2）・`BreadthFirstReachabilityAnalyzerTest`・`IntermediateReadTest`（3）・`IntermediateWriteTest`（2）。11 引数へ（種類はシグネチャから。`BreadthFirstReachabilityAnalyzerTest` の補助は消したコンストラクタと同じく `signature.isConstructor()` で決める。本体あり・static でない） |
| 3 | `AllocationResult` の 9 引数 | 2：`AnalyzeCommandTest`・`ReportCommandTest`。`Map.of()` を足した |
| 4 | `ReportModel` の 6 引数 | 3：`MarkdownReportWriterTest`・`MarkdownSectionsTest`・`ReportFormatsTest`。12 引数へ（`null, List.of(), Map.of(), List.of(), List.of(), false`） |
| 5 | `FileLineProfile` の 4 引数 | 1：`AnalyzeCommandTest`。8 引数へ（`false, Set.of(), "", …, null`） |
| 6 | `Module` の 2 引数 | 7：`AnalyzeCommandTest`（2）・`ReportCommandTest`・`IntermediateReadTest`・`IntermediateWriteTest`・`DefaultProjectScannerTest`（2）。4 引数へ（すべて `NONE` なので `Set.of(), false`） |
| 7 | `FeatureReach` の 4 引数 | 7：`AnalyzeCommandTest`・`ReportCommandTest`（3）・`IntermediateReadTest`（2）・`IntermediateWriteTest`。`List.of(signature)` を足した |
| 8 | `CallGraph` の 3 引数 | 4：`AnalyzeCommandTest`・`ReportCommandTest`・`IntermediateReadTest`・`IntermediateWriteTest`。`List.of(), 0` を足した |
| 9 | `RunStore#writeIntermediate` の 7 引数の default | なし（下の「取り決め C5 の変更」） |
| 10 | `Reconciliation#of(FractionalCounts)` | 3：`AllocationEndToEndTest`・`AnalyzeCommandTest`・`ReportCommandTest`。`of(diff, Map.of(), List.of())` へ |
| 11 | `FeatureTotals#zero` | 2：`AllocationRulesTest`・`DefaultAllocationEngineTest`。`new FeatureTotals(id, ZERO, ZERO, ZERO, ZERO, 0)` へ |
| 12 | `DisplayRounding#display` | 1：`AllocationRulesTest`。`round(...).toPlainString()` へ |
| 13 | `CallGraphBuilder#create()`（引数なし） | 6：`AnalyzeEndToEndTest`・`CallGraphEndToEndTest`・`RecordAndLambdaResolutionTest`・`RecordConstructorEdgesTest`・`ResourceUsageTest`・`SymbolSolverCallGraphBuilderTest`（と、Step 2 で書いた `EnumConstructorEdgesTest`）。`create(List.of())` へ |
| 14 | `SyntheticMethods#contains` | なし |
| 15 | `ParsedSources#enclosingTypeName` | なし |
| 16 | `AnnotationCatalog#isSourceAnnotation` | なし |

- 書き換え：既存のテストで **50 か所、19 ファイル**（Step 4 で 38 か所・10 ファイル、Step 5 で 12 か所・11 ファイル。重なるファイルは 2 つ）。
- 期待値は変えていません。期待値の側で作り方が変わったのは 3 か所だけで、どれも同じ値を正準の形で作ったものです：`DefaultProjectScannerTest` の `new Module(".", NONE, Set.of(), false)`（2 か所）、`AllocationRulesTest`・`DefaultAllocationEngineTest` の `new FeatureTotals("UNUSED", ZERO, …, 0)`、`AllocationRulesTest` の `round(Fraction.of(10)).toPlainString()` が `"10.00"`。
- 残したもの（FR4.3）：`ClasspathSpec#empty`・`ScanRequest#of`・`ParsedSources#empty`・`ParserThread#isParserThread`・`ResolutionCache` の計器・`PlatformMatcher#packageOf`/`simpleName`・`IntermediateData$UnparsedFile` のコンストラクタ。

#### 取り決め C5 の変更（FR5）

**C5 の `writeIntermediate` は 8 引数の形（`Run, ScanResult, StructureResult, CallGraph, ReachResult, List<FeatureDefinition>, List<PlatformRuleInput>, List<Diagnostic>`）だけになった。7 引数の形（基盤コード定義なし）は src/main からもテストからも呼ばれていなかった。** `ArchitectureRulesTest` の注釈（73 行付近）を 8 引数の形に直し、この変更を書き添えました。最初の作業（261128-feature-scale-analyzer）の取り決めの文書（`contract-summary.md`）は直していません。

#### 実行可能 JAR での確かめ（FR4.4）

Step 5 の後の JAR（版 0.1.2 の名前のまま。Step 6 の前）で、出力を `build/jar-check/` の下に置いて実行しました。すべて終了コード 0 です。

| コマンド | 対象 | 結果 |
|---|---|---|
| `analyze --project-root src/test/resources/fixtures/allocation/allocation-e2e --entrypoints …/entrypoints.yaml --platform …/platform.yaml --format jsonl,json,csv,md` | ファイル 6、メソッド 9、機能 2、呼び出し箇所 8 | 総量の整合 OK、未解決 0、解析不可 1（フィクスチャの意図どおり）、終了コード 0 |
| `report --run-dir <上の実行のディレクトリ>`（analyze の中間データを読む） | — | 総量の整合 OK、終了コード 0 |
| `suggest-entrypoints --project-root src/test/resources/fixtures/suggest/suggest-basic` | ファイル 5、メソッド 11 | 候補 6 件のひな形を書いた、終了コード 0（`allocation-e2e` に対しても終了コード 0、候補なし） |

Jackson（中間データの読み書き）・picocli・Spring（組み立て）の経路で、消したものは使われていませんでした。

### Step 6：README と版（FR3・FR6）

- `build.gradle.kts` の `version` を `0.1.3` に。`./gradlew printVersion` は `0.1.3`、`build/libs/feature-scale-analyzer-0.1.3.jar` ができ、`java -jar … --version` は `fsa 0.1.3`。
- `README.md`・`README.en.md` の「既知の限界」に「ローカルの enum」を足した：メソッドの中で宣言した enum（Java 16 から書ける）は解析器（JavaParser 3.28.2）が構文を受け付けず、そのファイルは解析できず、すべての行が解析不可（UNPARSED）の枠に入る。理由は `intermediate/files.jsonl` の `parseFailureReason` とレポートの要確認の節に出る。ローカルのクラスと record は解析できる。
- インストールの例（`sha256sum`・`shasum`・`Get-FileHash`・`Get-Content`・`--version`）と、`samples/self-analysis/README.md` の計測のし直し方のコマンド（macOS・Linux 3 か所、Windows 3 か所、`Expand-Archive` の例 1 か所）を 0.1.3 にした。過去の版を比べる表・説明の版の表記と、リリースの手順の「次の版の例」（`0.1.1-SNAPSHOT`）は変えていない。
- 確かめ：3 つの README に `feature-scale-analyzer-0.1.2.jar` は 0 件（grep）。

## Step 7 の結果（FR7・NFR1）

### 行ったこと（コミット 64bb0ed）

1. 同梱の依存 JAR を `build/self-analysis-cp/` に取り出し直した（36 個）。
2. 前の出力 `samples/self-analysis/output/20261129T095921Z-998c33e9/` を消した。
3. 0.1.3 の JAR で `samples/self-analysis/fsa.yaml` を計測した：実行ID **20261129T104629Z-c28cc609**、ファイル 150、メソッド 917、呼び出し箇所 2,490、総量の整合 OK、未解決 91（理由ごとの件数と RESOLVER_ERROR の例外ごとの件数は 0.1.2 と同じ）、解析不可 0、終了コード 0。
4. `report.md`（7 か所）と `intermediate/run.json`（41 か所）のリポジトリのルートの絶対パスを `<repo>` に置き換えた（`build/sample-scrub/Scrub.java`。置き換えの数は 0.1.2 と同じ）。コミットの前に `samples/` を `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` で grep し、0 件を確かめた（README を直した後にも、もう一度確かめた）。
5. `samples/self-analysis/README.md` を直した：冒頭の版（0.1.3）・実行ID・メソッドの数（917）とリンク、「結果の要点」に 0.1.3 の値の表と新しい節「互換のコードを片づける前（0.1.2）と後（0.1.3）」（消した 16 件、前後の値の表、到達の集合が同じこと、メソッドの外の行が BR3.1 の比率の変化で機能へ移ったこと（+93.26 行、ファイルと理由）、基準 (3) の読み替えがご本人の判断であること、残る未到達の主なもの）、未解決の呼び出しの節の実行ID と見本の行番号（`SymbolSolverCallGraphBuilder.java:401` → `:402`。import が 1 行増えたため）、絶対パスの置き換えの表の実行ID。過去の版を比べる節の値と実行ID は変えていない。

### 0.1.2 と 0.1.3 の比べ（code）

| 項目 | 0.1.2（20261129T095921Z-998c33e9） | 0.1.3（20261129T104629Z-c28cc609） | 差 |
|---|---:|---:|---:|
| 全体総量 | 14,821 | 14,678 | −143 |
| ANALYZE | 6,311.09 | 6,357.53 | +46.44 |
| REPORT | 3,356.58 | 3,381.71 | +25.13 |
| SUGGEST_ENTRYPOINTS | 2,524.96 | 2,546.66 | +21.70 |
| 基盤・共通枠 | 2,175.91 | 2,175.91 | 0 |
| 未到達 UNREACHED | 452.46 | 216.20 | −236.26 |
| メソッド | 933 | 917 | −16 |
| 到達（機能とメソッドの組） | 1,348 | 1,348 | 0 |
| 呼び出し箇所 | 2,505 | 2,490 | −15 |
| 未解決の呼び出し | 91 | 91 | 0 |

（comment・blank：全体 6,186 → 6,060、1,671 → 1,655。UNREACHED の comment 955.21 → 572.45、blank 152.53 → 120.09。）

### NFR1 の合否

- **(2) 満たす**：`methods.jsonl` から消えたのは 17 件で、FR4.1 で消した 16 件（コンストラクタ 8・メソッド 8）と、修正で名前を変えた `SymbolSolverCallGraphBuilder$Builder#insideRecord(Node)`（code 5）。足されたのは `insideClass(Node)`（code 5）の 1 件だけ。UNREACHED の code は 452.46 → **216.20** に減った。
- **(3) 到達の集合は満たす**：`reach.jsonl` の（機能、シグネチャ）の組は 1,348 → 1,348。違いは `ANALYZE insideRecord(Node)` が `ANALYZE insideClass(Node)` に変わった 1 組だけ（今回の修正で名前が変わったメソッド）。消した 16 件は 0.1.2 でもどの機能からも到達していなかった。新しく到達したメソッドはない。メソッドの中の行数が変わったメソッドもない。基盤・共通枠の code は変わらない。
- **(3) 機能別の値は、元の基準では文字どおりには満たさず、読み替えた基準では満たす**：3 つの機能の code が合わせて **+93.26 行**増えた。今回の修正で増えた行は `SymbolSolverCallGraphBuilder.java` の import の 1 行だけ（code +1。注釈の行は comment）で、残りの +92.26 行は片づけによるもの。読み替えた基準（ご本人の判断、2026-11-29、message bebc4719：「メソッドの中の按分と到達の集合は変わらない。メソッドの外の行は、BR3.1 の比率の変化の分だけ機能へ移る」）では、メソッドの中の按分の差が 0、到達の集合が同じ、増えた分がすべて片づけたファイルと修正のファイルのメソッドの外の行なので、満たす。
- **(1) 満たす**：FR2.1 の 3 つの形は、その enum のコンストラクタへの辺になる（`EnumConstructorEdgesTest`）。

### 原因（調べた結果）

`build/sample-scrub/Shares.java` で、機能へ入った code を、ファイルと行の範囲（メソッドの中・外）ごとに 0.1.2 と比べました。

- **メソッドの中の行（IN_METHOD）の機能への按分の差は 0**。増えたのは、すべて**メソッドの外の行（OUTSIDE_METHOD）**です。
- 増えたファイルは、片づけでメソッドを消した 16 ファイルと、修正の `SymbolSolverCallGraphBuilder.java`（+1、import の行）だけです。多いもの：`EffectiveSettings` +27.68、`MethodUnit` +16.18、`AllocationResult` +12.50、`ReportModel` +9.57、`FeatureTotals` +5.21。
- 按分の規則 BR3.1（`DefaultAllocationEngine#allocateOutside`）は、ファイルのメソッドの外の行（import・型の宣言の行・フィールド・閉じ括弧など）を、そのファイルのメソッドの中の行の行き先の比率で分けます。片づけで未到達のメソッド（UNREACHED に入っていた行）を消すと、そのファイルの比率が機能の側へ寄り、メソッドの外の行のうち未到達に入っていた分が機能へ移ります。到達・按分の振る舞いは変わっていません（按分の規則のとおりの結果です）。
- 要件（NFR1 (3)）は「今回の修正で増えた行の分」だけを除くとしていて、この比率の移り変わりを見込んでいませんでした。

### ご本人の判断

選択肢は、A：読み替えて受け入れる（推奨）、B：Requirements Analysis へ戻って NFR1 (3) を書き直す、C：片づけを戻す、の 3 つを示しました。ご本人は **A** を選びました（2026-11-29、message bebc4719）。要件の文書（`requirements.md`）は直していません。読み替えはこの記録と `samples/self-analysis/README.md` に書いています。

## 計画との違い

- Step 2 のテストは計画の「約 6 件」に対して 7 件（未解決と外部の呼び出しを等号で確かめるテストを分けた）。
- 角の形のうち「既定の形へ委ねる `this()`」は、外側が合成の既定のコンストラクタだけの形（`DefaultOuter`、FR2.1 と兼ねる）と、外側に明示した引数のないコンストラクタがある形（`Plain`）の 2 つで確かめ、最上位の enum（`Top`）でも引数のない形からの `this("default")` を確かめた。
- Step 5 の JAR での確かめは Step 6 の前なので、JAR の名前は 0.1.2 のまま（中身は Step 5 の後のコード）。
- `suggest-entrypoints` は、候補のない `allocation-e2e` に加えて、候補のある `suggest/suggest-basic` でも動かした。`--output` は既にあるディレクトリの中のパスが要るため、`build/jar-check/` の直下に書いた。
- `CallGraphBuilder#create()` を消したので、Step 2 で書いた `EnumConstructorEdgesTest` も Step 5 で `create(List.of())` に直した。
- Step 7 で、NFR1 (3) を満たさないためいったん止まり、ご本人の判断（案 A）で基準を読み替えて続けた（上のとおり）。
- Step 7 の比べと置き換えのスクリプト（`build/sample-scrub/`）は、Step 8 の `./gradlew clean` で消えた（使い捨て）。
- `.idea/` の変更はありませんでした。

## 確かめていないこと

- 3 つの OS の CI（push していないため。Build and Test で行う）。
- NFR4（公開 OSS の analyze の経過時間とヒープ）と NFR5（同じ入力で 2 回解析して一致）。Build and Test で確かめる。
- 角の形のうち、interface・enum・record の中の enum（`build/enum-probe2/` で 0.1.2 でも正しかった形）は、この作業のテストのフィクスチャには入れていない（直し方の分岐は「いちばん近くで囲む型がクラスでない」なので、これらの形は直す前と同じく自前の解決へ進む）。
- Windows・Linux での JAR の実行（macOS だけで確かめた）。

## アプリケーションのソースの変更

- 本体：`src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java`（修正）、`allocation/AllocationResult.java`・`allocation/DisplayRounding.java`・`allocation/FeatureTotals.java`・`allocation/Reconciliation.java`・`callgraph/CallGraph.java`・`callgraph/CallGraphBuilder.java`・`callgraph/SyntheticMethods.java`・`linecount/FileLineProfile.java`・`reach/FeatureReach.java`・`report/ReportModel.java`・`run/EffectiveSettings.java`・`run/RunStore.java`・`scan/Module.java`・`structure/MethodUnit.java`・`structure/ParsedSources.java`・`suggest/AnnotationCatalog.java`（片づけ）
- テスト：新しい `callgraph/EnumConstructorEdgesTest.java` と、書き換えた 19 ファイル、`ArchitectureRulesTest.java`（注釈）
- フィクスチャ：`src/test/resources/fixtures/callgraph/enum-constructors/**`（8 ファイル）
- ビルドと文書：`build.gradle.kts`、`README.md`、`README.en.md`、`samples/self-analysis/README.md`
- サンプルの出力：`samples/self-analysis/output/20261129T104629Z-c28cc609/**`（20261129T095921Z-998c33e9 と入れ替え）
