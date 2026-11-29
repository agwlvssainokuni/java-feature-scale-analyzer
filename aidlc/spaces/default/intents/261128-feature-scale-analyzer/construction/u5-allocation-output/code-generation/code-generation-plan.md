# Code Generation Plan — u5-allocation-output（按分と出力③の完成）

## Summary

- Builds: 按分を要件どおりに仕上げ（基盤・共通枠、CALL_COUNT、メソッド外の細部、表示の注記、内訳）、中間データの書き出しと読み込み、`report` コマンド、全出力形式（jsonl・json・csv・md の6節）、英語の文言、進み具合と要約、サブコマンドと終了コード
- Touches: `src/main/java/cherry/fsa/allocation/**`・`run/**`・`report/**`・`messages/**`・`cli/**`・`app/FsaConfiguration.java`、`src/test/java/cherry/fsa/**`（`ArchitectureRulesTest` の許可表を含む）、`src/test/resources/fixtures/allocation/**`
- Tests: 按分と整合のテスト 約30件（先に書く）、単体のテスト 約60件、end-to-end 約10件
- Adds: なし（新しい依存なし）

上流の成果物：`construction/u5-allocation-output/functional-design/`（`functional-spec.md`・`rules.md`・`entities.md`）、`nfr-requirements/`（`security-requirements.md`・`tech-stack-decisions.md`）、`nfr-design/security-design.md`・`logical-components.md`、`infrastructure-design/cicd-pipeline.md`、`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。ユーザーストーリーはないため、各ステップは要件（FR・NFR）と業務規則（BR）に対応づけます。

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

- この Unit は按分の規則と総量の整合を変えます。team.md の Ordering のとおり、按分の規則と総量の整合のテスト（Step 1）を先に書いて、失敗を確かめてから実装（Step 2）します。それ以外の層（中間データ・出力・文言・コマンド）は、実装を書いた後にその層のテストを書いて実行し、通ってから次へ進みます。テストの道具（JUnit・AssertJ・ArchUnit・JaCoCo）は u1 で用意済みで、この Unit の単体のテストのコマンドは `unit-test-instructions.md` に書きます。
- Step 1 のテストだけのコミットは `main` で `./gradlew check` が失敗します。u1 の cicd-pipeline.md の例外（その後の実装のコミットまでの間だけ。メッセージに「テストを先に追加（失敗する）」と書く）に従います。push は Step 2 の実装のコミットまで行いません（失敗するコミットだけを CI に流さない）。
- 各ステップが終わるたびに、日本語のメッセージで `main` にコミットします（project.md の Way of Working）。`.idea/` の変更もコミットします（team.md）。
- 契約 C5 のインターフェースと E5・E6 のファイルの形は変えず、互換のある項目だけを足します。

## Steps

- [ ] **Step 1：按分の規則と総量の整合のテストを先に書く**（FR4.1〜FR4.8、BR1〜BR5、ADR-005）
  - `src/test/java/cherry/fsa/allocation/` に、手で作った AllocationInput で、FR4.1〜FR4.8 の各受け入れ基準（`*Util` の基盤、10/3、9 行を 6 と 3、IMPLICIT の DI コンストラクタを CALL_COUNT で全部 F に・0 で割らない、メソッド外 8 行を 6 と 2、DTO の UNREACHED、3つの枠、3.33 ×3 と差 0.01 の注記、両方式で OK、内訳の和）と、重みの合計 0 の均等と記録、ファイル単位の基盤（解析不可のファイルを含む）、matchedRuleId の決め方、行の種類ごとの比率（comment の合計 0 で code の比率）、NG の判定（1行を落とす細工）のテストを書く
  - `./gradlew test --tests 'cherry.fsa.allocation.*'` を実行して、新しいテストが失敗することを確かめる（失敗の内容を記録）。コミットのメッセージは「Step 1: テストを先に追加（失敗する）按分の規則と総量の整合」
- [ ] **Step 2：按分を仕上げる（AllocationEngine）**（BR1〜BR5、NFR1.5、`security-design.md` 1）
  - `PlatformMatcher`（core の Glob、FILE を先に、次に CLASS・METHOD を書いた順）、CALL_COUNT の重み、`FractionAccumulator`（分母ごと）、メソッド外の行の種類ごとの比率、`DisplayRounding`（HALF_UP と注記の値）、内訳の3つの行の種類、`AllocationResult`・`Reconciliation`・`FeatureTotals` に足す項目（entities.md）。枠への行の shareKind は null のまま
  - Step 1 のテストがすべて通ることを確かめる
- [ ] **Step 3：按分の性能の小さなテスト**（NFR1.4・NFR1.5、cicd-pipeline.md 2）
  - 10,000 メソッド × 50 機能、200 機能に分かれるメソッド、CALL_COUNT で分母の種類が 10,000 の入力で、結果が正しく 30 秒以内（`@Timeout`）
- [ ] **Step 4：実行のディレクトリと中間データの書き出し（RunStore）**（BR7、BR6.2 の digest、NFR5.6・NFR5.7、`security-design.md` 2・3）
  - `RunDirectories`（作り直し最大 16 回）、`IntermediateRecordWriter`（JsonGenerator で E5 の列の順、分数の文字列、UTF-8・LF、CREATE_NEW）、`writeIntermediate`（run.json を最後に）・`writeDiagnostics`（自分の diagnostics.jsonl に APPEND）、`EntrypointDigest.digestOf`
  - `ArchitectureRulesTest` の許可表の `run` を `{core, scan, structure, callgraph, reach, definition}` に広げ、`EntrypointDigest` を `PUBLIC_NON_CONTRACT_CLASSES` に足す
  - テスト：既にある実行 ID、実行のディレクトリに同じ名前のファイル、すべてのレコードに runId と rulesetVersion、digest が書き方（YAML / JSON・順・空白）によらず同じ、値の `../` がファイル名に使われない
- [ ] **Step 5：中間データの読み込み（RunStore）**（BR6.1、NFR10.9〜NFR10.11、`security-design.md` 4）
  - `BoundedLineReader`（1 MB）、`IntermediateRecordReader`（行ごとのパーサー、UTF-8 に固定、重複キーと後ろの字句は誤り、知らない項目は無視）、`readIntermediate`（run.json がなければ断る、schemaVersion、値の確かめを最大 20 件、AllocationInput の組み立て）
  - テスト：cicd-pipeline.md 2 の中間データの読み込みのテストの各行（改行のない 2 MB の行など）、正常な中間データからの AllocationInput が analyze のものと同じ
- [ ] **Step 6：jsonl・json・csv の出力（ReportWriter）**（BR8.1・BR8.2、FR5.2・FR5.4、NFR10.12、`security-design.md` 5）
  - `JsonlReportWriter`・`JsonReportWriter`（result/result.json）・`CsvReportWriter`（jackson-dataformat-csv、`CsvFormulaGuard`）・`CompositeReportWriter`。reconciliation.json は形式によらず最後に書く。features・buckets・shares（E6 の列）、comment・blank の内訳は json・jsonl に
  - テスト：FR5.4 の受け入れ基準（カンマを含むシグネチャ）、引用符・改行、`=` などで始まる値の `'`、4 形式で値が一致、決まった順
- [ ] **Step 7：Markdown のレポートの6節（ReportWriter）**（BR8.3、FR5.5、Q3）
  - `MarkdownReportWriter` を6節に広げる（総量の整合、機能別の規模と内訳、基盤・共通枠の規則ごと、3つの枠、要確認（理由ごとに 50 件と「ほかに N 件」、解析不可は全件）、算出方法（設定と出どころ・元の実行 ID・csv の ' の扱い））。`MarkdownText`（`|` と改行を逃がし、DisplayText）
  - テスト：6節の見出し、50 件の上限、表を壊さない値、丸めの注記の文
- [ ] **Step 8：英語の文言（Messages）**（BR10.1、FR5.5・FR5.6）
  - `EnglishMessages`（すべての MessageKey。u6 の SUGGEST_* を含む）、`DefaultMessages`（欠けたら日本語に戻して MESSAGE_FALLBACK を1回）
  - テスト：すべての鍵に日本語と英語がある、欠けたときの戻し方
- [ ] **Step 9：コマンド（Cli）**（BR6・BR9、FR4.9・FR5.6・FR7.1・FR7.2、E1）
  - `ReportCommand`（--run-dir・--entrypoints・--platform・--config・--output-dir・--format・--allocation・--ruleset-version・--lang。元の実行の値を既定に（sourceRun）、digest の比べ方、新しい実行に中間データを書く）、`AnalyzeCommand`（CALL_COUNT・形式・言語・基盤コード定義を最後までつなぐ、書く順）、`SummaryPrinter`（進み具合と要約、OK / NG、--lang）、`FsaCommand`（3つのサブコマンド、知らないサブコマンドで一覧と終了コード 1）、内部エラーの表示（終了コード 3）。`suggest-entrypoints` の表示も --lang に従わせる
  - `EffectiveSettings` の値の出どころに sourceRun を足す
  - テスト：FR4.9 の受け入れ基準2つ、FR5.6 の受け入れ基準、FR7.1・FR7.2 の受け入れ基準
- [ ] **Step 10：end-to-end と再現性のテスト**（FR5.1〜FR5.3、FR4.8、NFR3.2・NFR3.3、cicd-pipeline.md 2）
  - `src/test/resources/fixtures/allocation/allocation-e2e/`（マルチモジュール、基盤コード定義つき）で analyze → report。2回の analyze で2つのディレクトリ、jsonl・csv・md で値が一致、すべてのレコードに runId と rulesetVersion、--lang en で見出しと要約が英語で数値が同じ、整合 NG の細工で全出力と終了コード 2、③で失敗しても report でやり直せる、2回の出力が runId・startedAt を除いて同じバイト列、report を2回で同じ
- [ ] **Step 11：全体の確認**（NFR7）
  - 前の Unit のテストの期待値がこの Unit の変更（基盤・内訳・表示・出力の形式）で変わるなら、規則にもとづいて直し、理由をテストのコメントに書く
  - `./gradlew check` を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる

## Assumptions

- Step 1 のテストだけのコミットは、u1 で決めた例外のとおり `main` で一時的に `./gradlew check` を失敗させます。Step 2 の実装のコミットまで push しません（Unit ごとの push は確認の区切りの後）。
- 入力の誤りの文（u4 の FsaInputException）は初版では日本語のままです（rules.md の Assumptions）。
