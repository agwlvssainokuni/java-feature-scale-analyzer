# 16. Non-Functional Requirements

[Contents](00-README.md)

This chapter defines safety (network access and the handling of the analysed project), resource limits, performance targets and how they are measured, determinism, and the handling of untrusted input.

## 16.1 Safety guarantees

fsa runs on the developer's PC and handles the analysed code only locally. It makes these 4 guarantees.

| Guarantee | Content |
|---|---|
| No network access | fsa has no feature that connects to the network while it runs. It sends neither the analysed code nor the analysis results to external services. It neither checks for updates nor sends usage data. It opens no listening port |
| The analysed project is never loaded | Classes of the analysed project and of the dependency JARs are neither loaded with a class loader nor initialised. Dependency JARs are only read as class-file bytes (this prevents analysed code from running as static initialisation) |
| The analysed project is never run | fsa runs no external process and no script. It runs neither Maven nor Gradle, and reads `settings.gradle(.kts)` as text without executing it as a script ([scanning](07-scan-and-measure.md)) |
| Nothing is written into the analysed directory | fsa writes only to the output directory of `analyze` and `report` (the run directory) and to the template output of `suggest-entrypoints`. Unless the user places the output inside the project root, fsa creates, changes and deletes no file inside the project root |

- The outputs (`report.md`, intermediate data, results) can contain file paths and source fragments of call expressions. The user manages where they are kept and with whom they are shared (the README says so).
- All outputs are plain text (jsonl, json, csv, md, terminal text), so that screen readers can read them as they are.

## 16.2 ArchUnit rules that enforce safety

The guarantees of 16.1 are checked by an ArchUnit test (`cherry.fsa.ArchitectureRulesTest`) on every class under `cherry.fsa` (excluding tests), and a violation makes `./gradlew check` fail. The rules on the direction of dependencies between components are defined in [Components and Design Decisions](17-architecture.md).

| Rule | Content |
|---|---|
| `noNetworkApis` | No dependency on any of `java.net.Socket`, `ServerSocket`, `DatagramSocket`, `MulticastSocket`, `URL`, `URLConnection`, `HttpURLConnection`, `JarURLConnection`, `InetAddress`, `InetSocketAddress`, `SocketAddress`, the `SocketChannel`, `ServerSocketChannel`, `DatagramChannel`, `AsynchronousSocketChannel`, `AsynchronousServerSocketChannel` of `java.nio.channels`, or the packages `java.net.http`, `java.rmi`, `javax.naming`, `javax.net` |
| `analysedCodeIsNeverLoadedOrRun` | No dependency on `java.net.URLClassLoader`, JavaParser's `ClassLoaderTypeSolver`, the package `com.google.common.net`, or `com.google.common.io.Resources` (which reads URLs) |
| `callGraphDoesNotLoadClassesByName` | The call graph component (`cherry.fsa.callgraph`) does not call `Class.forName` or `ClassLoader.loadClass` |
| `noProcessesOrScripts` | No dependency on `ProcessBuilder`, no call to `Runtime.exec`, and no dependency on `javax.script` |
| `onlyCallGraphUsesTheSymbolSolver` | Only the call graph component depends on the type-resolution component (`com.github.javaparser.symbolsolver`) |
| `onlyTypeResolutionAttachesASymbolResolver` | Only `cherry.fsa.callgraph.TypeResolution` attaches the type-resolution component to syntax trees (dependencies on `JavaSymbolSolver` and `SymbolResolver`, `ParserConfiguration.setSymbolResolver`, `setData` and `removeData` of `Node`), and even there `JavaSymbolSolver.inject` is not used (it remembers the trees it attached to and detaches at the end) |
| `measurementDoesNotUseThePlatformDefaultCharset` | The measurement components (`cherry.fsa.linecount`, `cherry.fsa.structure`) do not use APIs that use the OS default character encoding (`String(byte[])`, `String(byte[], int, int)` and `getBytes()` without a charset, `FileReader`, `FileWriter`, the one-argument `Files.readString(Path)`, `InputStreamReader(InputStream)`) (so that the three OSes give the same results) |
| `untrustedInputFilesAreReadOnlyThroughInputText` | `Files.readAllBytes`, `readString`, `newBufferedReader`, `readAllLines` and `lines` are not called from within `cherry.fsa.definition`, `cherry.fsa.cli` and `cherry.fsa.scan`. The only exception is `AnalyzeCommand.classify`, which reads the `.java` files to be measured (16.9) |
| `noPolymorphicTypeHandling` | Jackson's default typing (`activateDefaultTyping`, `enableDefaultTyping`, `activateDefaultTypingAsProperty`) is not called, and there is no dependency on `@JsonTypeInfo` (16.9) |

When the version of a bundled library is raised, its network-capable APIs are checked again, and it is confirmed that these rules can keep the network-capable APIs from being used. Rules are added if needed.

## 16.3 Running Spring Boot without the web, and logging

Communication features of the bundled libraries are disabled by configuration. The bundled dependencies and whether they have communication features are recorded in the allowlist (the `networkCapable` column of `gradle/runtime-dependency-allowlist.csv`; [Technology Choices](18-tech-stack.md)).

| Target | Rule |
|---|---|
| Web application type | Fixed to "none" with `SpringApplication.setWebApplicationType(WebApplicationType.NONE)` and `spring.main.web-application-type: none`. No starter for Web, Actuator, DevTools or a remote config server is a dependency (only `spring-boot-starter`) |
| Auto-configuration | Not enabled (only `@SpringBootConfiguration` and `@Import` of the configuration classes that assemble the components are used) |
| Startup output | No startup banner and no startup log (`banner-mode: "off"`, `log-startup-info: false`, and in code `Banner.Mode.OFF` and `setLogStartupInfo(false)`). Command arguments are not read as Spring property values (`setAddCommandLineProperties(false)`) |
| Log destination | Standard error only (`ConsoleAppender` of `logback-spring.xml`, UTF-8). No file or remote destination is created |
| Log level | Nothing is output by default (the root in `logback-spring.xml` and `application.yml` is `OFF`, so nothing is output even before the startup log). Only with `--verbose`, right after picocli reads the arguments, Spring Boot's `LoggingSystem` sets `cherry.fsa` to DEBUG and everything else to WARN |
| Log format | `HH:mm:ss.SSS LEVEL logger - message` (`%d{HH:mm:ss.SSS} %-5level %logger{36} - %msg%n`). The text is an internal English description |

These are checked by end-to-end tests: the web application type is `NONE`; web server classes (Tomcat, Jetty, Undertow, the Reactor Netty HTTP server, `org.springframework.boot.web.server.WebServer`) are not on the runtime classpath; and after `analyze` there is no thread that looks like a web server (names starting with `http-`, or containing `server` or `acceptor`).

## 16.4 Check in an environment that forbids network access

In addition to the ArchUnit rules (16.2), the fact that the tool does not communicate at run time is checked in an environment that forbids every network operation (connecting and listening). The same input as the performance measurement (16.7) is used, and the check is done by hand before a release.

```bash
P='(version 1)(allow default)(deny network*)'
sandbox-exec -p "$P" curl -s -m 5 https://example.com        # control: fails
sandbox-exec -p "$P" java -Xmx4g -jar <JAR> analyze --project-root <project root> \
  --entrypoints <template> --classpath <dependency JARs> --output-dir <output dir>          # exit code 0
sandbox-exec -p "$P" java -jar <JAR> report --run-dir <run directory> --output-dir <output dir>  # exit code 0
sandbox-exec -p "$P" java -jar <JAR> suggest-entrypoints --project-root <project root> --output <file>  # exit code 0
```

- The environment is macOS `sandbox-exec` with the profile `(deny network*)`. The check passes when the control `curl` fails and all three commands end with exit code 0.
- In addition, that the working tree of the analysed project root is unchanged (`git status --porcelain` is empty) confirms that nothing is written into the analysed directory. End-to-end tests also check that after `analyze` the contents of the project root are unchanged and no file appears outside the output directory.

## 16.5 Resource limits

Untrusted inputs other than the source `.java` files have limits on size and depth. Input beyond a limit is treated as an input error (exit code 1) or as a recoverable problem ([Diagnostics](15-diagnostics.md)).

| Target | Limit | When exceeded |
|---|---|---|
| Definition files, config file, `pom.xml`, `settings.gradle(.kts)` | 10 MB (10,485,760 bytes, counted while reading). YAML/JSON nesting 64 levels, value length 10 MB. `pom.xml` element nesting 64 levels | Input error |
| Source files (`.java`) | No size limit (they are what is measured). Bracket nesting 1,000 levels. Parsing runs on a dedicated thread with a 64 MB stack | The file is treated as unparsed (`PARSE_FAILED`) |
| Dependency JARs | 1,000 JARs, 4 GB in total. Per JAR: 100,000 entries, 64 MB per expanded entry, 1 GB expanded in total | The count and total are input errors. For a per-JAR limit, that JAR is not used (`CLASSPATH_ENTRY_SKIPPED`) |
| Intermediate data | 1 MB per jsonl line (no limit for the whole file), `run.json` 10 MB, nesting 64 levels | Input error |
| Display | 20 input errors, values 200 code points, 50 unresolved calls listed per reason in `report.md` | Only the count of the rest is shown. Values are cut and `…` is appended |
| Names of the run directory and the temporary file | 16 retries on name collision | Internal error (run directory) or input error (template temporary file) |

- The number of open files is kept down regardless of the number of dependency JARs: even when resolving types with 300 JARs, the increase in open file descriptors stays within 20 (checked by tests on Linux and macOS).
- Inputs (definitions, settings, build definitions, intermediate data) are read on the main thread, one file at a time, only once (not in parallel), and every file is closed with try-with-resources. The memory used to read one file stays within a few tens of MB thanks to the 10 MB and 64-level limits.

## 16.6 Performance targets

The performance targets are design constraints on how the call graph is held and how types are resolved ([Call Graph](09-call-graph.md)), and on the computational cost of allocation and output ([Allocation](11-allocation.md), [Outputs](12-outputs.md)).

**Assumed PC**: a typical development laptop (4 or more cores, about 16 GB of memory). The JVM's maximum heap stays at the default (1/4 of physical memory; about 4 GB on a 16 GB PC), and the user is not asked to specify `-Xmx`.

**Targets for a public Spring Boot multi-module OSS project of about 100,000 lines**

| Target | Goal |
|---|---|
| Whole `analyze` | Within 10 minutes |
| Of which graph building (including type resolution) | Within 6 minutes |
| Of which reachability | Within 1 minute |
| Of which allocation and output in all formats (the ③ interval) | Within 1 minute |
| `report` | Within 1 minute |
| `suggest-entrypoints` | Shorter than `analyze`, within 5 minutes |
| Memory | `analyze`, `report` and `suggest-entrypoints` finish with `-Xmx4g` (the same as the default maximum heap) without `OutOfMemoryError` |

**Targets within development**

| Target | Goal |
|---|---|
| End-to-end test on each OS in CI | Within 30 seconds per run |
| Whole `./gradlew check` | Within 10 minutes |
| Small allocation performance test (`cherry.fsa.allocation.AllocationPerformanceTest`; part of `./gradlew check`) | Each of the following gives correct results within 30 seconds (an upper bound that allows for differences between shared CI machines): reaches of 10,000 methods × 50 features, a method split among 200 features, and a `CALL_COUNT` input with 10,000 distinct denominators |
| Resource test (`cherry.fsa.callgraph.ResourceUsageTest`; part of `./gradlew check`) | The number of resolutions of the same type name or declaration does not exceed the number of types and declarations. With 300 JARs, no file is kept open (16.5) |

**Design constraints for meeting the targets**

- The result of a resolution is cached and never done twice. A type name whose resolution failed is also cached as "failed", and is not tried again and again with the same name ([Call Graph](09-call-graph.md)).
- The computational cost of allocation is proportional to the number of methods × the number of reaching features, and to the number of share rows.
- All shares (`shares`) are held in memory, and writing to each format streams them one by one. For about 100,000 lines (about 10,000 methods, each reached by a few features on average), this is estimated at tens of thousands to hundreds of thousands of shares and from tens of MB to somewhat over 100 MB, which fits in a 4 GB heap. A design that generates shares while streaming is not adopted, because the estimate fits.

## 16.7 How performance is measured

**Measured input**: macrozheng/mall (commit `dcaa93b3150352e5044708d7211b5bed0af4509f`) and apolloconfig/apollo (commit `19ae732d53c9f1e577f27cb99f6f0d95e257147a`) combined into one project root with an aggregating `pom.xml` (`<packaging>pom</packaging>` with the two listed in `<modules>`) (about 140,000 lines excluding test code, of which about 100,000 are code). The entry point definition is the template written by `suggest-entrypoints`, used as it is. The dependency JARs are those extracted from `BOOT-INF/lib` of the tool's own executable JAR, passed to `--classpath` (to exercise dependency JAR reading and memory). Fetching the input is preparation for the check, not a run of the tool. What is fetched is placed under `build/perf/` and not put into Git.

**Measurement environment**: Apple M2, 16 GB, Temurin 25, `java -Xmx4g`. Measured on the same machine with the same input (same commits) as the previous measurement.

**Procedure**

1. Build the executable JAR with `./gradlew bootJar`.
2. Run, in order, `suggest-entrypoints` → `analyze` (1st) → `report` (from the run directory of the 1st) → `analyze` (2nd). `analyze` uses `--format jsonl,json,csv,md`. Each is run with `/usr/bin/time -l -o <stage>.time` and `-Xlog:gc*:file=<stage>.gc.log`, and each line of standard output is recorded with a timestamp.

**Reading the results**

| Value | How to read it |
|---|---|
| Elapsed time | `real` in `<stage>.time` |
| Intervals ①②③ | The timestamped lines of standard output (start → ① line → ② line → ③ line). The ② line appears after both graph building and reachability, so the graph-building and reachability targets are judged on the ② interval |
| Maximum heap | The maximum of the "before" values (`NNNNM->...`) of the GC lines in `<stage>.gc.log` |
| Resident memory | `maximum resident set size` in `<stage>.time` (for reference) |
| Number of shares | The number of lines of `result/shares.jsonl` in the run directory (compared with the estimate of 16.6) |

**Regression criterion**: after a change, the elapsed time and maximum heap of `analyze` are both within 1.5 times those of the previous measurement. This margin, which includes the variation of a single measurement (about 20%), catches only clear regressions. The previous values are updated at every measurement. No regression criterion is set for `suggest-entrypoints` and `report`; they are judged against the targets of 16.6.

**Re-measurement**: `analyze` is measured twice, and both must be within the criterion. If the criterion is exceeded, two more measurements are made to see whether it is variation. If both re-measurements still exceed it, the cause is investigated. The criterion and the targets are not lowered.

**When to measure**: measurement at about 100,000 lines takes time and requires fetching the input, so it is not part of `./gradlew check` or CI. It is done before a release and when the design of type resolution, allocation or output changes. The small performance tests (16.6) run every time in `./gradlew check` and in the CI on the three OSes.

## 16.8 Determinism

The same input, the same settings and the same ruleset version produce the same output.

- Every order in the outputs is fixed (directories walked in name order, files in relative-path order, methods and reaches in lexicographic order of signature, features in lexicographic order of `featureId`, and so on; [Outputs](12-outputs.md)). The call graph and reachability (call sites, unresolved calls, shortest paths) are also the same.
- Two runs may differ only in the following.
  - The run ID (the name of the run directory, `runId` in every record, the run ID in `report.md`)
  - The start time (`startedAt` in `run.json`, the start time in `report.md`)
  - For `report` runs, `sourceRunId` (it depends on the source run)
  - When the output directory is changed, absolute paths that contain the output directory (the setting paths in `run.json`, "Settings used" in `report.md`, the output directory in the summary on standard output)
- The `suggest-entrypoints` template does not differ by a single byte for the same input and the same settings ([suggest-entrypoints](14-suggest-entrypoints.md)).
- How it is checked: an end-to-end test runs `analyze` twice on the same fixture and checks that standard output and `report.md` match except for the run ID and start time lines. In the two `analyze` runs of the performance measurement (16.7) as well, every file of `result/` and `intermediate/` is checked to match byte for byte except for the run ID and times.

**Same results on the three OSes**: macOS, Windows and Linux produce the same results. File paths in the outputs are relative to the project root with `/` separators. Line breaks in the output files are LF on every OS. The only exceptions are the absolute paths in OS form listed above ([scanning](07-scan-and-measure.md)).

**Measurement correctness**: the target is that the per-file code, comment and blank counts match the results of cloc on both the fixtures and public OSS projects. That a lone CR is counted as a line end, unlike cloc, is accepted as a limitation ([scanning and measurement](07-scan-and-measure.md)).

## 16.9 Handling of untrusted input

Definition files, config files, build definitions, intermediate data, sources and dependency JARs are treated as possibly malicious or broken input.

| Rule | Content |
|---|---|
| Read through a single entry point | Definition files, config files and build definitions are all read through `InputText`: the file must be a regular file (symbolic links are followed, but it is an error if the target is a directory, a named pipe or a device), read as size-limited bytes (10 MB) and strictly decoded as UTF-8. `settings.gradle(.kts)` is read with unreadable bytes replaced (treated as a construct that cannot be picked up, `MODULE_DETECTION_INCOMPLETE`). Only the `.java` files to be measured are read without a size limit (protected by the rule of 16.2) |
| No arbitrary types are created | YAML, JSON and CSV are read only into fixed item shapes. Jackson's default typing and `@JsonTypeInfo` are not used. YAML tags, anchors, aliases, merge keys and a second document are errors ([Input Formats](06-inputs.md)) |
| No external XML entities are read | `pom.xml` is read with the JDK's StAX configured not to read DTDs, external entities or external schemas; DOCTYPE and entity references are input errors |
| Values are never used as names | Name and path values in the intermediate data are never used as file names or paths |
| Values are processed for display | Values from inputs are processed with `DisplayText` when put into displays, diagnostics and templates ([Diagnostics](15-diagnostics.md) 15.7) |
| Broken input does not stop everything | Invalid encodings, syntax errors, extremely deep nesting, unreadable files and broken JARs are treated as recoverable problems (diagnostics) for that file or JAR only, and analysis of the other files continues |
| What stops the run | Tool defects (broken invariants) stop the run as internal errors (exit code 3). Problems of the runtime environment (`OutOfMemoryError` and so on) are not caught and stop the run |
