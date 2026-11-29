# Integration Test Instructions — Feature Scale Analyzer（fsa）

テスト戦略は `Standard`（aidlc-state.md）。部品の単体のテストに加え、部品の境界と Unit をまたぐつながりを確かめる結合のテストと end-to-end のテストを、ここにまとめる。

## 1. 道具と設定

- JUnit Jupiter（Spring Boot 4.2.0 の BOM の版）・AssertJ・ArchUnit 1.5.1・spring-boot-test。テスト時だけ使い、配布物に入れない（`BootJarContentsTest` が確かめる）。
- end-to-end のテストは `cherry.fsa.app.*EndToEndTest`。Spring のコンテキストを作ってツールを起動し（`FsaApplication`）、標準出力・標準エラー（`CapturedOutput`）・終了コード・出力のファイルを確かめる。Web のサーバーは起動しない（`spring.main.web-application-type: none`）。
- フィクスチャ：`src/test/resources/fixtures/`（walking-skeleton・measurement・callgraph（multi-module・classpath を含む 10 個）・inputs・allocation・suggest）。改行・BOM・壊れたバイト列・権限・記号リンクの場合は、テストの中で一時ディレクトリに作る（`ByteFixtures`。BR7.3）。
- テストのデータは各テストが自分で作り、`@TempDir` の下にだけ書く。ほかのテストと状態を共有しない。

## 2. 境界と Unit をまたぐつながり

| つながり | Unit | テスト |
|---|---|---|
| 部品の依存の向き・公開する型・Spring への依存・循環なし | u1〜u6 | `ArchitectureRulesTest`（13 件） |
| CLI → 走査 → 行の分類 → 構造 → グラフ → 到達 → 按分 → 出力（WF1） | u1〜u5 | `AnalyzeEndToEndTest`（10 件）・`AnalyzeCommandTest`（20 件） |
| モジュールの検出（Maven・Gradle）・定義と設定の読み込み・引数と設定の優先 | u4 → u1〜u5 | `InputsEndToEndTest`（10 件） |
| モジュールをまたぐ呼び出し・依存 JAR による解決・未解決の記録・最短経路 | u3 ← u2・u4 | `CallGraphEndToEndTest`（11 件） |
| 中間データ（jsonl）→ report の再計算・全形式の一致・再現性 | u5 ← u1〜u4 | `AllocationEndToEndTest`（10 件）・`ReportCommandTest` |
| suggest-entrypoints → ひな形 → そのまま analyze に渡せる | u6 → u4 | `SuggestEndToEndTest`（6 件） |
| 実行可能 JAR の中身と起動（`--version`・`--help`） | u7 ← u1〜u6 | `BootJarContentsTest`（8 件、タグ `bootJar`） |
| cloc との一致（保存した結果と実物） | u2 | `ClocComparisonTest`（5 件） |

## 3. 動かし方

```bash
# 結合と end-to-end（Spring を起動するもの）
./gradlew test --tests 'cherry.fsa.app.*' --tests 'cherry.fsa.cli.*'

# 部品の境界（ArchUnit）
./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'

# cloc との比較（cloc がなければ失敗させる）
FSA_REQUIRE_CLOC=true ./gradlew test --tests 'cherry.fsa.cloc.*'

# 実行可能 JAR の中身（bootJar を作ってから確かめる）
./gradlew bootJarTest

# 全体（上をすべて含む）
./gradlew clean check
```

### 実行可能 JAR での end-to-end（手で動かす確かめ）

```bash
J=build/libs/feature-scale-analyzer-0.1.0.jar
F=src/test/resources/fixtures/walking-skeleton
E=build/bt-evidence/jar-e2e
java -jar $J --version                                   # fsa 0.1.0、終了コード 0
java -jar $J analyze --project-root $F --entrypoints $F/entrypoints.yaml \
  --output-dir $E/out --format jsonl,json,csv,md          # 終了コード 0、総量の整合 OK
java -jar $J report --run-dir "$(ls -d $E/out/*/)" --output-dir $E/report-out \
  --allocation CALL_COUNT --format json,md --lang en      # 終了コード 0
java -jar $J suggest-entrypoints --project-root $F --output $E/suggested.yaml   # 終了コード 0
java -jar $J suggest-entrypoints --project-root $F --output $E/suggested.yaml   # 終了コード 1（上書きしない）
java -jar $J analyze --entrypoints $F/entrypoints.yaml --output-dir $E/neg-out  # 終了コード 1、何も作らない
```

## 4. 期待する結果とカバレッジ

- すべてのテストが成功する（飛ばすのは、OS が扱えない場合だけ：Windows の POSIX の権限・名前付きパイプ・読めないファイル、`FSA_CLOC_LIVE=false` のときの cloc の実物との比較）。
- 行カバレッジ 80% 以上（プロジェクト全体。`jacocoTestCoverageVerification`）。結合と end-to-end だけの下限は設けない。
- walking-skeleton のフィクスチャの期待値：全体 code 46・comment 51・blank 13、機能 ORDER_CANCEL・ORDER_PLACE、総量の整合 OK（差 0）。
- 3 OS の CI（`ci.yml`）で同じテストが通る。

## 5. この段階での結果

`test-results.md` の 2・3・5 を参照。結合と end-to-end を含む 579 件がすべて成功し、実行可能 JAR での end-to-end（6 つの場合）も期待どおりだった。
