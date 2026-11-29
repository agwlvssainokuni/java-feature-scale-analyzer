# Feature Scale Analyzer (fsa) Specification

[日本語](specification.md)

This document specifies the behaviour of Feature Scale Analyzer (fsa) 0.1.4 in detail: the input formats, the command options, the rules for measurement, reachability and allocation, and every output field. It states only what the source code (`src/main/java/cherry/fsa/` and `src/main/resources/`) actually does.

- How to read the outputs (which numbers to look at, and how) is in the user-facing guide [`docs/report-guide.en.md`](report-guide.en.md). This document is the precise reference behind it.
- Rule IDs such as "u5 BR3.1" are the IDs of the design documents (`aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/<unit>/functional-design/rules.md`). Where the design documents and the code differ, this document follows the code.
- `<repo>` in example paths stands for the repository root.

## Contents

1. [Scope and terms](#1-scope-and-terms)
2. [Command line](#2-command-line)
3. [Input formats](#3-input-formats)
4. [Project scanning](#4-project-scanning)
5. [Line counting](#5-line-counting)
6. [Structure and method signatures](#6-structure-and-method-signatures)
7. [Call graph](#7-call-graph)
8. [Reachability](#8-reachability)
9. [Allocation](#9-allocation)
10. [Output](#10-output)
11. [Re-rendering with report](#11-re-rendering-with-report)
12. [suggest-entrypoints](#12-suggest-entrypoints)
13. [Diagnostics](#13-diagnostics)
14. [Non-functional guarantees](#14-non-functional-guarantees)
15. [Known limitations](#15-known-limitations)
16. [Version note](#16-version-note)

---

## 1. Scope and terms

fsa is a command-line tool that reads the sources of a Java project and measures the code size per feature (lines of code, comment and blank). It does not run the build of the analysed project (Maven, Gradle); it only reads source files, build definition files and the dependency JARs you specify. Analysis is local: the tool does not connect to the network while it runs.

| Term | Meaning |
|---|---|
| Project root | The directory of the project to analyse (`--project-root`). Every file path is relative to it, with `/` separators |
| Module | A directory found in the build definitions (`<modules>` in `pom.xml`, `include` in `settings.gradle(.kts)`). Written as a path relative to the project root; the root itself is `.` |
| Feature | One unit written in the entry point definition, identified by `featureId` |
| Entry point | A method selector that starts a feature. A feature has one or more |
| Selector | `FQCN#methodName(paramType,...)`, or `FQCN#methodName` without the parameter list (all overloads) |
| Signature | The canonical form of a method, `declaringType#name(type1,type2)` (chapter 6) |
| Platform | Lines matched by a rule of the platform definition. They are never allocated to features |
| Bucket | A target other than a feature: `PLATFORM`, `UNREACHED`, `UNATTRIBUTED`, `UNPARSED` |
| Allocation target | Either a feature or a bucket |
| Share | One record of "how many lines of which range of which file (and method) went to which target" |
| Line class | `CODE`, `COMMENT` or `BLANK` (chapter 5) |
| In-method, out-of-method, unattributed | Where a line belongs: to a method's range; outside every method but to code; to nothing |
| Call site | One call expression in the source (or one implicit call), identified by `<relativePath>:<line>:<column>` |
| External call | A call whose callee is a JDK or dependency-JAR method with no callee in the source. It is counted only and is not used for reachability |
| Unresolved call | A call whose callee could not be decided. Recorded with a reason; not used for reachability |
| Synthetic method | A default constructor or static initialiser (`<clinit>`) that is not written in the source. It has no lines |
| Reach | Arriving at a method by following call sites from a feature's entry points. Recorded per (feature, method) pair |
| Reach kind | `ENTRY_POINT`, `DIRECT` or `IMPLICIT_CLASS_FALLBACK` (chapter 8) |
| Implicit role | `ENTRY_POINT`, `INJECT_CONSTRUCTOR`, `GETTER_SETTER` or `NORMAL` (6.5) |
| Run | One execution of `analyze` or `report`. It has a run ID and a run directory |
| Intermediate data | The results of measurement and reachability analysis, which `report` reads back (10.3) |
| Reconciliation | Checking "sum of features + 4 buckets = total" with exact fractions |
| Ruleset version | A user-chosen name for the version of the rules (`--ruleset-version`). It does not affect any calculation and is recorded in the output |
| Diagnostic | A record of a recoverable problem (chapter 13) |

## 2. Command line

### 2.1 Invocation and commands

Run `java -jar feature-scale-analyzer-<version>.jar <subcommand> [options]` (written `fsa` below). A Java 25 runtime is required.

| Subcommand | What it does |
|---|---|
| `analyze` | Analyses a project and writes code size per feature |
| `report` | Redoes only the allocation and the output from saved intermediate data (does not read sources) |
| `suggest-entrypoints` | Picks entry point candidates from annotations and writes an entry point definition template (YAML) |

The commands are built with picocli 4.7.7 (`FsaCommand`, `AnalyzeCommand`, `ReportCommand`, `SuggestEntrypointsCommand`) and run on Spring Boot (no web server, no banner or startup log, command-line arguments are not read as Spring properties).

- The top-level `fsa` and every subcommand have picocli's standard `-h`/`--help` (print usage, exit code 0) and `-V`/`--version` (print `fsa 0.1.4`, exit code 0). The version is the value embedded in `fsa-version.properties` at build time.
- Running `fsa` without a subcommand is an input error (exit code 1).
- An unknown subcommand is an input error (exit code 1); the message lists the available subcommands.
- The `--help` text is in Japanese only.

picocli takes every option value as a string, and the values are checked with the same rules as config-file values (2.5). For that reason `--project-root` and `--entrypoints` are not picocli-required; they are checked after the config file has been merged in.

### 2.2 analyze options

| Option | Value | Default | Required | Validation |
|---|---|---|---|---|
| `--project-root <path>` | path | none | yes (or `projectRoot` in the config file) | An empty or malformed path is an error. During scanning it is an error if it does not exist, is not a directory or cannot be read |
| `--entrypoints <path>` | path | none | yes (or `entrypoints` in the config file) | Extension `.yaml`, `.yml` or `.json` (case-insensitive). See 3.2 |
| `--platform <path>` | path | none | no | Extension `.yaml`, `.yml`, `.json` or `.csv`. See 3.3 |
| `--config <path>` | path | none | no | See 3.4 |
| `--output-dir <path>` | path | `./fsa-out` (from the working directory) | no | Created if missing; an error if it cannot be created |
| `--format <formats>` | comma-separated | `jsonl,csv,md` | no | Each item is stripped and must be `jsonl`, `json`, `csv` or `md` (lower case only). An empty item (e.g. `jsonl,`) is an error. Duplicates are merged; written order is kept |
| `--allocation <mode>` | `EQUAL_REACH` or `CALL_COUNT` | `EQUAL_REACH` | no | Case-sensitive |
| `--ruleset-version <version>` | string | `1.0` | no | Regex `[A-Za-z0-9._-]{1,32}` |
| `--lang <lang>` | `ja` or `en` | `ja` | no | Lower case only |
| `--include-tests` | flag | false | no | Also count test directories (4.3) |
| `--module <module>` | string, repeatable | none (all) | no | Must be one of the detected module paths. Includes nested modules |
| `--exclude-module <module>` | string, repeatable | none | no | Same as above |
| `--exclude <glob>` | glob, repeatable | none | no | Glob syntax of 3.6. Added to the default excludes |
| `--classpath <paths>` | path list, repeatable | none | no | Each value is split by the OS path separator (`;` on Windows, `:` elsewhere); empty items are skipped. See 3.5 |
| `--verbose` | flag | false | no | Write detailed logs to standard error (2.8) |

### 2.3 report options

| Option | Value | Default | Required | Validation |
|---|---|---|---|---|
| `--run-dir <path>` | path | none | yes (picocli-required) | Resolved from the working directory. An empty or malformed path is an error. See chapter 11 |
| `--entrypoints <path>` | path | value of the source run (recorded only) | no | If given, its content must equal the definition used for the analysis (11.2) |
| `--platform <path>` | path | rules used by the source run (`platform-rules.jsonl`) | no | See 3.3 |
| `--config <path>` | path | none | no | See 3.4 |
| `--output-dir <path>` | path | parent directory of `--run-dir` | no | Created if missing |
| `--format <formats>` | comma-separated | value of the source run | no | As in analyze |
| `--allocation <mode>` | `EQUAL_REACH` or `CALL_COUNT` | value of the source run | no | As in analyze |
| `--ruleset-version <version>` | string | value of the source run | no | As in analyze |
| `--lang <lang>` | `ja` or `en` | value of the source run | no | As in analyze |
| `--verbose` | flag | false | no | See 2.8 |

There is no `--project-root`, `--include-tests`, `--module`, `--exclude-module`, `--exclude` or `--classpath`. These are copied from the source run (11.3).

### 2.4 suggest-entrypoints options

| Option | Value | Default | Required | Validation |
|---|---|---|---|---|
| `--project-root <path>` | path | none | yes (or `projectRoot` in the config file) | As in analyze |
| `--output <path>` | path | `./entrypoints.yaml` (from the working directory) | no | An error if the name already exists (including a symbolic link) or the parent directory does not exist. It cannot be set in the config file |
| `--config <path>` | path | none | no | See 3.4 |
| `--lang <lang>` | `ja` or `en` | `ja` | no | Terminal output language. It does not change the template content |
| `--include-tests` | flag | false | no | As in analyze |
| `--module <module>` | string, repeatable | none | no | As in analyze |
| `--exclude-module <module>` | string, repeatable | none | no | As in analyze |
| `--exclude <glob>` | glob, repeatable | none | no | As in analyze |

There is no `--verbose` (passing it is an unknown argument, exit code 1).

### 2.5 How values are decided (arguments, config file, defaults)

Each key is decided as **argument > config file > default**, and its source is recorded (`sourceOfEachValue` in `run.json`, with values `argument`, `config`, `default` or `sourceRun`).

- A list value (`format`, `modules`, `excludeModules`, `exclude`, `classpath`) given on the command line replaces the config-file value entirely (they are not merged). The default excludes (`**/build/**`, `**/target/**`) are always added.
- Argument paths are resolved from the working directory; paths in the config file are resolved from the directory that contains the config file. Both are made absolute and normalised (`..` resolved).
- `--include-tests` can only set true. Without it, `includeTests` (true or false) from the config file is used, otherwise false.
- `config` itself can be given only as an argument (it is not a config-file key).
- Problems are collected in this order: config-file problems first (unreadable, wrong shape, unknown key, wrong type), then per-value problems (value out of range, bad path, classpath problems, missing required value). Together they form one input error (up to 20 shown).
- Required values: `analyze` needs `projectRoot` and `entrypoints`, and `suggest-entrypoints` needs `projectRoot`, from either the arguments or the config file. `report` has no required value here (`--run-dir` is checked by picocli).
- `report` and `suggest-entrypoints` also read and check every config-file key. Keys they do not use (for example `projectRoot` for `report`, or `format` for `suggest-entrypoints`) are still checked for shape, and `classpath` is still expanded and checked (3.5).

### 2.6 Order of input validation (analyze)

`analyze` validates in this order and creates the run directory only after all of it passes. If a stage has errors, the command ends with exit code 1 and later stages are not run.

1. Arguments and config file (2.5), including the classpath expansion (3.5).
2. The entry point definition and the platform definition. Problems of both files are counted together.
3. Modules and target files: the project root exists, `pom.xml` files can be read, and the `--module`/`--exclude-module` names are valid.

### 2.7 Exit codes

| Code | Meaning | Main causes |
|---|---|---|
| 0 | Success | `analyze`/`report` with reconciliation OK; `suggest-entrypoints` finished writing (even with zero candidates); `--help`; `--version` |
| 1 | Input error | picocli argument errors (unknown option, unknown subcommand, missing subcommand, missing `--run-dir`). `FsaInputException`: settings, definition files, build definitions, module names, project root, output directory cannot be created, invalid intermediate data, schema version mismatch (`FsaSchemaMismatchException`), entry point definition mismatch (report), template output already exists |
| 2 | Reconciliation NG | All results are written before exit |
| 3 | Unexpected internal error | Any other exception (such as `FsaInternalException`). Includes failure to write a file inside the run directory, 16 consecutive run-ID collisions, and a Spring Boot startup failure |

### 2.8 Standard output and standard error

**Standard output** (written directly, not through logging, in the `--lang` language)

`analyze` writes these lines in order.

| When | Text (en) |
|---|---|
| After structure analysis | `(1) Size measurement finished ({n} files, {n} methods)` |
| After reachability analysis | `(2) Reachability analysis finished ({n} features, {n} call sites)` (call sites = number of records in `callsites.jsonl`) |
| After writing results | `(3) Allocation and output finished (reconciliation OK)` (or `NG`) |
| Last | `Summary: reconciliation {OK, or NG (difference code …, comment …, blank …)}, unresolved calls {n}, unparsed files {n}, output {run directory}` |
| When the root was treated as one module | `Modules: there is no build definition (pom.xml or settings.gradle(.kts)), …` or `Modules: the build definition has no submodules, …` |

`report` writes only line (3) and the summary. The lines of `suggest-entrypoints` are in 12.6. Numbers are written without digit grouping. A key whose English text is missing falls back to Japanese and produces a `MESSAGE_FALLBACK` diagnostic.

**Standard error**

- Input errors: each problem is written as below (in Japanese). At most 20 are shown; the rest are summarised as `ほかに N 件の入力の誤りがあります（最初の 20 件を表示しました）。` ("N more input errors; the first 20 were shown").

  ```text
  入力の誤り：<reason>
    ファイル：<file>       (only when known)
    行：<line>             (only when known)
    項目：<item>           (only when known)
    直し方：<fix>
  ```

- Argument errors (picocli): one line of description and the line `  直し方：使い方を fsa <サブコマンド> --help で確かめてください（…）。`.
- Internal errors: `内部エラー：<fully qualified exception class>: <message>（詳しい情報は --verbose を付けて実行すると標準エラーに出ます）`. The stack trace follows only with `--verbose`.
- Input errors, argument errors and internal errors are **in Japanese only**, whatever `--lang` says (`FsaCommandLine` fixes the language to Japanese).
- In `analyze`, when no method matches an entry point: `Warning: no method matches entry point {selector} of feature {featureId} (…)` in the `--lang` language. The analysis continues.
- When a failure happens after the run directory was created: `The partly written run directory was kept: {path}` in the `--lang` language. The directory is not deleted.
- Values inserted into error texts (paths, items, reasons) are made printable: control characters, line and paragraph separators and bidirectional controls become `\uXXXX`, and values longer than 200 code points are cut and get `…` (`DisplayText`).

**Logging**: nothing is logged by default (`logback-spring.xml` sets root to `OFF`; the only appender is standard error). With `--verbose`, `cherry.fsa` is set to DEBUG and everything else to WARN, written to standard error as `HH:mm:ss.SSS LEVEL logger - message`. There is no file or remote appender.

**Encoding**: standard output and standard error are written in their streams' encodings (`stdout.encoding`, `stderr.encoding`).

## 3. Input formats

### 3.1 Common reading rules for definition and config files (YAML safety limits)

The entry point definition, the platform definition and the config file are read by the same machinery (`InputText`, `SafeDocuments`).

| Rule | Detail |
|---|---|
| File | Must be a regular file (symbolic links are followed, but a directory, named pipe or device as the target is an error). A missing file is an error |
| Size | Up to 10 MB (10,485,760 bytes), counted while reading; exceeding it is an error |
| Encoding | Strict UTF-8 (a leading BOM is skipped). Undecodable bytes are an error with the line of the first one |
| Format | Decided by extension (`.yaml`/`.yml` YAML, `.json` JSON, `.csv` CSV; case-insensitive) |
| Forbidden in YAML | Tags (`!`, `!!`), anchors (`&`), aliases (`*`), merge keys (`<<`), a second document (after `---` and so on). Each is an error with its line |
| Duplicate keys | The same key twice in one mapping is an error (YAML and JSON) |
| Nesting | Up to 64 levels (the root mapping or list counts as 1). Values up to 10 MB |
| Syntax errors | Unreadable YAML/JSON is an error at that position; reading stops there |
| Types | Values are only strings, numbers, booleans, null, lists and mappings. No polymorphic typing |
| Empty value | A YAML `key:` with no value is read as an empty string. `key: null` and `key: ~` are null |

Problems are collected without stopping, sorted by line (problems without a line first), and up to 20 are shown.

### 3.2 Entry point definition (YAML, JSON)

```yaml
schemaVersion: "1.0"            # optional; must be 1.x
features:                       # required; one or more
  - featureId: ORDER_PLACE      # required; letters, digits, _ and - (1-64); unique in the file
    description: Place an order # optional (string or null)
    entrypoints:                # required; one or more
      - method: cherry.app.order.OrderController#place(cherry.app.order.OrderForm)
      - method: cherry.app.order.OrderBatch#run     # without parameters: all overloads of that name
```

| Item | Type | Required | Rule |
|---|---|---|---|
| (root) | mapping | yes | Only `schemaVersion` and `features` are allowed |
| `schemaVersion` | string or number | no | Regex `1(\.[0-9]+)*`; otherwise an error |
| `features` | list | yes | Empty is an error |
| `features[i]` | mapping | — | Only `featureId`, `description`, `entrypoints` are allowed |
| `featureId` | string | yes | `[A-Za-z0-9_-]{1,64}`. Duplicates are an error |
| `description` | string or null | no | An empty value (`description:`) is an empty string |
| `entrypoints` | list | yes | Empty is an error |
| `entrypoints[j]` | mapping | — | Only `method` is allowed |
| `method` | string | yes | Selector syntax below. The same selector twice in one feature is an error |

**Selector syntax** (`SignatureText`, `MethodSelector`)

- `FQCN#methodName(paramType,...)` (with a parameter list; `()` means exactly the no-argument method) or `FQCN#methodName` (all overloads).
- Exactly one `#`, not first or last. Parentheses must be balanced.
- No whitespace.
- No type arguments `<...>` (except the constructor name `#<init>`, e.g. `a.b.C#<init>(int)`).
- No varargs `...`; write an array `[]` instead (e.g. `java.lang.String[]`).
- The declaring type must be an FQCN containing `.` (types in the unnamed package cannot be selected). Nested types use `$` (e.g. `cherry.app.Outer$Inner#run`). Writing `.` passes the syntax check but matches no method.
- Parameter types are FQCNs or primitives (`boolean`, `byte`, `char`, `short`, `int`, `long`, `float`, `double`, also as arrays), written with type arguments erased (e.g. `java.util.List`).
- The same selector may appear in several features (they share that entry point).

An entry point that matches nothing is not an error: it produces a warning (`ENTRYPOINT_NOT_FOUND`) and the analysis continues.

### 3.3 Platform definition (YAML, JSON, CSV)

**YAML and JSON**

```yaml
schemaVersion: "1.0"
rules:                                        # required; may be empty
  - id: common-util                           # optional; default rule-<rule number>
    file: "**/common/**/*.java"               # file granularity (glob)
  - class: { package: cherry.app.common }     # class granularity: exactly one of package, fqcn, suffix, annotation
  - class: { suffix: Util }
  - class: { fqcn: "cherry.app.Outer$Inner" }
  - class: { annotation: org.springframework.context.annotation.Configuration }
  - method: cherry.app.order.OrderService#audit(java.lang.String)   # method granularity (selector)
```

| Item | Type | Required | Rule |
|---|---|---|---|
| (root) | mapping | yes | Only `schemaVersion` and `rules` are allowed |
| `rules` | list | yes | May be empty |
| `rules[i]` | mapping | — | Only `id`, `file`, `class`, `method` are allowed; exactly one of `file`, `class`, `method` |
| `id` | string or null | no | `[A-Za-z0-9_-]{1,64}`. Omitted or null gives `rule-<n>` (n = 1-based position in `rules`, counting rules with errors). Duplicates, including generated IDs, are an error |
| `file` | string | — | Glob (3.6) |
| `class` | mapping | — | Exactly one of `package`, `fqcn`, `suffix`, `annotation` |
| `method` | string | — | Selector (3.2) |

**CSV**

```csv
id,granularity,matchBy,pattern
common-util,FILE,GLOB,**/common/**/*.java
,CLASS,SUFFIX,Util
,METHOD,SIGNATURE,"cherry.app.order.OrderService#audit(java.lang.String)"
```

- RFC 4180 quoting (including line breaks inside a value). A trailing comma is an error.
- Rows whose cells are all empty are skipped. The first non-empty row is the header and must be exactly `id,granularity,matchBy,pattern`.
- Every row has exactly 4 columns. An empty `id` gives `rule-<n>` (n = 1-based position among the non-empty rows after the header).
- `granularity` and `matchBy` are upper case, and the pair must be one of `FILE,GLOB`, `CLASS,FQCN`, `CLASS,PACKAGE`, `CLASS,SUFFIX`, `CLASS,ANNOTATION`, `METHOD,SIGNATURE`.

The same content written in any of the three formats gives the same list of rules with the same IDs. The order of rules matters (9.2).

**Pattern syntax**

| matchBy | Syntax |
|---|---|
| `GLOB` | Glob of 3.6 |
| `FQCN` | Java identifiers separated by `.`, containing at least one `.` (not first); `$` allowed |
| `ANNOTATION` | Same as `FQCN` (a simple name is not allowed) |
| `PACKAGE` | Java identifiers separated by `.` (one segment allowed); no `$` |
| `SUFFIX` | Non-empty, only characters valid in a Java identifier |
| `SIGNATURE` | Selector (3.2) |

Matching semantics are in 9.2.

### 3.4 Config file (`fsa.yaml`)

```yaml
schemaVersion: "1.0"
projectRoot: ../..
entrypoints: ./entrypoints.yaml
platform: ./platform.yaml
outputDir: ./output
format: [jsonl, json, csv, md]
allocation: EQUAL_REACH
rulesetVersion: "1.0"
lang: ja
includeTests: false
modules: []
excludeModules: []
exclude: ["samples/**", "buildSrc/**"]
classpath: ["../../build/self-analysis-cp"]
```

(Based on `samples/self-analysis/fsa.yaml`.)

| Key | Type | Corresponding argument |
|---|---|---|
| `schemaVersion` | string or number | none. Must match `1(\.[0-9]+)*`; not used otherwise |
| `projectRoot` | string (path) | `--project-root` |
| `entrypoints` | string (path) | `--entrypoints` |
| `platform` | string (path) | `--platform` |
| `outputDir` | string (path) | `--output-dir` |
| `format` | list of strings | `--format` |
| `allocation` | string | `--allocation` |
| `rulesetVersion` | string or number (`1.0` may be unquoted) | `--ruleset-version` |
| `lang` | string | `--lang` |
| `includeTests` | boolean | `--include-tests` |
| `modules` | list of strings | `--module` |
| `excludeModules` | list of strings | `--exclude-module` |
| `exclude` | list of strings | `--exclude` |
| `classpath` | list of strings (paths) | `--classpath` |

- The root must be a mapping. Unknown keys are an error (the fix lists the allowed keys).
- A value of the wrong type is an error. Every list element must be a string.
- A key whose value is null (`key: null`) is treated as not written. An empty value (`key:`) is an empty string, which is an error for a path.
- Paths are resolved from the config file's directory (2.5).
- The meaning of values (such as the `allocation` name) is checked with the same rules as arguments (2.2).
- The extension is `.yaml` or `.yml` (YAML) or `.json` (JSON), case-insensitive. `.csv` and unknown extensions are errors.

### 3.5 Classpath (dependency JARs)

These JARs are used for type resolution. Without them, resolution uses only the sources and the JDK.

**Expansion (while deciding settings; `ClasspathExpander`)**

1. Make each entry absolute (2.5).
2. For a directory, take the regular files directly inside whose names end with `.jar` (case-insensitive), sorted by name. Subdirectories are not visited.
   - A direct child that is a symbolic link whose real path is outside the directory is not read and produces a `CLASSPATH_ENTRY_SKIPPED` warning.
   - A directory with no JAR, or one that cannot be listed, produces a `CLASSPATH_EMPTY_DIRECTORY` warning.
3. A regular file must have a name ending with `.jar` (otherwise an error).
4. A path that does not exist is an error.
5. JARs with the same real path are kept once (the first).
6. More than 1,000 JARs, or a total file size above 4 GB (4,294,967,296 bytes), is an error.

**Check before use (in the call-graph stage; `JarInspector`)**

Each JAR is opened as a zip file. If any of the following holds, the JAR is not used and a `CLASSPATH_ENTRY_SKIPPED` warning is produced:

- more than 100,000 entries;
- one entry expanding to more than 64 MB;
- entries expanding to more than 1 GB in total (counted by actually reading, not by trusting the sizes in the central directory);
- the file cannot be read as a JAR (corrupt zip, no permission and so on).

JARs are read only as class-file bytes (javassist-based `JarTypeSolver`) and never loaded into a class loader. `Class-Path` manifest entries are not followed.

### 3.6 Glob syntax

Excludes (`--exclude`) and file-granularity platform rules use the same glob (`Glob`), matched against the whole path relative to the project root (`/` separators).

| Syntax | Meaning |
|---|---|
| `**` | Zero or more directories. Only allowed as a whole path segment |
| `*` | Zero or more characters other than `/` |
| `?` | One character other than `/` |
| other characters | Themselves |

- `[`, `]`, `{`, `}`, `\`, empty segments (`a//b`, a leading or trailing `/`), and `**` as part of a segment (e.g. `a**`) are errors. An empty pattern is an error.
- Matching is case-sensitive on every OS (the OS-dependent `PathMatcher` is not used).
- Example: `**/build/**` matches `build`, `a/build` and `a/build/x/Y.java`.

## 4. Project scanning

### 4.1 Module detection

Modules are detected only by reading files, never by running Maven or Gradle (`ModuleResolver`). The root (`.`) is always a module.

**Maven**: if the project root has a `pom.xml`, the values of `<project><modules><module>` are followed (into child `pom.xml` files, breadth-first, each directory once).

- A value that points to a file (`pom.xml`) makes its directory the module.
- Values whose real path is outside the project root, missing, or without a `pom.xml` are skipped with a `MODULE_NOT_FOUND` warning.
- `pom.xml` is limited to 10 MB. A DTD (`<!DOCTYPE`) or an entity reference is an input error. Element nesting is limited to 64. External entities and schemas are never read. `<modules>` inside `<profiles>` and parent poms are not read. A pom that is not valid XML is an input error.

**Gradle**: `settings.gradle.kts` and `settings.gradle` in the project root are read (both, if both exist).

- A small tokenizer tells comments from strings (`'...'`, `"..."`, triple quotes, `\` escapes). Of the arguments of `include(...)` and `include '...'`, only strings without `$` are taken. A call without parentheses ends at the end of the line (a line ending with a comma continues) or at a semicolon.
- `'a:b'` gives two modules, `a` and `a/b` (a leading `:` is removed).
- Non-string arguments, `includeBuild`, `includeFlat`, `projectDir`, strings containing `$`, or undecodable UTF-8 bytes (read with replacement) produce one `MODULE_DETECTION_INCOMPLETE` warning per file; detection continues with what was found.
- A module directory that is missing or outside the root produces a `MODULE_NOT_FOUND` warning, and its nested modules are skipped.

**Single module**: if the root is the only module found, a `SINGLE_MODULE` info diagnostic is recorded and one line is written to standard output (with different texts for "no build definition" and "no submodules").

**Selection and exclusion**: the names given to `--module` and `--exclude-module` must be detected module paths (otherwise an input error that lists the modules found).

- With `--module`, only the given modules and the modules nested under them are analysed. `.` selects everything.
- `--exclude-module` removes the given modules and those nested under them.

### 4.2 File listing

The directory tree is walked from the real path of the project root, in name order (`DefaultProjectScanner`).

1. Symbolic links are resolved to real paths. Broken links and links pointing outside the project root are not followed and produce a `SYMLINK_SKIPPED` info diagnostic. Coming back to an already visited real directory (a cycle) is skipped the same way.
2. A directory is not entered if any of the following holds:
   - it matches a user exclude glob;
   - it matches a default exclude, `**/build/**` or `**/target/**`. If it is not a `build`/`target` directly under a module and contains `.java` files, an `EXCLUDED_BY_DEFAULT` info diagnostic is recorded. The default excludes cannot be removed;
   - it is a test directory and `--include-tests` is not set (4.3).
3. Regular files whose names end with `.java` (case-sensitive) are candidates. Files matching an exclude glob, files in excluded modules, and test files (without `--include-tests`) are not counted.
4. Each file belongs to the deepest module whose path contains it.
5. Files with the same real path are listed once.
6. Finally, files are sorted by relative path.

### 4.3 Test code

Test code is a path whose part relative to the module directory starts with `src/<name>/`, where `<name>` starts with `test` or ends with `Test` (e.g. `src/test`, `src/testFixtures`, `src/integrationTest`). It is counted only with `--include-tests` (`includeTests: true` in the config file).

### 4.4 Encoding and path form

- Sources are read as bytes and decoded as UTF-8. A leading BOM is not counted as line content. Undecodable bytes are replaced with U+FFFD, and an `ENCODING_INVALID` warning is recorded with the line of the first one (line breaks are found from the LF/CR bytes, so the line count does not change).
- There is no size limit for analysed sources.
- Relative paths use `/` on every OS and are made by joining the directory entry names as they are. Relative paths, signatures and glob matching in the outputs all use this form.
- Paths in the settings of `run.json`, in the "Settings used" table of `report.md`, and the output directory in the terminal summary are OS-native absolute paths.
- Output files always use LF line endings on every OS.

## 5. Line counting

### 5.1 Line breaks

LF, CRLF and a lone CR all end a line (as in the Java Language Specification). If characters follow the last line break, one more line is counted. An empty file has 0 lines. code + comment + blank always equals the number of physical lines counted from the line-break bytes (otherwise an internal error).

### 5.2 Line classes

A state machine (`StateMachineLineClassifier`) reads one character at a time. There are five states, carried over line boundaries: normal, in block comment, in string, in char literal, in text block.

| State | Characters | Action |
|---|---|---|
| normal | `//` | has comment; skip the rest of the line |
| normal | `/*` | has comment; enter block comment (also `/**` Javadoc) |
| normal | `"""` followed only by whitespace to the end of the line | has code; enter text block |
| normal | `"` | has code; enter string |
| normal | `'` | has code; enter char literal |
| normal | non-whitespace | has code |
| block comment | `*/` | has comment; back to normal |
| block comment | non-whitespace | has comment |
| string / char literal | any | has code. `\` skips the next character too. The closing quote returns to normal |
| text block | `\` | has code; skips the next character too |
| text block | `"""` | has code; back to normal |
| text block | non-whitespace | has code |

- An unclosed string or char literal returns to normal at the end of its line (syntax errors are left to the parser).
- Whitespace is any character for which `Character.isWhitespace` or `Character.isSpaceChar` is true.
- The class of a line: `CODE` if it has code; otherwise `COMMENT` if it has comment; otherwise `BLANK`. A line with both code and comment is `CODE`.
- Inside a text block, every line except whitespace-only lines is `CODE`; whitespace-only lines are `BLANK`.
- `//` and `/*` inside strings or text blocks are not comments. Quotes inside comments are not strings.

These rules follow cloc, except for the lone CR (chapter 15).

### 5.3 Method ranges

Each declaration treated as a method (chapter 6) gets a range (start line to end line).

- Treated as methods: in top-level types and named nested (member) types, ordinary methods (including those without a body and interface default/static/private methods), constructors, compact constructors of records, annotation type elements, and methods in enum constant bodies.
- The range runs from the line of the declaration's first token (including annotations, modifiers and type parameters) to the line of the closing brace or `;`. Javadoc is not part of the range (but it belongs to the method by 5.4).
- Lambdas, anonymous classes, local classes and local records inside a method are not collected as methods; their lines are part of the enclosing method's range.
- Field initialisers and initializer blocks (including anonymous classes and lambdas inside them) are not methods; their lines are outside every method range.
- The declaration lines of named nested types (`class Inner {` and so on) belong to no method range.

### 5.4 Line attribution (in-method, out-of-method, unattributed)

The destination of each line of a file is decided as follows (`JavaParserStructureAnalyzer#measureFile`).

1. **Owner**: sort the ranges by start line (then start column). The owner of a line is the earliest-starting method whose range contains the line. If two methods share a line, the earlier one owns it, and the later one may get 0 lines.
2. **Backwards**, from the last line to line 1:
   - a line with an owner belongs to that method;
   - a `CODE` line without an owner is out-of-method;
   - a `COMMENT` or `BLANK` line without an owner gets the destination of the first following line that either has an owner or is an ownerless `CODE` line. If there is none, it is unattributed.

The results:

| Line | Destination |
|---|---|
| Javadoc, comments and blank lines just before a method | that method (in-method) |
| Annotation lines of a method | that method (inside its range) |
| A comment just before a field | out-of-method (the field line is code) |
| The licence header at the top of a file | out-of-method (the `package` line is code) |
| Comments between the last method and the closing brace of the class | out-of-method |
| Comments and blank lines after the last code line of the file | unattributed |

Example: in `samples/self-analysis`, `AllocationEngine.java` has 20 comment lines out-of-method (the licence header and the type's Javadoc), and the 6 comment lines of the Javadoc of `allocate` are inside that method (`intermediate/files.jsonl` and `methods.jsonl`).

For each file, "sum of methods + out-of-method + unattributed = file total" is checked for code, comment and blank (otherwise an internal error).

### 5.5 Files that cannot be parsed

| Case | Treatment | Reason (`parseFailureReason`) |
|---|---|---|
| The file cannot be read (I/O error) | unparsed with 0 lines | `cannot read file: <exception simple name>` |
| Bracket nesting (`(`, `{`, `[`) deeper than 1,000 (not counting brackets inside comments, strings, char literals and text blocks) | unparsed without parsing | `nesting too deep: <depth> levels of brackets (limit 1000)` |
| Syntax error (JavaParser 3.28.2, language level Java 25) | unparsed | first line of JavaParser's first problem message |
| `StackOverflowError` while parsing or walking the tree | unparsed | `nesting too deep: stack overflow while parsing` (or `... walking the syntax tree`) |

All lines of an unparsed file are out-of-method (`inMethod` 0, `outsideMethod` = totals, `unattributed` 0), and a `PARSE_FAILED` warning is recorded. In allocation, all lines of the file go to the `UNPARSED` bucket (unless a file-granularity platform rule matches; 9.1). Parsing and tree walking run one by one on a single dedicated thread with a 64 MB stack.

## 6. Structure and method signatures

### 6.1 Signature form

`declaringType#name(type1,type2,...)` (no whitespace; parameter types joined by commas). Equality and order of signatures follow this string (lexicographic, Java `String#compareTo`).

| Part | Form |
|---|---|
| `declaringType` | FQCN of the declaring type. Nested types use `$` (`cherry.app.Outer$Inner`). The simple name in the unnamed package |
| enum constant body | `EnumFQCN$CONSTANT` (e.g. `a.b.Op$PLUS`) |
| `name` | Method name. Constructors and compact constructors are `<init>`. The (synthetic) static initialiser is `<clinit>` |
| parameter types | FQCN with type arguments erased (nested with `$`). Primitives as they are. Arrays end with `[]`. Varargs add one `[]` |
| type variables | Erasure of the first bound; `java.lang.Object` if there is no bound |
| compact constructor parameters | The record component types |
| annotation type elements | No parameters (`name()`) |

Example: `cherry.fsa.allocation.AllocationResult#<init>(java.lang.String,cherry.fsa.core.AllocationMode,java.util.List,java.util.Map,...)`

### 6.2 Type name resolution (without dependency JARs)

Names written in signatures, annotations and supertypes are turned into FQCNs without dependency JARs, in this order (`TypeNameResolver`). The first match wins; if nothing matches, the name is kept as written.

1. A type variable: its first bound (6.1).
2. Enclosing types (inner to outer): `Enclosing$Name` if it is a source type; the enclosing type itself if the name is its own name.
3. Top-level types in the same file.
4. Single-type imports (non-static). Nested types are converted to source or JDK form (`$`).
5. Source types in the same package.
6. `java.lang.<Name>` if it exists in the running JDK.
7. On-demand imports (`pkg.*`) where `pkg.<Name>` is a source type.
8. If there is exactly one on-demand import and the name starts with an upper-case letter, `pkg.<Name>` (a guess).

A qualified name such as `Map.Entry` is resolved by resolving its first segment as above and joining the rest with `$`. A fully qualified name whose first segment does not resolve is converted to `$` form if it is a nested source or JDK type, and kept as written otherwise.

### 6.3 Types

Recorded types are top-level types, named nested types (including those inside enum constant bodies) and enum constant bodies. Local and anonymous classes are not recorded.

| Item | Content |
|---|---|
| `fqcn` | Form of 6.1 |
| `annotations` | Names of the type's annotations (resolved by 6.2) |
| `supertypes` | The `extends` types, then the `implements` types (resolved by 6.2). For an enum constant body, `[EnumFQCN]` |
| `isInterface` | true for an interface or an annotation type |
| `isSpringComponent` | true if the type carries a Spring mark |

Spring marks are these nine annotations, plus annotation types in the source that carry a mark (transitively): `org.springframework.stereotype.Component`, `Service`, `Repository`, `Controller`; `org.springframework.web.bind.annotation.RestController`, `ControllerAdvice`, `RestControllerAdvice`; `org.springframework.context.annotation.Configuration`; `org.springframework.boot.autoconfigure.SpringBootApplication`.

### 6.4 Distinguishing duplicates

- If several types have the same FQCN, the second and later (in relative-path and start-line order) become `FQCN@<relativePath>:<startLine>`, with a `DUPLICATE_SIGNATURE` warning.
- If several methods have the same signature (after the type renaming), the second and later (in relative-path, start-line and start-column order) get the declaring type `Type@<relativePath>:<startLine>`, with the same warning.
- Whitespace characters in the relative path become `%XX` (two hex digits), because signatures cannot contain whitespace.
- Distinguished methods never match an entry point selector.

### 6.5 Implicit role (implicitRole)

Each method gets the first role that applies, in this order (`ImplicitRoles`).

| Role | Condition |
|---|---|
| `ENTRY_POINT` | Matches the selector of any feature (except distinguished methods). Never set by `suggest-entrypoints` |
| `INJECT_CONSTRUCTOR` | A constructor or compact constructor where (a) the declaring type carries a Spring mark and the constructor has at least one parameter, or (b) it is annotated with `org.springframework.beans.factory.annotation.Autowired` |
| `GETTER_SETTER` | A non-static ordinary method that is a getter or setter (below) |
| `NORMAL` | Anything else |

- Getter: the name is `get` + upper-case letter, or `is` + upper-case letter with a `boolean`/`java.lang.Boolean` return type; no parameters; not `void`; the body is exactly one statement, `return x;` or `return this.x;`, where x is a field of the declaring type or a record component.
- Setter: the name is `set` + upper-case letter; one parameter; `void`; the body is exactly one statement, `this.x = p;` or `x = p;`, where x is a field, p is the parameter, and x is not the parameter's own name.

Implicit roles are used by the implicit class fallback (8.4).

### 6.6 Synthetic methods

Only the following methods that are not written in the source are added as synthetic methods (`SyntheticMethods`). They have no lines and do not appear in `methods.jsonl` or `reach.jsonl`. They do appear as callers and callees of call sites and in reach paths (`shortestPath`).

| Synthetic method | When it is added |
|---|---|
| Default constructor `X#<init>()` | A class (not an interface) or an enum with no written constructor |
| Canonical constructor `X#<init>(componentTypes,...)` | A record with no written constructor (including a compact constructor) of that signature |
| Static initialiser `X#<clinit>()` | A type with a static field initialiser (including an interface field initialiser), a static initializer block, or enum constants |

Record component accessors and implicit enum members such as `values()` and `valueOf(String)` are not synthesised. If they are not written in the source, calls to them are counted as external calls (7.7).

## 7. Call graph

### 7.1 Collecting call expressions and callers

For each recorded type of a parsed file, the syntax tree is walked without recursion and call expressions are collected (`CallSiteCollector`).

| Expression | Position (line, column) |
|---|---|
| Method call `a.m()` | The position of the method name (`b` and `c` in `a.b().c()` are separate sites) |
| `new X(...)` | Start of the expression |
| `this(...)`, `super(...)` | Start of the statement |
| Method reference `X::m`, `X::new` | Start of the expression |
| Enum constant creation | Start of the constant |
| Implicit `super()` | Start of the constructor declaration (for a synthetic default constructor, of the type declaration) |
| `close()` called implicitly by a try-with-resources resource (one per resource) | Start of the resource declaration (including `final` and annotations); for `try (r)` and `try (this.f)`, start of the expression |

Callers:

| Where the expression is | Caller |
|---|---|
| Body of a method, constructor or compact constructor | That method |
| Default value of an annotation type element | That element |
| Inside a lambda, anonymous class or local class | The enclosing method |
| Instance field initialiser, instance initializer block | Every constructor that does not start with `this(...)` and every compact constructor (if none, the synthetic default constructor). One expression may have several callers |
| Static field initialiser, static initializer block, interface field | `X#<clinit>()` |
| Enum constant creation and its arguments, field initialisers in enum constant bodies | The enum's `<clinit>()` |

Expressions in places where no caller can be decided are not collected. Each expression is resolved exactly once, and a call site (or unresolved call) is recorded for each caller.

**Implicit `close()` of try-with-resources**: each resource is treated as a call to the no-argument `close()` of the static type of the resource. The static type is the declared type for a declaration, the type of the initializer for `var`, and the type of the expression for `try (r)` and `try (this.f)`; for a type variable it is the bound (`java.lang.Object` if none). The type and its `close()` are decided by the type-resolution component, and the call is then handled like a written `r.close()`: a source declaration is expanded as in 7.4 (with the edge to the declaration if it is abstract); a declaration outside the source becomes edges to overrides in source subtypes (expansion of methods outside the source in 7.4) or an external call (7.7). If the resource type cannot be found, the call is unresolved with `NOT_IN_SOURCE` (`AMBIGUOUS` for duplicate types); if the component fails, with `RESOLVER_ERROR`. Whether there are catch or finally blocks, and the closing order, do not matter.

### 7.2 Type resolution

Type resolution uses JavaParser's symbol solver with a `CombinedTypeSolver` made of, in this order (`TypeResolution`):

1. **Source types** (`SourceTypeSolver`): types are looked up in the syntax trees built by structure analysis (the sources are not read again). When several source types share an FQCN, the one in the caller's module is chosen; if that does not give exactly one, the lookup returns "not found" and the expression becomes `AMBIGUOUS`. The module here is the file path minus the package directories minus a trailing `src/<sourceSet>/java` (e.g. `web/api/src/main/java/com/example/A.java` is `web/api`; `.` if the source root is the project root).
2. **JDK types** (`ReflectionTypeSolver`): only types in packages of the running JDK's system modules whose names start with `java.` or `jdk.`. Types on the tool's own classpath (Spring, Jackson and so on) are not visible.
3. **Dependency JAR types**: one `JarTypeSolver` per usable JAR (3.5). A runtime exception inside it becomes "not found" and is reported once per JAR and class as a `CLASSPATH_ENTRY_SKIPPED` warning. A JAR that cannot be opened gets the same warning and is not used.

During resolution, a `JavaSymbolSolver` with the same solver chain is attached to every syntax tree and detached afterwards.

### 7.3 Fallback resolver

Used only for expressions (method calls, `new`, `this(...)`, `super(...)`) whose callee the type-resolution component could not decide (`FallbackResolver`). It never guesses from the name and argument count alone.

- Receiver type: for no receiver or `this.`, the caller's type. For a name: a local variable, parameter, lambda parameter or pattern variable declared before the use (`var` only when initialised with `new` or a cast), then a field or record component of the caller's type, then a type name (6.2). For `this.f`, the field's type. Other expressions are not decided.
- `new X(...)` is `X#<init>`. `this(...)` is `<init>` of the caller's type. `super(...)` is `<init>` of the `extends` type (`NOT_IN_SOURCE` if there is no `extends`).
- If the receiver type is not a source type (including arrays): `NOT_IN_SOURCE`.
- Candidates are the methods declared by that type with the same name and argument count. With no candidate: `NOT_SUPPORTED_YET` for an ordinary method call on an interface or on a class with `extends` (re-mapped later by 7.8), otherwise `NOT_IN_SOURCE`.
- Argument types: literals (`null`, string, text block, `int`, `long`, `boolean`, `char`, `float`, `double`), the type of `new` and casts, the declared type of variables and fields. Otherwise the type-resolution component is asked. If some argument type is in neither the source, the JDK nor the JARs: `NOT_IN_SOURCE`; if some is unknown: `AMBIGUOUS`.
- When all argument types are known: a single candidate whose parameter types match exactly wins. With no exact match, a single candidate to which the arguments are assignable (same type; `null` to a reference type; same type after boxing; to `java.lang.Object`; to a source supertype; to a JDK/JAR supertype) wins. Otherwise `AMBIGUOUS`. Widening primitive conversions (`int` → `long`) are not handled.

### 7.4 Dispatch expansion and dispatchTargetCount

When the callee is a source method and the call can be overridden, it is expanded to the methods that actually run for the receiver type and its subtypes (`TypeHierarchy#dispatchTargets`).

**Not expanded**: static, private and final methods; methods of final classes, records, and enums without constant bodies; constructors, compact constructors and annotation elements; `super.m()` and `super::m`; `new`, `this(...)`, `super(...)`.

**Expansion**

1. Start type: the receiver's declared type if it is a source type that has the callee's type as a supertype; otherwise the callee's declaring type.
2. For the start type and each of its subtypes (direct and indirect; anonymous and local classes are not recorded types and are not included), decide the method that runs on an instance of that type:
   - if the type declares a method that overrides (or is) the callee: that method if it has a body, nothing if it is abstract;
   - an interface that is not the start type: nothing;
   - for a class, walk up the superclasses: the first override found (if it has a body; nothing if abstract);
   - otherwise, the default methods of the interfaces implemented by the type and its superclasses that are not ancestors of another found default (the most specific ones).
3. Override test: same name, same parameter count, and each parameter type equals the parent method's parameter type after substituting the type arguments the subtype passed to the parent and erasing them. When type arguments are unknown (raw inheritance, wildcards, the subtype's own type variables), a type-variable parameter matches any type (e.g. `handle(Order)` in a class implementing `Handler<Order>` overrides `Handler<T>#handle(T)`).
4. If the statically resolved callee is a source method without a body (an abstract method of an interface, an abstract class or an enum; static and native methods and annotation elements are excluded), its declaration is added to the methods found in step 2. If the receiver type only inherits the method from a parent interface, the statically resolved callee is the parent's declaration, so that is added. A call to an interface that redeclares an `Object` method also adds that interface's declaration.
5. The methods found are de-duplicated and sorted by signature, and a call site to each is recorded for each caller. The `dispatchTargetCount` of each record is the number of callees of that expression (including the declaration of step 4; 1 if not expanded), which equals the number of lines with the same `callSiteId`.
6. If step 2 finds no method with a body: if the start type or the callee's type is a type that an anonymous or local class extends or implements (or an ancestor of one), or a source interface with exactly one abstract method while the sources contain a lambda or method reference, the call is not unresolved (the code is reached through the method where it is created); only the call site to the declaration of step 4 remains. Otherwise an unresolved call with reason `NO_IMPLEMENTATION` is recorded. Since the call site to the declaration of step 4 also exists, the same call site then appears in both `callsites.jsonl` and `unresolved.jsonl` (with `dispatchTargetCount` 1, counting only the declaration).

**Expansion of methods outside the source**: when the callee is a JDK/JAR method that is neither static nor private and the call is not through `super`, it is expanded to overrides in the source (`externalDispatchTargets`).

- If the receiver's declared type is a source type: that type and its subtypes. If it is a type outside the source (or unknown, in which case the method's declaring type is used): the source types that extend or implement it (also through ancestors outside the source).
- If the receiver's declared type is `java.lang.Object` (including unbounded type variables), it is not expanded.
- The override test compares with the external method's parameter types after substituting the type arguments as seen from the source type and erasing them (a parameter that stays a type variable matches anything).
- If any are found, call sites to them are recorded; otherwise it is an external call (7.7).

### 7.5 Constructor calls

| Code | Callee |
|---|---|
| `new X(...)` (X a source type) | The constructor decided by type resolution. If it returns a default constructor without a declaration, the synthetic default constructor; if it returns the canonical constructor of a record, that record's compact constructor (when the parameter count matches). If neither can be mapped: `NOT_IN_SOURCE` (the diagnostic text adds `unmapped source constructor <type>`) |
| `new X(...)` that type resolution cannot decide | If X has a synthetic default constructor (including a record's canonical one) with a matching parameter count and no written constructor with that count, that synthetic constructor; otherwise the fallback resolver |
| `this(...)` | Resolved by type resolution inside a class. Inside a record or enum, type resolution is not used and the fallback resolver picks a constructor of that type (`this(...)` inside a local record creates no edge) |
| `super(...)` | Same as above (the parent is the `extends` type) |
| Implicit `super()` | From every written constructor whose first statement is not `this(...)`/`super(...)`, and from the synthetic default constructor of a class, to the no-argument constructor (written or synthetic) of the superclass in the source. Not recorded if the superclass is not in the source or has no no-argument constructor, or for enums and records |
| Enum constant `A(1)` | From the enum's `<clinit>()` to the enum constructor with a matching parameter count (if exactly one; otherwise `AMBIGUOUS`). With no written constructor and no arguments, the synthetic default constructor (with arguments, nothing is recorded) |
| `X::new` | See 7.6 |
| `T[]::new`, `new T[n]` | Not a call (nothing recorded) |

### 7.6 Method references and lambdas

- Calls inside a lambda body are calls from the enclosing method (7.1). A lambda itself is not a call site.
- A method reference such as `X::m` is resolved to one method from the functional type it is assigned to, by type resolution. If resolved, it is treated like a method call (including the expansion of 7.4). If not, it is `AMBIGUOUS` when there is a type ambiguity or the receiver is known (`this`, `super`, a type name, or the name of a source type), otherwise `RECEIVER_UNKNOWN`. It is never guessed by name.
- `X::new`: if the receiver is not a type expression, `RECEIVER_UNKNOWN`. The type is resolved by type resolution; for a JDK/JAR type it is an external call. For a source type, one of its constructors (written or synthetic) is chosen to fit the parameters of the functional method: if exactly one has the right parameter count, that one; if several, the one with the same parameter types; otherwise exactly one that fits with boxing. If the functional type is unknown, only when the type has exactly one constructor. Otherwise `AMBIGUOUS`. If the type cannot be found, `NOT_IN_SOURCE` (`AMBIGUOUS` for an ambiguity). Varargs constructors are never chosen.
- Calls to members of anonymous or local classes create neither an edge nor an unresolved call (their lines and calls are followed as part of the enclosing method).

### 7.7 External calls

A call whose callee is decided but maps to neither a source method nor a synthetic method, and has no source override to expand to (JDK/JAR methods, implicit members of source types such as record accessors or an enum's `values()`), is only counted as an external call. It is not used for reachability and is not written to the intermediate data (the count appears only in the `--verbose` log).

### 7.8 Unresolved reasons

| Reason | Diagnostic severity | Conditions |
|---|---|---|
| `NOT_IN_SOURCE` | INFO | The receiver or argument type is in neither the source, the JDK nor the JARs (e.g. an external library when no classpath is given). In the fallback resolver: the receiver is not a source type, there is no candidate (e.g. an implicit constructor), or `super(...)` has no parent. The type of `X::new` is not found. A call resolved to a constructor of a source type that cannot be mapped to a source signature. The receiver type is known to type resolution but an argument type is not found |
| `NOT_SUPPORTED_YET` | — | Never produced as a final reason in 0.1.4 (an intermediate value of the fallback resolver, re-mapped to `NOT_IN_SOURCE` if the receiver is known and to `RECEIVER_UNKNOWN` otherwise) |
| `AMBIGUOUS` | WARNING | A source FQCN cannot be decided to one type. In the fallback resolver: an argument type is unknown, or the candidates cannot be narrowed to one. An enum constant without exactly one constructor of matching parameter count. A method reference or `X::new` that cannot be decided to one target (the receiver is known) |
| `RECEIVER_UNKNOWN` | WARNING | The receiver type is unknown (both to the fallback resolver and to type resolution). The receiver of a method reference is unknown. The receiver of `X::new` is not a type expression or has no type declaration |
| `NO_IMPLEMENTATION` | WARNING | Dispatch expansion found no callee with a body (except the case of 7.4 step 6). If the callee is an abstract method, the same call site also has an edge to the declaration (it appears in both `callsites.jsonl` and `unresolved.jsonl`, with `dispatchTargetCount` 1) |
| `DYNAMIC` | WARNING | The callee is `java.lang.reflect.Method#invoke`, `java.lang.reflect.Constructor#newInstance`, `java.lang.Class#newInstance`, `java.lang.Class#forName`, `java.lang.invoke.MethodHandle#invoke`, `#invokeExact` or `#invokeWithArguments` |
| `RESOLVER_ERROR` | WARNING | A `StackOverflowError` inside type resolution. Type resolution threw an exception other than `UnsolvedSymbolException` and the fallback resolver also failed. Type resolution failed after the callee was decided. The receiver type is known to type resolution, the fallback resolver does not know the receiver, and all argument types are found. The diagnostic text is `RESOLVER_ERROR(<exception simple name>): <expression>` |

For an expression that type resolution could not resolve, the reason is decided in this order:

1. A type ambiguity (not decidable by module): `AMBIGUOUS`.
2. A method reference: as in the table above.
3. `new` mapped to a synthetic constructor: a call site to it.
4. The fallback resolver finds the callee: that callee (with the expansion of 7.4).
5. Otherwise: `RESOLVER_ERROR` if type resolution threw something other than `UnsolvedSymbolException`. If the fallback reason is `NOT_SUPPORTED_YET`: `NOT_IN_SOURCE` if the receiver is known, else `RECEIVER_UNKNOWN`. Otherwise the fallback reason.
6. If step 5 gives `RECEIVER_UNKNOWN`, the expression is a method call with a receiver, and type resolution knows the receiver's type (or the receiver is a call that resolves): `NOT_IN_SOURCE` if any argument type is not found, otherwise `RESOLVER_ERROR`.

One unresolved call is recorded per caller, with one `CALL_UNRESOLVED` diagnostic each (`<reason>: <expression>`). The expression text is built from the syntax tree tokens, with whitespace and comments collapsed to one space, cut at about 1,000 characters, and then processed by `DisplayText` (up to 200 code points).

### 7.9 Resolution cache and limits

- Each call expression is resolved once.
- `ResolutionCache` keeps "type → its subtypes" and "(start type, method) → methods that actually run". The results of expansion to external methods, the ancestors of types outside the source and the ancestors of source types are also cached for the duration of one run.
- Type-name results (including failures) are kept in the `CombinedTypeSolver` cache with strong references. Names that occur several times in the source are not cached, because the result depends on the caller's module.
- The caches have no size limit. At the end of the run the static caches of the resolution component are released.
- No `CallEdgeContributor` (a plug-in point to add calls) is registered in the 0.1.4 production configuration (`CONTRIBUTION_IGNORED` never occurs).

## 8. Reachability

### 8.1 Matching entry points

For each feature, each selector is matched against the source methods (synthetic methods are excluded; distinguished methods never match).

- The declaring type and the method name must be equal.
- A selector with a parameter list must have exactly the same parameter types. A selector without one matches every overload of that name (for a constructor, every `#<init>`).

The matched methods are the feature's entry points (distance 0, `ENTRY_POINT`). For a selector that matches nothing, `analyze` records an `ENTRYPOINT_NOT_FOUND` warning and also writes it to standard error.

### 8.2 Breadth-first traversal

`BreadthFirstReachabilityAnalyzer` does the following for each feature.

1. The queue is a priority queue ordered by (distance, signature), initialised with the entry points.
2. Take method m from the queue and look at its successors in signature order. A successor not yet reached is added with distance = m's distance + 1, predecessor = m and kind `DIRECT`, and queued. The successors are:
   - the callees (including synthetic ones) of the call sites whose caller is m;
   - if m is not `<clinit>` and m's declaring type has a `<clinit>()`, that `<clinit>()` (using a member of a class runs its static initialisation);
   - if m is a `<clinit>()`, the `<clinit>()` of its superclass in the source (class initialisation runs from the parent).
3. When the queue is empty, the implicit links (8.4) are added at once, and step 2 continues from them. This repeats until nothing more is added.

Because methods at the same distance are processed in signature order, the predecessor is "the lexicographically smallest caller at distance minus one". Distance and predecessor are fixed when a method is first added and never change. Methods are never visited twice, so recursion and cycles terminate.

### 8.3 Reach records

For every source method (not synthetic) reached by a feature, one record is written (`reach.jsonl`).

| Item | Content |
|---|---|
| `reachKind` | The kind when first added: `ENTRY_POINT` (entry point), `DIRECT` (via call sites), `IMPLICIT_CLASS_FALLBACK` (implicit link) |
| `callCount` | Number of call-site records whose caller was reached by the feature (including synthetic and linked callers) and whose callee is this method. Not necessarily 0 for an entry point |
| `shortestPath` | Signatures from the entry point to this method (predecessors followed back to the entry point). May include synthetic methods. Ends with this method |

Methods reached by no feature are unreached (they go to `UNREACHED` in allocation).

### 8.4 Implicit class fallback (IMPLICIT_CLASS_FALLBACK)

Methods called by frameworks have no caller in the source; they are linked to the features that use their class (`ImplicitLinker`).

1. Candidates (decided once for the whole graph): methods whose implicit role is `GETTER_SETTER` or `INJECT_CONSTRUCTOR` and that are the callee of no call site except calls from themselves.
2. In step 3 of 8.2, for each declaring type (same `declaringType`; a nested type is a different type) that has candidates not yet reached by this feature: if the feature has reached another (non-synthetic) method of that type as `ENTRY_POINT` or `DIRECT`, those candidates are added.
   - distance = the smallest distance among that type's `ENTRY_POINT`/`DIRECT` methods + 1;
   - predecessor = a method with that smallest distance (the lexicographically smallest on ties);
   - distances and predecessors are computed from the state before adding, all at once; links are added in signature order.
3. If no feature reaches the type, its candidates stay unreached.

## 9. Allocation

`DefaultAllocationEngine` computes allocation exactly with fractions (reduced `BigInteger` fractions). Rounding happens only for display. The input has the same content as the intermediate data (files, methods, reaches, platform rules, type annotations), and `analyze` and `report` compute the same way.

### 9.1 Order per file

Files are processed in relative-path order. In each file, targets are decided in this order. Zero-valued shares are not created.

1. **File-granularity platform rule**: look at `FILE`/`GLOB` rules in definition order. If one matches, all lines of the file (`totals`) go to `PLATFORM` (share `lineScope` `WHOLE_FILE`, `matchedRuleId` that rule). This applies whether or not the file was parsed. Done.
2. **Unparsed**: if the file is unparsed, all lines go to `UNPARSED` (`WHOLE_FILE`). Done.
3. **Methods**: the file's methods, in signature order, get targets by 9.3 (`IN_METHOD`). The totals per target are kept as the basis for the out-of-method ratio.
4. **Out-of-method**: split by the ratio of 9.5 (`OUTSIDE_METHOD`).
5. **Unattributed**: the unattributed lines go to `UNATTRIBUTED` (`UNATTRIBUTED`).

The total is the sum of the `totals` of all files.

### 9.2 Platform rule matching

| Granularity / matchBy | Applies to | Matches when |
|---|---|---|
| `FILE`/`GLOB` | file | the whole relative path matches the glob (3.6) |
| `CLASS`/`FQCN` | method | the declaring type equals the pattern or starts with `pattern$` (nested types and enum constant bodies included) |
| `CLASS`/`PACKAGE` | method | the package of the declaring type (before the last `.`) equals the pattern or starts with `pattern.` (sub-packages included) |
| `CLASS`/`SUFFIX` | method | the simple name of the declaring type (after the last `.` and `$`) ends with the pattern (case-sensitive) |
| `CLASS`/`ANNOTATION` | method | the declaring type's own annotations (names resolved by 6.3) contain the pattern. Annotations of enclosing types are not considered |
| `METHOD`/`SIGNATURE` | method | the selector matches (same as 8.1) |

- First, only the `FILE` rules are checked in definition order. If none matches, for each method the `CLASS` and `METHOD` rules are checked in definition order, and the first match is used.
- `CLASS` and `METHOD` rules apply only to method lines. Out-of-method lines (fields, enum constants and so on) are split by the ratio of 9.5, so only the matched methods' share of them goes to `PLATFORM` and the rest goes to other targets.
- Lines of a method matched by a rule are never allocated to features, even if the method is reached.

### 9.3 Targets of a method

A method that no rule matches is decided by the set R of features that reach it.

- If R is empty, all lines of the method (`inMethod`) go to `UNREACHED`.
- Otherwise, with weights w_f (9.4), feature f ∈ R receives `inMethod × w_f / Σw` (for code, comment and blank separately).

Share kind (`shareKind`):

| Kind | Condition |
|---|---|
| `IMPLICIT` | f's reach kind for this method is `IMPLICIT_CLASS_FALLBACK` |
| `DIRECT` | not the above, and R has exactly one feature (only f reaches it) |
| `ALLOCATED` | not the above, and R has two or more features. Out-of-method lines (9.5) are always `ALLOCATED` |

### 9.4 Weights (EQUAL_REACH, CALL_COUNT)

| Mode | Weight w_f |
|---|---|
| `EQUAL_REACH` | 1 for every feature (split equally among the reaching features) |
| `CALL_COUNT` | the `callCount` of f's reach of this method, plus 1 if the reach kind is `ENTRY_POINT` or `IMPLICIT_CLASS_FALLBACK` |

If the `CALL_COUNT` weights of a method sum to 0, every weight becomes 1 (equal split) and an `EQUAL_SPLIT_FALLBACK` info diagnostic is recorded.

### 9.5 Ratio for out-of-method lines

The out-of-method lines of a file (`outsideMethod`) are split, per line class, by how the file's method lines were distributed among targets.

- Basis S_k: the total of the lines of all the file's methods that went to target k (a feature, `UNREACHED`, or `PLATFORM` per rule) in 9.3, as a (code, comment, blank) triple.
- M: the total `inMethod` of all the file's methods (including those matched by rules).

For each line class L (`CODE`, `COMMENT`, `BLANK`, in that order) with a non-zero out-of-method count n_L:

1. Choose the basis class B: B = L if M_L > 0; otherwise B = `CODE` if M_code > 0; otherwise put all n_L into `UNREACHED` and go to the next L.
2. For each k whose basis value s_kB is non-zero, k receives `n_L × s_kB / M_B`.

So for a file without methods (a type with only fields, for example) or a file none of whose methods is reached, the out-of-method lines go to `UNREACHED`. Shares to features have `shareKind` `ALLOCATED`; shares to `PLATFORM` carry the rule ID as `matchedRuleId`.

### 9.6 Feature totals and breakdown

- The size of a feature is the sum of all its shares. The breakdown is the sums of `DIRECT`, `ALLOCATED` and `IMPLICIT`, and the three always add up to the size (otherwise an internal error).
- `reachedMethodCount`: the number of source methods the feature reaches (methods whose lines went to `PLATFORM` because of a rule are counted too).
- `PLATFORM` lines per rule (the platform section of `report.md`): every rule of the definition, including rules with 0 lines.

### 9.7 Exact values, display rounding and reconciliation

- Values are reduced fractions with a positive denominator. As strings they are `numerator/denominator`, or just the numerator for integers (e.g. `"3/2"`, `"2650"`).
- Display values are rounded HALF_UP to two decimal places (0.005 becomes 0.01).
- **Reconciliation**: diff = total − sum of targets (each feature's size + the 4 buckets), computed exactly for code, comment and blank. `OK` if all three are 0, otherwise `NG` (exit code 2).
- **Display rounding notes**: for each line class, the "displayed sum" is the sum of the rounded values of the targets (features and 4 buckets). If it differs from the total, a note `{lineClass, displayedSum, total, diff = total − displayedSum}` is made. Notes do not affect the reconciliation result.

Example (`samples/self-analysis`): the total code is 14678, the displayed sum is 14678.01 (diff -0.01), and the exact values match.

## 10. Output

### 10.1 Run directory and run ID

`analyze` and `report` create a new `<outputDir>/<runId>/` on every run.

- Run ID: `yyyyMMdd'T'HHmmss'Z'` (start time, UTC, seconds) + `-` + 8 lower-case hex digits (from `SecureRandom`). Example: `20261129T104629Z-c28cc609`.
- The output directory is created if missing (an input error if it cannot be). The run directory is created with `createDirectory`; if the name exists, another random ID is tried (up to 16 times; if all collide, an internal error).
- Only files with fixed names are created inside the run directory, always new (`CREATE_NEW`); existing files are never overwritten. If the run fails part-way, the run directory is not deleted.

```text
<outputDir>/<runId>/
├── report.md                     (when --format includes md)
├── intermediate/
│   ├── features.jsonl
│   ├── platform-rules.jsonl
│   ├── files.jsonl
│   ├── types.jsonl
│   ├── methods.jsonl
│   ├── callsites.jsonl
│   ├── unresolved.jsonl
│   ├── reach.jsonl
│   ├── diagnostics.jsonl
│   └── run.json                  (written last of the intermediate data)
└── result/
    ├── features.jsonl, buckets.jsonl, shares.jsonl  (jsonl)
    ├── result.json                                  (json)
    ├── features.csv, buckets.csv, shares.csv        (csv)
    └── reconciliation.json                          (always, whatever the formats; written last of the results)
```

Write order: run directory → files of `intermediate/` (in the order above, `run.json` last) → allocation-stage diagnostics appended to `diagnostics.jsonl` → `result/` jsonl → json → csv → `report.md` → `result/reconciliation.json` → `MESSAGE_FALLBACK` diagnostics appended to `diagnostics.jsonl` (if any). If `run.json` exists, the intermediate data was written completely; if `reconciliation.json` exists, the results were written completely.

### 10.2 run.json

One indented JSON document (two spaces, LF, UTF-8), with keys in this order.

| Item | Type | Content |
|---|---|---|
| `schemaVersion` | string | Format version of the intermediate data: `"1.0"` |
| `runId` | string | Run ID |
| `rulesetVersion` | string | Ruleset version of this run |
| `toolVersion` | string | Tool version (e.g. `"0.1.4"`) |
| `startedAt` | string | Start time (ISO-8601, UTC, seconds; e.g. `"2026-11-29T10:46:29Z"`) |
| `sourceRunId` | string or null | The source run ID for `report`; null for `analyze` |
| `settings` | object | Settings used (below) |
| `entrypointDefinitionDigest` | string | Digest of the entry point definition (`sha256:` + 64 lower-case hex digits; 11.2) |

`settings`:

| Item | Type | Content |
|---|---|---|
| `command` | string | `analyze` or `report` |
| `projectRoot`, `entrypoints`, `platform`, `config`, `outputDir` | string or null | Absolute paths (OS form). null if not given (`outputDir` is always present) |
| `format` | list of strings | Formats written (in written order) |
| `allocation` | string | `EQUAL_REACH` or `CALL_COUNT` |
| `rulesetVersion` | string | |
| `lang` | string | `ja` or `en` |
| `includeTests` | boolean | |
| `modules`, `excludeModules`, `exclude` | list of strings | Values given (the default excludes are not included) |
| `classpath` | list of strings | Absolute paths of the JARs after expansion |
| `sourceOfEachValue` | object | For each key (`allocation`, `classpath`, `config`, `entrypoints`, `exclude`, `excludeModules`, `format`, `includeTests`, `lang`, `modules`, `outputDir`, `platform`, `projectRoot`, `rulesetVersion`, in lexicographic order), its source: `argument`, `config`, `default` or `sourceRun` |

### 10.3 Intermediate data (intermediate/*.jsonl)

JSON Lines (one JSON object per line, UTF-8, LF, no whitespace). Every record starts with `runId` (string) and `rulesetVersion` (string). A line-count triple `{code, comment, blank}` holds non-negative integers.

**features.jsonl** (by `featureId`; features with no reach are included)

| Item | Type | Content |
|---|---|---|
| `featureId` | string | |
| `description` | string or null | |
| `entrypoints` | list of strings | Canonical selectors (`MethodSelector#text`), in definition order |

**platform-rules.jsonl** (in definition order, which matters)

| Item | Type | Content |
|---|---|---|
| `ruleId` | string | |
| `granularity` | string | `FILE`, `CLASS`, `METHOD` |
| `matchBy` | string | `GLOB`, `FQCN`, `PACKAGE`, `SUFFIX`, `ANNOTATION`, `SIGNATURE` |
| `pattern` | string | |

**files.jsonl** (by `relativePath`)

| Item | Type | Content |
|---|---|---|
| `relativePath` | string | Path relative to the project root (`/` separators) |
| `module` | string | Path of the module it belongs to (root `.`) |
| `parseStatus` | string | `PARSED`, `UNPARSED` |
| `parseFailureReason` | string or null | Reason (5.5); only for `UNPARSED` |
| `totals` | line counts | File total = `inMethod + outsideMethod + unattributed` |
| `inMethod` | line counts | Total of in-method lines (sum of the file's methods' `inMethod`) |
| `outsideMethod` | line counts | Out-of-method lines |
| `unattributed` | line counts | Unattributed lines |

**types.jsonl** (by `fqcn`; 6.3)

| Item | Type | Content |
|---|---|---|
| `fqcn` | string | `FQCN@path:line` for a distinguished type |
| `relativePath` | string | |
| `annotations` | list of strings | |
| `supertypes` | list of strings | |
| `isInterface` | boolean | |
| `isSpringComponent` | boolean | |

**methods.jsonl** (by `signature`; synthetic methods are not included)

| Item | Type | Content |
|---|---|---|
| `signature` | string | 6.1 |
| `relativePath` | string | |
| `startLine`, `endLine` | integers | Method range (1-based; `startLine ≤ endLine`) |
| `implicitRole` | string | `ENTRY_POINT`, `INJECT_CONSTRUCTOR`, `GETTER_SETTER`, `NORMAL` |
| `inMethod` | line counts | Lines attributed to this method (5.4) |
| `annotations` | list of strings | Method annotations (names resolved by 6.2) |

**callsites.jsonl** (by `relativePath`, `line`, `column`, `callee`, `caller`)

| Item | Type | Content |
|---|---|---|
| `callSiteId` | string | `<relativePath>:<line>:<column>` |
| `caller` | string | Caller signature (may be synthetic) |
| `callee` | string | Callee signature (may be synthetic) |
| `relativePath` | string | |
| `line`, `column` | integers | 1-based (7.1) |
| `dispatchTargetCount` | integer | Number of callees of the expression (≥ 1; 7.4) |

One expression gives (number of callers) × (number of callees) records.

**unresolved.jsonl** (by `relativePath`, `line`, `callSiteId` (as a string), `caller`)

| Item | Type | Content |
|---|---|---|
| `callSiteId` | string | |
| `caller` | string | |
| `expressionText` | string | Expression text (7.8; already processed) |
| `reason` | string | Reason of 7.8 |
| `relativePath` | string | |
| `line` | integer | |

**reach.jsonl** (by `featureId`, `signature`; 8.3)

| Item | Type | Content |
|---|---|---|
| `featureId` | string | |
| `signature` | string | A source method |
| `reachKind` | string | `ENTRY_POINT`, `DIRECT`, `IMPLICIT_CLASS_FALLBACK` |
| `callCount` | integer | |
| `shortestPath` | list of strings | Ends with `signature` |

**diagnostics.jsonl** (in recording order: settings, scanning, line classification (by file), structure, call graph, entry points not found, allocation, message fallback)

| Item | Type | Content |
|---|---|---|
| `severity` | string | `WARNING`, `INFO` |
| `kind` | string | Chapter 13 |
| `relativePath` | string or null | |
| `line` | integer or null | ≥ 1 |
| `message` | string | English description (values from inputs are already processed) |

### 10.4 Results (result/)

**features** (jsonl, json, csv; by `featureId`)

| Item | JSON type | Content |
|---|---|---|
| `runId`, `rulesetVersion` | string | |
| `allocationMode` | string | `EQUAL_REACH`, `CALL_COUNT` |
| `featureId` | string | |
| `code`, `comment`, `blank` | string (fraction) | Size of the feature (exact) |
| `codeDisplay`, `commentDisplay`, `blankDisplay` | number (2 decimals) | Display values |
| `directCode`, `allocatedCode`, `implicitCode` | string (fraction) | Breakdown of code |
| `reachedMethodCount` | integer | |
| `directComment`, `directBlank`, `allocatedComment`, `allocatedBlank`, `implicitComment`, `implicitBlank` | string (fraction) | Breakdown of comment and blank. **jsonl and json only** (not in csv) |

**buckets** (jsonl, json, csv; always 4 rows in the order `PLATFORM`, `UNREACHED`, `UNATTRIBUTED`, `UNPARSED`, even when 0)

| Item | JSON type | Content |
|---|---|---|
| `runId`, `rulesetVersion`, `allocationMode` | string | |
| `bucket` | string | |
| `code`, `comment`, `blank` | string (fraction) | |
| `codeDisplay`, `commentDisplay`, `blankDisplay` | number | |

**shares** (jsonl, json, csv; ordered by target (features first by `featureId`, then buckets in the order above), `relativePath`, `signature` (null first), `lineScope` (in the order of the table below), `matchedRuleId` (null first))

| Item | JSON type | Content |
|---|---|---|
| `runId` | string | |
| `target` | string | `FEATURE`, `BUCKET` |
| `featureId` | string or null | Only for features |
| `bucket` | string or null | Only for buckets |
| `signature` | string or null | Only when `lineScope` is `IN_METHOD` |
| `relativePath` | string | |
| `shareKind` | string or null | Only for features: `DIRECT`, `ALLOCATED`, `IMPLICIT` |
| `matchedRuleId` | string or null | Only for `PLATFORM` |
| `code`, `comment`, `blank` | string (fraction) | |
| `lineScope` | string | `IN_METHOD` (in-method), `OUTSIDE_METHOD` (out-of-method), `UNATTRIBUTED` (unattributed), `WHOLE_FILE` (whole file: unparsed files and file-granularity platform rules) |

**reconciliation.json** (indented)

| Item | Type | Content |
|---|---|---|
| `runId` | string | |
| `status` | string | `OK`, `NG` |
| `grandTotals` | `{code, comment, blank}` integers | Total |
| `sumOfTargets` | list | Features (by `featureId`), then the 4 buckets. Each element is `{target, featureId, bucket, code, comment, blank}` (line counts as fraction strings) |
| `diff` | `{code, comment, blank}` fraction strings | Total − sum of targets |
| `displayRoundingNotes` | list | `{lineClass (CODE, COMMENT, BLANK), displayedSum (number), total (integer), diff (number)}`; 9.7 |

**result.json** (when `--format` includes `json`; indented): `{runId, rulesetVersion, allocationMode, features: [...], buckets: [...], shares: [...], reconciliation: {same content as reconciliation.json}}`.

**JSON writing**: written record by record with a Jackson generator, keys in the order of the tables above. jsonl has no whitespace; json is indented with two spaces (in the `"key" : value` form). Both are UTF-8 with LF. Display values are written as plain decimals (no exponent).

**CSV writing**

- A header row and the columns of the tables above (features: the 14 columns without the 6 extra ones; shares: 12 columns).
- UTF-8 (no BOM), LF, RFC 4180 quoting (values with commas, quotes or line breaks are double-quoted).
- null is an empty cell. Fractions are `numerator/denominator`, display values plain decimals, integers as they are.
- To stop spreadsheets from running values as formulas, a value in a **string column** that starts with `=`, `+`, `-`, `@`, a tab or CR gets a leading `'`. Fraction and number columns are never changed. Whether any value was changed is stated in the method section of `report.md`.

### 10.5 Format versions (schemaVersion)

- Only `intermediate/run.json` carries a format version, `schemaVersion` (`"1.0"`). The jsonl lines and the `result/` files carry no version field.
- `report` refuses to read data whose `run.json` `schemaVersion` major number (before the first `.`) is not `1` (11.1).
- Unknown fields are ignored when reading intermediate data (adding a field is a compatible change).
- `schemaVersion` of the definition files and the config file must be `1.x` (chapter 3). The `suggest-entrypoints` template writes `"1.0"`.

### 10.6 report.md

Headings and descriptions come from `Messages` in the `--lang` language; numbers are the same in both languages. Values are processed by `DisplayText`, `|` becomes `\|` and line breaks become spaces, so that tables are not broken. UTF-8, LF.

Header: the title (`# 機能別のコード規模` / `# Code size by feature`) and lines for the run ID, the source run ID (report only), the ruleset version, the tool version, the start time (UTC), the allocation mode, and diagnostics (the number of `CALL_UNRESOLVED` diagnostics and of `PARSE_FAILED` diagnostics).

| Section | Content |
|---|---|
| 1. Reconciliation | Description; a table with one row per code/comment/blank: total (integer), sum of targets (display value), difference (fraction), result (OK/NG); the overall result. When NG, a table of each target's exact total. If there are display rounding notes, a note and each item |
| 2. Size by feature | Description and a table per feature: code, comment, blank, direct (code), allocated (code), implicit (code), reached methods (display values) |
| 3. Platform and common code | Description; a note when there are no rules; a table of code/comment/blank per rule (by `ruleId`, including rules with 0 lines) and a total row |
| 4. Unreached, unattributed and unparsed | Description and a table of the three buckets |
| 5. Items to review | Unresolved calls: a table of counts per reason (in the declaration order of the reasons; reasons with 0 omitted) and, per reason, a subsection (`#### REASON (N)`) listing the first 50 (by `relativePath` and line) as file, line, caller, expression; if there are more, "N more" and a pointer to `intermediate/unresolved.jsonl`. Then a table of all unparsed files (file, reason) |
| 6. Method | Measurement rules, the allocation mode description, the ruleset version, the source run ID (report only), the csv `'` statement (when csv was not written, it says no value needed a leading `'`), and a table of the settings used (`projectRoot`, `entrypoints`, `platform`, `config`, `outputDir`, `format`, `allocation`, `rulesetVersion`, `lang`, `includeTests`, `modules`, `excludeModules`, `exclude`, `classpath`, each with its value and source) |

How to read each section is explained in [`docs/report-guide.en.md`](report-guide.en.md).

### 10.7 Languages

- `--lang ja` (default) or `--lang en` changes the language of the headings and descriptions of `report.md`, the progress and summary lines on standard output, the entry-point-not-found warning, and the "run directory was kept" message.
- Values in the output files (column names, enum values, the diagnostic `message`) are the same in both languages. Diagnostic messages are in English.
- Input errors, argument errors, internal errors, the `--help` text and the comments at the top of the template are in Japanese only.

### 10.8 Determinism: fixed order, and what differs between runs

Every list in the outputs has a fixed order (see the tables above), so the same input gives the same output. Directories are walked in name order, files are in relative-path order, methods and reaches in signature order, features in `featureId` order.

Two runs with the same input and settings differ only in:

- the run ID (the run directory name, `runId` in every record, the run ID in `report.md`);
- the start time (`startedAt` in `run.json`, the start time in `report.md`);
- for `report` runs, `sourceRunId` (it depends on the source run).

It has been verified with a public OSS project and with the self-analysis that outputs match except for the run ID and times (NFR5 in `aidlc/spaces/default/intents/261129-enum-ctor-cleanup/construction/build-and-test/test-results.md`).

## 11. Re-rendering with report

### 11.1 Reading the intermediate data

`report --run-dir <dir>` reads only the fixed-name files in `<dir>/intermediate/`, treating them as untrusted input. Paths inside the intermediate data are kept as values only; the files they point to are never opened.

1. If `<dir>` is not a directory, an input error.
2. If `intermediate/run.json` is not a regular file, an input error (the run stopped while writing intermediate data, or the directory is not a run directory).
3. Read `run.json` (up to 10 MB, UTF-8, nesting up to 64, duplicate keys are errors). If the `schemaVersion` major number is not `1`, a version-mismatch error is raised before any other check (`FsaSchemaMismatchException`, exit code 1; the fix is to run analyze again with this tool version).
4. Check the other values (required items, the date-time form of `startedAt`, and the values in `settings`: `command`, `allocation`, `lang`, `format`, `sourceOfEachValue`).
5. Read each jsonl line by line (a line is at most 1 MB; whitespace-only lines are skipped; each line is decoded as strict UTF-8 and must be a JSON object; duplicate keys and trailing tokens are errors; unknown fields are ignored), checking:
   - required items and types, enum values, numbers ≥ 0 and within `int` range;
   - no duplicate `featureId`, `ruleId`, `relativePath` (files), `signature` (methods) or (feature, signature) (reach);
   - files: `totals` = the sum of the three; methods: `startLine ≥ 1` and `endLine ≥ startLine`; callsites: `line`, `column`, `dispatchTargetCount ≥ 1`; unresolved: `line ≥ 1`;
   - reach: the `featureId` exists in features, and `shortestPath` ends with `signature`;
   - methods: the `relativePath` exists in files; files: `inMethod` equals the sum of that file's methods' `inMethod` (otherwise an error on that files line);
   - platform-rules: the granularity/matchBy pair and the pattern syntax.
6. Problems are collected with file, line and item, up to 20 are shown, and the command ends with an input error (exit code 1). The fix is to run analyze again to rebuild the intermediate data.

### 11.2 Checking the entry point definition

If `--entrypoints` (or `entrypoints` in the config file) is given, that definition is read and its digest is compared with `entrypointDefinitionDigest` in `run.json`. If they differ, it is an input error ("the entry point definition differs from the one used for the analysis; run analyze again", exit code 1), and no run directory is created (reachability analysis has to be redone).

Digest (`EntrypointDigest`): sort the features by `featureId`; turn each into `{"description": description (empty string if none), "entrypoints": [canonical selectors, sorted and de-duplicated], "featureId": ID}` (keys in lexicographic order); write the JSON array without whitespace; SHA-256 of the UTF-8 bytes. The digest is the same whenever the content is the same, regardless of how it is written (YAML or JSON, indentation, order of features and entry points, comments).

### 11.3 How settings are decided

| Setting | Rule |
|---|---|
| `allocation`, `rulesetVersion`, `lang`, `format`, `platform`, `entrypoints`, `outputDir` | argument > config file > value of the source run (source `sourceRun`). The default `outputDir` is the parent of `--run-dir` (paths inside `run.json` are not used) |
| `projectRoot`, `includeTests`, `modules`, `excludeModules`, `exclude`, `classpath` | copied from the source run (source `sourceRun`) |
| `config` | the argument (otherwise `default`) |

### 11.4 Flow

1. Create a run directory with a new run ID (`sourceRunId` = the source run ID).
2. Copy the intermediate data: the records of features, files, types, methods, callsites, unresolved and reach are read, checked again and written with only `runId` changed to the new run ID (`rulesetVersion` stays as it was). `platform-rules.jsonl` gets the rules used by this run (read from `--platform`, otherwise the original rules) with this run's `rulesetVersion`. `diagnostics.jsonl` gets only the measurement and reachability diagnostics (everything except `EQUAL_SPLIT_FALLBACK` and `MESSAGE_FALLBACK`). `run.json` is written last (with the original digest).
3. Allocate from the intermediate values (chapter 9, with this run's mode and rules) and write the results (chapter 10).
4. Write the summary; exit code 2 if the reconciliation is NG.

## 12. suggest-entrypoints

### 12.1 Flow

1. Decide the settings (2.4, 2.5).
2. Resolve the output path from the working directory and check it before analysis: if the name already exists (a file, a directory or a dangling symbolic link), or the parent directory does not exist, it is an error (exit code 1).
3. Detect modules and list files (chapter 4), classify lines and analyse structure (chapters 5 and 6). The call graph, reachability and allocation are not run.
4. Pick candidates (12.2) and give them provisional feature IDs (12.3) and descriptions (12.4).
5. Write the template (12.5). With zero candidates, an empty template is written and the exit code is 0.

### 12.2 Trigger kinds

Only ordinary methods with a body are candidates (constructors, methods without a body and annotation elements are excluded). Annotations are compared by the names resolved in 6.2, and composed annotations in the source (`@interface` types carrying a standard annotation, transitively) count as that standard annotation. If a method fits several kinds, the first in this table wins.

| Kind | Condition | `triggerAnnotation` |
|---|---|---|
| `REQUEST_MAPPING` | The declaring type carries `@Controller` or `@RestController` (composed ones included), and the method carries `@RequestMapping`, `@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping` or `@PatchMapping` (`org.springframework.web.bind.annotation`; composed ones included) | the first matching annotation |
| `EVENT_LISTENER` | `org.springframework.context.event.EventListener`, `org.springframework.transaction.event.TransactionalEventListener` | same |
| `SCHEDULED` | `org.springframework.scheduling.annotation.Scheduled`, `Schedules` | same |
| `RUNNER` | A non-static `run` whose declaring type is not an interface and implements, transitively through source types, `org.springframework.boot.CommandLineRunner` with parameters `(java.lang.String[])`, or `org.springframework.boot.ApplicationRunner` with `(org.springframework.boot.ApplicationArguments)` | the interface FQCN |

Candidates are sorted by signature.

### 12.3 Provisional feature IDs

1. In both the simple name of the declaring type (after the last `.` and `$`) and the method name, insert `_` before an ASCII upper-case letter that follows a lower-case letter or digit, and before the last upper-case letter of an upper-case run that is followed by a lower-case letter.
2. In `SimpleName_methodName`, replace non-alphanumerics with `_`, collapse runs of `_`, trim leading and trailing `_`, and convert to upper case (`<init>` becomes `INIT`). If empty, `FEATURE`. If longer than 64 characters, cut and trim a trailing `_`.
3. In signature order, the second and later occurrences of the same ID get `_2`, `_3`, and so on. If a suffixed ID collides with another candidate's base ID or an ID already used, the number is advanced. The base is cut so that the suffixed ID fits in 64 characters.

Examples: `cherry.app.order.OrderController#place(...)` → `ORDER_CONTROLLER_PLACE`; `cherry.fsa.app.FsaRunner#run(...)` → `FSA_RUNNER_RUN`.

### 12.4 Descriptions

| Kind | Description |
|---|---|
| `REQUEST_MAPPING` | `<HTTP method> <path>` (e.g. `GET /orders/{id}`). The HTTP method comes from the name of `@GetMapping` and so on, or from the `RequestMethod` name in the `method` attribute of `@RequestMapping` (the first of a list; one of `GET`, `HEAD`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`, `TRACE`); otherwise `@RequestMapping`. The path joins the `value` or `path` attribute (a string literal, or the first string literal of an array) of the type-level mapping and of the method-level mapping, so that `/` is neither doubled nor missing, and starts with `/` (`/` if neither has one). If an attribute is a constant or expression that cannot be read, no path is written and the description is `@<annotation simple name>` |
| `EVENT_LISTENER`, `SCHEDULED` | `@<annotation simple name>` (e.g. `@EventListener`) |
| `RUNNER` | The interface's simple name (`CommandLineRunner`, `ApplicationRunner`) |

Descriptions are processed by `DisplayText`.

### 12.5 Template form

```yaml
# fsa 0.1.4 が出力したエントリポイント定義のひな形です。
# 機能 ID と説明は仮の値です。直してから使ってください。
schemaVersion: "1.0"
features:
- featureId: "ORDER_CONTROLLER_PLACE"
  description: "POST /orders"
  entrypoints:
  - method: "cherry.app.order.OrderController#place(cherry.app.order.OrderForm)"
```

- The first comment line ("template of an entry point definition written by fsa 0.1.4") includes the version only if the tool version matches `[A-Za-z0-9.-]{1,64}`. The second line says that feature IDs and descriptions are placeholders. With no candidates, a third line `# 候補がありませんでした。機能を手で書いてください。` ("no candidates; write the features by hand") is added and `features` is an empty list (analyze rejects that as "features is empty" until features are added). The comments are always in Japanese, whatever `--lang` says.
- The list indentation in the example above follows Jackson's default YAML style (the example shows the shape).
- The YAML is written from a Jackson tree: strings are always double-quoted, no `---` is written, and long values are not folded. No tags, anchors or aliases appear. No date or time is written (the same input gives the same bytes). LF, UTF-8.
- Features are in signature order; each has one entry point, the signature with its parameter list.

### 12.6 Writing and terminal output

**Writing** (`TemplateFileWriter`; an existing file is never overwritten)

1. If the output path exists (checked without following symbolic links) or the parent directory does not exist, it is an error.
2. Create a temporary file `.fsa-suggest-<16 hex digits>.tmp` in the same directory (up to 16 tries on name collision; OS default permissions), write the content and flush it to disk (fsync).
3. Give it the output name with a hard link. If the name already exists (including a dangling symbolic link), it is an error.
4. On a file system that cannot create hard links, write the output directly with `CREATE_NEW` and `NOFOLLOW_LINKS`; if writing fails, delete the partly written output.
5. Always delete the temporary file. If it cannot be deleted, `警告：一時ファイルを消せませんでした：<path>` ("warning: could not delete the temporary file") is written to standard error.
6. If writing fails, it is an input error ("could not write to the output", exit code 1).

**Standard output** (in the `--lang` language)

| When | Text (en) |
|---|---|
| After structure analysis | `Structure analysis finished ({n} files, {n} methods)` |
| With candidates | `Candidates: {n} request mappings, {n} event listeners, {n} scheduled methods, {n} CommandLineRunner/ApplicationRunner ({n} in total)` |
| Without candidates | `No candidates: no entry point candidates were found. An empty template is written.` |
| With unparsed files | `{n} files could not be parsed (their candidates are not picked up).` |
| Last | `Template written: {output} (…)` (path separators shown as `/`) |

`suggest-entrypoints` creates neither intermediate data nor a run directory.

## 13. Diagnostics

### 13.1 Severity

| Severity | Meaning |
|---|---|
| `WARNING` | A problem that may affect the results |
| `INFO` | Information only |

Diagnostics are written to `intermediate/diagnostics.jsonl` (`suggest-entrypoints` writes none). They never stop the analysis.

### 13.2 Kinds (DiagnosticKind)

| Kind | Severity | When |
|---|---|---|
| `PARSE_FAILED` | WARNING | A file could not be parsed (5.5). One per file, no line. The message is the reason |
| `ENCODING_INVALID` | WARNING | A source contained undecodable UTF-8 bytes, replaced with U+FFFD. With the line of the first one |
| `CALL_UNRESOLVED` | INFO for `NOT_IN_SOURCE`, WARNING otherwise | One per unresolved call (7.8). Message `<reason>[(<detail>)]: <expression>` |
| `ENTRYPOINT_NOT_FOUND` | WARNING | No method matches a feature's selector (`analyze` only). One per selector |
| `MESSAGE_FALLBACK` | INFO | An English text was missing and Japanese was used (once per key). Appended at the end of the run |
| `EQUAL_SPLIT_FALLBACK` | INFO | A method's `CALL_COUNT` weights summed to 0 and it was split equally (9.4) |
| `SYMLINK_SKIPPED` | INFO | A broken symbolic link, a symbolic link pointing outside the project root, or a cycle was not followed |
| `DUPLICATE_SIGNATURE` | WARNING | A type FQCN or method signature was duplicated, and the later one was distinguished (6.4) |
| `MODULE_NOT_FOUND` | WARNING | A module written in a build definition is missing, outside the root, or has no `pom.xml` (4.1) |
| `MODULE_DETECTION_INCOMPLETE` | WARNING | Gradle settings contained something that could not be read; detection continued with what was found (4.1) |
| `SINGLE_MODULE` | INFO | The root was treated as a single module (4.1) |
| `EXCLUDED_BY_DEFAULT` | INFO | A directory containing `.java` files was excluded by the default excludes (except `build`/`target` directly under a module; 4.2) |
| `CLASSPATH_EMPTY_DIRECTORY` | WARNING | A classpath directory contained no JAR, or could not be listed (3.5) |
| `CLASSPATH_ENTRY_SKIPPED` | WARNING | A symbolic link in a classpath directory points outside it, a JAR exceeds a limit or cannot be read, or a class file cannot be read (3.5, 7.2) |
| `CONTRIBUTION_IGNORED` | INFO | A call site returned by a plugged-in `CallEdgeContributor` was discarded. Never occurs in the 0.1.4 production configuration |

The `diagnostics.jsonl` of a `report` run contains the source run's measurement and reachability diagnostics (everything except `EQUAL_SPLIT_FALLBACK` and `MESSAGE_FALLBACK`) and the allocation diagnostics of this run.

## 14. Non-functional guarantees

### 14.1 No network access

The tool has no feature that connects to the network while it runs. The following ArchUnit rules (`src/test/java/cherry/fsa/ArchitectureRulesTest.java`) are checked by `./gradlew check`.

| Rule | Content |
|---|---|
| `noNetworkApis` | No class in `cherry.fsa` depends on `java.net.Socket`, `ServerSocket`, `DatagramSocket`, `MulticastSocket`, `URL`, `URLConnection`, `HttpURLConnection`, `JarURLConnection`, `InetAddress`, `InetSocketAddress`, `SocketAddress`, the socket channels of `java.nio.channels`, or the packages `java.net.http`, `java.rmi`, `javax.naming`, `javax.net` |
| `analysedCodeIsNeverLoadedOrRun` | No dependency on `java.net.URLClassLoader`, JavaParser's `ClassLoaderTypeSolver`, `com.google.common.net` or `com.google.common.io.Resources` (analysed code is never loaded or run) |
| `callGraphDoesNotLoadClassesByName` | The call graph does not call `Class.forName` or `ClassLoader.loadClass` |
| `noProcessesOrScripts` | No `ProcessBuilder`, `Runtime.exec` or `javax.script` (Maven and Gradle are never run; settings files are never executed as scripts) |
| `onlyTypeResolutionAttachesASymbolResolver`, `onlyCallGraphUsesTheSymbolSolver` | Only the call graph uses the type-resolution component |
| `measurementDoesNotUseThePlatformDefaultCharset`, `untrustedInputFilesAreReadOnlyThroughInputText`, `noPolymorphicTypeHandling` | No reliance on the platform default charset; untrusted inputs are read only through the size-limited entry point; no polymorphic typing |

In configuration too, Spring Boot starts no web server (`web-application-type: none`), and logs go only to standard error. Analysis of a public OSS project has also been run to exit code 0 inside a sandbox that forbids network access (build-and-test records).

### 14.2 Local-only operation

- Nothing is written into the analysed project. The tool writes only to the output directory (`analyze`, `report`) and to the template output (`suggest-entrypoints`).
- Classes of the analysed project are never loaded or executed. Dependency JARs are only read as bytes.

### 14.3 Resource limits

| Target | Limit |
|---|---|
| Definition files, config file, `pom.xml`, `settings.gradle(.kts)` | 10 MB. YAML/JSON nesting 64, value length 10 MB. `pom.xml` element nesting 64 |
| Source files | No size limit. Bracket nesting 1,000. Parser thread stack 64 MB |
| Dependency JARs | 1,000 JARs, 4 GB in total. Per JAR: 100,000 entries, 64 MB per expanded entry, 1 GB expanded in total |
| Intermediate data | 1 MB per jsonl line (no limit for the whole file); `run.json` 10 MB; nesting 64 |
| Display | 20 input errors; values cut at 200 code points; 50 unresolved calls listed per reason |
| Run directory, temporary file | 16 retries on name collision |

### 14.4 Performance (recorded measurements)

- With 0.1.3, `analyze` of a public OSS project (macrozheng/mall and apolloconfig/apollo combined into one project root: 1,044 files, 18,303 methods, 142,971 lines (103,064 code), 456 features, 36 dependency JARs) took 10.27–10.64 s with a maximum heap of 913–1,013 MB (Apple M2, 16 GB, Temurin 25, `-Xmx4g`; only the first run reached 1,581 MB, judged to be noise after re-measuring). Record: `aidlc/spaces/default/intents/261129-enum-ctor-cleanup/construction/build-and-test/`.
- The README states that a project of about 100,000 lines can be analysed with the JVM's default maximum heap (about 4 GB on a 16 GB PC).
- The self-analysis sample (`samples/self-analysis/`) has 150 files and 921 methods.

## 15. Known limitations

This is the README's "Known limitations" section, plus points that follow from the code.

- **Call resolution**
  - Calls whose receiver type is `Object` (including unbounded type variables) are not expanded to source overrides (`toString`, `equals`, `hashCode` and so on). Overrides called only through `Object` stay unreached (they appear neither as unresolved calls nor as diagnostics).
  - JDK types are resolved with the API of the running JDK 25. Even if the analysed project targets an older Java version, methods are treated as they exist in JDK 25.
  - The fallback resolver does not handle widening primitive conversions (`int` → `long` and so on) and reports `AMBIGUOUS`. `Type::new` never chooses a varargs constructor.
  - There is no edge from an enum constant body type (`E$C`) to the enum's static initialiser (`E#<clinit>()`).
  - The number of external calls is not written to any output file (only the `--verbose` log).
  - The reason `NOT_SUPPORTED_YET` is defined but never produced in 0.1.4.
- **Local enums**: enums declared inside a method are not accepted by JavaParser 3.28.2. Such a file cannot be parsed, and all its lines go to `UNPARSED`. Local classes and records can be parsed.
- **Module detection**: Maven and Gradle are never run; only files are read. For Gradle, only string values in `include(...)`/`include '...'` are taken. Re-assigned `projectDir`, includes built from variables or loops, and `includeFlat` are not picked up; the tool warns and continues with what it found. Use `--module` if needed.
- **Entry point candidates**: only the four kinds of 12.2. Request mappings on interface methods, Runners returned as lambdas from `@Bean` methods, and methods in unparsed files are not picked up. Write other entry points (message listeners and so on) by hand.
- **Template writing**: on file systems that cannot create hard links, the output is written directly (existing files are still never overwritten). Only if the process is killed during that write can a partly written file remain.
- **Language**: `--lang en` switches the report and terminal output to English, but the `--help` text and the texts of input errors, argument errors and internal errors are in Japanese only.
- **Difference from cloc**: a lone CR (`\r`) is counted as a line end, as in the Java Language Specification. cloc does not, so line counts differ for files that use CR only or mix in CRs.
- **Displayed values**: values inside error messages (such as paths) are cut at 200 characters; a reason containing a long path may lose its end.
- **Empty YAML values**: `key:` is read as an empty string, not as "no value" (this can cause a shape error).
- **Class-granularity platform rules**: they apply only to method lines. Out-of-method lines (enum constants, fields and so on) are split by ratio, so part of them may remain in `UNREACHED` or in features. Use a file-granularity rule to put a whole file into the platform bucket.
- **suggest-entrypoints output path**: it can be set only with `--output`, not in the config file.

## 16. Version note

This document describes fsa **0.1.4** (`version = "0.1.4"` in `build.gradle.kts`; `--version` prints `fsa 0.1.4`). Main component versions: JavaParser 3.28.2 (language level Java 25), picocli 4.7.7, Spring Boot 4.2.0.

As the README says, until 1.0.0 the command options, definition files and output formats may change incompatibly. The format version of the intermediate data (`schemaVersion`) is `1.0`; its major number is raised on incompatible changes.
