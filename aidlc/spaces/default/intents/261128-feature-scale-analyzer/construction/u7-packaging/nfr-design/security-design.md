# Security Design — u7-packaging（配布物の仕上げ）

上流の成果物：`construction/u7-packaging/nfr-requirements/security-requirements.md`（NFR6.1〜NFR6.11）・`tech-stack-decisions.md`・`nfr-requirements-questions.md`（Q1〜Q3）、`inception/units-generation/unit-of-work.md`（U7）、team.md の Deployment、`gradle/runtime-dependency-allowlist.csv`。packaging の Unit なので、論理構成の文書は作らず、Gradle のタスクとワークフローの作りをここに書きます。

## 1. Gradle のタスク（`build.gradle.kts`。NFR6.1〜NFR6.7・NFR6.11）

| タスク | 入力 | 出力 | 中身 |
|---|---|---|---|
| `printVersion` | `project.version` | 標準出力 | 版だけを1行で出す（CI とリリースが使う） |
| `generateNotice` | 許可した一覧、`runtimeClasspath` と `spring-boot-loader` の解決結果（各依存の pom） | `build/generated/notice/NOTICE` | ツール自身の告知の後に、依存を `group:artifact` の辞書順に「名前・版・選んだライセンス・入手先（pom の `<url>`、なければ `<scm><url>`、なければ Maven Central の座標）」を並べる。MIT の依存は著作権の表示（NFR6.4 の順）。UTF-8・LF（`"\n"` を明示）。一覧にない依存、一覧にあって解決されない依存、許可していないライセンス（Apache-2.0・EPL-2.0・MIT の外）、spring-boot-loader の版の食い違いで失敗する |
| `collectThirdPartyLicenses` | 同じ解決結果の jar | `build/generated/licenses/META-INF/licenses/` | 各 jar の `META-INF/` の下で、ファイルの名前に `license` か `notice` を大文字小文字を区別せずに含む項目を、`<group>/<artifact>/<元の相対パス>` に写す。`gradle/licenses/*.txt`（Apache-2.0・EPL-2.0・MIT の本文）を直下に写す。どれもない依存の名前を、NOTICE の生成に渡す |
| `checkNotice` | `build/generated/notice/NOTICE` とリポジトリの `NOTICE` | — | バイト列で比べ、違えば「`./gradlew generateNotice` の結果を NOTICE に写してください」と示して失敗する。`check` に含める |
| `bootJar`（設定） | — | `build/libs/feature-scale-analyzer-<版>.jar` | `archiveFileName` を決め、`from(LICENSE, generateNotice の出力)` を `META-INF/` に、`collectThirdPartyLicenses` の出力を足す。素の `jar` タスクは無効にする |
| `verifyBootJarContents`（テストとして） | `bootJar` の出力 | — | JAR の全項目が NFR6.7 の5つの場所だけ、`BOOT-INF/lib` が一覧と一致、`META-INF/LICENSE`・`NOTICE`・`licenses/Apache-2.0.txt` などがあり、spring-core の `notice.txt` が写されていることを確かめる。`check` に含める |

- 依存の解決結果は Gradle の `ResolvedArtifactResult` で取り、ファイルのパスは名前の辞書順に処理する（結果が並びに左右されない）。
- jar の中の読み込みは `java.util.zip.ZipFile` で行い、告知のファイルの大きさは 1 MB まで（超えれば失敗。ビルドの時だけなので、大きな値は要らない）。
- `.gitattributes` に `NOTICE text eol=lf` を足す。

## 2. 版（NFR6.6）

- `build.gradle.kts` の `version` を `0.1.0` にする。`fsa-version.properties` は u1 のとおりビルドの版から作る。
- `ci.yml` の各 OS のジョブに、`./gradlew check` の後で次の手順を足す：`./gradlew bootJar`、`v=$(./gradlew -q printVersion)`、`java -jar build/libs/feature-scale-analyzer-$v.jar --version` の出力に `$v` が含まれる、`--help` が終了コード 0。Windows は bash の shell で同じ手順を動かす（`shell: bash`）。

## 3. リリースのワークフロー（`.github/workflows/release.yml`。NFR6.8〜NFR6.10）

```yaml
on:
  push:
    tags: ['v[0-9]+.[0-9]+.[0-9]+']
permissions:
  contents: read
jobs:
  verify:      # ubuntu-24.04：タグが main の履歴の上にあり、タグの版 = printVersion、同じタグの Release がまだない
  check:       # needs: verify。3 OS の行列で ./gradlew check（ci.yml と同じ手順）
  build:       # needs: check。ubuntu-24.04 だけで bootJar と sha256sum、actions/upload-artifact
  draft:       # needs: build。permissions: contents: write。actions/download-artifact の後、gh release create --draft --verify-tag
```

- `verify` の確かめ：`git fetch origin main` の後、`git merge-base --is-ancestor "$GITHUB_SHA" origin/main`。`${GITHUB_REF_NAME#v}` と `printVersion` の一致。`gh release view "$GITHUB_REF_NAME"` が見つかれば失敗（同じタグの下書きや公開済みを上書きしない）。
- `draft` のジョブはソースをチェックアウトせず、Gradle もキャッシュも使わない。成果物（JAR と `.sha256`）を受け取って `gh release create "$GITHUB_REF_NAME" --draft --verify-tag --title "$GITHUB_REF_NAME" <JAR> <sha256>` を動かすだけ。`GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}`。
- Actions はすべてコミットの SHA で固定する（u1 と同じ版の checkout・setup-java・setup-gradle、upload-artifact・download-artifact）。
- SHA-256 のファイルは `sha256sum <JAR の名前> > <JAR の名前>.sha256`（JAR と同じディレクトリで作り、ファイル名だけを含める。利用者が `sha256sum -c` で確かめられる）。

## 要件との対応

| 要件 | 設計 |
|---|---|
| NFR6.1 | 1 の bootJar（LICENSE・NOTICE を META-INF へ） |
| NFR6.2 | 1 の generateNotice・checkNotice |
| NFR6.3 | 1 の collectThirdPartyLicenses |
| NFR6.4 | 1 の generateNotice（MIT の著作権の表示）・collectThirdPartyLicenses（本文） |
| NFR6.5 | 1 の generateNotice（許可していないライセンスで失敗） |
| NFR6.6 | 2 |
| NFR6.7 | 1 の verifyBootJarContents |
| NFR6.8 | 3 の verify・check・build・draft |
| NFR6.9 | 3 の権限と draft のジョブ |
| NFR6.10 | 3 の verify（同じタグの Release がまだない） |
| NFR6.11 | 1 の generateNotice（spring-boot-loader の版）・verifyBootJarContents |
