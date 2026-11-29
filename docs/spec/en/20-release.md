# 20. Release and Distribution

[Contents](00-README.md)

fsa is not deployed to servers; it is a CLI that developers run manually on their own PCs. This chapter defines versioning, the content of the distribution, the release procedure, rollback, the user documentation and the self-analysis sample. The common build and CI practices are defined in [Development Practices and Testing](19-development.md).

## 20.1 Versioning

- Versions follow semantic versioning (`MAJOR.MINOR.PATCH`). Alternative rejected: date-based versions.
- The first version is `0.1.0`.
- The single place for the version is `version` in `build.gradle.kts`. It is embedded into `fsa-version.properties` at build time, and `--version` prints `fsa <version>`. `./gradlew -q printVersion` prints only the version on one line.
- Each release tags a commit on `main` with `v<MAJOR>.<MINOR>.<PATCH>`.
- How the version moves:
  - During development before the first version it is `0.1.0-SNAPSHOT`, and it becomes `0.1.0` when preparing the first release.
  - After a release, `version` stays at the released version, and when the next change starts it is raised directly to the version that will ship that change (for a bug fix, the version with the patch raised). After the first version, the `-SNAPSHOT` suffix is not used.
  - A version that has not yet been tagged and published may be fixed without raising the version (this is not reuse of a version). Published tags and versions are never reused.
- When the version is raised, check `./gradlew -q printVersion`, that `build/libs/feature-scale-analyzer-<version>.jar` is created, and that `java -jar … --version` prints `fsa <version>`. The JAR names in the command and installation examples of the README and the sample README are updated to the new version, and a search confirms that no JAR name of the previous version remains (tables comparing past versions excepted).

## 20.2 Compatibility policy

- Changes to external contracts such as commands, definition files, config files and outputs are reflected in the tool version.
- Until 1.0.0, incompatible changes may be made to command options, definition files and output shapes. This is stated at the top of the README.
- The format version of the intermediate data is `schemaVersion` (`"1.0"`) in `intermediate/run.json`. An incompatible change raises the major number; adding fields is a compatible change (readers ignore unknown fields). The version rules for what `report` reads are defined in [Outputs](12-outputs.md) and [Regenerating Outputs with report](13-report-command.md).
- `schemaVersion` `1.x` is accepted for definition files and config files ([Input Formats](06-inputs.md)).

## 20.3 Distribution

The distribution is one executable JAR with the dependency libraries bundled, started with `java -jar`. Users' PCs need a Java 25 runtime (Java is not included in the distribution).

Alternatives rejected: a zip or tar with start scripts, and a distribution bundling a runtime (jlink, jpackage). A single file distributes the same thing to all three OSes, and verification needs only one SHA-256.

| Item | Decision |
|---|---|
| How it is made | `bootJar` of the Spring Boot Gradle plugin |
| File name | `feature-scale-analyzer-<version>.jar` |
| Main class | `cherry.fsa.app.FsaApplication` |
| Plain JAR | Not made (`tasks.jar` is disabled) |
| jarmode tools | Not included (`includeTools = false`, so that `spring-boot-jarmode-tools` is not put in `BOOT-INF/lib`) |
| Attached files | The JAR and its SHA-256 file `feature-scale-analyzer-<version>.jar.sha256`, attached to GitHub Releases |

JAR entries are placed only in the following 5 places.

| Place | Content |
|---|---|
| `BOOT-INF/classes/` | The tool's own classes and resources |
| `BOOT-INF/lib/` | Bundled dependencies. Matches the allowlist (19.5 in [Development Practices and Testing](19-development.md)) |
| `BOOT-INF/classpath.idx`, `BOOT-INF/layers.idx` | Spring Boot indexes |
| `org/springframework/boot/loader/**` | The Spring Boot launcher (`spring-boot-loader`, same version as Spring Boot) |
| `META-INF/` | Manifest, `LICENSE`, `NOTICE`, `licenses/` |

Test-only dependencies and build-time-only tools (JUnit, AssertJ, ArchUnit, spring-boot-test, Error Prone, Spotless, palantir-java-format, JaCoCo and so on) are not included. The content is checked by `bootJarTest` (19.12).

## 20.4 License and NOTICE

- The tool is published and distributed under the Apache License 2.0. `LICENSE` is at the repository root.
- Only libraries under licenses compatible with the Apache License 2.0 are bundled, and their licenses are checked before adoption ([Constraints](03-constraints.md)). The allowed licenses are `Apache-2.0`, `EPL-2.0` and `MIT`. For dual-licensed libraries the chosen side is written in `chosenLicense` of the allowlist (`Apache-2.0` for JavaParser's `javaparser-core` and `javaparser-symbol-solver-core` and for javassist; `EPL-2.0` for Logback and `jakarta.annotation-api`). Bundled binaries are not modified.
- The executable JAR contains the following.

| Place in the JAR | Content |
|---|---|
| `META-INF/LICENSE` | The tool's own LICENSE (Apache License 2.0) |
| `META-INF/NOTICE` | The generated NOTICE |
| `META-INF/licenses/<license>.txt` | The texts of the chosen licenses, copied from `gradle/licenses/Apache-2.0.txt`, `EPL-2.0.txt` and `MIT.txt` in the repository |
| `META-INF/licenses/<group>/<artifact>/` | The notice files found in each dependency jar (with their original relative paths) |

### How NOTICE is made

- NOTICE is made at `build/generated/notice/NOTICE` by the Gradle task `generateNotice`, from the allowlist and the resolved dependencies (`runtimeClasspath` and the `bootLoader` configuration that resolves the launcher). The launcher `org.springframework.boot:spring-boot-loader` (same version as Spring Boot), which goes into the JAR root, is also listed in the allowlist, NOTICE and the license notices.
- Its content is written in English (because it is a legal notice in the distribution). UTF-8 (no BOM), with LF line endings regardless of OS.
- It starts with the tool's own notice (`Feature Scale Analyzer`, `Copyright 2026 agwlvssainokuni`, that it is under the Apache License 2.0, and where the text is), followed by the bundled dependencies in lexicographic order of `group:artifact`. For each dependency it gives the following.

| Item | Content |
|---|---|
| Heading | `group:artifact:version` |
| `Name` | The name in the dependency's own pom |
| `License` | The chosen license (for dual licenses, the original expression is also given with `chosen from:`) |
| `License text` | `META-INF/licenses/<license>.txt` |
| `Source` | `<url>` of the dependency's own pom, else `<scm><url>`, else `Maven Central, group:artifact:version` |
| `Copied files` | The list of copied notice files. If there are none, that is stated |

- For EPL-2.0 dependencies, it is stated that the source is available from where they are obtained.
- For the copyright notice of MIT dependencies, a copyright line in a notice file in the jar is enough if there is one. Otherwise `Copyright (c) <name>` is written from `<organization><name>` of the pom, else from the names in `<developers>` (in listed order). If none exists, `see the original distribution: <source>` is written and a warning is emitted (not a failure).
- For a dependency's pom, only that dependency's own pom is read; parent poms are not followed. Values containing `${...}` are not used.
- `generateNotice` fails on a dependency not in the list, a dependency in the list that is not resolved, a license that is not allowed, and a mismatch between the version of `spring-boot-loader` and the Spring Boot version.
- The notice files of dependencies are collected by `collectThirdPartyLicenses`. The targets are non-`.class` entries under `META-INF/` (at any depth, excluding `META-INF/versions/`) of the bundled dependency jars whose lower-cased file name contains `license` or `notice`. Each is limited to 1 MB, and exceeding it fails the build.
- Assembling NOTICE, checking allowed licenses, choosing notice files and deciding MIT copyright notices are in pure Kotlin functions in `buildSrc` (package `cherry.fsa.notice`: `Allowlist`, `NoticeBuilder`, `NoticeFiles`, `PomInfo`, `MitCopyright`) and are checked by JUnit tests in `buildSrc`. The versions of the `buildSrc` test dependencies are read from the main Version Catalog.
- The repository's `NOTICE` is committed with the same content as the generated NOTICE, and `checkNotice` (included in `./gradlew check`) compares them byte-wise. If they differ, it fails and says to copy the result of `./gradlew generateNotice` (`build/generated/notice/NOTICE`) to NOTICE.

## 20.5 Release procedure

On a tag push, GitHub Actions creates a draft in Releases, and the developer only publishes it by hand. Blue/green, canary, rolling, environment stages and feature flags are not used (CLI features are switched by arguments).

1. Push the latest commit of `main`, and confirm that the three-OS CI and `dependency-submission` pass on that commit.
2. Confirm that a commit setting `version` in `build.gradle.kts` to the release version is on `main` (20.1).
3. Tag the head commit of that `main` with `git tag v<version>` and run `git push origin v<version>`. When tagging later, also confirm first that CI passes on the latest commit of `main` at that time.
4. The release workflow (20.6) runs the tag and version checks, the three-OS checks, and the creation of the JAR and SHA-256, and attaches them to a draft in Releases.
5. Check the draft before publishing (20.7).
6. Write the release notes into the draft and publish it (20.7).

## 20.6 Release workflow (`release.yml`)

`.github/workflows/release.yml` runs on `push` with `tags: ['v[0-9]+.[0-9]+.[0-9]+']`. The default permissions are `contents: read`. The jobs are chained with `needs` in the order `verify` → `check` → `build` → `draft`, and if a previous job fails, no draft is created. The Actions used and their SHAs are the same as in 19.16 of [Development Practices and Testing](19-development.md).

| Job | Runner, limit | What it does |
|---|---|---|
| `verify` | `ubuntu-24.04`, 10 minutes | `checkout` with `fetch-depth: 0` and `persist-credentials: false` (no `git fetch origin main`). It checks that `origin/main` exists with `git rev-parse --verify --quiet origin/main`, then that the tagged commit is in the history of `main` with `git merge-base --is-ancestor "$GITHUB_SHA" origin/main`. It checks that the tag version `${GITHUB_REF_NAME#v}` matches the value of `./gradlew -q printVersion` (with CR removed) |
| `check` | Matrix of `ubuntu-24.04`, `macos-15`, `windows-2025` (`fail-fast: false`), 20 minutes | The same steps as the `check` job in `ci.yml` (pinned cloc, `./gradlew check`, `bootJar`, `--version` and `--help` of the JAR). Reports are not saved |
| `build` | `ubuntu-24.04`, 15 minutes | Builds the JAR with `./gradlew bootJar` and copies it to `dist/`. In `dist/`, runs `sha256sum <JAR name> > <JAR name>.sha256`, so the file contains only the file name (users can check it with `sha256sum -c`). Passes it on as `release-jar` with `upload-artifact` (retained 7 days, `if-no-files-found: error`) |
| `draft` | `ubuntu-24.04`, 10 minutes | Only this job has `contents: write`. It does not check out the sources and uses neither Gradle nor caches, only `download-artifact` and `gh`. The only secret is `GITHUB_TOKEN`, passed as the environment variables `GH_TOKEN` and `GH_REPO`. The shell is `bash -euo pipefail {0}` |

Steps of the `draft` job:

1. Receive `release-jar` into `dist/` with `download-artifact`.
2. Fail if the same tag (including drafts) is in the list from `gh api --paginate "repos/$GH_REPO/releases" --jq '.[].tag_name'` (`gh release view` is not used).
3. Check that the JAR and `.sha256` exist, and create the draft with `gh release create "$GITHUB_REF_NAME" --draft --verify-tag --title "$GITHUB_REF_NAME" --notes "" <JAR> <JAR>.sha256`. The body is created empty (so that it does not stop waiting for input) and is filled in 20.7.

## 20.7 Checks before publishing and release notes

### Checks

- The draft has exactly two attachments, `feature-scale-analyzer-<version>.jar` and `feature-scale-analyzer-<version>.jar.sha256`.
- With both downloaded into the same directory, `sha256sum -c` (`shasum -a 256 -c` on macOS) reports OK.
- `java -jar feature-scale-analyzer-<version>.jar --version` prints `fsa <version>`.
- The guava in `BOOT-INF/lib` of the JAR is 33.7.2-jre or later, and `commons-lang3` is not included (no build-time-only dependency has slipped in).

### Release notes

- The body of the draft is written in both Japanese and English, put in with `gh release edit <tag> --notes-file <file> --draft=true`, and then published.
- Content: overview (bugs fixed, other changes), comparison with the previous version (self-analysis and public OSS values), the three commands, requirements (Java 25), installation and how to verify the SHA-256, security (dependency updates), license.
- If the previous published version had a bug that changes results significantly, the body starts by recommending a switch to the new version.

## 20.8 Rollback and after publishing

### Before publishing

| Where it stopped | What to do |
|---|---|
| `verify` | Fix the tag or the version. Delete an unpublished tag with `git push --delete origin <tag>` and `git tag -d <tag>`, and re-tag the correct commit |
| `check`, `build` | Fix the cause on `main`, delete the tag, and re-tag the fixed commit |
| `draft` (a draft with missing attachments remains) | Delete that (unpublished) draft in the GitHub UI or with `gh release delete <tag> --yes`, then rerun the failed job or re-tag |
| Caused by the combination of Actions | Revert `download-artifact` to the previous version (v7.0.0, `37930b1c2abaa49bbe596cd826c3c89aef350131`) and rerun |

Unpublished tags and drafts may be deleted and recreated.

### After publishing

- Published Releases and tags are not deleted; the problem is written in the Release body.
- Published tags and version numbers are never reused, and fixes ship as a new patch version.
- Users can roll back by using the JAR of the previous version.
- After publishing, monitoring is done through Dependabot alerts, CI results (failure notifications) and GitHub Issues. The tool does not access the network at run time and has no telemetry.

## 20.9 User documentation

| Document | Location | Content |
|---|---|---|
| README | `README.md` (Japanese), `README.en.md` (English) | Overview, requirements (Java 25, three OSes, memory guideline), installation (20.10), usage and examples of the three commands, how to write the definition files and the config file, how to read the output, exit codes, a pointer to the self-analysis sample, known limitations, release procedure (for maintainers; 20.5), license (LICENSE, NOTICE and their places in the JAR) |
| Report guide | `docs/report-guide.md`, `docs/report-guide.en.md` | How to read the output (`report.md`, `result/`, `intermediate/`) |
| Design documents | `docs/spec/ja/` (Japanese) and the English version with the same chapter structure (this document) | The decisions from purpose to release |

- The Japanese and English versions are kept identical in content; headings and table rows correspond, and links and anchors in the documents are checked to resolve.
- The top of the README states that the first version is 0.1.0 and the compatibility policy of 20.2.
- The known limitations in the README list out-of-scope items that users easily misread in the results ([Scope](02-scope.md) and the "not handled" items of each chapter). At least the following are included: calls whose receiver type is `Object` (including unbounded type variables) are not expanded to source overrides, so overrides called only through the `Object` type are unreached ([Call Graph](09-call-graph.md)). JDK types are resolved with the API of the running JDK 25, so even if the analysed project targets an older Java version, its methods are treated as those in JDK 25.
- Documents are written based only on the behaviour of that version and are updated with each version. The version shown in the documents is the current one, and past facts (performance records, tables comparing versions) are not rewritten. Small example values are confirmed by actually analysing with the JAR of that version.

## 20.10 Installation steps (written in the README)

1. From GitHub Releases, download `feature-scale-analyzer-<version>.jar` and `feature-scale-analyzer-<version>.jar.sha256` into the same directory.
2. Verify the JAR with SHA-256: on Linux `sha256sum -c feature-scale-analyzer-<version>.jar.sha256`, on macOS `shasum -a 256 -c feature-scale-analyzer-<version>.jar.sha256`, and on Windows (PowerShell) check that the value of `Get-FileHash feature-scale-analyzer-<version>.jar -Algorithm SHA256` equals the value at the start of `.sha256`.
3. Check that it starts with `java -jar feature-scale-analyzer-<version>.jar --version`.

To build from source, running `./gradlew bootJar` (`gradlew.bat bootJar` on Windows) in the repository creates `build/libs/feature-scale-analyzer-<version>.jar`.

## 20.11 Self-analysis sample (`samples/self-analysis/`)

A sample that measures the tool's own sources is in the repository, and the README (Japanese and English) points to it.

### What it contains

| File | Content |
|---|---|
| `fsa.yaml` | Config file. `projectRoot: ../..`, `entrypoints: ./entrypoints.yaml`, `platform: ./platform.yaml`, `outputDir: ./output`, `format: [jsonl, json, csv, md]`, `allocation: EQUAL_REACH`, `lang: ja`, `includeTests: false`, `exclude: ["samples/**", "buildSrc/**"]`, `classpath: ["../../build/self-analysis-cp"]` |
| `entrypoints.yaml` | A definition that makes the three commands three features (below) |
| `platform.yaml` | Platform definition (below) |
| `README.md` | Explanation in Japanese (below) |
| `output/<run ID>/` | All the output measured with that version's JAR (`report.md`, `result/`, `intermediate/`), for exactly one run |

### How features and platform are decided

- The features are the three commands: `ANALYZE` (`cherry.fsa.cli.AnalyzeCommand#call()`), `REPORT` (`cherry.fsa.cli.ReportCommand#call()`), `SUGGEST_ENTRYPOINTS` (`cherry.fsa.cli.SuggestEntrypointsCommand#call()`).
- The entry point methods of each feature include, besides `call()`, the `@Bean` methods of `cherry.fsa.app.FsaConfiguration` that Spring calls when assembling that command (the command itself and the components injected into it). A command only receives already assembled components, so following from `call()` alone does not reach the components' constructors. Components used by several commands are included in every feature that uses them.
- The platform bucket contains the following components, which every command uses.
  - File granularity: `cherry.fsa.app` (startup components), `cherry.fsa.core` (shared types), `cherry.fsa.messages` (texts). Class granularity rules apply only to method lines and leave out-of-method lines behind, so file granularity is used.
  - Class granularity: extension points called from libraries (the implementations of JavaParser's type-resolution component `callgraph.SafeJarTypeSolver` and `callgraph.SourceTypeSolver`, `callgraph.TypeResolution$TypeNameCache`, and the classes inside `definition.SafeDocuments` called from Jackson and SnakeYAML), and the startup and error display path (`cli.FsaCommandLine`, `cli.FsaCommand`, `cli.InputErrorPrinter`, `cli.ToolVersion`).
- The allocation mode is `EQUAL_REACH`. Test sources, `samples/**` and `buildSrc/**` are excluded, and for type resolution the dependency JARs bundled in the distributed JAR are extracted to `build/self-analysis-cp/` and used.

### What the sample README says

- What was measured, and how the three features and the platform were decided.
- How to re-measure, for both macOS and Linux (bash) and Windows (PowerShell): `./gradlew bootJar`, extracting the bundled dependency JARs to `build/self-analysis-cp/` (in bash, `unzip -q -j -o <JAR> 'BOOT-INF/lib/*' -d build/self-analysis-cp`; in PowerShell, `jar --extract --file <JAR> --dir build\self-analysis-jar BOOT-INF/lib/` and then moving the `*.jar` files), and `java -jar <JAR> analyze --config samples/self-analysis/fsa.yaml`. Steps for an OS that has not been verified are explicitly marked as not verified.
- Key results: the per-feature, platform and unreached values, and the count and examples per unresolved reason. The table values match the display values in `result/features.csv` and `result/buckets.csv` of the output, and `reconciliation.json` is confirmed to be OK.
- Each time the version is raised, it is re-measured with the new version. A comparison measuring the same sources with the previous version's JAR (attached to the release) and the new version's JAR is written.
- That absolute paths have been replaced (below).

### How it is replaced

- When raising the version and re-measuring, the previous output is deleted before running, and `output/` holds exactly one run. The shape of the tool's output is not changed.
- No information about the local PC is left: the absolute path of the repository root in the "Settings used" table of `report.md` and in `settings` of `intermediate/run.json` is replaced, as a string, with `<repo>` (on Windows the separator is `\`, written as `\\` inside JSON). After replacing, a search confirms that `/Users/`, `/home/`, `C:\Users`, the OS user name, `/private/` and `/var/folders` do not remain in `samples/`. The run ID and the start time are kept.

### Acceptance criteria (self-analysis)

For each version the tool measures itself and all of the following are confirmed.

- Reconciliation is OK for all of code, comment and blank.
- Among unresolved calls with reason `RESOLVER_ERROR`, those caused by `Symbol resolution not configured` are 0.
- Unresolved calls caused by `unmapped source constructor` are 0.
- The code of feature `ANALYZE` is larger than that of `REPORT`.
