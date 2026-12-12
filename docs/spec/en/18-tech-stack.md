# 18. Technology Choices

[Contents](00-README.md)

This chapter defines the language, runtime and build tool used to build fsa, the bundled libraries and their versions, the tools used only at build time, dependency locking, how licenses are checked, and the policy on vulnerabilities. The component structure is defined in [Components and Design Decisions](17-architecture.md), how the tools are used (formatting, static analysis, tests, CI) in [Development Practices and Testing](19-development.md), and how the distribution is made in [Release and Distribution](20-release.md).

## 18.1 Language and runtime

| Item | Choice |
|---|---|
| Language | Java 25 |
| Compilation | Fixed to Java 25 with the Gradle toolchain, with `options.release = 25`. The source encoding is `options.encoding = "UTF-8"`. `-Werror` and `-Xlint:all,-processing,-serial` turn every warning into an error |
| Parser language level | JavaParser's `ParserConfiguration.LanguageLevel.JAVA_25` |
| User runtime | A Java 25 runtime (JRE or JDK). Started with `java -jar` |
| Network at run time | None ([Non-Functional Requirements](16-non-functional.md)) |

## 18.2 Build

| Item | Choice |
|---|---|
| Build tool | Gradle (Kotlin DSL). One root project (`rootProject.name = "feature-scale-analyzer"`, `group = "cherry.fsa"`) |
| Gradle Wrapper | 9.9.4. `gradlew`, `gradlew.bat` and the Wrapper jar are in the repository |
| Wrapper pinning | `gradle/wrapper/gradle-wrapper.properties` contains `distributionUrl=https\://services.gradle.org/distributions/gradle-9.9.4-bin.zip`, the official `distributionSha256Sum=b2e9488498a2495d12f499d55c9a16fc48b1961ef051d384e13276e333de9f9b`, and `validateDistributionUrl=true` |
| Where dependency versions live | Version Catalog (`gradle/libs.versions.toml`). Every version is written there |
| Build support | `buildSrc` (Kotlin). It holds the pure functions that assemble NOTICE and the license texts (`cherry.fsa.notice`) and their tests. `buildSrc/settings.gradle.kts` reads the same Version Catalog as the main build (`../gradle/libs.versions.toml`) |
| Dependency source | Maven Central (`buildSrc` also uses the Gradle Plugin Portal) |

- The Wrapper jar, `gradlew` and `gradlew.bat` are generated with `./gradlew wrapper --gradle-version <version> --gradle-distribution-sha256-sum <official value>` and are never written by hand. The SHA-256 of the Wrapper jar is also compared with the official value.
- Libraries covered by Spring Boot's dependency management (BOM, `spring-boot-dependencies`) (Jackson, Logback, SLF4J, JUnit, AssertJ and so on) have no version in the Version Catalog and follow the BOM. Libraries the BOM does not manage (picocli, JavaParser, guava and so on) have their versions in the Version Catalog.

## 18.3 Bundled libraries

The libraries in the distribution (the executable JAR) are those in the following table. Direct dependencies are declared as `implementation` in `build.gradle.kts`, with versions decided by the rules of 18.2.

| Library | Version | Purpose | Chosen license | Reason for choice |
|---|---|---|---|---|
| Spring Boot (`spring-boot-starter`, no web) | 4.2.0 | Application foundation, component registration, logging switching, exit code | Apache-2.0 | No need to hand-make component assembly and the exit mechanism ([ADR-010](17-architecture.md)) |
| picocli, picocli-spring-boot-starter | 4.7.7 | Parsing subcommands and arguments, `--help`, `--version`, argument validation | Apache-2.0 | Has subcommands and validation, and connects to Spring through `PicocliSpringFactory` |
| JavaParser (`javaparser-core`) | 3.28.2 | Parsing Java sources (language level `JAVA_25`) | Apache-2.0 (from LGPL-3.0 OR Apache-2.0) | Reads the Java 25 syntax and can be bundled ([ADR-011](17-architecture.md)) |
| JavaParser symbol solver (`javaparser-symbol-solver-core`) | 3.28.2 (same version as `javaparser-core`) | Resolving callee types | Apache-2.0 (from LGPL-3.0 OR Apache-2.0) | A type-resolution component by the same authors as the syntax tree, which also resolves lambdas and generics ([ADR-012](17-architecture.md)) |
| Jackson 3 (`tools.jackson.core:jackson-databind`) | 3.1.8 (Spring Boot BOM) | Reading JSON, writing json and jsonl | Apache-2.0 | Same API as the YAML and CSV extensions |
| Jackson 3 (`tools.jackson.dataformat:jackson-dataformat-yaml`) | 3.1.8 (BOM) | Reading and writing YAML | Apache-2.0 | Same as above |
| Jackson 3 (`tools.jackson.dataformat:jackson-dataformat-csv`) | 3.1.8 (BOM) | Reading the CSV platform definition, writing the result csv | Apache-2.0 | Same as above |
| guava | 33.8.0-jre | Transitive dependency of the symbol solver | Apache-2.0 | Instead of 33.6.0-jre required by the JavaParser pom, a version at or above the one with vulnerability GHSA-xxph-c9ww-hj94 fixed is used through constraints (18.5, 18.7) |

The following are also bundled as transitive dependencies (versions locked by `gradle.lockfile`; 18.5).

| Library | Version | Why it is included | Chosen license |
|---|---|---|---|
| Spring Framework (`spring-core`, `spring-beans`, `spring-context`, `spring-aop`, `spring-expression`) | 7.1.0 | Spring Boot | Apache-2.0 |
| `spring-boot`, `spring-boot-autoconfigure`, `spring-boot-starter-logging` | 4.2.0 | Spring Boot | Apache-2.0 |
| `spring-boot-loader` | 4.2.0 (same as Spring Boot) | The launcher of the executable JAR. It goes into the JAR root (`org/springframework/boot/loader/**`), not into `BOOT-INF/lib` | Apache-2.0 |
| Logback (`logback-classic`, `logback-core`) | 1.6.6 | Spring Boot's default logging | EPL-2.0 (from EPL-2.0 OR LGPL-2.1-only) |
| SLF4J (`slf4j-api`, `jul-to-slf4j`) | 2.0.20 | Logging API | MIT |
| `log4j-api`, `log4j-to-slf4j` | 2.26.1 | Spring Boot's logging bridge | Apache-2.0 |
| `jakarta.annotation-api` | 3.0.0 | Spring Boot | EPL-2.0 (from EPL-2.0 OR GPL-2.0-with-classpath-exception) |
| `commons-logging` | 1.4.0 | Spring Framework | Apache-2.0 |
| `micrometer-commons`, `micrometer-observation` | 1.18.0 | Spring Framework | Apache-2.0 |
| `jspecify` | 1.0.1 | Spring Framework | Apache-2.0 |
| `org.yaml:snakeyaml` | 2.7 | Spring Boot | Apache-2.0 |
| `org.snakeyaml:snakeyaml-engine` | 3.0.1 | jackson-dataformat-yaml | Apache-2.0 |
| `jackson-core` | 3.1.8 | Jackson 3 | Apache-2.0 |
| `com.fasterxml.jackson.core:jackson-annotations` | 2.21 | Jackson 3 | Apache-2.0 |
| `javassist` | 3.31.0-GA | symbol solver (reads the class file bytes of dependency JARs) | Apache-2.0 (from MPL-1.1 OR LGPL-2.1-or-later OR Apache-2.0) |
| `failureaccess`, `listenablefuture` (empty JAR) | 1.0.3, 9999.0-empty-to-avoid-conflict-with-guava | guava | Apache-2.0 |
| `error_prone_annotations` | 2.52.0 | guava (annotations only) | Apache-2.0 |
| `j2objc-annotations` | 3.1 | guava (annotations only) | Apache-2.0 |
| `checker-qual` | 3.55.1 | symbol solver (annotations only) | MIT |

- Rules for using the libraries:
  - For reading YAML, a snakeyaml-engine `LoadSettings` is built with `setCodePointLimit(10 * 1024 * 1024)` and passed, so that YAML over 3 MB can be read. Anchors and tags are checked event by event by a small subclass of `YAMLParser` over the snakeyaml-engine events, and duplicate keys are collected by fsa's own code with Jackson's default detection turned off ([Input Formats](06-inputs.md)).
  - JSON and YAML reading with positions (line, column) builds fsa's own tree (`DocumentNode`) from Jackson's token reader (`JsonParser`).
  - Jackson's default typing and `@JsonTypeInfo` are not used.
  - Jackson's `ORDER_MAP_ENTRIES_BY_KEYS` and `SORT_PROPERTIES_ALPHABETICALLY` are used to sort the output for digests.
  - Logging uses Logback with `logback-spring.xml`, with standard error as the only appender. The default level is "nothing" (`logging.level.root: "OFF"`); only with `--verbose` is `cherry.fsa` at DEBUG and the rest at WARN.
  - Spring Boot configuration is written in `application.yml`, with `spring.main.web-application-type: none`, `banner-mode: "off"` and `log-startup-info: false`.

### 18.3.1 Standard library and own implementations

The following are built with the Java standard library or small own implementations, without adding libraries.

| Target | Choice | Why no library |
|---|---|---|
| Fractions | `core.Fraction` (`java.math.BigInteger`) | The standard library suffices. `double` breaks reconciliation through rounding errors ([ADR-020](17-architecture.md)) |
| Character encoding | The standard library's UTF-8 decoder (configured to replace malformed bytes) | The standard library suffices |
| Reading `pom.xml` | JDK StAX (`javax.xml.stream.XMLInputFactory`) | No need for DOM or a Maven model library |
| Reading `settings.gradle(.kts)` | Own lexical reader | The Gradle Tooling API starts Gradle, which can cause network access |
| glob | Own conversion to regular expressions (`core.Glob`) | Own rules applied to `/`-separated relative paths, to give the same result on all three OSes. Neither the JDK's `FileSystem.getPathMatcher` nor a glob library is used ([ADR-021](17-architecture.md)) |
| Writing md | Own (`StringBuilder`) | No need for a Markdown library |
| digest | JDK `MessageDigest` (SHA-256) | The standard library suffices |
| Annotation attributes (paths in `suggest-entrypoints` descriptions) | Only string literals are read from the JavaParser syntax tree | No need for the type-resolution component |
| Executable JAR | `bootJar` of the Spring Boot Gradle plugin | No need for shadow or similar plugins |
| NOTICE and license texts | Own tasks in `build.gradle.kts` and pure Kotlin functions in `buildSrc` | No external license plugin, and the assembly rules can be tested |

## 18.4 Tools used only at build time

The following are not in the distribution. They are therefore outside the license constraint on bundled libraries (18.6).

| Tool | Version | Purpose |
|---|---|---|
| Gradle (Wrapper) | 9.9.4 | Build |
| Spring Boot Gradle plugin (`org.springframework.boot`) | 4.2.0 | Makes the executable JAR (`bootJar`) |
| Spotless (`com.diffplug.spotless`) | 8.12.0 | Formatting and license header checks |
| palantir-java-format | 2.103.0 | Java formatting rules |
| Error Prone (`error_prone_core`) | 2.53.0 | Static analysis at compile time |
| Error Prone Gradle plugin (`net.ltgt.errorprone`) | 5.2.0 | Connects Error Prone to compilation |
| NullAway (`com.uber.nullaway:nullaway`) | 0.14.4 | Error Prone plugin that finds null errors when compiling main (MIT) |
| JaCoCo | 0.8.16 | Line coverage measurement |
| JUnit Jupiter (`junit-jupiter`, `junit-platform-launcher`) | Spring Boot 4.2.0 BOM (6.1.3) | Tests |
| AssertJ (`assertj-core`) | BOM (3.27.7) | Test assertions |
| ArchUnit | 1.5.1 | Tests of component boundaries and the network ban |
| `spring-boot-test` | BOM (4.2.0) | Startup tests |
| cloc | 2.12 | Comparison target for line classification (tests only) |
| commons-lang3 | 3.22.0 | A build script classpath dependency brought in by the Spring Boot Gradle plugin through `commons-compress` (18.7) |

- Formatting applies palantir-java-format through Spotless. For static analysis only Error Prone (and its plugin NullAway) is enabled at compile time; Checkstyle and SpotBugs are not used.
- NullAway is put in the `errorprone` configuration and is not on the `runtimeClasspath`. The distribution, the list of bundled libraries and `NOTICE` do not change.
- JSpecify (`org.jspecify:jspecify`), which provides the null annotations (`@NullMarked`, `@Nullable`), is declared directly with `compileOnly` for compilation only, and its version is aligned with the version already bundled transitively (1.0.1 in the table of 18.3, brought in through Spring Framework). At runtime the transitively bundled one is used, and the direct declaration does not change the contents of the distribution.
- cloc is installed in the CI Linux job with its version and SHA-256 (`621592d34f835ef178115a1643f15ebc8e73ec1d47b5484c46376fc15b78f03e`) pinned. For environments without cloc, a saved cloc result (`src/test/resources/cloc/expected.csv`, with the cloc version in line 1) is also kept and compared against. When the cloc version is raised, `expected.csv` is regenerated and both are changed together.
- How the tools are used and the test rules are defined in [Development Practices and Testing](19-development.md).

## 18.5 Dependency locking

- The dependencies of the distribution (`runtimeClasspath`) and the dedicated configuration `bootLoader` for the launcher that goes into the JAR root (which resolves only `spring-boot-loader`) are locked, including transitive dependencies, with Gradle dependency locking (`resolutionStrategy.activateDependencyLocking()`). The lock files `gradle.lockfile` and `settings-gradle.lockfile` are in the repository.
- Lock files are regenerated with `./gradlew :dependencies --write-locks` (or `--update-locks`) and never written by hand.
- Dependencies of tests, Error Prone (including NullAway), plugins and `buildSrc` are not locked.
- To raise the version of a transitive dependency, the direct dependency declarations are left unchanged, and a dependency constraint (`constraints`) with a reason (`because`) raises it. The version is written in the Version Catalog.

```kotlin
dependencies {
    constraints {
        implementation(libs.guava) {
            because("GHSA-xxph-c9ww-hj94 の対策（同梱）")
        }
    }
}
```

## 18.6 License checks

### 18.6.1 Rules

- fsa itself is published and distributed under the Apache License 2.0.
- Only libraries under licenses compatible with the Apache License 2.0 are bundled in the distribution, and their licenses are checked before adoption. Tools used only at build time are outside this rule.
- The allowed licenses are `Apache-2.0`, `EPL-2.0` and `MIT` (`Allowlist.ALLOWED_LICENSES` in `buildSrc`), and the text of each is in `gradle/licenses/<license>.txt`.
- For a dependency offered under several licenses, the Apache-2.0 side is chosen if there is one (JavaParser, the symbol solver, javassist). If there is no Apache-2.0 side, the EPL-2.0 side is chosen (Logback, jakarta.annotation-api). EPL-2.0 dependencies are bundled unmodified and listed in NOTICE. MIT dependencies are bundled as compatible and listed in NOTICE.
- A dependency under a license incompatible with Apache-2.0 is not adopted.

### 18.6.2 Allowlist

Each bundled dependency is recorded as one line in the allowlist `gradle/runtime-dependency-allowlist.csv`. The columns are as follows.

| Column | Content |
|---|---|
| `module` | `group:artifact` |
| `version` | Version |
| `license` | The license the dependency declares (joined with `OR` if several) |
| `chosenLicense` | The chosen license (one of the three of 18.6.1) |
| `networkCapable` | Whether it has network capabilities (`yes`/`no`, with an explanation and how they are kept unused) |
| `conditions` | Bundling conditions (unmodified, listed in NOTICE, and so on) |
| `checkedAt` | Date checked |

The list has 39 lines; the chosen licenses are Apache-2.0 for 33, EPL-2.0 for 3 and MIT for 3. The 7 with `networkCapable` `yes` are bundled on the condition that the capability is not used, is disabled by configuration, or has its references forbidden by ArchUnit.

| Dependency | Network capability | How it is kept unused |
|---|---|---|
| `logback-classic`, `logback-core` | Remote appenders (SocketAppender, SMTPAppender and so on) | `logback-spring.xml` uses only the standard error appender |
| `guava` | `com.google.common.io.Resources` reads URLs | Not used. Forbidden by ArchUnit together with `com.google.common.net` |
| `spring-boot` | Web server startup | The web application type is fixed to none, and no web starter is included |
| `spring-boot-autoconfigure` | Auto-configuration of networking components | Auto-configuration is not enabled |
| `spring-context` | JNDI and RMI integration | Not used. References from our own code are forbidden by ArchUnit |
| `spring-core` | Reading URL resources | Only the classpath is read |

### 18.6.3 Checks in the build

`./gradlew check` includes the following tasks, and the build stops if any fails.

| Task | What it checks |
|---|---|
| `checkRuntimeDependencyAllowlist` | Every dependency of `runtimeClasspath` is in the list, the versions match, and `chosenLicense` is not empty. The header and the number of columns of the list are also checked. Dependencies in the list that are not used produce a warning |
| `generateNotice`, `checkNotice` | Builds NOTICE from the list and the poms and jars of the resolved dependencies (`runtimeClasspath` and `bootLoader`), and checks that it is byte-identical to the repository's `NOTICE` |
| `collectThirdPartyLicenses` | Collects the notice files in the dependency jars (up to 1 MB each) and the texts of the chosen licenses, in the form that goes into `META-INF/licenses/` of the JAR |
| `bootJarTest` | Checks the content of the executable JAR (`BOOT-INF/lib` matching the list, `LICENSE` and `NOTICE`, the version of the bundled guava, and so on) |

- `NOTICE` is UTF-8 (no BOM) with LF, lists dependencies in lexicographic order of coordinates, and for each dependency gives the name, the chosen license (and what it was chosen from), the location of the license text, the location of the source, and the copied notice files.
- The versions of the distribution dependencies are cross-checked in three places: the list, `NOTICE` and the JAR content. The list and `NOTICE` are changed in the same change that raises a version.
- The executable JAR does not include Spring Boot's jarmode tools (`spring-boot-jarmode-tools`) (`includeTools = false`), to keep the bundled content limited to what is in the list.

### 18.6.4 Adding a dependency or raising a version

1. Check compatibility with Apache-2.0 in the `META-INF` of the new dependency's or version's jar (LICENSE, `Bundle-License` in MANIFEST) and in `<licenses>` of the pom (or the parent pom if absent). Do the same when transitive dependencies are added.
2. Write the version, license, chosen license, `networkCapable` and `checkedAt` in the list.
3. Rewrite `NOTICE` with the result of `./gradlew generateNotice`.
4. If the license is incompatible, do not adopt it.

## 18.7 Vulnerability policy

- For a vulnerability in a bundled library, the first fixed version is the lower bound, and a version at or above it is used. Newer versions are taken in on Dependabot notifications.
- Transitive dependencies that change along with a version change (with guava 33.8.0-jre, `error_prone_annotations` is 2.52.0) are accepted as resolved, and the versions of other dependencies are not changed.
- Transitive dependencies are raised with `constraints`, without changing the direct dependency declarations (18.5). For the bundled guava, the lower bound is 33.7.2-jre, the first version with GHSA-xxph-c9ww-hj94 fixed (the version used is the one in the 18.3 table), and `bootJarTest` checks that the guava in the distributed JAR is at or above the lower bound (33.7.2 or later).
- Vulnerabilities in build-time-only dependencies that are not in the distribution are also fixed by moving to a fixed version or later through the configuration that brings them in (found with `buildEnvironment` and `dependencyInsight`). commons-lang3 on the build script classpath uses a version at or above the one that fixes GHSA-j288-q9x7-2f5v (3.22.0 in the 18.4 table), as follows. Newer versions are taken in on Dependabot notifications. The dependency list of the distribution and `NOTICE` do not change.

```kotlin
buildscript {
    dependencies {
        constraints {
            classpath(libs.commons.lang3) {
                because("GHSA-j288-q9x7-2f5v の対策（ビルドの時だけ）")
            }
        }
    }
}
```

- Only when raising a build-time-only dependency would break a tool is evidence gathered that it is not in the distribution (`dependencyInsight` on `runtimeClasspath` and `bootLoader` reports "not found", the name and output of the configuration that brings it in, and `unzip -l` shows it is not in `BOOT-INF/lib` of the JAR), and the alert is closed as "not used".
- Dependency updates are notified by Dependabot once a week as pull requests (`gradle` and `github-actions`, at most 5 open each, commit message prefixes 「依存の更新」 and 「Actions の更新」). The developer decides whether to merge them.
- The CI `dependency-submission` job (`gradle/actions/dependency-submission`) sends the dependency list of the whole build (including the plugin classpath) to GitHub's dependency graph and receives alerts for known vulnerabilities (Dependabot alerts). Only the dependency list is sent, never the analysed code or analysis results. This job runs only on pushes to `main`, and only this job gets write permission (`contents: write`).
- As a precondition for a release, after `dependency-submission` succeeds, the number of open Dependabot alerts is checked to be 0 (`gh api repos/{owner}/{repo}/dependabot/alerts?state=open`) ([Release and Distribution](20-release.md)).
- Every GitHub Action is pinned by commit SHA (40 characters) with a version comment. That the SHA points to the version tag in the official repository is checked with `gh api` (`repos/<owner>/<action>/git/ref/tags/<tag>`). When raising a major version, the official release notes are read to confirm that changes in inputs, outputs and default behaviour do not affect how the workflows use it.
- The artifact transfer Actions are `actions/upload-artifact` v7.0.2 (`cf430e030ddbb5b0abf93d22962f4752f3646cd9`) and `actions/download-artifact` v8.0.2 (`9000827ccba6bdab643e8b6fd33ac0654aef8333`). As a rule upload and download use the same major version; when a new major of one does not exist yet, they may be mixed after confirming in the release notes that the combination is not affected.

## 18.8 Technologies not adopted

| Target | Not adopted | Reason |
|---|---|---|
| Parsing | The javac syntax tree API | Users would need a JDK, and the API is low level |
| Parsing | Eclipse JDT | EPL-2.0, which needs care for bundling |
| Parsing | Spoon | Kept only as a fallback candidate in case JavaParser cannot support Java 25 |
| Argument parsing | Spring Boot's `ApplicationArguments` alone | No subcommands, `--help` or validation |
| Logging | Switching to Log4j2 | Spring Boot's default Logback suffices, and the bundled content does not grow |
| Formatting | google-java-format, no automatic formatting | palantir-java-format is chosen |
| Static analysis | Checkstyle, SpotBugs | Error Prone alone suffices |
| Executable JAR | shadow and similar plugins | Spring Boot's `bootJar` suffices |
| License notices | External license plugins | Built and tested with own tasks and `buildSrc` functions |
| Reading build definitions | Gradle Tooling API, Maven model libraries | Starting Gradle can cause network access / StAX suffices |
| License constraint | Limiting build-time-only tools to Apache-2.0-compatible licenses too | They are not in the distribution, so they are unrelated to the purpose of the constraint |
