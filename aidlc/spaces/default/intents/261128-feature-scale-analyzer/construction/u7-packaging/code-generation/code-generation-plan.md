# Code Generation Plan — u7-packaging（配布物の仕上げ）

## Summary

- Builds: 配布物の仕上げ（版 0.1.0、NOTICE と同梱するライブラリのライセンスの表記を許可した一覧から作る Gradle のタスクと buildSrc、実行可能 JAR の中身の確かめ、CI の JAR の起動の確かめ、タグからのリリースのワークフロー、日本語と英語の README）
- Touches: `build.gradle.kts`・`buildSrc/**`（新規）・`gradle/licenses/**`（新規）・`gradle/runtime-dependency-allowlist.csv`・`gradle.lockfile`・`NOTICE`（新規）・`.gitattributes`・`.github/workflows/ci.yml`・`.github/workflows/release.yml`（新規）・`README.md`・`README.en.md`（新規）・`src/test/java/cherry/fsa/packaging/**`、`src/main/java/cherry/fsa/run/**`（u5 の申し送りの直し）
- Tests: buildSrc の単体のテスト 約15件、JAR の中身のテスト 約6件、u5 の申し送りの直しのテスト 約3件
- Adds: 1 の依存の一覧の行（spring-boot-loader。JAR に元から入っている起動の部品を一覧に載せるもの）; see Assumptions

上流の成果物：`construction/u7-packaging/nfr-requirements/`（`security-requirements.md`・`tech-stack-decisions.md`・`nfr-requirements-questions.md`）、`nfr-design/security-design.md`、`infrastructure-design/`（`infrastructure-specification.md`・`monitoring-design.md`・`cicd-pipeline.md`）、`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。ユーザーストーリーはないため、各ステップは要件（NFR）に対応づけます。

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

- この Unit には按分の規則と総量の整合の変更がないため、すべて「実装を書いた後にそのテストを書いて実行し、通ってから次へ進む」で作ります。buildSrc のテストは buildSrc の中に、JUnit と AssertJ（本体と同じ版の一覧から）で書きます。
- 各ステップが終わるたびに、日本語のメッセージで `main` にコミットします（project.md の Way of Working）。`.idea/` の変更もコミットします（team.md）。push は Unit の確認の区切りの後（memory の push の決まり）。
- タグの作成とリリースの公開はこの計画ではしません（ご本人が手で行う。team.md）。release.yml を作るだけで、動かすのはタグを push したときです。

## Steps

- [ ] **Step 1：版と小さな下準備**（NFR6.6、security-design 1・2）
  - `build.gradle.kts` の `version` を `0.1.0` にし、`printVersion` のタスクを足す。`.gitattributes` に `NOTICE text eol=lf` を足す
  - `gradle/licenses/Apache-2.0.txt`（リポジトリの `LICENSE` と同じ本文）・`EPL-2.0.txt`・`MIT.txt` を置く。EPL-2.0 と MIT の本文は、同梱する jar の中のライセンスの本文（Logback の EPL-2.0、slf4j の MIT など）から写す（MIT は著作権の行を `<year> <copyright holders>` の形の公式の本文にする）。どこから写したかを各ファイルの先頭の行にコメントせず、コミットのメッセージと code-summary に書く
- [ ] **Step 2：buildSrc（NOTICE の組み立ての純粋な関数とそのテスト）**（NFR6.2〜NFR6.5、security-design 1 の「試せる作り」）
  - `buildSrc/settings.gradle.kts`（本体の `gradle/libs.versions.toml` を versionCatalogs で読む）、`buildSrc/build.gradle.kts`（kotlin-dsl、JUnit・AssertJ、Spotless の kotlin の licenseHeaderFile）
  - `buildSrc/src/main/kotlin/`：一覧の行の読み込み、許可したライセンス（Apache-2.0・EPL-2.0・MIT）の確かめ、NOTICE の文字列の組み立て（座標の辞書順、UTF-8・LF）、告知のファイルの一致の規則、MIT の著作権の表示（自身の pom の organization → developers → 元の配布物を参照）、pom の url・scm の取り出し（自身の pom だけ）
  - `buildSrc/src/test/kotlin/`：一覧の行を1つ変える・GPL の行・一覧にない依存・解決されない依存・告知のファイルの名前のいろいろな形・MIT の著作権の表示の3通り
- [ ] **Step 3：NOTICE とライセンスの本文のタスク**（NFR6.1〜NFR6.5・NFR6.11、security-design 1）
  - `bootLoader` の設定（`org.springframework.boot:spring-boot-loader`、Spring Boot と同じ版、ロックの対象）、`generateNotice`・`collectThirdPartyLicenses`・`checkNotice`（check に含める）。`./gradlew dependencies --write-locks` でロックファイルを更新
  - `gradle/runtime-dependency-allowlist.csv` に spring-boot-loader の行を足す（jar の中のライセンスの表記を確かめる。checkedAt 2026-11-29）。依存の確認のタスク（u1）が `BOOT-INF/lib` と比べるときは、この行を除く
  - 生成した NOTICE をリポジトリの `NOTICE` に置く
- [ ] **Step 4：実行可能 JAR と中身の確かめ**（NFR6.1・NFR6.3・NFR6.4・NFR6.6・NFR6.7・NFR6.11）
  - `bootJar` の設定（名前 `feature-scale-analyzer-<版>.jar`、`META-INF/LICENSE`・`NOTICE`・`licenses/` を入れる）、素の `jar` を無効に
  - `src/test/java/cherry/fsa/packaging/BootJarContentsTest`（タグ `bootJar`）と、`bootJarTest` のタスク（`dependsOn(bootJar)`・`systemProperty("fsa.bootJar", ...)`、check に含める）。ふだんの `test` からタグで外す
  - テスト：JAR の項目が5つの場所だけ、`BOOT-INF/lib` が一覧（loader の行を除く）と一致、loader のクラスが根にある、`META-INF/LICENSE`・`NOTICE`・`licenses/Apache-2.0.txt`・`EPL-2.0.txt`・`MIT.txt`、spring-core の `notice.txt` の写し、`--version` が版を出す（JAR を `java -jar` で動かす）
- [ ] **Step 5：ci.yml に JAR の起動の確かめを足す**（NFR6.6、cicd-pipeline.md 1）
  - 各 OS のジョブの check の後に、`shell: bash` で bootJar・`printVersion | tr -d '\r'`・`--version` の版の比べ・`--help` の終了コード 0
- [ ] **Step 6：release.yml**（NFR6.8〜NFR6.10、cicd-pipeline.md 2）
  - verify（checkout `fetch-depth: 0`・`persist-credentials: false`、setup-java・setup-gradle、main の履歴とタグの版）→ check（3 OS）→ build（ubuntu、bootJar と sha256sum、upload-artifact）→ draft（`contents: write`、チェックアウトしない、download-artifact、`gh api --paginate` で同じタグの Release がないこと、`gh release create --draft --verify-tag`、`GH_TOKEN`・`GH_REPO`、`bash -euo pipefail`）を `needs` でつなぐ。Actions はコミットの SHA で固定（download-artifact は upload-artifact v7.0.2 と同じ系列の版の SHA を、公式のリリースで確かめて書く）
  - 確かめ：`actionlint` はこの計画では入れない。YAML の形を、手元で `ruby -e 'require "yaml"; YAML.load_file(...)'` か同等で読めることだけ確かめる
- [ ] **Step 7：README（日本語と英語）**（Q2、security-requirements 4）
  - `README.md`（日本語）と `README.en.md`（英語）。概要、必要なもの（Java 25）、インストール（JAR と SHA-256 の確かめ方）、3つのコマンドと例、定義ファイル（エントリポイント・基盤コード）と設定ファイルの書き方、出力の読み方（実行のディレクトリ・6節のレポート・中間データ・終了コード）、既知の限界（各 Unit の申し送り：Object の型の受け手、Gradle の拾えない書き方、入力の誤りの文と `--help` は日本語、拾わない入口、cloc との既知の違い、ハードリンクを作れないファイルシステムでの suggest の限界 など）、リリースの手順、ライセンス
- [ ] **Step 8：u5 の申し送りの直し（report の中間データの読み込み）**（u5 のコードのレビューの Minor）
  - files.jsonl の inMethod と、そのファイルのメソッドの inMethod の和が合わなければ、入力の誤り（ファイル・行・項目）にする（壊れた中間データが整合 NG ではなく終了コード 1 になる）。files.jsonl の1行の誤りから同じファイルの誤りが連鎖して出ないようにする
  - テスト：inMethod を書き換えた中間データで終了コード 1、totals を書き換えた中間データで誤りが1件だけ
- [ ] **Step 9：全体の確認**（NFR7）
  - `./gradlew clean check`（buildSrc のテスト・checkNotice・bootJarTest を含む）を手元で実行し、Spotless・Error Prone・依存の確認・全テスト・行カバレッジ 80% 以上が通ることを確かめる。`java -jar build/libs/feature-scale-analyzer-0.1.0.jar --version` を手で動かす

## Assumptions

- Step 3 で、許可した依存の一覧に `org.springframework.boot:spring-boot-loader`（Apache-2.0）の行を足します。新しく取り込むライブラリではなく、これまでも bootJar が JAR の根に入れていた起動の部品を、同梱するコードとして一覧と NOTICE に載せるものです（NFR Requirements のレビューの指摘）。採用の前に jar の中のライセンスの表記を確かめて記録します。
- Step 8 は、この Unit の範囲（u7）の外にある u5 のコードの小さな直しです。u5 のコードのレビューで出た Minor を、Build and Test の前に片づけるために入れました。
