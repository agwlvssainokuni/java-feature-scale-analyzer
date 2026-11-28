# Code Generation Plan — u4-inputs（入力の完成）

## Summary

- Builds: 入力の読み込みを要件どおりに仕上げる（Maven / Gradle のモジュールの検出と選択、除外の glob とテストコードの場所、エントリポイント定義の JSON、基盤コード定義の YAML / JSON / CSV、設定ファイルと優先順位、依存 JAR のディレクトリ、入力の誤りのまとめての報告、安全な読み込み）
- Touches: `src/main/java/cherry/fsa/core/**`・`scan/**`・`definition/**`・`cli/**`・`run/EffectiveSettings.java`、`src/test/java/cherry/fsa/**`、`src/test/resources/fixtures/inputs/**`、`gradle/libs.versions.toml`・`build.gradle.kts`・`gradle/runtime-dependency-allowlist.csv`・`gradle.lockfile`
- Tests: 単体のテスト 約70件（読み込みの入口・値の加工・glob・安全な読み込み・定義・基盤コード定義・モジュールの検出・列挙・設定）、end-to-end 約8件、ArchUnit 3件の追加
- Adds: 1 の依存（jackson-dataformat-csv、Q1 で選択済み）; see Assumptions

上流の成果物：`construction/u4-inputs/functional-design/`（`functional-spec.md`・`rules.md`・`entities.md`）、`nfr-requirements/`（`security-requirements.md`・`tech-stack-decisions.md`）、`nfr-design/security-design.md`・`logical-components.md`、`infrastructure-design/cicd-pipeline.md`、`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。ユーザーストーリーはないため、各ステップは要件（FR・NFR）と業務規則（BR）に対応づけます。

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
- フィクスチャの `.java` にはライセンスヘッダーと `package` の行を付け、整形はしません（team.md の Code Style）。pom.xml・settings.gradle(.kts)・定義ファイルのフィクスチャは、テストの中で読むだけです（Maven・Gradle として動かさない）。
- 契約 C4 のインターフェース（`ProjectScanner.scan(ScanRequest)`、`DefinitionLoader.loadEntrypoints(Path)`・`loadPlatformRules(Path)`）は契約のとおりにし、record には互換のある項目だけを足します。

## Steps

- [x] **Step 1：読み込みの入口・値の加工・glob・入力の誤りの型（core）**（NFR10.3・NFR10.6・NFR10.7、NFR4.2、BR2.1、BR6.1、`security-design.md` 1・5・6）
  - `cherry.fsa.core.InputText`（`readBytes`・`readUtf8`・`readUtf8Lenient`。通常のファイルか、読みながら 10 MB を数える、BOM、厳密な UTF-8）
  - `cherry.fsa.core.DisplayText.quote`（コードポイントで 200 文字、制御文字・区切り・双方向の制御を `\uXXXX`）
  - `cherry.fsa.core.Glob`（`**`・`*`・`?` だけ、`/` 区切り、大文字と小文字を区別、`[`・`{` は誤り）
  - `cherry.fsa.core.InputProblem`、`FsaInputException` に `problems`・`omittedCount`（u1 の項目は1件目の値として残す）
  - `DiagnosticKind` に MODULE_NOT_FOUND・MODULE_DETECTION_INCOMPLETE・SINGLE_MODULE・EXCLUDED_BY_DEFAULT・CLASSPATH_EMPTY_DIRECTORY・CLASSPATH_ENTRY_SKIPPED を足す
  - テスト：10 MB ちょうどと超え、ディレクトリ、名前付きパイプ（Windows のときだけ作れなければ飛ばす）、BOM、壊れた UTF-8 の行、加工（長さ・制御文字・U+202E）、glob の当てはまりと誤り
- [x] **Step 2：依存 jackson-dataformat-csv を足す**（NFR5.2、tech-stack-decisions.md、cicd-pipeline.md 1）
  - `gradle/libs.versions.toml` と `build.gradle.kts`（実行時の依存）に足す。版は Spring Boot の BOM のまま
  - `gradle/runtime-dependency-allowlist.csv` に全列を埋めた行を足す（ライセンスを jar の中の表記で確かめる）。`./gradlew dependencies --write-locks` でロックファイルを更新し、同じコミットにする
  - 確かめ：`./gradlew checkRuntimeDependencyAllowlist`
- [x] **Step 3：位置つきの安全な読み込み（definition の SafeDocuments）**（NFR10.1〜NFR10.3、BR3.5、`security-design.md` 2）
  - `SafeDocuments` と `DocumentNode`（位置つきの木）。YAML は `LoadSettings.setCodePointLimit(10 MB)` と `StreamReadConstraints`（深さ 64）。字句の段でタグ・アンカー・別名（`isCurrentAlias`）・2つめの文書・深さを、木の段で重複キー・文字列でないキー・マージキーを拒む。CSV は jackson-dataformat-csv の字句から行と列を作る
  - テスト：タグ、アンカー、別名、マージキー、重複キー、2つめの文書、深さ 65、3 MB を超え 10 MB 以下の YAML が読める、構文の誤りの行、JSON の同じ確かめ、CSV の引用と値の中の改行と行番号
- [ ] **Step 4：エントリポイント定義（YAML / JSON）と誤りの集め方**（FR1.2・FR1.6・FR1.7、BR3.1〜BR3.4、BR6.1）
  - `EntrypointDefinitionReader`（木を E2 の項目に照らす）と `DefaultDefinitionLoader`（u1 の `YamlDefinitionLoader` を置き換える）。誤りを最大 20 件集め、項目の行を付ける。BR3.4 の直し方（型引数・可変長・FQCN でない型名・入れ子の `$`）
  - テスト：YAML と JSON で同じ結果、多対多、同じ機能の中の重複、知らない項目、featureId の欠落（ファイル・行・項目・直し方）、21 件以上の誤りで 20 件と「ほかに N 件」、拡張子の誤り、正規形の誤りの直し方、`#save` と `#save(java.lang.String)`
- [ ] **Step 5：基盤コード定義（YAML / JSON / CSV）**（FR1.3、BR4.1〜BR4.5）
  - `PlatformRule` と `PlatformRuleReader`。`DefinitionLoader` に `loadPlatformRules(Path)` を足す（C4 のとおり）。id の省略は `rule-<並びの番号>`、組み合わせと値の形の確かめ、CSV の見出しと4列
  - テスト：同じ内容の3形式で同じ並びの PlatformRule（sourceFile と sourceLine を除く）、ファイル glob・パッケージ・メソッドの混在、2つのキーを書いた規則、単純名のアノテーション、id の重複、見出しの誤り、0件の rules
- [ ] **Step 6：Maven と Gradle の読み取り（scan）**（FR1.1、BR1.1〜BR1.3、NFR10.4・NFR10.5、`security-design.md` 3・4）
  - `MavenModuleReader`（StAX、DTD の出来事と実体の参照を拒む、深さ 64、`/project/modules/module` だけ）。`GradleSettingsReader`（コメントと文字列を見分ける字句の読み取り、`include` の文字列、途中のプロジェクトもモジュールに、拾えない書き方で警告1件）
  - テスト：入れ子の modules、pom.xml を指す module、profiles の modules を読まない、XXE と DOCTYPE で入力の誤り、壊れた pom.xml、Kotlin と Groovy の include、":web:api" → `web` と `web/api`、文字列の中の `//`、変数の include・includeBuild・projectDir で警告
- [ ] **Step 7：モジュールの決め方とファイルの列挙（scan）**（FR1.1・FR1.5、BR1.4〜BR1.6・BR2.1〜BR2.3、NFR4.1）
  - `ModuleResolver`（実際のパスでの対象ルートの内外の判定、"." を必ず含める、SINGLE_MODULE の書き分け、`--module`・`--exclude-module` を入れ子ごと、知らない名前は入力の誤り）。`DefaultProjectScanner` を広げる（既定と指定の glob、テストコードの場所、最も深いモジュールへの帰属、EXCLUDED_BY_DEFAULT、同じファイルは1回）。`Module` に `buildSystems`・`excluded`、`BuildSystem` に MAVEN・GRADLE を足す。u1 の「u4 まで使えない」の内部エラーを外す
  - フィクスチャ：`src/test/resources/fixtures/inputs/` に `maven-multi`・`gradle-multi`（kts と groovy）・`plain`・`test-and-generated`・`build-package`
  - テスト：functional-spec.md 6章の表の各行（FR1.1 の2つの受け入れ基準、FR1.5 の2つの受け入れ基準）、外を指す相対・絶対・記号リンクのモジュール
- [ ] **Step 8：設定ファイルと優先順位、依存 JAR のディレクトリ（cli）**（FR1.4、BR5.1〜BR5.5、NFR4.3）
  - `ConfigFileReader`（SafeDocuments で E4 を読み、知らないキー・型・値の誤りを集める、パスは設定ファイルの場所から）、`SettingsResolver`（キーごとに引数 > 設定ファイル > 既定値、並びは置き換え、出どころの記録）、`ClasspathExpander`（JAR とディレクトリの直下の `*.jar`、記号リンクの外は警告）
  - `run.EffectiveSettings` を E1・E4 のすべてのキーと `sourceOfEachValue` に広げる（u1 の項目は残す）。`AnalyzeCommand` に E1 の残りのオプション（`--platform`・`--config`・`--format`・`--allocation`・`--ruleset-version`・`--lang`・`--include-tests`・`--module`・`--exclude-module`・`--exclude`・`--classpath`）を足し、`--project-root` と `--entrypoints` は設定ファイルでも渡せるよう picocli の必須を外して BR5.4 で確かめる
  - テスト：FR1.4 の受け入れ基準（設定で EQUAL_REACH、引数で CALL_COUNT → CALL_COUNT で出どころ argument）、並びの置き換え、相対パスの解き方、知らないキー、必須の値がないときの直し方、依存 JAR の並び（`;` と `:`、ディレクトリの直下だけ、辞書順、重複、JAR でないファイル）
- [ ] **Step 9：入力の誤りの表示と確かめの順番、診断の値の加工（cli）**（FR1.6、BR6.1・BR6.2、NFR10.7・NFR10.8）
  - `InputErrorPrinter`（標準エラーに、ファイル・行・項目・理由・直し方を最大 20 件と「ほかに N 件」）。`AnalyzeCommand` の順番を、設定 → 定義ファイル → モジュールの確かめが通ってから実行のディレクトリを作るようにする。基盤コード定義を読んで `AllocationInput.platformRules` に渡す（当てはめは u5）
  - u1〜u3 で入力の値を入れている診断（ENTRYPOINT_NOT_FOUND など）を `DisplayText.quote` に通す
  - テスト：制御文字と長い値を含む定義・pom.xml の表示、設定の誤りがあれば定義ファイルを読まないこと
- [ ] **Step 10：ArchUnit の規則を足す**（NFR10.1・NFR10.3・NFR10.5・NFR5.1、`security-design.md` 1・2・4）
  - `definition`・`cli`・`scan` から `Files.readAllBytes`・`Files.readString`・`Files.newBufferedReader` を呼ばない（入口は `InputText`。`scan` のソースの列挙と `linecount` は対象外）
  - default typing（`activateDefaultTyping`・`enableDefaultTyping`）と `@JsonTypeInfo` を使わない
  - 全体で `ProcessBuilder`・`Runtime.exec`・`javax.script` を使わない
- [ ] **Step 11：end-to-end のテスト**（FR1.1〜FR1.7、NFR10.8）
  - `maven-multi` と `gradle-multi` に対して analyze を動かし、全モジュールのファイルが入り、`--exclude-module` のファイルが入らない。`plain` で要約に SINGLE_MODULE が出る。`test-and-generated` で `--include-tests` の有無
  - featureId の欠落で終了コード 1、標準エラーにファイル・行・項目・直し方、出力ディレクトリができない
  - 1つの機能に2つの起点・1つの起点に2つの機能、存在しないクラスの起点で警告して続ける（FR1.2）。設定ファイルと引数の優先が `intermediate/run.json` の `sourceOfEachValue` に出る（FR1.4）
- [ ] **Step 12：全体の確認**（NFR7.2・NFR7.3）
  - u1・u2 のテストの期待値がこの Unit の変更（モジュールの名前・テストコードの場所・誤りの表示）で変わるなら、規則にもとづいて直し、理由をテストのコメントに書く
  - `./gradlew check` を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる

## Assumptions

- Step 2 で、配布物に含める依存 `jackson-dataformat-csv`（Apache-2.0）を1つ足します。NFR Requirements の Q1 でご本人が選んだものです。採用の前に jar の中のライセンスの表記を確かめ、許可した一覧に記録します。
- Step 8 で足す `--format`・`--allocation`・`--lang` などの値は、EffectiveSettings と AllocationInput まで渡し、記録します。まだ仕上がっていない部品（按分の方式 CALL_COUNT・出力の形式・言語。u5）は、u1 の最小版が扱える範囲で使い、u5 で仕上げます。
