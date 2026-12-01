# 19. Development Practices and Testing

[Contents](00-README.md)

This chapter defines the repository layout used when building fsa, the build and the quality gates, the code conventions, the test policy, the acceptance criteria, the build order, and CI. How the distribution is made and the release procedure are defined in [Release and Distribution](20-release.md), the tools and library versions in [Technology Choices](18-tech-stack.md), and the component split in [Components and Design Decisions](17-architecture.md).

## 19.1 Repository layout

```
<repo>/
├── build.gradle.kts            Main build configuration (Gradle Kotlin DSL)
├── settings.gradle.kts         rootProject.name = "feature-scale-analyzer"
├── gradle.lockfile             Dependency locks for runtimeClasspath and others
├── settings-gradle.lockfile    Dependency locks for settings
├── gradlew / gradlew.bat       Gradle Wrapper (gradle/wrapper/gradle-wrapper.jar is committed too)
├── gradle/
│   ├── libs.versions.toml      Version Catalog (the single place for dependency and tool versions)
│   ├── license-header.txt      Source license header
│   ├── runtime-dependency-allowlist.csv   Allowlist of dependencies allowed to be bundled
│   ├── licenses/               Apache-2.0.txt, EPL-2.0.txt, MIT.txt (license texts)
│   └── wrapper/
├── buildSrc/                   Pure functions that assemble NOTICE (Kotlin, package cherry.fsa.notice) and their tests
├── src/main/java/cherry/fsa/   Main code (one package per component; chapter 17)
├── src/main/resources/         application.yml, logback-spring.xml, fsa-version.properties
├── src/test/java/cherry/fsa/   Tests (same packages as the main code)
├── src/test/resources/         Fixtures (fixtures/) and saved cloc results (cloc/)
├── src/nullawayCanary/java/    Deliberately violating sample that shows NullAway is in effect (19.4; in no source set)
├── samples/self-analysis/      Self-analysis sample (chapter 20)
├── docs/                       Report guide and design documents (chapter 20)
├── .github/workflows/          ci.yml, release.yml
├── .github/dependabot.yml
├── .idea/                      Shared IntelliJ IDEA settings
├── .editorconfig / .gitattributes / .gitignore
├── LICENSE / NOTICE
└── README.md / README.en.md
```

- `group` is `cherry.fsa` and `rootProject.name` is `feature-scale-analyzer`. `version` is written in `build.gradle.kts`, the single place for the version (20.1 in [Release and Distribution](20-release.md)).
- The Gradle Wrapper uses Gradle 9.9.2 (`distributionUrl` in `gradle/wrapper/gradle-wrapper.properties`).
- `.gitignore` excludes the Gradle working directories (`.gradle/`, `build/`; `gradle/wrapper/gradle-wrapper.jar` is not excluded), `*.class`, `*.log`, `hs_err_pid*`, the IDE's `out/`, OS files (`.DS_Store`, `Thumbs.db`) and the output of local trial runs of the tool (`fsa-out/`).

## 19.2 Build configuration

| Item | Decision |
|---|---|
| Build tool | Gradle (Kotlin DSL) and the Gradle Wrapper |
| Java version | Fixed to `JavaLanguageVersion.of(25)` with the toolchain, and compiled with `options.release = 25`. Toolchain auto-provisioning is not configured; JDK 25 is installed on the developer's PC |
| Dependency versions | Collected in `gradle/libs.versions.toml`. Libraries covered by Spring Boot's dependency management (BOM) (Jackson, Logback, SLF4J, JUnit, AssertJ and so on) have no version written and follow the BOM |
| Dependency locking | `activateDependencyLocking()` is enabled on `configurations.runtimeClasspath` and the `bootLoader` configuration, and `gradle.lockfile` and `settings-gradle.lockfile` are committed |
| Compilation | `options.encoding = "UTF-8"`, `-Werror -Xlint:all,-processing,-serial`, Error Prone enabled with `disableWarningsInGeneratedCode = true`. NullAway is applied as ERROR to `compileJava` only (`NullAway:OnlyNullMarked=true`, `NullAway:JSpecifyMode=true`) and turned off for `compileTestJava`. A single warning or violation fails the build |
| Test JVM | JUnit Platform. `stdout.encoding`, `stderr.encoding` and `file.encoding` are `UTF-8` (so that Japanese on standard output and standard error is read the same way on every OS). The heap stays at the Gradle default; large inputs are created inside tests only as large as needed |
| Version embedding | `processResources` embeds `version` into `fsa-version.properties`. The `printVersion` task prints only the version on one line (used by the CI and release workflows) |
| Distribution | `bootJar` makes the executable JAR, and the plain `jar` is disabled (chapter 20) |
| Build-time-only classpath | `commons-lang3` brought in by the Spring Boot Gradle plugin is raised to a version at or above the one with the vulnerability fixed (3.22.0) by a `buildscript` constraint. It is not in the distribution |

The build needs no environment variables, configuration files or resident services. The only environment variables used, and only by tests, are the two of 19.10, `FSA_REQUIRE_CLOC` and `FSA_CLOC_LIVE`.

## 19.3 Quality gates (`./gradlew check`)

All quality gates are inside `./gradlew check`, and the same gates run on the developer's PC and in CI. Completion of work is also confirmed with `./gradlew check`. Gate values (such as the coverage floor) are not lowered by any change.

| Gate | Task | Fails when |
|---|---|---|
| Formatting and license headers | `spotlessCheck` | The Spotless rules of 19.4 are not met (main and test Java, headers of fixture Java, headers of `buildSrc` Kotlin) |
| Compilation | `compileJava`, `compileTestJava` | javac warnings, Error Prone warnings or errors (including NullAway errors in `compileJava`) |
| NullAway in effect | `nullAwayCanary` | The deliberately violating sample does not produce a NullAway error under the same NullAway settings as `compileJava` (19.4) |
| Check of bundled dependencies | `checkRuntimeDependencyAllowlist` | 19.5 |
| NOTICE match | `checkNotice` | The repository's `NOTICE` differs byte-wise from the generated NOTICE (20.4) |
| Unit, integration, boundary and end-to-end tests | `test` | Any test fails. Tests tagged `bootJar` are excluded |
| Distribution content tests | `bootJarTest` | 19.12 |
| Line coverage | `jacocoTestCoverageVerification` | JaCoCo `LINE` `COVEREDRATIO` below 0.80 |
| `buildSrc` tests and headers | `buildSrc` `check` (`finalizedBy` of the `buildSrc` `jar`) | A `buildSrc` JUnit test fails or a header is missing. A failure also stops the main build |
| Comparison with the real cloc | `ClocComparisonTest` inside `test` | 19.10. Required in the CI Linux job |

- `jacocoTestReport` runs after `test` and produces the report as XML and HTML.
- There is a single line coverage floor of 80% for the whole project; there are no floors per package or component.

## 19.4 Code conventions

Once a tool's configuration file is in place, that configuration is authoritative. Convention suggestions are limited to points the tool configurations do not cover.

### Formatting (Spotless and palantir-java-format)

| Target | Spotless configuration |
|---|---|
| `src/main/java/**/*.java`, `src/test/java/**/*.java`, `src/nullawayCanary/java/**/*.java` | `java { palantirJavaFormat(2.103.0); licenseHeaderFile("gradle/license-header.txt"); endWithNewline(); trimTrailingWhitespace() }` |
| `src/test/resources/fixtures/**/*.java` | `format("fixtureJava") { licenseHeaderFile("gradle/license-header.txt", "package ") }`. Only missing headers are checked; the code shape and line layout are not formatted (everything before the `package ` line is treated as the header) |
| `buildSrc/src/**/*.kt` | `kotlin { licenseHeaderFile("../gradle/license-header.txt") }`. Only missing headers are checked; no formatting is applied |

### Static analysis

- Only Error Prone (and its plugin NullAway) is enabled at compile time, and a violation fails the build. Checkstyle and SpotBugs are not used.
- javac's `-Xlint:all,-processing,-serial` and `-Werror` make javac warnings build failures too.

### Null rules (JSpecify and NullAway)

- Every package under `src/main/java/cherry/fsa/` has a `package-info.java` annotated with JSpecify's `@NullMarked`. Types do not allow null by default.
- Places that use null to mean "no value" (return values, parameters, fields, record components, picocli option fields that stay null when not given) are annotated with `@Nullable`, and the user checks them. Nested types are written as `ConfigFileReader.@Nullable Config` and arrays as `byte @Nullable []`.
- Places that may be null by type but are known not to be null (initialization order, a check just before, required picocli options and so on) state the assumption with `Objects.requireNonNull`. No check is added where null can actually occur in a way that would stop processing that used to continue.
- Return values of unannotated external libraries (picocli, JavaParser, Jackson) are treated as non-null.
- NullAway is applied as ERROR to `compileJava` only (`NullAway:OnlyNullMarked=true`, `NullAway:JSpecifyMode=true`) and turned off for test compilation (`compileTestJava`). Test code carries no annotations.
- `@SuppressWarnings("NullAway")` and NullAway exclusion settings are not used as a rule. When one is unavoidable, only one whose place and reason are written down and approved is used.
- The NullAway settings (the check name and the `-XepOpt` values) are kept in one place in `build.gradle.kts`. The verification task `nullAwayCanary` (part of `check`) compiles a deliberately violating sample (`src/nullawayCanary/java/`: a method in a `@NullMarked` package that returns null from a return type without `@Nullable`) with the toolchain `javac`, using the NullAway severity and `-XepOpt` values set on `compileJava`, and checks that compilation fails with a `[NullAway]` error. Removing NullAway from `compileJava` or lowering it to WARN makes `check` fail. The output is written to `build/nullaway-canary/`.

### License header

Every source file (main, test, test fixture `.java`, `buildSrc` `.kt`) starts with the Apache License 2.0 header. The author is agwlvssainokuni. The content of `gradle/license-header.txt` is as follows; Spotless replaces `$YEAR` with the year.

```
/*
 * Copyright $YEAR agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
```

The header is added with Spotless's `licenseHeaderFile`, and missing headers are found by `spotlessCheck`. Test fixture `.java` files have a `package` line after the header.

### Names

- The Java package root is `cherry.fsa` (the per-component packages are in chapter 17).
- Naming follows Java conventions: classes `UpperCamelCase`, methods and variables `lowerCamelCase`, constants `UPPER_SNAKE_CASE`, packages lower case. There are no project-specific naming rules.

### Character encoding and line endings

Because development and execution happen on three OSes, sources are UTF-8 with LF line endings, fixed by the following two files.

`.editorconfig`

| Target | Setting |
|---|---|
| `[*]` | `charset = utf-8`, `end_of_line = lf`, `insert_final_newline = true`, `trim_trailing_whitespace = true`, `indent_style = space`, `indent_size = 4` |
| `[*.{yml,yaml}]` | `indent_size = 2` |
| `[*.md]` | `trim_trailing_whitespace = false` |
| `[*.bat]` | `end_of_line = crlf` |

`.gitattributes`

| Pattern | Setting |
|---|---|
| `*` | `text=auto eol=lf` |
| `NOTICE` | `text eol=lf` (because it is compared byte-wise with the generated NOTICE) |
| `*.bat`, `gradlew.bat` | `text eol=crlf` |
| `*.jar`, `*.png` | `binary` |

### Spring Boot configuration

Spring Boot configuration is written in `src/main/resources/application.yml`, not in `application.properties`. Its content (no web server, no startup banner or startup logs, default log level `OFF`) is defined in [Non-Functional Requirements](16-non-functional.md) and chapter 17.

### Comments

Comments in `src/main` and `src/test` say what the code does and why; they do not keep names of intermediate development stages or history-only remarks.

### Shared IntelliJ IDEA settings

The shared settings in `.idea/` are committed: `.idea/.gitignore`, `.name`, `compiler.xml`, `gradle.xml`, `kotlinc.xml`, `misc.xml`, `modules.xml`, `vcs.xml`, `*.iml`, `modules/*.iml`. Personal settings (`workspace.xml`, `shelf/`, `markdown.xml`, `httpRequests/`, `queries/`, `dataSources/`, `dataSources.local.xml`) are excluded by `.idea/.gitignore`.

- The project JDK is `temurin-25` and the language level is `JDK_25` (`misc.xml`).
- The IDE's additional javac options are the same as Gradle's (`compiler.xml`): `-parameters -Werror -Xlint:all,-processing,-serial "-Xplugin:ErrorProne -XepDisableWarningsInGeneratedCode -Xep:NullAway:ERROR -XepOpt:NullAway:OnlyNullMarked=true -XepOpt:NullAway:JSpecifyMode=true" -XDcompilePolicy=simple --should-stop=ifError=FLOW -XDaddTypeAnnotationsToSymbol=true`. Instead of NullAway, the test modules get `-XepCompilingTestOnlyCode -Xep:NullAway:OFF`; the `buildSrc` modules get none of them.
- `gradle.xml` links the main build and `buildSrc` as Gradle projects.

## 19.5 Dependency management

- The dependencies in the distribution (`runtimeClasspath`) are only those in `gradle/runtime-dependency-allowlist.csv`. The header is `module,version,license,chosenLicense,networkCapable,conditions,checkedAt`.
- `checkRuntimeDependencyAllowlist` checks that every dependency resolved in `runtimeClasspath` is in the list, that the versions match and that `chosenLicense` is not empty, and fails the build otherwise. A different header or column count also fails. Dependencies in the list that are not used only produce a warning (the launcher `spring-boot-loader` is excluded because it is checked through the `bootLoader` configuration). This task is written in `build.gradle.kts`, not in `buildSrc`.
- When adding or raising a bundled library, the license (compatible with the Apache License 2.0; [Constraints](03-constraints.md)) and whether it has network capabilities are checked before adoption, and `libs.versions.toml`, `build.gradle.kts`, the allowlist, `NOTICE` and the lock files are changed in the same commit.
- Dependency updates and vulnerabilities are notified as follows. Notifications do not stop the build (they are not gates).
  - `.github/dependabot.yml`: for each of `gradle` and `github-actions`, weekly (`interval: weekly`), at most 5 open pull requests. The commit message prefixes are `依存の更新` and `Actions の更新`.
  - The CI `dependency-submission` job (19.16) sends Gradle's dependency list to GitHub's dependency graph and receives Dependabot alerts.
- If a serious vulnerability alert appears for a library in the distribution, its version is raised and a patch version is released (chapter 20). Merging a Dependabot pull request requires all quality gates to pass.
- Only the list of coordinates and versions of the build dependencies is sent to the dependency graph, never the analysed code or analysis results. Network access in CI is limited to build-time activity (fetching dependencies, fetching cloc, submitting the dependency list) and is not network access by the tool at run time.

## 19.6 Test policy

### Order of writing tests

- For **the allocation rules and reconciliation** (sum of features + platform bucket + unreached, unattributed and unparsed buckets = total; [Allocation and Reconciliation](11-allocation.md)), tests are written first, a real failure is confirmed, and then the implementation is written. A compile error alone does not count as a confirmed failure. The inputs and expected values can be written clearly, and mistakes have a large impact.
- For **all other layers**, the tests of a layer are written and run after that layer's implementation, and work proceeds to the next layer once they pass.
- When a change to the call rules changes allocation results, the reconciliation tests (for each of `EQUAL_REACH` and `CALL_COUNT`, with exact fraction expectations derived by hand from the fixture lines and the allocation rules) are also written before the change.
- When fixing a bug, a test that prevents recurrence is written first and confirmed to fail on the code before the fix. For call resolution bugs, the test names the wrong edge (caller → callee).

Alternatives rejected: implementing all layers before tests (test-after), and writing all layers test-first (TDD). Writing tests first only for allocation and reconciliation has large benefits, and the other layers are faster to build while checking the behaviour of the parsing library.

### Tools

| Tool | Purpose |
|---|---|
| JUnit 5 (JUnit Jupiter; version from the Spring Boot BOM) | Running tests |
| AssertJ (version from the Spring Boot BOM) | Checking expected values |
| ArchUnit 1.5.1 | Checking component boundaries and forbidden APIs (19.11) |
| spring-boot-test | Creating the Spring context in end-to-end tests |
| JaCoCo 0.8.16 | Line coverage |

These are used only in tests and are not in the distribution (outside the license constraint). No mocking library is used.

### Test volume and shape

- Each component has at least 5–8 unit tests, plus integration tests for the main boundaries. End-to-end, performance and security tests are placed where there are requirements for them.
- Every test includes the correct case and at least two error or boundary cases. Tests run without manual preparation, and no test passes regardless of the implementation.
- Test packages are the same as the main ones, `cherry.fsa.<component>` (to test package-private implementations).
- Component tests run without Spring. Only end-to-end tests start Spring.
- The allocation component is tested only with hand-built `AllocationInput`, using no other component and no Spring.
- Reach rules are also tested with hand-built `CallGraph`s.
- Tests of reading components write files into a temporary directory and call the component directly.
- `Cli` tests replace each component interface with a hand-written fake implementation.
- Tests that produce failures of the type-resolution component use test type-resolution components: `BrokenTypeSolver` (creates type and method declarations with `java.lang.reflect.Proxy` and throws during resolution), `UnmappedConstructorTypeSolver` (only empties a constructor's `toAst()`), and `CountingTypeSolver` (counts resolutions).
- Call graph tests check the number of external calls (`externalCallCount`) and the number of unresolved calls with equality, not as lower bounds (to find misses silently counted as external). Edges are checked with `containsExactlyInAnyOrder`, and the absence of edges that must not exist (for example, an edge to a constructor of the outer type) with `noneMatch`.
- Tests that use files read and write only inside a JUnit temporary directory (`@TempDir`) and share no state between tests. JARs, large files (over 10 MB, YAML over 3 MB), symbolic links and named pipes used by tests are created in a temporary directory inside the test and are not put in the repository.

### Handling expected values

- An existing test's expected value may be changed only when it pinned a bug symptom (an unresolved count, a missing edge, too little reach and so on) and is being corrected to the right value; what changed and why is written in a test comment. If any other expected value changes, work stops and the cause is investigated.
- The expected values of the allocation end-to-end tests do not change unless the allocation rules change.

### Removing unused code

Before removing, confirm that it is not called in `src/main` (searching including `::new`, reflection and method references) and that compilation passes. After removing, run all tests (including end-to-end) and actually run `analyze`, `report` (reading the intermediate data of `analyze`) and `suggest-entrypoints` with the executable JAR, to confirm it is not used through Jackson, picocli or Spring either. Test expected values are not changed.

## 19.7 Fixtures

Fixtures are in `src/test/resources/fixtures/`. `.java` fixtures have a license header and a `package` line and are not formatted (19.4).

| Directory | Content and use |
|---|---|
| `walking-skeleton/` | End-to-end for the walking skeleton (19.15). Spring Boot-like sources in one module (without Spring dependencies), including a direct Controller → Service call, two features sharing the same Service method (fractional allocation), a method called from nowhere (`UNREACHED`), a comment at the end of a file (`UNATTRIBUTED`), a field-only record, a call to an external library, and records, `var` and switch patterns. `PLATFORM` and `UNPARSED` are not included. Has `entrypoints.yaml` |
| `measurement/` | Line measurement boundaries (text blocks, comment markers in strings, character literals, nested and member classes, lambdas, anonymous and local classes, anonymous classes in field initialisers, two methods on one line, annotated methods, method kinds, implicit roles, type names, syntax errors, duplicate-name types `duplicate1/` and `duplicate2/`, and so on). Only LF and UTF-8 cases are placed here |
| `inputs/` | Input components: `maven-multi`, `gradle-multi`, `plain`, `test-and-generated`, `build-package`, `definitions` |
| `callgraph/` | Call graph: `multi-module`, `cycle`, `call-sites`, `lambda-ref-init`, `dispatch`, `constructors`, `unresolved`, `implicit`, `paths`, `classpath`, `records`, `record-constructors`, `enum-constructors` |
| `allocation/` | Allocation end-to-end: `allocation-e2e`, and `close-abstract`, which includes implicit `close()` and edges to abstract method declarations |
| `suggest/` | Entry point candidates: `suggest-basic`, `suggest-composed`, `suggest-edge`, `suggest-none` |

- Fixtures that need a directory named `build` (the package of `build-package`, the generated files of `test-and-generated`) would match `build/` in `.gitignore`, so they are stored as `_build_`, and the test helper (`cherry.fsa.testing.InputFixtures`) renames them to `build` when copying to a temporary directory. `.gitignore` is not changed.
- CRLF, CR, mixed, BOM, Shift_JIS and deep nesting cases are not stored as files, to avoid the effects of `.gitattributes` and Spotless; they are created as bytes inside the tests (`cherry.fsa.testing.ByteFixtures`). They are written to a temporary directory and then counted.
- Special JARs such as broken JARs are created inside the tests with `cherry.fsa.testing.TestJars` and `RawZip`.
- Tests for large and malicious inputs use a file with a concatenation expression of 30,000 terms, an expression nested 2,000 deep (becomes `UNPARSED`) and one nested 500 deep (analysed), control characters and long expressions, and JARs that are broken, have duplicate entry names, have a forged central directory, exceed the limits, have `Class-Path`, or contain a class whose static initialiser creates a file (to confirm it is never loaded or run). The limit values are defined in [Non-Functional Requirements](16-non-functional.md).

## 19.8 End-to-end tests

- The classes are `cherry.fsa.app.*EndToEndTest`: `AnalyzeEndToEndTest`, `InputsEndToEndTest`, `CallGraphEndToEndTest`, `AllocationEndToEndTest`, `CloseAbstractEndToEndTest`, `SuggestEndToEndTest`.
- They create the Spring context and start the tool (no web server is started), and check standard output, standard error, the exit code and the output files. The tool is started once per case.
- The CLI is run against small fixtures (single-module and multi-module) to check that the values in the outputs (jsonl, json, csv, md) match across all formats, and to check reconciliation.
- What the walking skeleton test (`AnalyzeEndToEndTest`) checks:
  - Reconciliation is OK and the exit code is 0.
  - Exit code 1 (missing required argument, YAML containing tags), 2 (the allocation result is tampered with so that one line drops out of the buckets), 3 (a component is made to throw).
  - Standard output is only the 3 progress lines and the summary. Standard output is the same with `--verbose`.
  - No files appear outside the run directory. Nothing is created in the output directory when a required argument is missing.
  - No listening port is opened.
  - Running twice with the same input gives the same result except for the run ID and lines containing it.
- Time limits (JUnit `@Timeout`, seconds):

| Test | Limit |
|---|---|
| `AnalyzeEndToEndTest`, `InputsEndToEndTest` | 30 |
| `CallGraphEndToEndTest`, `SuggestEndToEndTest` | 60 |
| `AllocationEndToEndTest`, `CloseAbstractEndToEndTest`, `BootJarContentsTest` | 120 |

- The whole of `./gradlew check` should take about 10 minutes or less on each CI OS.

## 19.9 Tests for OS differences

Tests that handle OS differences in path separators and line endings ([Constraints](03-constraints.md)) are included.

- Line endings: files with LF, CRLF, CR and mixed endings are created with the byte fixtures of 19.7, and line breaks and line counts are checked.
- Output files have LF line endings on every OS.
- Paths: that relative paths, signatures and glob matching in the output use `/` separators regardless of OS, and the separator of the dependency JAR list (`;` on Windows) and path handling, are checked in the three-OS CI matrix (19.16).
- Open file counts are checked with `com.sun.management.UnixOperatingSystemMXBean#getOpenFileDescriptorCount()` on Linux and macOS. On Windows only that resolution succeeds is checked.
- Tests that create symbolic links, named pipes or POSIX permissions are skipped, with the reason recorded, only on Windows and only when they cannot be created (aborted as a failed JUnit assumption). On Linux and macOS they are not skipped, and failing to create them is a failure. Tests of unreadable files in environments where read permission cannot be removed are handled the same way.

## 19.10 Comparison with cloc

That line measurement ([Project Scanning and Line Measurement](07-scan-and-measure.md)) matches cloc is checked with `cherry.fsa.cloc.ClocComparisonTest`.

- **Comparison with the saved result (runs on every OS)**: the per-file code, comment and blank of the boundary fixtures (`fixtures/measurement` and the byte fixtures of 19.7) are compared with the saved cloc result `src/test/resources/cloc/expected.csv`.
  - Line 1 of `expected.csv` is `cloc-version,2.12`, line 2 is the header `path,code,comment,blank`.
  - Differences pass only if they are in the list of known differences `src/test/resources/cloc/known-differences.csv` (header `path,bucket,reason`; `bucket` is `code`, `comment` or `blank`).
  - The list contains only cases where cloc counts wrongly and this tool counts correctly. Its content is 5 lines, caused by cloc not treating a lone CR as a line end: `generated/Cr.java` (code, comment, blank) and `generated/Mixed.java` (code, comment).
  - A line with an empty reason, a line pointing to a file that does not exist, or a line with no actual difference (no longer needed) is a failure.
- **Comparison with the real cloc**: if cloc is on the path, the result is also compared with the real cloc. Environment variables switch this as follows.

| Environment variable | Behaviour |
|---|---|
| `FSA_REQUIRE_CLOC=true` | The comparison with the real cloc is required. If cloc is not found, cannot be run, or its version differs from line 1 of `expected.csv`, the test fails |
| `FSA_CLOC_LIVE=false` (when `FSA_REQUIRE_CLOC` is not `true`) | The comparison with the real cloc is skipped |
| Neither | Compared if cloc is on the path, otherwise skipped |

- **Which OS compares with the real cloc**: only the CI Linux (`ubuntu-24.04`) job fetches cloc from the official release with its version and SHA-256 pinned, installs it, and always compares with `FSA_REQUIRE_CLOC=true` and `FSA_CLOC_LIVE=true`. The macOS and Windows jobs skip the comparison with `FSA_REQUIRE_CLOC=false` and `FSA_CLOC_LIVE=false` (to prevent results from diverging because of a different preinstalled cloc version).
  - The cloc version is 2.12, the source is `https://github.com/AlDanial/cloc/releases/download/v2.12/cloc-2.12.pl`, and the SHA-256 is `621592d34f835ef178115a1643f15ebc8e73ec1d47b5484c46376fc15b78f03e`. If fetching or the SHA-256 check fails, the job fails. After fetching, `cloc --version` is checked to be `2.12`.
  - When the cloc version is raised, `expected.csv` is regenerated on the developer's PC, and `expected.csv`, `ci.yml` and `release.yml` are changed in the same commit.
- Checking agreement with cloc on a public OSS project of about 100,000 lines is in neither `./gradlew check` nor CI; it is done by the local checks of 19.13.

## 19.11 Boundary tests (ArchUnit) and toolchain checks

`cherry.fsa.ArchitectureRulesTest` checks component boundaries and forbidden APIs. The content of the rules (which types and packages are forbidden) is defined in [Non-Functional Requirements](16-non-functional.md) and [Components and Design Decisions](17-architecture.md).

| Rule (test method) | What it checks |
|---|---|
| `componentsExposeOnlyContractTypes` | Components expose only the defined contract types |
| `onlyCliAndAppDependOnSpring` | Only `cli` and `app` depend on Spring |
| `coreAndAllocationArePureJava` | `core` and `allocation` depend on no library (only the null annotations in `org.jspecify.annotations..` are allowed) |
| `componentsFollowTheDependencyDirections` | Components follow the dependency directions |
| `componentsAreFreeOfCycles` | No cycles between components |
| `noNetworkApis` | No network APIs are used |
| `analysedCodeIsNeverLoadedOrRun` | Analysed code is never loaded or run |
| `onlyTypeResolutionAttachesASymbolResolver` | Only the type-resolution component attaches type resolution to syntax trees |
| `callGraphDoesNotLoadClassesByName` | The call graph component does not load classes by name |
| `onlyCallGraphUsesTheSymbolSolver` | Only the call graph uses the type-resolution component |
| `measurementDoesNotUseThePlatformDefaultCharset` | No reliance on the platform default charset |
| `untrustedInputFilesAreReadOnlyThroughInputText` | Untrusted input files are read only through `InputText` |
| `noPolymorphicTypeHandling` | Jackson's default typing (`activateDefaultTyping`, `enableDefaultTyping`) and `@JsonTypeInfo` are not used |
| `noProcessesOrScripts` | `ProcessBuilder`, `Runtime.exec` and `javax.script` are not used |

`cherry.fsa.ToolchainSmokeTest` checks that JUnit and AssertJ run on Java 25 (`junitAndAssertjRunOnJava25`) and that ArchUnit can read Java 25 class files (`archUnitReadsJava25ClassFiles`).

## 19.12 Distribution tests

The content of the executable JAR is checked by `cherry.fsa.packaging.BootJarContentsTest` (tag `bootJar`). This test is excluded from the normal `test` and run by the `bootJarTest` task (which depends on `bootJar` and runs after `test`). `bootJarTest` passes the JAR path, the version, the project directory and the starter coordinates as system properties (`fsa.bootJar`, `fsa.version`, `fsa.projectDir`, `fsa.starterModules`).

| Test | What it checks |
|---|---|
| `jarNameFollowsTheVersion` | The JAR name is `feature-scale-analyzer-<version>.jar` |
| `entriesAreOnlyInTheFiveAllowedPlaces` | Entries are only in the 5 defined places (20.3) |
| `bootInfLibMatchesTheAllowlistWithoutTheLoaderRow` | `BOOT-INF/lib` matches the allowlist (excluding the `spring-boot-loader` row and starters whose manifest `Spring-Boot-Jar-Type` is `dependencies-starter`) |
| `bundledGuavaIsPatchedAgainstGhsaXxphC9wwHj94` | There is exactly one `BOOT-INF/lib/guava-*.jar`, at 33.7.2 or later, and no `guava-33.6.0-jre.jar` |
| `patchedGuavaCheckRejectsVulnerableVersions` | Checks the predicate `isPatchedGuavaJar(String)` by name: `guava-33.6.0-jre.jar`, `guava-33.7.1-jre.jar`, `guava-31.1-jre.jar`, `guava-33.7.2-jre-sources.jar` and `failureaccess-1.0.3.jar` are false; `guava-33.7.2-jre.jar`, `guava-33.8.0-jre.jar` and `guava-34.0-jre.jar` are true |
| `loaderClassesAreAtTheRootAndStartTheJar` | The launcher is at the JAR root |
| `licenseNoticeAndLicenseTextsAreInMetaInf` | `META-INF/LICENSE`, `META-INF/NOTICE` and the license texts are present |
| `noticeFilesOfDependenciesAreCopied` | The notice files of the dependency jars are copied |
| `versionOptionPrintsTheBuildVersion` | `java -jar … --version` prints `fsa <version>` |
| `helpOptionEndsWithExitCodeZero` | `java -jar … --help` ends with exit code 0 |

When the version of a bundled dependency is raised to address a vulnerability, a regression test is added here that checks by name that that version is included (the two guava tests are examples).

## 19.13 Performance checks

The performance targets are defined in [Non-Functional Requirements](16-non-functional.md). This section defines how they are checked.

- **In `./gradlew check`**: small checks that look at counts rather than time. On a few thousand lines of generated source, the number of inner type resolutions and override lookups does not exceed the number of types and declarations (`cherry.fsa.callgraph.ResourceUsageTest`). Allocation gives correct results when 50 features reach 10,000 methods, when one method is split among 200 features, and with 10,000 distinct denominators under `CALL_COUNT` (`cherry.fsa.allocation.AllocationPerformanceTest`, with a 30-second `@Timeout` that allows for shared runner variance). No test compares time itself against the targets.
- **In neither `./gradlew check` nor CI**: performance on a public OSS project of about 100,000 lines, agreement with cloc, and the check that there is no network access. These are re-measured on the developer's PC with the same input (the same commits) before a release and when the core of the analysis (type resolution, allocation, output building) changes. If it is more than 10% slower than the previous measurement, the cause is investigated.
  - Input: `macrozheng/mall` (commit `dcaa93b3150352e5044708d7211b5bed0af4509f`) and `apolloconfig/apollo` (commit `19ae732d53c9f1e577f27cb99f6f0d95e257147a`) combined into one project root with an aggregating `pom.xml`.
  - The entry point definition is the `suggest-entrypoints` template as is. The dependency JARs are the JARs in `BOOT-INF/lib` of the tool's own executable JAR (they are not the real dependencies of the target OSS, so there are more unresolved calls than in reality).
  - Measurement: `java -Xmx4g`, `/usr/bin/time -l` (maximum resident memory), `-Xlog:gc*` (heap). No network access is confirmed by the run ending with exit code 0 inside a sandbox that forbids network access.

## 19.14 Acceptance criteria

The acceptance criteria for each requirement are defined in the following tables. Each is an automated test with fixtures or hand-made inputs. "Given", "When" and "Then" are the precondition, the action and the result.

### Inputs and scanning

| Target | Given | When | Then |
|---|---|---|---|
| Module detection ([Inputs](06-inputs.md), [Scanning](07-scan-and-measure.md)) | Multi-module fixtures with Maven and Gradle layouts | `analyze` | All submodules are detected in both. Files of modules excluded with `--exclude-module` are not counted |
| 〃 | `maven-multi` | `analyze`, `--exclude-module web` | All modules detected, nesting, attribution to the deepest module. `web` and `web/api` are excluded |
| 〃 | `gradle-multi` | `analyze` | String `include`s are detected, and entries that cannot be picked up become warnings |
| 〃 | A directory without build definitions (`plain`) | `analyze` | The root is treated as one module (`SINGLE_MODULE`), and the summary says so |
| Default exclusion | `build-package` (a package named `build`) | `analyze` | A `build` directory containing `.java` is excluded by the default exclusion (`**/build/**`), and an `EXCLUDED_BY_DEFAULT` info remains (chapter 7) |
| Tests and generated files | Files in `src/test` and `build/generated` (`test-and-generated`) | `analyze` without options / `analyze` with `--include-tests` | Without, neither is counted. With, only `src/test` is counted |
| Dependency JARs | A `classpath` directory | `analyze` | Only the JARs directly inside are included, in lexicographic order |
| Entry point definition | Two entry point methods for one feature, two features for one entry point method | `analyze` | Both relations are reflected in reach and allocation |
| 〃 | A definition whose entry point method is in a class that does not exist | `analyze` | An `ENTRYPOINT_NOT_FOUND` warning is emitted, and analysis of the other entry point methods continues |
| Platform definition | A definition mixing three kinds: file glob, package and method | `analyze` | The targets of all three kinds go into the `PLATFORM` bucket, and which rule matched appears in the platform section of the report |
| Definition formats | The same content written as JSON, YAML and CSV (platform definition) | `analyze` | Same results |
| Value precedence | `EQUAL_REACH` in the config file, `CALL_COUNT` as an argument | `analyze` | `CALL_COUNT` is used, and the settings used are recorded in the method section of the report |
| Input errors ([Diagnostics](15-diagnostics.md)) | An entry point definition missing `featureId` | `analyze` | The file name, line, missing field and how to fix it are shown, exit code 1, nothing is created in the output directory |
| 〃 | A broken input with more than 20 errors | `analyze` | At most 20 are shown, exit code 1, no output directory is created |
| 〃 | YAML containing tags | `analyze` | Exit code 1 |
| Overload selection ([Signatures](08-signatures.md)) | `save(String)` and `save(String,int)` exist | Selectors `cherry.Sample#save` / `cherry.Sample#save(java.lang.String)` | The former targets both, the latter only one |

### Line measurement and structure

| Target | Given | When | Then |
|---|---|---|---|
| Line classes ([Line Measurement](07-scan-and-measure.md)) | A line with `//` inside a string, a blank line inside a text block, a code line with a trailing comment, a continuation of an unclosed block comment | Measure | `CODE`, `BLANK`, `CODE`, `COMMENT` respectively |
| Line counts | A file without a final newline / a file ending with a newline | Measure | In both, the total matches the line count an editor shows |
| Count totals | Any file | Measure | The sum of the six categories matches the file total for each of code, comment and blank |
| Method ranges | A method with 2 annotation lines, 1 declaration line, 3 body lines and 1 closing brace line | Measure | 7 lines of in-method code |
| 〃 | An abstract method, a `default` method, a record compact constructor, a method in an enum constant body | Analyse structure | Each is recorded as one method. The record component list and the enum constant list are out-of-method |
| Line attribution | After method A: 2 blank lines, 3 Javadoc lines, 1 annotation line, the declaration of method B | Measure | The blank lines and Javadoc count as in-method lines of method B |
| 〃 | Blank lines and comments after the closing brace of the last class | Measure | Unattributed |
| 〃 | A comment just before a field declaration | Measure | Out-of-method comment |
| Implicit roles ([Signatures](08-signatures.md)) | A simple getter, a getter with logging, a constructor with parameters in a `@Service` class, a getter specified as an entry point method | Analyse structure | `GETTER_SETTER`, `NORMAL`, `INJECT_CONSTRUCTOR`, `ENTRY_POINT` respectively |
| Files that cannot be parsed | One file with a syntax error | `analyze` | Its lines go into the `UNPARSED` bucket, the reason appears in the Items to review section of the report, the results of other files do not change, and the exit code is 0 |
| Agreement with cloc | 19.10 | 19.10 | 19.10 |

### Call graph and reachability

| Target | Given | When | Then |
|---|---|---|---|
| Calls across modules ([Call Graph](09-call-graph.md), [Reachability](10-reach.md)) | A Controller in module A calls a Service in module B | `analyze` | The Service methods of B are included in the feature's reach |
| Cycles | Two methods calling each other | `analyze` | Analysis finishes, and each is recorded once as reached |
| Call sites | Inside reached method X, `y()` is called from 2 places | `analyze` | 2 call sites from X to y are recorded with line numbers, and y's `callCount` for that feature is 2 |
| Lambdas and method references | A method containing `list.forEach(x -> service.handle(x))` and `this::process` | `analyze` | Call sites from the enclosing method to `service.handle` and `process` are recorded |
| Dispatch expansion | A Controller calls the abstract method `pay` of the interface `PaymentService`, which has 2 implementations | `analyze` | The `pay` of both implementations is reached. The expression has 3 call sites, to the 2 implementations and to the declaration `PaymentService#pay`, and the `dispatchTargetCount` of each record is 3 (chapter 9) |
| Extension point that adds calls | A test `CallEdgeContributor` that only adds one caller → callee pair is registered | Build the call graph | The added call is reflected in reach |
| Unresolved | A call by reflection and a call to an external library method without dependency JARs | `analyze` | Calls that cannot be resolved are recorded as unresolved with call site and reason (which calls become unresolved or external is in chapter 9) |
| Effect of dependency JARs | A call to an overload taking an external library type as an argument | `analyze` with / without dependency JARs | With them, the callee is decided uniquely and there are fewer unresolved calls than without |
| Unreached | A public method called from nowhere | `analyze` | It is recorded as unreached, and its lines go into the `UNREACHED` bucket |
| Implicit link | Feature F reaches `OrderService.place`, and the DI constructor of `OrderService` has no caller | `analyze` | The DI constructor is linked to F as `IMPLICIT_CLASS_FALLBACK`. Getters of a class no feature reaches are unreached |
| Reach kind of entry point methods | A method that is an entry point method of feature F and is also called from inside F | `analyze` | The reach kind is `ENTRY_POINT` |
| Shortest path | Two paths from entry point method E: E → A → C and E → B → C | `analyze` | E → A → C is recorded as C's shortest path |
| Deterministic results | The same fixture | Analyse twice | The call graph, reach and shortest paths are the same |

### Allocation and reconciliation

| Target | Given | When | Then |
|---|---|---|---|
| Platform ([Allocation](11-allocation.md)) | `*Util` classes are specified as platform, and feature F reaches one of their methods | Allocate | The method's lines go into the `PLATFORM` bucket, not into F |
| `EQUAL_REACH` | A 10-line method reached by features F1, F2 and F3 | Allocate | Each feature gets 10/3 lines |
| `CALL_COUNT` | A 9-line method called from 2 places in F1 and 1 place in F2 | Allocate | F1 gets 6 lines, F2 gets 3 lines |
| 〃 | A DI constructor linked only to F by `IMPLICIT_CLASS_FALLBACK` | Allocate | All its lines go to F, and no division by zero occurs |
| Out-of-method lines | A file whose in-method lines went 30 to F1 and 10 to F2, with 8 out-of-method lines | Allocate | The 8 out-of-method lines go 6 to F1 and 2 to F2 |
| 〃 | A file of a DTO class with only fields | Allocate | All lines go to `UNREACHED` |
| The 4 buckets | A fixture with one each of an unreached method, a comment at the end of a file, and a file that cannot be parsed | `analyze` | Their lines go into `UNREACHED`, `UNATTRIBUTED` and `UNPARSED` respectively |
| Exact values and display | 10 lines split equally among 3 features | Allocate | The exact values sum to 10 and reconciliation is OK. The display shows three 3.33 values, with a note of the display difference 0.01 |
| Reconciliation regardless of mode | The same fixture | Allocate with `EQUAL_REACH` and with `CALL_COUNT` | Reconciliation is OK in both |
| Breakdown | Feature F with a method only it reaches, a method shared with other features, and an implicitly linked getter | Allocate | F has the three breakdown parts `DIRECT`, `ALLOCATED` and `IMPLICIT`, and their sum equals F's size |
| Reconciliation NG | Allocation tampered with for testing so that one line drops out of the buckets | `analyze` | All output files are created, the summary shows `NG` and the difference, exit code 2 |
| Regenerating with report ([report](13-report-command.md)) | Intermediate data analysed with `EQUAL_REACH` | `report` with `CALL_COUNT` | The `CALL_COUNT` result comes out without rereading the sources. The run ID is new, and the source run ID is recorded in the method section |
| 〃 | An entry point definition different from the intermediate data | `report` | Exit code 1 |

### Output and terminal

| Target | Given | When | Then |
|---|---|---|---|
| Run directories ([Outputs](12-outputs.md)) | The same output directory | Analyse twice | Two directories with different run IDs are created, and the first output does not change |
| Output formats | Formats `jsonl,csv,md` specified | `analyze` | Files in the 3 formats are created, and the per-feature size values match in every format |
| Intermediate data | Any fixture | `analyze` | Every record of the intermediate data has `runId` and `rulesetVersion`, and `report` can redo the allocation from this intermediate data alone. Only `run.json` has the format version `schemaVersion` |
| csv quoting | A signature containing a comma in its parameters, `cherry.A#m(java.lang.String,int)` | `analyze` | It is quoted as one field in csv, and columns do not shift with a common csv reader |
| csv values | Values with commas, quotes, newlines, or starting with `=` | `analyze` | Written according to the quoting and formula prevention of chapter 12 |
| Language | `--lang en` | `analyze` | The headings and descriptions of the 6 sections of the report are in English, and the numbers are the same as in Japanese |
| 〃 | `--lang ja` | `analyze` | The 3 progress lines and the summary are shown in Japanese, and the reconciliation result is shown as the text `OK` or `NG` |
| Exit codes ([Command Line](05-cli.md)) | A subcommand that does not exist | Start | The list of subcommands is shown, exit code 1 |
| 〃 | Valid input / input error / reconciliation mismatch / unexpected exception in a component | `analyze` | Exit codes 0, 1, 2 and 3 respectively |

### Entry point candidates

| Target | Given | When | Then |
|---|---|---|---|
| Candidate kinds ([suggest-entrypoints](14-suggest-entrypoints.md)) | A fixture with Controllers and event listeners (`suggest-basic`) | `suggest-entrypoints` | Candidates of the kinds in chapter 14 appear in the template, and the template can be passed to `analyze` unchanged and is read |
| Composed annotations | `suggest-composed` | `suggest-entrypoints` | Composed annotations are followed transitively and picked |
| Boundaries | `suggest-edge` | `suggest-entrypoints` | Nothing that should not be picked is picked. The `_2` suffix of provisional feature IDs, truncation and word splitting follow chapter 14 |
| No candidates | `suggest-none` | `suggest-entrypoints` | "No candidates" is shown, an empty template is written, exit code 0 |
| Output destination | The template output already exists | `suggest-entrypoints` | Exit code 1 (no overwrite) |
| Read-back | A written template | Read with `DefinitionLoader` | It is read as is and gives the same values |
| Deterministic results | The same input | Run twice | Same content |

The acceptance criteria for self-analysis are defined in 20.11 of [Release and Distribution](20-release.md).

## 19.15 Build order

First, a thin end-to-end slice (walking skeleton) is built, and then each stage is deepened. This touches the high-risk Java 25 source analysis and reachability analysis early, and fixes first the form in which "sum of features + platform bucket + unreached/unattributed buckets = total" holds.

Alternatives rejected: building components in order of risk, or in dependency order. Both leave end-to-end reconciliation checkable only at the end.

1. **Walking skeleton**: start `fsa analyze` with `fixtures/walking-skeleton/` (19.7) as input, pass through ① size measurement → ② reachability analysis → ③ allocation and aggregation with a minimal setup, produce an md summary report allocated with `EQUAL_REACH`, and confirm with an end-to-end test (`AnalyzeEndToEndTest`) that reconciliation is OK. The Gradle build configuration (`./gradlew check` including Spotless, Error Prone and JaCoCo) and the three-OS CI are also built in this slice. Nothing else proceeds until `./gradlew check` (including the end-to-end test that runs the CLI against this fixture) passes.
2. After the walking skeleton, the following work units are built one at a time in order. The order is by risk, highest first.

| Order | Work unit | Content | Depends on |
|---|---|---|---|
| 1 | Walking skeleton | Item 1 above | — |
| 2 | Complete size measurement | Line classes, method ranges, attribution, implicit roles, files that cannot be parsed, comparison with cloc (chapters 7, 8) | 1 |
| 3 | Complete inputs | Entry point definition, platform definition, config file, module detection, dependency JARs (chapters 5, 6) | 1 |
| 4 | Complete reachability analysis | Type resolution, dispatch expansion, constructors, lambdas, unresolved calls, implicit link, shortest paths (chapters 9, 10) | 1, 2, 3 |
| 5 | Complete allocation and output | Platform, the two modes, out-of-method ratio, breakdown, reconciliation, all output formats, `report` (chapters 11–13) | 2, 3, 4 |
| 6 | Entry point candidates | `suggest-entrypoints` (chapter 14) | 2, 3 |
| 7 | Finishing the distribution | Executable JAR, bundling LICENSE and NOTICE, README, release procedure (chapter 20) | 5, 6 |

- Dependencies between units are only those the code and tests really need. Units without dependencies are not built at the same time either; they are built one at a time in order.
- Completion of each unit is confirmed by the last commit of that unit passing the three-OS CI.

## 19.16 CI

CI is the GitHub Actions workflow `.github/workflows/ci.yml`.

| Item | Decision |
|---|---|
| Triggers | `push` to `main`, `pull_request` targeting `main`, `workflow_dispatch` (manual) |
| Default permissions | `contents: read`. No secrets are used |
| Pinning Actions | All pinned by commit SHA, with the version in a comment (table below) |
| Checking out sources | `actions/checkout` with `persist-credentials: false` |

Actions used:

| Action | Version | SHA |
|---|---|---|
| `actions/checkout` | v7.0.1 | `3d3c42e5aac5ba805825da76410c181273ba90b1` |
| `actions/setup-java` | v6.3.0 | `d1374f8ac74474200d16ef8ecee22c7ae7a51880` |
| `gradle/actions/setup-gradle` | v6.4.1 | `8da46b539cd8fe6ab27ca75128919a18d757604c` |
| `gradle/actions/dependency-submission` | v6.4.1 | `8da46b539cd8fe6ab27ca75128919a18d757604c` |
| `actions/upload-artifact` | v7.0.2 | `cf430e030ddbb5b0abf93d22962f4752f3646cd9` |
| `actions/download-artifact` (`release.yml` only) | v8.0.2 | `9000827ccba6bdab643e8b6fd33ac0654aef8333` |

### The `check` job

- Runs in a matrix of `ubuntu-24.04`, `macos-15` and `windows-2025` (runner versions are pinned; `*-latest` is not used), with `fail-fast: false` so that the other OSes run to the end even if one fails. The job limit is 20 minutes, and the shell is `bash`, including on Windows.
- Steps:
  1. Check out the sources (`persist-credentials: false`).
  2. Install Java 25 (`distribution: temurin`, `java-version: "25"`).
  3. Validate the Wrapper and set up caching with `gradle/actions/setup-gradle`.
  4. Linux only: install cloc 2.12 pinned by version and SHA-256, and check `cloc --version` (19.10).
  5. `./gradlew check --console=plain` (the environment variables `FSA_REQUIRE_CLOC` and `FSA_CLOC_LIVE` are `true` on Linux and `false` on macOS and Windows).
  6. `./gradlew bootJar --console=plain`.
  7. Check that the executable JAR starts: get the version with `v="$(./gradlew -q printVersion | tr -d '\r')"`, and check that `build/libs/feature-scale-analyzer-$v.jar` exists, that the output of `java -jar … --version` (with CR removed) contains the version, and that `java -jar … --help` ends with exit code 0.
  8. Regardless of success (`if: always()`), save the test results and the JaCoCo report (`build/reports/tests/`, `build/test-results/`, `build/reports/jacoco/`) as `reports-<OS>` for 14 days (`if-no-files-found: warn`).

### The `dependency-submission` job

- Runs only on `push` to `main`, on `ubuntu-24.04`. The limit is 15 minutes.
- Only this job gets write permission (`contents: write`).
- It checks out the sources, installs Java 25, and sends Gradle's dependency list to GitHub's dependency graph with `gradle/actions/dependency-submission` (19.5).

## 19.17 Branches and merging

- Development is trunk-based on a single `main`. No long-lived branches (`develop`, release branches) are created. Work is committed directly to `main`, without squashing, keeping individual commits.
- There is one developer, so pull request review is not required.
- `main` is protected by a GitHub Ruleset that forbids only force pushes (`non_fast_forward`) and deletion (`deletion`), and direct pushes remain possible. CI is not a required status check; the three-OS CI result is checked after every push, and a failure is fixed before the next piece of work.
- Commits on `main` must pass the CI on all three OSes. The exception is a commit containing only failing tests, written first for the allocation rules and reconciliation. Such a commit is allowed to fail CI, and the next implementation commit brings it back to passing. At most one consecutive commit may be allowed to fail, and CI gives it no special treatment.
