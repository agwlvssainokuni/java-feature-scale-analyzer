# Code Generation Plan — 型の解決の不具合の修正（bugfix）

## Summary

- Builds: 呼び出しグラフを作るあいだ、すべての構文木に同じ型の解決の部品を使う SymbolResolver を付けて外す修正、型の解決の失敗を内部エラーにしない修正、再発を防ぐテスト、版 0.1.1、このプロジェクト自身の計測のサンプル（`samples/self-analysis/`）と README の案内
- Touches: `src/main/java/cherry/fsa/callgraph/TypeResolution.java`・`SymbolSolverCallGraphBuilder.java`（とその周りの callgraph の部品）、`src/test/java/cherry/fsa/ArchitectureRulesTest.java`、`src/test/java/cherry/fsa/callgraph/**`、症状を期待値にしていた既存のテスト、新しいテストのフィクスチャ（`src/test/resources/fixtures/**`）、`build.gradle.kts`（版）、`README.md`・`README.en.md`、`samples/self-analysis/**`
- Tests: 再発を防ぐテスト 約7件（record の読み出し・compact constructor の成分・record の読み出しを引数にする呼び出し・入れ子の型・ラムダや stream を引数にする JDK の呼び出し・2回続けた解析・解決の失敗が終了コード 3 にならないこと）、症状を期待値にしていた既存のテストの期待値の直し
- Adds: なし（新しい同梱のライブラリは足さない）

上流の成果物：`inception/requirements-analysis/requirements.md`（FR1〜FR5、NFR1〜NFR5）、`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md`（既知の不具合）・`architecture.md`・`code-structure.md`、`inception/reverse-engineering/developer-scan.md`。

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

- この作業には按分の規則と総量の整合の変更がないため、実装の後にテストを書く順番が基本。ただし再発を防ぐテスト（FR2.1）は、直す前のコードで失敗することを確かめる（FR2.2）ため、Step 2 で直す前に書いて手元で失敗を確かめ、Step 3 で直してから通す。失敗するテストだけのコミットは `main` に入れない（3 OS の CI を壊さない）。Step 2 と Step 3 は 1 つのコミットにまとめてよい。
- テストの決まったコマンド：`./gradlew test --tests 'cherry.fsa.callgraph.*'`（呼び出しグラフ）、`./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'`、全体は `./gradlew check`。
- 各ステップが終わるたびに、日本語のメッセージで `main` にコミットする。push は Build and Test で行う。
- 既存のテストの期待値は、不具合の症状（RESOLVER_ERROR・欠けた辺・少ない到達）を期待値にしていたものだけを直し、テストのコメントと code-summary に理由を書く。それ以外が変わったら止まって原因を調べる（FR3）。品質の目標（JaCoCo 80%・Error Prone・Spotless・一覧の確認・checkNotice）は下げない。

## Steps

- [x] **Step 1：いまの状態を記録し、不具合を小さく再現するフィクスチャを作る**（FR2.2、NFR1）
  - 変える前に `./gradlew check` が通ることを確かめる（比べる土台）
  - 直す前の自己計測の数字（`samples/self-analysis/output/20261129T063122Z-dac2ab4c/report.md`：機能別の code、UNREACHED の割合、未解決の理由ごとの件数）を code-summary 用に控える
  - record・compact constructor・ラムダ・stream・入れ子の型を含む小さなフィクスチャを `src/test/resources/fixtures/callgraph/` の下に新しく作る（ライセンスヘッダーを付ける）
- [x] **Step 2：再発を防ぐテストを書き、直す前のコードで失敗することを確かめる**（FR2.1・FR2.2・FR2.3・FR1.4）
  - `src/test/java/cherry/fsa/callgraph/` に、Step 1 のフィクスチャで次を確かめるテストを書く：record の読み出しが解決される、compact constructor の中の成分の参照が解決される、record の読み出しを引数にするソースのメソッドの呼び出しで辺ができる、入れ子の型の中の呼び出しが解決される、ラムダや stream を引数にする JDK の呼び出しが外部の呼び出しとして数えられる（RESOLVER_ERROR にならない）、2回続けて解析しても結果が同じ
  - 型の解決の途中で例外が出る場合に、内部エラー（終了コード 3）にならず未解決の `RESOLVER_ERROR` が記録されることを確かめるテストを書く
  - `./gradlew test --tests 'cherry.fsa.callgraph.*'` で、新しいテストが失敗することを確かめ、失敗の内容を code-summary に書く（このステップだけではコミットしない）
- [x] **Step 3：構文木に型の解決の仕組みを付ける**（FR1.1〜FR1.4、NFR3）
  - `TypeResolution` の生成で、解析するすべての構文木に、いまと同じ `CombinedTypeSolver` を使う `JavaSymbolSolver` を SymbolResolver として付け（`Node.SYMBOL_RESOLVER_KEY` の data）、`close()` で外す。型の解決の部品（ソース・指定した依存 JAR・JDK の型）は変えない
  - `TypeResolution` の Javadoc の「inject しない」という設計の判断を、直した理由（record・ラムダ・入れ子の型の解決が構文木の SymbolResolver を要ること、付けるのは呼び出しグラフを作るあいだだけで外すこと）とともに書き直す
  - `ArchitectureRulesTest` の inject を禁じる規則を、新しい設計に合わせて直す（例：SymbolResolver を構文木に付けるのは `TypeResolution` だけに許し、ほかの部品からは禁じる）。規則を消すだけにはしない
  - `SymbolSolverCallGraphBuilder` の try の外にある `declaringType()` などの呼び出しを、失敗しても未解決の `RESOLVER_ERROR` として扱うように直す
  - Step 2 のテストが通ることを確かめる。Step 2・3 を「再発を防ぐテストと修正」として 1 つのコミットにする
- [x] **Step 4：既存のテストの期待値を直す**（FR3.1・FR3.2）
  - `./gradlew test` を動かし、落ちたテストを1つずつ見る。不具合の症状を期待値にしていたもの（`SymbolSolverCallGraphBuilderTest` の stream の RESOLVER_ERROR など、件数・辺の数・end-to-end の結果・`ResourceUsageTest` の回数）だけを正しい値に直し、テストのコメントに理由を書く
  - それ以外の理由で落ちたテストがあれば、期待値を変えずに止まって原因を調べる
- [x] **Step 5：版を 0.1.1 にする**（FR4）
  - `build.gradle.kts` の `version` を `0.1.1` にし、`./gradlew -q printVersion` が `0.1.1`、`./gradlew bootJar` で `build/libs/feature-scale-analyzer-0.1.1.jar` ができ、`java -jar … --version` が `fsa 0.1.1` を出すことを確かめる。0.1.0 を名指ししているテストや README の箇所があれば直す（`v0.1.0` のタグと下書きは変えない）
- [ ] **Step 6：このプロジェクト自身を計測し直し、サンプルを入れる**（FR5.1〜FR5.5、NFR1）
  - 同梱の依存 JAR を `build/self-analysis-cp/` に取り出し直し、前の出力（`samples/self-analysis/output/` の下）を消してから `java -jar build/libs/feature-scale-analyzer-0.1.1.jar analyze --config samples/self-analysis/fsa.yaml` を実行する。`--verbose` でもう一度（出力先は `build/` の下）動かし、`Symbol resolution not configured` がログに出ないことを確かめる
  - 出力の `report.md` と `intermediate/run.json` の中のリポジトリのルートの絶対パスを `<repo>` に置き換える（小さなスクリプトは `build/` の下に置き、リポジトリに入れない）。置き換えた後、`samples/self-analysis/` に `/Users/`・`/home/`・`C:\Users\` で始まるパスが残らないことを `grep` で確かめる
  - `samples/self-analysis/README.md`（日本語）を書く：何を計測したか、3 つの機能と基盤の決め方、計測のし直し方、結果の要点（直す前と後の機能別の code・UNREACHED の割合・未解決の理由ごとの件数、残る未解決の理由と見本）、絶対パスを `<repo>` に置き換えたこと（どのファイルのどの値か）
  - NFR1 の3つの基準（「Symbol resolution not configured」による RESOLVER_ERROR が 0 件、ANALYZE の code ＞ REPORT の code、UNREACHED の code の割合が 62% より下）を確かめて code-summary に書く。満たさなければ止まって原因を調べる
  - `samples/**` が Spotless・解析・テストの対象に入らないことを確かめる（`./gradlew spotlessCheck` が通る）
- [ ] **Step 7：README の案内と全体の確認**（FR5.3、NFR2）
  - `README.md`・`README.en.md` に、サンプル（`samples/self-analysis/`）への短い案内を足す
  - `./gradlew clean check` を実行し、Spotless・Error Prone・依存の一覧の確認・checkNotice・全テスト・bootJarTest・行カバレッジ 80% 以上が通ることを確かめる
  - code-summary と source-manifest を書く

## Assumptions

- JavaParser 3.28.2 の symbol solver は、構文木に SymbolResolver が付いていれば record・ラムダ・入れ子の型を解決できる。Step 2・3 のテストで確かめ、できなければ止まってご本人に判断を求める。
- 解決が増えると、外部の呼び出しの数・辺の数・到達したメソッドの数が増え、解析の時間も延びうる（性能は Build and Test で測る）。
