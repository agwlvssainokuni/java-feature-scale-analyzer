# 7. Project Scanning and Line Measurement

[Contents](00-README.md)

This chapter specifies the part of `analyze` that corresponds to "(1) size measurement". fsa finds the modules and source files under the project root (scanning), classifies every line of every file as `CODE`, `COMMENT` or `BLANK` (line classification), and decides the method ranges to assign each line to in-method, out-of-method or unattributed (line attribution). The parsing used to decide method ranges, and the recording of signatures and types, are specified in [chapter 8](08-signatures.md).

## 7.1 Processing flow

| Step | Component | Input | Output |
|---|---|---|---|
| 1. Scanning | `ProjectScanner` | Project root, `--module`, `--exclude-module`, `--exclude`, `--include-tests` | The list of modules and the list of source files (in lexicographic order of relative path) |
| 2. Line classification | `LineClassifier` | The bytes of each file | The line classification of each file (`FileLineProfile`) |
| 3. Structure analysis and line attribution | `StructureAnalyzer` | The list of source files and the line classifications | The measurement of each file (`FileMeasurement`), methods, types |

- fsa does not run the build of the analysed project (Maven, Gradle). It only reads source files and build definition files.
- The caller (the `analyze` command) reads the bytes of each file exactly once and passes them to `LineClassifier#classify(SourceFile, byte[])`. `LineClassifier` produces the text (`decodedText`) without the BOM and with undecodable UTF-8 bytes replaced. `StructureAnalyzer` parses this text and does not read the file again.
- All later processing and output handle files in lexicographic order of relative path.
- The form of the line count outputs (`files.jsonl`, `methods.jsonl`) is specified in [chapter 12](12-outputs.md).

## 7.2 Module detection

Modules (the subdirectories written as submodules in the build definitions) are found only by reading build definition files.

### Common rules

- The project root is always module `.`, whether or not there is a build definition.
- If the project root has a `pom.xml`, Maven detection runs; if it has `settings.gradle.kts` or `settings.gradle`, Gradle detection runs. If both exist, both run, and modules in the same directory are merged into one.
- A module path is the path relative to the real path of the project root (with `/` separators).
- Values written in the build definitions (the values of `<module>` and `include`) are judged by their real path, not by their characters. A value is resolved against the project root (or the directory of the `pom.xml`), normalised, and, if it exists, turned into its real path (with symbolic links resolved). A value whose real path is outside the real path of the project root (`../`, an absolute path, a symbolic link pointing outside) is not followed and produces a `MODULE_NOT_FOUND` warning.

### Maven

- From the `pom.xml` of the project root, the values of `<project><modules><module>` are followed. Child `pom.xml` files are read the same way, and nested modules are followed breadth-first. A directory already followed (compared by real path) is not followed again (this stops cycles).
- A `<module>` value is a path relative to the directory of its `pom.xml`. When a value points to a file (such as `pom.xml`), the directory of that file is the module.
- When the directory does not exist, is outside the project root, or has no `pom.xml`, a `MODULE_NOT_FOUND` warning (with the relative path of the `pom.xml` and the line of the `<module>`) is recorded, the module is dropped, and detection continues.
- The only thing read from `pom.xml` is the text of `/project/modules/module` (with leading and trailing whitespace removed; empty values are not read). `<modules>` inside `<profiles>`, `<parent>` (the parent pom is not fetched), `<repositories>` and so on are not read.
- How `pom.xml` is read (for safety):
  - The size is limited to 10 MB (the same reading entry point as the definition files; [chapter 6](06-inputs.md)).
  - The bytes are passed as they are to the XML reader (StAX), which follows the encoding of the XML declaration.
  - DTDs, external entities and external schemas are not read: `SUPPORT_DTD = false`, `IS_SUPPORTING_EXTERNAL_ENTITIES = false`, `IS_REPLACING_ENTITY_REFERENCES = false`, and `ACCESS_EXTERNAL_DTD` and `ACCESS_EXTERNAL_SCHEMA` are empty.
  - A DTD (`<!DOCTYPE`) or an entity reference is not silently skipped; it is an input error.
  - Element nesting is limited to 64 levels; deeper nesting is an input error.
  - A file that is not valid XML is an input error (exit code 1; [chapter 5](05-cli.md)).

### Gradle

- `settings.gradle.kts` and `settings.gradle` in the project root are read (both, if both exist). Settings files in subdirectories are not read.
- The size is limited to 10 MB. The file is read as UTF-8; undecodable bytes are replaced and produce a `MODULE_DETECTION_INCOMPLETE` warning (an error in a build definition does not stop the whole analysis).
- fsa's own tokenizer tells comments (`//`, `/* */`) from strings (`'...'`, `"..."`, triple quotes, `\` escapes). `//` and `/*` inside strings are not comments.
- Of the arguments of `include(...)` and `include '...'` (a call without parentheses), only string values that do not contain `$` are taken.
  - A call with parentheses takes everything up to the closing parenthesis as its arguments (across line breaks).
  - A call without parentheses ends at the end of the line (a line ending with a comma continues on the next line) or at a semicolon (`include 'a'; include 'b'` is two calls).
- The values `':a:b'` and `'a:b'` become the directory `a/b` (the leading `:` is removed and `:` becomes `/`). As in Gradle, the intermediate `a` is also a module (the directory must exist; a build file is not needed).
- If any of the following appear, one `MODULE_DETECTION_INCOMPLETE` warning per file (with the first line) is recorded, and detection continues with what was found.
  - Non-string arguments (variables, function calls, values built in loops), strings containing `$`, empty values (`':'`, `'a::b'`).
  - `includeBuild`, `includeFlat`, `projectDir` (relocation). `includeFlat` points outside the project root (a sibling directory), so it is not taken.
  - Bytes that cannot be decoded as UTF-8.
- A directory that does not exist or points outside produces a `MODULE_NOT_FOUND` warning and is dropped, and the modules nested under it (`a/b` when `a` does not exist) are skipped.

### Single module

- When detection finds only one module, `.`, a `SINGLE_MODULE` INFO is recorded and one line is written to standard output ([chapter 5](05-cli.md)).
- The text tells whether there was no build definition, or there was a build definition but no submodules.
- In a directory with no build definition (neither `pom.xml` nor `settings.gradle(.kts)`), the whole project root is treated as one module.

### Module records

| Item | Content |
|---|---|
| `modulePath` | The path relative to the project root (with `/` separators). The root is `.` |
| `buildSystems` | The set of build systems that found this module (`MAVEN`, `GRADLE`). Both if found by both. Empty if there is no build definition |
| `buildSystem` | The first of `buildSystems` (`MAVEN` first). `NONE` if empty |
| `excluded` | Whether the module was removed by the selection and exclusion of 7.3 |

- The list of modules is sorted by `modulePath` in lexicographic order and always contains `.`. Removed modules are also in the list, with `excluded = true`.

## 7.3 Module selection and exclusion (--module, --exclude-module)

- The names given to `--module` and `--exclude-module` (`modules` and `excludeModules` in the config file) must each be one of the detected module paths. Otherwise it is an input error (exit code 1) whose fix lists the modules found.
- With one or more `--module`, only the given modules and the modules nested under them are analysed. `.` selects everything. Without `--module`, everything is analysed.
- After that, the `--exclude-module` modules and the modules nested under them are removed.
- Files of removed modules are not listed (they are in no total).
- Each file belongs to the deepest module that contains it (7.4). Therefore, with only `--module a/b`, files belonging to `a` (those outside `a/b`) and files belonging to the root `.` are not listed.
- Nesting: the modules "nested under" module `p` are the modules whose paths start with `p/`.

## 7.4 File listing and exclusion

The directory tree is walked from the real path of the project root, in order of entry names.

1. **Symbolic links**: symbolic links are followed by their real paths. Broken links and links pointing outside the project root are not followed and produce a `SYMLINK_SKIPPED` INFO. Coming back to an already visited real directory (a cycle) is not followed and produces the same `SYMLINK_SKIPPED`. Links not followed are also written to the `--verbose` log.
2. **Directory exclusion**: a directory that matches any of the following is not entered (nothing under it is walked).
   - It matches a user exclude glob (`--exclude`, `exclude` in the config file).
   - It matches a default exclude, `**/build/**` or `**/target/**`.
   - It is a test directory (7.5) and `--include-tests` is not set.
3. **Candidates**: regular files whose names end with `.java` (case-sensitive) are candidates. Files matching an exclude glob (user or default), files belonging to removed modules, and test files (without `--include-tests`) are not listed.
4. **Module membership**: each file belongs to the deepest module whose path contains it. Files in no submodule directory (such as `src` directly under the root) belong to `.`.
5. **Duplicates**: files with the same real path (reached by two routes through symbolic links) are listed once, under the relative path found first. The same file is never counted twice.
6. **Order**: finally, files are sorted by relative path in lexicographic order.

Exclude patterns:

- The exclude patterns are the defaults `**/build/**` and `**/target/**` plus the user patterns. User patterns cannot remove the defaults.
- A glob is matched against the whole path relative to the project root (with `/` separators). The syntax is specified in [chapter 6](06-inputs.md). A syntax error is an input error.
- The default `**/build/**` also excludes source directories of packages named `build` (`src/main/java/com/example/build/`). So that users can notice this, an `EXCLUDED_BY_DEFAULT` INFO is recorded for each directory excluded by default that has `.java` files under it. `build` and `target` directly under a module (build outputs) are not recorded.
- Other things to exclude, such as generated code, are added with `--exclude`.

Source size: analysed sources (`.java`) are what is measured, so they do not go through the reading entry point of the definition files (the 10 MB limit), and there is no size limit for them.

## 7.5 Test code

- Test code is a path whose part relative to the module directory starts with `src/<name>/`, where `<name>` starts with `test` or ends with `Test` (e.g. `src/test`, `src/testFixtures`, `src/integrationTest`).
- Test code is not listed by default. It is listed only with `--include-tests` (`includeTests: true` in the config file).
- Files removed by an exclude glob (such as tests under `build/generated`) are not included even with `--include-tests`.
- Each listed file has a flag telling whether it is test code (`isTestCode`).

## 7.6 Encoding and path form

- Sources are read as bytes and decoded as UTF-8. No other encoding is tried.
- A leading UTF-8 BOM (`EF BB BF`) is skipped and is not part of the content of line 1.
- Bytes that cannot be decoded as UTF-8 are replaced with U+FFFD, and line classification and parsing continue. One `ENCODING_INVALID` warning per file is recorded, with the line number of the first replacement. Line breaks are decided by the LF and CR bytes, so replacement does not change the line count.
- Relative paths use `/` separators on every OS and are made by joining the directory entry names as they are. Relative paths, signatures and glob matching in the outputs all use this form.
- Paths in the settings the user gave (the settings in `run.json`, "Settings used" in `report.md`, the output directory in the terminal summary) stay OS-native absolute paths ([chapter 12](12-outputs.md)).

## 7.7 Line breaks

- LF, CRLF and a lone CR each end a line (as in the Java Language Specification). CRLF is one line break.
- The number of physical lines is the number of line breaks, plus one line if characters follow the last line break. An empty file has 0 lines. No empty line is added at the end of a file that ends with a line break.
- For each file, code + comment + blank always equals the number of physical lines counted from the line-break bytes. This also holds for files whose last line has no line break. If they differ, it is an internal error (exit code 3).
- The kinds of line break used in the file (the set of `LF`, `CRLF`, `CR`) and whether it has a BOM are recorded.

## 7.8 Line classes CODE, COMMENT, BLANK

Every line of every `.java` file is classified by a state machine that does not use the syntax tree (`StateMachineLineClassifier`), reading one character at a time. There are five states, "normal", "in block comment", "in string", "in char literal" and "in text block", carried over line boundaries.

| State | Characters | Action |
|---|---|---|
| normal | `//` | has comment; the rest of the line is not read |
| normal | `/*` | has comment; enter block comment (also `/**` Javadoc) |
| normal | `"""` followed only by whitespace to the end of the line | has code; enter text block (the rest of the line is not read) |
| normal | `"` | has code; enter string |
| normal | `'` | has code; enter char literal |
| normal | non-whitespace character | has code |
| block comment | `*/` | has comment; back to normal |
| block comment | non-whitespace character | has comment |
| string / char literal | any character | has code. `\` skips the next character too. The closing quote returns to normal |
| text block | `\` | has code; skips the next character too (`\"""` does not close) |
| text block | `"""` | has code; back to normal |
| text block | non-whitespace character | has code |

- An unclosed string or char literal returns to the normal state at the end of its line (syntax errors are left to the parser).
- Whitespace is any character for which `Character.isWhitespace` or `Character.isSpaceChar` is true (space, tab, form feed and Unicode space characters).
- The class of a line: `CODE` if it has code; otherwise `COMMENT` if it has comment; otherwise `BLANK` (a whitespace-only or empty line). A line with both code and comment is `CODE`.
- `//` and `/*` inside strings, char literals and text blocks are not comments. Quotes inside comments are not strings.
- Inside a text block, whitespace-only lines are `BLANK` and all other lines are `CODE`. Whitespace-only lines inside a block comment are also `BLANK` (both as in cloc; 7.12).

The line classification of each file (`FileLineProfile`) has the following.

| Item | Content |
|---|---|
| `relativePath` | The path relative to the project root |
| `lineClasses` | The class of each physical line (as long as the number of physical lines) |
| `totals` | The totals of code, comment and blank |
| `hasBom` | Whether the file starts with a BOM |
| `lineTerminators` | The set of kinds of line break used |
| `decodedText` | The text without the BOM, with undecodable bytes replaced with U+FFFD |
| `diagnostics` | Diagnostics (`ENCODING_INVALID`) |
| `readFailureReason` | The reason the file could not be read (null if it was read; 7.11) |

## 7.9 Method ranges

Each "declaration treated as a method" collected by parsing ([chapter 8](08-signatures.md)) gets a range (start line to end line).

### Declarations treated as methods

| Declaration | Kind (`kind`) |
|---|---|
| Ordinary methods (including those without a body, `abstract` and `native` methods, abstract interface methods, and `default`, `static` and `private` interface methods) | `METHOD` |
| Constructors | `CONSTRUCTOR` |
| Compact constructors of records | `COMPACT_CONSTRUCTOR` |
| Annotation type elements | `ANNOTATION_ELEMENT` |

- The targets are the members of top-level types and named nested types (member classes), and the methods inside enum constant bodies. Methods of named nested types and methods inside enum constant bodies are each independent methods.
- Constructors are treated the same as methods (they are counted in the three in-method classes, and reachability follows them). So are compact constructors of records.
- Lambdas, anonymous classes, local classes, local records and local enums inside a method (and the methods inside them) are not collected as methods themselves; their lines belong to the range of the enclosing method. The calls inside them also belong to the enclosing method ([chapter 9](09-call-graph.md)).
- Field initialisers and initializer blocks (including `static {}`) are not methods. The lambdas and anonymous classes inside them (and the methods inside those) are not methods either; all their lines are outside every method range.

### Ranges

- A range runs from the line of the declaration's first token (the earliest of annotations, modifiers, type parameters, return type and name) to the line of the closing brace of the body. Without a body, it runs to the line of the trailing `;` (for an annotation type element, including the `default` value).
- The declaration line, annotation lines and the closing-brace line are inside the range (in-method code).
- Javadoc and comments are not part of the range. However, by the rules of 7.10, the Javadoc just before a method belongs to that method.
- The `startLine` and `endLine` of a method record the syntactic range as it is, and always `startLine ≤ endLine`. Processing that finds the enclosing method from a line number (such as deciding the caller) uses this syntactic range.

### Code outside method ranges

The following `CODE` lines are in no method range and are out-of-method.

- `package` and `import` lines
- Type declaration lines (including the record component list) and the declaration lines of named nested types (`class Inner {` and so on)
- Field declarations and initialisers (including the lambdas and anonymous classes inside them)
- Initializer blocks (including `static {}`)
- The list of enum constants (except the ranges of methods in constant bodies)
- The closing braces of types

## 7.10 Line attribution (in-method, out-of-method, unattributed)

Every line is assigned to exactly one of the six classes, in-method (code, comment, blank) and out-of-method (code, comment, blank), or to unattributed, with nothing missed and nothing duplicated. For each file, this is decided in the following order.

1. **Owner**: the method ranges are sorted by start line (then start column), and the owner of each line is "the earliest-starting method whose range contains the line". When two method ranges cover one line, the line belongs to the method that starts first. A method that owns no line (one that fits on the same line as the previous method) has `inMethod` 0, and no comment or blank line belongs to it either.
2. **Backwards**: from the last line to line 1, as follows.
   - A line with an owner belongs to that method (in-method), whatever its class (`CODE`, `COMMENT`, `BLANK`).
   - A `CODE` line without an owner is out-of-method.
   - A `COMMENT` or `BLANK` line without an owner gets the same destination as the first following line that either "has an owner" or "is a `CODE` line without an owner". If there is none, it is unattributed.

In other words, comment and blank lines belong to the code that follows them. The comment and blank lines from the line after the closing brace of one method up to the line just before the first line of the next method's range belong to that next method.

| Line | Destination |
|---|---|
| Comment and blank lines inside a method range | that method (in-method) |
| Javadoc, comments and blank lines just before a method | that method (in-method) |
| Annotation lines of a method | that method (inside its range) |
| Comments and blank lines just before a field | out-of-method (the field line is code) |
| The licence header at the top of a file | out-of-method (the `package` line is code) |
| Comments and blank lines between the last method and the closing brace of the type | out-of-method (the closing-brace line is code) |
| Comments and blank lines after the last code line of the file | unattributed |

Check: for each file, "sum of `inMethod` of the methods + out-of-method + unattributed = file total" is checked for each of code, comment and blank; if it does not hold, it is an internal error (exit code 3). A method range that goes beyond the number of lines of the file is also an internal error.

The measurement of each file (`FileMeasurement`) has the relative path, the six in-method (sum over the file's methods) and out-of-method classes, unattributed, the parse result (`PARSED`, `UNPARSED`), and the reason the file could not be parsed (only for `UNPARSED`).

### Alternatives rejected

| Decision | Alternatives rejected | Reason |
|---|---|---|
| Constructors are treated the same as methods | Making constructors out-of-method / switching by a setting | Constructor code is also feature code, and reachability can follow it. A switch would make the counting vary from user to user |
| Comment and blank lines belong to the code that follows them | Attributing only Javadoc to the method / only up to one adjacent blank line | The rule is simple, and a method's leading comments are counted together with the method. Every line is decided by one rule |

## 7.11 Files that cannot be parsed

Line classification (7.8) is always done, even for files that cannot be parsed. Such a file is recorded as unparsed (`UNPARSED`) with the reason, and analysis of the other files continues. Unparsed files do not change the exit code from 0.

| Case | Treatment | Reason (`parseFailureReason`) |
|---|---|---|
| The file cannot be read (an I/O error: deleted, no permission and so on) | unparsed with 0 lines | `cannot read file: <exception simple class name>` (without the absolute path) |
| Bracket nesting (`(`, `{`, `[`) deeper than 1,000 levels | unparsed without parsing | `nesting too deep: <depth> levels of brackets (limit 1000)` |
| Syntax error (the result has at least one problem) | unparsed | first line of the text of JavaParser's first problem |
| An unexpected runtime exception inside the parser | unparsed | first line of `parser failed: <exception>` |
| `StackOverflowError` while parsing | unparsed | `nesting too deep: stack overflow while parsing` |
| `StackOverflowError` while walking the syntax tree | unparsed | `nesting too deep: stack overflow while walking the syntax tree` |

- All lines of an unparsed file are out-of-method (`inMethod` 0, `outsideMethod` = file total, `unattributed` 0), and no methods or types are recorded. One `PARSE_FAILED` warning per file is recorded (its text is the reason, processed for display because it may contain source fragments; [chapter 15](15-diagnostics.md)).
- Unparsed files are not used for reachability analysis. In allocation, all lines of the file go to the `UNPARSED` bucket ([chapter 11](11-allocation.md)).
- How bracket nesting is counted: before parsing, the deepest nesting of `(`, `{` and `[` in the text (`decodedText`) is counted. Brackets inside comments, strings, char literals and text blocks are not counted. Excess closing brackets do not take the depth below 0.
- Parsing uses JavaParser 3.29.0 with the language level set to Java 25 ([chapter 18](18-tech-stack.md)). The syntax tree is built only once per file and reused by measurement and the call graph.
- Parsing and syntax tree walking run one file at a time on a single dedicated thread with a 64 MB stack (a daemon, named `fsa-parser`). Only a `StackOverflowError` raised there is caught, and it makes that file unparsed.
- Other `Error`s such as `OutOfMemoryError`, and violations of internal invariants, are not caught; they are internal errors (exit code 3).

## 7.12 Relation to cloc

Line classification follows the same approach as cloc, an existing line-counting tool, and is checked against it (the comparison tests are in [chapter 19](19-development.md)). Where they disagree, fsa decides as follows.

| Point | Decision | Relation to cloc |
|---|---|---|
| Whitespace-only lines inside text blocks and block comments | `BLANK` | Follows cloc |
| `//` and `/*` inside strings and text blocks | Not comments | Correctness first (may differ from cloc) |
| Lone CR (`\r`) | Counted as a line end (as in the Java Language Specification) | cloc does not treat a lone CR as a line end. Files that use only CR, or mix CR in, have different line counts (a known difference) |

- The policy is: follow cloc only in counting blank lines, and put correctness first in recognising comment markers.
- Known differences are kept as a list (file, class, reason), and the comparison tests accept only the differences in that list. For users they are shown as known limitations ([chapter 2](02-scope.md)).
