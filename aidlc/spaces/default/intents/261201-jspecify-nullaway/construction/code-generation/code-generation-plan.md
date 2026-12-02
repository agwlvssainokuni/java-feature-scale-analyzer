# Code Generation Plan — JSpecify と NullAway の組み込み（refactor、v0.1.6）

## Summary

- Builds: NullAway 0.14.4（ビルドの時だけ）と JSpecify 1.0.1（`compileOnly`）の組み込み、14 パッケージの `package-info.java`（`@NullMarked`）と違反の解消、NullAway が効き続けることの確かめ（カナリア）、ArchUnit の規則の直し、設計書（日英 18・19 章）、版 0.1.6、固定した入力での 0.1.5 と 0.1.6 の比べ、自己計測のサンプルの計測し直し
- Touches: `gradle/libs.versions.toml`、`build.gradle.kts`、`src/main/java/cherry/fsa/**`（14 の `package-info.java` と違反のある所）、`src/nullawayCanary/java/**`（新しい違反のサンプル）、`src/test/java/cherry/fsa/ArchitectureRulesTest.java`、`docs/spec/{ja,en}/18-tech-stack.md`・`19-development.md`、`README.md`・`README.en.md`、`docs/report-guide{,.en}.md`、`samples/self-analysis/**`、必要なら `.idea/compiler.xml`
- Tests: 新しい確かめ 1 つ（NullAway のカナリアを `./gradlew check` に含める）。既存のテストは変えずに通す（オプションの省略・エラー終了・空の入力の経路を覆うテストを変更の前に一覧にし、足りなければ先に足す）。ArchUnit の規則は 1 行直す

上流の成果物：
- `inception/requirements-analysis/requirements.md`（FR1〜FR5、NFR1〜NFR5）
- `inception/reverse-engineering/developer-scan.md`（違反の見込み、ビルドの設定の場所、ArchUnit の規則）
- `aidlc/spaces/default/codekb/java-feature-scale-analyzer/`（パッケージの構成、code-quality-assessment.md の「null 安全性」）

この作業は Units に分けない（refactor）。新しいデータの形は足さない。配布物（実行可能 JAR）に入るライブラリは変えない。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "custom",
  "source": "team",
  "ordering": "按分の規則と総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）は先にテストを書いて失敗を確かめてから実装し、それ以外の層は実装を書いた後にその層のテストを書いて実行し、通ってから次の層へ進む。",
  "scope": "refactor",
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
      "Keep the existing test suite green.",
      "This scope adds no extra new-test floor beyond the selected test strategy."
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
  "input_sha256": "sha256:ff3d1da38a39057f6d7981d8547431b5273847f5be01618bdecbdb67648b90cf",
  "contract_sha256": "sha256:ab6757b3bb9c0fea62b32b9ffcbcbf9017064c5c882db00d46a24152ad32bfd3"
}
```

この作業には按分の規則と総量の整合の変更がない。そのため custom の順番では「実装の後にテスト」の側に当たる。ただし振る舞いを変えないこと（NFR1、FR2 の受け入れの基準）を守るため、成功の経路のほかの経路を覆うテストは、足りなければ変更の前に足す（Step 2）。

## 進め方の要（違反の解消を小さく区切る）

NullAway は `OnlyNullMarked`（`@NullMarked` を付けたコードだけを検査する）の設定で入れる。Step 3 で NullAway を有効にした時点では、どのパッケージも `@NullMarked` を付けていないので違反は 0 件で、`check` は通る。その後、Step 5〜8 でパッケージごとに `package-info.java` を置いて違反を直し、毎回 `./gradlew check` が通る状態でコミットする。`-Werror` のまま、少しずつ入れられる。

違反の直し方の約束（FR2.3〜FR2.5、Q3・Q4）：
- null を「値がない」の意味で使っている所（戻り値・引数・フィールド・record の成分・picocli のオプションのフィールドで指定がないと null のもの）は `@Nullable` を付け、使う側で確かめる。今の意味をそのまま型に書く。
- 今のコードで null にならないことが分かっている所（初期化の順番、直前の確かめ、picocli の必須のオプションや既定値のあるオプション）は、`Objects.requireNonNull` などで前提を明示する。null になりうる所に足して、今まで続いていた処理を例外で止めることはしない。
- 型引数の null（`Map<String, @Nullable X>` など）は、値として null を入れている所だけに付ける。
- 注釈のない外部ライブラリ（picocli、JavaParser、Jackson、Spring）の戻り値は、NullAway の既定どおり null でないとみなす。JavaParser など null を返すと分かっている API の戻り値は、今のコードがすでに確かめているかを見て、確かめていれば型を `@Nullable` の変数で受ける。確かめていない所で null になりうるものが見つかった場合は、振る舞いの変更になるので直さずに止め、計画に書き足してご本人に相談する。
- picocli が反射で値を入れるフィールドで「初期化されていない」の違反が出た場合は、既定値と同じ値の初期化子を置くか（振る舞いが同じ場合だけ）、`@Nullable` を付ける。NullAway の除外の指定（`ExcludedFieldAnnotations` など）は、この 2 つで扱えないときに限り、計画に書き足して承認を受けてから使う。
- `@SuppressWarnings("NullAway")` は使わない。どうしても要る所が出たら、場所と理由をこの計画に書き足し、ご本人の承認を受けたものだけを使う。
- 直した所のうち、`requireNonNull` を足した所と、null の確かめの分岐を足した所は、ファイルと行を `code-summary.md` に一覧にする（レビューと NFR1 の確かめのため）。

## 手順

各手順の終わりに、その手順の変更を日本語のメッセージでコミットする（push はしない）。どのコミットでも `./gradlew check` が通る状態にする。

### Step 1. テストの道具と基準の確かめ（変更の前）

- [x] 既存のテストの道具（JUnit Jupiter・AssertJ・ArchUnit・JaCoCo、`./gradlew test`）をそのまま使うことを確かめ、この作業の範囲のテストの命令（`unit-test-instructions.md`）が今のコードで動くことを確かめる。
- [x] 変更の前に `./gradlew check` を実行し、通ることと、テストの件数・行カバレッジを記録する（変更の後と比べる基準）。
- [x] NFR5 の基準の時間を測る：Gradle デーモンを 1 回の `./gradlew clean check --no-build-cache` で温めた後、同じ命令を 3 回実行し、それぞれの時間と中央値を記録する。

### Step 2. 成功の経路のほかの経路を覆うテストの一覧（FR2.3・FR2.5・NFR1）

- [x] `src/test/java/cherry/fsa/cli/`（`AnalyzeCommandTest`・`ReportCommandTest`・`SuggestEntrypointsCommandTest`・`SettingsResolverTest`・`InputErrorPrinterTest`・`ClasspathExpanderTest`）と `src/test/java/cherry/fsa/app/` の end-to-end のテストを読み、次の経路を覆うテストを一覧にして `code-summary.md` に書く：オプションを省いた起動（既定値の使われ方）、オプションの組み合わせ（引数と設定ファイルの優先）、入力の誤り・引数の誤りによるエラー終了（終了コードとメッセージ）、空の入力（Java のファイルがない、定義が空など）。
- [x] picocli のオプションのフィールドのうち、指定がないと null のままで、その null の扱いを確かめるテストがないものがあれば、変更の前にそのテストを足す（今の振る舞いを確かめるテスト。今のコードで通ることを確かめる）。足したテストは一覧に入れる。

### Step 3. NullAway と JSpecify をビルドに組み込む（FR1.1〜FR1.5・FR2.1）

- [x] `gradle/libs.versions.toml` に `nullaway = "0.14.4"`（MIT、ビルドの時だけ）と `jspecify = "1.0.1"` を足し、`[libraries]` に `nullaway`（`com.uber.nullaway:nullaway`）と `jspecify`（`org.jspecify:jspecify`）を足す。コメントに、NullAway はビルドの時だけで配布物に入らないこと、JSpecify は配布物に推移的に入っている版とそろえることを書く。
- [x] `build.gradle.kts` の依存に `errorprone(libs.nullaway)` と `compileOnly(libs.jspecify)` を足す。
- [x] `build.gradle.kts` の Error Prone の設定を分ける：今の `tasks.withType<JavaCompile>().configureEach` はそのまま残し、`tasks.compileJava` に NullAway の設定を足す（`check("NullAway", CheckSeverity.ERROR)`、`option("NullAway:OnlyNullMarked", "true")`、`option("NullAway:JSpecifyMode", "true")`）。`tasks.compileTestJava` では `disable("NullAway")` とする。NullAway の設定の値（チェックの名前と `-XepOpt` の組）は、Step 9 のカナリアと共有できるように、`build.gradle.kts` の 1 か所に定数としてまとめる。
- [x] `./gradlew compileJava compileTestJava bootJar` が `-Werror` のまま警告なしで通ることを確かめる。テストのコンパイルで JSpecify の注釈の型が見つからない警告が出た場合は、`testCompileOnly(libs.jspecify)` を足す。
- [x] `./gradlew dependencies --configuration runtimeClasspath` の結果と `gradle.lockfile` が変わらないこと、`./gradlew checkRuntimeDependencyAllowlist checkNotice bootJarTest` が通ること（NOTICE・許可した一覧・JAR の中身が変わらないこと）を確かめる。`.idea/compiler.xml` などの IDE の設定が変わった場合は、team.md の約束どおり一緒にコミットする。
- [x] `./gradlew check` が通ることを確かめる（この時点ではどのパッケージも `@NullMarked` を付けていないので、NullAway の違反は 0 件）。

### Step 4. ArchUnit の規則を直す（FR3.1）

- [x] `src/test/java/cherry/fsa/ArchitectureRulesTest.java` の `coreAndAllocationArePureJava` の許す依存に `"org.jspecify.annotations.."` を足す。ほかの依存は今までどおり許さない。
- [x] `./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'` が通ることを確かめる。`core` のクラスに一時的に Spring の型への依存を足すとこの規則が失敗することを手元で一度確かめ、元に戻す（結果を `code-summary.md` に書く）。

### Step 5. 依存の少ないパッケージに `@NullMarked` を付けて直す（FR2.2〜FR2.5）

対象：`core`・`allocation`・`linecount`・`messages`。各パッケージに `package-info.java`（Apache License 2.0 のヘッダー、`@NullMarked`）を置き、出た違反を「進め方の要」の約束どおりに直す。

- [x] 4 パッケージの `package-info.java` を置き、`./gradlew compileJava` で違反を出して直す。
- [x] `./gradlew check` が通ることを確かめる（`core`・`allocation` の ArchUnit の規則を含む）。直した件数をパッケージごとに `code-summary.md` に書く。

### Step 6. 走査・構造・定義のパッケージ（FR2.2〜FR2.5）

対象：`scan`・`structure`・`definition`・`run`。

- [x] 4 パッケージの `package-info.java` を置き、違反を直す。`definition` の Jackson で読むクラス、`structure` の JavaParser の API の戻り値の扱いに気を付ける。
- [x] `./gradlew check` が通ることを確かめる。直した件数を `code-summary.md` に書く。

### Step 7. 呼び出しの解決と到達（FR2.2〜FR2.5）

対象：`callgraph`・`reach`。

- [x] 2 パッケージの `package-info.java` を置き、違反を直す。`callgraph` の JavaParser の symbol solver の戻り値と、`Map.get` の戻り値の扱いに気を付ける。
- [x] `./gradlew check` が通ることを確かめる。直した件数を `code-summary.md` に書く。

### Step 8. 出力・候補・コマンドと組み立て（FR2.2〜FR2.5）

対象：`report`・`suggest`・`cli`・`app`。

- [x] 4 パッケージの `package-info.java` を置き、違反を直す。`cli` の picocli のオプションのフィールドは「進め方の要」の約束どおりに扱う。`app` の Spring の注入は、コンストラクタで受けるものは null でないとみなす。
- [x] `./gradlew check` が通ることを確かめる。直した件数を `code-summary.md` に書く。
- [x] `src/main/java/cherry/fsa/` の下の 14 パッケージすべてに `@NullMarked` の `package-info.java` があること、`@SuppressWarnings("NullAway")` が 1 つもないこと（または計画で認めた所だけであること）を、ファイルの一覧と文字列の検索で確かめる。
- [x] Step 2 の一覧のテストが、テストのコードを変えずに通ることを確かめる（FR2 の受け入れの基準）。

### Step 9. NullAway が効き続けることの確かめ（カナリア、FR1.6）

- [x] `src/nullawayCanary/java/cherry/fsa/canary/` に、わざと違反するサンプル（`@NullMarked` のパッケージで、`@Nullable` の付いていない戻り値の型で `null` を返すメソッド 1 つ）と `package-info.java` を置く。このソースは main・test のどちらのソースセットにも入れず、配布物にも入らない。Spotless のライセンスヘッダーの対象に含める。
- [x] `build.gradle.kts` に検証のタスク `nullAwayCanary` を足し、`check` に含める。タスクは、Java 25 の toolchain の `javac` を別のプロセスで起動して、Step 3 でまとめた NullAway の設定と同じチェックの名前・`-XepOpt` で（Error Prone を `errorprone` の構成のクラスパスから `-Xplugin:ErrorProne` で読み込み、ほかの Error Prone のチェックは止めて）サンプルをコンパイルし、終了コードが 0 でないこと、出力に `[NullAway]` を含むことを確かめる。どちらかが満たされなければタスクを失敗させる。出力先は `build/` の下だけにする。
- [x] `./gradlew nullAwayCanary` が通ることを確かめる。手元で一時的に、共有の設定から NullAway を外す（または `ERROR` を `WARN` に下げる）と `./gradlew check` が失敗することを確かめ、元に戻す（FR1.6 の受け入れの基準。結果を `code-summary.md` に書く）。
- [x] 3 つの OS で動くように、`javac` のパスは toolchain から取り、パスの区切りは Gradle の API（`FileCollection.asPath`）に任せる。

### Step 10. 設計書（日英）を書き足す（FR4.1〜FR4.3）

- [x] `docs/spec/ja/18-tech-stack.md` と `docs/spec/en/18-tech-stack.md`：ビルドの時だけ使う道具の表に NullAway（版、MIT、配布物に入らない）を足す。JSpecify は、コンパイルの時だけ直接宣言し、実行時は推移的に入る同じ版（1.0.1）とそろえることを書く。
- [x] `docs/spec/ja/19-development.md` と `docs/spec/en/19-development.md`：静的解析の節に null の約束を書き足す（全パッケージを `@NullMarked`、null を許す所は `@Nullable`、NullAway を main のコンパイルだけに ERROR でかけ、テストのコンパイルでは外すこと、`@SuppressWarnings("NullAway")` を原則使わないこと、カナリアのタスクが `check` に含まれること、ArchUnit の規則が `org.jspecify.annotations..` を許すこと）。
- [x] 書き方の約束（版に結び付けない、初めから決まっていた事項として書く、日英で内容をそろえる）を守っていることを確かめる。

### Step 11. 版を 0.1.6 に上げる（FR5.1）

- [x] `build.gradle.kts` の `version` を `0.1.6` にする。
- [x] `README.md`・`README.en.md` のインストールの例の版を `0.1.6` にする。
- [x] `docs/report-guide.md`・`docs/report-guide.en.md` の冒頭など、今の版として 0.1.5 と書いているところを `0.1.6` にする（変わった版を示す記述や、実際に確かめた版の記録は残す）。
- [x] `./gradlew bootJar` の後、`java -jar build/libs/feature-scale-analyzer-0.1.6.jar --version` が `fsa 0.1.6` を出すことを確かめる。

### Step 12. 固定した入力で 0.1.5 と 0.1.6 を比べる（NFR1）

作業の場所は `build/compare-v015/` の下だけ（`build/` は git の対象外）。作業ツリーのファイルは変えない。

- [x] `git archive v0.1.5` でタグ `v0.1.5` のソースを `build/compare-v015/src/` に取り出し、その中で `./gradlew bootJar` を実行して 0.1.5 の JAR を作る。
- [x] 0.1.5 の JAR の `BOOT-INF/lib` を `build/compare-v015/src/build/self-analysis-cp/` に取り出す（両方の実行で同じクラスパスを使う）。
- [x] 取り出したソースの `samples/self-analysis/fsa.yaml` を使い、0.1.5 の JAR と 0.1.6 の JAR で、それぞれ別の出力先（`build/compare-v015/out-0.1.5`・`build/compare-v015/out-0.1.6`）へ `analyze` を実行し、続けてそれぞれ `report` を実行する。
- [x] 2 つの実行の `result/`・`intermediate/`・`report.md` を比べる。実行 ID・時刻・ツールの版など、設計書 12.10 で実行ごとに違ってよいとした項目のほかが一致することを確かめ、比べた方法と結果を `code-summary.md` に書く。違いがあれば止めて原因を調べる。
- [x] 0.1.5 と 0.1.6 の JAR で、`--help`（3 つのコマンド）と、引数の誤り（存在しないオプション）・入力の誤り（存在しない定義ファイル）の終了コードとメッセージを比べ、一致することを確かめる。

### Step 13. 自己計測のサンプルを計測し直す（FR5.3）

- [x] `samples/self-analysis/README.md` の手順どおりに、0.1.6 の JAR でこのリポジトリ自身を計測し、`samples/self-analysis/output/` を新しい実行に置き換える（前の実行の出力は削除する）。
- [x] 計測が成功し、総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）が成り立つことを確かめる。
- [x] `samples/self-analysis/README.md` の版・実行 ID・数値と、前の版との比べを更新する。0.1.5 のサンプルとの差を、今回足したファイル（`package-info.java` など）と行（注釈・確かめ）で説明し、その説明を `code-summary.md` にも書く（リリースノートに使う）。
- [x] `docs/report-guide.md`・`docs/report-guide.en.md` が引いている自己計測のサンプルの実行 ID とリンク先・値を、新しい実行に合わせる。古い実行 ID がリポジトリに残っていないことを文字列の検索で確かめる（AI-DLC の記録を除く）。

### Step 14. 全体の確かめ

- [x] `./gradlew check` を実行し、Step 1 の基準と比べる（テストの件数は Step 2 で足した分だけ増え、ほかは通り、行カバレッジが 80% 以上）。
- [x] NFR5：Step 1 と同じ方法で `./gradlew clean check --no-build-cache` を 3 回実行し、中央値が Step 1 の中央値の 1.5 倍以内であることを確かめる。超えた場合は止めて相談する。
- [x] `code-summary.md` と `traceability.json` を書く。

## この段階で扱わないもの

- push と 3 つの OS の CI の確かめ、タグ `v0.1.6` の付与とリリースの公開（FR5.2）は、Deployment の段階で扱う。
- テストのコードへの NullAway の適用、null をなくすための書き換え、`buildSrc` の Kotlin のコード（要件の範囲の外）。
