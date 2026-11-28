# Code Generation Plan — u1-walking-skeleton（最初の細い一本）

## Summary

- Builds: Gradle の土台・3 OS の CI・共通の値の型と12部品の最小版を Spring Boot（Web なし）の CLI `fsa analyze` としてつなぎ、フィクスチャで ①→②→③→md と総量の整合 OK を通す
- Touches: `settings.gradle.kts`・`build.gradle.kts`・`gradle/`・`.editorconfig`・`.gitattributes`・`.github/workflows/ci.yml`・`src/main/java/cherry/fsa/**`・`src/test/java/cherry/fsa/**`・`src/test/resources/fixtures/**`・`src/main/resources/application.yml`（Unit の確認での依頼で Step 22〜25 を追加）、契約の文書 `inception/contract-design/contract-summary.md`（C2 の1行）
- Tests: 単体のテスト 約90件（部品ごとに5〜8件、按分と総量の整合は先に書く）、ArchUnit の境界のテスト 約6件、end-to-end のテスト 約15件
- Adds: 3 の型（ReportModel・ClasspathSpec・ExitCodeHolder）; see Assumptions

上流の成果物：`construction/u1-walking-skeleton/functional-design/`（`functional-spec.md`・`rules.md`・`entities.md`）、`nfr-requirements/`（`tech-stack-decisions.md` ほか）、`nfr-design/`（`security-design.md`・`reliability-design.md`・`observability-design.md`・`scalability-design.md`・`performance-design.md`）、`infrastructure-design/`（`cicd-pipeline.md`・`infrastructure-specification.md`）、`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。ユーザーストーリーはないため、各ステップは要件（FR・NFR）・業務規則（BR）・詳しい非機能要件（NFRx.y）に対応づけます。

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

- 按分の規則（BR8.1〜BR8.4・BR8.6・BR8.7）と総量の整合（BR8.5）だけは、テストを先に書き、失敗を確かめてから実装します（Step 7 → Step 8）。Step 7 のコミットでは CI が失敗することを認めます（`infrastructure-design-questions.md` Q1。メッセージに「テストを先に追加（失敗する）」と書き、次の Step 8 で CI が通る状態に戻す。失敗を認めるコミットは連続して1つまで）。
- それ以外の部品は、実装を書いた後にその部品のテストを書いて実行し、通ってから次の部品へ進みます。
- 行カバレッジ 80% の確認は `./gradlew check` に入れ、下げません。

## 進め方

- 各ステップが終わるたびに、日本語のメッセージで `main` にコミットします（ご本人の指示：Code Generation ではステップの単位でできるだけコミットする）。
- 各ステップの最後に、そのステップのテストを `unit-test-instructions.md` のコマンドで実行し、通ってから次へ進みます（Step 7 を除く）。

## Steps

### 土台

- [x] **Step 1：Gradle の土台と起動の骨組み**（NFR7.3・NFR5.2・NFR8.3、team.md の Code Style）
  - `gradle wrapper --gradle-version 9.9.0` で Wrapper を作る。`settings.gradle.kts`（`rootProject.name = "feature-scale-analyzer"`）、`build.gradle.kts`（Kotlin DSL、`group = "cherry.fsa"`、`version = "0.1.0-SNAPSHOT"`、toolchain 25）、`gradle/libs.versions.toml`（Version Catalog）
  - 実行時の依存：Spring Boot 4 系のスターター（Web なし。`spring-boot-starter` だけ）・picocli・picocli の Spring Boot 連携・JavaParser・Jackson（databind・YAML）。版は Maven Central で Java 25 で動く最新の安定版を選び、Spring Boot の依存の管理に乗るものはその版に従う（Jackson の各モジュールを含む。`security-design.md` 2）
  - ビルドの道具：Spotless（palantir-java-format・Apache License 2.0 のヘッダーを `gradle/license-header.txt` から付ける）、Error Prone（違反で失敗）、Spring Boot の Gradle プラグイン
  - `.editorconfig`（UTF-8・LF・末尾の改行）、`.gitattributes`（`* text=auto eol=lf`、`gradlew.bat` だけ CRLF、JAR はバイナリ）
  - `cherry.fsa.app.FsaApplication`（`main`。Web の種類を「なし」に固定、起動のロゴなし、引数を設定値として読ませない。NFR7.4・NFR7.5）と、`src/main/resources/application.properties`（ログの既定の水準を「出さない」）
  - 確かめ：`./gradlew build -x test` が通る
- [x] **Step 2：テストの道具を用意する**（NFR7.2、Testing Contract の runner_step）
  - JUnit 5・AssertJ・ArchUnit・Spring Boot のテストの部品をテスト時だけの依存に入れる。JaCoCo の報告と、行カバレッジ 80% 未満で失敗する確認を `check` に入れる
  - 動作確認のテスト `cherry.fsa.ToolchainSmokeTest`（JUnit が動く、ArchUnit が Java 25 のクラスファイルを読める。`cicd-pipeline.md` 8）
  - `unit-test-instructions.md` のコマンドがここから動くことを確かめる
- [x] **Step 3：JavaParser が Java 25 の構文を読めることを確かめる**（B1 の前提、raid-log.md R-01、`tech-stack-decisions.md` の未確認の点）
  - テスト `cherry.fsa.structure.JavaParserJava25ProbeTest`：record・`var`・switch のパターン（型のパターンとガード）を含むソースを、言語の水準を Java 25 にして構文解析し、エラーがないこと
  - 読めなければ、ここで止めてご本人に相談する（代替の検討。external-dependency-map.md）
- [x] **Step 4：許可した依存の一覧と依存のロック**（NFR5.2、`security-design.md` 1・5、`cicd-pipeline.md` 4）
  - `runtimeClasspath` に依存のロックを使い、ロックのファイルをリポジトリに入れる
  - `gradle/runtime-dependency-allowlist.csv`（列：`module,version,license,chosenLicense,networkCapable,conditions,checkedAt`）に、Step 1 で入った実行時の依存をすべて、推移的な依存を含めて書く。JavaParser は `Apache-2.0` の側、Logback は `EPL-1.0` の側を選び、Logback の `conditions` に「変更しない・NOTICE に書く」と書く。各ライブラリのライセンスとネットワークを使う機能の有無を確かめて書く（project.md の Mandated）
  - 突き合わせのタスク `checkRuntimeDependencyAllowlist` を `buildSrc` ではなく `build.gradle.kts` に書き、`check` に入れる（一覧にない・版の違う・`chosenLicense` が空の依存で失敗）
- [x] **Step 5：契約 C2 の StructureAnalyzer の入力を、定義での指定（MethodSelector）に直す**（Functional Design のレビューの指摘：エントリポイントの展開の順番の循環）
  - `inception/contract-design/contract-summary.md` の C2 の `analyze(..., Set<MethodSignature> entrypoints)` を `analyze(..., Set<MethodSelector> entrypoints)` に直し、理由（引数を省いた指定は、メソッドの一覧ができるまで展開できない）を1行添える。u2 以降の部品はまだ作られていないため、使う側の作り直しはない
  - これで、StructureAnalyzer がメソッドを記録するときに指定と照らして ENTRY_POINT を付け（BR4.5）、Cli が照らした結果から見つからない起点を警告する（BR5.4）。照らし合わせは `MethodSelector.matches(MethodSignature)`（Step 6）の1か所で行う

### 共通の値の型（CoreModel）

- [x] **Step 6：`cherry.fsa.core` の値の型**（C1、`entities.md` の value_types・errors、BR1.1・BR1.2・BR1.3、FR1.7、FR4.6）
  - record：`MethodSignature`（`text()`・辞書順）、`MethodSelector`（`matches`）、`LineCounts`、`SixBucketCounts`、`Fraction`（既約・分母正・任意の桁の整数・足し算・掛け算・割り算・比較・`"10/3"` の文字列）、`FractionalCounts`、`AllocationTarget`、`Diagnostic`、`AllocationInput`（と、その中の `FileInput`・`MethodInput`・`ReachInput`・`FeatureInput`）
  - enum：`Bucket`・`ImplicitRole`・`ReachKind`・`AllocationMode`・`ShareKind`・`LineClass`・`ParseStatus`・`DiagnosticKind`・`Severity`
  - 例外：`FsaInputException`（file・line・item・reason・fix）、`FsaSchemaMismatchException`、`FsaInternalException`
  - テスト（実装の後）：`MethodSignatureTest`（正規形・コンストラクタ・可変長・辞書順）、`MethodSelectorTest`（省略は全オーバーロード、空の並びは引数なしだけ。FR1.7 の AC）、`FractionTest`（既約・符号・10/3 の3つの和が 10・分母 0 で FsaInternalException）、`LineCountsTest`

### 按分と総量の整合（テストを先に書く）

- [x] **Step 7：按分の部品のテストを先に書き、失敗を確かめる**（BR8.1〜BR8.7、FR4.2・FR4.4・FR4.5・FR4.6・FR4.7、NFR7.1）
  - `cherry.fsa.allocation` に、インターフェース `AllocationEngine`（`allocate(AllocationInput) -> AllocationResult`）と結果の型 `AllocationResult`・`AllocationShare`・`FeatureTotals`・`Reconciliation` を作り、実装 `DefaultAllocationEngine` は「まだ実装していない」例外を投げるだけにする
  - `DefaultAllocationEngineTest`（手で作った AllocationInput だけで動かす。NFR8.4）：10 行を3機能で分けて各 10/3・合計 10（FR4.2・FR4.6 の AC）、1機能だけなら DIRECT・2機能以上なら ALLOCATED、未到達のメソッドは UNREACHED、メソッド外 8 行を 30:10 で F1 に 6・F2 に 2（FR4.4 の AC）、メソッドのないファイルは UNREACHED（FR4.4 の AC）、未帰属は UNATTRIBUTED、解析不可のファイルは全行 UNPARSED、PLATFORM は 0、code・comment・blank の3つで整合が OK、行き先の合計が総量と違えば NG と差（細工した入力で）、内訳の和が機能の規模と一致、到達が0の機能も0で含まれる、並び順が入力の順に左右されない
  - `./gradlew test --tests 'cherry.fsa.allocation.*'` が失敗することを確かめ、その出力を `code-summary.md` に記録する。コミットのメッセージは「按分と総量の整合: テストを先に追加（失敗する）」
- [x] **Step 8：按分の部品を実装する**（BR8.1〜BR8.7）
  - `DefaultAllocationEngine` を `functional-spec.md` の WF5 の手順どおりに実装する（分数で正確に計算し、丸めない）
  - Step 7 のテストがすべて通ることを確かめる

### ①規模計測

- [x] **Step 9：行の分類（LineClassifier）**（BR3.1・BR3.2、FR2.1・FR2.2、`functional-spec.md` ST1）
  - `cherry.fsa.linecount`：インターフェース `LineClassifier`（`classify(SourceFile, byte[]) -> FileLineProfile`）と状態機械の実装。改行は LF と CRLF の両方で行を区切る（境界の仕上げは u2）
  - テスト `StateMachineLineClassifierTest`：文字列の中の `//` は CODE、行末コメント付きは CODE、閉じていないブロックコメントの続きは COMMENT、空白だけは BLANK、エスケープした `\"`、最終行に改行がない／あるファイルの合計＝物理行数、空のファイルは 0 行
- [x] **Step 10：対象ファイルの列挙（ProjectScanner）**（BR2.1・BR2.2、NFR5.6、NFR4 の一部）
  - `cherry.fsa.scan`：`ProjectScanner`（`scan(ScanRequest) -> ScanResult`）。ルートを1モジュールとし、`.java` を列挙、`build`・`target`・`src/test` を外す、相対パスを `/` 区切りで辞書順。記号リンクは実際のパスが対象ルートの外なら辿らず、INFO の診断を残す。循環は実際のパスを覚えて止める
  - テスト `DefaultProjectScannerTest`：除外、`/` 区切りと順番、ルートがない・ディレクトリでないときの FsaInputException、外を指す記号リンクを辿らない、循環する記号リンクで終わる（記号リンクを作れない環境では理由を残して飛ばす）
- [x] **Step 11：エントリポイント定義の読み込み（DefinitionLoader）**（BR5.1〜BR5.3、FR1.2、E2、NFR5.5）
  - `cherry.fsa.definition`：`DefinitionLoader.loadEntrypoints(Path) -> List<FeatureDefinition>`。Jackson の YAML で決まった record にだけ読み込む（多態の型の指定を使わない）、タグ（`!!`）を含む入力・10 MB を超える定義ファイルは入力の誤り（10 MB の上限は定義ファイルだけ。`.java` には設けない）、`featureId` の形と一意、`entrypoints` が1件以上、`method` を MethodSelector に読む
  - テスト `YamlDefinitionLoaderTest`：正しい定義、`featureId` の欠落（項目名・理由・直し方つき）、`featureId` の重複、形の誤り、`entrypoints` が空、タグを含む YAML、1つの起点に2機能・1機能に2起点、引数を省いた指定
- [x] **Step 12：メソッドの範囲と6区分（StructureAnalyzer）**（BR4.1〜BR4.6、FR2.3〜FR2.6）
  - `cherry.fsa.structure`：`StructureAnalyzer.analyze(List<SourceFile>, Map<String, FileLineProfile>, Set<MethodSelector>) -> StructureResult`。JavaParser（Java 25）で通常のメソッドとコンストラクタの範囲を求め、BR4.2・BR4.3 で振り分け、BR4.4 を確かめ、BR4.5 で ENTRY_POINT / NORMAL を付け、構文解析の失敗は UNPARSED と PARSE_FAILED。`ParsedSources` は JavaParser の構文木を包む不透明な型にする
  - テスト `JavaParserStructureAnalyzerTest`：アノテーション2行・宣言1行・本体3行・閉じ括弧1行でメソッド内のコード7行（FR2.3 の AC）、メソッドの前の Javadoc と空行はそのメソッド（FR2.4 の AC）、フィールドの前のコメントはメソッド外、ファイル末尾のコメントは未帰属、ラムダの行は囲むメソッド、6区分＋未帰属＝ファイル合計、起点の指定に当てはまるメソッドは ENTRY_POINT、構文エラーのファイルは UNPARSED で全行メソッド外
- [x] **Step 13：呼び出し箇所の記録（CallGraphBuilder）**（BR6.1・BR6.2、FR3.2・FR3.6）
  - `cherry.fsa.callgraph`：`CallGraphBuilder.build(StructureResult, ClasspathSpec) -> CallGraph`。this・自分の型の静的呼び出し・宣言された型を持つフィールド・引数・ローカル変数（`var` を含む）の受け手から、同じモジュールのソースの中のメソッド・コンストラクタを、名前と引数の数と型で1つに決める。決まらなければ理由（NOT_IN_SOURCE・NOT_SUPPORTED_YET・AMBIGUOUS）つきで UnresolvedCall と CALL_UNRESOLVED の診断
  - テスト `SourceOnlyCallGraphBuilderTest`：フィールドの受け手への呼び出し、`this` の呼び出し、同じ式の2か所の呼び出しで2件（FR3.2 の AC）、外部ライブラリの呼び出しは NOT_IN_SOURCE、ラムダの中は NOT_SUPPORTED_YET、オーバーロードの候補が複数なら AMBIGUOUS、callSiteId の形
- [x] **Step 14：到達（ReachabilityAnalyzer）**（BR7.1〜BR7.4、FR3.1・FR3.7・FR3.9）
  - `cherry.fsa.reach`：`ReachabilityAnalyzer.analyze(CallGraph, StructureResult, List<FeatureDefinition>) -> ReachResult`。幅優先で辿り、ENTRY_POINT / DIRECT、呼び出し回数、未到達
  - テスト `BreadthFirstReachabilityAnalyzerTest`：直接・推移的な到達、互いに呼び合う2つのメソッドで終わる（FR3.1 の AC）、起点が呼ばれてもいても ENTRY_POINT（FR3.9 の AC）、呼び出し回数 2（FR3.2 の AC）、どこからも呼ばれないメソッドは未到達（FR3.7 の AC）、1つの起点に2機能

### ③出力と表示

- [x] **Step 15：実行と実行ディレクトリ（RunStore）**（BR9.1、FR5.1、NFR5.7、NFR7.9）
  - `cherry.fsa.run`：`RunStore.createRun(EffectiveSettings) -> Run`。時刻（`Clock`）と乱数（`RandomGenerator`）を外から受け取り、runId を作る。出力先を正規化し、既存の実行ディレクトリは上書きしない（乱数を3回まで作り直す）。中間データの書き出しは u5
  - テスト `FileSystemRunStoreTest`：runId の形、固定の時刻と乱数で同じ runId、既存のディレクトリと重なれば作り直す、出力先の `..` を正規化して下にだけ作る、作れないときの FsaInputException
- [x] **Step 16：文言（Messages）と md の出力（ReportWriter）**（BR9.2〜BR9.4、FR5.5 の2節、FR4.6 の丸めの注記）
  - `cherry.fsa.messages`：`Messages.text(MessageKey, Language, Object...)`、u1 は日本語だけ。`cherry.fsa.report`：`ReportWriter.write(ReportModel, Set<Format>, Language, Path) -> List<Path>`、u1 は md の「総量の整合」「機能別の規模」の2節。小数第2位で四捨五入し、丸めで表示上の合計が総量とずれたら差を注記する（注記の計算は ReportWriter が受け持つ）
  - テスト `JapaneseMessagesTest`（すべての鍵に文言がある）、`MarkdownReportWriterTest`：2節の見出し、OK / NG の文字、10 行を3機能で 3.33 が3つと表示上の差 0.01 の注記（FR4.6 の AC）、featureId の辞書順、内訳の列、4つの枠
- [x] **Step 17：コマンド（Cli）と起動のつなぎ**（BR10.1〜BR10.4、BR11.1・BR11.2、FR5.6、FR7.2、NFR5.4・NFR5.8〜NFR5.11、NFR7.4〜NFR7.6）
  - `cherry.fsa.cli`：picocli のコマンド `fsa` とサブコマンド `analyze`（`--project-root`・`--entrypoints`・`--output-dir`・`--verbose`、`--help`・`--version`）。`functional-spec.md` の WF1〜WF4 の順に部品を呼び、進み具合3行と要約を標準出力に、エラーを標準エラーに出す。FsaInputException は 1、整合 NG は出力の後に 2、それ以外の例外は 3。`--verbose` のときだけ Spring Boot のログの仕組みで `cherry.fsa` を DEBUG、ほかを WARN にし、出力先は標準エラーだけ
  - `cherry.fsa.app`：部品の実装を Spring に登録する設定のクラス、`ApplicationRunner`（引数を picocli に渡すだけ。例外を外へ出さない）、`ExitCodeHolder` と `ExitCodeGenerator`、`main` で起動の失敗を 3 にする
  - テスト `AnalyzeCommandTest`（部品を偽物に差し替える。NFR8.4）：正常で 0、入力の誤りで 1 と標準エラーの説明、NG で 2（出力の後）、部品の例外で 3、知らないオプションで 1、進み具合3行と要約の形、`--verbose` で標準出力が変わらない
- [x] **Step 18：部品の境界とネットワークの禁止の ArchUnit のテスト**（NFR5.1・NFR8.1〜NFR8.3、`scalability-design.md` 3）
  - テスト `ArchitectureRulesTest`：部品の外に見せるのは決めたインターフェースと型だけ、`cli`・`app` 以外は `org.springframework` を参照しない、`components.md` の依存の向き以外の参照がない、循環がない、ネットワークの API（`java.net` のソケット・URL 接続・HTTP、`java.net.http`、RMI、JNDI）を参照しない

### end-to-end

- [x] **Step 19：フィクスチャと end-to-end のテスト**（`functional-spec.md` 6、B1 の完了の条件、NFR5.3〜NFR5.8・NFR5.10・NFR5.11・NFR7.5〜NFR7.10）
  - フィクスチャ `src/test/resources/fixtures/walking-skeleton/`：`OrderController`・`OrderService`・`OrderLine`（record）と `entrypoints.yaml`（`ORDER_PLACE` は引数あり、`ORDER_CANCEL` は引数を省いた指定）。`var` と switch のパターン、外部ライブラリの呼び出し1つ、ファイル末尾のコメントを含める
  - テスト `AnalyzeEndToEndTest`（ツールを起動して実行する。1件ごとに 30 秒のタイムアウト）：整合 OK で終了コード 0、`validate` が2機能に半分ずつ、`register` が `ORDER_PLACE` に DIRECT、`legacyExport`・コンストラクタ・`OrderLine` が UNREACHED、末尾のコメントが UNATTRIBUTED、PLATFORM と UNPARSED が 0、未解決が1件以上で要約に件数、標準出力が進み具合3行＋要約だけ、report.md の2節、実行ディレクトリの外にファイルが増えない、待ち受けのポートがない、同じ入力で2回実行して実行IDの行以外が一致、`--verbose` で標準出力が同じで標準エラーに詳しいログ、必須の引数の欠落で 1 と出力先に何もできない、タグを含む YAML で 1
- [x] **Step 20：GitHub Actions の CI**（NFR7.3・NFR7.11、`cicd-pipeline.md`）
  - `.github/workflows/ci.yml`：`push`（main）・`pull_request`（main）・`workflow_dispatch`。行列は `ubuntu-24.04`・`macos-15`・`windows-2025`（版を固定する。インフラのレビューの指摘）で、1つの OS で失敗してもほかは最後まで動かす。ジョブの上限は 20 分。権限は読み取りだけ。Actions はコミットの識別子で固定。Java 25（Temurin）、Gradle の準備とキャッシュ、bash で `./gradlew check`、テストの結果と JaCoCo の報告を成否にかかわらず14日保存
- [x] **Step 21：全体の確認**（NFR7.2・NFR7.3）
  - `./gradlew check` を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる。push した後、3 OS の CI が通ることを確かめる

### Unit の確認での変更の依頼への対応

ご本人の依頼（Unit 1 の確認で Request Changes）：「フィクスチャにヘッダー, FsaApplicationをtry-with-resourcesへ。application.ymlへ。」。あわせて「.ideaもコミットね」（`.idea/misc.xml` はコミット済み f429b61。以後も `.idea/` の変更はコミットする）。

- [x] **Step 22：フィクスチャの `.java` にライセンスヘッダーを付ける**（team.md の Code Style「すべてのソースファイルの先頭に Apache License 2.0 のヘッダー」、project.md の Code Style「著作者は agwlvssainokuni」）
  - `src/test/resources/fixtures/walking-skeleton/src/main/java/**/*.java` の3ファイル（`OrderController`・`OrderService`・`OrderLine`）の先頭に、`gradle/license-header.txt` と同じヘッダーを付ける
  - Spotless に、フィクスチャだけを対象にした2つ目の Java の設定（`licenseHeaderFile` だけ。palantir-java-format の整形は当てない）を足し、ヘッダーの抜けを `spotlessCheck` で検出する。フィクスチャのコードの形と行の構成は変えない
  - ヘッダーで増えた行（ブロックコメントの行）に合わせて、フィクスチャの行数を期待する end-to-end のテスト（`AnalyzeEndToEndTest`）と、フィクスチャを読むほかのテストの期待値を直す。ヘッダーはメソッド外の最初のコードの前のコメントなので、BR4.3 でメソッド外のコメントに数えられ、按分では UNREACHED などファイルのメソッド外の行き先に入る。総量の整合が OK のままであることを確かめる
  - 確かめ：`./gradlew test --tests 'cherry.fsa.*'` と `./gradlew spotlessCheck` が通る
- [ ] **Step 23：`FsaApplication` の起動を try-with-resources にする**（NFR7.6、`reliability-design.md` 1）
  - `run` の中の `ConfigurableApplicationContext` を try-with-resources で受け取り、`SpringApplication.exit(context)` の終了コードを返す。起動そのものの失敗を終了コード 3 にする扱いは変えない
  - 確かめ：`./gradlew test --tests 'cherry.fsa.app.*'` と `./gradlew test --tests 'cherry.fsa.cli.*'` が通る（終了コード 0 / 1 / 2 / 3 のテストを含む）
- [ ] **Step 24：設定を `application.properties` から `application.yml` に移す**（NFR5.2・NFR7.5）
  - `src/main/resources/application.yml` に同じ設定（Web の種類なし、起動のロゴなし、起動時のログなし、ログの既定の水準 OFF）を YAML で書き、`application.properties` を消す。値と意味は変えない
  - 確かめ：end-to-end のテスト（標準出力が進み具合3行＋要約だけ、Web サーバーがない）が通る
- [ ] **Step 25：全体の確認（変更の後）**（NFR7.2）
  - `./gradlew check` を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる。各ステップは日本語のメッセージで `main` にコミットし、push はご本人の了解を得てから行う

## Assumptions

- Step 16 が `ReportModel`（report.md を書くための入力：AllocationResult、実行の情報、診断の件数）を加えます。契約 C5 の `ReportWriter.write(ReportModel, ...)` に名前だけがあり、中身が決まっていないため（Functional Design のレビューの指摘）。
- Step 13 が `ClasspathSpec`（依存 JAR の場所の並び。u1 では常に空）を加えます。契約 C3 の `CallGraphBuilder.build(StructureResult, ClasspathSpec)` に名前だけがあるためで、中身は u3 が決めます。
- Step 17 が `ExitCodeHolder`（コマンドが決めた終了コードを Spring Boot の終了の仕組みへ渡すための入れ物）を加えます。`reliability-design.md` 1 の終了コードの流れに要るため。
- Step 5 で、承認済みの契約の文書（`contract-summary.md` の C2 の1行）を直します。直さずにコードだけを契約と違う形にすると、契約の決まり（形と食い違う変更は文書を先に直す）に反するためです。
