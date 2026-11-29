# Build Instructions — record のコンストラクタの辺の修正（v0.1.2）

対象：`main` の `90a04ac`（push 済み）。版 `0.1.2`。この作業で新しい同梱のライブラリやビルドの道具は足していません（`construction/code-generation/code-summary.md`）。

## 1. 前提

| もの | 版・中身 |
|---|---|
| JDK | Java 25。Gradle の toolchain で 25 に固定しています。手元は Temurin 25.0.5 です |
| Gradle | 同梱の Gradle Wrapper（`./gradlew`、Gradle 9.9.2）。別に入れる必要はありません |
| OS | macOS・Windows・Linux。CI は 3 つの OS で `./gradlew check` を実行します |
| 通信 | ビルドの時だけ、依存の取得のために Maven Central へ接続します。ツールそのものは実行時に通信しません |

環境変数・設定ファイル・手元のサービスは要りません。

## 2. ビルドのコマンド

```bash
# すべての品質の関門
#   Spotless（フィクスチャのライセンスヘッダーを含む）・Error Prone・checkRuntimeDependencyAllowlist・
#   checkNotice・test・bootJarTest・JaCoCo の行カバレッジ 80%
./gradlew clean check

# 実行可能 JAR だけを作る
./gradlew bootJar          # → build/libs/feature-scale-analyzer-0.1.2.jar

# 版の確かめ（FR6）
./gradlew -q printVersion                                         # → 0.1.2
java -jar build/libs/feature-scale-analyzer-0.1.2.jar --version   # → fsa 0.1.2
```

Windows では `./gradlew` を `gradlew.bat` に読み替えます。

## 3. ビルドの確かめ

- `./gradlew clean check` が `BUILD SUCCESSFUL`（終了コード 0）になる。
- `build/test-results/test/` に 601 件、`build/test-results/bootJarTest/` に 10 件あり、失敗が 0 件。
- `build/reports/jacoco/test/jacocoTestReport.xml` の LINE の割合が 80% 以上。
- `build/libs/feature-scale-analyzer-0.1.2.jar` ができ、`--version` が `fsa 0.1.2` を出す。

## 4. このプロジェクト自身の計測（NFR1・NFR5 の確かめ。サンプルは書き換えない）

サンプル（`samples/self-analysis/`）を書き換えないよう、出力先は `build/` の下にします。

```bash
./gradlew bootJar
rm -rf build/self-analysis-cp && mkdir -p build/self-analysis-cp
(cd build/self-analysis-cp && unzip -q -j -o ../libs/feature-scale-analyzer-0.1.2.jar 'BOOT-INF/lib/*.jar')   # 36 本
java -jar build/libs/feature-scale-analyzer-0.1.2.jar analyze \
  --config samples/self-analysis/fsa.yaml --output-dir build/bt-self --verbose
```

### 4.1 NFR1 の 4 つの基準の確かめ方

| 基準 | 確かめ方 |
|---|---|
| (1) ソースの中で `new` されている compact constructor のすべてに辺がある | `build/nfr1-check/Nfr1Check.java`（作業用。JavaParser でソースの record と `new` を集め、`intermediate/methods.jsonl` と `callsites.jsonl` と突き合わせる）を `java -cp 'build/self-analysis-cp/*' build/nfr1-check/Nfr1Check.java . <実行のディレクトリ>/intermediate` で動かす。`IntermediateData$UnparsedFile` は、ご本人の判断（案 A）で、別の原因による見える未解決として扱う |
| (2) `NOT_IN_SOURCE(unmapped source constructor` の未解決が 0 件 | `grep -c 'unmapped source constructor' <実行のディレクトリ>/intermediate/diagnostics.jsonl` が 0 |
| (3) UNREACHED の code が 1,130.44 行以下（1,630.44 − 500） | `result/buckets.csv` の UNREACHED の `codeDisplay` |
| (4) サンプルの README にその 0 件が書かれている | `samples/self-analysis/README.md` の「record のコンストラクタの辺の不具合を直す前（0.1.1）と後（0.1.2）」と、未解決の内訳の表 |

### 4.2 サンプルとの比べ方（NFR5）

runId（`YYYYMMDDTHHMMSSZ-xxxxxxxx`）とリポジトリのルートの絶対パス（→ `<repo>`）を置き換えてから、`result/` を `diff -r` で比べます。`report.md` と `intermediate/run.json` は、開始時刻と出力先（`outputDir` の値と、出どころ `argument`／`config`）だけが違うのが正しい形です。

## 5. よくあるつまずき

| 症状 | 原因と対処 |
|---|---|
| 自己計測で依存 JAR が見つからない | `build/self-analysis-cp/` が `./gradlew clean` で消えています。4 の取り出しをやり直します |
| `build/perf/` がない | `./gradlew clean` で消えます。`performance-test-instructions.md` の 1 で取り直します |
| JaCoCo の確かめが失敗する | 行カバレッジが 80% を下回っています。下限は下げずにテストを足します |
| `spotlessCheck` が失敗する | `./gradlew spotlessApply` で整え、ライセンスヘッダーの抜けを直します（`samples/**` は対象の外です） |
| `report` を動かすと `out1/` に実行のディレクトリが 2 つできる | `report` は新しい実行のディレクトリに書くためです。analyze の結果は先にできた方です |
