# Code Generation Plan — enum の this(...) の修正と互換のコードの片づけ（bugfix）

## Summary

- Builds: 入れ子の enum の `this(...)` を、囲む型がクラスでないときは自前の解決に任せる修正と再発を防ぐテスト、`src/main` で使われない互換のコンストラクタ・メソッドの削除とテストの書き換え、取り決め C5 の変更の記録、README の既知の限界（ローカルの enum）、版 0.1.3、サンプルの計測し直し
- Touches: `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java`、片づけの対象のクラス（`run/EffectiveSettings`・`run/RunStore`・`structure/MethodUnit`・`structure/ParsedSources`・`allocation/AllocationResult`・`allocation/Reconciliation`・`allocation/FeatureTotals`・`allocation/DisplayRounding`・`report/ReportModel`・`linecount/FileLineProfile`・`scan/Module`・`reach/FeatureReach`・`callgraph/CallGraph`・`callgraph/CallGraphBuilder`・`callgraph/SyntheticMethods`・`suggest/AnnotationCatalog`）、それを使うテスト（約 40 か所）、`src/test/java/cherry/fsa/ArchitectureRulesTest.java`（注釈）、新しいテストのフィクスチャ、`build.gradle.kts`、`README.md`・`README.en.md`、`samples/self-analysis/**`
- Tests: 再発を防ぐテスト 約6件（入れ子の enum の 3 つの形、角の形 2 つ、変わらない形）、既存のテストの書き換え（期待値は変えない）
- Adds: なし（新しい同梱のライブラリは足さない）

上流の成果物：`inception/requirements-analysis/requirements.md`（FR1〜FR7、NFR1〜NFR5）、`inception/reverse-engineering/developer-scan.md`（原因と片づけの候補の表）、`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md`。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "按分の規則と総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）は先にテストを書いて失敗を確かめてから実装し、それ以外の層は実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。",
  "scope": "bugfix",
  "test_strategy": "minimal",
  "project_type": "brownfield",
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
    "strategy": "minimal",
    "strategy_volume": [
      "One verifiable test per requirement at the narrowest effective level.",
      "At least one happy-path unit test per component.",
      "Unit tests are the default; a bugfix/security scope floor may require an integration or E2E regression when that is the narrowest level that reproduces the defect."
    ],
    "scope_floor": [
      "Include a targeted regression for the bug or vulnerability.",
      "Keep the existing test suite green."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "custom",
    "runner_step": "Verify the existing test runner/configuration and record the exact unit-scoped command.",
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
      "Verify the existing test runner/configuration and record the exact unit-scoped command.",
      "Custom ordering - 按分の規則と総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）は先にテストを書いて失敗を確かめてから実装し、それ以外の層は実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。",
      "Implementation and tests - preserve that exact ordering; do not convert it to layer-local TDD.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:db5183acc3a550f41b966aebd4e9bf9bafc747a9bfeb83ce116583336d6a61d7",
  "contract_sha256": "sha256:18a8399bb1bf43975e2b3583ee641f0d5e8d6bdc468ce44c9b8bf298c22f31c5"
}
```

## この計画での進め方の補足

- 按分の規則と総量の整合の変更はないので、実装の後にテストを書く順番が基本。ただし enum の再発を防ぐテストは、直す前のコードで失敗することを確かめる（FR2.3）ため、Step 2 で直す前に書いて失敗を確かめ、Step 3 で直してから通す。失敗している状態はコミットしない（Step 2・3 を 1 つのコミットにする）。
- 片づけ（Step 4・5）は振る舞いを変えない変更なので、消すたびに `./gradlew test` を通し、既存のテストの期待値は変えない（書き換えるのは作り方だけ）。期待値が変わるなら止まって原因を調べる。
- テストの決まったコマンド：`./gradlew test --tests 'cherry.fsa.callgraph.*'`、全体は `./gradlew check`。
- 各ステップが終わるたびに、日本語のメッセージで `main` にコミットする。push は Build and Test で行う。品質の目標は下げない。

## Steps

- [x] **Step 1：いまの状態を記録し、フィクスチャを作る**（FR2.3、NFR1）
  - 変える前に `./gradlew check` が通ることを確かめる
  - 0.1.2 のサンプル（`samples/self-analysis/output/20261129T095921Z-998c33e9/`）の数字（機能別の code、基盤・共通枠、UNREACHED、`reach.jsonl` の到達したメソッドの集合）を code-summary 用に控える
  - `src/test/resources/fixtures/callgraph/` の下に enum のフィクスチャを新しく作る（ライセンスヘッダーを付ける）：クラスの中の enum（外側に同じ引数の形のコンストラクタがある）、クラスの中の enum（外側が既定のコンストラクタだけ）、クラスの中の record の中の enum、本体を持つ enum の定数（`A("a") { ... }`）、引数のあるコンストラクタから `this(...)` で既定の形へ委ねる enum、最上位の enum、それぞれを呼ぶ起点
- [ ] **Step 2：enum の再発を防ぐテストを書き、直す前のコードで失敗することを確かめる**（FR2.1〜FR2.4）
  - `src/test/java/cherry/fsa/callgraph/` に、Step 1 のフィクスチャで次を確かめるテストを書く：誤っていた 3 つの形の `this(...)` がその enum のコンストラクタへの辺になる（外側のクラスへの辺がない）、角の形 2 つ（本体を持つ定数の作成、既定の形へ委ねる `this(...)`）、変わらない形（最上位の enum、enum の定数の作成）
  - 直す前のコードのまま `./gradlew test --tests 'cherry.fsa.callgraph.*'` を実行し、失敗したテストの名前と誤った辺（呼び出し元 → 呼び出し先）を code-summary に書く（コミットしない）
- [ ] **Step 3：enum の `this(...)` を直す**（FR1.1〜FR1.3、NFR3）
  - `SymbolSolverCallGraphBuilder#solve`（657〜671 行付近）で、`this(...)` をいちばん近くで囲む型の宣言が `ClassOrInterfaceDeclaration` でない（record か enum）ときは、型の解決の部品を使わず「解決できない」とし、自前の解決（`FallbackResolver#explicitConstructor`）に任せる。ローカルの型の扱い（`isLocal`）はいまのまま
  - Step 2 のテストと既存のテストが通ることを確かめる。Step 2・3 を 1 つのコミットにする
- [ ] **Step 4：互換のコンストラクタを消し、テストを書き換える**（FR4.1・FR4.2・FR4.4）
  - 消す前に、対象ごとに `src/main` から呼ばれていないことを grep で確かめる
  - `EffectiveSettings`（8 引数）・`MethodUnit`（8 引数）・`AllocationResult`（9 引数）・`ReportModel`（6 引数）・`FileLineProfile`（4 引数）・`Module`（2 引数）・`FeatureReach`（4 引数）・`CallGraph`（3 引数）のコンストラクタを消し、それを使うテストを正準の形に書き換える（足りない引数は、消したコンストラクタが渡していた既定の値と同じものを明示する。期待値は変えない）
  - `./gradlew test` が通ることを確かめてコミットする
- [ ] **Step 5：使われないメソッドを消し、テストを書き換え、取り決め C5 の変更を記録する**（FR4.1・FR4.2・FR4.3・FR4.4・FR5）
  - `RunStore#writeIntermediate` の 7 引数の形、`Reconciliation#of` の 1 引数の形、`FeatureTotals#zero`、`DisplayRounding#display`、`CallGraphBuilder#create()` の引数なしの形、`SyntheticMethods#contains`・`ParsedSources#enclosingTypeName`・`AnnotationCatalog#isSourceAnnotation` を消し、使っていたテストを残る形に書き換える（期待値は変えない）
  - `ClasspathSpec#empty`・`ScanRequest#of`・`ParsedSources#empty`・`ParserThread#isParserThread`・`ResolutionCache` の計器・`PlatformMatcher#packageOf`/`simpleName`・`IntermediateData$UnparsedFile` のコンストラクタは残す
  - `ArchitectureRulesTest` の C5 の注釈（73 行付近）を、`writeIntermediate` が 8 引数の形だけになったことに合わせて直す
  - `./gradlew test` が通ることを確かめ、実行可能 JAR で `analyze`・`report`（`analyze` の中間データを読む）・`suggest-entrypoints` を、テストのフィクスチャ（`src/test/resources/fixtures/` の end-to-end のもの）に対して `build/` の下に出力して動かし、終了コード 0 を確かめる（Jackson・picocli・Spring の経路で消したものが使われていないこと）。コミットする
- [ ] **Step 6：README と版**（FR3・FR6）
  - `README.md`・`README.en.md` の既知の限界に、ローカルの enum（メソッドの中で宣言した enum）は解析器（JavaParser 3.28.2）が構文を受け付けず、そのファイルはすべての行が解析不可（UNPARSED）になることを書く
  - `build.gradle.kts` の `version` を `0.1.3` にし、README・サンプルの README のコマンドとインストールの例の版を 0.1.3 にする（過去の版を比べる表とリリースの手順の「次の版の例」は変えない）。`printVersion` が `0.1.3`、`build/libs/feature-scale-analyzer-0.1.3.jar` ができ、`--version` が `fsa 0.1.3` を出すことを確かめる。3 つの README のコマンドとインストールの例に `feature-scale-analyzer-0.1.2.jar` が残らないことを grep で確かめる。コミットする
- [ ] **Step 7：サンプルを計測し直す**（FR7、NFR1）
  - 同梱の依存 JAR を `build/self-analysis-cp/` に取り出し直し、前の出力を消してから、0.1.3 の JAR で `samples/self-analysis/fsa.yaml` を計測する。`report.md` と `intermediate/run.json` の絶対パスを `<repo>` に置き換え（スクリプトは `build/` の下）、`samples/` に `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` が残らないことを確かめる
  - NFR1 の (2)(3) を確かめる：消したコンストラクタとメソッドが `methods.jsonl` からなくなり、UNREACHED の code が 452.46 行より減る。`reach.jsonl` の到達したメソッドの集合（機能とシグネチャの組）が、0.1.2 のサンプルから消したメソッドを除いて同じで、新しく到達したメソッドがない（今回の修正で行が変わったメソッドの行の増減は除く）。機能別の値と基盤・共通枠の code は、0.1.2 より増えない（今回の修正で増えた行の分を除き、その分を code-summary に書く）。満たさなければ止まって原因を調べる
  - `samples/self-analysis/README.md` の数字を直し、0.1.2 との違い（片づけで減った未到達）を書く。コミットする
- [ ] **Step 8：全体の確認と記録**（NFR2）
  - `./gradlew clean check` を実行し、Spotless・Error Prone・依存の一覧の確認・checkNotice・全テスト・bootJarTest・行カバレッジ 80% 以上が通ることを確かめる
  - code-summary（取り決め C5 の変更を含む）と source-manifest を書いてコミットする

## Assumptions

- 自前の解決は、enum の中の `this(...)` でも `ownerType`（`p.Outer$Color` の形）で正しいコンストラクタを選べる（Reverse Engineering の確かめ）。選べない形があれば止まってご本人に判断を求める。
- 片づけの対象は `src/main` から呼ばれていない（Reverse Engineering の確かめ）。消して `src/main` のコンパイルが通らなければ、その対象は消さずに残し、code-summary に書く。
