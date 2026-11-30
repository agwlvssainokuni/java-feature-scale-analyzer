# Smoke Test Results — report --help の説明の修正と依存の更新（v0.1.5）

上流：`deployment-log.md`、`construction/build-and-test/test-results.md`、`operation/deployment-pipeline/cd-config.md`。

タグを付けていないため、Releases の下書きと配布する JAR はまだない。代わりに、`main` の `027de12` で次を確かめた。

| 確かめ | 方法 | 結果 |
|---|---|---|
| 3 つの OS でのビルドとテスト | GitHub Actions の CI run 46440839483（`./gradlew check`） | ubuntu-24.04・macos-15・windows-2025 のすべてで成功 |
| Windows での回帰のテスト | 同じ run の check（windows-2025） | 成功（1 回目の push で失敗したテストが通った） |
| 依存の一覧の提出 | 同じ run の dependency-submission | 成功。Dependabot の開いている警告は 0 件 |
| 版と説明の文 | 手元で `./gradlew bootJar` の後、`java -jar build/libs/feature-scale-analyzer-0.1.5.jar --version` と `report --help` | `fsa 0.1.5`。`--output-dir` の説明は「出力先（既定：--run-dir の親のディレクトリ）」 |
| 配布する JAR の中身 | 手元の `bootJarTest`（CI の check にも含まれる） | 通過。guava は `guava-33.8.0-jre.jar`、commons-lang3 は入っていない |

リリースするときは、`cd-config.md` の「あとでリリースするとき」の手順で、下書きの JAR の SHA-256 と `--version` を確かめる。

## 追記：v0.1.5 のリリースの確かめ

承認の後にタグ `v0.1.5` を付けてリリースした（`deployment-log.md` の追記）。公開の前に、Releases の下書きから JAR と `.sha256` を落として次を確かめた。

| 確かめ | 方法 | 結果 |
|---|---|---|
| リリースのワークフロー | release.yml の run 46442247947 | verify・3 OS の check・build・draft がすべて成功 |
| SHA-256 | `shasum -a 256 -c feature-scale-analyzer-0.1.5.jar.sha256` | 一致（`a2fe014f7aa1c5f6dd0cec71ffe0d1145b198824add08f9b592deecf63b8f3cf`） |
| 版 | `java -jar feature-scale-analyzer-0.1.5.jar --version` | `fsa 0.1.5` |
| 説明の文 | `java -jar feature-scale-analyzer-0.1.5.jar report --help` | `--output-dir` の説明は「出力先（既定：--run-dir の親のディレクトリ）」 |
| 同梱のライブラリ | JAR の一覧 | `BOOT-INF/lib/guava-33.8.0-jre.jar` が入っている |
