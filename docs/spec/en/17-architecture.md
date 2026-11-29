# 17. Components and Design Decisions

[Contents](00-README.md)

This chapter defines how the inside of fsa is split into components and how the components connect. Externally visible behaviour is defined in chapters 5–15, non-functional requirements in [Non-Functional Requirements](16-non-functional.md), and the libraries and tools in [Technology Choices](18-tech-stack.md).

## 17.1 Principles

- Measurement (①), reachability analysis (②), allocation and aggregation (③), output formats and the CLI are loosely coupled components.
- All components live in one executable JAR, and every component interface is a synchronous call inside the same JVM. There is no API over the network.
- Components share only immutable value types (records, enums); they share no mutable state.
- What is read (the analysed repository, definition files, dependency JARs) is kept apart from what is written (the run directory, the template output). Nothing is written into the analysed directory.
- Only Cli knows which components to call and in what order (the analysis flow). Components do not call each other without going through Cli.
- Component boundaries and dependency directions are checked by an ArchUnit test (`cherry.fsa.ArchitectureRulesTest`) on every `./gradlew check` (17.5).

## 17.2 Component list

Each component has its own Java package. The package root is `cherry.fsa`.

| Package | Component | Responsibility |
|---|---|---|
| `cherry.fsa.core` | CoreModel | Immutable value types and exception types shared by all components. It holds no processing (rules). Equality, ordering and fraction arithmetic are defined here. Glob conversion (`Glob`), size-limited reading of untrusted input (`InputText`) and value processing before display (`DisplayText`) also live here |
| `cherry.fsa.cli` | Cli | Parsing subcommands and arguments, applying the settings precedence ([Command Line](05-cli.md)), assembling the order in which components are called, and showing progress, the summary, errors and the exit code. It holds no rules |
| `cherry.fsa.app` | Startup | The Spring Boot entry point, registering component implementations with Spring, the bridge to picocli, and passing the exit code on |
| `cherry.fsa.definition` | DefinitionLoader | Reading and validating the entry point definition and the platform definition, the many-to-many relation between features and entry points, and the platform rules ([Input Formats](06-inputs.md)) |
| `cherry.fsa.scan` | ProjectScanner | Detecting, selecting and excluding modules, listing target files and normalising paths ([Project Scanning and Line Measurement](07-scan-and-measure.md)) |
| `cherry.fsa.linecount` | LineClassifier | Per-line classification by a state machine without a syntax tree (cloc-compatible) and the file totals |
| `cherry.fsa.structure` | StructureAnalyzer | Parsing Java sources, method ranges and the six categories, attribution of comments and blank lines, deciding implicit roles, and collecting type information ([Structure and Method Signatures](08-signatures.md)). It receives the LineClassifier result and distributes it |
| `cherry.fsa.callgraph` | CallGraphBuilder | Resolving callees and recording call sites, recording unresolved calls, and the extension point that adds calls ([Call Graph](09-call-graph.md)) |
| `cherry.fsa.reach` | ReachabilityAnalyzer | Deciding reach per feature, implicit link, reach kinds, call counts, shortest paths, and unreached methods ([Reachability](10-reach.md)) |
| `cherry.fsa.allocation` | AllocationEngine | Applying the platform definition, applying the allocation mode, deciding reconciliation and the per-feature breakdown ([Allocation and Reconciliation](11-allocation.md)) |
| `cherry.fsa.run` | RunStore | Managing run IDs and run directories, defining the shape of the intermediate data and writing and reading it back, and building the allocation input from the intermediate data read back (17.6) |
| `cherry.fsa.report` | ReportWriter | Writing the allocation result and a summary of the intermediate data in each selected format. It handles the display rounding notes, neutralising formulas in csv, and processing values for md ([Outputs](12-outputs.md)) |
| `cherry.fsa.suggest` | EntrypointSuggester | Picking candidates from the StructureAnalyzer result (type and method annotations) and making a template of the entry point definition ([suggest-entrypoints](14-suggest-entrypoints.md)) |
| `cherry.fsa.messages` | Messages | Holding the texts of the terminal output and the md report in Japanese and English (17.7) |

### 17.2.1 What each component holds

The types each component exposes (public types) and the elements inside the component (package-private) are as follows.

| Package | Public types | Elements inside the component |
|---|---|---|
| `core` | `MethodSignature` (declaringType, name, parameterTypes), `MethodSelector`, `LineClass`, `LineCounts` (code, comment, blank), `SixBucketCounts` (inMethod, outsideMethod), `Fraction`, `FractionalCounts`, `Bucket`, `AllocationTarget` (either a feature or a bucket), `ImplicitRole`, `ReachKind`, `AllocationMode` (`EQUAL_REACH`, `CALL_COUNT`), `ShareKind` (`DIRECT`, `ALLOCATED`, `IMPLICIT`), `ParseStatus`, `Severity`, `Diagnostic`, `DiagnosticKind`, `AllocationInput`, `InputProblem`, the exceptions `FsaInputException`, `FsaSchemaMismatchException`, `FsaInternalException`, and the public classes `InputText`, `DisplayText`, `Glob` | none |
| `cli` | the commands `FsaCommand`, `AnalyzeCommand`, `ReportCommand`, `SuggestEntrypointsCommand`, `FsaCommandLine`, `ToolVersion`, `VerboseLogging` | `SettingsResolver`, `ConfigFileReader`, `ClasspathExpander`, `InputErrorPrinter`, `SummaryPrinter`, `ReportModels` |
| `app` | `FsaApplication` (the entry point) | `FsaConfiguration`, `FsaRunner`, `ExitCodeHolder` |
| `definition` | `DefinitionLoader`, `FeatureDefinition`, `PlatformRule`, `DocumentNode`, the public class `SafeDocuments` | `DefaultDefinitionLoader`, `EntrypointDefinitionReader`, `PlatformRuleReader`, `SignatureText`, `TreeChecks` |
| `scan` | `ProjectScanner`, `ScanRequest`, `ScanResult`, `Module`, `SourceFile` | `DefaultProjectScanner`, `ModuleResolver`, `MavenModuleReader`, `GradleSettingsReader` |
| `linecount` | `LineClassifier`, `FileLineProfile` | `StateMachineLineClassifier` |
| `structure` | `StructureAnalyzer`, `StructureResult`, `FileMeasurement`, `MethodUnit`, `TypeUnit`, the public class `ParsedSources` | `JavaParserStructureAnalyzer`, `MethodCollector`, `TypeCollector`, `TypeNameResolver`, `ImplicitRoles`, `NestingDepth`, `ParserThread` |
| `callgraph` | `CallGraphBuilder`, `CallEdgeContributor`, `CallGraph`, `CallSite`, `UnresolvedCall`, `ClasspathSpec` (the list of dependency JAR locations) | `SymbolSolverCallGraphBuilder`, `TypeResolution`, `SourceTypeSolver`, `JdkModulePredicate`, `SafeJarTypeSolver`, `JarInspector`, `ResolutionCache`, `TypeHierarchy`, `CallSiteCollector`, `SyntheticMethods`, `FallbackResolver` |
| `reach` | `ReachabilityAnalyzer`, `ReachResult`, `FeatureReach` | `BreadthFirstReachabilityAnalyzer`, `ImplicitLinker`, `ShortestPaths` |
| `allocation` | `AllocationEngine`, `AllocationResult`, `AllocationShare`, `FeatureTotals`, `Reconciliation` | `DefaultAllocationEngine`, `PlatformMatcher`, `FractionAccumulator`, `DisplayRounding` |
| `run` | `RunStore`, `Run`, `EffectiveSettings`, `IntermediateData`, the public class `EntrypointDigest` | `FileSystemRunStore`, `RunDirectories`, `BoundedLineReader`, `IntermediateRecordReader`, `IntermediateRecordWriter`, `IntermediateRecords`, `IntermediateDataReader` |
| `report` | `ReportWriter`, `ReportModel` (the input for writing report.md: the allocation result, run information, diagnostic counts, and the values in Items to review), `Format` | `CompositeReportWriter`, `JsonlReportWriter`, `JsonReportWriter`, `CsvReportWriter`, `MarkdownReportWriter`, `JsonOutput`, `ReportRows`, `CsvFormulaGuard`, `MarkdownText` |
| `suggest` | `EntrypointSuggester`, `EntrypointCandidate`, `TriggerKind` | `DefaultEntrypointSuggester`, `AnnotationCatalog`, `CandidateFinder`, `FeatureIdNamer`, `MappingDescriber`, `TemplateWriter`, `TemplateFileWriter`, `FileOps` |
| `messages` | `Messages`, `MessageKey`, `Language` | `DefaultMessages`, `JapaneseMessages`, `EnglishMessages` |

- `EffectiveSettings` (the settings actually used in one run) is owned by Cli, but it lives in `run` because it is an input type of RunStore.
- `ExitCodeHolder` is the holder that passes the exit code decided by a command to Spring Boot's exit mechanism (`ExitCodeGenerator`).
- `AllocationInput` holds the runId, the allocationMode, the list of features (featureId, description), the files (relativePath, parseStatus, totals, outsideMethod, unattributed), the methods (signature, relativePath, declaringType, annotations, implicitRole, inMethod), the reaches (featureId, signature, reachKind, callCount), the platform rules (`PlatformRuleInput`: ruleId, granularity, pattern, matchBy) and the type annotations (fqcn, relativePath, annotations). Everything is held as values (featureId, signature, path, ruleId), and no type of another component is referenced (ADR-005).

### 17.2.2 Visibility rules

- The only top-level types visible outside a component package are interfaces, records, enums and exceptions (subclasses of `RuntimeException`). All other classes are package-private.
- The only classes allowed to be public as exceptions to this rule are these 6: `structure.ParsedSources`, `core.InputText`, `core.DisplayText`, `core.Glob`, `definition.SafeDocuments`, `run.EntrypointDigest`.
- A component implementation is created by the interface's `static create(...)`. Cli and Startup receive only interfaces and do not know the implementation classes.
- `src/main` contains no compatibility constructors or methods that `src/main` does not use (alternative forms with fewer arguments, unused helpers). Each record uses its canonical form. Test aids (`ParsedSources#empty`, `ParserThread#isParserThread`, the instruments of `ResolutionCache`) and short creation helpers (`ClasspathSpec#empty`, `ScanRequest#of`) are allowed.

## 17.3 Component interfaces

| Component | Creation | Operations |
|---|---|---|
| ProjectScanner | `create()` | `ScanResult scan(ScanRequest request)` |
| DefinitionLoader | `create()` | `List<FeatureDefinition> loadEntrypoints(Path path)`, `List<PlatformRule> loadPlatformRules(Path path)` |
| LineClassifier | `create()` | `FileLineProfile classify(SourceFile file, byte[] content)` |
| StructureAnalyzer | `create()` | `StructureResult analyze(List<SourceFile> files, Map<String, FileLineProfile> profiles, Set<MethodSelector> entrypoints)` |
| CallGraphBuilder | `create(List<CallEdgeContributor> contributors)` | `CallGraph build(StructureResult structure, ClasspathSpec classpath)` |
| ReachabilityAnalyzer | `create()` | `ReachResult analyze(CallGraph callGraph, StructureResult structure, List<FeatureDefinition> features)` |
| AllocationEngine | `create()` | `AllocationResult allocate(AllocationInput input)` |
| RunStore | `create(Clock clock, RandomGenerator random, String toolVersion)` | `Run createRun(EffectiveSettings settings, String sourceRunId)` (with a default form without `sourceRunId`), `void writeIntermediate(Run, ScanResult, StructureResult, CallGraph, ReachResult, List<FeatureDefinition>, List<PlatformRuleInput>, List<Diagnostic>)`, `void writeDiagnostics(Run, List<Diagnostic>)`, `IntermediateData readIntermediate(Path runDirectory)`, `void writeIntermediateFrom(Run, IntermediateData source, List<PlatformRuleInput> platformRules)` |
| ReportWriter | `create(Messages messages)` | `List<Path> write(ReportModel model, Set<Format> formats, Language language, Path runDirectory)` |
| Messages | `create()` | `String text(MessageKey key, Language language, Object... args)`, `List<MessageKey> fallbackKeys()` (default) |
| EntrypointSuggester | `create(String toolVersion)` | `List<EntrypointCandidate> suggest(StructureResult structure)`, `void writeTemplate(List<EntrypointCandidate> candidates, Path output)` |
| CallEdgeContributor (extension point) | implemented by the user | `List<CallSite> contribute(StructureResult structure, CallGraph graph)` |

- StructureAnalyzer receives the entry point methods as a set of unexpanded selectors (`Set<MethodSelector>`), because a selector without a parameter list cannot be expanded until the method list exists.
- `RunStore#writeIntermediate` has only the 8-argument form above, which includes the platform definition.
- The reference to the syntax trees in `StructureResult` (`parsed`) is passed as the opaque type `ParsedSources`, and only CallGraphBuilder and EntrypointSuggester use it. `ParsedSources` has `onParserThread(Supplier<T>)`, which runs work on the parser thread.
- The tool version at the top of the template that EntrypointSuggester writes is passed from Cli (`ToolVersion`) through `create(String toolVersion)`. suggest does not depend on cli.

### 17.3.1 Registration with Spring

- Only `cherry.fsa.app.FsaConfiguration` registers component implementations with Spring; no Spring annotation is written inside a component. Each `@Bean` calls the interface's `create(...)`.
- `AnalyzeCommand`, `ReportCommand` and `SuggestEntrypointsCommand` are created anew for each run (prototype scope), because picocli writes option values into them.
- picocli gets the way to create commands through `PicocliSpringFactory`.
- The entry `FsaRunner` (`ApplicationRunner`) only passes the arguments to `FsaCommandLine` and puts the exit code into `ExitCodeHolder`; it lets no exception escape.
- RunStore receives `Clock.systemUTC()` as the clock and `SecureRandom` as the random source for run IDs.

## 17.4 Data flow

### 17.4.1 analyze

```mermaid
flowchart TD
  S[Resolve settings<br/>SettingsResolver] --> D[Load definitions<br/>DefinitionLoader]
  D --> P[List target files<br/>ProjectScanner]
  P --> R0[Create run<br/>RunStore.createRun]
  R0 --> L[Classify lines<br/>LineClassifier]
  L --> T[Analyse structure<br/>StructureAnalyzer]
  T --> C[Call graph<br/>CallGraphBuilder]
  C --> RA[Reach<br/>ReachabilityAnalyzer]
  RA --> W[Save intermediate data<br/>RunStore.writeIntermediate]
  W --> I[Build allocation input<br/>Cli]
  I --> A[Allocate<br/>AllocationEngine]
  A --> O[Output<br/>ReportWriter]
  O --> E[Summary and exit code<br/>Cli]
```

Flow in text: resolve settings → load definitions → list target files → create run → ① classify lines (per file) and analyse structure → ② call graph and reach → save intermediate data → build allocation input → ③ allocate → output → summary and exit code.

- Inputs are checked in the order settings → definition files → modules, and only when all pass does RunStore create the run and return a `Run` (the runId and the run directory) ([Command Line](05-cli.md)). If there is an input error, no run directory is created.
- StructureAnalyzer receives the union of the entry point selectors of all features.
- Building the call graph (walking syntax trees and resolving types) runs on the parser thread, as `structure.parsed().onParserThread(() -> callGraphBuilder.build(structure, classpath))`. `ClasspathSpec` is `--classpath` expanded by Cli.
- Cli emits the warnings for entry point methods not found after reachability.
- The intermediate data is written after ①② (`run.json` last; [Outputs](12-outputs.md)).
- Cli builds the allocation input (`AllocationInput`) from the results of the components (line classification, structure, reach, definitions).
- Diagnostics of stage ③ are added with `RunStore#writeDiagnostics`.
- Cli (`ReportModels`) builds the output input (`ReportModel`) from the run, the allocation result, the diagnostics and the values in Items to review. analyze and report build it the same way.
- When a run fails part way, the run directory is kept, not deleted, and its path is shown.

### 17.4.2 report

```mermaid
flowchart TD
  S[Resolve settings] --> RI[Read intermediate data<br/>RunStore.readIntermediate]
  RI --> D[Load definitions and compare digest<br/>DefinitionLoader, EntrypointDigest]
  D --> R0[Create new run and copy intermediate data<br/>RunStore.createRun, writeIntermediateFrom]
  R0 --> A[Allocate<br/>AllocationEngine]
  A --> O[Output<br/>ReportWriter]
  O --> E[Summary and exit code]
```

Flow in text: resolve settings → read and check the intermediate data → load the given definitions (compare the digest of the entry point definition with the source run) → create a new run and copy the intermediate data → allocate → output → summary and exit code.

- report does not call the analysis components (ProjectScanner, LineClassifier, StructureAnalyzer, CallGraphBuilder, ReachabilityAnalyzer). It uses only DefinitionLoader, RunStore, AllocationEngine, ReportWriter and Messages.
- RunStore builds the allocation input from the intermediate data (`IntermediateData#allocationInput`). Cli applies the new runId, the allocation mode and the platform definition to it.
- Details are defined in [Regenerating Outputs with report](13-report-command.md).

### 17.4.3 suggest-entrypoints

Flow in text: resolve settings → list target files (ProjectScanner) → classify lines (LineClassifier) → analyse structure (StructureAnalyzer, with an empty set of entry point selectors) → extract candidates (`EntrypointSuggester#suggest`) → write the template (`EntrypointSuggester#writeTemplate`).

- Reachability analysis, allocation, output, RunStore and DefinitionLoader are not used. No run directory is created.

## 17.5 Dependency directions

### 17.5.1 Allowed dependencies

The other components that a component package may reference are limited to the following table. Any dependency not in the table is forbidden.

| Package | Components it may reference |
|---|---|
| `core` | none |
| `messages` | none |
| `allocation` | `core` |
| `scan` | `core` |
| `definition` | `core` |
| `linecount` | `core`, `scan` |
| `structure` | `core`, `scan`, `linecount` |
| `callgraph` | `core`, `structure` |
| `reach` | `core`, `callgraph`, `structure`, `definition` |
| `run` | `core`, `scan`, `structure`, `callgraph`, `reach`, `definition` |
| `report` | `core`, `allocation`, `messages` |
| `suggest` | `core`, `structure`, `scan` |
| `cli`, `app` | all components |

- Component packages (other than `cli` and `app`) do not reference `cli` or `app`.
- `scan` and `definition` do not depend on each other.
- Dependencies between analysis components are limited to the direction in which data is used (StructureAnalyzer → LineClassifier, CallGraphBuilder → StructureAnalyzer, ReachabilityAnalyzer → CallGraphBuilder, EntrypointSuggester → StructureAnalyzer) and the direction in which interface argument and result types are needed (`SourceFile` received by LineClassifier and StructureAnalyzer, `StructureResult` and `FeatureDefinition` received by ReachabilityAnalyzer, `AllocationResult` held by `ReportModel`).
- `run` depends on `scan`, `structure`, `callgraph`, `reach` and `definition` because it reads the argument types of `writeIntermediate`. `run.json` is read with `core.InputText`; `definition.SafeDocuments` is not used.
- `suggest` does not depend on reachability analysis, allocation, output, messages, definitions or Spring. Only `cli` and `app` may use `suggest`.
- AllocationEngine and ReportWriter receive only values and do not depend on the sources or the analysis components.
- There are no cycles between components.

```mermaid
flowchart LR
  linecount --> scan
  structure --> scan
  structure --> linecount
  callgraph --> structure
  reach --> callgraph
  reach --> structure
  reach --> definition
  run --> scan
  run --> structure
  run --> callgraph
  run --> reach
  run --> definition
  report --> allocation
  report --> messages
  suggest --> structure
  suggest --> scan
```

Diagram in text: the same as the table above. The arrows to `core` (from every component except `core` and `messages`) and the arrows from `cli` and `app` to every component are omitted from the diagram.

### 17.5.2 Dependencies on external libraries

| Rule | Applies to |
|---|---|
| Only `cli` and `app` may depend on Spring (`org.springframework`) and picocli | all components |
| `core` and `allocation` are pure Java that depends only on the Java standard library (`java..`) and on `core` and `allocation` | `core`, `allocation` |
| Only `callgraph` uses JavaParser's symbol solver (`com.github.javaparser.symbolsolver`) | all components |
| Only `callgraph.TypeResolution` attaches a SymbolResolver to or detaches it from syntax trees (ADR-013) | all components |

### 17.5.3 Enforcement

`cherry.fsa.ArchitectureRulesTest` holds the following rules and applies them to the classes of `src/main` (tests excluded).

| Rule | What it checks |
|---|---|
| `componentsExposeOnlyContractTypes` | The visibility rules of 17.2.2 |
| `componentsFollowTheDependencyDirections` | The table of allowed dependencies in 17.5.1 (no reference to components not in the table, nor to `cli` or `app`) |
| `componentsAreFreeOfCycles` | No cycles among the slices `cherry.fsa.(*)` |
| `onlyCliAndAppDependOnSpring` | Only `cli` and `app` depend on Spring and picocli |
| `coreAndAllocationArePureJava` | `core` and `allocation` depend only on the Java standard library |
| `onlyCallGraphUsesTheSymbolSolver` | Only `callgraph` uses the symbol solver |
| `onlyTypeResolutionAttachesASymbolResolver` | Nothing except `TypeResolution` calls `JavaSymbolSolver.inject`, `ParserConfiguration#setSymbolResolver` or `Node#setData`/`removeData`, or depends on `JavaSymbolSolver` or `SymbolResolver`. Even inside `TypeResolution`, `inject` is not called |

The rules on network, class loading, processes, charset and how inputs are read (`noNetworkApis`, `analysedCodeIsNeverLoadedOrRun`, `callGraphDoesNotLoadClassesByName`, `noProcessesOrScripts`, `measurementDoesNotUseThePlatformDefaultCharset`, `untrustedInputFilesAreReadOnlyThroughInputText`, `noPolymorphicTypeHandling`) are in the same test. Their content is defined in [Non-Functional Requirements](16-non-functional.md).

A rule is not broken by code that escapes only its letter (for example, calling the same API through a helper with a different name).

## 17.6 RunStore owns the intermediate data

- Only RunStore knows the shape (the set of fields) of the intermediate data (`run.json` and each jsonl in `intermediate/`). Other components do not know it.
- The shape of one record for writing and reading is defined in one place, `IntermediateRecords`, and the same shape is used by the analyze write, the report read-back and the report copy (`writeIntermediateFrom`).
- RunStore receives the results of ①② (`ScanResult`, `StructureResult`, `CallGraph`, `ReachResult`, `FeatureDefinition`, the platform definition, diagnostics) and repacks them into the shape of the intermediate data.
- When reading back, the intermediate data is treated as untrusted input and read only into the fixed field shapes (`IntermediateRecordReader`, and `BoundedLineReader` with a per-line limit); after checking, `IntermediateData` and the allocation input (`AllocationInput`) are built (`IntermediateDataReader`).
- `RunDirectories` holds how run IDs and run directories are made.
- The digest of the entry point definition (`EntrypointDigest`) is written to `run.json` by RunStore in analyze, and compared with the given definition by Cli in report.
- The fields and limits of the intermediate data are defined in [Outputs](12-outputs.md), and the read-back rules in [Regenerating Outputs with report](13-report-command.md).

## 17.7 Messages owns the texts

- Only `Messages` holds, in Japanese and English, the texts of the terminal output (progress, summary, warnings for entry point methods not found, the note that the run directory was kept) and the headings and descriptions of `report.md`. Cli and ReportWriter get texts by `MessageKey` and `Language`.
- Japanese (`JapaneseMessages`) and English (`EnglishMessages`) have the same keys and the same argument order.
- If a text is missing in one language, the other language is used (Japanese if English is missing), and the key is remembered once (`fallbackKeys()`). Cli turns it into a diagnostic. Messages does not depend even on `core`.
- The texts of input errors, argument errors and internal errors, the `--help` text and the comment at the top of the template are Japanese only and do not go through `Messages` ([Outputs](12-outputs.md)).

## 17.8 Extension points and replacement

- Each component is registered as an implementation of its interface. Since Cli receives only interfaces, changing the registration in `FsaConfiguration` replaces a component.
- The call graph has an extension point that adds calls, `CallEdgeContributor`. Contributors are passed with `CallGraphBuilder.create(List<CallEdgeContributor>)`, and each contributor receives the structure and the call graph and returns call sites to add. The rules for them are defined in [Call Graph](09-call-graph.md).
- The production configuration registers no `CallEdgeContributor` (`CallGraphBuilder.create(List.of())`).

## 17.9 Threads and resources

- Parsing and walking syntax trees run on a dedicated thread with a fixed stack size (`ParserThread`). Building the call graph also runs on this thread through `ParsedSources#onParserThread`, and `TypeResolution` is used only on this thread.
- Allocation and output all run on the main thread.
- Files, JARs and the Spring context are all closed with try-with-resources. `TypeResolution` is `AutoCloseable`; `close()` detaches the SymbolResolver from the syntax trees and releases the static tables of the type-resolution component.
- Thread sizes and resource limits are defined in [Non-Functional Requirements](16-non-functional.md).

## 17.10 Changing component boundaries

- Component interfaces, the types passed between components (the `core` types and the result types of each component) and the file formats are "contracts"; the component that holds a type is its owner.
- Compatible changes (adding a field, a column, an optional key or an enum value; adding a default method to an interface) can be made by the owner alone.
- Incompatible changes (removing, renaming or changing the meaning of a field; changing the form of an interface operation) are made together with the users, and for a file format the major number of `schemaVersion` is raised ([Outputs](12-outputs.md)).
- The interface forms of 17.3 do not change except by compatible additions.

## 17.11 Design decisions

Each decision is written as Context, Decision, Consequences and Alternatives Rejected.

### ADR-001 Split size measurement into "line classification" and "structure analysis"

- **Context**: Size measurement consists of classifying lines into CODE/COMMENT/BLANK, and finding method ranges in the syntax tree and distributing lines into the six categories. Agreement with cloc depends only on the former. A parsing library cannot be assumed to read all of the Java 25 syntax, and line classification must always happen even for files that cannot be parsed.
- **Decision**: Two components: LineClassifier (a state machine without a syntax tree) and StructureAnalyzer (deciding method ranges, the six categories, attribution and implicit roles with the syntax tree). StructureAnalyzer receives the LineClassifier result and distributes it.
- **Consequences**: Agreement with cloc can be tested independently of the syntax tree. Even if parsing fails, line classification and the totals always come out. Each file is read by two components, so it is read more often.
- **Alternatives Rejected**: One combined component (a parse failure easily drags line classification down with it).

### ADR-002 Split reachability analysis into "call graph construction" and "reach decision"

- **Context**: Reachability analysis consists of resolving types to build per-call-site relations, and following from the entry point methods of each feature to decide reach, implicit link and shortest paths. The former includes difficult type resolution; the latter is a combination of rules.
- **Decision**: CallGraphBuilder (the call graph of all methods) and ReachabilityAnalyzer (reach per feature). The graph is built once, held entirely in memory, and reused for every feature.
- **Consequences**: Reach rules can be tested with small hand-built graphs. The graph is not rebuilt when features increase. The whole graph must be held in memory.
- **Alternatives Rejected**: One combined component (hard to tell type resolution failures from reach rule errors). A graph per feature (the same resolution is repeated as many times as there are features, making the analysis time target hard to meet).

### ADR-003 Apply the platform definition during allocation

- **Context**: It must be possible to change the platform definition and rerun `report` without redoing the analysis. Removing platform code at reachability analysis time would mean redoing ② whenever the definition changes.
- **Decision**: Reachability analysis covers everything, including platform code, and AllocationEngine applies the platform definition during allocation and puts the lines into the platform bucket.
- **Consequences**: Revisions of the platform definition can be tried quickly. Platform judgements do not mix into the intermediate data. Reach through platform code is also recorded, so the intermediate data is slightly larger.
- **Alternatives Rejected**: Removing platform code in reachability analysis (the platform definition could not be changed in `report`).

### ADR-004 RunStore owns the shape and the reading and writing of the intermediate data

- **Context**: The intermediate data of ①② is written by analyze and read back by report. Every record must carry the run ID.
- **Decision**: RunStore makes the run ID and the run directory, defines the shape of the intermediate data, and handles writing and reading back. Other components do not know the shape of the intermediate data (17.6).
- **Consequences**: analyze and report always use the same shape. Changing the shape means changing only RunStore. Repacking the results of ①② into the RunStore shape is needed, and RunStore depends on the components that hold the result types of ①②. The intermediate data can contain fragments of source (expressions of unresolved calls), but it is written only to the local output directory and never sent anywhere.
- **Alternatives Rejected**: Each component writes its own result (the shape drifts between analyze and report).

### ADR-005 Put the shared value types in CoreModel

- **Context**: Signatures, line count triples, fractional line counts, bucket kinds, implicitRole and reach kinds are used by almost every component. The output formats must be made from common internal data.
- **Decision**: These immutable value types live in a common component without processing, CoreModel (`core`). Equality, ordering and fraction arithmetic are also defined there. The allocation input `AllocationInput` is also a CoreModel value type, holding featureId, signature, path and ruleId as values without referencing types of other components. In analyze, Cli builds the same `AllocationInput` from the results of the components; in report, RunStore builds it from the intermediate data.
- **Consequences**: The canonical form of signatures and fraction arithmetic are decided in one place and do not drift between components. AllocationEngine depends only on CoreModel. A change to CoreModel affects many components, so only value types live there and no rules.
- **Alternatives Rejected**: Each component has its own types and converts at the boundaries (more conversions, and signature comparison and fraction handling drift). RunStore holds the allocation input type (AllocationEngine would depend on RunStore, and the shape of the intermediate data would leak into the tests of the allocation rules).

### ADR-006 Make entry point candidate extraction a separate component

- **Context**: `suggest-entrypoints` uses neither reachability analysis nor allocation; it only picks annotated methods. The set of annotations to pick can grow.
- **Decision**: EntrypointSuggester (`suggest`) is a separate component that picks candidates from the StructureAnalyzer result (type and method annotations). It does not depend on reachability analysis, allocation, output, messages, definitions or Spring.
- **Consequences**: Adding annotations to pick means changing only this component. There is one more component.
- **Alternatives Rejected**: Putting it in the CLI (the CLI would also hold the annotation rules, mixing reasons to change).

### ADR-007 Messages owns the display texts

- **Context**: The md report and the terminal output switch between Japanese and English with the same option (`--lang`).
- **Decision**: Messages holds the texts per language, and Cli and ReportWriter get texts from it. If a text is missing in one language, the other language is used and the case is recorded (17.7).
- **Consequences**: The display language is always consistent. Adding a language is done in one place. Changing a text requires checking both the Cli and the ReportWriter output.
- **Alternatives Rejected**: Each component holds its own texts (translations of the same words drift).

### ADR-008 Cli assembles the analysis flow

- **Context**: analyze and report call different components in different orders (report only allocates and outputs from the intermediate data). Components must be loosely coupled.
- **Decision**: Only Cli (each command class) decides which components to call and in what order. The startup `ApplicationRunner` only passes the arguments to picocli. Dependencies between analysis components are limited to the direction of data use and the direction of needed interface types (17.5.1), with no cycles.
- **Consequences**: report works without the analysis components. Each component can be tested alone. Cli depends on many components, so Cli holds only flow assembly and display, and no rules.
- **Alternatives Rejected**: A dedicated flow-assembling component separate from Cli (with three commands, it only adds a component with little benefit). Chaining components so each calls the next (flows that start part way, like report, are hard to build, and components become tightly coupled).

### ADR-009 Guard component boundaries with packages and ArchUnit

- **Context**: The dependency directions of 17.5 and the visibility rules of 17.2.2 must hold throughout development.
- **Decision**: Within one Gradle project, each component gets its own Java package, implementations are package-private, and boundary violations are detected by an ArchUnit test on every `./gradlew check`.
- **Consequences**: The build stays simple as one project. Violations are found by tests, not by compilation.
- **Alternatives Rejected**: Splitting into Gradle subprojects (the build configuration grows with the number of components). Enforcing with JPMS (`module-info.java`) (handling Spring Boot and the dependency libraries as modules takes too much effort).

### ADR-010 Run on Spring Boot and picocli

- **Context**: fsa is a CLI run manually on a local machine. It needs subcommands, `--help` and argument validation. It also needs mechanisms for assembling components, switching logging and passing the exit code on.
- **Decision**: The tool itself is built on Spring Boot (no web server, `spring-boot-starter` only), with an `ApplicationRunner` (`FsaRunner`) as the tool's entry point. Argument parsing is left to picocli (connected with `PicocliSpringFactory`), and the arguments are not read as Spring configuration values (`setAddCommandLineProperties(false)`). The web application type is fixed to none, and the startup banner and startup logs are not shown. Only `cli` and `app` may depend on Spring, and no Spring annotation is written inside a component.
- **Consequences**: Component assembly and the exit code are handled with Spring Boot's mechanisms. Components do not know Spring, so they can be tested alone. The bundled libraries grow by Spring, and some of them have network capabilities, so they are bundled on the condition that those are not used or are disabled ([Technology Choices](18-tech-stack.md)).
- **Alternatives Rejected**: Handling arguments only with Spring Boot's `ApplicationArguments` (no subcommands, `--help` or validation). Using picocli and hand-made assembly without Spring (component registration, logging switching and exit code passing would all be hand-made).

### ADR-011 Use JavaParser to parse Java sources

- **Context**: A parsing library that reads the Java 25 syntax and has a license that allows bundling is needed.
- **Decision**: JavaParser (language level `JAVA_25`) is used. Of its dual license LGPL-3.0 and Apache-2.0, the Apache-2.0 side is chosen. That it reads the Java 25 syntax is confirmed by tests before the parsing component is built.
- **Consequences**: The syntax tree can be used together with the type-resolution component by the same authors (the symbol solver).
- **Alternatives Rejected**: The javac syntax tree API (users would need a JDK, and the API is low level). Eclipse JDT (EPL-2.0, which needs care for bundling). Spoon (kept only as a fallback candidate in case JavaParser cannot support Java 25).

### ADR-012 Use the symbol solver to resolve callee types, and fall back to own resolution only when they are not decided

- **Context**: Deciding callees correctly requires resolving the types of receivers and arguments. Hand-made type resolution is a lot of work and less accurate.
- **Decision**: Callee types are resolved with JavaParser's symbol solver (a `CombinedTypeSolver` in the order source → JDK → dependency JARs), and only expressions it cannot decide (method calls, `new`, `this(...)`, `super(...)`) fall back to the fallback resolver (`FallbackResolver`). Dependency JARs are only read as class file bytes and are not loaded into a class loader.
- **Consequences**: Calls involving lambdas and generics can also be resolved. Failures of the component are visible as an unresolved reason (`RESOLVER_ERROR`).
- **Alternatives Rejected**: Extending the fallback resolver to handle everything (a lot of work and less accurate). Using the symbol solver only when dependency JARs are given (the accuracy of resolving source types does not improve).

### ADR-013 Confine the type-resolution component to TypeResolution

- **Context**: Some parts of JavaParser's symbol solver (record implicit accessors and canonical constructors, record component fields, type inference for calls taking lambdas or method references as arguments, and so on) do not use the given TypeSolver but resolve through the syntax tree's `Node#getSymbolResolver()`. Without a SymbolResolver attached to the syntax tree, these resolutions fail. On the other hand, the syntax trees are also used by structure analysis and candidate extraction, and the type-resolution component (one that does no networking and loads no classes) must be assembled in a limited place.
- **Decision**: The type-resolution component is assembled in one place, `callgraph.TypeResolution`. From its assembly until `close()`, `TypeResolution` attaches to every syntax tree of structure analysis (every CompilationUnit) a `JavaSymbolSolver` that uses the same root component, as the SymbolResolver (the data under `Node#SYMBOL_RESOLVER_KEY`). It remembers the trees it attached to and detaches in `close()`, so `JavaSymbolSolver.inject` is not used. Only `TypeResolution` may attach a SymbolResolver to or detach it from syntax trees, guarded by `onlyTypeResolutionAttachesASymbolResolver`. Exactly one is created per run, and it is used only on the parser thread.
- **Consequences**: Calls involving records, lambdas and nested types can also be resolved. The attached component is the same as the root of the resolution component, so what is read does not change. Because it is detached, nothing remains for components that use the syntax trees later, nor for the next analysis in the same JVM.
- **Alternatives Rejected**: Attaching a SymbolResolver to the parser configuration of the parsing side (`structure`) (the creation order does not fit, and the way the type-resolution component is made changes). Handling only record accessors and components with the fallback resolver (failures with lambdas, streams and nested types remain).

### ADR-014 Dispatch expansion targets every override in source subtypes

- **Context**: For calls through an interface or a parent class, which implementation runs at run time cannot be decided statically.
- **Decision**: The callees are the receiver's declared type and every override in its source subtypes ([Call Graph](09-call-graph.md)).
- **Consequences**: Feature sizes do not come out too small because implementations are missed. More reach targets come out.
- **Alternatives Rejected**: Expanding only for abstract methods and interfaces (overrides in concrete classes are missed). Counting reach only when there is a single implementation (reach disappears when there are several implementations).

### ADR-015 Never silently drop calls that cannot be followed

- **Context**: If expressions whose callee cannot be decided are silently dropped, missed reach is invisible to users.
- **Decision**: Calls that cannot be followed are always counted as external calls or as unresolved calls (with a reason). The same policy applies to calls that are not written (the implicit `close()` of try-with-resources, the implicit canonical constructor of a record) and to calls to abstract method declarations. The individual handling is in ADR-016 to ADR-019.
- **Consequences**: Every place that could not be followed can be checked in Items to review of `report.md` and in `unresolved.jsonl`.
- **Alternatives Rejected**: Counting calls not known to be external as external calls (misses are invisible).

### ADR-016 Implicit canonical constructor of a record

- **Context**: The type-resolution component can return, as the callee of `new R(...)`, a record canonical constructor that is not written in the source.
- **Decision**: In call graph mapping, it is mapped to that record's compact constructor (when the parameter count matches). A source constructor that cannot be mapped becomes an unresolved call with `NOT_IN_SOURCE` (the diagnostic text adds `unmapped source constructor <type>`), so it is visible.
- **Consequences**: Reach from record creation to the compact constructor is captured. Misses are visible as unresolved calls.
- **Alternatives Rejected**: Only mapping and not recording what cannot be mapped (misses are invisible). Leaving it to the fallback resolver (it can become `AMBIGUOUS` when argument types are not decided).

### ADR-017 Edges to abstract method declarations

- **Context**: When the callee is a source method without a body (such as an abstract method of an interface), dispatch expansion alone does not put the declaration itself among the reach targets, and the call disappears when the implementation is not in the source.
- **Decision**: If the statically decided callee is a source method without a body, its declaration is added to the expanded targets. If there is no implementation with a body, an unresolved call with `NO_IMPLEMENTATION` is also emitted (exceptions such as lambdas and anonymous classes are defined in [Call Graph](09-call-graph.md)). `dispatchTargetCount` counts the declaration too ([Call Graph](09-call-graph.md)).
- **Consequences**: Reach is also recorded for declaration methods. That the implementation is not in the source is visible to users.
- **Alternatives Rejected**: Not emitting `NO_IMPLEMENTATION` even without an implementation (users want to know that the implementation is not in the source). Not counting the declaration in `dispatchTargetCount` (it would not match the number of edges).

### ADR-018 When the type of an implicit close() is not decided

- **Context**: try-with-resources calls an unwritten `close()` for each resource. The resource type may not be decided.
- **Decision**: It is treated as a call to the no-argument `close()` of the static type of the resource, with the same rules as a written `r.close()`. If the type is not found, the call is unresolved with `NOT_IN_SOURCE` (`AMBIGUOUS` for duplicates); if the component fails, with `RESOLVER_ERROR`.
- **Consequences**: Reach to the implementation of the resource's `close()` is captured, and misses are visible as unresolved calls.
- **Alternatives Rejected**: Making an edge only when the resource type is a source type and recording nothing otherwise (misses are invisible).

### ADR-019 this(...) and super(...) inside records and enums

- **Context**: For `this(...)` inside a record or enum (including nested ones), the type-resolution component can return a constructor of a type other than the enclosing type.
- **Decision**: If the enclosing type is not a class (inside a record or enum), the type-resolution component is not used, and the fallback resolver decides the constructor of that type ([Call Graph](09-call-graph.md)).
- **Consequences**: Calls between constructors of records and enums map correctly to constructors of the enclosing type.
- **Alternatives Rejected**: Discarding the result and falling back only when the type of the returned constructor differs from the enclosing type (more steps to check what the component returns, and the handling when the enclosing type is not a class splits into two ways).

### ADR-020 Allocate line counts as exact fractions

- **Context**: Allocation divides line counts by the number of features or call counts. Computing with decimals breaks the reconciliation "sum of features + platform bucket + unreached/unattributed buckets = total" through rounding errors.
- **Decision**: Allocation values are held as `core.Fraction` (a reduced `BigInteger` numerator and denominator) and are not rounded during computation. `double` is not used. Rounding happens only for display (`DisplayRounding`), and reconciliation is decided with exact values ([Allocation and Reconciliation](11-allocation.md)). Fractions are built with the Java standard library only, with no additional dependency.
- **Consequences**: Reconciliation can be decided exactly. Outputs carry both the exact fraction and the display value.
- **Alternatives Rejected**: Computing with `double` and rounding at the end (rounding errors break reconciliation). Computing with `BigDecimal` at a fixed scale (values that do not divide evenly need rounding).

### ADR-021 Put glob conversion in core

- **Context**: Exclusion globs (`scan`) and matching `FILE`/`GLOB` rules of the platform definition (`allocation`) use the same glob syntax. `scan` and `allocation` do not depend on each other.
- **Decision**: Glob conversion (`Glob`) lives in `core` and is used by both. Globs are converted to regular expressions by fsa's own code ([Input Formats](06-inputs.md)).
- **Consequences**: Glob interpretation is decided in one place and does not drift between exclusion and platform matching.
- **Alternatives Rejected**: Putting it in `scan` and using it from `allocation` (`allocation` would no longer depend only on the pure `core`).
