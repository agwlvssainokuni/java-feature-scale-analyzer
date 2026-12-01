# 依存

この記録が同梱物の一覧と、同梱物を管理する仕組みの持ち主です。ほかの記録はここを参照します。

## 部品の間の依存

`component-inventory.md` の各部品の「依存」と、`architecture.md` の図を参照してください（`ArchitectureRulesTest` が強制。循環はない）。構文木の受け渡し（`structure` → `callgraph`・`suggest` の `ParsedSources`）は `api-documentation.md` の「内部の契約」に書いています。

## 同梱する依存（runtimeClasspath、`gradle.lockfile` の時点）

`gradle.lockfile` が runtimeClasspath に固定する 40 の座標（うち `spring-boot-dependencies` と `jackson-bom` の 2 つは BOM で JAR がない）と、`bootLoader` の `spring-boot-loader:4.2.0`。JAR のある 38 と loader の計 39 が `gradle/runtime-dependency-allowlist.csv` に 1 行ずつあり、選んだライセンスは Apache-2.0・EPL-2.0・MIT のどれかです。intent guava-cve-fix と intent help-text-deps（0.1.5）で guava と error_prone_annotations の版が変わりました（座標の集合は同じ）。intent jspecify-nullaway（0.1.5、コミット `aebd39e`）では lockfile と一覧の jspecify・guava・error_prone_annotations・checker-qual の行だけを読み直しました（ほかの行は 0.1.4 の時点の確かめのまま）。

| 依存 | 版 | 入る経路 | 選んだライセンス |
|---|---|---|---|
| org.springframework.boot:spring-boot・-autoconfigure・-starter・-starter-logging | 4.2.0 | 直接（starter） | Apache-2.0 |
| org.springframework:spring-core・-beans・-context・-aop・-expression | 7.1.0 | Spring Boot | Apache-2.0 |
| io.micrometer:micrometer-commons・-observation | 1.18.0 | Spring | Apache-2.0 |
| commons-logging:commons-logging | 1.4.0 | Spring | Apache-2.0 |
| jakarta.annotation:jakarta.annotation-api | 3.0.0 | Spring Boot | EPL-2.0 |
| **org.jspecify:jspecify** | **1.0.1**（`gradle.lockfile:25`、一覧 22 行、`checkedAt` 2026-11-28） | Spring・guava（推移的。直接の宣言はない） | Apache-2.0 |
| org.yaml:snakeyaml | 2.7 | Spring Boot | Apache-2.0 |
| ch.qos.logback:logback-classic・-core | 1.6.6 | starter-logging | EPL-2.0 |
| org.slf4j:slf4j-api・jul-to-slf4j | 2.0.20 | starter-logging | MIT |
| org.apache.logging.log4j:log4j-api・log4j-to-slf4j | 2.26.1 | starter-logging | Apache-2.0 |
| info.picocli:picocli・picocli-spring-boot-starter | 4.7.7 | 直接 | Apache-2.0 |
| com.github.javaparser:javaparser-core・javaparser-symbol-solver-core | 3.28.2 | 直接 | Apache-2.0（LGPL-3.0 との二重から選択） |
| com.google.guava:guava | 33.8.0-jre（`gradle.lockfile:12`、一覧 9 行） | symbol-solver-core（推移的）。版は `build.gradle.kts` の constraints | Apache-2.0 |
| com.google.guava:failureaccess | 1.0.3 | guava | Apache-2.0 |
| com.google.guava:listenablefuture | 9999.0-empty-to-avoid-conflict-with-guava | guava | Apache-2.0 |
| com.google.errorprone:error_prone_annotations | 2.52.0（`gradle.lockfile:10`、一覧 7 行） | guava | Apache-2.0 |
| com.google.j2objc:j2objc-annotations | 3.1 | guava | Apache-2.0 |
| org.checkerframework:checker-qual | 3.55.1（`gradle.lockfile:23`） | symbol-solver-core（設計書 18.3 の表は「guava」と書く。どちらが正しいかは未確認） | MIT |
| org.javassist:javassist | 3.31.0-GA | symbol-solver-core | Apache-2.0（三重から選択） |
| tools.jackson.core:jackson-core・jackson-databind | 3.1.8 | 直接（databind） | Apache-2.0 |
| tools.jackson.dataformat:jackson-dataformat-yaml・-csv | 3.1.8 | 直接 | Apache-2.0 |
| tools.jackson:jackson-bom | 3.1.8 | Jackson | （BOM。JAR はない） |
| com.fasterxml.jackson.core:jackson-annotations | 2.21 | Jackson 3 | Apache-2.0 |
| org.snakeyaml:snakeyaml-engine | 3.0.1 | dataformat-yaml | Apache-2.0 |
| org.springframework.boot:spring-boot-loader | 4.2.0 | `bootLoader`（JAR の根。`BOOT-INF/lib` には入らない） | Apache-2.0 |

## JSpecify と NullAway の扱い（intent jspecify-nullaway、0.1.5 の時点）

- **JSpecify は既に同梱物**：`org.jspecify:jspecify:1.0.1` は runtimeClasspath にあり、許可した一覧と NOTICE にも載っている。本体のコードが注釈を使い始めても、同梱物の集合と版が変わらなければ lockfile・一覧・NOTICE・`bootJarTest` は変わらない。
- **compileClasspath に載るか**：本体のコードが `org.jspecify.annotations.*` を import するには compileClasspath に要る。推移的に載るかは、入る経路の依存の pom・Gradle のモジュールの記述の範囲（compile か runtime か）で決まり、compileClasspath はロックしないので lockfile からは分からない（確かめていない）。直接 `implementation` か `compileOnly` で宣言すれば確実になる。
- **直接宣言するときの注意**：版を 1.0.1 にそろえれば runtimeClasspath の座標と版は変わらない見込み（`--write-locks` の差分で確かめる）。別の版にすると、lockfile・許可した一覧（版と `checkedAt`、ライセンスの確かめ）・NOTICE を同じ変更でそろえないと `checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest` が失敗する（下の「同梱物を管理する仕組み」）。`compileOnly` は runtimeClasspath に影響しない。
- **NullAway はビルドの時だけ**：`errorprone(...)` の構成に足す道具で、runtimeClasspath・lockfile・一覧・NOTICE の外にある（`error_prone_core` と同じ扱い）。team.md の Code Style により、配布物に含まれないビルド時だけの道具はライセンスの制約の対象外。
- **ArchUnit の規則**：`core` と `allocation` は `java..` と自分たちだけに依存する規則がある（`ArchitectureRulesTest#coreAndAllocationArePureJava`）。JSpecify の注釈はこの規則から見ると外部の依存になる見込み（`code-quality-assessment.md` の「null 安全性」）。

## guava の経路（intent guava-cve-fix で対策済み）

- 宣言：`build.gradle.kts` の `implementation(libs.javaparser.symbol.solver.core)`。guava は `gradle/libs.versions.toml` の `guava = "33.8.0-jre"` と、`dependencies { constraints { implementation(libs.guava) { because("GHSA-xxph-c9ww-hj94 の対策（同梱）") } } }` で版を上げる（JavaParser の宣言は変えない）。
- 対策の前は javaparser-parent 3.28.2 の `dependencyManagement` が 33.6.0-jre に決めていた。Spring Boot 4.2.0 の BOM は guava と error_prone_annotations を管理しない。
- guava を 33.7.2-jre に上げたことで error_prone_annotations が 2.47.0 から 2.50.0 になり、lockfile・許可した一覧・NOTICE の 3 か所を同じコミットでそろえた。`BootJarContentsTest` が同梱の guava が 33.7.2 以上であることを名指しで確かめる。
- 本体のコードは `com.google.common.*` を import しません。ArchUnit が `com.google.common.net..` と `com.google.common.io.Resources` の参照を禁じます（許可した一覧の guava の行の `networkCapable` の記録と対応）。
- ビルドの時だけの guava：Error Prone の注釈処理のパスに guava があります（`.idea/compiler.xml` が Gradle から写したもの。intent guava-cve-fix の時点で 33.8.0-jre）。配布物には入りません。

## guava を 33.8.0-jre にしたときに直した場所（intent help-text-deps の変更 (2)、0.1.5 で済み）

Dependabot の PR #3（guava 33.7.2-jre → 33.8.0-jre、推移的に error_prone_annotations 2.50.0 → 2.52.0）。0.1.5 の時点で Version Catalog（9 行）・`gradle.lockfile`（10 行・12 行）・許可した一覧（7 行・9 行、`checkedAt` 2026-11-30）はこの版になっている（intent jspecify-nullaway で見た）。NOTICE と設計書は読み直していない。同梱物の版を上げるときに同じ変更でそろえる場所の一般の形は次のとおり（次の更新でも同じ）。

| 場所 | 直し方 | 食い違うと失敗するもの |
|---|---|---|
| `gradle/libs.versions.toml` | 版を書き換える | — |
| `gradle.lockfile` | `./gradlew :dependencies --write-locks` で作り直す（手で書かない。設計書 18.5） | 依存のロック（解決そのもの） |
| `gradle/runtime-dependency-allowlist.csv` | 版と `checkedAt` を直す。ライセンスは新しい版の jar の `META-INF` と pom の `<licenses>` で確かめる（設計書 18.6.4） | `checkRuntimeDependencyAllowlist`、`generateNotice`、`bootJarTest` の `bootInfLibMatchesTheAllowlistWithoutTheLoaderRow` |
| `NOTICE` | `./gradlew generateNotice` の結果（`build/generated/notice/NOTICE`）を写す | `checkNotice`、`bootJarTest` の `licenseNoticeAndLicenseTextsAreInMetaInf` |
| `docs/spec/{ja,en}/18-tech-stack.md` | 版を直す | —（文書） |

- 確かめること：lockfile の作り直しの差分で、ほかの推移的な依存（failureaccess・listenablefuture・j2objc-annotations・jspecify など）の版や座標が変わらないか。変われば一覧・NOTICE・設計書 18.3 の表（と 18.6.2 の「39 行」）も直す。

## commons-lang3（ビルドの時だけ）

- `gradle.lockfile`（runtimeClasspath・bootLoader）に commons-lang3 はありません。したがって `BOOT-INF/lib` には入りません（`bootJarTest` が許可した一覧と一致することを確かめる）。
- 入り口は、ビルドスクリプトのクラスパス（Spring Boot の Gradle プラグインが commons-compress 経由で持ち込む）でした。intent guava-cve-fix で `build.gradle.kts` の `buildscript { dependencies { constraints { classpath(libs.commons.lang3) } } }` により 3.21.0（GHSA-j288-q9x7-2f5v の対策）に上げ、intent help-text-deps（0.1.5）で 3.22.0 にしました（`gradle/libs.versions.toml:17`）。
- ビルドスクリプトのクラスパスはロックしないので、版を上げるのに lockfile・一覧・NOTICE の直しは要りません。
- CI の `dependency-submission` ジョブはビルドの依存の一覧を GitHub の依存グラフへ送るため、ビルド時だけの依存も Dependabot alerts に出ます。

## 同梱物を管理する仕組み

| 仕組み | 場所 | 何を確かめるか |
|---|---|---|
| 依存のロック | `gradle.lockfile`（`configurations.runtimeClasspath` と `bootLoader` に `activateDependencyLocking()`、`build.gradle.kts:113-124`） | 推移的なものを含む版の固定。作り直しは `./gradlew :dependencies --write-locks`（lockfile の見出しのとおり）。compileClasspath・テスト・Error Prone（`errorprone` の構成）・プラグイン・ビルドスクリプトのクラスパス・buildSrc はロックしない |
| 版の当て方 | `build.gradle.kts` の `dependencies { constraints }`（51〜56 行、guava）と `buildscript { dependencies { constraints } }`（7〜15 行、commons-lang3） | 直接の依存の宣言を変えずに推移的な版を上げる。理由を `because` に書く |
| 許可した一覧 | `gradle/runtime-dependency-allowlist.csv`（列：module・version・license・chosenLicense・networkCapable・conditions・checkedAt） | `checkRuntimeDependencyAllowlist`（131〜174 行）：解決した依存がすべて一覧にあり、版が一致し、chosenLicense が空でない。一覧にあるが使っていない依存は警告だけ |
| NOTICE の生成 | `generateNotice`（252〜281 行）→ `build/generated/notice/NOTICE`（buildSrc の `NoticeBuilder`） | 一覧にない依存・一覧にあって解決されない依存・版の食い違い・許可していないライセンス・spring-boot-loader の版の食い違いで失敗。依存の pom の `<url>`／`<scm><url>`／Maven Central の座標を入手先に書く |
| NOTICE の一致 | `checkNotice`（315〜332 行） | リポジトリの `NOTICE` と生成した NOTICE のバイト列が一致（`.gitattributes` が NOTICE を LF に固定） |
| 告知のファイル | `collectThirdPartyLicenses`（284〜312 行） | 依存の jar の `META-INF/` の license / notice のファイル（1 つ 1 MB まで）とライセンスの本文を `META-INF/licenses/` へ |
| JAR の中身 | `bootJarTest`（`BootJarContentsTest`、タグ `bootJar`、358〜394 行） | `BOOT-INF/lib` のファイル名の集合 = 一覧の `artifact-version.jar`（loader とスターターを除く）、`META-INF/NOTICE` = リポジトリの NOTICE、guava 33.7.2 以上、など |
| 更新の知らせ | `.github/dependabot.yml`（gradle・github-actions、週 1 回） | コメントに「配布物に含めるライブラリを上げるときは一覧と NOTICE を同じコミットで直す」 |

## ビルドの時とテストの時の依存

`technology-stack.md` の表を参照してください（Error Prone・Spotless・palantir-java-format・JaCoCo・commons-lang3・JUnit・AssertJ・ArchUnit・spring-boot-test）。どれも配布物には入らず、ライセンスの制約の対象外です（team.md の Code Style）。NullAway は今はありません（足すならこの扱い）。

## GitHub Actions の版（intent guava-cve-fix の変更）

- `release.yml` の `actions/download-artifact` を v8.0.2 に上げた（コミットの識別子で固定）。`actions/upload-artifact` は v8 が未公開のため、`ci.yml`・`release.yml` とも v7.0.2 のまま。
