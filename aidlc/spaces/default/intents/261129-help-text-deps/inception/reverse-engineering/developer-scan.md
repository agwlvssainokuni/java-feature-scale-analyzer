## Developer Code Scan Results

intent `help-text-deps`（scope bugfix、深さ Minimal）の焦点の走査。対象は 0.1.5 に入れる 3 つの変更（`report --help` の `--output-dir` の説明、guava 33.8.0-jre、commons-lang3 3.22.0）が触る範囲。コミット `eeabe9b65e35220d86aa58852ff692cdbe271eeb`（タグ `v0.1.4` の後）。ビルド・テスト・プログラムは動かしていない（読んだだけ）。

### Scan Coverage
- **Analyzed deeply**:
  - `src/main/java/cherry/fsa/cli/ReportCommand.java`
  - `build.gradle.kts`
  - `buildSrc/build.gradle.kts`
  - `buildSrc/settings.gradle.kts`
  - `buildSrc/src/main/kotlin/cherry/fsa/notice/NoticeBuilder.kt`
  - `buildSrc/src/main/kotlin/cherry/fsa/notice/Allowlist.kt`
  - `gradle/libs.versions.toml`
  - `gradle/runtime-dependency-allowlist.csv`
  - `NOTICE`（guava・error_prone_annotations まわりの項目と、`NoticeBuilder` が作る形）
  - `README.md`
  - `docs/spec/ja/18-tech-stack.md`
  - `docs/spec/en/18-tech-stack.md`
  - `src/test/java/cherry/fsa/packaging/BootJarContentsTest.java`
- **Skimmed only**:
  - `src/main/java/cherry/fsa/cli/`（`AnalyzeCommand.java:127` の `--output-dir` の説明、`SettingsResolver.java:52`・`:112-114` の既定の出力先だけ）
  - `buildSrc/src/main/kotlin/cherry/fsa/notice/`（`PomInfo.kt`・`NoticeFiles.kt`・`MitCopyright.kt`・`NoticeException.kt` はファイルの一覧だけ）
  - `buildSrc/src/test/kotlin/cherry/fsa/notice/`（ファイルの一覧だけ）
  - `README.en.md`（版・`--output-dir` の行を grep で）
  - `docs/spec/`（18 章以外は grep で：`ja/05-cli.md:66`・`en/05-cli.md:66`、`ja/19-development.md:53`・`:321-329`、`ja/20-release.md:124` と英語版の同じ行）
  - `gradle.lockfile`（スナップショットの範囲の外。全文を読んだが、深い範囲には入れない）
  - `docs/report-guide.md`・`docs/report-guide.en.md`（スナップショットの範囲の外。`--output-dir` と版の行を grep で）
  - `src/test/java/cherry/fsa/cli/ReportCommandTest.java`（範囲の外。`--help` と出力先の既定のテストの行だけ）
- **Left out**:
  - `buildSrc/build/`（ビルドの出力）
  - `build/`・`fsa-out/`（ビルドの出力・`.gitignore`）
  - `.gradle/`・`.idea/`（道具のキャッシュ・IDE の設定）
  - AI-DLC の導入物（`.claude/`・`aidlc/` など）

### Packages Found
- `cherry.fsa.cli` — Java のパッケージ（本体） — Java 25 — picocli のコマンド。`ReportCommand` が `fsa report` のオプションと、元の実行の値との合わせ方（`merge`）を持つ
- `cherry.fsa.notice`（`buildSrc`） — ビルドの補助 — Kotlin — 許可した一覧の読み込み（`Allowlist`）と NOTICE の組み立て（`NoticeBuilder`）
- `cherry.fsa.packaging`（テスト） — タグ `bootJar` のテスト — Java — 実行可能 JAR の中身の確かめ（`BootJarContentsTest`）

### Build System
- **Type**: Gradle（Kotlin DSL、Wrapper 9.9.2）。単一のプロジェクトと `buildSrc`
- **Config Files**: `build.gradle.kts`、`settings.gradle.kts`、`gradle/libs.versions.toml`、`gradle.lockfile`・`settings-gradle.lockfile`、`gradle/runtime-dependency-allowlist.csv`、`buildSrc/build.gradle.kts`・`buildSrc/settings.gradle.kts`（本体と同じ Version Catalog を読む）
- **Build Dependencies**: `build.gradle.kts` → `buildSrc` の `cherry.fsa.notice`（`Allowlist.BOOT_LOADER_MODULE`・`Allowlist.parse`・`NoticeBuilder.build`・`NoticeFiles`・`PomInfo`）。`check` → `jacocoTestCoverageVerification`・`checkRuntimeDependencyAllowlist`・`checkNotice`（→ `generateNotice`）・`bootJarTest`（→ `bootJar` → `generateNotice`・`collectThirdPartyLicenses`）

#### 変更 (1)：`report --help` の `--output-dir`
- 説明の文：`ReportCommand.java:91` `description = "出力先（既定：元の実行と同じ出力先）"`。
- 実際の既定：`ReportCommand#merge`（243〜281 行）。`outputDir` が引数か設定ファイルで与えられなければ（`given`、283〜286 行。出どころが `ARGUMENT` か `CONFIG`）、`runDirectory.getParent()`、親がなければ `runDirectory` そのもの（261〜263 行。コメント「出力先の既定は、元の実行のディレクトリがある出力先（run.json の中のパスは開くのに使わない。NFR10.10）」）。`runDirectory` は `--run-dir` を作業ディレクトリから解決して正規化した絶対パス（320〜334 行）。元の実行の `run.json` の `outputDir` は使わない。
- `SettingsResolver` は先に既定の `./fsa-out`（52 行・112〜114 行）を入れるが、出どころが既定なので `merge` が上書きする。設定ファイルの `outputDir` は report でも効く（`CONFIG`）。
- 出どころの記録：与えられなければ `outputDir` は `ValueSource.SOURCE_RUN`（252〜257 行）。値は `--run-dir` の親で、元の実行の値そのものではない。
- 設計書は既に正しい：`docs/spec/ja/05-cli.md:66`「`--run-dir` の親のディレクトリ（元の実行と同じ出力先）」、`docs/spec/en/05-cli.md:66` も同じ。README・README.en には report のオプションの表がない（`--output-dir` の行は analyze の表だけ、`README.md:80`）。
- テスト：`ReportCommandTest#helpListsEveryOptionOfReport`（463〜479 行）はオプションの名前だけを確かめ、説明の文は見ない。`#mergeKeepsTheScopeOfTheSourceRunAndDefaultsTheOutputToItsParent`（482 行〜、508 行・511 行）が既定の振る舞い（親、`SOURCE_RUN`）を確かめる。

#### 変更 (2)：guava 33.7.2-jre → 33.8.0-jre（同梱）
- 版の置き場：`gradle/libs.versions.toml:9` `guava = "33.7.2-jre"`（8 行のコメント「JavaParser 3.28.2 の親 pom が決める 33.6.0-jre を、脆弱性（GHSA-xxph-c9ww-hj94）が直った版へ上げる（同梱）」）。
- 当て方：`build.gradle.kts:51-56` の `dependencies { constraints { implementation(libs.guava) { because("GHSA-xxph-c9ww-hj94 の対策（同梱）") } } }`。宣言は `implementation(libs.javaparser.symbol.solver.core)`（46 行）のまま。
- ロック：`gradle.lockfile` に `com.google.guava:guava:33.7.2-jre=runtimeClasspath` と `com.google.errorprone:error_prone_annotations:2.50.0=runtimeClasspath`。`runtimeClasspath` と `bootLoader` に `activateDependencyLocking()`（113〜124 行）があるので、**lockfile を `./gradlew :dependencies --write-locks` で作り直さないと解決が失敗する**（lockfile の見出しと設計書 18.5 が手で書かないと定める）。
- 許可した一覧：`gradle/runtime-dependency-allowlist.csv` の 7 行目（error_prone_annotations 2.50.0）と 9 行目（guava 33.7.2-jre、`networkCapable` に `com.google.common.io.Resources` の記録）。`checkedAt` は 2026-11-29。
- `checkRuntimeDependencyAllowlist`（131〜174 行）：解決した `group:module` と版が一覧の行と一致し、`chosenLicense` が空でないこと。一覧にない依存・版の違いで失敗、一覧にあって使っていない依存は警告だけ。セルは `split(",")` で読む。
- `generateNotice`（252〜281 行）→ `NoticeBuilder.build`：`checkConsistency`（112〜140 行）が一覧にない依存・版の違い・一覧にあって解決されない依存・許可していないライセンス・`spring-boot-loader` の版の違いで失敗。項目は「座標:版」「Name（pom の `<name>`、なければ artifact）」「License」「License text」「Source（pom の `<url>`、なければ `<scm><url>`、なければ `Maven Central, 座標:版`）」「Copied files（jar の `META-INF` の告知のファイル、なければ none）」（157〜188 行）。**NOTICE の guava と error_prone_annotations の項目は、新しい版の pom と jar の中身で変わりうる**（今の guava は `Source: https://github.com/google/guava` と `META-INF/licenses/com.google.guava/guava/LICENSE`、error_prone_annotations 2.50.0 は `Maven Central, ...` と「none」。`NOTICE:61-85`）。手で直さず `./gradlew generateNotice` の結果（`build/generated/notice/NOTICE`）を写す。
- `checkNotice`（315〜332 行）：リポジトリの `NOTICE` と生成したものをバイト列で比べる。
- `BootJarContentsTest`：`bootInfLibMatchesTheAllowlistWithoutTheLoaderRow`（97〜122 行）が `BOOT-INF/lib` のファイル名を一覧の `artifact-version.jar` と比べる。`bundledGuavaIsPatchedAgainstGhsaXxphC9wwHj94`（124〜134 行）が guava の jar が 1 つで 33.7.2 以上（`FIRST_PATCHED_GUAVA = {33, 7, 2}`、61 行）。`patchedGuavaCheckRejectsVulnerableVersions`（136〜147 行）は既に `guava-33.8.0-jre.jar` を真と確かめている。`licenseNoticeAndLicenseTextsAreInMetaInf`（160〜169 行）が JAR の `META-INF/NOTICE` とリポジトリの `NOTICE` のバイト列の一致。**33.8.0-jre ではテストのコードの変更は要らない**（56 行の Javadoc の例 `guava-33.7.2-jre.jar` は例のままでよい）。
- 設計書で版を書く場所：`docs/spec/ja/18-tech-stack.md:44`（guava 33.7.2-jre）・`:66`（error_prone_annotations 2.50.0）・`:196`（「guava を 33.7.2-jre にすると error_prone_annotations は 2.50.0 になる」）・`:197`（「同梱の guava は 33.7.2-jre（最初の版）とし、配布する JAR の guava がその版であることを bootJarTest で確かめる」）、英語版の同じ行。`docs/spec/ja/19-development.md:321`・`20-release.md:124` は「33.7.2 以上」なので 33.8.0 でも正しい。README・README.en は guava の版を書かない。

#### 変更 (3)：commons-lang3 3.21.0 → 3.22.0（ビルドの時だけ）
- 版の置き場：`gradle/libs.versions.toml:17` `commons-lang3 = "3.21.0"`、16 行のコメント「ビルドの時だけ（Spring Boot の Gradle プラグインのクラスパス）。脆弱性（GHSA-j288-q9x7-2f5v）が直った版で、**Spring Boot の BOM の版にそろえる**」。
- 当て方：`build.gradle.kts:7-15` の `buildscript { dependencies { constraints { classpath(libs.commons.lang3) { because("GHSA-j288-q9x7-2f5v の対策（ビルドの時だけ）") } } } }`。ビルドスクリプトのクラスパスはロックしない（lockfile・一覧・NOTICE に commons-lang3 はない）。
- 設計書：`docs/spec/ja/18-tech-stack.md:113`（18.4 の表、3.21.0）・`:198`（「3.21.0（Spring Boot 4.2.0 の BOM と同じ版）へ上げる」）、英語版の同じ行。**`docs/spec/ja/19-development.md:53`（と英語版の 53 行）にも「3.21.0」がある**。
- `BootJarContentsTest` は commons-lang3 を名指ししない（`BOOT-INF/lib` = 一覧で、間接に入らないことを確かめる）。`docs/spec/ja/20-release.md:124` は「commons-lang3 が入っていないこと」で版を書かない。

### APIs Discovered
- CLI（picocli） — `src/main/java/cherry/fsa/cli/` — 4 つのコマンド（`fsa`・`analyze`・`report`・`suggest-entrypoints`）。この回は `report` の 11 のオプション（`--run-dir`・`--entrypoints`・`--platform`・`--config`・`--output-dir`・`--format`・`--allocation`・`--ruleset-version`・`--lang`・`--verbose` と標準の `--help`・`--version`）だけを読んだ
- ビルドの公開タスク — `build.gradle.kts` — `checkRuntimeDependencyAllowlist`・`generateNotice`・`collectThirdPartyLicenses`・`checkNotice`・`bootJar`・`bootJarTest`・`printVersion`

### Frameworks & Libraries
- guava — 33.7.2-jre（constraints。同梱） — symbol-solver-core の推移的な依存。変更 (2) で 33.8.0-jre
- error_prone_annotations — 2.50.0（guava の推移的な依存。同梱） — 変更 (2) で 2.52.0 になる見込み（Dependabot の PR #3 の記載）
- commons-lang3 — 3.21.0（ビルドスクリプトのクラスパスの constraints。同梱しない） — 変更 (3) で 3.22.0
- picocli — 4.7.7 — CLI
- Spring Boot — 4.2.0 — 起動と BOM、`bootJar`
- そのほかの版は前回までの記録（technology-stack.md）と変わらない（`libs.versions.toml` で確かめた）

### Test Coverage
- **Test Directories**: `src/test/java/cherry/fsa/packaging/`（`BootJarContentsTest`、タグ `bootJar`、`bootJarTest` だけで動く）、`src/test/java/cherry/fsa/cli/`（`ReportCommandTest` の 2 つのテストだけ確かめた）、`buildSrc/src/test/kotlin/cherry/fsa/notice/`（5 ファイル）
- **Test Frameworks**: JUnit Jupiter・AssertJ（BOM）、buildSrc も同じ
- **Coverage Config**: present（JaCoCo 0.8.16、行カバレッジ 80%、`build.gradle.kts:95-110`）

### Code Quality Indicators
- **Linting**: Error Prone 2.53.0（`-Werror -Xlint:all,-processing,-serial`、`build.gradle.kts:414-422`）、Spotless（palantir-java-format 2.103.0 とライセンスヘッダー、`build.gradle.kts:432-445`。buildSrc の `.kt` はヘッダーだけ）
- **CI/CD**: `.github/workflows/ci.yml`・`release.yml`・`.github/dependabot.yml`（この回は読んでいない。前回までの記録のとおり）
- **Documentation**: README・README.en、設計書 `docs/spec/{ja,en}/`（21 章ずつ。0.1.4 の後に `docs/specification.md` を置き換えた。コミット `48060f4`）、読み方 `docs/report-guide{,.en}.md`

### Technical Debt Signals
- `ReportCommand.java:91` の説明の文が実際の既定（`--run-dir` の親）と違う（変更 (1) の対象）。「元の実行と同じ出力先」は、元の実行のディレクトリが動かされていないときだけ一致する。
- `docs/report-guide.md:642`（英語版も）：report で「変えられるもの」に `--output-dir` を挙げたうえで「指定しなければ元の実行の値を使います」と書く。`--output-dir` の既定は元の実行の値ではなく `--run-dir` の親なので、同じ誤りがある（範囲の外。grep で確かめた）。
- `gradle/libs.versions.toml:16` と `docs/spec/{ja,en}/18-tech-stack.md:198` の「Spring Boot の BOM の版にそろえる／と同じ版」は、commons-lang3 を 3.22.0 にすると成り立たない（変更 (3) の対象）。
- `docs/spec/{ja,en}/18-tech-stack.md:197` は「同梱の guava は 33.7.2-jre（最初の版）とし、配布する JAR の guava がその版であることを bootJarTest で確かめる」と版を言い切る。テストは「33.7.2 以上」を確かめるので、33.8.0-jre にすると文が実際と食い違う（変更 (2) の対象。18.7 の方針「より新しい版へは Dependabot の知らせで別に上げる」とは合う）。
- `docs/spec/{ja,en}/18-tech-stack.md:68` は checker-qual の入る理由を「guava」と書くが、前回までの記録（dependencies.md）は symbol-solver-core としている。この回は pom を確かめていない（未確認。変更 (2) で guava の推移的な依存を見直すときに確かめる候補）。
- 版の 0.1.4：`build.gradle.kts:26` `version = "0.1.4"` はタグ `v0.1.4` の版のまま。README の手順 6（`README.md:220`）は「次の変更を始めるときに、その変更を出す版（例：`0.1.5`）へ直接上げる」。README・README.en のインストールの例（`README.md:28-42`、`README.en.md:35-49`）と `docs/report-guide{,.en}.md` の冒頭（5・7・9 行など）が 0.1.4 を書く。

## Handoff Summary
- **Intent-relevant finding**: (1) `ReportCommand.java:91` の説明「既定：元の実行と同じ出力先」に対し、実際の既定は `ReportCommand#merge` の `runDirectory.getParent()`（親がなければ `--run-dir` そのもの、261〜263 行）で、設計書 `docs/spec/{ja,en}/05-cli.md:66` は既に正しい。説明の文を確かめるテストはない（`ReportCommandTest.java:463-479` は名前だけ）。(2) guava は `gradle/libs.versions.toml:9` と `build.gradle.kts:51-56` の constraints で決まり、`gradle.lockfile`・`gradle/runtime-dependency-allowlist.csv:7,9`・`NOTICE:61-85` の 3 か所が同じ版でないと `checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest` が失敗する。`BootJarContentsTest` は「33.7.2 以上」なので変更不要。(3) commons-lang3 は `gradle/libs.versions.toml:16-17` と `build.gradle.kts:7-15`（ロックなし、同梱なし）。
- **Risks / follow-up**:
  - 計画の (2) は一覧と NOTICE だけを名指しするが、**`gradle.lockfile` も `./gradlew :dependencies --write-locks` で作り直す必要がある**（依存のロックが有効。手で書かない約束）。
  - NOTICE は手で版を書き換えず、`./gradlew generateNotice` の結果を写す（新しい版の pom の `<name>`・`<url>` と jar の告知のファイルで、`Source`・`Copied files` の行が変わりうる）。
  - guava 33.8.0-jre で error_prone_annotations 以外の推移的な依存（failureaccess・j2objc-annotations・jspecify など）が変わらないかは、lockfile の作り直しの差分で確かめる（この走査では pom を読んでいない）。変われば一覧・NOTICE・設計書 18.3 の表も直す。一覧の `checkedAt` を更新し、設計書 18.6.4 の手順（jar の `META-INF` と pom の `<licenses>` で互換を確かめる）に従う。
  - 計画の (3) は `18-tech-stack.md` だけを名指しするが、**`docs/spec/{ja,en}/19-development.md:53` にも commons-lang3 の 3.21.0 がある**。
  - 設計書の guava の文（`18-tech-stack.md:44`・`:66`・`:196`・`:197`、英語版も）を 33.8.0-jre と 2.52.0 に直す。196・197 行は「脆弱性の対策で 33.7.2-jre を選んだ経緯」と「今の版」を書き分ける必要がある。
  - `docs/report-guide{,.en}.md:642` の `--output-dir` の「元の実行の値」も同じ誤り（計画の外。直すかどうかを要件で決める）。
  - 0.1.5 にするなら、`build.gradle.kts:26` の `version` と README・README.en のインストールの例の版も変わる（計画の 3 つの変更には書かれていない。README の手順 6 の約束）。
