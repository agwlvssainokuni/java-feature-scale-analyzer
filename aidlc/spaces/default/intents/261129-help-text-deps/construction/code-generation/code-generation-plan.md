# Code Generation Plan — report --help の説明の修正と依存の更新（bugfix、v0.1.5）

## Summary

- Builds: `report --help` の `--output-dir` の説明の修正と再発を防ぐテスト、guava 33.8.0-jre と commons-lang3 3.22.0 への更新（lockfile・許可した一覧・NOTICE を道具で作り直す）、設計書・読み方ガイド・README の修正、版 0.1.5、固定した入力での 0.1.4 と 0.1.5 の比べ、自己計測のサンプルの計測し直し
- Touches: `src/main/java/cherry/fsa/cli/ReportCommand.java`、`src/test/java/cherry/fsa/cli/ReportCommandTest.java`、`gradle/libs.versions.toml`、`gradle.lockfile`、`gradle/runtime-dependency-allowlist.csv`、`NOTICE`、`build.gradle.kts`（`version` だけ）、`docs/spec/{ja,en}/18-tech-stack.md`・`19-development.md`、`docs/report-guide{,.en}.md`、`README.md`・`README.en.md`、`samples/self-analysis/**`
- Tests: 新しい回帰のテスト 1 件（`ReportCommandTest`）。依存の更新は既存の確かめ（`checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`）と、固定した入力での 0.1.4 と 0.1.5 の出力の比べで確かめる

上流の成果物：
- `inception/requirements-analysis/requirements.md`（FR1〜FR7、NFR1〜NFR4）
- `inception/reverse-engineering/developer-scan.md`（変更 (1)〜(3) が触る場所、lockfile と NOTICE の作り方）
- `aidlc/spaces/default/codekb/java-feature-scale-analyzer/`（cli とビルドの道具の構成）

この作業は Units に分けない（bugfix）。新しい同梱のライブラリやデータの形は足さない。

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
  "input_sha256": "sha256:4edf93911d5656d70c565b592a578914e231bec3ec55b5db35aabb0b4dfbeb3f",
  "contract_sha256": "sha256:32aebfa9c92408872e9dd8074ef6dafcf686159a7d6c4e0a5ecae4f4330c90e5"
}
```

この作業には按分の規則と総量の整合の変更がない。そのため custom の順番では「実装の後にテスト」の側に当たる。ただし設計書 19 章の約束（不具合を直すときは再発を防ぐテストを先に書き、直す前のコードで失敗することを確かめる）に従い、FR1 の回帰のテストは先に書いて失敗を確かめる。

## 手順

各手順の終わりに、その手順の変更を日本語のメッセージでコミットする（push はしない）。

### Step 1. テストの道具と基準の確かめ（変更の前）

- [ ] 既存のテストの道具（JUnit Jupiter・AssertJ、`./gradlew test`）をそのまま使うことを確かめ、この作業の範囲のテストの命令（`unit-test-instructions.md`）を記録する。
- [ ] 変更の前に `./gradlew check` を実行し、通ることと、テストの件数・行カバレッジを記録する（変更の後と比べる基準）。

### Step 2. `report --help` の回帰のテストを先に書く（FR1.3）

- [ ] `src/test/java/cherry/fsa/cli/ReportCommandTest.java` に、`report --help` の出力から `--output-dir` の説明を取り出して確かめるテストを足す。条件は 3 つ：「`--run-dir`」を含む、「親」を含む、「元の実行と同じ出力先」を含まない。picocli が説明を折り返しても読めるように、`--output-dir` の行から次のオプションの行の前までをつないで比べる。
- [ ] 直す前のコードでこのテストを実行し、失敗することを確かめて、その出力を記録する。

### Step 3. `--output-dir` の説明を直す（FR1.1・FR1.2）

- [ ] `src/main/java/cherry/fsa/cli/ReportCommand.java` の `--output-dir` の `description` を、設計書 5 章の report の表とそろえて、既定が `--run-dir` の親のディレクトリであることを示す文にする（例：「出力先（既定：--run-dir の親のディレクトリ）」）。出力先の決め方（`merge`）は変えない。
- [ ] Step 2 のテストと `ReportCommandTest` の全体を実行し、通ることを確かめる。

### Step 4. 読み方ガイドの同じ誤りを直す（FR2.1）

- [ ] `docs/report-guide.md` と `docs/report-guide.en.md` の 8.7 節（report のやり直し）で、`--output-dir` の既定を `--run-dir` の親と書き分ける。ほかのオプション（元の実行の値を引き継ぐもの）の説明は変えない。

### Step 5. guava を 33.8.0-jre に上げる（FR3.1〜FR3.4。この手順の変更は 1 つのコミットにまとめる）

- [ ] `gradle/libs.versions.toml` の `guava` を `33.8.0-jre` にし、上のコメントを今の事情（JavaParser の pom が求める版ではなく、脆弱性が直った版以上を constraints で使う）に合わせる。
- [ ] `./gradlew dependencies --write-locks` で `gradle.lockfile`（と必要なら `settings-gradle.lockfile`）を作り直し、差分を記録する。guava と error_prone_annotations のほかに版が変わった依存があれば、以降の作業に含める。
- [ ] 版が変わった同梱のライブラリごとに、jar の `META-INF` と pom の `<licenses>` でライセンスを確かめる。Apache License 2.0 と互換でなければ、ここで止めて相談する。guava については、ネットワークの API（`com.google.common.io.Resources`・`com.google.common.net`）が残っているかを確かめ、`networkCapable` の記録を合わせる。
- [ ] `gradle/runtime-dependency-allowlist.csv` の該当の行の版・ライセンス・`networkCapable`・`checkedAt`（2026-11-30）を直す。
- [ ] `./gradlew generateNotice` を実行し、`build/generated/notice/NOTICE` をそのまま `NOTICE` に写す（手で書かない）。
- [ ] `./gradlew checkRuntimeDependencyAllowlist checkNotice bootJarTest` を実行し、通ることを確かめる。`BOOT-INF/lib` の guava が `guava-33.8.0-jre.jar` の 1 つだけであることを確かめる。

### Step 6. commons-lang3 を 3.22.0 に上げる（FR4.1〜FR4.3）

- [ ] `gradle/libs.versions.toml` の `commons-lang3` を `3.22.0` にし、「Spring Boot の BOM の版にそろえる」のコメントを、脆弱性が直った版以上で、より新しい版は Dependabot の知らせで取り込む、という今の決め方に直す。
- [ ] `./gradlew buildEnvironment` でビルドスクリプトのクラスパスの commons-lang3 が 3.22.0 になったことを確かめる。許可した一覧・NOTICE・JAR の中身が変わらないことを確かめる（`bootJarTest`）。

### Step 7. 設計書（日英）を直す（FR5.1〜FR5.4）

- [ ] `./gradlew dependencyInsight --configuration runtimeClasspath --dependency checker-qual` で checker-qual が入る経路を確かめる。
- [ ] `docs/spec/ja/18-tech-stack.md` と `docs/spec/en/18-tech-stack.md` の 18.3 の表（guava、error_prone_annotations、ほかに版が変わった推移的な依存、checker-qual の経路）、18.4 の表（commons-lang3）、18.7 の文を Step 5・6 の結果に合わせる。18.7 は、guava は脆弱性が直った最初の版（33.7.2-jre）を下限とし、より新しい版は Dependabot の知らせで取り込むこと、`bootJarTest` は下限を確かめることを書く。commons-lang3 の「BOM と同じ版」の言い切りを直す。
- [ ] `docs/spec/ja/19-development.md` と `docs/spec/en/19-development.md` の commons-lang3 の版を直す。
- [ ] 書き方の約束（初めから決まっていた事項として書く。経緯や版の履歴は書かない）を守っていることを確かめる。
- [ ] `docs/spec/` の下で「2.50.0」「3.21.0」が見つからないこと、「33.7.2」が下限としての記述（18.7、19 章のテストの表、20 章）にだけ残ることを確かめる。

### Step 8. 版を 0.1.5 に上げる（FR6.1・FR6.2）

- [ ] `build.gradle.kts` の `version` を `0.1.5` にする。
- [ ] `README.md`・`README.en.md` のインストールの例の版を `0.1.5` にする。
- [ ] `docs/report-guide.md`・`docs/report-guide.en.md` の冒頭など、今の版として 0.1.4 と書いているところを `0.1.5` にする（「0.1.4 から」のように変わった版を示す記述は残す）。
- [ ] `./gradlew bootJar` の後、`java -jar build/libs/feature-scale-analyzer-0.1.5.jar --version` が `fsa 0.1.5` を出すことを確かめる。

### Step 9. 固定した入力で 0.1.4 と 0.1.5 を比べる（FR3.5・NFR3）

作業の場所は `build/compare-v014/` の下だけ（`build/` は git の対象外）。作業ツリーのファイルは変えない。

- [ ] `git archive v0.1.4` でタグ `v0.1.4` のソースを `build/compare-v014/src/` に取り出し、その中で `./gradlew bootJar` を実行して 0.1.4 の JAR を作る。
- [ ] 0.1.4 の JAR の `BOOT-INF/lib` を `build/compare-v014/src/build/self-analysis-cp/` に取り出す（両方の実行で同じクラスパスを使う）。
- [ ] 取り出したソースの `samples/self-analysis/fsa.yaml` を使い、0.1.4 の JAR と 0.1.5 の JAR で、それぞれ別の出力先（`--output-dir build/compare-v014/out-0.1.4`・`build/compare-v014/out-0.1.5`）へ `analyze` を実行する。
- [ ] 2 つの実行の `result/` と `intermediate/` を比べる。実行 ID・時刻・ツールの版など、設計書 12.10 で実行ごとに違ってよいとした項目のほかが一致することを確かめ、比べた方法と結果を `code-summary.md` に書く。違いがあれば止めて原因を調べる。

### Step 10. 自己計測のサンプルを計測し直す（FR6.3・FR3.6）

- [ ] `samples/self-analysis/README.md` の手順どおりに、0.1.5 の JAR でこのリポジトリ自身を計測し、`samples/self-analysis/output/` を新しい実行に置き換える（前の実行の出力は削除する）。
- [ ] `samples/self-analysis/README.md` の版・実行 ID・数値と、前の版との比べを更新する。値の違いは、ソースが変わったこと（Step 2・3 などの変更）によるものとして説明する。

### Step 11. 全体の確かめ

- [ ] `./gradlew check` を実行し、Step 1 の基準と比べる（テストが 1 件増え、ほかは通り、行カバレッジが 80% 以上）。
- [ ] `code-summary.md` と `traceability.json` を書く。

### Step 12. 読み方ガイドの自己計測のサンプルへのリンクを直す（ご本人の変更の依頼。FR6.2・FR6.3）

- [ ] `docs/report-guide.md` と `docs/report-guide.en.md` で、自己計測のサンプルの実行 ID とリンク先（`samples/self-analysis/output/20261129T134614Z-7ed5aec3/`）を、新しい実行 `20261130T130149Z-f318c259` に付け替える。ほかの文書にも古い実行 ID が残っていないことを、リポジトリ全体の文字列の検索で確かめる（AI-DLC の記録を除く）。
- [ ] ガイドが引いている自己計測のサンプルの値（行数・件数・割合など）が、新しいサンプルの出力と一致することを確かめる。違えば新しい値に直す。
- [ ] 「0.1.4 の JAR で確かめた」という記述（ガイドの 9 行目・415 行目、英語版も）は、実際に確かめたときの記録として変えない。

### Step 13. Windows の CI で失敗した回帰のテストを直す（Deployment Execution で見つかった失敗。ご本人の判断で Code Generation に戻って直す）

push の後の CI（run 46435331893）で、Windows だけ `ReportCommandTest#helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir` が失敗した（`--output-dir` の行が見つからない）。macOS・Linux は通った。ツール本体の説明の文は正しく、テストの行の探し方が Windows の出力に合っていない。picocli が Windows で色付けの制御文字（ANSI のエスケープ）を入れている可能性が高い。

- [ ] `src/test/java/cherry/fsa/cli/ReportCommandTest.java` の `optionDescription` を直す：ヘルプの出力から ANSI のエスケープ（`ESC [ … m` の形）を取り除いてから行を分け、オプションの行を「字下げの後に `--output-dir` で始まる行（短い名前 `-x, ` が前に付いてもよい）」として探す。見つからないときの失敗の文に、ヘルプの出力そのものを入れる（次に原因が分かるように）。テストの 3 つの条件（「`--run-dir`」を含む、「親」を含む、「元の実行と同じ出力先」を含まない）は変えない。ツール本体は変えない。
- [ ] 手元で `./gradlew test --tests 'cherry.fsa.cli.ReportCommandTest'` と `./gradlew check` を実行し、通ることを確かめる。直したテストが、説明の文を元の「既定：元の実行と同じ出力先」に戻したときに失敗することを、手元で一度確かめる（確かめた後は戻す）。
- [ ] Windows で通ることは、push の後の CI で確かめる（Deployment Execution）。

## この段階で扱わないもの

- FR7（PR #3・#4 を閉じる）は、push と 3 つの OS の CI の結果を待つため、Deployment Execution の段階で扱う。
- タグ付けとリリースの公開は Deployment の段階で扱う。
