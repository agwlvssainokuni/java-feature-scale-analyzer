# Smoke Test Results — v0.1.2

上流：`deployment-log.md`、`operation/deployment-pipeline/deployment-strategy.md`。

タグを付けていない（ご本人の判断、Q1：C）ため、Releases の下書きの JAR の確かめはしていない。代わりに、配布するのと同じ形の JAR（`./gradlew bootJar` で作る `feature-scale-analyzer-0.1.2.jar`）の確かめを、Build and Test と CI の結果から記録する。

| 確かめ | 結果 | 出どころ |
|---|---|---|
| 起動と版 | `java -jar build/libs/feature-scale-analyzer-0.1.2.jar --version` が `fsa 0.1.2` | `construction/build-and-test/test-results.md` |
| JAR の中身 | `bootJarTest` 10 件が成功（guava 33.7.2-jre、許可した一覧と一致） | 同上 |
| 3 OS での起動 | `d787f4b` の CI の check（3 OS）で `--version`・`--help` が成功 | run 46248036890 |
| 下書きの SHA-256・添付 | 未確認（タグを付けていないため） | — |
