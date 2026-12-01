# Feature Scale Analyzer (fsa)

[日本語](README.md)

A command-line tool that reads the source code of a Java project and measures the **code size per feature**
(lines of code, comment and blank).
It follows the calls from each feature's entry points, allocates the lines of every method to the features,
and checks that "sum of the features + platform/common bucket + unreached/unattributed/unparsed buckets = grand total"
holds before writing the results.

- The analysis runs entirely on your machine. The tool never connects to the network at run time and never sends
  the analyzed code or the results anywhere.
- It does not run the build (Maven or Gradle) of the analyzed project. It only reads the sources and the dependency
  JARs you specify.
- It supports Java syntax up to Java 25.

> The first release is 0.1.0. Until 1.0.0, incompatible changes to the command options, the definition files and
> the output formats may happen.

## Requirements

- A Java 25 runtime (JRE or JDK). The distribution does not include Java.
- Runs on macOS, Windows and Linux (CI checks that `java -jar` starts on all three).
- Memory: a project of about 100,000 lines can be analyzed with the JVM's default maximum heap
  (about 4 GB on a 16 GB machine).

## Installation

1. Download `feature-scale-analyzer-<version>.jar` and `feature-scale-analyzer-<version>.jar.sha256` from the GitHub
   Releases page into the same directory.
2. Verify the JAR with SHA-256.

   ```bash
   # Linux
   sha256sum -c feature-scale-analyzer-0.1.6.jar.sha256
   # macOS
   shasum -a 256 -c feature-scale-analyzer-0.1.6.jar.sha256
   ```

   ```powershell
   # Windows (PowerShell): check that the hash equals the first field of the .sha256 file
   Get-FileHash feature-scale-analyzer-0.1.6.jar -Algorithm SHA256
   Get-Content feature-scale-analyzer-0.1.6.jar.sha256
   ```

3. Check that it starts.

   ```bash
   java -jar feature-scale-analyzer-0.1.6.jar --version
   ```

Below, `fsa` stands for `java -jar feature-scale-analyzer-<version>.jar`.

To build from source, run `./gradlew bootJar` in the repository (`gradlew.bat bootJar` on Windows);
the JAR is written to `build/libs/feature-scale-analyzer-<version>.jar`.

## The three commands

| Command | What it does |
|---|---|
| `fsa analyze` | Analyzes a project and writes the code size per feature |
| `fsa report` | Redoes only the allocation and the output from saved intermediate data (does not read the sources again) |
| `fsa suggest-entrypoints` | Finds entry point candidates from annotations and writes a template of the entry point definition (YAML) |

Run `fsa --help` and `fsa <command> --help` for all options. Values are taken in the order
"arguments > configuration file > defaults".

### Examples

```bash
# 1. Create a template of the entry point definition (an existing file is never overwritten)
fsa suggest-entrypoints --project-root ../target-repo --output entrypoints.yaml

# 2. Edit the template, then analyze
fsa analyze --project-root ../target-repo --entrypoints entrypoints.yaml --platform platform.yaml

# 3. Redo only the output with another allocation mode, format and language
fsa report --run-dir fsa-out/20261128T100000Z-1a2b3c4d --allocation CALL_COUNT --format json,md --lang en
```

### Main options of analyze

| Option | Meaning | Default |
|---|---|---|
| `--project-root` | Root of the project to analyze (required) | — |
| `--entrypoints` | Entry point definition (required) | — |
| `--platform` | Platform code definition | none |
| `--config` | Configuration file | none |
| `--output-dir` | Output directory | `./fsa-out` |
| `--format` | Comma-separated list of `jsonl`, `json`, `csv`, `md` | `jsonl,csv,md` |
| `--allocation` | Allocation mode, `EQUAL_REACH` or `CALL_COUNT` | `EQUAL_REACH` |
| `--ruleset-version` | Ruleset version (recorded in the output) | `1.0` |
| `--lang` | Language of the report and the terminal output, `ja` or `en` | `ja` |
| `--include-tests` | Also count test code (`src/test` and so on) | not counted |
| `--module` / `--exclude-module` | Modules to include / exclude (repeatable) | all |
| `--exclude` | Patterns to exclude (glob; added to the defaults `**/build/**` and `**/target/**`) | — |
| `--classpath` | Dependency JARs, or directories of JARs (the `*.jar` directly inside), used to resolve types; separated by the OS path separator | none |
| `--verbose` | Write detailed logs to standard error | off |

Allocation modes:

- `EQUAL_REACH`: the lines of a method reached by several features are split equally among those features.
- `CALL_COUNT`: the lines are split by the ratio of the number of calls from each feature (1 is added for entry point
  methods and for methods linked at the class level).

## Definition files and the configuration file

### Entry point definition (YAML / JSON)

```yaml
schemaVersion: "1.0"
features:
  - featureId: ORDER_PLACE          # letters, digits, _ and - (1 to 64 characters); unique in the file
    description: Place an order     # optional
    entrypoints:
      - method: cherry.app.order.OrderController#place(cherry.app.order.OrderForm)
      - method: cherry.app.order.OrderBatch#run    # without parameters: all overloads with that name
  - featureId: ORDER_CANCEL
    entrypoints:
      - method: cherry.app.order.OrderController#cancel
```

Write a method as `<FQCN of the type>#<name>(<comma-separated FQCNs of the parameter types>)`.
The same method may be listed under several features.
The template written by `suggest-entrypoints` can be passed to `analyze` without changes.

### Platform code definition (YAML / JSON / CSV)

Defines code that goes to the platform/common bucket (PLATFORM) instead of being allocated to features.
Each line counts for the first rule that matches, in the order written (file rules are checked first).

```yaml
schemaVersion: "1.0"
rules:
  - id: common-util                       # optional; rule-<number> when omitted
    file: "**/common/**/*.java"           # file level (glob, "/" as the separator)
  - class: { package: cherry.app.common } # class level: one of package, fqcn, suffix, annotation
  - class: { suffix: Util }
  - class: { annotation: org.springframework.context.annotation.Configuration }
  - method: cherry.app.order.OrderService#audit(java.lang.String)   # method level
```

```csv
id,granularity,matchBy,pattern
common-util,FILE,GLOB,**/common/**/*.java
,CLASS,SUFFIX,Util
,METHOD,SIGNATURE,"cherry.app.order.OrderService#audit(java.lang.String)"
```

### Configuration file (YAML / JSON)

The keys are the option names without `--`, in lowerCamelCase. Paths are relative to the directory of the
configuration file. Unknown keys are input errors (so that typos are noticed).

```yaml
schemaVersion: "1.0"
projectRoot: ../target-repo
entrypoints: ./entrypoints.yaml
platform: ./platform.yaml
outputDir: ./fsa-out
format: [jsonl, csv, md]
allocation: EQUAL_REACH
rulesetVersion: "1.0"
lang: en
includeTests: false
modules: []
excludeModules: []
exclude: ["**/generated/**"]
classpath: []
```

## Reading the output

Each run of `analyze` and `report` creates a new **run directory** `<output directory>/<run ID>/`
(for example `fsa-out/20261128T100000Z-1a2b3c4d/`). An existing directory is never overwritten.

For a detailed guide (how sizes are computed and allocated, and what each bucket and unresolved-call reason means), see [`docs/report-guide.en.md`](docs/report-guide.en.md).
The design document (commands, input formats, analysis and allocation rules, every output field, and also the purpose, constraints, internal design, and development and release practices) is in [`docs/spec/en/`](docs/spec/en/00-README.md).

| File | Contents |
|---|---|
| `report.md` | Summary report (when `--format` includes `md`) |
| `result/features.*` | Size per feature (`jsonl`, `csv`) |
| `result/buckets.*` | Size per bucket (PLATFORM, UNREACHED, UNATTRIBUTED, UNPARSED) |
| `result/shares.*` | Allocation details (how much of each method and file went to which feature or bucket) |
| `result/reconciliation.json` | Result of the total check (OK / NG and the differences) (always written, whatever `--format` says) |
| `result/result.json` | All of the above in one JSON file (when `--format` includes `json`) |
| `intermediate/` | Intermediate data (JSON Lines) (always written, whatever `--format` says), read again by `report`; `run.json` holds the settings used and where each value came from, `diagnostics.jsonl` the diagnostics |

`report.md` has six sections: reconciliation, size by feature, platform and common code,
unreached/unattributed/unparsed, items to review (unresolved calls, files that could not be parsed and so on),
and method (settings, ruleset version and tool version used).

- Values are computed as exact fractions and the totals are checked with the exact values. The display is rounded
  half up to two decimal places, so the displayed sum can differ slightly from the grand total; the report notes the
  difference.
- CSV files are UTF-8 (no BOM), LF, quoted as in RFC 4180. Values that a spreadsheet could read as a formula are
  prefixed with `'`.
- Standard output shows the progress (one line per phase) and a summary; standard error shows errors
  (what, where, why and how to fix).

> The output and the intermediate data contain file paths and source fragments of call expressions. You are
> responsible for where they are stored and who they are shared with.

### Exit codes

| Code | Meaning |
|---|---|
| 0 | Finished normally |
| 1 | Input error (options, definition files, configuration file or intermediate data are wrong, the output already exists, and so on) |
| 2 | The totals did not reconcile (the results are still written) |
| 3 | Unexpected internal error |

### Sample (the tool measuring itself)

[`samples/self-analysis/`](samples/self-analysis/) contains the configuration, the definition files and the output
(`report.md`, `result/`, `intermediate/`) of measuring this tool's own sources, with its three commands as the
features. How to run the measurement again and how to read the results are described in
[`samples/self-analysis/README.md`](samples/self-analysis/README.md) (in Japanese).

## Known limitations

- **Call resolution**
  - Calls whose receiver type is `Object` (including unbounded type variables) are not expanded to overriding methods
    in the sources (`toString`, `equals`, `hashCode` and so on). An override that is only called through `Object` is
    therefore unreached (it does not appear as unresolved or in the diagnostics).
  - JDK types are resolved with the API of the running JDK 25. Even when the analyzed project targets an older Java
    version, calls are treated as calls to the JDK 25 methods.
  - The built-in resolution does not handle widening primitive conversions (such as `int` to `long`) and reports them
    as ambiguous (AMBIGUOUS). `Type::new` does not select variable-arity constructors.
  - No call is linked from the body type of an enum constant to the static initializer of the enum.
- **Local enums**: the parser (JavaParser 3.28.2) does not accept an enum declared inside a method (a local enum,
  allowed since Java 16). Such a file cannot be parsed and all of its lines go to the unparsed (UNPARSED) bucket (the
  reason appears as `parseFailureReason` in `intermediate/files.jsonl` and in the review section of the report).
  Local classes and records are parsed.
- **Module detection**: Maven and Gradle are not run; modules are detected by reading files only. For Gradle, only
  the string values written in `include(...)` / `include '...'` are picked up. Changing `projectDir`, includes built
  with variables or loops, and `includeFlat` are not picked up; the tool warns about them and continues with the
  modules it found. Use `--module` if needed.
- **Entry point candidates (suggest-entrypoints)**: the tool picks up methods with request mappings in controllers,
  methods with `@EventListener`, `@TransactionalEventListener`, `@Scheduled` or `@Schedules`, and `run` of classes
  implementing `CommandLineRunner` or `ApplicationRunner` (composed annotations in the sources are followed).
  Request mappings on interface methods, runners returned as lambdas from `@Bean` methods, and methods in files
  that could not be parsed are not picked up. Write other entry points (such as message listeners) in the definition
  file by hand.
- **Writing the template**: on file systems where hard links cannot be created, the template is written directly to
  the output path (an existing file is still never overwritten). Only if the process is killed during that write can
  a partially written file remain.
- **Language**: `--lang en` switches the report and the terminal output to English, but the `--help` text and the
  messages for input errors, argument errors and internal errors are in Japanese only.
- **Differences from cloc**: a lone CR (`\r`) is counted as a line terminator, as the Java language specification
  says. cloc does not treat a lone CR as a line terminator, so line counts differ for files that use only CR or mix
  CR with other line terminators.
- **Displayed values**: values in error messages (such as paths) are cut at 200 characters, so a reason that contains
  a long path may lose its end.
- **Empty YAML values**: an empty value such as `key:` is read as an empty string, not as "no value" (this may
  result in a format error).

## Release procedure (for maintainers)

1. Check that the CI of `main` passes on all three OSes.
2. Commit to `main` the change that sets `version` in `build.gradle.kts` to the release version.
3. Run `git tag v<version>` and `git push origin v<version>`. Tag a commit that is on the history of `main`.
4. The release workflow (`.github/workflows/release.yml`) checks the tag and the version, runs `./gradlew check` on
   the three OSes, builds the JAR and its SHA-256 file, and attaches them to a draft release.
5. Open the draft, download the attached JAR, check it with `sha256sum -c` and `java -jar ... --version`, write the
   release notes (changes, required Java version, how to verify the SHA-256) and publish it.
6. After a release, leave `version` at the released version. When the next change starts, raise it directly to the version
   that will ship that change (for example `0.1.5` for a patch). The `-SNAPSHOT` suffix is not used.

- A published tag or version is never reused. Problems are fixed in a new patch version. Users can go back by using
  the JAR of the previous version.
- If the `draft` job of the workflow fails midway and leaves a draft with missing assets, delete that (unpublished)
  draft on GitHub or with `gh release delete <tag> --yes`, then re-run the job.

## License

Released under the [Apache License 2.0](LICENSE). Copyright 2026 agwlvssainokuni.

The libraries bundled in the executable JAR (Apache-2.0, EPL-2.0 and MIT) are listed in [NOTICE](NOTICE) with their
names, versions, chosen licenses and source locations. Inside the JAR they are in `META-INF/LICENSE`,
`META-INF/NOTICE`, the license texts `META-INF/licenses/<license>.txt`, and the notice files found in each library's
JAR under `META-INF/licenses/<group>/<artifact>/`.
