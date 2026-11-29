# 2. Scope

[Contents](00-README.md)

## 2.1 What is built

The first release provides all of (1) size measurement, (2) reachability analysis and (3) allocation and totals, and every output format: `jsonl`, `json`, `csv` and `md`.

### Three commands

| Command | What it does | Detailed rules |
|---|---|---|
| `analyze` | Analyses a project and writes the code size per feature ((1), (2), (3) and the output) | [Command Line](05-cli.md), chapters 7 to 12 |
| `report` | Redoes only the allocation and the output from saved intermediate data. It does not read the sources again | [Regenerating Outputs with report](13-report-command.md) |
| `suggest-entrypoints` | Picks entry point candidates from annotations and writes an entry point definition template (YAML) | [suggest-entrypoints](14-suggest-entrypoints.md) |

### Functions

| ID | What is built | Detailed rules |
|---|---|---|
| S-01 | Classifying the lines of each file into code, comment and blank lines, and assigning them to the six categories of in-method and out-of-method ((1) size measurement) | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| S-02 | Counting, across modules, the methods used from the entry points of each feature and the call counts ((2) reachability analysis) | [Call Graph](09-call-graph.md), [Reachability](10-reach.md) |
| S-03 | Producing the size per feature with the platform bucket and the unreached and unattributed buckets kept apart, so that the reconciliation always holds ((3) allocation and totals) | [Allocation and Reconciliation](11-allocation.md) |
| S-04 | Two allocation modes, `EQUAL_REACH` (split equally by the number of features that reach the code) and `CALL_COUNT` (split by the ratio of the call counts), which can be switched | [Allocation and Reconciliation](11-allocation.md) |
| S-05 | Writing `jsonl`, `json`, `csv` and `md` (the summary report), with several selectable at once. The intermediate data of (1) and (2) is saved too | [Outputs](12-outputs.md) |
| S-06 | The entry point definition can be written in JSON or YAML, and the platform definition in JSON, YAML or CSV | [Input Formats](06-inputs.md) |
| S-07 | Picking entry point candidates from annotations and writing them as an entry point definition template (they are never made entry points automatically) | [suggest-entrypoints](14-suggest-entrypoints.md) |
| S-08 | Test code of the analysed project is left out of the counts by default and can be included with an option (`--include-tests`) | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| S-09 | A Maven or Gradle multi-module project can be specified for analysis, with automatic module detection, and modules can be selected and excluded | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| S-10 | Recording files that could not be parsed and calls that could not be resolved, and showing them explicitly in the output | [Outputs](12-outputs.md), [Diagnostics](15-diagnostics.md) |
| S-11 | Using dependency JARs for type resolution only when their location is specified | [Input Formats](06-inputs.md), [Call Graph](09-call-graph.md) |
| S-12 | Checking the end-to-end behaviour on a small multi-module fixture | [Development Practices and Testing](19-development.md) |

### Outputs

On every run, `analyze` and `report` create a new run directory `<output directory>/<run ID>/` under the output directory and write the following (the items are in [Outputs](12-outputs.md)).

| File | Contents |
|---|---|
| `report.md` | The summary report (when `--format` includes `md`). Six sections: Reconciliation; Size by feature; Platform and common code; Unreached, unattributed and unparsed; Items to review; Method |
| `result/features.*`, `result/buckets.*`, `result/shares.*` | Size per feature, size per bucket and the allocation shares (`jsonl`, `csv`) |
| `result/result.json` | One JSON file with all results (when `--format` includes `json`) |
| `result/reconciliation.json` | The reconciliation result (always written, whatever `--format` says) |
| `intermediate/` | Intermediate data (JSON Lines), `run.json` and `diagnostics.jsonl` (always written, whatever `--format` says). `report` reads them back |

`suggest-entrypoints` writes the entry point definition template to the file given with `--output`.

## 2.2 What is not built

| ID | Not built | Reason |
|---|---|---|
| O-01 | Assistance from bytecode analysis | Reachability analysis is limited to information available from the sources ([Constraints](03-constraints.md)). As a receiver for future assistance, only the extension point `CallEdgeContributor`, which adds calls, is provided ([Call Graph](09-call-graph.md)) |
| O-02 | Sending the analysed code or the results to external services | Analysis is completed locally ([Constraints](03-constraints.md)) |
| O-03 | Automatic or scheduled runs on CI for the analysed project | The tool is run by hand by developers. CI for the tool itself is built ([Development Practices and Testing](19-development.md)) |
| O-04 | Using automatically picked candidates as feature definitions as they are, without human review | People decide the boundaries of features. Candidates are only written as a template |
| O-05 | Individual rules that add calls for `Stream`, `Optional`, `CompletableFuture`, Spring templates and the like | Only the extension point `CallEdgeContributor` is provided, and the production configuration registers none ([Call Graph](09-call-graph.md)) |
| O-06 | Analysis of sources in languages other than Java (such as Kotlin) | The target is Java projects |
| O-07 | Run-time monitoring (metrics collection, log aggregation, tracing, dashboards, SLOs) | The tool is a CLI that is not resident |
| O-08 | Collecting usage or errors from the running tool (telemetry, remote logs) | The tool does not connect to the network. Users report problems through Issues ([Purpose and Background](01-purpose.md)) |
| O-09 | Cloud resources, servers, databases, queues, IaC | The tool is a CLI that runs on the user's PC |
| O-10 | Checking the bundled libraries for known vulnerabilities (CVEs) at tool run time or in the build's tests | Vulnerabilities are reported through the repository's Dependabot alerts ([Development Practices and Testing](19-development.md)) |

## 2.3 Matters decided out of scope

The following matters are not handled. They are also written in the README as "known limitations" for users.

### Call resolution ([Call Graph](09-call-graph.md))

- The tool follows only call expressions written in the source and implicit calls whose source position is determined by the language rules (an unwritten `super()`, the implicit `close()` of try-with-resources). It does not follow calls from frameworks, libraries or reflection. Methods called that way are added as entry points or covered by platform rules (getters, setters and injection constructors are handled by implicit links; [Reachability](10-reach.md)).
- A call whose receiver type is unknown is not guessed from the name and the number of arguments. It is recorded as unresolved, to avoid inflating feature sizes through wrong reaches.
- A call whose receiver type is `Object` (including unbounded type variables) is not expanded to overrides in the source (`toString`, `equals`, `hashCode` and so on). Expanding it would make the overrides of almost every type reached. An override called only through the `Object` type stays unreached and appears neither as unresolved nor as a diagnostic.
- JDK types are resolved with the API of the running JDK 25. Even if the analysed project targets an older Java version, its methods are treated as the methods in JDK 25. The tool does not look for or read the analysed project's JDK.
- The fallback resolver (which fills in when the type resolution component does not decide) does not handle widening primitive conversions (such as `int` → `long`) and reports `AMBIGUOUS`. `Type::new` does not select varargs constructors.
- No edge is added from the type of an enum constant body (`E$C`) to the static initialiser of the enum (`E#<clinit>()`).
- Implicit members of source types (record component accessors, `values()` and `valueOf(String)` of enums and so on) are not made synthetic methods. Calls to them are counted as external calls.
- The number of external calls is not written to the output files (it appears only in the `--verbose` log), because they are used neither for reachability nor for allocation.
- The parser (JavaParser 3.28.2) and what the type resolution component reads (the sources, the specified dependency JARs and the types of the running JDK) are fixed, and the accuracy of call resolution is handled within the rules of [Call Graph](09-call-graph.md).

### What stays unreached ([Reachability](10-reach.md))

Methods not reached for the following reasons are not made reached by the tool. The user adds them as entry points or covers them by platform rules.

- The private constructor of a class with only static methods (it is never called).
- Helper methods used only by tests (test code is not counted by default).
- The targets of calls inside lambdas that cannot be decided because of type inference constraints.
- Methods called from libraries (such as `compareTo`).

### Local enums ([Project Scanning and Line Measurement](07-scan-and-measure.md))

Files that contain an enum declared inside a method (a local enum) are not analysed, because the parser JavaParser 3.28.2 does not accept this syntax. Such a file is unparsed, and all its lines go to the `UNPARSED` bucket. The reason appears in `parseFailureReason` of `intermediate/files.jsonl` and in the items-to-review section of the report. Local classes and records can be analysed.

### Module detection ([Project Scanning and Line Measurement](07-scan-and-measure.md))

- Neither Maven nor Gradle is run; modules are detected by reading the build definition files only. Running them would cause network access to fetch dependencies and execution of code in the analysed build.
- For Gradle, only string values written in `include(...)` and `include '...'` are picked up. Reassigned `projectDir`, specifications built with variables, functions or loops, strings containing `$`, `includeBuild` and `includeFlat` are not picked up; fsa warns and continues with what was found. If needed, the user specifies modules with `--module`.
- `<modules>` inside `<profiles>` of `pom.xml` is not read, because which profile is active cannot be decided. Parent poms (`<parent>`) and repository declarations are not read or fetched either.
- There is no setting to add directory patterns that count as test code.

### Input definitions ([Input Formats](06-inputs.md))

- Types in the unnamed package (default package) cannot be specified as entry point methods (the declaring type must be an FQCN containing `.`).
- The annotation matching of class rules in the platform definition does not follow meta-annotations (annotations on annotations). To include them, list those annotations too.
- An empty value in YAML such as `key:` is read as an empty string, not as "no value" (this can be a shape error).

### Allocation ([Allocation and Reconciliation](11-allocation.md))

Class-granularity platform rules apply only to method lines. Out-of-method lines (enum constants, fields and so on) are split by ratio, so part of them can remain in `UNREACHED` or in features. To make a whole file platform code, use a file-granularity rule.

### suggest-entrypoints ([suggest-entrypoints](14-suggest-entrypoints.md))

- Only four kinds of candidates are picked up: `REQUEST_MAPPING`, `EVENT_LISTENER`, `SCHEDULED` and `RUNNER`. Spring Batch jobs and messaging (Kafka and the like) listeners are not picked up. Other entrances are written into the definition file by hand.
- Request mappings on interface methods (where a controller implements that interface) are not picked up.
- A `CommandLineRunner` or `ApplicationRunner` returned as a lambda from a `@Bean` method is not picked up (there is no implementing class).
- Methods in files that could not be parsed are not picked up.
- There is no setting to add annotations to pick up in the config file.
- The output location of the template is given only with `--output`; it cannot be set in the config file.
- The template is placed at the output location with a hard link from a temporary file (an existing file is never overwritten). On file systems where hard links cannot be created, it is written directly to the output location, so only when the process is killed during that write can a partly written file remain.

### Language and display ([Command Line](05-cli.md), [Diagnostics](15-diagnostics.md))

- `--lang en` makes the report and the terminal output English. The `--help` text and the reasons and fixes of input errors, argument errors and internal errors are in Japanese only.
- Values in error displays (such as paths) are cut at 200 code points. A reason containing a long path can lose its end.

### Differences from cloc ([Project Scanning and Line Measurement](07-scan-and-measure.md))

A lone CR (`\r`) is counted as a line end, as the Java Language Specification says. cloc does not treat a lone CR as a line end, so for files that use only CR or mix in CRs the line counts differ from cloc. Agreement with cloc (1.7 of [Purpose and Background](01-purpose.md)) is required except in this case.
