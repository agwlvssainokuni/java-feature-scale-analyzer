# 6. Input Formats

[Contents](00-README.md)

This chapter defines the shape of the files the user passes to fsa: the entry point definition (`--entrypoints`), the platform definition (`--platform`), the config file (`--config`), the dependency JARs (`--classpath`), and the glob used by excludes and the platform definition. The options themselves and how values are decided are defined in [Command Line](05-cli.md), and how the analysed sources and build definitions are read in [Project Scanning and Line Measurement](07-scan-and-measure.md).

The item names and shape (schema) of the definition files and the config file are fixed as an external contract, and their version is given by `schemaVersion` (6.8).

## 6.1 Common reading rules for definition and config files

The entry point definition, the platform definition and the config file are read by the same machinery (`InputText` reads the text, `SafeDocuments` builds the tree). They are treated as untrusted input, read only into the fixed shape of their items, and never instantiate arbitrary types.

| Rule | Detail |
|---|---|
| File | Must be a regular file. Symbolic links are followed, but a directory, named pipe or device as the target is an error. A missing file or an unreadable file (no permission and so on) is an error |
| Size | Up to 10 MB (10,485,760 bytes). The file size attribute is not trusted; fsa counts while reading in 64 KB chunks, and stops reading with an error as soon as 10 MB is exceeded |
| Encoding | UTF-8 only, read strictly; a leading BOM is skipped. If there are undecodable bytes, it is an error showing the line of the first one |
| Format | Decided by extension: `.yaml` and `.yml` are YAML, `.json` is JSON, `.csv` is CSV (case-insensitive). The formats each file accepts are defined in its section; other extensions are errors |
| Forbidden in YAML | Tags (`!`, `!!`), anchors (`&`), aliases (`*`), merge keys (`<<`), and a second or later document (a document after `---` and so on). Each is an error with its line. Because aliases are not allowed, expansion blow-up through aliases (billion laughs) cannot happen |
| Duplicate keys | The same key twice in one mapping is an error (YAML and JSON) |
| Nesting | Up to 64 levels (the root mapping or list counts as 1). Deeper nesting is an error |
| Value length | A single string value is also limited to 10 MB (large enough for a 10 MB text) |
| Types | Values are only strings, numbers, booleans, null, lists and mappings. Polymorphic typing (Jackson's default typing, `@JsonTypeInfo`) is not used. Value types (records) are built from the tree by fsa's own code |
| Empty value | A YAML `key:` with no value is read as an empty string, not as "no value". `key: null` and `key: ~` are null |
| Unknown items | A key not in the item table is an error (so that typos are noticed). The fix lists the keys that can be written |

**Reading steps**: YAML and JSON are read in the following three steps, collecting errors.

1. **Tokens**: read the tokens to the end and check tags, anchors, aliases, a second document and nesting depth. For YAML, each token event (scalar, start of a list or mapping, alias, document start) is checked one by one, so that anchors on values and tags on keys are not missed either.
2. **Tree**: fsa's own code builds a tree that remembers positions (line and column), and checks duplicate keys and merge keys. Keys are compared as name strings; keys that match no allowed key become unknown-item errors in step 3.
3. **Items**: the tree is checked against the item tables (6.2, 6.4, 6.5) item by item, collecting errors.

- When the tokens cannot be read (a YAML or JSON syntax error), reading stops at that point, and the errors found so far are shown together with that syntax error (with its line). Reading also stops at that point when the nesting is too deep or a value is too long.
- Errors are collected without stopping and sorted by line within the file (errors without a line first). At most 20 are shown ([5.6](05-cli.md), [5.9](05-cli.md)).
- The fix for a syntax error is `YAML の書き方（字下げ・コロン・ハイフン・引用符）を確かめてください。` ("check the YAML syntax (indentation, colons, hyphens, quotes)") for YAML, and `JSON の書き方（括弧・カンマ・引用符）を確かめてください。` ("check the JSON syntax (brackets, commas, quotes)") for JSON.

CSV is read into rows and columns with the RFC 4180 quoting rules (6.4). The same size and encoding rules apply to CSV.

Build definitions (`pom.xml`, `settings.gradle(.kts)`) follow the same file and size rules (up to 10 MB, counted while reading). Their encoding handling is defined in [chapter 7](07-scan-and-measure.md). The analysed `.java` files have no size limit.

## 6.2 Entry point definition (YAML, JSON)

For each feature, the definition gives a feature ID (`featureId`) and one or more entry point methods. It can be written in YAML or JSON, with the same item structure. The extension is `.yaml`, `.yml` or `.json`; other extensions (including `.csv`) are errors (fix: `エントリポイント定義は YAML（.yaml・.yml）か JSON（.json）で書き、その拡張子を付けてください。`, "write the entry point definition in YAML (.yaml, .yml) or JSON (.json) with that extension").

```yaml
schemaVersion: "1.0"            # optional; must be 1.x
features:                       # required; one or more
  - featureId: ORDER_PLACE      # required; letters, digits, _ and - (1-64 characters); unique in the file
    description: Place an order # optional (string or null)
    entrypoints:                # required; one or more
      - method: cherry.app.order.OrderController#place(cherry.app.order.OrderForm)
      - method: cherry.app.order.OrderBatch#run     # without parameters: all overloads of that name
```

| Item | Type | Required | Rule |
|---|---|---|---|
| (root) | mapping | yes | Only `schemaVersion` and `features` can be written. An empty document is an error |
| `schemaVersion` | string or number | no | `1.0` when omitted. An error unless it matches the regex `1(\.[0-9]+)*` (6.8) |
| `features` | list | yes | Empty is an error |
| `features[i]` | mapping | — | Keys that can be written: `featureId`, `description`, `entrypoints` |
| `featureId` | string | yes | `[A-Za-z0-9_-]{1,64}`. Unique in the file (duplicates are an error). A value that looks like a number is quoted to make it a string |
| `description` | string or null | no | The description of the feature. An empty value (`description:`) is an empty string |
| `entrypoints` | list | yes | Empty is an error |
| `entrypoints[j]` | mapping | — | Only `method` can be written |
| `method` | string | yes | The method specification (6.3). The same specification twice in one feature is an error |

- A feature may have several entry points, and one entry point may be given to several features (features and entry points are many-to-many). Writing the same `method` in different features is not an error.
- A feature with an error is not included in the results. If there is even one error, the whole file is an input error.
- When no method in the analysed project matches an entry point written in the definition, it is not an error: the warning `ENTRYPOINT_NOT_FOUND` is recorded and the analysis of the feature's other entry points and of the other features continues. A one-line warning is also written to standard error ([5.9](05-cli.md)). Matching of entry points is defined in [Reachability](10-reach.md).

## 6.3 Method specification syntax (selectors)

`method` of the entry point definition and the method-granularity rules of the platform definition (6.4) use the same method specification (selector; `MethodSelector`). The canonical form of method signatures is defined in [Structure and Method Signatures](08-signatures.md).

| Form | What it points to |
|---|---|
| `FQCN of the type#methodName(paramType,...)` | The one method whose parameter type list matches exactly. `()` is only the one with no parameters |
| `FQCN of the type#methodName` | All overloads of that name |

- Exactly one `#`, not first or last. Parentheses must be balanced.
- No whitespace.
- A constructor is written with the method name `<init>` (e.g. `a.b.C#<init>(int)`).
- The declaring type is an FQCN containing `.`. Types in the unnamed package cannot be specified.
- Nested types are separated with `$` (e.g. `cherry.app.Outer$Inner#run`). A nested type written with `.` (`cherry.app.Outer.Inner#run`) passes the syntax check but matches no method and produces the `ENTRYPOINT_NOT_FOUND` warning. The warning text shows how to write it with `$`.
- Parameter types are FQCNs or primitives (`boolean`, `byte`, `char`, `short`, `int`, `long`, `float`, `double`), with `[]` for arrays (e.g. `java.lang.String[]`, `int[][]`). Type arguments are written erased (e.g. `java.util.List`).
- Selectors are matched against methods in one place (`MethodSelector.matches(MethodSignature)`). The declaring type and the name must match; a specification without parameters matches regardless of the parameters, and a specification with parameters matches only when the parameter type list matches.

Common mistakes are input errors with a fix.

| Mistake | Fix (Japanese only) |
|---|---|
| Contains type arguments (`<...>`), except `#<init>` | 型引数を消して書いてください（例：java.util.List<java.lang.String> は java.util.List）。 ("Write it without type arguments (for example java.util.List<java.lang.String> becomes java.util.List).") |
| Varargs (`...`) | 可変長の引数は配列の [] で書いてください（例：java.lang.String... は java.lang.String[]）。 ("Write varargs as an array with [] (for example java.lang.String... becomes java.lang.String[]).") |
| The declaring type has no `.` | 型はパッケージを含めた FQCN で書いてください（無名のパッケージの型は指定できません）。 ("Write the type as an FQCN including the package (types in the unnamed package cannot be specified).") |
| A non-primitive parameter type has no `.` (such as `String`) | 引数の型は FQCN で書いてください（例：String は java.lang.String）。基本型（int など）はそのまま書けます。 ("Write parameter types as FQCNs (for example String becomes java.lang.String). Primitives (int and so on) can be written as they are.") |
| Contains whitespace | 空白を入れずに書いてください。 ("Write it without whitespace.") |
| Other syntax errors (no `#`, unbalanced parentheses and so on) | 「型の FQCN#メソッド名(引数の型,...)」か「型の FQCN#メソッド名」の形で書いてください（例：cherry.app.order.OrderController#place(java.lang.String,int)）。 ("Write it in the form \"FQCN of the type#methodName(paramType,...)\" or \"FQCN of the type#methodName\" (for example cherry.app.order.OrderController#place(java.lang.String,int)).") |

## 6.4 Platform definition (YAML, JSON, CSV)

The definition lists what goes to the platform bucket, at the granularity of files (glob), classes (FQCN, package, suffix, annotation) and methods (selector), mixed in one file. It can be written in YAML, JSON or CSV; the same content in any format gives the same list of rules (with the same `id`s) and the same results. The extension is `.yaml`, `.yml`, `.json` or `.csv`; other extensions are errors (fix: `基盤コード定義は YAML（.yaml・.yml）・JSON（.json）・CSV（.csv）のどれかで書き、その拡張子を付けてください。`, "write the platform definition in YAML (.yaml, .yml), JSON (.json) or CSV (.csv) with that extension").

A rule is expressed as a pair of granularity (`granularity`) and matching method (`matchBy`), and only the following six pairs exist.

| Granularity | Matching method | YAML/JSON form |
|---|---|---|
| `FILE` | `GLOB` | `file: <glob>` |
| `CLASS` | `FQCN` | `class: { fqcn: <FQCN> }` |
| `CLASS` | `PACKAGE` | `class: { package: <package> }` |
| `CLASS` | `SUFFIX` | `class: { suffix: <suffix> }` |
| `CLASS` | `ANNOTATION` | `class: { annotation: <FQCN of the annotation> }` |
| `METHOD` | `SIGNATURE` | `method: <selector>` |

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
| (root) | mapping | yes | Keys that can be written: `schemaVersion`, `rules`. An empty document is an error |
| `schemaVersion` | string or number | no | As in 6.2 |
| `rules` | list | yes | May be empty |
| `rules[i]` | mapping | — | Keys that can be written: `id`, `file`, `class`, `method`. Exactly one of `file`, `class` and `method` is written (none, or two or more, is an error; to match two things, split them into separate rules) |
| `id` | string or null | no | The rule ID (rules below) |
| `file` | string | — | Glob (6.7) |
| `class` | mapping | — | Exactly one of `package`, `fqcn`, `suffix` and `annotation` (none, two or more, or any other key is an error). The value is a string |
| `method` | string | — | Selector (6.3) |

**CSV**

```csv
id,granularity,matchBy,pattern
common-util,FILE,GLOB,**/common/**/*.java
,CLASS,SUFFIX,Util
,METHOD,SIGNATURE,"cherry.app.order.OrderService#audit(java.lang.String)"
```

- Read with the RFC 4180 quoting rules (including commas, line breaks and `""` inside double-quoted values). A trailing comma is an error.
- Rows whose columns are all empty are skipped. The first non-empty row is the header, and it must be exactly `id,granularity,matchBy,pattern` (otherwise it is an error and the later rows are not read). An empty file is also an error.
- Every row after the header has exactly 4 columns.
- `granularity` and `matchBy` are written in upper case, and the pair must be one of the six in the table above.
- An empty `id` column means the id is omitted.

**Rule IDs**

- The id is optional. When written, it is 1 to 64 characters of letters, digits, `_` and `-` (`[A-Za-z0-9_-]{1,64}`).
- When omitted (not written or null in YAML and JSON, empty in CSV), `rule-<number>` is assigned from the position in the list of rules. The number is the 1-based position of the rule, not the line number in the file: for YAML and JSON the position within `rules`, for CSV the position among the non-empty rows after the header. Rules with errors also count toward positions. This way, the same content gives the same ids in any of the three formats.
- Ids are unique within the file, and duplicates, including generated ids, are an error (e.g. writing `id: rule-1` on the second rule while omitting the id of the first is a duplicate).

**Pattern shapes**: the value shape is checked per matching method, and a mismatch is an error with a fix.

| Matching method | Shape |
|---|---|
| `GLOB` | Glob of 6.7 (the same syntax as the exclude glob) |
| `FQCN` | Java identifiers separated by `.`, containing at least one `.` (not first). Nested types are separated with `$` (e.g. `cherry.app.Outer$Inner`) |
| `ANNOTATION` | Same as `FQCN`. A simple name (such as `Configuration`) is not allowed |
| `PACKAGE` | Java identifiers separated by `.` (one segment allowed). No `$` |
| `SUFFIX` | Non-empty, only characters valid in a Java identifier |
| `SIGNATURE` | Selector (6.3) |

**Line numbers**: each rule records the line of the file where it starts (for YAML and JSON the line where its mapping starts, for CSV that row), used in the platform section of the report and in error displays.

**Matching semantics**: the order of the rules matters. When several rules match one target, file-granularity rules are checked first, and the first matching one in written order counts. `class: { annotation: ... }` compares the annotations placed directly on the class by FQCN. The details of matching are defined in [Allocation and Reconciliation](11-allocation.md).

## 6.5 Config file (`fsa.yaml`)

The same settings as the command arguments are written in a file and passed (`fsa analyze --config ./fsa.yaml`). The example name is `fsa.yaml`. It is written in YAML (`.yaml`, `.yml`) or JSON (`.json`), and the format is decided by the extension (case-insensitive). Like the entry point definition and the platform definition, both YAML and JSON are accepted; `.csv` and unknown extensions are errors. The fix for an extension error is `設定ファイルは YAML（.yaml・.yml）か JSON（.json）で書き、その拡張子を付けてください。` ("write the config file in YAML (.yaml, .yml) or JSON (.json) with that extension"). The notation of the accepted formats, "YAML / JSON", is the same in error texts, the `--config` description and the README.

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

| Key | Type | Corresponding argument |
|---|---|---|
| `schemaVersion` | string or number | none. Must match `1(\.[0-9]+)*` (6.8). The value is not used otherwise |
| `projectRoot` | string (path) | `--project-root` |
| `entrypoints` | string (path) | `--entrypoints` |
| `platform` | string (path) | `--platform` |
| `outputDir` | string (path) | `--output-dir` |
| `format` | list of strings | `--format` |
| `allocation` | string | `--allocation` |
| `rulesetVersion` | string or number (`1.0` may be written unquoted) | `--ruleset-version` |
| `lang` | string | `--lang` |
| `includeTests` | boolean | `--include-tests` |
| `modules` | list of strings | `--module` |
| `excludeModules` | list of strings | `--exclude-module` |
| `exclude` | list of strings | `--exclude` |
| `classpath` | list of strings (paths) | `--classpath` |

- A key is the option name without `--`, in lowerCamelCase ([5.5](05-cli.md)). `config` and `--output` of `suggest-entrypoints` are not keys.
- The root must be a mapping (otherwise an error). An empty document is treated as if nothing was written.
- An unknown key is an error, and the fix lists the keys that can be written.
- A value of the wrong type is an error, and the fix shows the type to write (e.g. `includeTests には true か false を書いてください。`, "write true or false for includeTests", and `format には文字列の並びを書いてください（例：format: [a, b]）。`, "write a list of strings for format (for example format: [a, b])"). Every list element must be a string.
- A key whose value is null (`key: null`, `key: ~`) is treated as not written. An empty value (`key:`) is an empty string, which is an error for a path key.
- Paths are resolved from the directory of the config file ([5.5](05-cli.md)).
- The meaning of values (the name of `allocation`, the values of `format` and so on) is checked with the same rules as arguments ([5.5](05-cli.md)).
- The safety rules for reading are the same as for the definition files (6.1).

## 6.6 Dependency JARs (classpath)

This specifies the dependency JARs used for type resolution. Dependency JARs are used for type resolution only when specified. Without them, resolution uses only the analysed sources and the JDK ([Call Graph](09-call-graph.md)).

**How to specify**

- Both JAR files and directories holding JARs can be specified.
- As an argument (`--classpath`), one value lists paths separated by the OS path separator (`;` on Windows, `:` elsewhere), and empty items are skipped. The option may also be repeated.
- In the config file (`classpath`), it is written as a list of strings.
- Directories may be outside the project root.

**Expansion** (in the settings stage; [5.6](05-cli.md))

1. Make each element of the list absolute ([5.5](05-cli.md)).
2. For a directory, take the regular files directly inside whose names end with `.jar` (case-insensitive), sorted by name in lexicographic order. Subdirectories are not visited.
   - A symbolic link directly inside whose real path points outside that directory is not read, and the warning `CLASSPATH_ENTRY_SKIPPED` is recorded.
   - A directory with no JAR, or one whose listing cannot be read, records the warning `CLASSPATH_EMPTY_DIRECTORY` and processing continues.
3. For a regular file, its name must end with `.jar`. Otherwise it is an error (fix: `名前が .jar で終わるファイルか、JAR を置いたディレクトリを指定してください。`, "specify a file whose name ends with .jar, or a directory holding JARs").
4. A path that does not exist is an error.
5. JARs with the same real path are kept only once (the first).
6. If the expansion gives more than 1,000 JARs, or the total file size exceeds 4 GB (4,294,967,296 bytes), it is an error (fix: `型の解決に要る JAR だけを指定してください。`, "specify only the JARs needed for type resolution").

The expanded list (absolute paths) is recorded as `classpath` of the settings actually used.

**Check before use** (in the call-graph stage): before each JAR is handed to type resolution, it is opened one by one as a zip file, and if any of the following holds, it is not used; the warning `CLASSPATH_ENTRY_SKIPPED` is recorded and processing continues.

- More than 100,000 entries.
- One entry expanding to more than 64 MB.
- Entries expanding to more than 1 GB in total.
- It cannot be read as a JAR (a corrupt zip, not a JAR, no permission and so on).

Expanded sizes are not taken from the values written in the central directory; they are counted as the bytes actually read from each entry, and reading stops as soon as a limit is exceeded. An overlapping zip bomb is also stopped by the total.

**How JARs are read**

- JARs are read only as class-file bytes and never loaded into a class loader (no code is run).
- `Class-Path` entries in the JAR manifest are not followed.
- A corrupt class file is treated as a class that cannot be resolved.
- When classes with the same FQCN are in several JARs, the one in the first JAR in the list is used.

## 6.7 Glob syntax

Excludes (`--exclude`, `exclude` in the config file, and the default excludes) and the file-granularity rules of the platform definition (`FILE` / `GLOB`) use the same glob (`Glob`). A glob is matched against the whole path relative to the project root (`/` separators).

| Syntax | Meaning |
|---|---|
| `**` | Zero or more directories. Can be written only as one whole segment between separators |
| `*` | Zero or more characters not including `/` |
| `?` | One character other than `/` |
| other characters | Themselves |

- `[`, `]`, `{`, `}` and `\` cannot be used; writing them is an error.
- Empty segments (`a//b`, a leading or trailing `/`), `**` as part of a segment (e.g. `a**`) and an empty pattern are also errors.
- Matching is case-sensitive on every OS. So that the behaviour does not change by OS, the JDK `PathMatcher` is not used; fsa converts globs into regular expressions itself.
- A directory is matched by its relative path (without a trailing `/`). Example: `**/build/**` matches `build`, `a/build` and `a/build/x/Y.java`.

How excludes are applied (how directories are left out) is defined in [chapter 7](07-scan-and-measure.md).

## 6.8 Format version (schemaVersion)

- The entry point definition, the platform definition and the config file have an optional `schemaVersion` at the root. It is `1.0` when omitted.
- The tool reads only 1.x versions, and `schemaVersion` must match the regex `1(\.[0-9]+)*`. It may be a string (`"1.0"`) or a number (`1.0`). Otherwise it is an error (fix: `schemaVersion を "1.0" にするか、省いてください。`, "set schemaVersion to \"1.0\" or omit it").
- An incompatible change raises the major number (the tool reads only versions whose major number is 1).
- The definition files and the config file treat unknown items as errors (6.1). The intermediate data ([chapter 12](12-outputs.md)), by contrast, skips unknown items.
