# Performance Test Instructions — 暗黙の close() と抽象メソッドの宣言の修正

対象の目標：`inception/requirements-analysis/requirements.md` の NFR4（公開 OSS の mall＋apollo の analyze で、経過時間とヒープの最大が、どちらも前回の 1.5 倍以内）。

手順は前の作業の `aidlc/spaces/default/intents/261129-enum-ctor-cleanup/construction/build-and-test/performance-test-instructions.md` をそのまま使います。測る機械と条件も同じです（Apple M2・16 GB、Temurin 25、`-Xmx4g`、同じコミットの公開 OSS）。違うのは JAR の名前（`0.1.4`）と基準の値だけです。

## 1. 入力の準備（`build/` の下。Git には入らず、`./gradlew clean` で消える）

```bash
mkdir -p build/perf/oss build/perf/cp build/perf/results
git init -q build/perf/oss/mall   && git -C build/perf/oss/mall   remote add origin https://github.com/macrozheng/mall.git \
  && git -C build/perf/oss/mall   fetch -q --depth 1 origin dcaa93b3150352e5044708d7211b5bed0af4509f && git -C build/perf/oss/mall   checkout -q FETCH_HEAD
git init -q build/perf/oss/apollo && git -C build/perf/oss/apollo remote add origin https://github.com/apolloconfig/apollo.git \
  && git -C build/perf/oss/apollo fetch -q --depth 1 origin 19ae732d53c9f1e577f27cb99f6f0d95e257147a && git -C build/perf/oss/apollo checkout -q FETCH_HEAD
# build/perf/oss/pom.xml：<packaging>pom</packaging> と、<modules> に mall・apollo を書いた集約の pom
(cd build/perf/cp && unzip -q -j -o ../../libs/feature-scale-analyzer-0.1.4.jar 'BOOT-INF/lib/*.jar')   # 36 本
```

取得は確かめの準備で、ツールの実行ではありません。ツールそのものが通信しないことは `security-test-instructions.md` の 2 で確かめます。

## 2. 動かし方

`build/perf/run-perf.sh` が suggest・analyze1・report・analyze2 を順に動かします。どれも `java -Xmx4g`、`/usr/bin/time -l -o <段階>.time`、`-Xlog:gc*:file=<段階>.gc.log` で動かします。

```bash
./gradlew bootJar
bash build/perf/run-perf.sh
```

## 3. 読み方

- 経過時間：`<段階>.time` の `real`。
- ヒープの最大：`<段階>.gc.log` の GC の行の「前の値」（`NNNNM->...`）の最大。前の作業と同じ読み方です。
- 未解決の呼び出し：analyze1 の `intermediate/unresolved.jsonl` を理由ごとに数え、0.1.3 の値（5,073 件）と比べます。呼び出し箇所の数（0.1.3 は 18,397）も記録します（①②で増える）。

## 4. 合否の基準（下げない）

前回（0.1.3、`261129-enum-ctor-cleanup` の Build and Test）の analyze の最大値（10.64 秒・1,013 MB）が基準のもとです（requirements.md の NFR4）。

| 目標 | 基準 |
|---|---|
| NFR4-a | analyze の経過時間が前回の 1.5 倍以内：10.64 秒 × 1.5 = **15.96 秒以内** |
| NFR4-b | ヒープの最大が前回の 1.5 倍以内：1,013 MB × 1.5 = **1,520 MB 以内** |

基準を超えたときは、もう 2 回測ってぶれかどうかを見ます。2 回とも超えれば原因を調べ、ご本人に判断を求めます（基準は下げない）。

## 5. 結果

`test-results.md` の 3 を参照してください。
