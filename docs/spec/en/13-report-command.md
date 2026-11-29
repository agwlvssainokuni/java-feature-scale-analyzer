# 13. Regenerating Outputs with report

[Contents](00-README.md)

This chapter defines the rules by which the `report` command redoes allocation and output from saved intermediate data. The list of options is defined in [Command Line](05-cli.md), the form of the intermediate data in [Outputs](12-outputs.md), and the allocation calculation in [Allocation and Reconciliation](11-allocation.md).

## 13.1 Purpose, and what can be changed

`report --run-dir <dir>` reads back the intermediate data saved by `analyze` (the results of measurement ① and reachability analysis ②) and redoes only allocation (③) and output. It does not read the sources again.

- It never uses the scanning, line classification, structure, call graph or reachability components; it works only with the components for reading intermediate data, allocation and output. The allocation input (`AllocationInput`) is built from the intermediate data alone (13.2).
- What can be changed: the allocation mode (`--allocation`), the platform definition (`--platform`), the ruleset version (`--ruleset-version`), the output formats (`--format`), the language (`--lang`), and the output directory (`--output-dir`).
- What cannot be changed: the entry point definition, the analysis targets and excludes (`projectRoot`, `modules`, `excludeModules`, `exclude`, `includeTests`), and the dependency JARs (`classpath`). Changing these requires redoing reachability analysis (②), so run `analyze` again.

## 13.2 Reading and checking the intermediate data

`report` reads the intermediate data as untrusted input. It opens only the fixed-name files under `<dir>/intermediate/`; paths inside the intermediate data are kept only as values and are never used to open files (paths inside `run.json` are not used as write destinations either).

1. If `<dir>` is not a directory, an input error (exit code 1).
2. If `intermediate/run.json` is not a regular file, an input error: the run stopped while writing the intermediate data, or the directory is not a run directory (12.2 in [Outputs](12-outputs.md)).
3. Read `run.json` (one JSON document; up to 10 MB, UTF-8, nesting up to 64 levels, duplicate keys are errors). If the major number of `schemaVersion` (before the first `.`) is not `1`, a version-mismatch error (`FsaSchemaMismatchException`) is raised before any other value is checked. The fix is "run `analyze` again with this version of the tool to rebuild the intermediate data".
4. Check the other values of `run.json`: the required items (`schemaVersion`, `runId`, `rulesetVersion`, `toolVersion`, `startedAt`, `entrypointDefinitionDigest`, `settings`), the date-time form of `startedAt`, and the values in `settings` (the values of `command`, `allocation`, `lang`, `format`, `sourceOfEachValue`).
5. Read each jsonl line by line, checking the following.
   - Reading lines: lines are taken out with a bounded line reader (`BoundedLineReader`). As soon as a line exceeds 1 MB (1,048,576 bytes), reading stops without waiting for the line break, and it is an input error (the unbounded `BufferedReader.readLine` is not used). A CR at the end of a line is removed. There is no limit on the size of a whole file (the intermediate data of a large repository exceeds 10 MB).
   - Each line is first decoded strictly as UTF-8 into a string (UTF-16, UTF-32 and invalid byte sequences are input errors), and then read with a new JSON parser per line (document length 1 MB, string length 1 MB, nesting up to 64 levels). It must be a JSON object. Duplicate keys and tokens left after the root value is closed are input errors. Whitespace-only lines are skipped, and unknown items are ignored.
   - Read only into the fixed item shapes: required items and types, enum values, numbers ≥ 0 and within `int` range.
   - No duplicates: `featureId` (features), `ruleId` (platform-rules), `relativePath` (files), `signature` (methods), (`featureId`, `signature`) (reach).
   - Relations between values: in files, `totals` equals `inMethod + outsideMethod + unattributed`. In methods, `startLine ≥ 1` and `endLine ≥ startLine`. In callsites, `line`, `column` and `dispatchTargetCount` are ≥ 1. In unresolved, `line ≥ 1`.
   - References: the `featureId` of reach exists in features. The `shortestPath` of reach ends with `signature`. The `relativePath` of methods exists in files.
   - The granularity/matchBy pair and the pattern form of platform-rules (the same checks as in [Input Formats](06-inputs.md)).
   - The `inMethod` of files equals the sum of the `inMethod` of that file's methods (otherwise an error on that files line). This check is skipped when there are other errors (so that errors do not cascade).
6. All errors are checked before allocation starts, collected with file, line and item, up to 20 are shown, and it is an input error (exit code 1). The fix is "run `analyze` again to rebuild the intermediate data, and give that run directory to `--run-dir`".

Building the allocation input:

| Allocation input | Source |
|---|---|
| List of features | `features.jsonl` |
| Files | `files.jsonl` |
| Methods | `methods.jsonl` (the declaring type is taken from the signature) |
| Reaches | `reach.jsonl` |
| Type annotations | `types.jsonl` |
| Platform rules | If `--platform` (or `platform` in the config file) is given, the result of reading that file; otherwise `platform-rules.jsonl` |

Only the allocation input (features, files, methods, reaches, type annotations, rules) is built in memory. For `callsites.jsonl` and `unresolved.jsonl`, only the counts and the first 50 per reason shown in the items-to-review section of `report.md` are kept, and the records are streamed and copied to the new run directory (13.5).

`FsaSchemaMismatchException` is a kind of input error (`FsaInputException`), and its exit code is 1 ([Command Line](05-cli.md)).

## 13.3 Checking the entry point definition

If `--entrypoints` (or `entrypoints` in the config file) is given, that definition is read, and its digest is compared with `entrypointDefinitionDigest` in `run.json`.

- If they differ, it is an input error "the entry point definition differs from the one used for the analysis; run `analyze` again" (exit code 1), and no run directory is created (no output is created). Changing the entry point definition requires redoing reachability analysis.
- If it is not given, nothing is checked (the list of features in the intermediate data is used as it is).
- Reading and checking the intermediate data (13.2) comes first, and then the given definitions are read. Errors in reading the entry point definition and the platform definition are shown together as one input error.

How the digest is computed (`EntrypointDigest`; the same when `analyze` writes it to `run.json`):

1. Sort the features in lexicographic order of `featureId`.
2. Turn each feature into an object `{"description": description (empty string if none), "entrypoints": [canonical selectors sorted lexicographically with duplicates removed], "featureId": ID}` (keys in lexicographic order).
3. Compute the SHA-256 of the UTF-8 bytes of that JSON array written without whitespace, as `sha256:` + 64 lower-case hexadecimal digits.

The digest is the same whenever the content is the same, regardless of how it is written (YAML or JSON, indentation, order of features and entry points, comments).

## 13.4 How settings are decided

| Setting | Rule |
|---|---|
| `allocation`, `rulesetVersion`, `lang`, `format`, `platform`, `entrypoints`, `outputDir` | argument > config file > value of the source run (source `sourceRun`) |
| `projectRoot`, `includeTests`, `modules`, `excludeModules`, `exclude`, `classpath` | copied as they are from the source run (source `sourceRun`). They cannot be changed in `report` |
| `config` | the argument (otherwise source `default`) |

- The default `outputDir` is the parent directory of `--run-dir` (usually the same as the output directory of the source run). Paths inside `run.json` are not used.
- If `platform` is not given, the source run's value is recorded in `settings.platform`, and the rules are taken from `platform-rules.jsonl` (the original file is not read). If `entrypoints` is not given, the source run's value is likewise only recorded, and that file is not read.
- The decided values and their sources are written to `settings` in the new run's `run.json` and to the method section of `report.md` (12.4 and 12.8 in [Outputs](12-outputs.md)).

## 13.5 Flow of regeneration

1. Decide the values from the arguments and the config file (filling in values from the source run happens after the intermediate data is read).
2. Read and check the intermediate data (13.2).
3. Read the given definitions, and check the digest of the entry point definition (13.3).
4. Decide the settings (13.4).
5. Create a new run directory with a new run ID (12.1 in [Outputs](12-outputs.md)). `sourceRunId` is the source run ID.
6. Copy the whole intermediate data, so that the new run directory can be read on its own and `report` can be applied to it again.
   - Each jsonl of `features`, `files`, `types`, `methods`, `callsites`, `unresolved` and `reach` is written while re-reading and checking the original records, with only `runId` changed to the new run ID (`rulesetVersion` stays as it was).
   - `platform-rules.jsonl` gets the rules used in this run (read from `--platform`, otherwise the original rules), with the new `runId` and this run's `rulesetVersion`.
   - `diagnostics.jsonl` gets only the diagnostics of the measurement and reachability stages (excluding `EQUAL_SPLIT_FALLBACK` and `MESSAGE_FALLBACK`). `runId` becomes the new run ID. This run's allocation-stage diagnostics are appended later.
   - Finally, `run.json` is written anew: the new `runId`, this run's `rulesetVersion`, `toolVersion`, `startedAt` and `settings`, `sourceRunId` (the source run ID), and the original `entrypointDefinitionDigest`.
7. Allocate from the values of the intermediate data (with this run's mode and rules; [Allocation and Reconciliation](11-allocation.md)). Append the allocation-stage diagnostics to `diagnostics.jsonl` and write the results (in the order of 12.2 in [Outputs](12-outputs.md)). The header and the method section of `report.md` show the source run ID.
8. Write the summary to standard output. The number of call sites in the summary is the number of records in `callsites.jsonl`, and the number of unresolved calls is the number of lines in `unresolved.jsonl`. Even in intermediate data in which the same call site appears both as an edge and as unresolved (`NO_IMPLEMENTATION`), nothing is counted twice.
9. End with exit code 2 if the reconciliation is `NG`, or 0 if it is `OK`.

If it fails after step 5, the run directory is kept and its path is written to standard error (12.1 in [Outputs](12-outputs.md)).

## 13.6 Matching results

- Two `report` runs on the same intermediate data with the same settings give the same results, except for the run ID and the start time (12.10 in [Outputs](12-outputs.md)).
- The results of `analyze` and of a `report` with the same allocation mode and the same platform definition have the same values per feature and per bucket (exact and rounded) and the same reconciliation.
- Even when the allocation mode or the platform definition is changed, the reconciliation (sum of features + 4 buckets = grand total) holds. The grand total is the sum of the `totals` of `files.jsonl` in the intermediate data and does not change in `report`.
