# 14. suggest-entrypoints

[Contents](00-README.md)

`suggest-entrypoints` is a command that picks entry point candidates from the annotations and type information of the analysed sources and writes them as a template (YAML) of an [entry point definition](06-inputs.md). Feature IDs and descriptions are placeholders; the user is expected to edit them before passing the file to `analyze`. The options are defined in [Command Line](05-cli.md).

## 14.1 When to use it

The flow for a first analysis is as follows.

1. Write a template with `suggest-entrypoints`.
2. The user edits the feature IDs and descriptions and the mapping between features and entry points (grouping several methods into one feature is also done by the user at this point).
3. If needed, write a [platform definition](06-inputs.md).
4. Run `analyze`.

A template with one or more candidates can be read by `analyze` as it is, without edits (14.7).

## 14.2 Flow

1. Decide the settings (arguments, config file, defaults; [Command Line](05-cli.md)).
2. Resolve the output path against the working directory (made absolute and normalised), and check it before analysis (step 1 of 14.8). If it is wrong, end with exit code 1 without analysing anything.
3. Detect modules and list files ([scanning](07-scan-and-measure.md)), classify lines and analyse structure ([Structure and Method Signatures](08-signatures.md)). Test code is included only when `--include-tests` is given.
4. Pick candidates (14.3, 14.4), and give them provisional feature IDs (14.5) and descriptions (14.6).
5. Build the template (14.7) and write it (14.8). Even with zero candidates, an empty template is written and the command ends with exit code 0.
6. Write the summary to standard output (14.9).

The call graph, reachability and allocation are not run. Neither intermediate data nor a run directory is created, and no diagnostics ([Diagnostics](15-diagnostics.md)) are recorded. The only thing written is the one template file at the output path.

## 14.3 Candidate kinds

Candidates are picked from the ordinary methods recorded by structure analysis (`MethodUnit.Kind.METHOD`) that have a body. Whether a method is a candidate is decided by comparing the annotations on the method and its type, by the same rules as structure analysis (names resolved to FQCNs from the imports; [Structure and Method Signatures](08-signatures.md)). The syntax tree is not read (it is read only to build descriptions; 14.6).

| Kind (`TriggerKind`) | Condition | `triggerAnnotation` |
|---|---|---|
| `REQUEST_MAPPING` | The declaring type carries `org.springframework.stereotype.Controller` or `org.springframework.web.bind.annotation.RestController` (composed ones included), and the method carries one of `RequestMapping`, `GetMapping`, `PostMapping`, `PutMapping`, `DeleteMapping`, `PatchMapping` of `org.springframework.web.bind.annotation` (composed ones included) | The FQCN of the first matching annotation in the order written on the method (for a composed annotation, the FQCN of that composed annotation) |
| `EVENT_LISTENER` | The method carries `org.springframework.context.event.EventListener` or `org.springframework.transaction.event.TransactionalEventListener` (composed ones included). The stereotype of the type (`@Component` and so on) does not matter | Same as above |
| `SCHEDULED` | The method carries `org.springframework.scheduling.annotation.Scheduled` or `org.springframework.scheduling.annotation.Schedules` (composed ones included). The stereotype of the type does not matter | Same as above |
| `RUNNER` | The method is named `run` and is not static, the declaring type is not an interface, and that type, following its supertypes transitively through types in the source, implements `org.springframework.boot.CommandLineRunner` with parameters `(java.lang.String[])`, or `org.springframework.boot.ApplicationRunner` with parameters `(org.springframework.boot.ApplicationArguments)` | The FQCN of the implemented interface |

- **Composed annotations**: an annotation type (`@interface`) in the analysed sources that carries one of the standard annotations in the table above is treated as that standard annotation. Composed annotations on composed annotations are followed transitively. The same type is never followed twice (so cycles terminate).
- **When several kinds match**: one method is one candidate, and the first matching kind in the order `REQUEST_MAPPING` → `EVENT_LISTENER` → `SCHEDULED` → `RUNNER` is chosen.
- **`run` of an abstract class**: a `run` with a body declared by an abstract class is also a candidate. It is not a candidate on the side of the subclasses that inherit it (only once, on the declaring class).
- **Order**: candidates are sorted in lexicographic order of signature.

A candidate (`EntrypointCandidate`) has the following items: `signature`, `triggerKind`, `triggerAnnotation`, `suggestedFeatureId` (14.5), `description` (14.6), `relativePath` (the declaring file) and `line` (the line where the declaration starts; ≥ 1).

## 14.4 What is not picked up

| Not picked up | Reason |
|---|---|
| Methods without a body (abstract methods, abstract methods of interfaces) | There is no body that runs as an entry point |
| Things that are not ordinary methods (constructors, compact constructors of records, annotation type elements) | They are not called as entry points |
| Methods in files that could not be parsed (`UNPARSED`) | The method boundaries and annotations are unknown. The count is shown on standard output (14.9) |
| `@RequestMapping` placed only on a type | The entry point is a method. The type-level mapping is used as a path in the description (14.6) |
| A static `run` | It is not the `run` that Spring Boot calls |
| Request mappings on interface methods, Runners returned as lambdas by `@Bean` methods | The structure analysis information alone cannot tie them to a method with a body. The user writes them by hand |
| Other kinds of entry points (message listeners and so on) | Decided to be out of scope. The user writes them by hand |
| Test code (when `--include-tests` is not given) | Not scanned ([scanning](07-scan-and-measure.md)) |

## 14.5 Provisional feature IDs

A provisional feature ID is made from the simple name of the declaring type and the method name (e.g. `cherry.app.order.OrderController#place(...)` → `ORDER_CONTROLLER_PLACE`).

1. The simple name of the type is the part of the declaring type's FQCN after the last `.` and `$`.
2. In both the simple name and the method name, insert `_` before an ASCII "upper-case letter that follows a lower-case letter or digit" and before "the last upper-case letter of an upper-case run that is followed by a lower-case letter" (`OrderController` → `Order_Controller`, `HTTPClient` → `HTTP_Client`).
3. In `SimpleName_methodName`, replace characters other than ASCII alphanumerics with `_`, collapse runs of `_` into one, remove leading and trailing `_`, and convert to upper case (`<init>` becomes `INIT`). If the result is empty, it is `FEATURE`.
4. If it exceeds 64 characters, cut it at 64 characters and remove any `_` left at the end (it may become 63 characters or fewer).
5. Candidates with the same ID are sorted in lexicographic order of signature; the first keeps the ID as is, and the second and later get `_2`, `_3`, and so on. Before numbering, all IDs that other candidates hold as they are are reserved, and if a suffixed ID collides with one of them or with an ID already assigned, the next non-colliding number is used. So that the suffixed ID still fits in 64 characters, the base ID is cut leaving room for the suffix (`_2` and so on), and any trailing `_` after the cut is removed.

The resulting ID has the form `[A-Za-z0-9_]{1,64}` and is unique among the candidates. Example: `cherry.fsa.app.FsaRunner#run(...)` → `FSA_RUNNER_RUN`.

## 14.6 Descriptions

| Kind | Description |
|---|---|
| `REQUEST_MAPPING` | `<HTTP method> <path>` (e.g. `GET /orders/{id}`) |
| `EVENT_LISTENER`, `SCHEDULED` | `@<simple name of triggerAnnotation>` (e.g. `@EventListener`) |
| `RUNNER` | The simple name of the interface (`CommandLineRunner`, `ApplicationRunner`) |

The description of `REQUEST_MAPPING` is built from the syntax tree as follows. Reading the syntax tree is done on the dedicated parser thread ([Structure and Method Signatures](08-signatures.md)), walking the tree without recursion.

- **Mapping annotation**: the `triggerAnnotation` written on the method is used. For a composed annotation, the standard mapping annotation placed on that `@interface` declaration (the first one found by following it) is used. For the type level, the first mapping annotation on the type (composed ones included) is used.
- **Path**: for the type level and the method level each, read the string literal of the `value` or `path` attribute (including the single-value form), or the first value of an array of string literals. An empty array or a missing attribute is empty. Join the type-level part + the method-level part so that `/` is neither doubled nor missing, starting with `/`. If both are empty, it is `/`.
- **HTTP method**: for `GetMapping`, `PostMapping`, `PutMapping`, `DeleteMapping` and `PatchMapping`, the name (`GET` and so on). For `RequestMapping`, the name of the `RequestMethod` in the `method` attribute (the first of an array), used only when it is one of `GET`, `HEAD`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`, `TRACE`. If it cannot be decided, `@RequestMapping` is written (e.g. `@RequestMapping /orders`).
- **When it cannot be read**: if the type-level or method-level path is a constant or expression that cannot be read as a string literal, no path is written and the description is only `@<simple name of triggerAnnotation>`. The same applies when the method declaration cannot be found in the syntax tree.

Description values are processed with `DisplayText` ([Diagnostics](15-diagnostics.md) 15.7) before they are put in.

## 14.7 Template form

The template is YAML in the form of an [entry point definition](06-inputs.md).

```yaml
# fsa <ツールの版> が出力したエントリポイント定義のひな形です。
# 機能 ID と説明は仮の値です。直してから使ってください。
schemaVersion: "1.0"
features:
- featureId: "ORDER_CONTROLLER_PLACE"
  description: "POST /orders"
  entrypoints:
  - method: "cherry.app.order.OrderController#place(cherry.app.order.OrderForm)"
```

- **Leading comments**: the first line is `# fsa <ツールの版> が出力したエントリポイント定義のひな形です。` ("template of an entry point definition written by fsa `<tool version>`") with the tool version. If the version string does not match `[A-Za-z0-9.-]{1,64}`, the version is omitted and the line is `# fsa が出力したエントリポイント定義のひな形です。`. The second line is `# 機能 ID と説明は仮の値です。直してから使ってください。` ("feature IDs and descriptions are placeholders; edit them before use"). The comments are in Japanese whatever `--lang` says. No date or time is written.
- **Body**: `schemaVersion` is `"1.0"`. `features` are in lexicographic order of the candidates' signatures. Each feature has `featureId` (14.5), `description` (14.6) and `entrypoints`; `entrypoints` has exactly one entry, whose `method` is the canonical signature with its parameter list ([Structure and Method Signatures](08-signatures.md)). One candidate method becomes one feature.
- **With no candidates**: a third line `# 候補がありませんでした。機能を手で書いてください。` ("no candidates were found; write the features by hand") is added, and `features: []` (an empty list) is written. As it is, an empty template is rejected by `analyze` with the input error "`features` is empty". The user is expected to write features before using it.
- **YAML writing**: YAML is never built by concatenating strings; a Jackson YAML tree (`ObjectNode`) is built and written. `MINIMIZE_QUOTES` is explicitly disabled so that strings are always double-quoted, `WRITE_DOC_START_MARKER` is disabled so that no `---` is written, and `SPLIT_LINES` is disabled so that long values are not folded. The tree has no type information, so no tags, anchors or aliases appear. Values containing line breaks, control characters or YAML symbols are also read back as one string. The list indentation follows Jackson's default YAML style (the example above shows the shape).
- **Bytes**: `\r\n` and `\r` in Jackson's output are replaced with `\n` so that line breaks are LF, the content ends with a line break, and it is encoded as UTF-8 bytes. The bytes are the same on every OS.
- **Determinism**: with the same input and the same settings, the template does not differ by a single byte (no date or time is written, candidates are in lexicographic order of signature, and the ID numbering follows a fixed order).

## 14.8 Writing

An existing file at the template's output path is never overwritten, on any path (`TemplateFileWriter`).

1. **Check before analysis**: if the output path is a name that already exists (a file, a directory or a symbolic link, including a dangling symbolic link; existence is checked with `LinkOption.NOFOLLOW_LINKS`), it is an input error (exit code 1). Neither the target of a symbolic link nor the symbolic link itself is replaced. If the parent directory of the output path does not exist or is not a directory, it is also an input error (`--output` must be the path of a file inside an existing directory).
2. **Check at write time**: right before writing, the same check as step 1 is done again.
3. **Temporary file**: a temporary file `.fsa-suggest-<16 hexadecimal random digits>.tmp` is created with `Files.createFile` in the same directory as the output path. The random value comes from `SecureRandom`. If the name already exists, another random value is tried, up to 16 times. Its permissions are the same as for an ordinarily created file (the default following the umask), not the 0600 of `Files.createTempFile`. The content is written and flushed to disk (`force`).
4. **Naming**: the output name is given with `Files.createLink(output, temporaryFile)` (a hard link). A hard link always fails if the name already exists (including a dangling symbolic link), so even if another file appears between the check and the naming, it is not overwritten. `FileAlreadyExistsException` is an input error.
5. **When a hard link cannot be created**: on any other exception (`UnsupportedOperationException` or any `IOException`; the reason differs by OS and locale, so they are not distinguished), the output is written directly with `Files.newOutputStream(output, CREATE_NEW, WRITE, NOFOLLOW_LINKS)`. If the name already exists when opening, it is an input error. If writing fails, the created output is deleted so that no broken file is left.
6. **Cleanup**: on every path, the temporary file is deleted at the end (`finally`). If it cannot be deleted, `警告：一時ファイルを消せませんでした：<パス>` ("warning: could not delete the temporary file: `<path>`") is written to standard error (the path is processed with `DisplayText`).
7. **When it cannot be written**: an `IOException` during writing (disk full, no permission and so on) is an input error (exit code 1) with the file, the reason (`出力先に書き込めませんでした（<例外のクラスの単純名>）。`, "could not write to the output (`<simple name of the exception class>`)") and the fix (check the permissions and free space of the output directory, or specify another `--output`).

| Situation | Reason text | Fix text |
|---|---|---|
| The output already exists | `出力先にファイルが既にあります（上書きしません）。` ("a file already exists at the output (not overwritten)") | `別の --output を指定するか、既存のファイルを消してください。` ("specify another --output, or delete the existing file") |
| The parent directory does not exist | `出力先のディレクトリがありません。` ("the output directory does not exist") | `既にあるディレクトリの中のパスを --output に指定してください。` ("give --output a path inside an existing directory") |
| `--output` is empty or not a valid path | `--output のパス「<値>」が正しくありません。` ("the --output path '`<value>`' is not valid") | `正しいパスを指定してください。` ("specify a valid path") |

In every case the item is `--output`, and the display form follows the input error form of [Command Line](05-cli.md).

Alternative rejected: moving the temporary file to the output with `ATOMIC_MOVE` of `Files.move`, because it can replace an existing file.

Limitation: only if the process is killed while writing directly on a file system that cannot create hard links can a partly written file remain.

## 14.9 Terminal output

The following lines are written to standard output in order, in the `--lang` language. Numbers are written without digit grouping.

| When | Text (ja) | Text (en) |
|---|---|---|
| After structure analysis | `構造の解析が終わりました（ファイル {件数} 件、メソッド {件数} 件）` | `Structure analysis finished ({0} files, {1} methods)` |
| After writing the template, with candidates | `候補：リクエストマッピング {件数} 件、イベントリスナー {件数} 件、定期実行 {件数} 件、CommandLineRunner・ApplicationRunner {件数} 件（合計 {件数} 件）` | `Candidates: {0} request mappings, {1} event listeners, {2} scheduled methods, {3} CommandLineRunner/ApplicationRunner ({4} in total)` |
| After writing the template, without candidates | `候補なし：エントリポイントの候補が見つかりませんでした。空のひな形を出力します。` | `No candidates: no entry point candidates were found. An empty template is written.` |
| With files that could not be parsed | `解析できなかったファイルが {件数} 件あります（そのファイルの候補は拾えません）。` | `{0} files could not be parsed (their candidates are not picked up).` |
| Last | `ひな形を書きました：{出力先}（機能 ID と説明は仮の値です。直してから analyze に渡してください）` | `Template written: {0} (feature IDs and descriptions are placeholders; edit them before passing the file to analyze)` |

- The output path is shown as an absolute path with `/` separators, processed with `DisplayText`.
- Input errors, argument errors and internal errors are displayed according to the rules of [Command Line](05-cli.md). `suggest-entrypoints` has no `--verbose`.
- Only the warning when the temporary file cannot be deleted (step 6 of 14.8) is written to standard error in Japanese, whatever `--lang` says.
