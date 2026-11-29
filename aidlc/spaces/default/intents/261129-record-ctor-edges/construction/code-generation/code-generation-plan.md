# Code Generation Plan — record のコンストラクタの辺の修正（bugfix）

## Summary

- Builds: `new R(...)`（R は compact constructor を持つソースの record）の解決を compact constructor への辺に結び付ける修正、ソースの型のコンストラクタに結び付けられないときに未解決（`NOT_IN_SOURCE`）として記録する修正、入れ子の record の `this(...)` の確かめ（外れていれば修正）、再発を防ぐテスト、版 0.1.2、サンプルの計測し直し
- Touches: `src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java`（`Builder#resolved` とその周り。必要なら `FallbackResolver.java`）、`src/test/java/cherry/fsa/callgraph/**`、新しいテストのフィクスチャ（`src/test/resources/fixtures/callgraph/**`）、症状を期待値にしていた既存のテスト、`build.gradle.kts`（版）、`README.md`・`README.en.md`（版の記述）、`samples/self-analysis/**`
- Tests: 再発を防ぐテスト 約8件（FR4.1〜FR4.4・FR4.6〜FR4.8 と入れ子の record の FR3.1）、症状を期待値にしていた既存のテストの期待値の直し
- Adds: なし（新しい同梱のライブラリは足さない）

上流の成果物：`inception/requirements-analysis/requirements.md`（FR1〜FR7、NFR1〜NFR5）、`inception/reverse-engineering/developer-scan.md`、`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md`（既知の不具合）。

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

- 按分の規則と総量の整合の変更はないので、実装の後にテストを書く順番が基本。ただし再発を防ぐテストは、直す前のコードで失敗することを確かめる（FR4.5）ため、Step 2 で直す前に書いて手元で失敗を確かめ、Step 3 で直してから通す。失敗するテストだけのコミットは `main` に入れない（Step 2〜4 を 1 つのコミットにしてよい）。
- テストの決まったコマンド：`./gradlew test --tests 'cherry.fsa.callgraph.*'`、全体は `./gradlew check`。
- 各ステップが終わるたびに、日本語のメッセージで `main` にコミットする。push は Build and Test で行う。
- 既存のテストの期待値は、不具合の症状（外部の呼び出しの数・欠けた辺・少ない到達）を期待値にしていたものだけを直し、テストのコメントと code-summary に理由を書く。それ以外が変わったら止まって原因を調べる（FR5）。品質の目標は下げない。

## Steps

- [x] **Step 1：いまの状態を記録し、フィクスチャを作る**（FR4.5、NFR1）
  - 変える前に `./gradlew check` が通ることを確かめる
  - 直す前の自己計測の数字（`samples/self-analysis/output/20261129T081210Z-9ba47b4e/`：機能別の code、UNREACHED、未解決の理由ごとの件数、`externalCallCount`、`new` から compact constructor への辺の数＝0）を code-summary 用に控える
  - `src/test/resources/fixtures/callgraph/` の下に、次を含む小さなフィクスチャを新しく作る（ライセンスヘッダーを付ける）：compact constructor を持つ record とその `new`、compact constructor と `this(...)` で委ねる別の形のコンストラクタを持つ record（`MethodUnit` の形）とその 2 つの形の `new`、ジェネリクスの型・可変長引数・配列・入れ子の型を部品に持つ compact constructor の record とその `new`、コンストラクタを書いていない record とその `new`、クラスの中に入れ子になった record の `new` と `this(...)`
- [x] **Step 2：再発を防ぐテストを書き、直す前のコードで失敗することを確かめる**（FR3.1・FR4.1〜FR4.8）
  - `src/test/java/cherry/fsa/callgraph/` に、Step 1 のフィクスチャで次を確かめるテストを書く：compact constructor への辺（FR4.1）、2 つの形の `new` がそれぞれ正しいコンストラクタへの辺（FR4.2）、`externalCallCount` を等号で確かめる（FR4.3）、部品の型がジェネリクス・可変長引数・配列・入れ子の型のときの辺（FR4.6）、コンストラクタを書いていない record は合成のコンストラクタへの辺のままで未解決にならない（FR4.7）、入れ子の record の `this(...)` と `new` の解決先（FR3.1）
  - テスト用の型の解決の部品で、ソースの型の、ソースの位置のないコンストラクタを返す解決をわざと起こし、外部の呼び出しに数えられず、`NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): 式` の未解決が 1 件記録されることを確かめるテストを書く（FR4.8）
  - 到達の end-to-end で、compact constructor の行が機能に入ることを確かめるテストを書く（FR4.4。既存の end-to-end のフィクスチャに compact constructor の record を足すか、新しいフィクスチャで）
  - `./gradlew test --tests 'cherry.fsa.callgraph.*'`（と end-to-end のテスト）で、新しいテストのうち FR4.1〜FR4.4・FR4.6・FR4.8 が失敗することを確かめ、失敗の内容を code-summary に書く（FR4.7 と、外れていれば FR3.1 は直す前から通りうる。その結果も書く）。このステップだけではコミットしない
- [x] **Step 3：compact constructor への結び付けと、取りこぼしの未解決を直す**（FR1.1〜FR1.3・FR2.1・FR3.1、NFR3）
  - `SymbolSolverCallGraphBuilder` の `Builder#resolved`（663〜699 行）で、宣言した型がソースの record で、`toAst()` が空のコンストラクタのとき、合成のコンストラクタがなければ、その record の compact constructor の節（`RecordDeclaration#getCompactConstructors()`）を `parsed.signatureOf` で引いてシグネチャを得て、その辺を記録する。仮想の呼び出しとしては扱わない
  - ソースの型のコンストラクタなのに、ソースのシグネチャ（合成を含む）に結び付けられなかったときは、`externalCalls++` に進まず、`NOT_IN_SOURCE` の未解決として、メッセージ `NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): 式` で記録する（出力の項目は増やさない）
  - Step 2 の FR3.1 のテストで入れ子の record の `this(...)` が外側のクラスのコンストラクタに解決されていたら、その record のコンストラクタに解決されるよう直す（外れていなければ直さない）
  - Step 2 のテストが通ることを確かめる
- [x] **Step 4：既存のテストの期待値を直す**（FR5）
  - `./gradlew test` を動かし、落ちたテストを1つずつ見る。不具合の症状を期待値にしていたもの（`externalCallCount`、辺の数、到達、end-to-end の結果）だけを正しい値に直し、テストのコメントに理由を書く。それ以外の理由で落ちたら、止まって原因を調べる
  - Step 2〜4 を「再発を防ぐテストと修正」として 1 つのコミットにする
- [x] **Step 5：版を 0.1.2 にする**（FR6）
  - `build.gradle.kts` の `version` を `0.1.2` にし、`./gradlew -q printVersion` が `0.1.2`、`build/libs/feature-scale-analyzer-0.1.2.jar` ができ、`java -jar … --version` が `fsa 0.1.2` を出すことを確かめる。README・サンプルの README のインストールや計測のし直し方の例の版（0.1.1 を名指ししている箇所）を 0.1.2 にする（リリースの手順の「次の版の例」は前の作業のご本人の判断で変えない）
- [x] **Step 6：サンプルを計測し直す**（FR7.1・FR7.2、NFR1）
  - 同梱の依存 JAR を `build/self-analysis-cp/` に取り出し直し、前の出力（`samples/self-analysis/output/` の下）を消してから、0.1.2 の JAR で `samples/self-analysis/fsa.yaml` を計測する。`report.md` と `intermediate/run.json` の絶対パスを `<repo>` に置き換え（スクリプトは `build/` の下）、`samples/` に `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` が残らないことを確かめる
  - NFR1 の4つの基準（ソースの中で `new` されている compact constructor すべてに辺がある、`NOT_IN_SOURCE(unmapped source constructor` の未解決が 0 件、UNREACHED の code が 1,630.44 行より 500 行以上減る、README にその 0 件を書く）を確かめて code-summary に書く。満たさなければ止まって原因を調べる
  - `samples/self-analysis/README.md` の数字（版・機能別の規模・未到達・未解決の内訳・例外のクラス別の内訳）を直し、0.1.1 と 0.1.2 の違い（record のコンストラクタの辺）を書く
- [ ] **Step 7：全体の確認と記録**（NFR2）
  - `./gradlew clean check` を実行し、Spotless・Error Prone・依存の一覧の確認・checkNotice・全テスト・bootJarTest・行カバレッジ 80% 以上が通ることを確かめる
  - code-summary と source-manifest を書く

## Assumptions

- `RecordDeclaration#getCompactConstructors()` の節は、構造の解析が `ParsedSources` に記録した節と同じもので、`parsed.signatureOf` で引ける（Reverse Engineering の調べ）。引けなければ、`hierarchy.methodsOf(type)` から種類 `COMPACT_CONSTRUCTOR` のものを探す。
- 直すと、外部の呼び出しの数が減り、辺・到達・機能別の規模が増える。
