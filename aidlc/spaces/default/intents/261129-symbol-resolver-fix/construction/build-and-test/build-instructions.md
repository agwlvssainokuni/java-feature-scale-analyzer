# Build Instructions — 型の解決の不具合の修正（v0.1.1）

対象：`main` の `31998a4`（push 済み）。版 `0.1.1`。この作業で新しい同梱のライブラリ・ビルドの道具は足していません（`code-summary.md`）。

## 1. 前提

| もの | 版・中身 |
|---|---|
| JDK | Java 25（Gradle の toolchain で 25 に固定。手元は Temurin 25.0.5） |
| Gradle | 同梱の Gradle Wrapper（`./gradlew`、Gradle 9.9.2）。別に入れる必要はありません |
| OS | macOS・Windows・Linux（CI は 3 つの OS で `./gradlew check`） |
| 通信 | 依存の取得のためにビルドの時だけ Maven Central へ接続します。ツールそのものは実行時に通信しません |

環境変数・設定ファイル・手元のサービスは要りません。

## 2. ビルドのコマンド

```bash
# すべての品質の関門（Spotless（フィクスチャのライセンスヘッダーを含む）・Error Prone・
# checkRuntimeDependencyAllowlist・checkNotice・test・bootJarTest・JaCoCo の行カバレッジ 80%）
./gradlew clean check

# 実行可能 JAR だけを作る
./gradlew bootJar          # → build/libs/feature-scale-analyzer-0.1.1.jar

# 版の確かめ（FR4）
./gradlew -q printVersion                                   # → 0.1.1
java -jar build/libs/feature-scale-analyzer-0.1.1.jar --version   # → fsa 0.1.1
```

Windows では `./gradlew` を `gradlew.bat` に読み替えます。

## 3. ビルドの確かめ

- `./gradlew clean check` が `BUILD SUCCESSFUL`（終了コード 0）。
- `build/test-results/test/` に 589 件、`build/test-results/bootJarTest/` に 10 件、失敗 0。
- `build/reports/jacoco/test/jacocoTestReport.xml` の LINE の割合が 80% 以上。
- `build/libs/feature-scale-analyzer-0.1.1.jar` ができ、`--version` が `fsa 0.1.1`。

## 4. このプロジェクト自身の計測（NFR1・NFR5 の確かめ。サンプルは書き換えない）

サンプル（`samples/self-analysis/`）を書き換えないよう、出力先は `build/` の下にします。

```bash
./gradlew bootJar
rm -rf build/self-analysis-cp && mkdir -p build/self-analysis-cp
(cd build/self-analysis-cp && unzip -q -j -o ../libs/feature-scale-analyzer-0.1.1.jar 'BOOT-INF/lib/*.jar')   # 36 本
java -jar build/libs/feature-scale-analyzer-0.1.1.jar analyze \
  --config samples/self-analysis/fsa.yaml --output-dir build/bt-self --verbose
grep -c 'Symbol resolution not configured' <ログ>     # → 0
```

サンプルとの比べ方：runId（`YYYYMMDDTHHMMSSZ-xxxxxxxx`）とリポジトリのルートの絶対パス（→ `<repo>`）を置き換えてから `result/` を `diff -r` します。`report.md`・`intermediate/run.json` は開始時刻と出力先（`outputDir` の値と出どころ `argument`／`config`）だけが違うのが正しい形です。

## 5. よくあるつまずき

| 症状 | 原因と対処 |
|---|---|
| 自己計測で依存 JAR が見つからない | `build/self-analysis-cp/` が `./gradlew clean` で消えています。4 の取り出しをやり直します |
| `build/perf/` がない | `./gradlew clean` で消えます。`performance-test-instructions.md` の 1 で取り直します |
| JaCoCo の確かめが失敗する | 行カバレッジが 80% を下回っています。下限は下げずにテストを足します |
| `spotlessCheck` が失敗する | `./gradlew spotlessApply` で整え、ヘッダーの抜けを直します（`samples/**` は対象の外） |
