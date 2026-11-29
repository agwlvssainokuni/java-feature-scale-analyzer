# 依存

この記録が同梱物の一覧と、同梱物を管理する仕組みの持ち主です。ほかの記録はここを参照します。

## 部品の間の依存

`component-inventory.md` の各部品の「依存」と、`architecture.md` の図を参照してください（`ArchitectureRulesTest` が強制。循環はない）。構文木の受け渡し（`structure` → `callgraph`・`suggest` の `ParsedSources`）は `api-documentation.md` の「内部の契約」に書いています。

## 同梱する依存（runtimeClasspath、`gradle.lockfile` の時点）

`gradle.lockfile` が runtimeClasspath に固定する 40 の座標（うち `spring-boot-dependencies` と `jackson-bom` の 2 つは BOM で JAR がない）と、`bootLoader` の `spring-boot-loader:4.2.0`。JAR のある 38 と loader の計 39 が `gradle/runtime-dependency-allowlist.csv` に 1 行ずつあり、選んだライセンスは Apache-2.0・EPL-2.0・MIT のどれかです。intent guava-cve-fix で guava と error_prone_annotations の版が変わりました（座標の集合は同じ）。intent help-text-deps（0.1.4、コミット `eeabe9b`）で lockfile と一覧を読み直し、下の表と一致することを確かめました。

| 依存 | 版 | 入る経路 | 選んだライセンス |
|---|---|---|---|
| org.springframework.boot:spring-boot・-autoconfigure・-starter・-starter-logging | 4.2.0 | 直接（starter） | Apache-2.0 |
| org.springframework:spring-core・-beans・-context・-aop・-expression | 7.1.0 | Spring Boot | Apache-2.0 |
| io.micrometer:micrometer-commons・-observation | 1.18.0 | Spring | Apache-2.0 |
| commons-logging:commons-logging | 1.4.0 | Spring | Apache-2.0 |
| jakarta.annotation:jakarta.annotation-api | 3.0.0 | Spring Boot | EPL-2.0 |
| org.jspecify:jspecify | 1.0.1 | Spring・guava | Apache-2.0 |
| org.yaml:snakeyaml | 2.7 | Spring Boot | Apache-2.0 |
| ch.qos.logback:logback-classic・-core | 1.6.6 | starter-logging | EPL-2.0 |
| org.slf4j:slf4j-api・jul-to-slf4j | 2.0.20 | starter-logging | MIT |
| org.apache.logging.log4j:log4j-api・log4j-to-slf4j | 2.26.1 | starter-logging | Apache-2.0 |
| info.picocli:picocli・picocli-spring-boot-starter | 4.7.7 | 直接 | Apache-2.0 |
| com.github.javaparser:javaparser-core・javaparser-symbol-solver-core | 3.28.2 | 直接 | Apache-2.0（LGPL-3.0 との二重から選択） |
| **com.google.guava:guava** | **33.7.2-jre**（intent help-text-deps で 33.8.0-jre） | symbol-solver-core（推移的）。版は `build.gradle.kts` の constraints | Apache-2.0 |
| com.google.guava:failureaccess | 1.0.3 | guava | Apache-2.0 |
| com.google.guava:listenablefuture | 9999.0-empty-to-avoid-conflict-with-guava | guava | Apache-2.0 |
| **com.google.errorprone:error_prone_annotations** | **2.50.0**（intent help-text-deps で 2.52.0 の見込み） | guava | Apache-2.0 |
| com.google.j2objc:j2objc-annotations | 3.1 | guava | Apache-2.0 |
| org.checkerframework:checker-qual | 3.55.1 | symbol-solver-core（設計書 18.3 の表は「guava」と書く。どちらが正しいかは未確認） | MIT |
| org.javassist:javassist | 3.31.0-GA | symbol-solver-core | Apache-2.0（三重から選択） |
| tools.jackson.core:jackson-core・jackson-databind | 3.1.8 | 直接（databind） | Apache-2.0 |
| tools.jackson.dataformat:jackson-dataformat-yaml・-csv | 3.1.8 | 直接 | Apache-2.0 |
| tools.jackson:jackson-bom | 3.1.8 | Jackson | （BOM。JAR はない） |
| com.fasterxml.jackson.core:jackson-annotations | 2.21 | Jackson 3 | Apache-2.0 |
| org.snakeyaml:snakeyaml-engine | 3.0.1 | dataformat-yaml | Apache-2.0 |
| org.springframework.boot:spring-boot-loader | 4.2.0 | `bootLoader`（JAR の根。`BOOT-INF/lib` には入らない） | Apache-2.0 |

## guava の経路（intent guava-cve-fix で対策済み）

- 宣言：`build.gradle.kts` の `implementation(libs.javaparser.symbol.solver.core)`。guava は `gradle/libs.versions.toml` の `guava = "33.7.2-jre"` と、`dependencies { constraints { implementation(libs.guava) { because("GHSA-xxph-c9ww-hj94 の対策（同梱）") } } }` で版を上げる（JavaParser の宣言は変えない）。
- 対策の前は javaparser-parent 3.28.2 の `dependencyManagement` が 33.6.0-jre に決めていた。Spring Boot 4.2.0 の BOM は guava と error_prone_annotations を管理しない。
- guava を 33.7.2-jre に上げたことで error_prone_annotations が 2.47.0 から 2.50.0 になり、lockfile・許可した一覧・NOTICE の 3 か所を同じコミットでそろえた。`BootJarContentsTest` が同梱の guava が 33.7.2 以上であることを名指しで確かめる。
- 本体のコードは `com.google.common.*` を import しません。ArchUnit が `com.google.common.net..` と `com.google.common.io.Resources` の参照を禁じます（許可した一覧の guava の行の `networkCapable` の記録と対応）。
- ビルドの時だけの guava：Error Prone の注釈処理のパスに guava 33.8.0-jre があります（`.idea/compiler.xml` が Gradle から写したもの。intent guava-cve-fix の時点）。配布物には入りません。

## guava を 33.8.0-jre にするときに直す場所（intent help-text-deps の変更 (2)）

Dependabot の PR #3（guava 33.7.2-jre → 33.8.0-jre、推移的に error_prone_annotations 2.50.0 → 2.52.0）。同梱物の版は次の場所が同じでないと `./gradlew check` が失敗するので、同じ変更でそろえます。

| 場所 | 今（0.1.4） | 直し方 | 食い違うと失敗するもの |
|---|---|---|---|
| `gradle/libs.versions.toml:9` | `guava = "33.7.2-jre"` | 版を書き換える（8 行のコメントは「脆弱性が直った版へ上げる」のままでも誤りではない） | — |
| `gradle.lockfile` | `guava:33.7.2-jre`・`error_prone_annotations:2.50.0` | `./gradlew :dependencies --write-locks` で作り直す（手で書かない。設計書 18.5） | 依存のロック（解決そのもの） |
| `gradle/runtime-dependency-allowlist.csv:7`・`:9` | error_prone_annotations 2.50.0、guava 33.7.2-jre（`checkedAt` 2026-11-29） | 版と `checkedAt` を直す。ライセンスは新しい版の jar の `META-INF` と pom の `<licenses>` で確かめる（設計書 18.6.4） | `checkRuntimeDependencyAllowlist`、`generateNotice`、`bootJarTest` の `bootInfLibMatchesTheAllowlistWithoutTheLoaderRow` |
| `NOTICE:61-85` | 2 つの項目の見出しと `Source` に版 | `./gradlew generateNotice` の結果（`build/generated/notice/NOTICE`）を写す。新しい版の pom の `<name>`・`<url>` と jar の告知のファイルで `Name`・`Source`・`Copied files` の行も変わりうる | `checkNotice`、`bootJarTest` の `licenseNoticeAndLicenseTextsAreInMetaInf` |
| `docs/spec/{ja,en}/18-tech-stack.md:44`・`:66`・`:196`・`:197` | 33.7.2-jre・2.50.0 | 版を直す。196・197 行は「脆弱性の対策で最初の直った版 33.7.2-jre を選んだ」経緯と、今の版を書き分ける | —（文書） |

- 直さなくてよいもの：`BootJarContentsTest`（「33.7.2 以上」を確かめ、判定の関数のテストは `guava-33.8.0-jre.jar` を既に真としている）、`docs/spec/{ja,en}/19-development.md:321-322`・`20-release.md:124`（「33.7.2 以上」）、`build.gradle.kts` の `because`（脆弱性の対策という理由は変わらない）、README（guava の版を書かない）。
- 確かめること：lockfile の作り直しの差分で、error_prone_annotations のほかに推移的な依存（failureaccess・listenablefuture・j2objc-annotations・jspecify など）の版や座標が変わらないか。変われば一覧・NOTICE・設計書 18.3 の表（と 18.6.2 の「39 行」）も直す。
- 設計書 18.7 の方針（「直った最初の版へ上げる。より新しい版へは、Dependabot の知らせで別に上げる」）に沿った変更です。

## commons-lang3（ビルドの時だけ）

- `gradle.lockfile`（runtimeClasspath・bootLoader）に commons-lang3 はありません。したがって `BOOT-INF/lib` には入りません（`bootJarTest` が許可した一覧と一致することを確かめる）。
- 入り口は、ビルドスクリプトのクラスパス（Spring Boot の Gradle プラグインが commons-compress 経由で持ち込む）でした。intent guava-cve-fix で `build.gradle.kts` の `buildscript { dependencies { constraints { classpath(libs.commons.lang3) } } }` により 3.21.0（Spring Boot 4.2.0 の BOM と同じ版。GHSA-j288-q9x7-2f5v の対策）に上げました。
- ビルドスクリプトのクラスパスはロックしないので、版を上げるのに lockfile・一覧・NOTICE の直しは要りません。
- intent help-text-deps の変更 (3)（Dependabot の PR #4、3.21.0 → 3.22.0）：`gradle/libs.versions.toml:17` の版と、16 行のコメントの「Spring Boot の BOM の版にそろえる」を直す。設計書は `docs/spec/{ja,en}/18-tech-stack.md:113`（18.4 の表）・`:198`（「3.21.0（Spring Boot 4.2.0 の BOM と同じ版）」）と、`docs/spec/{ja,en}/19-development.md:53` の 3 か所ずつ。
- CI の `dependency-submission` ジョブはビルドの依存の一覧を GitHub の依存グラフへ送るため、ビルド時だけの依存も Dependabot alerts に出ます。

## 同梱物を管理する仕組み

| 仕組み | 場所 | 何を確かめるか |
|---|---|---|
| 依存のロック | `gradle.lockfile`（`configurations.runtimeClasspath` と `bootLoader` に `activateDependencyLocking()`、`build.gradle.kts:113-124`） | 推移的なものを含む版の固定。作り直しは `./gradlew :dependencies --write-locks`（lockfile の見出しのとおり）。テスト・Error Prone・プラグイン・ビルドスクリプトのクラスパス・buildSrc はロックしない |
| 版の当て方 | `build.gradle.kts` の `dependencies { constraints }`（51〜56 行、guava）と `buildscript { dependencies { constraints } }`（7〜15 行、commons-lang3） | 直接の依存の宣言を変えずに推移的な版を上げる。理由を `because` に書く |
| 許可した一覧 | `gradle/runtime-dependency-allowlist.csv`（列：module・version・license・chosenLicense・networkCapable・conditions・checkedAt） | `checkRuntimeDependencyAllowlist`（131〜174 行）：解決した依存がすべて一覧にあり、版が一致し、chosenLicense が空でない。一覧にあるが使っていない依存は警告だけ |
| NOTICE の生成 | `generateNotice`（252〜281 行）→ `build/generated/notice/NOTICE`（buildSrc の `NoticeBuilder`） | 一覧にない依存・一覧にあって解決されない依存・版の食い違い・許可していないライセンス・spring-boot-loader の版の食い違いで失敗。依存の pom の `<url>`／`<scm><url>`／Maven Central の座標を入手先に書く |
| NOTICE の一致 | `checkNotice`（315〜332 行） | リポジトリの `NOTICE` と生成した NOTICE のバイト列が一致（`.gitattributes` が NOTICE を LF に固定） |
| 告知のファイル | `collectThirdPartyLicenses` | 依存の jar の `META-INF/` の license / notice のファイル（1 つ 1 MB まで）とライセンスの本文を `META-INF/licenses/` へ |
| JAR の中身 | `bootJarTest`（`BootJarContentsTest`、タグ `bootJar`） | `BOOT-INF/lib` のファイル名の集合 = 一覧の `artifact-version.jar`（loader とスターターを除く）、`META-INF/NOTICE` = リポジトリの NOTICE、guava 33.7.2 以上、など |
| 更新の知らせ | `.github/dependabot.yml`（gradle・github-actions、週 1 回） | コメントに「配布物に含めるライブラリを上げるときは一覧と NOTICE を同じコミットで直す」 |

## ビルドの時とテストの時の依存

`technology-stack.md` の表を参照してください（Error Prone・Spotless・palantir-java-format・JaCoCo・commons-lang3・JUnit・AssertJ・ArchUnit・spring-boot-test）。どれも配布物には入らず、ライセンスの制約の対象外です（team.md の Code Style）。

## GitHub Actions の版（intent guava-cve-fix の変更）

- `release.yml` の `actions/download-artifact` を v8.0.2 に上げた（コミットの識別子で固定）。`actions/upload-artifact` は v8 が未公開のため、`ci.yml`・`release.yml` とも v7.0.2 のまま。
