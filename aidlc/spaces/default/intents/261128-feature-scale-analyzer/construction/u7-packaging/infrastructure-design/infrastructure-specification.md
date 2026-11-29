# Infrastructure Specification — u7-packaging（配布物の仕上げ）

上流の成果物：`construction/u7-packaging/nfr-design/security-design.md`（1〜3）、`construction/u7-packaging/nfr-requirements/security-requirements.md`・`tech-stack-decisions.md`、`inception/units-generation/unit-of-work.md`（U7）、team.md の Deployment。

このツールはサーバーに置くものではなく、利用者の PC で手動で動かす CLI です。クラウドの資源・ネットワーク・データベースは持ちません（NFR5、project.md の Forbidden）。ここで決める「基盤」は、配布物の置き場所と、動かす環境だけです。

## 1. 配布物（NFR6.1〜NFR6.7・NFR6.11）

| 配布物 | 中身 | 置き場所 |
|---|---|---|
| `feature-scale-analyzer-<版>.jar` | 依存を同梱した実行可能 JAR（`BOOT-INF/classes`・`BOOT-INF/lib`・目録・Spring Boot の起動の部品・`META-INF/LICENSE`・`NOTICE`・`licenses/`） | GitHub の Releases（タグ `v<版>` の Release の添付） |
| `feature-scale-analyzer-<版>.jar.sha256` | JAR の SHA-256（`sha256sum -c` で確かめられる形） | 同じ Release の添付 |
| ソース | リポジトリ（Apache-2.0） | GitHub のリポジトリ（タグ `v<版>`） |

- 版は 0.1.0 から始め、セマンティックバージョニング（team.md）。公開済みの版とタグは使い回さない（NFR6.10）。
- Release の本文には、変更点・必要な Java の版（25）・SHA-256 の確かめ方を書く（ご本人が下書きを公開するときに書き足す）。

## 2. 動かす環境

| 項目 | 内容 |
|---|---|
| OS | macOS・Windows・Linux（3 OS の CI で `java -jar` の起動を確かめる。NFR6.6） |
| Java | Java 25 の実行環境（JRE / JDK）。利用者が用意する（JAR に Java は入れない） |
| メモリ | 約10万行で JVM の既定の最大ヒープ（16 GB の PC で約 4 GB）のまま（u3・u5 の NFR1.2・NFR1.6） |
| ネットワーク | 使わない（実行時に接続しない。NFR5） |
| 置き場所の権限 | 解析するリポジトリを読めること、出力先に書けること |

## 3. ビルドの環境

| 項目 | 内容 |
|---|---|
| CI | GitHub Actions（`ci.yml`：main への push と pull request、3 OS の `./gradlew check` と JAR の起動の確かめ） |
| リリース | GitHub Actions（`release.yml`：タグ `v*.*.*` の push。security-design 3） |
| ビルドの道具 | Gradle Wrapper 9.9.0、Java 25 の toolchain（u1） |
| 秘密の値 | GitHub が渡す `GITHUB_TOKEN` だけ（下書きのジョブだけ `contents: write`。NFR6.9） |

## 4. 戻し方

- 問題のある版が出たら、利用者は一つ前の版の JAR を使う（team.md）。公開した Release は消さず、本文に問題を書き、修正は新しいパッチの版で出す。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR6.1〜NFR6.5・NFR6.7・NFR6.11 | 1（JAR の中身） |
| NFR6.6 | 1・2（3 OS で起動） |
| NFR6.8〜NFR6.10 | 1・3（Releases、リリースのワークフロー、版を使い回さない） |
