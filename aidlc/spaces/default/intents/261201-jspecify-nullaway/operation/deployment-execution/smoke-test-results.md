# Smoke Test Results — JSpecify と NullAway の組み込み（v0.1.6）

上流：`deployment-execution-questions.md`（要約の確認済み）、`deployment-log.md`、`construction/build-and-test/test-results.md`、`operation/deployment-pipeline/cd-config.md`。

タグは AI の分ではない（Q1：C）ため、Releases の下書きと配布する JAR はまだない。代わりに、`main` の `893e429` で次を確かめた。

| 確かめ | 方法 | 結果 |
|---|---|---|
| 3 つの OS でのビルドとテスト | GitHub Actions の CI run 46924802134（`./gradlew check`） | ubuntu-24.04・macos-15・windows-2025 のすべてで成功 |
| NullAway が効いていること（カナリア） | 同じ run の check（`nullAwayCanary` を含む） | 3 OS すべてで成功（Windows・Linux での初めての実証は run 46923433552） |
| 依存の一覧の提出 | 同じ run の dependency-submission | 成功。Dependabot の開いている警告は 0 件 |
| 版 | 手元で `./gradlew bootJar` の後、`java -jar build/libs/feature-scale-analyzer-0.1.6.jar --version` | `fsa 0.1.6` |
| 配布する JAR の中身 | 手元の `bootJarTest`（CI の check にも含まれる） | 通過。NullAway は入っておらず、JSpecify 1.0.1 は今までどおり入っている |

下書きの JAR の確かめ（SHA-256、`--version`、JAR の中身）は、タグを付けた後にご本人が `cd-config.md` の手順 4 で行う。
