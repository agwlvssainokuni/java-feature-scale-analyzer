# Performance Test Instructions — Feature Scale Analyzer（fsa）

performance-validation（4.6）はこの計画で SKIP のため、性能とメモリの目標はすべてこの段階で測る。
対象の目標：REQ/NFR1（約10万行を10分以内）、u3/NFR1.1〜NFR1.3、u5/NFR1.4〜NFR1.6、u6/NFR1、u1/NFR7.10・NFR7.11。
測り方は u3・u5 の `infrastructure-design/cicd-pipeline.md`（「約10万行の公開 OSS で、ご本人の PC で1回測る。`./gradlew check` と CI には入れない」）と、`inception/delivery-planning/external-dependency-map.md`（「見つからなければ規模の近い OSS を組み合わせて約10万行にする」）に従う。

## 1. 小さな性能のテスト（`./gradlew check` に入っているもの）

| テスト | 目標 | 中身 |
|---|---|---|
| `allocation.AllocationPerformanceTest` | u5/NFR1.4・NFR1.5 | 10,000 メソッド × 50 機能、200 機能に分かれるメソッド、分母の種類が 10,000 の CALL_COUNT が、正しく、30 秒以内（共有ランナーの差を見込んだ上限） |
| `callgraph.ResourceUsageTest` | u3/NFR1.2・NFR1.3 | 同じ型の名前・宣言の解決の回数が型と宣言の数を超えない。300 本の JAR でファイルを開いたままにしない |

```bash
./gradlew test --tests 'cherry.fsa.allocation.AllocationPerformanceTest' --tests 'cherry.fsa.callgraph.ResourceUsageTest'
```

## 2. 約10万行の公開 OSS での測定（この段階で1回行う）

### 2.1 入力

| もの | 中身 |
|---|---|
| 公開 OSS 1 | `macrozheng/mall`（Apache-2.0、Maven のマルチモジュール 7 個、Spring Boot）。コミット `dcaa93b3150352e5044708d7211b5bed0af4509f` |
| 公開 OSS 2 | `apolloconfig/apollo`（Apache-2.0、Maven のマルチモジュール 9 個、Spring Boot）。コミット `19ae732d53c9f1e577f27cb99f6f0d95e257147a` |
| まとめ方 | `build/perf/oss/pom.xml`（`<modules>` に mall と apollo を書いた集約の pom）。対象ルートは `build/perf/oss` |
| 大きさ | 既定（テストのコードを除く）で 1,044 ファイル・18,303 メソッド・142,971 行（code 103,064・comment 14,745・blank 25,162）。`--include-tests` では 1,301 ファイル・190,979 行 |
| エントリポイント定義 | `suggest-entrypoints` が出したひな形をそのまま使う（456 機能） |
| 依存 JAR | ツール自身の実行可能 JAR の `BOOT-INF/lib` の 36 本を `build/perf/cp` に取り出して `--classpath` に渡す（JarTypeSolver の読み込みとメモリを動かすため） |

```bash
mkdir -p build/perf/oss build/perf/cp
git clone --depth 1 https://github.com/macrozheng/mall.git build/perf/oss/mall
git clone --depth 1 https://github.com/apolloconfig/apollo.git build/perf/oss/apollo
# build/perf/oss/pom.xml（集約の pom）を置く
(cd build/perf/cp && unzip -q -j -o ../../libs/feature-scale-analyzer-0.1.0.jar 'BOOT-INF/lib/*.jar')
```

取得は検証の準備で、ツールの実行ではない。ツールそのものは通信を禁じた sandbox の中でも同じ結果で終わる（`security-test-instructions.md` の 3）。`build/` の下なので Git には入らず、`./gradlew clean` で消える。

### 2.2 動かし方

`build/perf/run-perf.sh` が次を順に動かす。どれも `java -Xmx4g`（16 GB の PC の JVM の既定の最大ヒープと同じ 4 GB）、`/usr/bin/time -l`（経過時間・最大の常駐メモリ）、`-Xlog:gc*`（ヒープ）、標準出力の各行に時刻を付ける。

```bash
./gradlew bootJar
bash build/perf/run-perf.sh
#   1. suggest-entrypoints --project-root build/perf/oss --output build/perf/results/entrypoints.yaml
#   2. analyze --project-root build/perf/oss --entrypoints .../entrypoints.yaml --classpath build/perf/cp --format jsonl,json,csv,md
#   3. report --run-dir <2 の実行のディレクトリ> --format jsonl,json,csv,md
#   4. analyze（2 と同じ）をもう一度
```

補足の測定（既定のヒープのまま・テストのコードも含める）：

```bash
java -jar build/libs/feature-scale-analyzer-0.1.0.jar analyze --project-root build/perf/oss \
  --entrypoints build/perf/results/entrypoints.yaml --classpath build/perf/cp --include-tests \
  --output-dir build/perf/results/out-tests --format jsonl,csv,md
```

### 2.3 読み方

- 全体の時間：`build/perf/results/<段階>.time` の `real`。
- ①②③の区間：`<段階>.stdout` の各行の時刻（`START` → ①の行 → ②の行 → ③の行）。②の行はグラフ作り（型の解決を含む）と到達の両方の終わりに出るため、u3/NFR1.1 の 2 つの上限は②の区間で判断する。
- ヒープ：`<段階>.gc.log` の GC の行の「前の値」の最大（G1、`Heap Max Capacity: 4G`）。
- 常駐メモリ：`<段階>.time` の `maximum resident set size`。
- 明細の件数：実行のディレクトリの `result/shares.jsonl` の行数（u5 の security-design 6 が記録を求めるもの）。

### 2.4 合否の基準（下げない）

| 目標 | 基準 |
|---|---|
| REQ/NFR1 | analyze 全体が 10 分以内 |
| u3/NFR1.1 | グラフ作り 6 分以内、到達 1 分以内 |
| u3/NFR1.2・u5/NFR1.6 | `-Xmx4g`（既定のヒープ）で OutOfMemoryError にならずに終わる |
| u5/NFR1.4 | 按分と全形式の出力（③の区間）が 1 分以内 |
| u5/NFR1.6 | report が 1 分以内 |
| u6/NFR1 | suggest-entrypoints が analyze より短く、5 分以内 |
| u1/NFR7.10・NFR7.11 | CI の各 OS で end-to-end のテスト1回が 30 秒以内、`./gradlew check` 全体が 10 分以内（CI の実行の記録で見る） |

## 3. 退行の見つけ方

- 小さな性能のテスト（1）は `./gradlew check` と 3 OS の CI で毎回動く。
- 公開 OSS での測定（2）は時間と取得がかかるため CI に入れない。リリースの前や、型の解決・按分・出力の作りを変えたときに、同じ入力（同じコミット）で 2.2 を動かし、この段階の値（`test-results.md` の 4）と比べる。10% を超えて遅くなっていれば原因を調べる。

## 4. この段階での結果

`test-results.md` の 4 を参照（analyze 12.30 秒、ヒープの最大 997 MB）。
