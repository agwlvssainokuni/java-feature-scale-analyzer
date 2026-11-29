# Build Instructions — Feature Scale Analyzer（fsa）

対象：u1-walking-skeleton 〜 u7-packaging の 7 つの Unit をまとめた1つの Gradle プロジェクト（単一モジュール ＋ `buildSrc`）。
上流：各 Unit の `code-generation/code-summary.md`・`unit-test-instructions.md`・`code-generation-plan.md` の `## Testing Contract`、team.md の Code Style・Testing Posture・Deployment。

## 1. 必要なもの

| もの | 版・条件 | 確かめ方 |
|---|---|---|
| JDK | Java 25（Temurin 25 で確かめた。toolchain で 25 に固定。制約 C-01） | `java -version` |
| Gradle | 同梱の Wrapper 9.9.0（`gradlew` / `gradlew.bat`）。別に入れる必要はない | `./gradlew --version` |
| cloc（任意） | 2.12（CI の Linux のジョブと同じ版）。あれば cloc の実物との比較のテストが動く | `cloc --version` |
| OS | macOS・Windows・Linux（CI は ubuntu-24.04・windows-2025・macos-15） | — |

- 依存の取得：初回の `./gradlew` が Maven Central から依存を取り、Gradle のキャッシュ（`~/.gradle`）に置く。2回目からはキャッシュを使う。依存の版は `gradle.lockfile`・`settings-gradle.lockfile` と Version Catalog（`gradle/libs.versions.toml`）で固定している。
- 環境変数・設定ファイル・常駐するサービス：要らない。テストだけで使う環境変数は次の2つ。
  - `FSA_REQUIRE_CLOC=true`：cloc がパスにないとき、cloc の比較のテストを飛ばさずに失敗させる。
  - `FSA_CLOC_LIVE=false`：cloc の実物との比較を飛ばす（CI の macOS・Windows のジョブで使う）。
- ソースの文字コードと改行は UTF-8・LF（`.editorconfig`・`.gitattributes`）。Windows で取得するときも `.gitattributes` のとおり LF になる。

## 2. ビルドのコマンド

```bash
# すべての確かめ（コンパイル・Error Prone・テスト・JaCoCo の下限・Spotless・依存の確認・NOTICE・JAR の中身）
./gradlew clean check

# 実行可能 JAR だけを作る（build/libs/feature-scale-analyzer-0.1.0.jar）
./gradlew bootJar

# ビルドの版を1行で出す
./gradlew -q printVersion
```

Windows では `gradlew.bat` を使う（引数は同じ）。

`./gradlew check` が含むタスク：

| タスク | 中身 | 失敗の条件 |
|---|---|---|
| `compileJava`・`compileTestJava` | `options.release = 25`、`-Werror -Xlint:all,-processing,-serial`、Error Prone | 警告・Error Prone の違反が1件でもある |
| `test` | JUnit Jupiter（タグ `bootJar` を除く） | テストの失敗 |
| `jacocoTestCoverageVerification` | 行カバレッジの下限 80%（プロジェクト全体。下げない） | 80% 未満 |
| `spotlessCheck` | palantir-java-format、Apache-2.0 のライセンスヘッダー（フィクスチャはヘッダーだけ） | 整形の違い・ヘッダーの抜け |
| `checkRuntimeDependencyAllowlist` | 同梱する依存が `gradle/runtime-dependency-allowlist.csv` にあり、版が一致し、選んだライセンスが書かれている | 一覧にない・版の違い・ライセンスが空 |
| `checkNotice` | リポジトリの `NOTICE` と、一覧と解決した依存から作った NOTICE をバイト列で比べる | 食い違い |
| `bootJarTest` | 実行可能 JAR の中身（項目の場所、BOOT-INF/lib と一覧の一致、LICENSE・NOTICE、`--version`・`--help`） | テストの失敗 |
| `buildSrc` のビルド | NOTICE の組み立ての規則（Kotlin）のテスト 37 件 | テストの失敗 |

## 3. ビルドの確かめ

1. `./gradlew clean check` の終了コードが 0。
2. `build/libs/feature-scale-analyzer-0.1.0.jar` ができている（素の `jar` は作らない）。
3. `java -jar build/libs/feature-scale-analyzer-0.1.0.jar --version` が `fsa 0.1.0` を出し、`./gradlew -q printVersion` の `0.1.0` と一致する。
4. `java -jar build/libs/feature-scale-analyzer-0.1.0.jar --help` が終了コード 0。
5. 報告：`build/test-results/test/`（JUnit の XML）、`build/reports/tests/test/`（HTML）、`build/reports/jacoco/test/`（`jacocoTestReport.xml`・`html/`）。

この段階での実行の結果は `test-results.md` にある（`./gradlew clean check` は終了コード 0、32 秒）。

## 4. インフラのコード

解析ツールはサーバーへ配置しないため、Terraform・CDK・CloudFormation などのインフラのコードはない。GitHub Actions のワークフロー（`.github/workflows/ci.yml`・`release.yml`）の確かめは `security-test-instructions.md` の 5 と CI Pipeline（3.7）が受け持つ。

## 5. よくある問題

| 症状 | 原因 | 直し方 |
|---|---|---|
| `Cannot find a Java installation ... languageVersion=25` | JDK 25 がない | Temurin 25 を入れる（`settings.gradle.kts` に toolchain の自動取得の設定はないため、手元に入れる必要がある） |
| `jacocoTestCoverageVerification` だけが失敗する | 行カバレッジが 80% 未満 | テストを足す。下限は下げない（team.md） |
| `spotlessJavaCheck` が失敗する | 整形の違い・ヘッダーの抜け | `./gradlew spotlessApply` を動かして差分を確かめる |
| `checkNotice` が失敗する | 依存や一覧を変えたが NOTICE を作り直していない | `./gradlew generateNotice` の結果（`build/generated/notice/NOTICE`）を `NOTICE` に写す |
| `checkRuntimeDependencyAllowlist` が失敗する | 依存を足した・版が変わった | ライセンスを確かめてから一覧の行を足す・直す（project.md の Mandated） |
| Windows で記号リンク・権限・名前付きパイプのテストが飛ばされる | OS が対応しない | 想定どおり（理由つきで飛ばす。macOS・Linux では飛ばさない） |
| cloc の比較のテストが飛ばされる | cloc がパスにない | cloc 2.12 を入れるか、`FSA_REQUIRE_CLOC=true` で飛ばさずに失敗させる |
