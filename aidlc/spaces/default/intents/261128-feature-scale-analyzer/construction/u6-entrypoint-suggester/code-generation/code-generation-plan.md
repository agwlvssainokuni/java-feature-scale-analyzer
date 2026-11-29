# Code Generation Plan — u6-entrypoint-suggester（エントリポイント候補の抽出）

## Summary

- Builds: EntrypointSuggester（候補の拾い方・機能 ID・説明・ひな形の YAML・上書きしない書き出し）と、Cli の `suggest-entrypoints` コマンド
- Touches: `src/main/java/cherry/fsa/suggest/**`（新規）・`cli/SuggestEntrypointsCommand.java`（新規）・`cli/FsaCommand.java`・`app/FsaConfiguration.java`・`messages/**`、`src/test/java/cherry/fsa/**`、`src/test/resources/fixtures/suggest/**`
- Tests: 単体のテスト 約40件（候補・合成・除外・ID・説明・YAML の値・書き出し・権限）、end-to-end 約6件、ArchUnit の許可表に1行
- Adds: なし（新しい依存なし）

上流の成果物：`construction/u6-entrypoint-suggester/functional-design/`（`functional-spec.md`・`rules.md`・`entities.md`）、`nfr-requirements/`（`security-requirements.md`・`tech-stack-decisions.md`）、`nfr-design/security-design.md`・`logical-components.md`、`infrastructure-design/cicd-pipeline.md`、`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。ユーザーストーリーはないため、各ステップは要件（FR・NFR）と業務規則（BR）に対応づけます。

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
- フィクスチャの `.java` にはライセンスヘッダーと `package` の行を付け、整形はしません（team.md の Code Style）。Spring のアノテーションはフィクスチャのソースの中で import するだけで、Spring の JAR は要りません（u2 が import から FQCN に解決する）。
- 契約 C6 のインターフェース（`EntrypointSuggester.suggest(StructureResult)`・`writeTemplate(List<EntrypointCandidate>, Path)`）は契約のとおりにします。

## Steps

- [x] **Step 1：部品の骨組みと境界**（NFR8、`logical-components.md`）
  - `cherry.fsa.suggest` に `EntrypointSuggester`（C6、`create(String toolVersion)`）、`EntrypointCandidate`、`TriggerKind` を作る。`ArchitectureRulesTest` の許可表に `suggest → {core, structure, scan}` を足す
- [ ] **Step 2：アノテーションの対応表と候補の拾い方**（BR1.1〜BR1.6、FR6.1、Q3）
  - `AnnotationCatalog`（標準の FQCN と、ソースの合成アノテーションを推移的に。循環しても終わる）、`CandidateFinder`（Controller のマッピング・イベントリスナー・定期実行・Runner の run、除外、種類の順）
  - テスト：5 種類、合成と合成の合成、`@TransactionalEventListener`・`@Schedules`、Controller でないクラスのマッピング、型にだけ付いた RequestMapping、本体のないメソッド、抽象クラスの run、受け継いだ run を1回だけ、1 メソッドに複数の種類
- [ ] **Step 3：機能 ID**（BR2.1〜BR2.3、Q1・Q2）
  - `FeatureIdNamer`（単語の区切り、英数字以外を _、<init> を INIT、64 文字の切り詰め、シグネチャの辞書順で _2・_3、付けた ID の重なりも避ける）
  - テスト：`OrderController#place`、`HTTPClientController`、64 文字を超える名前、オーバーロード、別のパッケージの同じ単純名、`_2` がほかの ID と重なる場合
- [ ] **Step 4：説明のパスと HTTP のメソッド**（BR3.1）
  - `MappingDescriber`（ParsedSources の構文木で、シグネチャからメソッドの宣言と型の宣言を見つけ、value / path の文字列のリテラルを読んでつなぐ。合成アノテーションは @interface に付いた標準のアノテーションから。`RequestMapping` の method 属性。専用スレッドの上で。DisplayText で加工）
  - テスト：型とメソッドのパスをつなぐ、`@GetMapping` と `@RequestMapping(method = RequestMethod.POST)`、文字列の並び、定数（パスを書かない）、合成アノテーションのパス、制御文字と長い値
- [ ] **Step 5：ひな形の YAML**（BR3.1・BR3.3、NFR11.1、`security-design.md` 1）
  - `TemplateWriter`（`ObjectNode` の木、`MINIMIZE_QUOTES` 無効の明示・`WRITE_DOC_START_MARKER` 無効・`SPLIT_LINES` 無効、`\r\n`・`\r` を `\n` に、先頭のコメントに版（英数字・.・- だけ）、候補なしの空のひな形）
  - テスト：出力を u4 の `DefinitionLoader.loadEntrypoints` で読み戻して同じ値、YAML の記号・改行・制御文字・`yes`・`null`・150 文字を超える値、`---`・`\r`・折り返しがない、同じ入力で同じバイト列、空のひな形
- [ ] **Step 6：上書きしない書き出し**（BR3.2、NFR11.2〜NFR11.4、`security-design.md` 2）
  - `TemplateFileWriter`（`toAbsolutePath().normalize()`、NOFOLLOW_LINKS の確かめ、`.fsa-suggest-<乱数>.tmp` を `createFile`、`createLink`、`FileAlreadyExistsException` 以外の失敗は `CREATE_NEW` + NOFOLLOW_LINKS の直接書き、finally で一時ファイルを消す、書き込みの IOException は入力の誤り）と、差し替えの口 `FileOps`（package-private、本番は `Files`）。どちらの経路で書いたかを結果に持つ
  - テスト：既存のファイル、既存のファイルを指す記号リンク、宛先のない記号リンク、親のない相対パス、長いファイル名、正常に書いたときハードリンクの経路を通る、`createLink` の失敗の差し込みで直接書きに回り上書きしない、書き込みの失敗の差し込みで一時ファイルも出力先も残らない、POSIX で権限が `createFile` と同じ（記号リンクは作れない Windows だけ飛ばす。権限は Windows で飛ばす）
- [ ] **Step 7：DefaultEntrypointSuggester**（WF2、C6）
  - 上を組み合わせ、`suggest` は候補をシグネチャの辞書順に、`writeTemplate` は TemplateWriter と TemplateFileWriter で書く
- [ ] **Step 8：suggest-entrypoints コマンド**（BR4.1、E1、FR7.1、`logical-components.md`）
  - `SuggestEntrypointsCommand`（picocli。`--project-root`・`--output`（既定 `./entrypoints.yaml`）・`--config`・`--include-tests`・`--module`・`--exclude-module`・`--exclude`・`--lang`）。設定は u4 の `SettingsResolver`、流れは ProjectScanner → LineClassifier → StructureAnalyzer → EntrypointSuggester。出力先の確かめを解析の前に行う。表示（種類ごとの数、書いたファイル、解析できなかったファイルの数、候補なし）は Messages のキーで（日本語。英語は u5）。版は `ToolVersion` から取って `EntrypointSuggester.create` に渡す
  - `FsaCommand` のサブコマンドに足し、`FsaConfiguration` で部品を登録する
- [ ] **Step 9：end-to-end のテスト**（FR6.1 の2つの受け入れ基準、NFR3・NFR4・NFR9）
  - `src/test/resources/fixtures/suggest/` の `suggest-basic`・`suggest-composed`・`suggest-edge`・`suggest-none` で `suggest-entrypoints` を動かす。`suggest-basic` のひな形を直さずに `analyze` に渡して終了コード 0。候補なしで「候補なし」・空のひな形・終了コード 0。出力先が既にあれば終了コード 1 で上書きしない。壊れたファイルを含むと、その数を表示して続ける。同じ入力で2回出力して同じバイト列
- [ ] **Step 10：全体の確認**（NFR7）
  - 前の Unit のテストの期待値がこの Unit の変更で変わるなら、規則にもとづいて直し、理由をテストのコメントに書く
  - `./gradlew check` を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる

## Assumptions

- Step 6 の `FileOps` は、書き出しの失敗の分岐をテストで通すための package-private の口です（インフラ設計のレビューの指摘）。公開の型や C6 の形は変えません。
- Step 8 の表示の文言は日本語だけを用意します。`--lang en` の英語の文言は u5（Messages の仕上げ）で足します。
