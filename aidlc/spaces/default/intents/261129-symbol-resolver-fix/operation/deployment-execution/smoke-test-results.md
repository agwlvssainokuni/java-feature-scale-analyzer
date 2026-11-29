# Smoke Test Results — v0.1.1 の下書き

上流：`deployment-log.md`、`operation/deployment-pipeline/deployment-strategy.md`（成功の判断）。

下書きの添付を `gh release download v0.1.1` で `build/release-check-011/` に落として確かめた（2026-11-29、macOS、Temurin 25）。

| 確かめ | 期待 | 実際 | 判定 |
|---|---|---|---|
| SHA-256 | `sha256sum -c` が OK | `feature-scale-analyzer-0.1.1.jar: OK`（`0076b07b11fbc6a5a970d96af456ff27a86ac389d51196da5a63d8687d5c7f52`） | 合格 |
| 起動と版 | `java -jar … --version` が `fsa 0.1.1` | `fsa 0.1.1` | 合格 |
| guava の版 | `BOOT-INF/lib/guava-33.7.2-jre.jar` だけ | `guava-33.7.2-jre.jar` | 合格 |
| commons-lang3 | 配布物にない | ない | 合格 |
| 配布の流れ | release.yml の 4 つのジョブが成功し、下書きに JAR と `.sha256` が付く | run 46239962489 がすべて success、添付 2 つ | 合格 |

3 OS での `--version`・`--help` の起動は、release.yml の check のジョブ（3 OS）で確かめ済み。型の解決の修正そのものの確かめ（自己計測・公開 OSS）は Build and Test の `test-results.md` にある。
