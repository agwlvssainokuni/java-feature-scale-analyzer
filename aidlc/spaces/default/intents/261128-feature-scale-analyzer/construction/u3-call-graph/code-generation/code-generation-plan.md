# Code Generation Plan — u3-call-graph（到達解析②の完成）

## Summary

- Builds: CallGraphBuilder と ReachabilityAnalyzer を要件どおりに仕上げる（JavaParser の型の解決の部品によるソース・JDK・依存 JAR の解決、モジュールをまたぐ呼び出し、ラムダ・メソッド参照・初期化・暗黙の super()、上書きへの広げ、差し込み口、未解決の理由、暗黙の紐づけ、最短経路、依存 JAR の安全な読み込み）
- Touches: `src/main/java/cherry/fsa/callgraph/**`・`reach/**`・`core/DiagnosticKind.java`・`cli/ClasspathExpander.java`・`cli/AnalyzeCommand.java`・`app/FsaConfiguration.java`、`src/test/java/cherry/fsa/**`、`src/test/resources/fixtures/callgraph/**`、`gradle/libs.versions.toml`・`build.gradle.kts`・`gradle/runtime-dependency-allowlist.csv`・`gradle.lockfile`
- Tests: 単体のテスト 約70件（型の解決・上書き・呼び出し元・未解決・差し込み口・到達・紐づけ・最短経路・JAR の確かめ・回数）、end-to-end 約8件、ArchUnit 2件の追加
- Adds: 1 の依存（javaparser-symbol-solver-core と、その推移的な依存。Functional Design の Q1 で選択済み）; see Assumptions

上流の成果物：`construction/u3-call-graph/functional-design/`（`functional-spec.md`・`rules.md`・`entities.md`）、`nfr-requirements/`（`security-requirements.md`・`tech-stack-decisions.md`）、`nfr-design/security-design.md`・`logical-components.md`、`infrastructure-design/cicd-pipeline.md`、`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。ユーザーストーリーはないため、各ステップは要件（FR・NFR）と業務規則（BR）に対応づけます。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "按分の規則と総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）は先にテストを書いて失敗を確かめてから実装し、それ以外の層は実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。",
  "scope": "mvp",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "テストは各 Bolt の成果物の一部として扱います。\n\n- **Methodology**: custom\n- **Methodology evidence**: インタビュー Q3 でご本人が custom を選択した。按分の規則と総量の整合は入力と期待値をはっきり書け、間違えたときの影響が大きいため先にテストを書き、それ以外は実装の後に書く。\n- **Ordering**: 按分の規則と総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）は先にテストを書いて失敗を確かめてから実装し、それ以外の層は実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。\n- テストの道具：JUnit 5（JUnit Jupiter）と AssertJ を使います（Q4）。テスト時だけ使い、配布物には含めません。\n- カバレッジ：JaCoCo で計測し、行カバレッジが 80% を下回ったら `./gradlew check` を失敗させます（Q4）。\n- end-to-end：小さなマルチモジュール構成のフィクスチャに対して CLI を実行し、出力（jsonl / json、csv、md）と総量の整合を確かめるテストを用意します（スコープ S-12）。\n- OS の違い：パス区切りと改行コードの違い（制約 C-07）を扱うテストを含めます。\n- CI：GitHub Actions で macOS / Windows / Linux の 3 つの OS でビルドとテスト（`./gradlew check`）を実行します（Q5）。`main` へ取り込んだコミットは 3 つの OS すべてで通っていることを条件にします。\n- テスト戦略は `Standard`（選択済み）で、テストの量と種類はそれに従います。"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "custom",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Custom ordering - 按分の規則と総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）は先にテストを書いて失敗を確かめてから実装し、それ以外の層は実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。",
      "Implementation and tests - preserve that exact ordering; do not convert it to layer-local TDD.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:2985f3637eea4b231210e45010deb2a16cbd1d57f67ea4a6de7c28c05713ae1d",
  "contract_sha256": "sha256:31f11c5ff56e76ec1237c0a8804477dd85c2fdd2a4890a5fa8afd9a376b887d9"
}
```

## この計画での進め方の補足

- この Unit には按分の規則と総量の整合の変更がないため、すべての部品を「実装を書いた後にその部品のテストを書いて実行し、通ってから次へ進む」で作ります。テストの道具（JUnit・AssertJ・ArchUnit・JaCoCo）は u1 で用意済みです。
- 各ステップが終わるたびに、日本語のメッセージで `main` にコミットします（project.md の Way of Working）。`.idea/` の変更もコミットします（team.md）。push はご本人の了解を得てから行います。
- フィクスチャの `.java` にはライセンスヘッダーと `package` の行を付け、整形はしません（team.md の Code Style）。テストで使う JAR は、テストの中で JUnit の一時ディレクトリに作り、リポジトリに入れません。
- 契約 C3 のインターフェースは契約のとおりにし、record と enum には互換のある項目と値だけを足します（`CallGraphBuilder.create(List<CallEdgeContributor>)` を含む）。

## Steps

- [x] **Step 1：依存 javaparser-symbol-solver-core を足す**（NFR5.1、NFR6、tech-stack-decisions.md、cicd-pipeline.md 1）
  - `gradle/libs.versions.toml`（javaparser と同じ版の参照）と `build.gradle.kts`（実行時の依存）に足す。`./gradlew dependencies --write-locks` でロックファイルを更新する
  - 増えた依存（symbol-solver-core・javassist・guava とその依存・checker-qual など）の jar の中のライセンスの表記を確かめ、`gradle/runtime-dependency-allowlist.csv` に全列を埋めた行を足す。既にある行と版が食い違えば Gradle が選んだ版に直す。Apache-2.0 と互換のないものが入れば、そこで止めて報告する
  - 確かめ：`./gradlew checkRuntimeDependencyAllowlist`
- [x] **Step 2：型の解決の部品の組み立て（callgraph）**（BR1.1・BR1.3、NFR5.3〜NFR5.5、`security-design.md` 1）
  - `TypeResolution`（`CombinedTypeSolver` をソース → JDK → JAR の順に）、`SourceTypeSolver`（u2 の構文木から型を引く。同じ FQCN は呼び出し元のモジュールを選ぶ）、`JdkModulePredicate`（名前を末尾から削ってパッケージを探し、`java.`・`jdk.` のモジュールだけ通す）、`SafeJarTypeSolver`（例外を「見つからない」に）、`ClassPool.cacheOpenedJarFile = false`、`JavaParserFacade.get(...)` で解決し、終わったら `clearInstances()`
  - テスト：ソース・JDK・JAR の型、入れ子の JDK の型（`java.util.Map.Entry`）、ツール自身のクラスパスの型が混ざらない、同じ FQCN の2モジュール、壊れたクラスの JAR の後ろの正常な JAR、Class-Path を辿らない、static の初期化でファイルを作る JAR を解析してもファイルができない
- [x] **Step 3：依存 JAR の事前の確かめ（callgraph と cli）**（NFR9.6・NFR9.7、`security-design.md` 2）
  - `JarInspector`（`JarFile` で項目の数、`getInputStream` で実際に展開したバイト数を数える。64 MB・100,000・1 GB）。u4 の `ClasspathExpander` に本数 1,000・合計 4 GB の上限を足す（超えれば入力の誤り）
  - テスト：壊れた zip、重なり型の zip、中央ディレクトリを偽装した zip、上限を超える JAR、権限のない JAR、本数と合計の上限
- [x] **Step 4：型の階層と上書きの判定（callgraph）**（BR4.1〜BR4.3、FR3.4、`ResolutionCache`）
  - `TypeHierarchy`（子の型を推移的に、型引数の当てはめ、raw のときの扱い、受け継いだ実装、default メソッド、広げないもの）、`ResolutionCache`（メソッドの宣言 → 実装の一覧、型 → 子の型）
  - テスト：`PaymentService` の実装2つ、具象クラスの上書き、`Handler<T>#handle(T)` を `handle(Order)` で実装、親から受け継いだ実装でインターフェースを満たす、final・static・private・super.m()、実装がないときの NO_IMPLEMENTATION、ラムダと無名クラスだけが実装のとき未解決にしない
- [x] **Step 5：呼び出しの式の収集と呼び出し元（callgraph）**（BR2・BR3、FR3.2・FR3.3、NFR9.8）
  - `CallSiteCollector`（`Node.walk(TreeTraversal.PREORDER)` で再帰を使わずに走査、u2 の専用スレッドの上で）、`SyntheticMethods`（`<init>()`・`<clinit>()`）。ラムダ・無名・ローカルクラスは囲むメソッド、初期化は各コンストラクタ（this(...) へ渡すものを除く）、static の初期化は `<clinit>()`、暗黙の super()（親がソースにないときは記録しない）、メソッド参照。CallSite は (callSiteId, caller, callee)、UnresolvedCall は (callSiteId, caller) で一意
  - テスト：FR3.2 の受け入れ基準（2か所・行つき）、FR3.3 の受け入れ基準2つ、初期化と複数のコンストラクタ、`<clinit>`、Q3 の暗黙の super() と Object、30,000 項の連結式で止まらない
- [x] **Step 6：解決と未解決、差し込み口、新しいグラフ作りの実装（callgraph）**（BR1.2・BR5.1・BR6・BR9.1、FR3.5・FR3.6・FR3.11）
  - `SymbolSolverCallGraphBuilder`（u1 の `SourceOnlyCallGraphBuilder` を置き換え、その自前の解決は `FallbackResolver` に残す）。ソースの外は externalCallCount、リフレクションの一覧は DYNAMIC、推測しない（RECEIVER_UNKNOWN・NOT_IN_SOURCE・AMBIGUOUS・RESOLVER_ERROR）、式ごとの例外の扱い、`CallGraphBuilder.create(List<CallEdgeContributor>)`、決まった並び。`UnresolvedCall.Reason`・`CallGraph`（syntheticMethods・externalCallCount）・`DiagnosticKind`（CONTRIBUTION_IGNORED）に値と項目を足す。expressionText は DisplayText で加工
  - テスト：FR3.1 の受け入れ基準（モジュールをまたぐ・循環）、FR3.5 の受け入れ基準（テスト用の CallEdgeContributor）、FR3.6 の受け入れ基準（リフレクションと外部ライブラリ）、FR3.11 の受け入れ基準（JAR で1つに決まり未解決が減る）、戻り値をつないだ呼び出し、制御文字と長い式、同じ入力で2回同じ結果、回数の確かめ（同じ型の名前・同じ宣言を二度求めない）
- [x] **Step 7：到達・暗黙の紐づけ・最短経路（reach）**（BR7・BR8・BR3.4、FR3.7〜FR3.10、NFR3）
  - `BreadthFirstReachabilityAnalyzer` を広げる：同じ距離はシグネチャの辞書順、`<clinit>` の辺（距離はメンバーの最小 + 1、親の `<clinit>` へも）、`ImplicitLinker`（自己再帰を除いて呼び出し元がないもの、手順 (1)〜(3) を増えなくなるまで）、`ShortestPaths`。`FeatureReach` に `shortestPath` を足す。合成のメソッドは FeatureReach と未到達に出さない
  - テスト：手で作ったグラフ（ADR-002）で、FR3.8 の受け入れ基準2つ、FR3.9、FR3.10（E → A → C）、`<clinit>` の経路（E → X#m → X#<clinit>() → Y#n で距離 3）、紐づけの経路、循環、起点が複数
- [x] **Step 8：つなぎ込み（cli・app）**（C3、FR3.11）
  - `AnalyzeCommand` が `EffectiveSettings.classpath` を `ClasspathSpec` に渡し、グラフ作りを `ParsedSources.onParserThread` の上で呼ぶ。`app/FsaConfiguration` で `CallGraphBuilder.create(List.of())`（本番は差し込みなし）
- [x] **Step 9：ArchUnit の規則を足す**（NFR5.1・NFR5.3、`logical-components.md`）
  - `URLClassLoader`・`ClassLoaderTypeSolver`・`JavaSymbolSolver.inject`・`com.google.common.net`・`com.google.common.io.Resources` を使わない。`callgraph` の中で `Class.forName`・`ClassLoader.loadClass` を使わない。`com.github.javaparser.symbolsolver` を使うのは `callgraph` だけ
- [ ] **Step 10：前の Unit のレビューで残った小さな直し**（u2・u4 のコードのレビューの申し送り。stage の日記に記録済み）
  - u4：入力の誤りの表示で、項目・理由・直し方のすべてを `DisplayText.quote` に通す（ディレクトリ名から来た値。NFR10.7）。`GradleSettingsReader` がセミコロンで区切った `include 'a'; include 'b'` を読み、`includeFlat` を拾えない書き方として警告にする
  - u2：`FSA_REQUIRE_CLOC=true` のとき、cloc の版が `expected.csv` の版と違えば失敗にする
  - テスト：それぞれの再現のテスト
- [ ] **Step 11：end-to-end と開いたファイルの数のテスト**（FR3.1〜FR3.11、NFR1.2・NFR3.1、cicd-pipeline.md 1・3）
  - `src/test/resources/fixtures/callgraph/` の `multi-module`・`dispatch`・`implicit`・`paths` などで analyze を動かし、到達・未到達・最短経路を確かめる。同じ入力を2回で同じ
  - 300 本の小さな JAR で型を解決し、Linux と macOS では開いたファイルの数の増え方が 20 以内（`UnixOperatingSystemMXBean`）。Windows は解決が通ることだけ
  - 回数で見る小さな性能の確かめ（数千行の生成したソースで、内側の解決の部品と上書きの一覧の呼び出しの回数が、型と宣言の数を超えない）
- [ ] **Step 12：全体の確認**（NFR7.2・NFR7.3）
  - u1・u2・u4 のテストの期待値がこの Unit の変更（呼び出しの解決の広がり・到達の広がり・未解決の理由）で変わるなら、規則にもとづいて直し、理由をテストのコメントに書く
  - 追加したテストの所要時間を測り（各 OS で 3 分以内の目安）、テストの JVM のヒープが足りなければ `build.gradle.kts` の `test` の `maxHeapSize` を 1 GB にして記録する
  - `./gradlew check` を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる

## Assumptions

- Step 1 で、配布物に含める依存を足します：`javaparser-symbol-solver-core` 3.28.2（Apache-2.0 の側）、`javassist` 3.31.0-GA（Apache-2.0 の側）、`guava` 33.6.0-jre とその依存（Apache-2.0）、`checker-qual` 3.55.1（MIT）。Functional Design の Q1 でご本人が選んだ型の解決の部品と、その推移的な依存です。採用の前に jar の中のライセンスの表記を確かめて記録し、Apache-2.0 と互換のないものが入れば止めて相談します。
- Step 10 は、この Unit の範囲（u3）の外にある u2・u4 のコードの小さな直しです。u2・u4 のコードのレビューで出た指摘（Major 1件・Minor 2件）を、Build and Test の前に片づけるために入れました。
