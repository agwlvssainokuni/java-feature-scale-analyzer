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

- 依存の解決結果は Gradle の `ResolvedArtifactResult` で取り、ファイルのパスは名前の辞書順に処理する（結果が並びに左右されない）。spring-boot-loader は、専用の設定 `bootLoader`（`org.springframework.boot:spring-boot-loader:<Spring Boot の版>`、依存のロックの対象）で解決する。
- pom は、その依存自身の pom だけを読む（親の pom はたどらない）。`<url>`・`<scm><url>`・`<organization><name>`・`<developers>` が自身の pom になければ、入手先は Maven Central の座標、MIT の著作権の表示は NFR6.4 の「元の配布物を参照」にする（親をたどると、親の組織の名前が子の著作者として出てしまうため）。
- 告知のファイルの一致の規則：jar の項目のうち、ディレクトリでなく、パスが `META-INF/` で始まり、`META-INF/versions/` で始まらず、`.class` で終わらず、最後のパスの区切りの後のファイル名を小文字にしたものが `license` か `notice` を含むもの。
- jar の中の読み込みは `java.util.zip.ZipFile` で行い、告知のファイルの大きさは 1 MB まで（超えれば失敗。ビルドの時だけなので、大きな値は要らない）。
- `.gitattributes` に `NOTICE text eol=lf` を足す。

### 試せる作り（NFR6.2・NFR6.5・NFR6.7 の確かめ方）

- NOTICE の組み立て・許可したライセンスの確かめ・告知のファイルの一致の規則・MIT の著作権の表示の決め方は、`buildSrc/src/main/kotlin/` の Kotlin の関数（Gradle の型に依存しない純粋な関数：一覧の行と、解決した依存の情報（座標・pom の内容・jar の項目の名前）を受け取り、NOTICE の文字列や写す項目の一覧を返す）に置く。`build.gradle.kts` のタスクは、Gradle から情報を集めてこの関数を呼ぶだけにする。
- `buildSrc/src/test/kotlin/` に JUnit のテストを置き、一覧の行を1つ変えたとき・GPL の行があるとき・一覧にない依存があるとき・告知のファイルの名前のいろいろな形（`license.txt`・`NOTICE.md`・`FastDoubleParser-LICENSE`・`META-INF/versions/9/LICENSE`・`License.class`）の結果を確かめる（buildSrc のテストはビルドのたびに動く）。
- `verifyBootJarContents` は、`src/test/java` の JUnit のテスト（`BootJarContentsTest`、タグ `bootJar`）として書き、ふだんの `test` からはタグで外す。別の `Test` のタスク `bootJarTest`（`useJUnitPlatform { includeTags("bootJar") }`、`dependsOn(tasks.bootJar)`、`systemProperty("fsa.bootJar", <bootJar の出力のパス>)`）で動かし、`check` に含める。一覧がずれて `generateNotice` が失敗しても、ふだんの `test` は動く。
- `BOOT-INF/lib` との比べ方：許可した一覧のうち `org.springframework.boot:spring-boot-loader` の行は、`BOOT-INF/lib` ではなく JAR の根の `org/springframework/boot/loader/**` に対応させる（`BOOT-INF/lib` の一覧と比べるのは、この行を除いた残り）。loader の行は、この Unit の Code Generation で一覧に足す。
- `buildSrc` の設定：`buildSrc/build.gradle.kts`（`kotlin-dsl` のプラグイン）。テストの依存（JUnit・AssertJ）の版は、本体の `gradle/libs.versions.toml` を `buildSrc/settings.gradle.kts` の `versionCatalogs` で読み込んで使う（版の置き場を1つに保つ）。`buildSrc` の `.kt` にも Apache-2.0 のライセンスヘッダーを付け、`buildSrc` に Spotless（`kotlin` の `licenseHeaderFile`。整形は ktlint を使わずヘッダーだけ）を設定して、抜けを `check` で見つける。

## 2. 版（NFR6.6）

- `build.gradle.kts` の `version` を `0.1.0` にする。`fsa-version.properties` は u1 のとおりビルドの版から作る。
- `ci.yml` の各 OS のジョブに、`./gradlew check` の後で次の手順を足す：`./gradlew bootJar`、`v=$(./gradlew -q printVersion | tr -d '\r')`（Windows の CR を除く）、`java -jar build/libs/feature-scale-analyzer-$v.jar --version` の出力に `$v` が含まれる、`--help` が終了コード 0。Windows は bash の shell で同じ手順を動かす（`shell: bash`）。

## 3. リリースのワークフロー（`.github/workflows/release.yml`。NFR6.8〜NFR6.10）

```yaml
on:
  push:
    tags: ['v[0-9]+.[0-9]+.[0-9]+']
permissions:
  contents: read
jobs:
  verify:      # ubuntu-24.04：タグが main の履歴の上にあり、タグの版 = printVersion
  check:       # needs: verify。3 OS の行列で ./gradlew check（ci.yml と同じ手順）
  build:       # needs: check。ubuntu-24.04 だけで bootJar と sha256sum、actions/upload-artifact
  draft:       # needs: build。permissions: contents: write。同じタグの Release がないことを確かめ、actions/download-artifact の後、gh release create --draft --verify-tag
```

- `verify` の確かめ：`actions/checkout` を `fetch-depth: 0` で（main の履歴とタグを取る）。`git fetch origin main` の後、`git merge-base --is-ancestor "$GITHUB_SHA" origin/main`。`${GITHUB_REF_NAME#v}` と `./gradlew -q printVersion | tr -d '\r'` の一致。
- `draft` のジョブはソースをチェックアウトせず、Gradle もキャッシュも使わない。環境変数は `GH_TOKEN: ${{ secrets.GITHUB_TOKEN }}` と `GH_REPO: ${{ github.repository }}`（リポジトリのない作業ディレクトリで gh を動かすため）。シェルは `bash -euo pipefail`。
  1. 同じタグの Release（下書きを含む）がないことを確かめる：`gh api --paginate "repos/$GH_REPO/releases" --jq '.[].tag_name'` で一覧を取り（`contents: write` のトークンなので下書きも返る。`gh release view` はタグで引くので下書きを見つけないことがあり使わない）、`$GITHUB_REF_NAME` と完全に一致する行があれば失敗。`gh api` の失敗（ネットワーク・権限）は `-e` と `pipefail` でそのままジョブの失敗になり、黙って通らない。
  2. 成果物（JAR と `.sha256`）を受け取り、`gh release create "$GITHUB_REF_NAME" --draft --verify-tag --title "$GITHUB_REF_NAME" <JAR> <sha256>` を動かす。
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
| NFR6.10 | 3 の draft の 1（同じタグの Release がまだない） |
| NFR6.11 | 1 の generateNotice（spring-boot-loader の版）・verifyBootJarContents |
