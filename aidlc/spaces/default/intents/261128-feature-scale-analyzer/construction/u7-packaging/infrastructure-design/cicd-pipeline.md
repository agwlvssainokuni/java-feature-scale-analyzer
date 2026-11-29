# CI/CD Pipeline — u7-packaging（配布物の仕上げ）

上流の成果物：`construction/u7-packaging/nfr-design/security-design.md`（1〜3）、`construction/u7-packaging/nfr-requirements/security-requirements.md`、`construction/u7-packaging/infrastructure-design/infrastructure-specification.md`、`construction/u1-walking-skeleton/infrastructure-design/cicd-pipeline.md`（CI の全体）、team.md の Deployment。

## 1. `ci.yml` に足すもの（NFR6.6）

- 各 OS のジョブの `./gradlew check` の後に、JAR の起動の確かめを足す（`shell: bash`）：
  1. `./gradlew bootJar`
  2. `v=$(./gradlew -q printVersion | tr -d '\r')`
  3. `java -jar "build/libs/feature-scale-analyzer-$v.jar" --version` の出力に `$v` が含まれる
  4. `java -jar "build/libs/feature-scale-analyzer-$v.jar" --help` が終了コード 0
- `./gradlew check` には、この Unit で `checkNotice`・`bootJarTest`（JAR の中身）と `buildSrc` のテスト・Spotless が加わる（security-design 1）。
- 動くきっかけ・行列・権限（`contents: read`）・Actions の固定・成果物の保存・Linux の cloc は u1・u2 のとおり。

## 2. `release.yml`（新規。NFR6.8〜NFR6.10）

| ジョブ | needs | 動く場所 | 権限 | 中身 | 止まる条件 |
|---|---|---|---|---|---|
| verify | — | ubuntu-24.04 | `contents: read` | `actions/checkout`（`fetch-depth: 0`、`persist-credentials: false`）・`actions/setup-java`（Temurin 25）・`gradle/actions/setup-gradle`（ci.yml と同じ SHA）、タグのコミットが `origin/main` の履歴の上にある、`${GITHUB_REF_NAME#v}` = `./gradlew -q printVersion \| tr -d '\r'` | どちらかが違う |
| check | verify | 3 OS の行列 | `contents: read` | ci.yml と同じ手順（`./gradlew check` と JAR の起動の確かめ） | 失敗 |
| build | check | ubuntu-24.04 | `contents: read` | `./gradlew bootJar`、`sha256sum`、`actions/upload-artifact`（JAR と `.sha256`） | 失敗 |
| draft | build | ubuntu-24.04 | `contents: write` | チェックアウトしない。`actions/download-artifact`（upload-artifact と同じ v7 系の版をコミットの SHA で固定）、`gh api --paginate repos/$GH_REPO/releases` で同じタグの Release（下書きを含む）がないことを確かめ、`gh release create --draft --verify-tag` | 同じタグの Release がある、gh の失敗 |

- `needs` で verify → check → build → draft の順につなぎ、前のジョブが失敗したら後ろのジョブは動かない（3 OS の check が通らなければ下書きを作らない。NFR6.8）。
- `printVersion` は、この Unit の Code Generation で `build.gradle.kts` に足す。

- `on: push: tags: ['v[0-9]+.[0-9]+.[0-9]+']`。ワークフローの既定の権限は `contents: read`、draft のジョブだけ `contents: write`。
- 環境変数：draft のジョブに `GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}`・`GH_REPO: ${{ github.repository }}`。ほかの秘密の値は使わない。
- Actions はすべてコミットの SHA で固定する（u1 と同じ checkout・setup-java・setup-gradle、upload-artifact は u1 と同じもの、download-artifact は同じ系列の版を SHA で）。

## 3. リリースの手順（ご本人。README に書く）

1. main の CI が 3 OS で通っていることを確かめる。
2. `build.gradle.kts` の `version` をリリースの版にしたコミットを main に入れる（0.1.0 は u7 で入れる）。
3. `git tag v<版>` と `git push origin v<版>`。
4. リリースのワークフローが通ったら、Releases の下書きを開き、添付の JAR を落として `sha256sum -c` と `java -jar ... --version` を確かめ、本文を書いて公開する。
5. 次の開発のために、`version` を次の版（例：0.1.1-SNAPSHOT）にしたコミットを入れる。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR6.1・NFR6.2・NFR6.3・NFR6.4・NFR6.5・NFR6.7・NFR6.11 | 1（check に checkNotice と bootJarTest） |
| NFR6.6 | 1（JAR の起動の確かめ） |
| NFR6.8 | 2（verify・check・build・draft）、3 |
| NFR6.9 | 2（権限、draft はチェックアウトしない） |
| NFR6.10 | 2（draft の重複の確かめ） |
