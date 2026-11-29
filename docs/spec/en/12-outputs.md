# 12. Outputs

[Contents](00-README.md)

This chapter defines the location, form, items and order of the outputs that `analyze` and `report` write (the run directory, the intermediate data, the results and the Markdown report). The meaning of the values is defined in [Allocation and Reconciliation](11-allocation.md), and the progress and summary lines on standard output and the exit codes in [Command Line](05-cli.md).

## 12.1 Run directory and run ID

On every run, `analyze` and `report` create a new run directory `<outputDir>/<runId>/` under the output directory and write only inside it.

- **Run ID** (`runId`): the start time (UTC, in seconds, in the form `yyyyMMdd'T'HHmmss'Z'`) + `-` + 8 lower-case hexadecimal random digits (`SecureRandom`). Example: `20261128T100000Z-1a2b3c4d`.
- **Output directory** (`--output-dir`): used after normalisation (an absolute path with `..` resolved). It is created if missing. If it cannot be created, it is an input error (exit code 1, telling the user to specify a writable directory). If the output directory is a symbolic link, fsa writes to its target.
- **Run directory**: created with `createDirectory`. If the name already exists, another random value is tried. Up to 16 tries; if all 16 collide, it is an internal error (exit code 3). fsa never writes into an existing directory (no overwriting).
- The name of the run directory is made by the tool and contains no user input. fsa writes nothing outside the run directory.
- Inside the run directory, fsa creates only files with fixed names, always new (`CREATE_NEW`). If a file with the same name exists, it is an internal error. Values such as paths, signatures and feature IDs are never used as file names. No symbolic link is created inside the run directory.
- If writing fails part-way, the run directory is kept, not deleted (so the cause can be investigated), and its path and the reason are written to standard error. The exit code depends on the kind of error (3 for an internal error, 1 for an input error).
- The clock (`Clock`) and the random generator (`RandomGenerator`) can be passed in from outside; tests pass fixed values.
- Outputs are created only in the local output directory. Because the outputs and the intermediate data contain file paths and source fragments (the expression text of unresolved calls), the user manages where they are kept and with whom they are shared (the README states this caution).

```text
<outputDir>/<runId>/
├── report.md                     (when --format includes md)
├── intermediate/                 (always, whatever the formats)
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

## 12.2 Write order and completion markers

The write order is as follows.

1. The run directory
2. The files of `intermediate/` (in the order of the figure in 12.1; `run.json` last)
3. Append the allocation-stage (③) diagnostics to `diagnostics.jsonl`
4. `result/` jsonl → json → csv → `report.md`
5. `result/reconciliation.json`
6. Append `MESSAGE_FALLBACK` (12.9) to `diagnostics.jsonl` (if any)

- If `intermediate/run.json` exists, the intermediate data was written completely; if `result/reconciliation.json` exists, the results were written completely. `report` does not read a run directory without `run.json` ([Regenerating Outputs with report](13-report-command.md)).
- `intermediate/` and `result/reconciliation.json` are always written, whatever `--format` says. The other results are written only for the selected formats (the README's table of outputs says so too).

## 12.3 Common writing rules

- One or more output formats are chosen from `jsonl`, `json`, `csv` and `md` (`--format`; [Command Line](05-cli.md)). All formats are built from common internal data (`ReportModel`). The values per feature and per bucket (exact and rounded) are the same in every format.
- Item names (jsonl, json and intermediate data) and csv column names are English lowerCamelCase (e.g. `runId`, `rulesetVersion`, `featureId`). Alternative rejected: snake_case. The language (`--lang`) changes only the headings and descriptions of `report.md`; item names and enum values do not change (12.9).
- The character encoding is UTF-8 (no BOM), and the line break is LF.
- Exact line-count values are fraction strings (`numerator/denominator`, just the numerator for integers; e.g. `"3/2"`, `"2650"`; 11.8 in [Allocation and Reconciliation](11-allocation.md)), and display values (`*Display`) are numbers rounded `HALF_UP` to two decimal places.
- JSON and jsonl are written by streaming record by record with a Jackson generator (`JsonGenerator`), writing each key explicitly in the order of the tables in this chapter (records are not passed as they are, and JSON is never built by concatenating strings). jsonl has no whitespace; each `json` file (`run.json`, `result.json`, `reconciliation.json`) is indented with two spaces (in the `"key" : value` form). Display values are written from `BigDecimal` as plain decimals (no exponent form).

## 12.4 run.json

`intermediate/run.json` is a single indented JSON document that holds the run information and the settings used. Keys are in this order.

| Item | Type | Content |
|---|---|---|
| `schemaVersion` | string | Format version of the intermediate data: `"1.0"` (12.7) |
| `runId` | string | Run ID |
| `rulesetVersion` | string | Ruleset version of this run |
| `toolVersion` | string | Tool version (`MAJOR.MINOR.PATCH`; [Release and Distribution](20-release.md)) |
| `startedAt` | string | Start time (ISO-8601, UTC, in seconds; e.g. `"2026-11-28T10:00:00Z"`) |
| `sourceRunId` | string or null | The source run ID for `report`; null for `analyze` |
| `settings` | object | Settings actually used (below) |
| `entrypointDefinitionDigest` | string | SHA-256 of the normalised entry point definition (`sha256:` + 64 lower-case hexadecimal digits; how it is computed: 13.3 in [Regenerating Outputs with report](13-report-command.md)) |

`settings` (the same keys as the config file; paths are resolved to absolute paths):

| Item | Type | Content |
|---|---|---|
| `command` | string | `analyze` or `report` |
| `projectRoot`, `entrypoints`, `platform`, `config`, `outputDir` | string or null | Absolute paths (OS form). null if not given (`outputDir` is always present) |
| `format` | list of strings | Formats written (in written order) |
| `allocation` | string | `EQUAL_REACH`, `CALL_COUNT` |
| `rulesetVersion` | string | |
| `lang` | string | `ja`, `en` |
| `includeTests` | boolean | |
| `modules`, `excludeModules`, `exclude` | list of strings | Values given (the default excludes are not included) |
| `classpath` | list of strings | Absolute paths of the JARs after expansion |
| `sourceOfEachValue` | object | For each key (`allocation`, `classpath`, `config`, `entrypoints`, `exclude`, `excludeModules`, `format`, `includeTests`, `lang`, `modules`, `outputDir`, `platform`, `projectRoot`, `rulesetVersion`; in lexicographic order), its source: `argument`, `config`, `default` or `sourceRun` (a value carried over from the source run in `report`) |

- How values are decided (arguments, config file, defaults) is defined in [Command Line](05-cli.md), and how `report` decides them in 13.4 of [Regenerating Outputs with report](13-report-command.md).
- The run (`Run`) holds `runId`, `rulesetVersion`, `startedAt`, `toolVersion` and the run directory; the settings used (`EffectiveSettings`) hold the values of `settings` above and the source of each value. Both are inputs to the writing component (`RunStore`).
- Apart from `runId` and `startedAt`, `run.json` contains no value that depends on the date and time, random numbers or the environment. Absolute paths appear only inside `settings`.

## 12.5 Intermediate data (intermediate/*.jsonl)

The results of measurement (①) and reachability analysis (②) are saved as JSON Lines (one JSON per line), used for recalculation by `report` and for verification of the numbers by the user.

- Every record starts with `runId` (string) and `rulesetVersion` (string).
- A line-count triple `{code, comment, blank}` holds integers ≥ 0 (the intermediate data has no fraction items).
- Each file has the fixed order stated below.

**features.jsonl**: the list of features (the result of reading the entry point definition). In lexicographic order of `featureId`. Features with no reach are included.

| Item | Type | Content |
|---|---|---|
| `featureId` | string | |
| `description` | string or null | |
| `entrypoints` | list of strings | Canonical selectors ([Reachability](10-reach.md)), in definition order |

**platform-rules.jsonl**: the platform definition used in this run. In definition order (the order matters; 11.3 in [Allocation and Reconciliation](11-allocation.md)). Used by `report` when `--platform` is not given.

| Item | Type | Content |
|---|---|---|
| `ruleId` | string | |
| `granularity` | string | `FILE`, `CLASS`, `METHOD` |
| `matchBy` | string | `GLOB`, `FQCN`, `PACKAGE`, `SUFFIX`, `ANNOTATION`, `SIGNATURE` |
| `pattern` | string | |

**files.jsonl**: one line per file. In lexicographic order of `relativePath`.

| Item | Type | Content |
|---|---|---|
| `relativePath` | string | Path relative to the project root (`/` separators) |
| `module` | string | Path of the module it belongs to (root `.`) |
| `parseStatus` | string | `PARSED`, `UNPARSED` |
| `parseFailureReason` | string or null | Reason the file is unparsed ([Project Scanning and Line Measurement](07-scan-and-measure.md)). Only for `UNPARSED` |
| `totals` | line counts | File total: `inMethod + outsideMethod + unattributed` |
| `inMethod` | line counts | Total of in-method lines (sum of the `inMethod` of the file's methods) |
| `outsideMethod` | line counts | Out-of-method lines |
| `unattributed` | line counts | Unattributed lines |

**types.jsonl**: per type. In lexicographic order of `fqcn` ([Structure and Method Signatures](08-signatures.md)).

| Item | Type | Content |
|---|---|---|
| `fqcn` | string | `FQCN@path:line` for a type distinguished as a duplicate |
| `relativePath` | string | |
| `annotations` | list of strings | Annotations placed directly on the type (resolved names) |
| `supertypes` | list of strings | |
| `isInterface` | boolean | |
| `isSpringComponent` | boolean | |

**methods.jsonl**: per source method. In lexicographic order of `signature`. Synthetic methods are not included.

| Item | Type | Content |
|---|---|---|
| `signature` | string | The form of [Structure and Method Signatures](08-signatures.md) |
| `relativePath` | string | |
| `startLine`, `endLine` | integers | Method range (1-based; `startLine ≤ endLine`) |
| `implicitRole` | string | `ENTRY_POINT`, `INJECT_CONSTRUCTOR`, `GETTER_SETTER`, `NORMAL` |
| `inMethod` | line counts | Lines attributed to this method |
| `annotations` | list of strings | Method annotations (resolved names) |

**callsites.jsonl**: per call site ([Call Graph](09-call-graph.md)). In the order of `relativePath`, `line`, `column`, `callee`, `caller`.

| Item | Type | Content |
|---|---|---|
| `callSiteId` | string | `<relativePath>:<line>:<column>` |
| `caller` | string | Caller signature (may be synthetic) |
| `callee` | string | Callee signature (may be synthetic) |
| `relativePath` | string | |
| `line`, `column` | integers | 1-based |
| `dispatchTargetCount` | integer | Number of callees of the expression (≥ 1) |

One expression gives (number of callers) × (number of callees) records. The "N call sites" of the summary on standard output is the number of records in this file (not the number of distinct `callSiteId`s, because expansion to overrides and edges to declarations make one ID into several records).

**unresolved.jsonl**: per unresolved call. In the order of `relativePath`, `line`, `callSiteId`, `caller`.

| Item | Type | Content |
|---|---|---|
| `callSiteId` | string | |
| `caller` | string | |
| `expressionText` | string | Expression text (a source fragment, processed for display) |
| `reason` | string | `RESOLVER_ERROR`, `NOT_IN_SOURCE`, `RECEIVER_UNKNOWN`, `AMBIGUOUS`, `NO_IMPLEMENTATION`, `DYNAMIC` (meanings in [Call Graph](09-call-graph.md)) |
| `relativePath` | string | |
| `line` | integer | |

There are these 6 reasons; finer distinctions of what was missed are made in the diagnostic text, not by adding reasons. The number of external calls is not written to any output file; it appears only in the `--verbose` log ([Call Graph](09-call-graph.md)).

**reach.jsonl**: per (feature, method) pair ([Reachability](10-reach.md)). In the order of `featureId`, `signature`.

| Item | Type | Content |
|---|---|---|
| `featureId` | string | |
| `signature` | string | A source method |
| `reachKind` | string | `ENTRY_POINT`, `DIRECT`, `IMPLICIT_CLASS_FALLBACK` |
| `callCount` | integer | |
| `shortestPath` | list of strings | The signatures of the shortest path from the entry point. Ends with `signature` |

**diagnostics.jsonl**: per diagnostic ([Diagnostics](15-diagnostics.md)). In recording order (settings, scanning, line classification (by file), structure, call graph, entry points not found, allocation, message fallback).

| Item | Type | Content |
|---|---|---|
| `severity` | string | `WARNING`, `INFO` |
| `kind` | string | Diagnostic kind |
| `relativePath` | string or null | |
| `line` | integer or null | ≥ 1 |
| `message` | string | English description (values from inputs are already processed) |

## 12.6 Results (result/)

The results consist of the totals per feature (features), the totals per bucket (buckets), the allocation shares (shares) and the reconciliation. The shares, "how many lines of which method or file went to which feature or bucket", are written to a file separate from the totals so that the user can trace the numbers.

| Format | Files written |
|---|---|
| `jsonl` | `result/features.jsonl`, `result/buckets.jsonl`, `result/shares.jsonl` |
| `json` | `result/result.json` |
| `csv` | `result/features.csv`, `result/buckets.csv`, `result/shares.csv` |
| `md` | `report.md` (12.8) |
| (whatever the formats) | `result/reconciliation.json` |

**features** (in lexicographic order of `featureId`; features with no reach are included)

| Item | Type (JSON) | Content |
|---|---|---|
| `runId`, `rulesetVersion` | string | |
| `allocationMode` | string | `EQUAL_REACH`, `CALL_COUNT` |
| `featureId` | string | |
| `code`, `comment`, `blank` | string (fraction) | Size of the feature (exact value) |
| `codeDisplay`, `commentDisplay`, `blankDisplay` | number (2 decimals) | Display values |
| `directCode`, `allocatedCode`, `implicitCode` | string (fraction) | Breakdown of code |
| `reachedMethodCount` | integer | Number of reached methods |
| `directComment`, `directBlank`, `allocatedComment`, `allocatedBlank`, `implicitComment`, `implicitBlank` | string (fraction) | Breakdown of comment and blank. Written **only in jsonl and json** (the csv columns are the 14 above) |

**buckets** (always 4 rows in the order `PLATFORM`, `UNREACHED`, `UNATTRIBUTED`, `UNPARSED`, even when 0)

| Item | Type (JSON) | Content |
|---|---|---|
| `runId`, `rulesetVersion`, `allocationMode` | string | |
| `bucket` | string | |
| `code`, `comment`, `blank` | string (fraction) | |
| `codeDisplay`, `commentDisplay`, `blankDisplay` | number | |

**shares** (allocation shares; order: 11.11 of [Allocation and Reconciliation](11-allocation.md))

| Item | Type (JSON) | Content |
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

The csv shares have these 12 columns.

**reconciliation.json** (indented)

| Item | Type | Content |
|---|---|---|
| `runId` | string | |
| `status` | string | `OK`, `NG` |
| `grandTotals` | `{code, comment, blank}` integers | Grand total |
| `sumOfTargets` | list | Features (in `featureId` order), then the 4 buckets. Each element is `{target, featureId, bucket, code, comment, blank}` (line counts as fraction strings). Written also when `OK` |
| `diff` | `{code, comment, blank}` fraction strings | Grand total − sum of targets |
| `displayRoundingNotes` | list | `{lineClass (CODE, COMMENT, BLANK), displayedSum (number), total (integer), diff (number)}`; 11.10 of [Allocation and Reconciliation](11-allocation.md) |

**result.json** (when `--format` includes `json`; indented): `{runId, rulesetVersion, allocationMode, features: [...], buckets: [...], shares: [...], reconciliation: {same content as reconciliation.json}}`.

**CSV writing**

- A header row and the columns of the tables above (features: 14 columns, buckets: 10 columns, shares: 12 columns).
- UTF-8 (no BOM), LF, RFC 4180 quoting (values containing commas, double quotes or line breaks are enclosed in double quotes, and double quotes inside are doubled). Values that contain commas, such as signatures, thus stay in one cell.
- null is an empty cell. Fractions are `numerator/denominator`, display values decimals, integers as they are.
- To stop spreadsheets from running values as formulas, a leading `'` is added only when a value in a **string column** starts with `=`, `+`, `-`, `@`, a tab or CR (`CsvFormulaGuard`). Fraction and number columns never get it. Whether any value got it is stated in the method section of `report.md`.

## 12.7 Format versions (schemaVersion)

- The format version of the intermediate data is expressed by `schemaVersion` in `intermediate/run.json` (the first version is `"1.0"`). The jsonl lines and the `result/` files have no version item (the intermediate data is written at once in the same run and read together with `run.json`).
- An incompatible change (removing an item, or changing its name, type or meaning) raises the major number (before the first `.`). Adding an item is a compatible change, and readers ignore unknown items.
- `report` refuses to read intermediate data whose major number is not `1`, showing the reason and how to fix it (13.2 in [Regenerating Outputs with report](13-report-command.md)).
- Alternative rejected: no version. `report` could silently misread intermediate data written by another version of the tool.
- The `schemaVersion` of the definition files and the config file is defined in [Input Formats](06-inputs.md).

## 12.8 report.md

A Markdown report for people to read, written when `--format` includes `md`.

- Headings and descriptions are taken from `Messages` in the `--lang` language (12.9). Numbers are the same whatever the language.
- Values put in table cells (paths, signatures, descriptions, expressions and so on) are processed for display (control characters and the like made visible, long values cut; [Diagnostics](15-diagnostics.md)), and then `|` becomes `\|` and line breaks (LF, CR) become spaces so that tables are not broken.
- Headings go h1 → h2 → h3 → h4 without skipping levels. Every table has a header row. `OK` and `NG` are shown as text (not relying on colour or symbols alone).
- UTF-8, LF.

**Header**: the title (`# 機能別のコード規模` / `# Code size by feature`) and the following lines.

- Run ID
- Source run ID (only for `report`)
- Ruleset version
- Tool version
- Start time (UTC)
- Allocation mode
- Diagnostics (the number of unresolved calls and the number of unparsed files)

**Sections** (h2; these 6 sections in this order)

| Section | Content |
|---|---|
| 1. Reconciliation | A description saying that it checks "sum of features + platform bucket + unreached, unattributed and unparsed buckets = grand total". A table with one row each for code, comment and blank: "grand total (integer), sum of targets (display value), diff (fraction), result (`OK`/`NG`)", and the overall result. When `NG`, a table of the total per target (exact fractions) (h3). If there are display rounding notes, a statement saying so and the note per line class (displayed sum, grand total, diff) |
| 2. Size by feature | A description of the breakdown and a table per feature (in lexicographic order of `featureId`): "code, comment, blank, direct (code), allocated (code), implicit (code), reached methods" (display values). If there are no features, a statement saying so |
| 3. Platform and common code | A statement that these are the lines matched by the platform definition and not allocated to features, and a description of the matching priority. If there are no rules, a statement saying so. A table of code, comment and blank per rule (in lexicographic order of `ruleId`; rules with 0 lines included) and a total row |
| 4. Unreached, unattributed and unparsed | A description of the meaning of the three buckets and a table of the three buckets |
| 5. Items to review | Unresolved calls (h3): a table of counts per reason (in the declaration order of the reasons; reasons with 0 omitted), and per reason a subsection (h4, `REASON (N)`) with a table "file, line, caller, expression" of the first 50 (in `relativePath` and line order). If there are more, "N more" and a pointer to `intermediate/unresolved.jsonl`. If there are no unresolved calls, a statement saying so. Then files that could not be parsed (h3): a table "file, reason" (all of them). If there are none, a statement saying so |
| 6. Method | The measurement rules (lines are classified into code, comment and blank by the same rules as cloc and counted as in-method, out-of-method and unattributed), a description of the allocation mode (a sentence per mode), the ruleset version, the source run ID (only for `report`; stating that only allocation and output were redone from the source run's intermediate data), the csv `'` handling (whether any value got it; when csv was not written, "no value got it"), and a table of the settings used (h3; `projectRoot`, `entrypoints`, `platform`, `config`, `outputDir`, `format`, `allocation`, `rulesetVersion`, `lang`, `includeTests`, `modules`, `excludeModules`, `exclude`, `classpath` in this order, each with its value and source) |

How to read each section is written in the user-facing [guide to reading the output](../../report-guide.en.md).

## 12.9 Languages

- `--lang ja` (default) or `--lang en` changes the language of these texts: the headings and descriptions of `report.md`, the progress and summary lines on standard output, the entry-point-not-found warning, and the message that the run directory was kept. With English selected, the numbers are the same as with Japanese. Alternatives rejected: Japanese only, English only (so that the user can hand the output to both Japanese and English readers).
- Values in the output files (item names, column names, enum values, the diagnostic `message`) are the same in both languages. The diagnostic `message` is an internal English description; user-facing display texts are built by `Messages`.
- The texts of input errors, argument errors and internal errors, the `--help` text, and the comments at the top of the template are in Japanese only.
- Display and report texts are taken from `Messages` by key (`MessageKey`). Every key has a Japanese and an English text, and a test checks that none is missing.
- If an English text should be missing for a key, the Japanese text is used, and a `MESSAGE_FALLBACK` diagnostic is recorded once per key in `diagnostics.jsonl` (step 6 of 12.2). `Messages` does not depend on the diagnostic types, so it only remembers the missing keys, and the command component creates the diagnostics.

## 12.10 Fixed order, and what differs for the same input

Every order in the outputs is fixed (the order of each table in this chapter), so that the same input, the same settings and the same ruleset version give the same bytes. Directories are walked in name order, files are in relative-path order, methods and reaches in lexicographic order of signature, features in lexicographic order of `featureId`, and shares in the order of 11.11 of [Allocation and Reconciliation](11-allocation.md). Orders are decided with `TreeMap` and explicit `Comparator`s; the order of a `HashMap` is never used for output.

Two runs with the same input and the same settings may differ only in the following.

- The run ID (the name of the run directory, `runId` in every record, the run ID line of `report.md`)
- The start time (`startedAt` in `run.json`, the start time line of `report.md`)
- For `report` runs, `sourceRunId` (it depends on the source run) and the lines of `report.md` that contain it

The reproducibility test checks that, except for these items and lines, every file of the intermediate data, the results and `report.md` is the same ([Development Practices and Testing](19-development.md)).
