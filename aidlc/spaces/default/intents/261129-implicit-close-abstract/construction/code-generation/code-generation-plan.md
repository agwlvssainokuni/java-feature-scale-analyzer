# Code Generation Plan — 暗黙の close() と抽象メソッドの宣言の修正（bugfix、v0.1.4）

## Summary

- Builds:
  - try-with-resources の資源ごとに、暗黙の `close()` の呼び出しを記録する（①）。
  - 呼び出し先が本体のないソースのメソッドなら、その宣言への辺も作る（②）。
  - 再発を防ぐテストと、総量の整合のテストを足す。
  - ソースの誤記と古いコメントを直す。
  - README・docs を直し、版を 0.1.4 にして、サンプルを計測し直す。
- Touches:
  - `src/main/java/cherry/fsa/callgraph/CallSiteCollector.java`、`SymbolSolverCallGraphBuilder.java`（必要なら `TypeHierarchy.java`）
  - 誤記のあるソース（`cli/ConfigFileReader.java`・`AnalyzeCommand.java`・`ReportCommand.java`・`SuggestEntrypointsCommand.java`、`core/*`・`callgraph/*` の Javadoc）
  - テスト（新しいテストと、期待値を直す 3 つ）、新しいフィクスチャ
  - `build.gradle.kts`、`README.md`・`README.en.md`、`docs/*.md`、`samples/self-analysis/**`
- Tests：
  - 新しく足すもの
    - ①の再発を防ぐテスト（約 10 件）
    - ②の再発を防ぐテスト（約 8 件）
    - analyze から report までのテスト（1 件）
    - 総量の整合のテスト（EQUAL_REACH と CALL_COUNT で 2 件）
  - 既存のテストの期待値を直すもの：3 か所
- Adds: なし（新しい同梱のライブラリは足さない）

上流の成果物：
- `inception/requirements-analysis/requirements.md`（FR1〜FR7、NFR1〜NFR5、付録の 29 メソッド）
- `inception/reverse-engineering/developer-scan.md`（原因、直し方の候補、影響を受けるテスト、誤記の一覧 E1〜E20）
- `aidlc/spaces/default/codekb/java-feature-scale-analyzer/`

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

- **テストを書く順：**
  - 総量の整合のテスト（FR3.7）は、team.md の決まりのとおり、直す前に書いて失敗を確かめます。
  - 再発を防ぐテスト（FR3.1・FR3.3）も、直す前のコードで失敗することを確かめます（FR3.5）。
  - 失敗している状態はコミットしません。①は Step 2・3、②は Step 4・5 を、それぞれ 1 つのコミットにします。
- **既存のテストの期待値：** 変えるのは FR3.6 の 3 か所だけです。変えるたびに、①②のどちらで説明できるかを code-summary に書きます。按分の end-to-end の期待値が変わったら、止まって原因を調べます。
- **テストのコマンド：** 単体のテストは `./gradlew test --tests 'cherry.fsa.callgraph.*'`、全体は `./gradlew check` です。
- **コミットと push：** 各ステップが終わるたびに、日本語のメッセージで `main` にコミットします。push は Build and Test で行います。
- **品質の目標：** 下げません。

## Steps

- [x] **Step 1：いまの状態を記録する**（NFR1、R-01）
  - 変える前に `./gradlew check` が通ることを確かめる。
  - 0.1.3 のサンプル（`samples/self-analysis/output/20261129T104629Z-c28cc609/`）の数字を、code-summary 用に控える。
- [x] **Step 2：①の再発を防ぐテストを書き、直す前のコードで失敗することを確かめる**（FR3.1・FR3.2・FR3.5）
  - `src/test/java/cherry/fsa/callgraph/` に、資源の型の `close()`（またはその上書き）への辺を確かめるテストを書く。対象の形：
    - 宣言の形、`var`、`try (r)`、`try (this.f)`
    - 複数の資源、catch・finally つき、ラムダの中
    - ソースの子の型が `close()` を上書きするもの
    - 型変数の資源
    - `close()` がソースのインタフェースの抽象メソッドのもの（宣言と実装の両方への辺は、Step 5 の後に確かめる）
    - `final` や注釈の付いた資源の呼び出し箇所の位置
  - JDK の型の資源は外部の呼び出しとして数えられ、型が見つからない資源は未解決になることも確かめる。
  - 直す前のコードのまま `./gradlew test --tests 'cherry.fsa.callgraph.*'` を実行し、失敗したテストの名前を code-summary に書く（コミットしない）。
- [x] **Step 3：①を直す**（FR1.1〜FR1.4）
  - `CallSiteCollector` に種類 `IMPLICIT_CLOSE` を足す（`Kind` の最後に足し、今の並び順は変えない）。`walk` では、`TryStmt` の資源ごとに呼び出し箇所を作る。位置は、資源の宣言の節の始まりにする。
  - `SymbolSolverCallGraphBuilder.Builder` では、資源の静的な型と、その型の引数のない `close()` を型の解決の部品で決める。決めたものは、書かれた呼び出しと同じ経路に渡す。
    - 経路：ソースの宣言なら上書きへ広げる。ソースの外なら、ソースの子の型の上書きか外部の呼び出しにする。決まらなければ未解決にする。
    - 型変数の資源は、上限の型を受け手にする。
  - Step 2 のテストと、既存のテストが通ることを確かめる。Step 2・3 を 1 つのコミットにする。
- [x] **Step 4：②の再発を防ぐテストと総量の整合のテストを書き、直す前のコードで失敗することを確かめる**（FR3.3・FR3.4・FR3.5・FR3.7）
  - `src/test/java/cherry/fsa/callgraph/` に、宣言への辺ができて宣言が到達することを確かめるテストを書く。対象：
    - インタフェースの抽象メソッド（実装が複数のもの、実装がないもの、ラムダだけで実装されるもの）
    - 抽象クラスの抽象メソッド
    - 抽象メソッドへのメソッド参照
    - 親のインタフェースから受け継いだ抽象メソッド
    - 抽象メソッドを持つ enum
    - `Object` のメソッドを再宣言したインタフェース
    - default メソッドと、ソースの外の型の宣言は変わらないこと
  - 実装がないときに NO_IMPLEMENTATION も残ること、`dispatchTargetCount` が宣言を含む数であることを確かめる。
  - `src/test/resources/fixtures/` に、①②を含む小さなフィクスチャを作る（ライセンスヘッダーを付ける）。それを使って次のテストを書く。
    - analyze から report までのテスト（FR3.4）：
      - 同じ呼び出し箇所が、辺と NO_IMPLEMENTATION の両方に出る入力を使う。
      - report が中間データを読み直せること。
      - 要約の呼び出し箇所の数が `callsites.jsonl` の ID の数と、未解決の件数が `unresolved.jsonl` の行の数と一致すること。
      - 総量の整合が OK であること。
    - 総量の整合のテスト（FR3.7）：
      - EQUAL_REACH と CALL_COUNT のそれぞれで、正確な分数で「各機能の合計 ＋ 各枠 ＝ 全体総量」が成り立つこと。
      - 宣言と `close()` の行が機能に入ること（期待値を書く）。
  - 直す前のコード（①を直した後）のまま実行し、失敗したテストの名前を code-summary に書く（コミットしない）。
- [x] **Step 5：②を直し、既存のテストの期待値を直す**（FR2.1〜FR2.5、FR3.6）
  - `SymbolSolverCallGraphBuilder.Builder#sourceCallee` を直す。静的に決まった呼び出し先が、本体のないソースのメソッドなら、`dispatchTargets` の結果にその宣言を足す。対象は、インタフェースの抽象メソッド、抽象クラスの抽象メソッド、enum の抽象メソッド。
  - 実装がソースに 1 つもないときは、宣言への辺に加えて NO_IMPLEMENTATION も記録する。ラムダかメソッド参照で実装されうるときは、宣言への辺だけを作る。
  - `dispatchTargetCount` は、宣言を含めた数にする。
  - 既存のテストの期待値を、次の 3 か所だけ直す。直す前と後の値と理由は code-summary に書く。
    - `SymbolSolverCallGraphBuilderTest#interfaceCallsExpandToImplementationsOrNoImplementation`
    - `SymbolSolverCallGraphBuilderTest#typeNamesAndOverrideListsAreResolvedOnlyOnce`
    - `CallGraphEndToEndTest#interfaceAndParentCallsReachAllImplementations`
  - `./gradlew test` が通ることを確かめ、Step 4・5 を 1 つのコミットにする。
- [x] **Step 6：ソースの誤記を直す**（FR4.1〜FR4.4）
  - 設定ファイルの拡張子の誤りの文（`ConfigFileReader.java:125`）と、`--config` の説明（3 つのコマンド）を「YAML（.yaml・.yml）か JSON（.json）」にする。
  - developer-scan.md の表の E7〜E17 を 1 行ずつ直す。E18 は直さない。
  - `src/main` のコメントから、作った途中の段階の名前（`u1`〜`u7`）を取り除くか、今の振る舞いの説明に書き換える。`grep -rnE '(^|[^A-Za-z0-9_])u[1-7]([^0-9]|$)' src/main/java` が 0 件になることを確かめる。
  - 設定ファイルの拡張子の誤りの文を確かめているテストがあれば、期待する文を直す。`./gradlew test` が通ったらコミットする。
- [x] **Step 7：README・docs・版を直す**（FR5.1〜FR5.4、FR6）
  - `README.md`・`README.en.md` を E3・E5・E6 のとおり直す。
  - `docs/specification.md`・`.en.md` と `docs/report-guide.md`・`.en.md` を直す。
    - E4（拡張子）を直す。
    - E19（①②の振る舞い）を直す。
    - 7.4・7.8 に、辺と NO_IMPLEMENTATION が同じ呼び出し箇所に併存することと、そのときの `dispatchTargetCount` を書く。
    - 版の表記を 0.1.4 にする（過去の事実は変えない）。
    - 日英で同じ箇所が直っていることと、リンクとアンカーがたどれることを確かめる。
  - `build.gradle.kts` の `version` を `0.1.4` にする。README とサンプルの README のコマンドとインストールの例の版を 0.1.4 にする。
  - 確かめ：
    - `printVersion` が `0.1.4` を出す。
    - `build/libs/feature-scale-analyzer-0.1.4.jar` ができ、`--version` が `fsa 0.1.4` を出す。
    - 3 つの README のコマンドとインストールの例に `feature-scale-analyzer-0.1.3.jar` が残らない。
    - 受け付ける拡張子の書き方が、エラーの文・説明・README・仕様書でそろっている（grep で確かめる）。
  - コミットする。
- [ ] **Step 8：サンプルを計測し直し、0.1.3 と比べる**（FR7、NFR1）
  - 同梱の依存 JAR を `build/self-analysis-cp/` に取り出し直す。
  - 0.1.3 の JAR を `gh release download v0.1.3 --pattern '*.jar' --dir build/baseline` で落とす（下書きのリリースの添付。SHA-256 を `4cc7fbab…` と照らす）。
  - 同じ 0.1.4 のソースで、0.1.3 の JAR と 0.1.4 の JAR の両方で `samples/self-analysis/fsa.yaml` を計測する（`build/` の下に出力する）。
  - NFR1 の (2)〜(6) を確かめる。満たさなければ、止まって原因を調べる。
    - ①の 3 メソッドと付録の 29 メソッドが到達している。
    - `DocumentNode#column()` は到達しておらず、呼び出し先にも出ない。
    - UNREACHED の code が 63 行以上減っている。
    - 0.1.3 で到達していたメソッドは、すべて到達のまま。
    - 整合の差が 0。
  - 0.1.4 の出力をサンプルに入れ替える。前の出力は消す。
  - `report.md` と `intermediate/run.json` の絶対パスを `<repo>` に置き換える。スクリプトは使う直前に `build/` の下に作り、置き換えた数を確かめる。
  - `samples/` に `/Users/`・`/home/`・`C:\Users`・OS のユーザー名・`/private/`・`/var/folders` が残っていないことを確かめる。
  - `samples/self-analysis/README.md` の数字と「残る未到達」の説明を直し、0.1.3 との違いを書く。
  - README の表の値が出力の `features.csv`・`buckets.csv` と一致し、`reconciliation.json` が OK であることを確かめてからコミットする。
- [ ] **Step 9：全体の確認と記録**（NFR2・NFR3）
  - `./gradlew clean check` を実行し、次がすべて通ることを確かめる。
    - Spotless、Error Prone
    - 依存の一覧の確かめ、checkNotice
    - 全テスト、bootJarTest
    - ArchUnit（規則は変えない）
    - 行カバレッジ 80% 以上
  - code-summary と source-manifest を書き、コミットする。code-summary には次を書く。
    - 直す前に失敗したテスト
    - 期待値を変えた 3 か所
    - E7〜E17 の 1 行ずつの扱い
    - NFR1 の結果

## Assumptions

- 型の解決の部品で、資源の静的な型と、その型の引数のない `close()` を決められる（developer-scan.md の直し方の候補 1）。決められない形があれば、止まってご本人に判断を求める。
- ②の変更で、按分の end-to-end のフィクスチャの期待値は変わらない。変わる場合は、止まって原因を調べる。
- 下書きのリリース `v0.1.3` の JAR を、比べの元として落とせる。落とせなければ、`git worktree` でタグ `v0.1.3` を `build/` の下に取り出してビルドする。
