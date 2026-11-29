# Smoke Test Results — v0.1.4

上流：`deployment-log.md`、`operation/deployment-pipeline/deployment-strategy.md`。

タグを付けていない（ご本人の判断、Deployment Pipeline の Q1：C）ため、Releases の下書きの JAR は確かめていません。代わりに、配布するのと同じ形の JAR（`./gradlew bootJar` で作る `feature-scale-analyzer-0.1.4.jar`）の確かめを、Build and Test と CI の結果から記録します。

| 確かめ | 結果 | 出どころ |
|---|---|---|
| 起動と版 | `java -jar build/libs/feature-scale-analyzer-0.1.4.jar --version` が `fsa 0.1.4` | `construction/build-and-test/test-results.md` の 1 |
| JAR の中身 | `bootJarTest` が成功（同梱するライブラリが、許可した一覧と一致） | 同上 |
| 3 つのコマンド | mall＋apollo に対して `suggest-entrypoints`・`analyze`・`report` が終了コード 0 | 同上の 2・3 |
| 通信しないこと | 通信を禁じた sandbox の中で analyze が終了コード 0 | 同上の 4 |
| 3 OS での起動 | `ed7d0bc` の CI の check（3 OS）が成功 | run 46275942723 |
| 下書きの SHA-256・添付 | 未確認（タグを付けていないため） | — |
