# Tech Stack Decisions — u7-packaging（配布物の仕上げ）

上流の成果物：`inception/units-generation/unit-of-work.md`（U7）、`inception/requirements-analysis/requirements.md`（NFR6）、team.md の Deployment、`gradle/runtime-dependency-allowlist.csv`。回答は `nfr-requirements-questions.md`（Q1〜Q3）。

## 決定

| 対象 | 決定 | 理由 | 採らなかった案 |
|---|---|---|---|
| 実行可能 JAR（NFR6.6） | Spring Boot の Gradle プラグインの `bootJar`（u1 で導入済み）。名前は `feature-scale-analyzer-<版>.jar`、`jar`（素の JAR）は作らない | 依存を同梱した1つの JAR を `java -jar` で起動できる（team.md） | shadow などのプラグイン（依存が増える） |
| NOTICE とライセンスの本文（Q1、NFR6.2〜NFR6.5） | `build.gradle.kts` の自前のタスク（`generateNotice`・`collectThirdPartyLicenses`・`checkNotice`）。許可した一覧と、`runtimeClasspath` の解決結果（jar と pom）から作る。外部のプラグインを使わない | Q1 で A。一覧を1か所に保ち、依存を足したときに表記を直し忘れない。ビルドだけの道具を増やさない | 外部のライセンスのプラグイン、手で書く NOTICE |
| リリース（Q3、NFR6.8〜NFR6.10） | GitHub Actions のワークフロー `.github/workflows/release.yml`（`push: tags: ['v*.*.*']`）。3 OS の check、JAR と SHA-256 の作成、`gh release create --draft`（GitHub の CLI。ランナーに入っているもの） | Q3 で A。手で作るときの取り違えを防ぎ、公開の判断はご本人に残す | すべて手で、公開まで自動 |
| 起動の確かめ（NFR6.6） | `ci.yml` の各 OS のジョブに、`./gradlew bootJar` の後で `java -jar ... --version` と `--help` を動かし、版を `./gradlew -q printVersion`（`build.gradle.kts` に足すタスク）と比べる手順を足す | 3 OS で JAR が起動することを毎回確かめる | 手で確かめる |
| 起動の部品（NFR6.11） | `org.springframework.boot:spring-boot-loader`（Spring Boot と同じ版）を許可した一覧に足す。版の一致を check で確かめる | JAR の根に入る再配布のコードも一覧と NOTICE に載せる | 一覧に載せない |
| 版 | `build.gradle.kts` の `version` を `0.1.0` にする。リリースのワークフローでは、タグから取った版と `./gradlew properties` の版が一致することを確かめる | タグとビルドの版の食い違いを防ぐ | タグから版を自動で決める（手元のビルドと版がずれる） |

## 依存の変更

- なし（配布物に含める依存は増えない）。ビルドだけの道具も増えない（GitHub の CLI はランナーに入っているもの）。
