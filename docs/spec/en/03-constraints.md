# 3. Constraints

[Contents](00-README.md)

## 3.1 List of constraints

| ID | Constraint | Detailed rules |
|---|---|---|
| C-01 | The tool is implemented in and runs on Java 25 (LTS). Dependency libraries and build tools must support Java 25 | 3.2, [Technology Choices](18-tech-stack.md) |
| C-02 | The analysis target is a Maven or Gradle multi-module project written in syntax up to Java 25 (the expected applications are Spring Boot 4.2). Either build style can be specified | 3.3 |
| C-03 | The tool itself is built with Gradle (Kotlin DSL) | [Development Practices and Testing](19-development.md) |
| C-04 | Type resolution basically uses only the sources, and uses JARs only when dependency JARs are specified. The tool works without building the analysed repository | 3.3, [Call Graph](09-call-graph.md) |
| C-05 | A file that cannot be parsed is excluded from reachability analysis with its reason recorded, and its lines are always measured ((1)) | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| C-06 | Reachability analysis is limited to information available from the sources (no bytecode) | 2.2 of [Scope](02-scope.md) |
| C-07 | The tool is run by hand on developers' local PCs (macOS, Windows, Linux). It handles the differences in path notation and line endings among the three OSes | 3.5 |
| C-08 | There is no deadline for the first release | — |
| C-09 | The tool is published and distributed under the Apache License 2.0. Libraries bundled in the distribution have only licenses compatible with the Apache License 2.0 (no GPL family) | 3.6 |
| C-10 | Analysis is completed locally; the analysed code and the analysis results are not sent to external services. The tool has no function that connects to the network at run time | 3.4 |

No support for regulations (personal information, industry regulations) is needed, because code is not sent outside and no personal information is handled.

## 3.2 Runtime environment

- The only thing the user's PC needs is a Java 25 runtime (JRE or JDK). The tool does not depend on JDK APIs (such as javac), so a JRE is enough. The distribution (an executable JAR) does not include Java.
- It is assumed that the repository to analyse can be read and that the output directory can be written.
- The expected PC has 4 or more cores and about 16 GB of memory, and a project of about 100,000 lines can be analysed with the JVM's default maximum heap (about 4 GB on a 16 GB PC) ([Non-Functional Requirements](16-non-functional.md)).
- The versions of the main chosen components are Java 25, JavaParser 3.28.2 (including the symbol solver; language level Java 25), Spring Boot 4.2.0 (no web server is started), picocli 4.7.7 and Gradle 9.9.4 (Wrapper) ([Technology Choices](18-tech-stack.md)).
- "Spring Boot 4.2" is the version of the analysed applications. The tool itself also runs on Spring Boot 4.2.0, but only the command-line and assembly components may depend on Spring; the measurement, reachability and allocation components do not depend on Spring ([Components and Design Decisions](17-architecture.md)).

## 3.3 The analysed project is never run

The analysed code is treated as untrusted input and is only read.

- The build tools of the analysed project (Maven, Gradle) are not run. Running them would cause network access to fetch dependencies and execution of code in the analysed build. Modules are found by reading the build definition files ([Project Scanning and Line Measurement](07-scan-and-measure.md)).
- `settings.gradle` and `settings.gradle.kts` are only read as strings, never executed as Groovy or Kotlin code.
- The DTD, external entities, schemas, parent poms and repository declarations of `pom.xml` are not fetched.
- Classes of the analysed project are never loaded or run. Parsing only builds syntax trees, and dependency JARs are only read as bytes.
- No mechanism for running external processes or scripts is used.

Compliance with these is checked by architecture tests (ArchUnit rules such as `noProcessesOrScripts`, `analysedCodeIsNeverLoadedOrRun` and `callGraphDoesNotLoadClassesByName`) ([Non-Functional Requirements](16-non-functional.md)).

## 3.4 Local-only operation

- The tool has no function that connects to the network at run time (checked by the ArchUnit rule `noNetworkApis`).
- It reads only the contents of the project root, the entry point definition, the platform definition, the config file, the dependency JARs and (for `report`) the source run directory.
- It writes only to the output directory (the run directory of `analyze` and `report`) and to the template output location (`suggest-entrypoints`). It never writes to the analysed directory.
- Logs go only to standard error; no remote destination is used.
- The outputs and the intermediate data contain file paths and source fragments of call expressions. Their location and who they are shared with are managed by the user (written in the README).

## 3.5 Three OSes

- On macOS, Windows and Linux, the same input gives the same line classification and the same results.
- File reading and writing do not rely on the OS default encoding or line ending. Sources are read as bytes and interpreted as UTF-8 (undecodable bytes are replaced with U+FFFD and reading continues). LF, CRLF and a lone CR each end one line ([Project Scanning and Line Measurement](07-scan-and-measure.md)).
- Relative paths in the outputs use `/` separators on every OS. Line endings in the output files are LF on every OS ([Outputs](12-outputs.md)).
- The tool's own sources are unified to UTF-8 and LF, fixed by `.editorconfig` and `.gitattributes` (only Windows batch files use CRLF). The build and tests pass on CI on the three OSes ([Development Practices and Testing](19-development.md)).

## 3.6 License

- The tool is published and distributed under the Apache License 2.0. Every source file starts with the Apache License 2.0 header ([Development Practices and Testing](19-development.md)).
- Libraries bundled in the distribution (the executable JAR) are chosen only from those with licenses compatible with the Apache License 2.0, and their licenses are checked before adoption. The allowed licenses are only Apache-2.0, EPL-2.0 and MIT; for a library offered under a choice of licenses (dual licensing), one of these is chosen.
- Every bundled dependency is listed in the allowlist of dependencies `gradle/runtime-dependency-allowlist.csv`, in a row with all columns filled: `module`, `version`, `license`, `chosenLicense`, `networkCapable`, `conditions` and `checkedAt`. When a dependency is added, its row is added in the same change that updates `gradle/libs.versions.toml`, `build.gradle.kts` and the dependency lock file.
- If a bundled dependency is not in the list, its version differs from the list, `chosenLicense` is empty, or the chosen license is not one of the three above, the build fails ([Development Practices and Testing](19-development.md)).
- The license constraints apply only to libraries included in the distribution, not to build-time tools that are not included (Spotless, palantir-java-format, Error Prone, JaCoCo and so on).
- The distribution includes `LICENSE`, a `NOTICE` with the name, version, chosen license and source of each bundled library, and the text of each license ([Release and Distribution](20-release.md)).

## 3.7 Keeping the shape stable

- The shape (items) of the intermediate data and result files does not change when the accuracy of the call resolution rules improves. Only the number of records and the values change (the version of the shape is expressed by `schemaVersion` in [Outputs](12-outputs.md)).
- No bundled library is added to improve the accuracy of call resolution.
