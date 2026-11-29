# 15. Diagnostics

[Contents](00-README.md)

Among the problems found during analysis, those that allow processing to continue are recorded as "diagnostics" (`Diagnostic`). This chapter defines how they are distinguished from errors that stop the run, the items of a diagnostic, all severities (`Severity`) and kinds (`DiagnosticKind`), the condition under which each occurs, and where in the outputs they appear.

## 15.1 Errors that stop the run and recoverable problems

Problems at component boundaries are divided into two kinds.

| Class | Examples | How it is reported | Effect on the run |
|---|---|---|---|
| Errors that stop the run | Errors in arguments, settings, definition files, build definitions or intermediate data, errors in the output directory, unexpected internal errors | Propagated to `Cli` as an exception with a type. `Cli` decides the display and the exit code | The run stops |
| Recoverable problems | A file cannot be parsed, an invalid character encoding, a call cannot be resolved, no method matches an entry point | Not an exception; each component puts a diagnostic with a reason into its result and returns it. `Cli` collects them | Processing continues. The exit code does not change |

The exceptions for errors that stop the run are as follows. The exit codes and the display form are defined in [Command Line](05-cli.md).

| Exception | Holds | Exit code |
|---|---|---|
| `FsaInputException` | A list of errors (each with `file`, `line`, `item`, `reason`, `fix`; `file`, `line` and `item` only when known). Up to 20 are displayed; for the rest, only the count is shown | 1 |
| `FsaSchemaMismatchException` (a subclass of `FsaInputException`) | A mismatch in the format version of the intermediate data ([report](13-report-command.md)) | 1 |
| `FsaInternalException` | An unexpected internal error (`cause`), including tool defects (broken invariants) | 3 |

- If a definition file or config file has several errors, fsa does not stop at the first one but collects them and reports up to 20 together.
- The display of an input error shows "what (reason), where (file, line, item), and how to fix it (fix)". Values put into the display go through the processing of 15.7.
- An `NG` reconciliation is not an exception. After all outputs are written, `Cli` decides exit code 2 ([Allocation](11-allocation.md)).
- fsa never ends with exit code 0 on an error.

## 15.2 Items of a diagnostic

| Item | Type | Content |
|---|---|---|
| `severity` | `Severity` | 15.3 |
| `kind` | `DiagnosticKind` | 15.4 |
| `relativePath` | string or null | Path relative to the project root (`/` separators). Only when known |
| `line` | integer or null | ≥ 1. Only when known |
| `message` | string | An internal English description. Values from inputs are already processed by 15.7 |

`message` is in English whatever the language. When a user-facing display text is needed, `Messages` builds it from `kind`.

## 15.3 Severity

| Severity | Meaning |
|---|---|
| `WARNING` | A problem that may affect the results |
| `INFO` | Information only |

With either severity, analysis does not stop and the exit code does not change.

## 15.4 Kinds (DiagnosticKind)

There are the 15 kinds in this table, and their declaration order is the order of this table. "Stage" is the stage that creates the diagnostic: ① is scanning, measurement and structure analysis (including checking the settings), ② is the call graph and reachability analysis, and ③ is allocation and output.

| Kind | Severity | Stage | When | `relativePath`, `line` | Form of `message` |
|---|---|---|---|---|---|
| `PARSE_FAILED` | WARNING | ① | A file could not be parsed ([scanning and measurement](07-scan-and-measure.md)). One per file | that file, null | The reason text |
| `ENCODING_INVALID` | WARNING | ① | A source contained bytes that cannot be read as UTF-8; they were replaced with U+FFFD and processing continued. One per file | that file, the line of the first unreadable position | `invalid UTF-8 byte sequence replaced with U+FFFD` |
| `CALL_UNRESOLVED` | INFO if the reason is `NOT_IN_SOURCE`, WARNING otherwise | ② | A call could not be resolved ([Call Graph](09-call-graph.md)). One per unresolved call (pair of call site and caller) | the file and line of the call | 15.5 |
| `ENTRYPOINT_NOT_FOUND` | WARNING | ② | No method matches a selector of the entry point definition (`analyze` only). One per selector | null, null | `no method matches entrypoint <selector> of <featureId>` |
| `MESSAGE_FALLBACK` | INFO | ③ | An English text was missing and the Japanese text was used ([Outputs](12-outputs.md)). One per key. Appended at the end of the run | null, null | `no English text for <key>; Japanese was used` |
| `EQUAL_SPLIT_FALLBACK` | INFO | ③ | A method whose `CALL_COUNT` weights sum to 0 was split equally among the reaching features ([Allocation](11-allocation.md)). One per method | the method's file, null | `call-count weights of <signature> sum to zero; split equally among <number of features> features` |
| `SYMLINK_SKIPPED` | INFO | ① | During scanning, a broken symbolic link, a symbolic link pointing outside the project root, or a cyclic symbolic link was not followed | the relative path of the symbolic link, null | `broken symbolic link: <simple name of the exception class>`, `symbolic link points outside the project root`, `symbolic link cycle` |
| `DUPLICATE_SIGNATURE` | WARNING | ① | A type FQCN or a method signature was duplicated, and the later one was distinguished ([Structure and Method Signatures](08-signatures.md)) | the file and line of the later declaration | `duplicate type <FQCN>; distinguished as <distinguished name>`, `duplicate method signature <signature>; distinguished with <distinguished type name>` |
| `MODULE_NOT_FOUND` | WARNING | ① | A module written in a build definition was skipped because it is not a valid path, points outside the project root, has no directory, or has no `pom.xml` (Maven) | the build definition file, and for `pom.xml` the line of `<module>` (null for Gradle) | `module '<value>' was skipped: <reason>` (the reason is `not a valid path`, `outside the project root or missing`, `no pom.xml in the module directory`) |
| `MODULE_DETECTION_INCOMPLETE` | WARNING | ① | Gradle settings contained constructs that cannot be picked up (non-string arguments, `includeBuild`, re-assigned `projectDir`, unreadable bytes and so on), and detection continued with the modules found | the settings file, the first line that could not be picked up | `some includes could not be read (...); continued with the literal includes only` |
| `SINGLE_MODULE` | INFO | ① | The directory directly under the project root was treated as a single module (no build definition, or no submodules) | null, null | `no build definition (pom.xml, settings.gradle(.kts)) was found; ...`, `the build definition declares no submodules; ...` |
| `EXCLUDED_BY_DEFAULT` | INFO | ① | A directory containing `.java` files was excluded by the default excludes (`**/build/**`, `**/target/**`). `build` and `target` directly under a module (build outputs) are not reported | that directory, null | `a directory with .java files was excluded by the default patterns <default excludes>` |
| `CLASSPATH_EMPTY_DIRECTORY` | WARNING | ① | A directory given as a dependency JAR location has no JAR directly under it, or cannot be listed ([Input Formats](06-inputs.md)) | null, null | `no .jar file directly under the classpath directory <path>`, `cannot list the classpath directory <path>: <simple name of the exception class>` |
| `CLASSPATH_ENTRY_SKIPPED` | WARNING | ①② | A symbolic link directly under a dependency JAR directory points outside it and was not read (①). A JAR that exceeds a limit or cannot be read was not used (②). An unreadable class file in a JAR was treated as "not found" (②; once per JAR and class) | null, null | `symbolic link <path> points outside the classpath directory and was not read`, `classpath entry <JAR> was not used: <reason>`, `classpath entry <JAR> cannot be read and was not used: <exception class name>`, `class <name> in <JAR> cannot be read and was treated as not found: <exception class name>` |
| `CONTRIBUTION_IGNORED` | INFO | ② | A call site returned by the plug-in point that adds calls (`CallEdgeContributor`) was discarded because its callee is not a source method, it duplicates an existing call site, and so on ([Call Graph](09-call-graph.md)) | the file and line of the call | `contributed call <call site ID> <caller> -> <callee> was ignored: <reason>` |

- `CONTRIBUTION_IGNORED` never occurs in the production configuration, in which nothing is registered at the plug-in point (the plug-in point exists for tests and future extension).
- A new kind is added at the end of the table without changing the meaning or severity of the existing kinds (a compatible addition).

## 15.5 CALL_UNRESOLVED message

The `message` of `CALL_UNRESOLVED` has the form `<reason>[(<detail>)]: <expression>`. The reasons and the severity per reason are defined by the unresolved reasons of [Call Graph](09-call-graph.md).

| Case | Form | Example |
|---|---|---|
| Normal | `<reason>: <expression>` | `RECEIVER_UNKNOWN: repo.find(id)` |
| `RESOLVER_ERROR` with a known cause exception | `RESOLVER_ERROR(<simple name of the exception class>): <expression>` (the full name for anonymous classes and others whose simple name is empty) | `RESOLVER_ERROR(IllegalStateException): broken.call()` |
| Resolved to a constructor of a source type, but cannot be tied to a source signature | `NOT_IN_SOURCE(unmapped source constructor <type FQCN>): <expression>` | `NOT_IN_SOURCE(unmapped source constructor cherry.app.Point): new Point(1, 2)` |

- The detail is put only in the `message` text; neither the diagnostic items nor the items of the unresolved call records (`unresolved.jsonl`) are increased. The exit code does not change either.
- `<expression>` is the expression text built from the tokens of the syntax tree, with whitespace and comments collapsed into one space, processed by 15.7 ([Call Graph](09-call-graph.md)).
- The reason `NOT_SUPPORTED_YET` is an intermediate value of the fallback resolution and is never produced as a final reason (it is read as `NOT_IN_SOURCE` if the receiver is known, or `RECEIVER_UNKNOWN` if not).
- Acceptance criterion: when fsa's own sources are analysed (self-analysis), there are 0 `RESOLVER_ERROR`s caused by a syntax tree without the type-resolution component attached (`Symbol resolution not configured`), and this string does not appear in the `--verbose` log ([Development Practices and Testing](19-development.md)).

## 15.6 Where they appear in the outputs

| Where | Content |
|---|---|
| `intermediate/diagnostics.jsonl` ([Outputs](12-outputs.md)) | All diagnostics, one per line. The items are those of 15.2 plus `runId` and `rulesetVersion`, common to every record. Recording order: settings → scanning → line classification (by file) → structure → call graph → entry points not found → allocation → message fallback. The ① and ② diagnostics are written with the intermediate data; the ③ diagnostics (`EQUAL_SPLIT_FALLBACK`) are appended after allocation, and `MESSAGE_FALLBACK` at the end of the run |
| `diagnostics.jsonl` of a `report` run ([report](13-report-command.md)) | The ① and ② diagnostics of the source run (everything except `EQUAL_SPLIT_FALLBACK` and `MESSAGE_FALLBACK`) are copied, and this run's allocation-stage diagnostics and `MESSAGE_FALLBACK` are added |
| Summary lines on standard output ([Command Line](05-cli.md)) | The number of unresolved calls (the number of records in `unresolved.jsonl`) and the number of files that could not be parsed. If there is a `SINGLE_MODULE`, a line saying that the root was treated as a single module |
| Standard error (`analyze`) | For `ENTRYPOINT_NOT_FOUND`, in addition to the diagnostic, a warning line in the `--lang` language is written (`Warning: no method matches entry point {selector} of feature {featureId} (…).`). Analysis continues |
| `report.md` ([Outputs](12-outputs.md)) | In the header lines, the number of `CALL_UNRESOLVED` diagnostics and the number of `PARSE_FAILED` diagnostics. In the "Items to review" section, the counts per reason of unresolved calls and their list (the first 50 per reason), and the list of files that could not be parsed |
| Detailed log (`--verbose` of `analyze`) | Each diagnostic is written to standard error at DEBUG level |

`suggest-entrypoints` records no diagnostics (it creates no intermediate data). It only writes the number of files that could not be parsed to standard output ([suggest-entrypoints](14-suggest-entrypoints.md) 14.9).

## 15.7 Value processing (DisplayText)

When a value from untrusted input (definition files, config files, build definitions, sources, dependency JARs) is put into a diagnostic `message`, the display of an input error (reason, fix, item), a template description, or the expression text of an unresolved call, it always goes through `DisplayText.quote` at the point where it is inserted.

1. If it exceeds 200 characters counted in code points, it is cut at 200 characters and `…` is appended.
2. The following characters are turned into the form `\uXXXX` (4 upper-case hexadecimal digits): control characters (U+0000–U+001F, U+007F–U+009F; including line breaks and tabs), line and paragraph separators (U+2028, U+2029), and bidirectional control characters (U+061C, U+200E, U+200F, U+202A–U+202E, U+2066–U+2069).
3. null becomes the empty string.

This makes visible any value that would break the terminal display, or that would reverse the display direction and cause misreading. That values longer than 200 characters (long paths and so on) lose their end is accepted as a limitation.
