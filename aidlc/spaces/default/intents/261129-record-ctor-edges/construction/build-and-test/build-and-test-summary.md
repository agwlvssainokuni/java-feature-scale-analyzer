# Build and Test Summary — record のコンストラクタの辺の修正（v0.1.2）

スコープ bugfix・深さ Minimal・テスト戦略 Minimal・brownfield。対象：`main` の `90a04ac`（push 済み）。

## 全体の結果

**成功**です。失敗したコマンドはありません。当てはまる目標 27 件はすべて `Met` です。CI の取り込み前の確かめ 1 件は、計画に CI Pipeline がないため `N/A` です。失敗の判定（Failure predicate）に当たるものはありません。

- ビルド：`./gradlew clean check` が BUILD SUCCESSFUL（終了コード 0）。`test` 601 件・`bootJarTest` 10 件で、失敗 0。行カバレッジ 92.91%（下限 80%）。
- 3 つの OS の CI：実行 `46246928478`（`90a04ac`）の `check` 3 つ（ubuntu-24.04・macos-15・windows-2025）と `dependency-submission` がすべて success。`reports-<OS>` の成果物あり。Dependabot の開いている警告は 0 件。
- NFR1（自己計測）：
  - compact constructor の辺は 67 / 68。残る `IntermediateData$UnparsedFile` は、ご本人の判断（案 A）で基準を落とさないものです。
  - `unmapped source constructor` の未解決は 0 件。
  - UNREACHED は 946.05（基準 1,130.44 以下。0.1.1 は 1,630.44）。
  - README に 0 件の記載あり。
- 性能（NFR4）：mall＋apollo の analyze は 10.74 秒・10.81 秒（基準 17.84 秒）、ヒープの最大は 983 MB・1,031 MB（基準 1,415 MB）。OSS の未解決の呼び出しは 5,073 件で 0.1.1 と同じ。外部の呼び出しは 8,231 件。
- 再現性（NFR5）：自己計測の `result/` が、コミット済みのサンプルと runId を除いて一致。OSS の 2 回の analyze も一致。
- FR7.1：`samples/` に手元の PC のパス・ユーザー名は 0 件。

## 前提

`build-instructions.md` の 1 のとおりです（Java 25、同梱の Gradle Wrapper 9.9.2。環境変数・サービスは要りません）。

## テストの種類（作ったもの）

| 種類 | ファイル | 理由 |
|---|---|---|
| ビルドの手順 | `build-instructions.md` | いつも作る |
| 単体・回帰のテスト | Code Generation の `unit-test-instructions.md`（この段階で実行） | Minimal では、この段階で追加の単体テストの手順を作らない |
| 性能 | `performance-test-instructions.md` | NFR4 に測れる性能の目標があり、performance-validation が SKIP のため、この段階が持つ |
| セキュリティ | `security-test-instructions.md` | NFR3（通信しない）と FR7.1（公開するサンプルの中身）を確かめるため。Minimal でも状況に応じて作ってよい |
| 結合のテスト | 作らない | テスト戦略が Minimal のため。end-to-end のテスト（`CallGraphEndToEndTest` など）は `./gradlew check` に入っている |

## カバレッジの期待

- プロジェクト全体：JaCoCo の行カバレッジ 80% 以上（team.md。`./gradlew check` の `jacocoTestCoverageVerification`）。結果は 92.91% です。
- Unit：この作業は Unit に分けていません（units-generation は SKIP）。Unit ごとのカバレッジの目標はありません。

## Target Verification Matrix

Evidence の「1」「2」「5.1」などの数字は、`test-results.md` の節の番号です。

| Target ID | Source | Expected | Actual | Evidence | Owning Stage | Verdict |
|---|---|---|---|---|---|---|
| TC-REGRESSION | code-generation-plan.md `## Testing Contract`（scope_floor） | 不具合を狙った回帰のテストがある | `RecordConstructorEdgesTest` 11 件と `CallGraphEndToEndTest#compactConstructorsOfRecordsBelongToTheFeature` が通過。直す前に 7 件・2 件が失敗したことは code-summary に記録 | 2・`build/bt-evidence/unit-callgraph.log` | build-and-test | Met |
| TC-SUITE-GREEN | 同（scope_floor）、org.md の Testing Posture（bugfix） | 既存のテストが通ったまま | `test` 601・`bootJarTest` 10、失敗 0 | 1・`build/bt-evidence/clean-check.log` | build-and-test | Met |
| TC-MINIMAL | 同（strategy_volume） | 要件ごとに 1 つの確かめ、部品ごとに 1 つ以上の正常系のテスト | FR1〜FR7・NFR1〜NFR5 のすべてに確かめがある | `cross-unit-traceability.md`、この表の各行 | build-and-test | Met |
| TEAM-COV-LINE80 | team.md の Testing Posture（カバレッジ） | JaCoCo の行カバレッジ ≥ 80%（プロジェクト全体） | 92.91%（7,645 / 8,228） | `./gradlew clean check`（終了コード 0）・`build/bt-evidence/jacocoTestReport.xml` | build-and-test | Met |
| TEAM-CI-BEFORE-MERGE | team.md の Testing Posture（CI） | 取り込む前に CI でテストを実行する | 計画に CI Pipeline がない（`ci-pipeline` は SKIP）。参考：既存の CI の実行 `46246928478` は 3 OS とも success | 3 | ci-pipeline | N/A（the plan runs no CI Pipeline） |
| FR1.1 | requirements.md FR1.1 | `new R(...)` から R の compact constructor への辺。部品の型の名前は構造の解析と同じ | FR4.1・FR4.6 のテストが通過。自己計測で 67 / 68 の compact constructor に辺 | 2・5.1 | build-and-test | Met |
| FR1.2 | requirements.md FR1.2 | 仮想の呼び出しとして扱わない | `externalCallsAreCountedExactly` ほかで辺の数を等号で確かめて通過 | 2 | build-and-test | Met |
| FR1.3 | requirements.md FR1.3 | compact constructor を持たない record・`Type::new`・record の中の `this(...)` の結果を変えない | `recordsWithoutWrittenConstructorsKeepTheSyntheticConstructor` と既存のテストすべてが通過 | 1・2 | build-and-test | Met |
| FR2.1 | requirements.md FR2.1 | 結び付けられないソースのコンストラクタは `NOT_IN_SOURCE(unmapped source constructor <FQCN>): 式` の未解決になり、外部の呼び出しに数えない | `sourceConstructorsThatCannotBeMappedAreUnresolvedNotExternal` が通過 | 2 | build-and-test | Met |
| FR2.2 | requirements.md FR2.2 | 自己計測で FR2.1 の未解決が 0 件、README に 0 件と書く | 0 件。README に記載あり | 5.1 | build-and-test | Met |
| FR3.1 | requirements.md FR3.1 | 入れ子の record の `this(...)` と `new` がその record のコンストラクタに解決される | 入れ子（クラス・record・enum・ローカル）の 4 件のテストが通過 | 2 | build-and-test | Met |
| FR4.1〜FR4.4・FR4.6〜FR4.8 | requirements.md FR4 | 再発を防ぐテストがあり、通る | `test-results.md` の 2 の表のテストがすべて通過 | 2・1 | build-and-test | Met |
| FR4.5 | requirements.md FR4.5 | 直す前のコードで FR4.1〜FR4.4 のテストが失敗する | 直す前に新しい 8 件中 7 件が失敗（FR4.7 は想定どおり通過）。Code Generation で確かめた記録 | `construction/code-generation/code-summary.md`「再発を防ぐテストが、直す前のコードで失敗したこと」 | code-generation | Met |
| FR5 | requirements.md FR5 | 症状を期待値にしていたテストだけを直す | 変えた期待値は 0 件。全体のテストが通過 | code-summary「既存のテストの期待値の変更」・1 | build-and-test | Met |
| FR6 | requirements.md FR6 | `printVersion` が `0.1.2`、JAR ができ、`--version` が `fsa 0.1.2` | `0.1.2`・`feature-scale-analyzer-0.1.2.jar`・`fsa 0.1.2`。`bootJarTest` 10 件が通過 | 1 | build-and-test | Met |
| FR7.1 | requirements.md FR7.1 | 0.1.2 で計測し直したサンプル。`samples/` に手元の PC のパスとユーザー名が 0 件 | サンプルが 0.1.2 の再計測と一致（5.2）。grep はすべて 0 件 | 5.2・5.4・`build/bt-evidence/privacy-grep.txt` | build-and-test | Met |
| FR7.2 | requirements.md FR7.2 | サンプルの README の数字が計測の値と同じで、0.1.1 と 0.1.2 の違いを書く | README の UNREACHED 946.05・未解決の内訳 91 件が再計測と同じ。違いの節あり | 5.1・`samples/self-analysis/README.md` | build-and-test | Met |
| NFR1-1 | requirements.md NFR1 (1) | `new` されている compact constructor のすべてに辺がある（`IntermediateData$UnparsedFile` はご本人の判断で除く） | 67 / 68。残る 1 個は `IntermediateData$UnparsedFile` だけ | 5.1・`build/bt-evidence/nfr1-check.txt` | build-and-test | Met |
| NFR1-2 | requirements.md NFR1 (2) | `NOT_IN_SOURCE(unmapped source constructor` の未解決が 0 件 | 0 件 | 5.1 | build-and-test | Met |
| NFR1-3 | requirements.md NFR1 (3) | UNREACHED の code ≤ 1,130.44 | 946.05 | 5.1・`build/bt-self/20261129T092254Z-e85df6d2/result/buckets.csv` | build-and-test | Met |
| NFR1-4 | requirements.md NFR1（4 つ目） | サンプルの README に FR2.1 の未解決 0 件と書かれている | 記載あり（104・109・151 行） | 5.1 | build-and-test | Met |
| NFR2 | requirements.md NFR2 | `./gradlew check` が 3 つの OS の CI で通る（基準は下げない） | 手元で BUILD SUCCESSFUL。CI `46246928478` の ubuntu-24.04・macos-15・windows-2025 が success、`reports-<OS>` の成果物あり | 1・3 | build-and-test | Met |
| NFR3 | requirements.md NFR3 | 通信しない・読み込むものを変えない。ArchUnit の規則が変わらずに通る | ArchUnit の 14 件が通過。sandbox の中で analyze が終了コード 0 | 2・5.3 | build-and-test | Met |
| NFR4-a | requirements.md NFR4 | analyze の経過時間 ≤ 17.84 秒（11.89 秒 × 1.5、`-Xmx4g`） | 10.74 秒・10.81 秒 | 4・`build/perf/results/analyze{1,2}.time` | build-and-test | Met |
| NFR4-b | requirements.md NFR4 | ヒープの最大 ≤ 1,415 MB（943 MB × 1.5） | 983 MB・1,031 MB | 4・`build/perf/results/analyze{1,2}.gc.log` | build-and-test | Met |
| NFR4-c | requirements.md NFR4（元の目標） | analyze が 10 分以内 | 10.81 秒以下 | 4 | build-and-test | Met |
| NFR5 | requirements.md NFR5 | 同じ入力で 2 回解析し、runId と日時を除いて出力が一致する | 自己計測の `result/` がサンプルと一致。OSS の analyze1・analyze2 も一致 | 5.2・4・`build/bt-evidence/repro/`・`perf-repro/` | build-and-test | Met |
| SEC-DEPENDABOT | security-test-instructions.md 4 | Dependabot の開いている警告 0 件 | 0 件 | 3・`build/bt-evidence/dependabot-open.txt` | build-and-test | Met |

判定の数：Met 27・Not Met 0・Unverified 0・N/A 1。

## 準備の状態

| 項目 | 状態 |
|---|---|
| build-ready | はい（手元と 3 つの OS の CI で `./gradlew check` が通る） |
| test-ready | はい（全テスト・回帰のテスト・性能・自己計測・セキュリティの確かめが通る） |
| deployment-ready | はい（`feature-scale-analyzer-0.1.2.jar` ができ、`fsa 0.1.2` を出す。タグ `v0.1.2` とリリースは、deployment-pipeline・deployment-execution とご本人の手で行う） |

## 分かっている限りのことと残り

- `IntermediateData$UnparsedFile`（と、同じラムダの中の `AllocationInput$FileInput` の `new`）は、ラムダの引数の型の推論の制約による `NOT_IN_SOURCE` の見える未解決のままです。0.1.1 からあるもので、ご本人の判断（案 A）で NFR1 (1) を落とさないものとして扱いました。サンプルの README に書かれています。
- クラスの中に入れ子になった enum の `this(...)` は、まだ確かめていません（code-summary に記録済みの懸念）。
- OSS（mall＋apollo）では、未解決の呼び出しも呼び出し箇所も 0.1.1 と同じでした。compact constructor を持つ record がないとみられるためで、この入力では今回の修正の効果は出ません。
- OSS での外部の呼び出しの数（8,231）は、0.1.1 の値の記録がないため比べていません。
- suggest は 7.68 秒で、前回（4.39 秒）より延びました。NFR4 の対象ではなく、今回の修正が通らない経路です（前々回は 7.65 秒）。
- サンプルの計測のし直しは macOS でだけ動かしました（Windows・Linux の手で動かす手順は未確認です）。
- 性能の測定のスクリプトと NFR1 の確かめのスクリプト（`build/perf/run-perf.sh`・`build/nfr1-check/Nfr1Check.java`）は `build/` の下に作り直したもので、リポジトリには入っていません。`./gradlew clean` で消えます。
- タグ・push・GitHub の設定は、この段階では何もしていません。
