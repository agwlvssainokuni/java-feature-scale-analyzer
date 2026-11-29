# 5. Command Line

[Contents](00-README.md)

This chapter defines how fsa is invoked, the options of the three subcommands, how values are decided, the order of input validation, the exit codes, and what is written to standard output and standard error. The flows specific to `report` and `suggest-entrypoints` are defined in [Regenerating Outputs with report](13-report-command.md) and [suggest-entrypoints](14-suggest-entrypoints.md); this chapter gives only the option lists and the rules common to the three. The content shape of the definition files and the config file is defined in [Input Formats](06-inputs.md).

## 5.1 Invocation and commands

fsa is invoked as follows. A Java 25 runtime is required.

```text
java -jar feature-scale-analyzer-<version>.jar <subcommand> [options]
```

This specification writes this invocation as `fsa` (for example `fsa analyze --project-root . --entrypoints entrypoints.yaml`).

The commands are split into subcommands by purpose. There are three.

| Subcommand | What it does |
|---|---|
| `analyze` | Analyses a project ((1) size measurement → (2) reachability analysis → (3) allocation and output) and writes the code size per feature |
| `report` | Redoes only the allocation and the output from saved intermediate data. It does not read the sources again ([chapter 13](13-report-command.md)) |
| `suggest-entrypoints` | Picks entry point candidates from annotations and writes an entry point definition template (YAML) ([chapter 14](14-suggest-entrypoints.md)) |

- When `fsa` is run without a subcommand, it shows the list of available subcommands and points to `fsa --help`, and ends with exit code 1.
- When an unknown subcommand is given, it shows the list of available subcommands (`analyze`, `suggest-entrypoints`, `report`) and ends with exit code 1.
- An unknown option, an option without its value, and a repeated option that takes a single value are argument errors (exit code 1).
- Arguments are parsed with picocli, and the entrance is an `ApplicationRunner` of Spring Boot (without web) (components in [chapter 17](17-architecture.md), versions in [chapter 18](18-tech-stack.md)). No startup banner and no startup log are written.
- Command arguments are not read as Spring properties. Arguments of the form `--spring.*`, such as `--spring.main.xxx=...`, are also unknown arguments and give exit code 1.

Rejected alternative: one command whose behaviour is switched by options. The accepted options differ greatly by purpose (`report` has no analysis scope, `suggest-entrypoints` does not read definition files), and the `--help` list would be hard to read, so it is not adopted.

## 5.2 analyze options

picocli takes every option value as a string (flags as booleans, repeatable options as lists of strings), and the values are checked with the same rules as config-file values (5.5). For that reason `--project-root` and `--entrypoints` are not picocli-required; they are checked after the values have been decided together with the config file.

| Option | Value | Default | Required | Validation |
|---|---|---|---|---|
| `--project-root <path>` | path | none | yes (or `projectRoot` in the config file) | An empty string or a value that is not a valid path is an error. If it does not exist, is not a directory or cannot be read, it is an error at the module stage (5.6) |
| `--entrypoints <path>` | path | none | yes (or `entrypoints` in the config file) | The entry point definition (YAML / JSON). Extension `.yaml`, `.yml` or `.json` (case-insensitive). [6.2](06-inputs.md) |
| `--platform <path>` | path | none | no | The platform definition (YAML / JSON / CSV). Extension `.yaml`, `.yml`, `.json` or `.csv`. [6.4](06-inputs.md) |
| `--config <path>` | path | none | no | The config file (YAML / JSON). Arguments take precedence. [6.5](06-inputs.md) |
| `--output-dir <path>` | path | `./fsa-out` (from the working directory) | no | Created if missing; an error if it cannot be created. The run directory is created inside it ([chapter 12](12-outputs.md)) |
| `--format <formats>` | comma-separated | `jsonl,csv,md` | no | Each value is stripped of surrounding whitespace and must be one of `jsonl`, `json`, `csv` and `md` (lower case only). An empty value (e.g. `jsonl,` or `--format ""`) is an error. Duplicates are merged; written order is kept |
| `--allocation <mode>` | `EQUAL_REACH`, `CALL_COUNT` | `EQUAL_REACH` | no | Case-sensitive. The meaning of the allocation modes is in [chapter 11](11-allocation.md) |
| `--ruleset-version <version>` | string | `1.0` | no | Regex `[A-Za-z0-9._-]{1,32}` (1 to 32 characters of letters, digits, `.`, `-` and `_`). Not used in calculation; recorded in the output |
| `--lang <lang>` | `ja`, `en` | `ja` | no | Lower case only. The language of the report and the terminal output (5.11) |
| `--include-tests` | flag | false | no | Also count test code ([chapter 7](07-scan-and-measure.md)) |
| `--module <module>` | string (repeatable) | none (all) | no | One of the detected modules, as the directory path relative to the project root (`/` separators; the root is `.`). Nested modules under the given module are included |
| `--exclude-module <module>` | string (repeatable) | none | no | Same as above. The modules to exclude |
| `--exclude <glob>` | glob (repeatable) | none | no | Glob syntax of [6.7](06-inputs.md). Added to the default excludes `**/build/**` and `**/target/**` |
| `--classpath <paths>` | path list (repeatable) | none | no | A dependency JAR, or a directory holding JARs (the `*.jar` directly inside). Each value is split by the OS path separator (`;` on Windows, `:` elsewhere); empty items are skipped. [6.6](06-inputs.md) |
| `--verbose` | flag | false | no | Write detailed logs to standard error (5.10) |
| `-h`, `--help`, `-V`, `--version` | flag | — | — | 5.10 |

Module detection and how `--module` and `--exclude-module` are applied are defined in [chapter 7](07-scan-and-measure.md).

## 5.3 report options

| Option | Value | Default | Required | Validation |
|---|---|---|---|---|
| `--run-dir <path>` | path | none | yes (picocli-required) | The source run directory (`<output directory>/<run ID>` created by `analyze`). Resolved from the working directory. An empty string or an invalid path is an error |
| `--entrypoints <path>` | path | value of the source run | no | If given, its content must equal the definition used when the intermediate data was created |
| `--platform <path>` | path | rules used by the source run | no | As in analyze |
| `--config <path>` | path | none | no | As in analyze |
| `--output-dir <path>` | path | parent directory of `--run-dir` (the same output directory as the source run) | no | Created if missing |
| `--format <formats>` | comma-separated | value of the source run | no | As in analyze |
| `--allocation <mode>` | `EQUAL_REACH`, `CALL_COUNT` | value of the source run | no | As in analyze |
| `--ruleset-version <version>` | string | value of the source run | no | As in analyze |
| `--lang <lang>` | `ja`, `en` | value of the source run | no | As in analyze |
| `--verbose` | flag | false | no | As in analyze |
| `-h`, `--help`, `-V`, `--version` | flag | — | — | 5.10 |

There are no options for the analysis scope (`--project-root`, `--include-tests`, `--module`, `--exclude-module`, `--exclude`, `--classpath`). Their values are taken over from the source run as they are. How the source run's values are taken over, how the entry point definition is checked, and the flow of regeneration are defined in [chapter 13](13-report-command.md).

## 5.4 suggest-entrypoints options

| Option | Value | Default | Required | Validation |
|---|---|---|---|---|
| `--project-root <path>` | path | none | yes (or `projectRoot` in the config file) | As in analyze |
| `--output <path>` | path | `./entrypoints.yaml` (from the working directory) | no | The output location of the template. If the name already exists (including a symbolic link), it is not overwritten and is an error (exit code 1). An error if the parent directory does not exist |
| `--config <path>` | path | none | no | As in analyze |
| `--lang <lang>` | `ja`, `en` | `ja` | no | The terminal output language. It does not affect the template content |
| `--include-tests` | flag | false | no | As in analyze |
| `--module <module>` | string (repeatable) | none | no | As in analyze |
| `--exclude-module <module>` | string (repeatable) | none | no | As in analyze |
| `--exclude <glob>` | glob (repeatable) | none | no | As in analyze |
| `-h`, `--help`, `-V`, `--version` | flag | — | — | 5.10 |

- `--output` is not a config-file key. It is given only as an argument and resolved from the working directory. It is not included in the record of value sources (5.5) either.
- There is no `--verbose` (passing it is an unknown argument, exit code 1).

How candidates are picked and the shape of the template are defined in [chapter 14](14-suggest-entrypoints.md).

## 5.5 How values are decided (arguments, config file, defaults)

Settings can be passed both as command arguments and in the config file (YAML / JSON; [6.5](06-inputs.md)). Each key is decided in the order **argument > config file > default**. The component that decides the values (`SettingsResolver`) is shared by the three subcommands.

Rejected alternatives: arguments only (a long command has to be typed every time, and repeated runs with the same settings are awkward), and config file only (trying a different value just once means editing the file).

**Keys**: a setting key is the option name without `--`, in lowerCamelCase (`projectRoot`, `entrypoints`, `platform`, `outputDir`, `format`, `allocation`, `rulesetVersion`, `lang`, `includeTests`, `modules`, `excludeModules`, `exclude`, `classpath`). The repeatable options `--module` and `--exclude-module` become the plural `modules` and `excludeModules` to show that they are lists.

**Details of the decision**

- A list value (`format`, `modules`, `excludeModules`, `exclude`, `classpath`) given even once on the command line replaces the config-file value entirely (argument and config-file values are not mixed). The default excludes (`**/build/**`, `**/target/**`) are always added in both cases.
- Argument paths are resolved from the working directory; paths in the config file are resolved from the directory that contains the config file. Both are made absolute, with `.` and `..` resolved, and recorded.
- `--include-tests` can only set true as an argument. Without the argument, `includeTests` (true or false) from the config file is used, otherwise false.
- `config` (the location of the config file) can be given only as an argument. It is not a config-file key.
- Required check: it is an error if `projectRoot` and `entrypoints` for `analyze`, or `projectRoot` for `suggest-entrypoints`, are decided by neither the arguments nor the config file. The fix shows how to write it both as an argument and in the config file (for example `引数に --project-root <対象ルート> を付けるか、設定ファイルに projectRoot: <対象ルート> を書いてください。`, "add --project-root <project root> to the arguments, or write projectRoot: <project root> in the config file"). `report` has no value required by this check (`--run-dir` is checked by picocli).
- `report` and `suggest-entrypoints` also read and check every config-file key. Keys that the command does not use (for example `projectRoot` for `report`, or `format` for `suggest-entrypoints`) are still checked for shape, and `classpath` is still expanded and checked ([6.6](06-inputs.md)).

**Value validation**: argument values and config-file values are checked with the same rules. An error in an argument value is an input error (exit code 1), handled the same way as a config-file error.

| Key | Rule | Example fix (Japanese only) |
|---|---|---|
| `format` | One or more of `jsonl`, `json`, `csv` and `md`. Comma-separated as an argument, a list in the config file. Compared after stripping surrounding whitespace; lower case only. An empty item or an empty list is an error. Duplicates are merged; written order is kept | jsonl・json・csv・md の1つ以上を指定してください（引数はカンマ区切り、設定ファイルは並び）。 ("Specify one or more of jsonl, json, csv and md (comma-separated as an argument, a list in the config file).") |
| `allocation` | `EQUAL_REACH` or `CALL_COUNT` (case-sensitive) | EQUAL_REACH か CALL_COUNT を指定してください。 ("Specify EQUAL_REACH or CALL_COUNT.") |
| `rulesetVersion` | `[A-Za-z0-9._-]{1,32}` | 英数字・.・-・_ の1〜32文字で指定してください（例：1.0）。 ("Use 1 to 32 characters of letters, digits, ., - and _ (for example 1.0).") |
| `lang` | `ja` or `en` (lower case only) | ja か en を指定してください。 ("Specify ja or en.") |
| `exclude` | Glob of [6.7](06-inputs.md) | 対象ルートからの相対パスを / 区切りで書き、使えるのは **・*・? だけです（例：**/generated/**）。 ("Write a path relative to the project root with / separators; only **, * and ? can be used (for example **/generated/**).") |
| Path keys | An empty string or a value that is not a valid path is an error | 正しいパスを指定してください。 ("Specify a valid path.") |
| `classpath` | [6.6](06-inputs.md) | — |

**Defaults**

| Key | Default |
|---|---|
| `outputDir` | `./fsa-out` (from the working directory) |
| `format` | `jsonl`, `csv`, `md` |
| `allocation` | `EQUAL_REACH` |
| `rulesetVersion` | `1.0` |
| `lang` | `ja` |
| `includeTests` | false |
| `modules`, `excludeModules`, `exclude`, `classpath` | empty |
| `projectRoot`, `entrypoints`, `platform`, `config` | none |

For `report`, the defaults are the values of the source run, not the table above ([chapter 13](13-report-command.md)).

**Recording the sources**: for each setting value used, the value and its source are recorded in `sourceOfEachValue` of `run.json`, and also shown in the method section of the report (the table of settings used) ([chapter 12](12-outputs.md)). The source values are `argument` (argument), `config` (config file), `default` (default value) and `sourceRun` (`report` took over the value of the source run).

## 5.6 Order of input validation

`analyze` validates its input in the order of the following three stages. If a stage has errors, the errors of that stage are shown and the command ends with exit code 1; later stages are not run.

1. **Settings**: arguments and config file (5.5). Reading the config file, checking each value, the required values and the expansion of dependency JARs ([6.6](06-inputs.md)) happen here. Errors in argument values belong to this stage too. If the settings have errors, the definition files are not read.
2. **Definition files**: the entry point definition and the platform definition ([chapter 6](06-inputs.md)). Errors of the two files are counted together.
3. **Modules and target files**: the existence of the project root, reading the build definitions (`pom.xml`, `settings.gradle(.kts)`), and the names given to `--module` and `--exclude-module` ([chapter 7](07-scan-and-measure.md)).

Only after all stages pass is the run directory created in the output directory ([chapter 12](12-outputs.md)). When the command ends with an input error, no run directory is created and nothing is written to the output directory or to temporary files.

**How errors are collected**

- Errors do not stop the check at the first one; they are collected within the stage. At most 20 are shown at a time, and the rest are given only as a count (5.9).
- In the settings stage, config-file errors come first (unreadable, wrong shape, unknown key, wrong type; in line order within the file), followed by per-value errors (value out of range, bad path, dependency JAR errors, missing required value).
- In the definition-file stage, errors of the entry point definition come before errors of the platform definition (file order), and within a file they are in line order (errors without a line first). Up to 20 errors of the two files together are shown.
- Each error has what (item), where (file and line), why (reason) and how to fix it (fix). The line is the line where the erroneous item starts (for CSV, that row); when the line cannot be decided, it is not shown.
- When the text cannot be read as YAML or JSON tokens (a syntax error), reading of that file stops, and the errors found so far are shown together with the syntax error (with its line) ([6.1](06-inputs.md)).

`report` and `suggest-entrypoints` also run the settings stage first with the same rules. The checks after it are defined in [chapter 13](13-report-command.md) and [chapter 14](14-suggest-entrypoints.md).

## 5.7 Exit codes

| Code | Meaning | Main causes |
|---|---|---|
| 0 | Success | `analyze`/`report` with reconciliation OK. `suggest-entrypoints` finished writing the template (even with zero candidates). `--help`, `--version` |
| 1 | Input error | Argument errors (unknown option, unknown subcommand, missing subcommand, missing required option, missing value, `--spring.*` arguments). Errors in settings, definition files, build definitions, module names and the project root. The output directory cannot be created. Errors in the intermediate data and format version mismatch (`report`). Entry point definition content mismatch (`report`). The template output location already exists (`suggest-entrypoints`) |
| 2 | Reconciliation NG | Ends after writing all results |
| 3 | Unexpected internal error | Any exception not listed above, and broken internal invariants. Includes failure to write a file inside the run directory, 16 consecutive run-ID collisions ([chapter 12](12-outputs.md)), and a failure of Spring Boot startup itself |

- When the reconciliation ([chapter 11](11-allocation.md)) does not hold, fsa writes all results and then ends with exit code 2, and the summary (5.8) and the report show the mismatched line classes and the differences. Rejected alternatives: writing only a warning and ending with exit code 0 (automated processing cannot notice the inconsistency), and stopping without any output (where the mismatch happened cannot be investigated from the outputs).
- The exit code is decided by the picocli command and returned as the exit code of `java -jar` through `ApplicationRunner` → `ExitCodeGenerator` → `SpringApplication.exit`. No exception escapes from the `ApplicationRunner`.
- A failure of Spring Boot startup itself is caught in `main` and gives exit code 3. The Spring context is received with try-with-resources and is always closed after the exit code has been taken out.

## 5.8 Standard output

Standard output gets one line per processing stage to show progress, and a summary at the end. The command writes these directly, not through logging, in the `--lang` language. The content of standard output does not depend on `--verbose`.

Rejected alternatives: writing nothing (during a long analysis it is unclear whether it has stopped or is progressing), and always writing detailed logs (the summary gets buried; detailed logs go to standard error with `--verbose`).

`analyze` writes the following lines in order.

| When | ja | en |
|---|---|---|
| After (1) size measurement (structure analysis) | `①規模計測が終わりました（ファイル {0} 件、メソッド {1} 件）` | `(1) Size measurement finished ({0} files, {1} methods)` |
| After (2) reachability analysis | `②到達解析が終わりました（機能 {0} 件、呼び出し箇所 {1} 件）` | `(2) Reachability analysis finished ({0} features, {1} call sites)` |
| After (3) the results are written | `③按分と出力が終わりました（総量の整合 {0}）` | `(3) Allocation and output finished (reconciliation {0})` |
| Last | `要約：総量の整合 {0}、未解決の呼び出し {1} 件、解析不可のファイル {2} 件、出力先 {3}` | `Summary: reconciliation {0}, unresolved calls {1}, unparsed files {2}, output {3}` |
| When the root was treated as one module (the line after the summary) | table below | table below |

- "Call sites" is the number of records in `callsites.jsonl` ([chapter 12](12-outputs.md)), "unresolved calls" is the number of unresolved calls ([chapter 9](09-call-graph.md)), "unparsed files" is the number of files that could not be parsed ([chapter 7](07-scan-and-measure.md)), and "output" is the absolute path of the run directory.
- `{0}` of line (3) is `OK` or `NG`. `{0}` of the summary is `OK` when the reconciliation holds and otherwise `NG（差 code {0}、comment {1}、blank {2}）` (en: `NG (difference code {0}, comment {1}, blank {2})`), giving the difference per line class.
- The status is shown with the text `OK` or `NG`, not by color alone (even when colored, the meaning is clear from the text alone).
- Progress lines do not overwrite the terminal line; each is written on its own line with a line break, so that they stay readable when saved to a file.
- Numbers are written without digit grouping.

When the root was treated as one module ([chapter 7](07-scan-and-measure.md); the diagnostic `SINGLE_MODULE` is also recorded), the line after the summary states the reason.

| Reason | ja |
|---|---|
| There is no build definition | `モジュール：ビルド定義（pom.xml・settings.gradle(.kts)）がないため、ルート直下を1つのモジュールとして扱いました。` |
| The build definition has no submodules | `モジュール：ビルド定義にサブモジュールがないため、ルート直下を1つのモジュールとして扱いました。` |

In en they are `Modules: there is no build definition (pom.xml or settings.gradle(.kts)), so the root was treated as a single module.` and `Modules: the build definition has no submodules, so the root was treated as a single module.`

`report` writes only line (3) and the summary line. The lines of `suggest-entrypoints` are defined in [chapter 14](14-suggest-entrypoints.md).

A key whose English text is missing is written with its Japanese text instead, and a `MESSAGE_FALLBACK` diagnostic is recorded once per such key ([chapter 15](15-diagnostics.md)).

## 5.9 Standard error

Errors and warnings are written to standard error.

**Input errors** (exit code 1) are written one by one in the following form (in Japanese: "input error", "file", "line", "item", "fix").

```text
入力の誤り：<理由>
  ファイル：<ファイル>
  行：<行番号>
  項目：<項目>
  直し方：<直し方>
```

- The `ファイル` (file), `行` (line) and `項目` (item) lines are written only when known. The `入力の誤り` (input error) and `直し方` (fix) lines are always written.
- `項目` (item) is the position of the item in the file (e.g. `features[2].featureId`) or the option name (e.g. `--project-root`).
- At most 20 are shown; the rest are summarised at the end as `ほかに N 件の入力の誤りがあります（最初の 20 件を表示しました）。` ("N more input errors; the first 20 were shown").

**Argument errors** (found by picocli; exit code 1) are written as two lines: a one-line description and the fix.

| Error | First line |
|---|---|
| Missing required option | `必須の引数がありません：<オプション>` ("missing required argument: <option>") |
| Unknown subcommand | `知らないサブコマンドです：<名前>。使えるサブコマンドは analyze・suggest-entrypoints・report です（使い方は fsa --help で確かめてください）。` ("unknown subcommand: <name>; the available subcommands are analyze, suggest-entrypoints and report (see fsa --help)") |
| Unknown option or extra argument | `知らない引数です：<引数>` ("unknown argument: <argument>") |
| Missing subcommand | `サブコマンドがありません。使えるサブコマンドは analyze・suggest-entrypoints・report です（例：fsa analyze --project-root <対象ルート> --entrypoints <定義>。使い方は fsa --help）。` ("no subcommand; the available subcommands are analyze, suggest-entrypoints and report (for example fsa analyze --project-root <project root> --entrypoints <definition>; see fsa --help)") |
| Others (missing value, repetition and so on) | `引数に誤りがあります：<picocli の説明>` ("invalid argument: <picocli's description>") |

The second line is `  直し方：使い方を fsa <サブコマンド> --help で確かめてください（サブコマンドは analyze・suggest-entrypoints・report）。` ("fix: see fsa <subcommand> --help (subcommands: analyze, suggest-entrypoints, report)").

**Internal errors** (exit code 3) are written as the following one line. The stack trace follows only with `--verbose`.

```text
内部エラー：<例外のクラスの完全な名前>: <メッセージ>（詳しい情報は --verbose を付けて実行すると標準エラーに出ます）
```

("internal error: <fully qualified exception class>: <message> (run with --verbose to see details on standard error)")

When Spring Boot startup itself fails (before the commands are assembled), fsa writes `内部エラー: ツールを起動できませんでした（<例外のクラスの完全な名前>）` ("internal error: the tool could not be started (<fully qualified exception class>)").

**Warnings and failures midway** (written in the `--lang` language)

- In `analyze`, when no method matches an entry point: fsa writes `Warning: no method matches entry point {1} of feature {0} (the other entry points are still analyzed). Write nested types with $ (for example cherry.app.Outer$Inner#run).` (`{0}` is the `featureId`, `{1}` the selector) and continues the analysis. The diagnostic `ENTRYPOINT_NOT_FOUND` is also recorded ([chapter 10](10-reach.md)).
- When a failure happens after the run directory was created: fsa writes `The partly written run directory was kept: {0}` (`{0}` is the path). The directory is not deleted ([chapter 12](12-outputs.md)).

**Sanitising values**: values inserted into error and warning texts (paths, items, reasons, fixes, selectors, exception messages and so on) can come from user input, so all of them are processed before display (`DisplayText`).

- Control characters (U+0000 to U+001F and U+007F to U+009F, including line breaks and tabs), line and paragraph separators (U+2028, U+2029) and bidirectional controls (U+061C, U+200E, U+200F, U+202A to U+202E, U+2066 to U+2069) become `\uXXXX` (4 upper-case hexadecimal digits).
- A value longer than 200 characters counted in code points is cut at 200 and gets `…`. A reason containing a long path can lose its end.

## 5.10 --help, --version, --verbose and logging

- The top-level `fsa` and the three subcommands have picocli's standard `-h`/`--help` and `-V`/`--version`. Both write to standard output and end with exit code 0.
- `--help` lists all options of that command with their descriptions. The descriptions come from the picocli annotation descriptions and are in Japanese only. The description of `--config` is the same for the three commands: `設定ファイル（YAML / JSON）。引数が優先する` ("config file (YAML / JSON); arguments take precedence").
- `--version` writes `fsa <version>` as one line. The version is the value embedded in `fsa-version.properties` at build time, and equals `version` in `build.gradle.kts` ([chapter 20](20-release.md)). If the version cannot be read, it is an internal error.
- `--verbose` (`analyze` and `report` only) writes detailed logs to standard error. The log levels are DEBUG for `cherry.fsa` and WARN for everything else. The form is `HH:mm:ss.SSS LEVEL logger - message`.
- Without `--verbose`, nothing is logged (the default log level is "off"). The only log destination is standard error; there is no file or remote destination.
- Standard output and the non-log texts on standard error are written in their streams' encodings (`stdout.encoding`, `stderr.encoding`). Logs are written in UTF-8.

## 5.11 Language

- `--lang` (`ja` or `en`; default `ja`) decides, with one setting, the language of the Markdown report ([chapter 12](12-outputs.md)) and of the terminal output (progress, summary, warning and midway-failure lines).
- Item names and enum values of csv, jsonl and json are in English, whatever `--lang` says.
- The `--help` text and the texts of input errors, argument errors and internal errors are in Japanese only, whatever `--lang` says. This limitation is also written in the limitations section of the user-facing README.
