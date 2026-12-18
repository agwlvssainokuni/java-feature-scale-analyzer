# 4. Glossary

[Contents](00-README.md)

The text uses the terms in the meanings given in this chapter. Item names and enum values are written in the English spelling that appears in the output.

## 4.1 Inputs and targets

| Term | Meaning | Detailed rules |
|---|---|---|
| Project root | The directory of the project to analyse, given with `--project-root`. Every file path is written relative to it (with `/` separators) | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Module | A directory found in the build definitions (`<modules>` in `pom.xml`, `include` in `settings.gradle(.kts)`). Its name (`modulePath`) is the path relative to the project root (`/` separators, no trailing `/`); the root itself is `.`. Upper and lower case are distinguished as written | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Test code | Code whose path relative to the module directory starts with `src/<name>/`, where `<name>` starts with `test` or ends with `Test` (for example `src/test`, `src/testFixtures`, `src/integrationTest`). Not counted by default | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Dependency JAR (classpath) | A JAR the user specifies for type resolution. It is read only when specified, and only as bytes; its classes are never loaded | [Input Formats](06-inputs.md) |
| Feature | One unit written in the entry point definition, identified by `featureId` | [Input Formats](06-inputs.md) |
| Entry point | The place where the processing of a feature starts (the entrance of a screen or an API, a batch job, receiving an event and so on). The entry point definition specifies the entry point methods with selectors. A feature has one or more | [Input Formats](06-inputs.md) |
| Selector | `FQCN of the type#methodName(paramType,...)`, or `FQCN of the type#methodName` without the parameters (all overloads of that name). The declaring type must be an FQCN containing `.` (types in the unnamed package cannot be specified) | [Input Formats](06-inputs.md) |
| Entry point method | A source method that matches a selector of the entry point definition. It is at reach distance 0 for that feature | [Reachability](10-reach.md) |
| Entry point definition | The file that lists the features and the selectors of their entry point methods (YAML, JSON) | [Input Formats](06-inputs.md) |
| Platform definition | The file that lists, as rules at file, class and method granularity, the code that goes to the platform bucket instead of being allocated to features (YAML, JSON, CSV) | [Input Formats](06-inputs.md) |
| Config file | A file that holds option values together (such as `fsa.yaml`; YAML, JSON) | [Input Formats](06-inputs.md) |
| Value source (`sourceOfEachValue`) | Where each setting value came from: `argument` (command-line argument), `config` (config file), `default` (default value) or `sourceRun` (the value of the source run in `report`) | [Command Line](05-cli.md) |
| Ruleset version | A user-chosen name for the version of the rules (`--ruleset-version`). It does not affect any calculation and is recorded in the output | [Command Line](05-cli.md) |
| Fixture | A small sample project prepared for tests | [Development Practices and Testing](19-development.md) |
| cloc | An existing tool that counts code, comment and blank lines per file. fsa compares its line classification against it | [Project Scanning and Line Measurement](07-scan-and-measure.md) |

## 4.2 Line measurement

| Term | Meaning | Detailed rules |
|---|---|---|
| Line class | One of `CODE`, `COMMENT` and `BLANK` | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Method range | The range of lines that belong to a method, including the lines of its annotations | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Owner | Among the methods whose range contains a line, the one with the earliest start line (and, on a tie, the earliest start column) | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Line attribution | Where each line belongs: in-method (`inMethod`: the owner method), out-of-method (`outsideMethod`: a line outside every method range that belongs to code) or unattributed (`unattributed`) | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Unattributed | A comment or blank line with no code line after it (at the end of a file, after the last code line). In allocation it goes to the `UNATTRIBUTED` bucket | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Six categories | The set of code, comment and blank line counts for in-method (`inMethod`) and for out-of-method (`outsideMethod`) | [Project Scanning and Line Measurement](07-scan-and-measure.md) |
| Unparsed | A file that could not be parsed. All its lines are out-of-method, and in allocation they go to the `UNPARSED` bucket. The reason is written in `parseFailureReason` | [Project Scanning and Line Measurement](07-scan-and-measure.md) |

## 4.3 Structure and signatures

| Term | Meaning | Detailed rules |
|---|---|---|
| Signature | The canonical form of a method, `declaringType#name(type1,type2)` | [Structure and Method Signatures](08-signatures.md) |
| Local type | A type that is not among the types recorded by structure analysis: a type that is itself, or is enclosed by, a class, record or enum declaration inside a method (`LocalClassDeclarationStmt`, `LocalRecordDeclarationStmt`, `LocalEnumDeclarationStmt`). Calls inside it are treated as calls of the enclosing method | [Structure and Method Signatures](08-signatures.md), [Call Graph](09-call-graph.md) |
| Subtype | A named type in the sources that extends or implements the type, directly or indirectly (anonymous and local classes excluded) | [Call Graph](09-call-graph.md) |
| Compact constructor | A record constructor of the form `R(...) { ... }` (`CompactConstructorDeclaration`). Its signature is `R#<init>(componentType,...)` | [Structure and Method Signatures](08-signatures.md) |
| Implicit canonical constructor | The canonical constructor (`CanonicalRecordConstructor`) that JavaParser adds to a record in place of the compact constructor; it has no source position (`toAst()` is empty). When call resolution decides on it, the call is bound to the written compact constructor | [Call Graph](09-call-graph.md) |
| Synthetic method | A method that is not written in the source but is placed in the graph. Three kinds: the default constructor `X#<init>()`, the canonical constructor of a record `X#<init>(componentType,...)` and the static initialiser `X#<clinit>()`. It has no lines | [Structure and Method Signatures](08-signatures.md) |
| Abstract method (source method without a body) | An ordinary method that has no body and is neither static nor native. Includes the abstract methods of interfaces, of abstract classes and of enums with abstract methods; excludes the elements of annotation types | [Call Graph](09-call-graph.md) |
| Spring component mark | An annotation that makes a type count as a Spring component: the 9 standard ones and the annotation types in the sources that carry one of them (transitively) | [Structure and Method Signatures](08-signatures.md) |
| Implicit role (`implicitRole`) | The role of a method: `ENTRY_POINT`, `INJECT_CONSTRUCTOR`, `GETTER_SETTER` or `NORMAL`. Used by implicit links | [Structure and Method Signatures](08-signatures.md) |

## 4.4 Calls and reachability

| Term | Meaning | Detailed rules |
|---|---|---|
| Call site | One call expression in the source (or one implicit call) from a source method (synthetic ones included) to a source method (synthetic ones included). Identified by `<relativePath>:<line>:<column>` | [Call Graph](09-call-graph.md) |
| Implicit `close()` (`IMPLICIT_CLOSE`) | The no-argument `close()` called at the end of the block for each resource of a try-with-resources statement. Treated as one kind of call expression | [Call Graph](09-call-graph.md) |
| Static call count | The number of call expressions (call sites) in the source, not the number of calls at run time | [Reachability](10-reach.md) |
| External call | A call whose callee is decided to be a JDK or dependency-JAR method, or an implicit member of a source type (a record component accessor, `values()` of an enum and so on). It is only counted; it is not used for reachability and is not unresolved | [Call Graph](09-call-graph.md) |
| Unresolved call | A call expression whose callee could not be decided. Recorded with a reason; not used for reachability | [Call Graph](09-call-graph.md) |
| Extension point (`CallEdgeContributor`) | The point where components that add edges to the call graph can be plugged in. The production configuration registers none | [Call Graph](09-call-graph.md) |
| Reach | Arriving at a method by following call sites from the entry point methods of a feature. Recorded per pair of feature and method | [Reachability](10-reach.md) |
| Reach kind (`ReachKind`) | `ENTRY_POINT` (entry point method), `DIRECT` (reached by following calls) or `IMPLICIT_CLASS_FALLBACK` (implicit link) | [Reachability](10-reach.md) |
| Implicit link | Linking getters, setters and injection constructors, which are called by frameworks and so have no caller in the source, to the features that reached another method of the same class | [Reachability](10-reach.md) |
| Unreached | Lines of methods that no feature reaches. In allocation they go to the `UNREACHED` bucket | [Allocation and Reconciliation](11-allocation.md) |

## 4.5 Allocation and results

| Term | Meaning | Detailed rules |
|---|---|---|
| Allocation | Splitting the lines of code shared by several features among those features with the chosen mode | [Allocation and Reconciliation](11-allocation.md) |
| Allocation mode | `EQUAL_REACH` (split equally by the number of features that reach the code) or `CALL_COUNT` (split by the ratio of the call counts from each feature) | [Allocation and Reconciliation](11-allocation.md) |
| Platform bucket (`PLATFORM`) | Lines that match a rule of the platform definition. They are not allocated to any feature and are counted separately as platform and common code | [Allocation and Reconciliation](11-allocation.md) |
| Unreached and unattributed buckets | Code that no feature uses, or whose place cannot be decided. It is not discarded but counted separately, in the three buckets `UNREACHED`, `UNATTRIBUTED` and `UNPARSED` | [Allocation and Reconciliation](11-allocation.md) |
| Bucket | A target other than a feature: `PLATFORM` (platform and common), `UNREACHED`, `UNATTRIBUTED` or `UNPARSED` | [Allocation and Reconciliation](11-allocation.md) |
| Allocation target | Where lines go: either `FEATURE` (with a `featureId`) or `BUCKET` (with a bucket) | [Allocation and Reconciliation](11-allocation.md) |
| Share | One record of "how many lines of which range of which file (and method) went to which target" | [Outputs](12-outputs.md) |
| Share kind (`shareKind`) | The kind of a share that goes to a feature: `DIRECT` (reached directly), `ALLOCATED` (received through allocation) or `IMPLICIT` (implicit link). `null` for shares that go to a bucket | [Allocation and Reconciliation](11-allocation.md) |
| Line scope (`lineScope`) | The range of lines of a share: `IN_METHOD` (in a method), `OUTSIDE_METHOD` (outside methods), `UNATTRIBUTED` (unattributed) or `WHOLE_FILE` (the whole file: unparsed files and file-granularity platform rules) | [Outputs](12-outputs.md) |
| Exact value | An allocated value held as a fraction. Totals and the reconciliation check use these values | [Allocation and Reconciliation](11-allocation.md) |
| Reconciliation | Checking, for each of code, comment and blank, that "sum of the features + 4 buckets = grand total" holds with exact values (OK or NG) | [Allocation and Reconciliation](11-allocation.md) |
| Display difference | The difference between the sum of the values rounded for display and the grand total. Not used for the reconciliation check | [Allocation and Reconciliation](11-allocation.md) |

## 4.6 Runs and outputs

| Term | Meaning | Detailed rules |
|---|---|---|
| Run | One execution of `analyze` or `report`. It has a run ID and a run directory | [Outputs](12-outputs.md) |
| Run directory | The directory `<output directory>/<run ID>/` created under the output directory for each run. An existing one is never overwritten | [Outputs](12-outputs.md) |
| Intermediate data | The results of measurement and reachability analysis (`intermediate/*.jsonl` and `run.json`), which `report` reads back | [Outputs](12-outputs.md) |
| Format version (`schemaVersion`) | The version of the shape of the definition files, the config file and the intermediate data | [Outputs](12-outputs.md) |
| Diagnostic | A record of a recoverable problem. It is not raised as an exception but written to `intermediate/diagnostics.jsonl`. Severity is `WARNING` or `INFO` | [Diagnostics](15-diagnostics.md) |
| Input error | An error in the user's input (options, definition files, config file, intermediate data, output directory). fsa shows what, where, why and how to fix it, and ends with exit code 1 | [Command Line](05-cli.md) |
| Entry point candidate | A method that `suggest-entrypoints` picks up from annotations and the like. Its kind (`triggerKind`) is `REQUEST_MAPPING`, `EVENT_LISTENER`, `SCHEDULED` or `RUNNER` | [suggest-entrypoints](14-suggest-entrypoints.md) |
| Template | The entry point definition (YAML) listing the candidates that `suggest-entrypoints` writes. A person edits the provisional feature IDs and descriptions before use | [suggest-entrypoints](14-suggest-entrypoints.md) |
