# Performance Test Instructions — record のコンストラクタの辺の修正

対象の目標：`inception/requirements-analysis/requirements.md` の NFR4（公開 OSS の mall＋apollo、142,971 行の analyze で、経過時間とヒープの最大が、どちらも前回の 1.5 倍以内）。performance-validation（4.6）はこの計画で SKIP のため、この段階で測ります。テスト戦略は Minimal ですが、NFR4 はこの段階が持つ目標なので、この手順を作ります。

手順は前の作業の `aidlc/spaces/default/intents/261129-symbol-resolver-fix/construction/build-and-test/performance-test-instructions.md` をそのまま使います。測る機械と条件も同じにします（Apple M2・16 GB、Temurin 25、`-Xmx4g`、同じコミットの公開 OSS）。違うのは JAR の名前（`0.1.2`）と基準の値だけです。

## 1. 入力の準備（`build/` の下。Git には入らず、`./gradlew clean` で消える）

前の作業の `build/perf/` は `./gradlew clean` で消えていたため、同じコミットを取り直しました。

```bash
mkdir -p build/perf/oss build/perf/cp build/perf/results
git init -q build/perf/oss/mall   && git -C build/perf/oss/mall   remote add origin https://github.com/macrozheng/mall.git \
  && git -C build/perf/oss/mall   fetch -q --depth 1 origin dcaa93b3150352e5044708d7211b5bed0af4509f && git -C build/perf/oss/mall   checkout -q FETCH_HEAD
git init -q build/perf/oss/apollo && git -C build/perf/oss/apollo remote add origin https://github.com/apolloconfig/apollo.git \
  && git -C build/perf/oss/apollo fetch -q --depth 1 origin 19ae732d53c9f1e577f27cb99f6f0d95e257147a && git -C build/perf/oss/apollo checkout -q FETCH_HEAD
# build/perf/oss/pom.xml：<packaging>pom</packaging> と、<modules> に mall・apollo を書いた集約の pom
(cd build/perf/cp && unzip -q -j -o ../../libs/feature-scale-analyzer-0.1.2.jar 'BOOT-INF/lib/*.jar')   # 36 本
```

取得は確かめの準備で、ツールの実行ではありません。ツールそのものが通信しないことは `security-test-instructions.md` の 2 で確かめます。

## 2. 動かし方

`build/perf/run-perf.sh`（前の手順の書きぶりどおりに作り直したもの）が次を順に動かします。どれも次の条件で動かします。

- `java -Xmx4g`
- `/usr/bin/time -l -o <段階>.time`（`/usr/bin/time` の出力は java の標準エラーと分ける）
- `-Xlog:gc*:file=<段階>.gc.log`
- 標準出力の各行に時刻を付ける（`<段階>.stdout`）。java の標準エラーは `<段階>.stderr` に書く

```bash
./gradlew bootJar
bash build/perf/run-perf.sh
#   suggest  : suggest-entrypoints --project-root build/perf/oss --output build/perf/results/entrypoints.yaml
#   analyze1 : analyze --project-root build/perf/oss --entrypoints .../entrypoints.yaml --classpath build/perf/cp --output-dir build/perf/results/out1 --format jsonl,json,csv,md
#   report   : report --run-dir <analyze1 の実行のディレクトリ> --format jsonl,json,csv,md
#   analyze2 : analyze1 と同じ（出力先は out2）
```

外部の呼び出しの数は出力のファイルにないため、時間を測らない別の 1 回を `--verbose` で動かし、ログの `call graph:` の行から取ります。

```bash
java -Xmx4g -jar build/libs/feature-scale-analyzer-0.1.2.jar analyze --project-root build/perf/oss \
  --entrypoints build/perf/results/entrypoints.yaml --classpath build/perf/cp \
  --output-dir build/perf/results/out-verbose --format jsonl --verbose
```

## 3. 読み方

- 経過時間：`build/perf/results/<段階>.time` の `real`。
- ヒープの最大：`<段階>.gc.log` の GC の行の「前の値」（`NNNNM->...`）の最大。前の作業と同じ読み方です。
- 常駐メモリ：`<段階>.time` の `maximum resident set size`（参考）。
- 区間：`<段階>.stdout` の時刻つきの行（①②③）。
- 未解決の呼び出し：実行のディレクトリの `intermediate/unresolved.jsonl` を理由（`reason`）ごとに数えます。前回の値（0.1.1、5,073 件）と比べます。`intermediate/diagnostics.jsonl` に `unmapped source constructor` を含むものの件数も数えます。

## 4. 合否の基準（下げない）

前回（0.1.1、`261129-symbol-resolver-fix` の Build and Test）の analyze1 の値が基準のもとです。

| 目標 | 基準 |
|---|---|
| NFR4-a | analyze の経過時間が前回の 1.5 倍以内：11.89 秒 × 1.5 = **17.84 秒以内** |
| NFR4-b | ヒープの最大が前回の 1.5 倍以内：943 MB × 1.5 = **1,415 MB 以内** |
| NFR4-c | analyze が 10 分以内（元の目標。a を満たせば満たす） |

analyze は 2 回（analyze1・analyze2）測り、どちらも基準の内側であることを見ます。基準を超えたときは、もう 1 回測ってぶれかどうかを見ます。2 回とも超えれば原因を調べ、ご本人に判断を求めます（基準は下げない）。

## 5. 結果

`test-results.md` の 4 を参照してください。
