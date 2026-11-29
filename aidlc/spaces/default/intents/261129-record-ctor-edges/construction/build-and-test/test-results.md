# Test Results — record のコンストラクタの辺の修正（v0.1.2）

- 実行日：2026-11-29（UTC 09:20〜09:27）
- 対象：`main` の `90a04ac`（push 済み）
- 機械：Apple M2・16 GB、macOS、Temurin 25.0.5
- 証拠のファイル：`build/bt-evidence/` と `build/perf/results/` の下（Git には入らず、`./gradlew clean` で消えます）

結果：**すべてのコマンドが通り、当てはまる目標はすべて Met です。**

## 1. ビルドと全体のテスト

| コマンド | 終了コード | 結果 |
|---|---|---|
| `./gradlew clean check` | 0 | `BUILD SUCCESSFUL in 31s`。Spotless（`spotlessJavaCheck`・`spotlessFixtureJavaCheck`）・Error Prone（`compileJava`）・`checkRuntimeDependencyAllowlist`・`checkNotice`・`test`・`bootJarTest`・`jacocoTestCoverageVerification` がすべて通った（`build/bt-evidence/clean-check.log`） |
| `./gradlew -q printVersion` | 0 | `0.1.2` |
| `java -jar build/libs/feature-scale-analyzer-0.1.2.jar --version` | 0 | `fsa 0.1.2`。JAR の SHA-256 は `dd20959e799e75b09e664eb4b5873d558347143511f3c665db26bf40b4e8d920` |

テストの件数（`./gradlew clean check` の直後に、`build/test-results/` の JUnit XML から数えた）：

| タスク | クラス | 合計 | 通過 | 失敗 | エラー | スキップ |
|---|---:|---:|---:|---:|---:|---:|
| `test` | 59 | 601 | 601 | 0 | 0 | 0 |
| `bootJarTest` | 1 | 10 | 10 | 0 | 0 | 0 |

カバレッジ（JaCoCo、`./gradlew clean check` の 1 回の全体の実行。`build/bt-evidence/jacocoTestReport.xml`）：

| 指標 | 値 | 下限 |
|---|---|---|
| 行（LINE） | **92.91%**（7,645 / 8,228） | 80%（`build.gradle.kts` の `jacocoTestCoverageVerification`、プロジェクト全体） |
| 分岐（BRANCH） | 82.72%（3,173 / 3,836） | なし（参考） |
| メソッド | 96.55%（1,174 / 1,216） | なし（参考） |

## 2. この作業のテストのコマンド（`unit-test-instructions.md` ほか、それぞれ 1 回）

| コマンド | 終了コード | 結果 |
|---|---|---|
| `./gradlew test --tests 'cherry.fsa.callgraph.*'` | 0 | 94 件・失敗 0・エラー 0・スキップ 0。再発を防ぐテスト `RecordConstructorEdgesTest`（11 件）を含む（`build/bt-evidence/unit-callgraph.log`） |
| `./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'` | 0 | 14 件・失敗 0。`onlyTypeResolutionAttachesASymbolResolver` を含む（`build/bt-evidence/unit-arch.log`。`security-test-instructions.md` の 1） |
| `./gradlew check` | 0 | 1 の `./gradlew clean check` で実行済み。同じ検証コマンドなので繰り返していない |

`RecordConstructorEdgesTest` の 11 件はすべて通りました。

| テスト | 要件 |
|---|---|
| `newOfARecordWithACompactConstructorCallsTheCompactConstructor` | FR4.1・FR1.1 |
| `bothFormsOfARecordWithADelegatingConstructorHaveTheirOwnEdges` | FR4.2 |
| `componentsWithGenericsVarargsArraysAndNestedTypesAreNamedLikeTheStructureAnalysis` | FR4.6 |
| `recordsWithoutWrittenConstructorsKeepTheSyntheticConstructor` | FR4.7・FR1.3 |
| `thisAndNewOfARecordNestedInAClassResolveToTheRecord` | FR3.1 |
| `constructorsWithTheSameNumberOfParametersAreNotConfused` | レビュー R-01 |
| `thisAndNewOfARecordNestedInARecordResolveToTheNestedRecord` | レビュー R-02 |
| `thisAndNewOfARecordNestedInAnEnumResolveToTheRecord` | レビュー R-02 |
| `thisAndNewOfALocalRecordDoNotResolveToTheEnclosingClass` | レビュー R-02 |
| `externalCallsAreCountedExactly` | FR4.3・FR1.2 |
| `sourceConstructorsThatCannotBeMappedAreUnresolvedNotExternal` | FR4.8・FR2.1 |

FR4.4 の `CallGraphEndToEndTest#compactConstructorsOfRecordsBelongToTheFeature` は、1 の全体の実行（失敗 0）に入っています。

## 3. 3 つの OS の CI（GitHub Actions）

実行 `46246928478`（CI、push、`90a04acebb625d4b53eb1e9ae18c3dfa069b0230`、試行 1）を `gh run watch 46246928478 --exit-status` で待ちました。終了コードは 0 です（`build/bt-evidence/ci-watch.log`・`ci-run.json`）。

| ジョブ | 結果 | 開始〜終了（UTC） |
|---|---|---|
| `check (ubuntu-24.04)` | success | 09:20:41〜09:22:22 |
| `check (macos-15)` | success | 09:20:41〜09:22:49 |
| `check (windows-2025)` | success | 09:20:41〜09:23:40 |
| `dependency-submission` | success | 09:20:42〜09:21:33（再実行なし） |

- 成果物：`reports-ubuntu-24.04`（1,401,990 B）・`reports-macos-15`（1,406,725 B）・`reports-windows-2025`（1,411,197 B）・`dependency-graph_ci-dependency-submission.json`（5,259 B）。どれも期限切れではありません（`build/bt-evidence/ci-artifacts.tsv`）。
- Dependabot の開いている警告：**0 件**（`gh api 'repos/{owner}/{repo}/dependabot/alerts?state=open' --jq length`。`build/bt-evidence/dependabot-open.txt`）。

## 4. 性能とメモリ（公開 OSS、NFR4）

- 手順：`performance-test-instructions.md`。
- 入力：`macrozheng/mall`（`dcaa93b…`）＋`apolloconfig/apollo`（`19ae732…`）。前回と同じコミットを取り直しました。
- 大きさ：1,044 ファイル・18,303 メソッド・142,971 行（code 103,064・comment 14,745・blank 25,162。前回と同じ）。
- 条件：エントリポイント 456 機能、依存 JAR 36 本、`-Xmx4g`。

| 実行 | 経過時間 | 区間 | ヒープの最大（GC の前） | 常駐メモリの最大 | 終了コード | 前回（0.1.1） |
|---|---|---|---|---|---|---|
| suggest | 7.68 秒 | — | 712 MB | 1,020 MiB | 0 | 4.39 秒・582 MB |
| analyze1 | **10.74 秒** | ① 4.00・② 5.48・③ 1.24 秒 | **983 MB** | 1,334 MiB | 0 | 11.89 秒・943 MB |
| report | 2.33 秒 | — | 315 MB | 631 MiB | 0 | 2.52 秒・332 MB |
| analyze2 | **10.81 秒** | ① 4.18・② 5.42・③ 1.18 秒 | **1,031 MB** | 1,360 MiB | 0 | 11.20 秒・933 MB |

- 基準との比べ：
  - 経過時間：最大 10.81 秒で、17.84 秒（11.89 × 1.5）以内です（NFR4-a）。前回の 0.91 倍です。
  - ヒープの最大：最大 1,031 MB で、1,415 MB（943 × 1.5）以内です（NFR4-b）。前回の 1.09 倍です。
  - analyze は 2 回とも 10 分以内です（NFR4-c）。
  - 基準を超えていないため、追加の測定は要りませんでした。
- suggest は前回の 4.39 秒から 7.68 秒に延びました。suggest には NFR4 の基準はありません（参考の値です）。今回の修正は呼び出しグラフ（analyze の②）だけを変えており、suggest はそれを使いません。前々回（guava の作業）の 7.65 秒とほぼ同じなので、測るときのぶれとみています。
- 標準エラーはどの実行も空（0 バイト）でした。
- analyze1 と analyze2 の `result/` は、runId を除いて一致しました（NFR5 の参考。`build/bt-evidence/perf-repro/`）。

未解決の呼び出し（analyze1 の `intermediate/unresolved.jsonl`）：

| 理由 | 0.1.1（前回） | 0.1.2（今回） | 差 |
|---|---:|---:|---:|
| NOT_IN_SOURCE | 3,498 | 3,498 | 0 |
| RECEIVER_UNKNOWN | 893 | 893 | 0 |
| NO_IMPLEMENTATION | 501 | 501 | 0 |
| RESOLVER_ERROR | 118 | 118 | 0 |
| AMBIGUOUS | 59 | 59 | 0 |
| DYNAMIC | 4 | 4 | 0 |
| **合計** | **5,073** | **5,073** | **0** |

- `unmapped source constructor` の診断：0 件。
- 呼び出し箇所：18,397（前回と同じ）。明細 `result/shares.jsonl`：42,942 件（前回と同じ）。総量の整合は OK です。
- 外部の呼び出しの数：時間を測らない `--verbose` の 1 回で **8,231**。ログは `call graph: 31321 expressions, 18397 call sites, 5073 unresolved, 8231 external calls, 733 synthetic methods` です（`build/perf/results/verbose.stderr`）。0.1.1 の OSS での値は前回の記録にないため、比べていません。
- mall と apollo は Java 8 前後のコードで、compact constructor を持つ record がないとみられます。そのため、呼び出しの結果は変わらなかったと考えます。
- 結果のファイル：`build/perf/results/<段階>.time`・`.gc.log`・`.stdout`・`.stderr`、`exit-codes.txt`、`out1/`・`out2/`・`out-verbose/`。
- 解析した OSS の作業ツリーは、mall・apollo とも `git status --porcelain` が 0 行でした。

## 5. このプロジェクト自身の計測（NFR1・NFR5）とセキュリティ（NFR3・FR7.1）

### 5.1 自己計測（NFR1）

`build/self-analysis-cp/` に同梱の依存 JAR 36 本を取り出し、次を実行しました。

```bash
java -jar build/libs/feature-scale-analyzer-0.1.2.jar analyze --config samples/self-analysis/fsa.yaml --output-dir build/bt-self --verbose
```

- 終了コード 0、4.23 秒、最大 RSS 約 585 MiB、実行ID `20261129T092254Z-e85df6d2`。
- ログ：`build/bt-evidence/self-verbose.stdout`・`.stderr`。`call graph: 8758 expressions, 2505 call sites, 91 unresolved, 4800 external calls, 205 synthetic methods`。

| 基準 | 値 | 判定 |
|---|---|---|
| (1) ソースの中で `new` されている compact constructor のすべてに辺がある | compact constructor を持つ record 68 個は、すべてソースの中で `new` されています。67 / 68 個の compact constructor に、入ってくる辺があります。残る 1 個は `cherry.fsa.run.IntermediateData$UnparsedFile` です。これを `new` する唯一の式 `run/IntermediateDataReader.java:392:37` が、`NOT_IN_SOURCE` の見える未解決になっています。原因はラムダの引数の型の推論の制約で、0.1.1 からあります | 満たす（ご本人の判断、案 A。この 1 個は基準を落とさない） |
| (2) `NOT_IN_SOURCE(unmapped source constructor` の未解決が 0 件 | `diagnostics.jsonl`・`unresolved.jsonl` ともに 0 件 | 満たす |
| (3) UNREACHED の code ≤ 1,130.44（1,630.44 より 500 行以上少ない） | **946.05**（6.4%）。684.39 行減りました | 満たす |
| (4) サンプルの README にその 0 件が書かれている | `samples/self-analysis/README.md` の 104・109・151 行に書かれています | 満たす |

(1) の確かめの中身（`build/nfr1-check/Nfr1Check.java`、結果は `build/bt-evidence/nfr1-check.txt`）：

- ソースの中の record の `new` の式は、型の名前で数えて 156 か所です。そのうち 152 か所に、その record のコンストラクタへの辺があります。辺のない 4 か所の内訳は次のとおりです。
  - `IntermediateDataReader.java:388:35`（`AllocationInput$FileInput`）と `:392:37`（`IntermediateData$UnparsedFile`）：どちらも `NOT_IN_SOURCE` の見える未解決です。同じラムダの中にあり、上の制約によるものです。`AllocationInput$FileInput` の compact constructor には、ほかの式からの辺があります。
  - `StateMachineLineClassifier.java:221:16`（`new Decoded(...)`）と `DefaultAllocationEngine.java:71:16`（`new Run(...)`）：確かめのスクリプトが、単純な名前の同じ別の record（`InputText$Decoded`・`cherry.fsa.run.Run`）と取り違えたものです。実際には、正しい型 `StateMachineLineClassifier$Decoded`・`DefaultAllocationEngine$Run` のコンストラクタへの辺があります（`callsites.jsonl` で確かめました）。
  - したがって、compact constructor を持つ record への `new` は 154 か所で、そのうち 152 か所に辺があります。Code Generation の記録（154 / 152、67 / 68）と同じです。
- 単純な名前の `Result` が 3 つの record に当たる 2 か所は、スクリプトでは「あいまい」として外しました。`callsites.jsonl` で、`Result` の `new` 6 か所のすべてに正しい型のコンストラクタへの辺があることを手で確かめました。

そのほかの値：

- 全体総量：code 14,821・comment 6,186・blank 1,671。総量の整合は OK です。
- 機能：ANALYZE 6,538.13、REPORT 3,414.21、SUGGEST_ENTRYPOINTS 2,582.60。
- 基盤・共通枠 1,340.00、UNATTRIBUTED と UNPARSED は 0 です。
- 未解決の呼び出し 91 件（RESOLVER_ERROR 36・NOT_IN_SOURCE 20・RECEIVER_UNKNOWN 16・AMBIGUOUS 15・NO_IMPLEMENTATION 4）。

### 5.2 サンプルとの一致（NFR5）

runId とリポジトリのルートの絶対パス（→ `<repo>`）を置き換えて、コミット済みのサンプル `samples/self-analysis/output/20261129T091930Z-f64671d0/` と比べました（`build/bt-evidence/repro/`）。

- `result/` の 8 ファイル：**すべて一致しました**（`diff -rq` の終了コード 0）。
- `intermediate/`：`run.json` 以外の 9 ファイルが一致しました。
- `run.json` と `report.md` の違いは、開始時刻と出力先だけです（`outputDir` の値 `<repo>/build/bt-self` ⇔ `<repo>/samples/self-analysis/output`、出どころ `argument` ⇔ `config`）。出力先を変えたことによる正しい違いです。
- 通信を禁じた sandbox の中での実行（5.3）の `result/` も、runId を除いてサンプルと一致しました。

### 5.3 通信しない（NFR3）

| 確かめ | 結果 |
|---|---|
| ArchUnit の規則（`ArchitectureRulesTest`、14 件） | すべて通りました（2）。通信の禁止の規則は、この作業で変えていません |
| 通信を禁じた sandbox（`(deny network*)`） | 対照の `curl` は終了コード 6 で失敗しました。自己計測の `analyze` は終了コード 0 で、標準エラーは空、総量の整合 OK、未解決 91 件でした（`build/bt-evidence/sandbox/`） |

### 5.4 サンプルに手元の PC の情報がない（FR7.1）

`grep -rniF` で `samples/` を探した結果です（`build/bt-evidence/privacy-grep.txt`）。

| 探した文字列 | 件数 |
|---|---:|
| `/Users/` | 0 |
| `/home/` | 0 |
| `C:\Users`・`C:\\Users`・`C:/Users` | 0・0・0 |
| OS のユーザー名 | 0 |
| `/private/` | 0 |
| `/var/folders` | 0 |

`git status --porcelain samples` は 0 行です。この段階でサンプルは書き換えていません。

## 6. Target Verification Matrix（確定）

`build-and-test-summary.md` の `## Target Verification Matrix` と同じ内容です。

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
| FR4.1〜FR4.4・FR4.6〜FR4.8 | requirements.md FR4 | 再発を防ぐテストがあり、通る | 2 の表のテストがすべて通過 | 2・1 | build-and-test | Met |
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

## 7. 失敗とこの段階の中の直し

- 失敗したコマンドはありません。Loop-back もしていません。この段階の中の直しもしていません。
- 性能の測定のスクリプト `build/perf/run-perf.sh` と集約の `build/perf/oss/pom.xml` は、`./gradlew clean` で消えていたため、手順のとおりに作り直しました（`build/` の下で、リポジトリの外です）。前回の直し（`/usr/bin/time` の出力を java の標準エラーと分ける）は、最初から入れました。
