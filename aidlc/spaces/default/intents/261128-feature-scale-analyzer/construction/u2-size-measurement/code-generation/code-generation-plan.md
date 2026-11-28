# Code Generation Plan — u2-size-measurement（規模計測①の完成）

## Summary

- Builds: LineClassifier と StructureAnalyzer を要件どおりに仕上げ（テキストブロック・文字リテラル・CR・BOM・不正な文字コード、全種類のメソッドの範囲と重なり、帰属、INJECT_CONSTRUCTOR・GETTER_SETTER、型の情報、シグネチャの一意化）、cloc との比較のテストと CI を足す
- Touches: `src/main/java/cherry/fsa/linecount/**`・`structure/**`・`core/DiagnosticKind.java`・`cli/AnalyzeCommand.java`、`src/test/java/cherry/fsa/**`、`src/test/resources/fixtures/measurement/**`・`src/test/resources/cloc/**`、`.github/workflows/ci.yml`
- Tests: 単体のテスト 約55件（行の分類・範囲・帰属・役割・型・一意化・壊れた入力）、cloc との比較 2件、ArchUnit 1件の追加
- Adds: 1 の要素（入れ子の深さの上限 MAX_NESTING_DEPTH）; see Assumptions

上流の成果物：`construction/u2-size-measurement/functional-design/`（`functional-spec.md`・`rules.md`・`entities.md`）、`nfr-requirements/`（`security-requirements.md`・`tech-stack-decisions.md`）、`nfr-design/security-design.md`・`logical-components.md`、`infrastructure-design/cicd-pipeline.md`、`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。ユーザーストーリーはないため、各ステップは要件（FR・NFR）と業務規則（BR）に対応づけます。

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
- フィクスチャの `.java` にはライセンスヘッダーを付け、整形はしません（team.md の Code Style）。フィクスチャは `package` の行を持つ形にします（Spotless の `fixtureJava` の区切りのため）。

## Steps

- [x] **Step 1：テストのための道具とフィクスチャの置き場所**（BR7.3、NFR4.1）
  - `src/test/java/cherry/fsa/testing/ByteFixtures`：LF の本文から CRLF・CR・混在・BOM 付き・Shift_JIS のコメントを含む版・入れ子が深い式のバイト列を作り、JUnit の一時ディレクトリに書き出す小さな道具（テストだけで使う）
  - `src/test/resources/fixtures/measurement/`：LF・UTF-8 の境界の場合のフィクスチャ（`functional-spec.md` 6章の表のうち、改行・BOM・文字コード以外のもの）。それぞれ `package` の行とライセンスヘッダーを持つ
  - 確かめ：`./gradlew spotlessCheck` が通る
- [x] **Step 2：行の分類の仕上げ（LineClassifier）**（BR1.1〜BR1.6、FR2.1・FR2.2、NFR4・NFR9）
  - `StateMachineLineClassifier` を5つの状態（通常・ブロックコメント・文字列・文字リテラル・テキストブロック）に広げる。テキストブロックの中の空白だけの行は BLANK。LF・CRLF・CR で行を区切り、先頭の BOM を除く。UTF-8 の不正なバイトは置き換え、ENCODING_INVALID をファイルに1件
  - `FileLineProfile` に `hasBom`・`lineTerminators`・`decodedText` を足す（entities.md）。StructureAnalyzer はこの `decodedText` を構文解析に使う（読み直さない）
  - テスト `StateMachineLineClassifierTest` に追加：テキストブロック（空行は BLANK、中の `//`・`"` はコード）、文字リテラル（`'"'`・`'\''`・`'/'`）、文字列の中の `/*`、閉じていない文字列、CRLF・CR・混在・BOM 付きが LF と同じ結果、Shift_JIS のコメントで行数が同じで診断1件、合計＝物理行数（最終行に改行なし・空のファイル）
- [x] **Step 3：読めないファイルの扱い（Cli と StructureAnalyzer）**（BR5.2、NFR9.4）
  - `AnalyzeCommand` がファイルを読む入出力の例外をファイルごとに捕まえ、行のない FileLineProfile（totals 0、理由つき）を渡す。StructureAnalyzer はそのファイルを totals 0 の UNPARSED にし、PARSE_FAILED の診断を残す（理由を `parseFailureReason` に写す）
  - テスト：読めないファイルを含む実行で終了コード 0、そのファイルが UNPARSED（権限を外せない環境では理由を残して飛ばす）
- [x] **Step 4：構文解析の専用スレッドと入れ子の深さの上限**（NFR9.3・NFR9.5、`security-design.md` 1、NFR Design のレビューの指摘）
  - StructureAnalyzer の、1つのファイルの構文解析と構文木の走査（範囲・帰属・役割・型の情報の取り出し）を、まとめてスタック 64 MB の専用スレッド1本の上で行う。CallGraphBuilder（u3）も同じスレッドの上で走査できるよう、そのスレッドで仕事を動かす小さな部品を `cherry.fsa.structure` の中に置き、`ParsedSources` から使えるようにする
  - 構文解析の前に、本文の括弧（`(` `{` `[`）の入れ子の深さを数え、上限 `MAX_NESTING_DEPTH = 1000`（Assumptions）を超えるファイルは構文解析せず UNPARSED（理由「入れ子が深すぎる」）にする。上限の内でも `StackOverflowError` が起きればそのファイルを UNPARSED にする。`OutOfMemoryError` などそのほかの Error と不変条件の破れは捕まえず、終了コード 3
  - テスト：入れ子 2,000 段のファイルが UNPARSED で理由つき、ほかのファイルは変わらない。入れ子 500 段は通常どおり解析される
- [x] **Step 5：メソッドの範囲・重なり・6区分（StructureAnalyzer）**（BR2.1〜BR2.5、FR2.3）
  - 全種類のメソッド（コンストラクタ・コンパクトコンストラクタ・本体なし・default / static / private・アノテーション型の要素・メンバークラス・enum 定数の本体）を集める。メソッドの中のラムダ・無名・ローカルクラスは囲むメソッド、フィールドの初期化と初期化ブロックの中はメソッド外。startLine・endLine は構文上の範囲、行の持ち主は最も前に始まるメソッド、inMethod は持ち主の行だけ（BR2.3）
  - `MethodUnit` に `kind`・`hasBody`・`isStatic` を足す（entities.md）
  - テスト `JavaParserStructureAnalyzerTest` に追加：FR2.3 の受け入れ基準（アノテーション2行＋宣言1行＋本体3行＋閉じ括弧1行＝7行、各種のメソッドと record・enum の並び）、1行に2つのメソッド（後のメソッドの inMethod が 0、startLine ≦ endLine）、メソッドの中のラムダ・無名・ローカルクラス、フィールドの初期化の中の無名クラス、メンバークラスのメソッド、6区分＋未帰属＝合計
- [x] **Step 6：コメント・空行の帰属（StructureAnalyzer）**（BR3.1〜BR3.3、FR2.4）
  - BR3.1 の「範囲の最初の行」を、持ち主の行の最初の行とする（持ち主の行がないメソッドには帰属しない）。BR3.3 の「範囲の中の行」も持ち主の行に限る（FD のレビューの指摘で文言をそろえる）
  - テスト：FR2.4 の受け入れ基準3つ（メソッド B の前の空行と Javadoc、ファイル末尾の未帰属、フィールドの前のコメント）、ライセンスヘッダーのコメントはメソッド外
- [x] **Step 7：シグネチャ・型の名前の解決・型の情報・一意化**（BR6.1〜BR6.5、FR1.7）
  - 2段の処理（WF2）：全ファイルの型の一覧を作ってから、ファイルごとに計測する。型の名前を BR6.2 の順で解決（限定名・完全修飾名・基本型・型変数の消去を含む）。enum 定数の本体は `enum の FQCN $ 定数名` の TypeUnit。コンパクトコンストラクタの引数は record の成分の型
  - `TypeUnit` に `kind`・`annotations`・`supertypes`・`isInterface`・`isSpringComponent`・`enclosingType` を足す（entities.md）
  - シグネチャと FQCN が重なれば、後のものの declaringType に `@<relativePath>:<startLine>` を付けて区別し、DUPLICATE_SIGNATURE の診断を残す。`core/DiagnosticKind` に DUPLICATE_SIGNATURE を足す（C7 への互換のある追加）
  - テスト：総称型・可変長・入れ子・限定名（`Map.Entry` → `java.util.Map$Entry`）・完全修飾名・基本型の引数、enum 定数の本体、同じ FQCN の2ファイル（区別と診断）、型の情報（アノテーション・親の型・種類・外側の型）
- [x] **Step 8：implicitRole の仕上げ（StructureAnalyzer）**（BR4.1〜BR4.4・BR6.3、FR2.5）
  - Spring の標準の印（Component・Service・Repository・Controller・RestController・ControllerAdvice・RestControllerAdvice・Configuration・SpringBootApplication）と、ソースの中で印が付いたアノテーション型（推移的に）で isSpringComponent を決める。INJECT_CONSTRUCTOR・GETTER_SETTER（厳密）を判定する
  - テスト：FR2.5 の受け入れ基準（単純な getter・ログを含む getter・@Service の引数つきコンストラクタ・起点に指定した getter → GETTER_SETTER・NORMAL・INJECT_CONSTRUCTOR・ENTRY_POINT）、@Autowired のコンストラクタ、独自の印のクラス、流れるような setter と is* で boolean 以外は NORMAL、static の getter は NORMAL
- [x] **Step 9：既定の文字コードを使わない ArchUnit の規則**（NFR4.2・NFR4.3）
  - `ArchitectureRulesTest` に、`cherry.fsa.linecount` と `cherry.fsa.structure` が、文字コードを指定しない `String(byte[])`・`String.getBytes()`・`FileReader`・`FileWriter`・`Files.readString(Path)` の引数1つの版・`InputStreamReader(InputStream)` を使わない規則を足す
- [ ] **Step 10：cloc との比較のテスト**（BR7.1・BR7.2、NFR2.1〜NFR2.3）
  - 手元の cloc 2.12 で、Step 1 のファイルのフィクスチャと、`ByteFixtures` が作るバイト列のファイルを数え、`src/test/resources/cloc/expected.csv`（1行目に cloc の版、列：`path,code,comment,blank`）を作る。cloc と意図して違う場合を `src/test/resources/cloc/known-differences.csv`（列：`path,bucket,reason`）に書く
  - テスト `ClocComparisonTest`：保存した結果との比較（一覧にない違いで失敗、一覧の行に理由がない・ファイルがない・実際には違いがない行で失敗）。cloc がパスにあれば実物とも比べ、版が違えば記録に出す。環境変数 `FSA_REQUIRE_CLOC=true` のときは、cloc が見つからない・実行できなければ失敗にする（インフラのレビューの指摘）。`FSA_CLOC_LIVE=false` のときは実物との比較を飛ばす
- [ ] **Step 11：CI に版を固定した cloc を入れる**（NFR2.2、`cicd-pipeline.md` 1）
  - `.github/workflows/ci.yml`：`ubuntu-24.04` のときだけ、cloc の公式のリリースから `cloc-2.12.pl` を取得し、SHA-256 を照らしてから、作業用のディレクトリに `cloc` として置いて PATH に足し、`perl --version` と `cloc --version` で動くことを確かめる手順を足す。そのジョブでは `FSA_REQUIRE_CLOC=true` にする。macOS と Windows のジョブでは `FSA_CLOC_LIVE=false` にする（あらかじめ入っている別の版の cloc で結果が割れるのを防ぐ）
  - 版と SHA-256 は `ci.yml` に書き、`expected.csv` の版と同じにする。版を上げるときは、手元で `expected.csv` を作り直し、両方を同じコミットで直す
- [ ] **Step 12：end-to-end の期待値の見直しと全体の確認**（NFR7.2・NFR7.3）
  - u1 の end-to-end のテスト（`AnalyzeEndToEndTest`）とほかのテストが、この Unit の数え方の変更（帰属の規則・implicitRole の判定）で変わる値を、規則にもとづいて直す（値を変える場合は、その理由をテストのコメントに書く）
  - `./gradlew check` を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる

## Assumptions

- Step 4 が入れ子の深さの上限 `MAX_NESTING_DEPTH = 1000`（括弧の入れ子の段数）を加えます。NFR Design のレビューで「64 MB のスタックでは数千段の入れ子でも解析に成功しうるので、UNPARSED になることを保証できない」と指摘されたためです。上限を決めて先に数えることで、どの OS でも同じ結果（UNPARSED）になり、テストの期待値が決まります。実際の Spring Boot のソースで 1000 段を超えることはまずありません。
