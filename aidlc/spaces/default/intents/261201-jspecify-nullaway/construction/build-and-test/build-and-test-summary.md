# Build and Test Summary — JSpecify と NullAway の組み込み（v0.1.6）

上流：`construction/code-generation/code-generation-plan.md`（Testing Contract）、`construction/code-generation/unit-test-instructions.md`、`construction/code-generation/code-summary.md`、`inception/requirements-analysis/requirements.md`（NFR1〜NFR5）。

## 全体の状態

- ビルド：成功（`./gradlew check`、終了コード 0）。手順は `build-instructions.md`。
- テスト：test 634 件・bootJarTest 10 件すべて通過。`nullAwayCanary` も通過。結果は `test-results.md`。
- テストの種類：テスト戦略は Minimal のため、追加のテストの手順（結合・性能・セキュリティ）は作らない。既存の全体のテスト、変更の前に足した経路のテスト 2 件、ArchUnit の規則（`@NullMarked` の付け忘れの確かめを含む）、NullAway のカナリア、ビルドの確かめ（許可した一覧・NOTICE・JAR の中身）で確かめた。
- この計画には NFR Requirements・NFR Design の段階がなく、それらの成果物はない。測れる目標は、Testing Contract（team.md の Testing Posture と refactor の決まり）と要件の NFR1〜NFR5 から取った。

## カバレッジの期待

- プロジェクト全体：行カバレッジ 80% 以上（JaCoCo、`jacocoTestCoverageVerification`）。全体のテストで確かめた：92.85%。
- この作業は Units に分けていないため、Unit ごとの目標はない。

## Target Verification Matrix

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
|---|---|---|---|---|---|---|
| T-01 | `code-generation-plan.md` の Testing Contract（team.md の Testing Posture：JaCoCo の行カバレッジ） | 行カバレッジ 80% 以上 | 92.85%（7,686 / 8,278） | `./gradlew check` の `jacocoTestCoverageVerification` と `build/reports/jacoco/test/jacocoTestReport.xml` | build-and-test | Met |
| T-02 | Testing Contract の scope_floor（refactor：既存のテストが通ったまま） | 既存のテストが変えずにすべて通る | test 634 件（変更の前 631 件 + 3）・bootJarTest 10 件、失敗 0。既存のテストのコードは変えていない（`ArchitectureRulesTest` の規則 1 行の直しは要件 FR3.1） | `./gradlew check`、`test-results.md` | build-and-test | Met |
| T-03 | team.md の Testing Posture（3 つの OS の CI で通ってから取り込む） | macOS・Windows・Linux の CI で `./gradlew check` が通る | — | — | ci-pipeline | N/A（the plan runs no CI Pipeline。この refactor の計画には CI Pipeline の段階がない。既存の GitHub Actions の CI は push の後に動き、`81a2ddf` の run 46923433552 は 3 つの OS すべてで成功した。最終のコミットの CI は Deployment の段階で確かめる） |
| T-04 | `requirements.md` NFR1（互換：解析の結果・出力・オプション・終了コードを変えない） | 固定した入力（タグ `v0.1.5` のソース）で 0.1.5 と 0.1.6 の出力が、実行ごとに違ってよい項目のほか一致し、成功の経路のほかの経路のテストが変えずに通る | 出力はツールの版と開始時刻のほか一致。`--help`・誤りの 10 通りの起動の出力と終了コードも一致。`cherry.fsa.cli.*`・`cherry.fsa.app.*` のテストが変えずに通過 | `code-summary.md` の Step 12、`./gradlew test --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.app.*'` | build-and-test | Met |
| T-05 | `requirements.md` NFR2（品質の関門を弱めずに通す） | Spotless・Error Prone と NullAway・JaCoCo 80%・ArchUnit・許可した一覧・NOTICE・`bootJarTest` が通り、閾値を変えていない | すべて通過。閾値の変更はない。NullAway は main に ERROR で足した（関門を強めた） | `./gradlew check`、`git diff 81db0be..HEAD -- build.gradle.kts` | build-and-test | Met |
| T-06 | `requirements.md` NFR3（ライセンス：配布物に入るライブラリを変えない） | lockfile・許可した一覧・NOTICE・JAR の中身が変わらない。NullAway（MIT）は配布物に入らない | `gradle.lockfile`・一覧・NOTICE は変更なし。`BOOT-INF/lib` に NullAway はなく、JSpecify は今までどおり 1.0.1 が入っている | `checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`、`git diff 81db0be..HEAD -- gradle.lockfile NOTICE gradle/runtime-dependency-allowlist.csv`（差分なし） | build-and-test | Met |
| T-07 | `requirements.md` NFR4（手元で完結：ネットワークの機能を持つ依存を足さない） | 実行時の依存が増えず、ArchUnit のネットワークの規則が通る | 実行時の依存の追加なし。`ArchitectureRulesTest` 通過 | `./gradlew check` の `test`、T-06 の証拠 | build-and-test | Met |
| T-08 | `requirements.md` NFR5（ビルドの時間） | `./gradlew clean check --no-build-cache` の中央値が足す前の 1.5 倍以内 | 33.37 秒 → 39.64 秒（1.19 倍） | `code-summary.md` の NFR5（各 3 回、温め 1 回の後） | build-and-test | Met |
| T-09 | `requirements.md` FR1.6（NullAway が効き続けることの確かめ） | NullAway を外す・WARN に下げると `check` が失敗する | `nullAwayCanary` が通り、外したとき・下げたときに `check` が失敗することを手元で確かめた | `./gradlew nullAwayCanary`、`code-summary.md` の Step 9 | build-and-test | Met |

## 準備の状態

- ビルドの準備：できている（macOS で `./gradlew check` と `bootJar` が通る）。
- テストの準備：できている。
- 配布の準備：手元の確かめは済んでいる。push の後の 3 つの OS の CI（`nullAwayCanary` を含む）が通ることを、Deployment の段階で確かめてからタグ `v0.1.6` を付ける。

## 残っている事項

- 要件の FR5.2（タグ `v0.1.6` とリリースの公開）は Deployment の段階で行う（`cross-unit-traceability.md`）。
- 3 つの OS の CI（T-03）：`81a2ddf` で 3 つの OS すべて成功（run 46923433552）。この段階の記録のコミットの後の CI は Deployment の段階で確かめる。
- 作業用のファイル `build/compare-v015/` が残っている（git の対象外）。
