# Guide to reading the output

[日本語](report-guide.md)

This guide explains how to read the output of Feature Scale Analyzer (fsa) 0.1.5: how the size of each feature is counted and split, and when lines go to each bucket (PLATFORM, UNREACHED, UNATTRIBUTED, UNPARSED) and when a call is unresolved for each reason (NOT_IN_SOURCE and so on).

- The rules here follow the behavior of the 0.1.5 sources (`src/main/java/cherry/fsa/`).
- Most examples come from the sample in which the tool measures itself, [`samples/self-analysis/output/20261130T130149Z-f318c259/`](../samples/self-analysis/output/20261130T130149Z-f318c259/) (called "the sample" below).
- The small examples (the [worked example](#37-worked-example) and the [examples per reason](#73-examples-per-reason)) were checked by running the 0.1.4 JAR on them.
- The options, the definition files and the list of output files are also described in [Reading the output in the README](../README.en.md#reading-the-output).
- The full design document, covering every rule and field, is in [`spec/en/`](spec/en/00-README.md).

## Contents

1. [What is counted](#1-what-is-counted)
2. [Line attribution: in a method, outside methods, unattributed](#2-line-attribution-in-a-method-outside-methods-unattributed)
3. [How the size of a feature is computed](#3-how-the-size-of-a-feature-is-computed)
4. [Reading each bucket](#4-reading-each-bucket)
5. [Share kinds, reach kinds and implicit roles](#5-share-kinds-reach-kinds-and-implicit-roles)
6. [How platform rules match](#6-how-platform-rules-match)
7. [Unresolved calls and external calls](#7-unresolved-calls-and-external-calls)
8. [Output files and tracing a number](#8-output-files-and-tracing-a-number)
9. [Settings that change the numbers](#9-settings-that-change-the-numbers)
10. [Diagnostics](#10-diagnostics)
11. [Known limitations](#11-known-limitations)
12. [FAQ](#12-faq)

## 1. What is counted

The tool counts the `.java` files under the project root. By default it does not count test code (under `src/test*` and `src/*Test` of a module) or anything under `**/build/**` and `**/target/**` (change this with `--include-tests`, `--exclude` and so on).

Each physical line of a file is one of three classes.

| Line class | Which lines |
|---|---|
| code | Lines that contain code. A line with both code and a comment is code |
| comment | Lines with only a comment (including lines with only `/*` or `*/`, and lines with text inside `/** ... */`) |
| blank | Lines with only white space. White-space-only lines inside a block comment or a text block are also blank |

- LF, CRLF and a lone CR all end a line. A last line without a line terminator is still a line. A leading UTF-8 BOM is not counted.
- `//` and `/*` inside string literals, character literals and text blocks are not comments.
- Only the handling of a lone CR differs from cloc (see [Known limitations in the README](../README.en.md#known-limitations)).

Every line then goes to exactly one target, and the tool always checks, separately for code, comment and blank, that:

```text
sum of the features + PLATFORM + UNREACHED + UNATTRIBUTED + UNPARSED = grand total
```

- The check uses exact fractions before rounding. If it fails, the tool still writes every output, exits with code 2, and adds a table of the exact sum of each target to `report.md`.
- The result is in the "Reconciliation" section of `report.md` and in `result/reconciliation.json`.

## 2. Line attribution: in a method, outside methods, unattributed

Before allocation, the tool decides which method each line belongs to. A **method** here is one of these declarations:

- In a top-level type or a named nested (member) type: an ordinary method (including abstract methods without a body and default, static and private interface methods), a constructor, the compact constructor of a record, or an element of an annotation type
- A method inside the body of an enum constant (`RED { ... }`); its declaring type is `<enum FQCN>$<constant name>`

Some things are not treated as methods:

- Lambda expressions, anonymous classes and local classes (classes and records declared inside a method) are lines of the enclosing method. Methods written inside them also count as lines of the enclosing method.
- Anonymous classes in field initializers and initializer blocks are lines outside methods.
- An implicit default constructor and the static initializer (`<clinit>`) are used to compute reach ([3.2](#32-reach-which-methods-a-feature-reaches)) but have no lines.

### How the owner of a line is decided

1. **Method range**: from the line of the first annotation (or, without one, of the modifiers, type parameters or declaration) to the line of the closing brace of the body (or of the `;` when there is no body). The Javadoc is not part of the range. Every line in the range, including comments and blank lines, belongs to the method. A line inside two ranges belongs to the method that starts first.
2. **Comments and blank lines outside ranges**: they belong to the same place as the first line below them that is either a line of a method range or a code line outside ranges.
   - The Javadoc and blank lines just before a method belong to that method. In the sample, the range of `AllocationEngine#allocate(...)` is only line 33, but with the blank line and the 6 Javadoc lines before it the method has "code 1, comment 6, blank 1" (`startLine`, `endLine` and `inMethod` in `intermediate/methods.jsonl`).
   - The license header at the top of a file belongs, like the following `package` line (a code line outside ranges), outside methods.
   - Comments between the last method and the closing brace of the class belong, like the closing brace, outside methods.
3. **Unattributed**: comments and blank lines that have neither a method line nor a code line outside ranges below them. In practice these are the comments and blank lines after the last code line of a file (such as a comment at the end of a file), and every line of a file that has only comments and blank lines.

So for every file (`inMethod`, `outsideMethod`, `unattributed` and `totals` in `intermediate/files.jsonl`):

```text
sum of the lines of each method + lines outside methods + unattributed lines = lines of the file
```

Lines outside methods are `package`, `import`, type declaration lines, fields, enum constants and closing braces, together with the comments and blank lines that belong to them. Declaration lines and fields of nested types are also lines outside methods of the file (they are grouped per file, not per type).

## 3. How the size of a feature is computed

### 3.1 The overall flow

1. **Measuring size**: count the lines of each file, parse it to collect methods and types, and decide the owner of each line ([2](#2-line-attribution-in-a-method-outside-methods-unattributed)).
2. **Reachability analysis**: build the call graph and find the methods reached from the entry points of each feature ([3.2](#32-reach-which-methods-a-feature-reaches)).
3. **Allocation and output**: for each file, split its lines among the features and buckets ([3.3](#33-allocation-order-per-file)), then add them up and write the output.

`fsa report --run-dir` redoes only step 3 from the saved intermediate data ([8.7](#87-redoing-with-report---run-dir)).

### 3.2 Reach: which methods a feature reaches

- **Entry points**: the methods written in the entry point definition. A selector without arguments matches every overload with that name. If no method matches, the tool warns with `ENTRYPOINT_NOT_FOUND` and continues (the feature reaches nothing from that entry point).
- **Call edges**: each resolved call expression (one line of `intermediate/callsites.jsonl`) becomes an edge "caller -> callee". A call to an overridable method is expanded to the overriding methods. A call to an abstract method also gets an edge to the declaration, and each resource of a try-with-resources statement is treated as an implicit call to `close()` ([7.2](#72-expansion-to-overrides-and-dispatchtargetcount)). Unresolved calls (`unresolved.jsonl`) are not edges.
- **Who the caller is**:
  - A call inside a lambda expression, an anonymous class or a local class is a call from the enclosing method.
  - A call in an instance field initializer or an instance initializer block is a call from every constructor that does not delegate with `this(...)` (or from the synthetic default constructor if none is written).
  - A call in a static field initializer or a static initializer block, and the creation of an enum constant, are calls from `X#<clinit>()`.
  - An implicit `super()` is a call to the parent constructor when the parent class is in the sources.
- **Static initialization**: reaching any member of class X also reaches `X#<clinit>()`, and `X#<clinit>()` also reaches the `<clinit>()` of the parent class. So calls in static field initializers are reached as soon as the class is used.
- **Implicit links**: getters, setters and injection constructors that nobody calls (calls from themselves do not count) are linked to every feature that reached another method of the same class (the same declaring type; a nested type is a different class) as an entry point or through a call. Their reach kind is `IMPLICIT_CLASS_FALLBACK`. Traversal continues from them, and this repeats until nothing new is reached. See [5](#5-share-kinds-reach-kinds-and-implicit-roles) for how getters, setters and injection constructors are recognized.
- **Call count `callCount`**: the number of call sites whose callee is the method, among the callers the feature reached (including synthetic and linked ones). A single expression expanded to several overrides counts 1 for each of them. An expression in a field initializer counts once per constructor. It is used only by `CALL_COUNT`.
- **Shortest path `shortestPath`**: the path with the fewest calls from an entry point to the method. When several paths have the same length, the caller with the smallest signature in lexicographic order is chosen at each step. It may contain synthetic methods such as `<clinit>()`.

The result is in `intermediate/reach.jsonl`, one line per pair of feature and method. Methods that no feature reaches do not appear there.

### 3.3 Allocation order per file

The lines of each file go to their targets in this order. Lines whose target was decided in an earlier step are not handled again.

```mermaid
flowchart TD
  A["File"] --> B{"Matches a file-level platform rule?"}
  B -- yes --> P["All lines to PLATFORM"]
  B -- no --> C{"Parsed?"}
  C -- no --> U["All lines to UNPARSED"]
  C -- yes --> D["Lines of each method: PLATFORM if a class or method rule matches, else split among the features that reach it, else UNREACHED"]
  D --> E["Lines outside methods: split per line class by the ratio of where the method lines of the file went"]
  E --> F["Unattributed lines to UNATTRIBUTED"]
```

The same in words:

1. **File-level platform**: if the file matches a file-level rule (`file:` glob) of the platform code definition, every line of the file (in methods, outside methods and unattributed) goes to PLATFORM, and the file is done. This also applies to a file that could not be parsed (it still appears in the list of unparsed files).
2. **Unparsed**: if the file could not be parsed, every line goes to UNPARSED, and the file is done.
3. **Lines of each method**, decided method by method:
   1. If a class-level or method-level platform rule matches, all lines of the method go to PLATFORM. They are not split among features even if features reach the method.
   2. If no feature reaches the method, its lines go to UNREACHED.
   3. Otherwise they are split among the features that reach it ([3.4](#34-splitting-the-lines-of-a-method)).
4. **Lines outside methods** are split by the ratio from step 3 ([3.5](#35-splitting-the-lines-outside-methods)).
5. **Unattributed lines** go to UNATTRIBUTED.

Platform rules do not change reach (`reach.jsonl`). A method called from a platform method is split among the features that reach it as usual, unless it matches a rule itself.

### 3.4 Splitting the lines of a method

If one feature reaches a method, all of its lines belong to that feature. If several do, the lines are split by the ratio of the weights of the allocation mode (`--allocation`). The same ratio is used for code, comment and blank.

| Mode | Weight of each feature |
|---|---|
| `EQUAL_REACH` (default) | 1 for every feature (split equally by the number of features that reach the method). Features that reach it through an implicit link count too |
| `CALL_COUNT` | The `callCount` of that feature. A feature whose reach kind is `ENTRY_POINT` or `IMPLICIT_CLASS_FALLBACK` gets `callCount + 1` |

If the weights sum to 0 under `CALL_COUNT`, the method is split equally and the diagnostic `EQUAL_SPLIT_FALLBACK` (INFO) is recorded.

### 3.5 Splitting the lines outside methods

Lines outside methods are split by **the ratio of how many method lines of the same file went to each target**. The ratio is taken separately for each line class.

```text
lines outside methods that target T receives (line class c)
  = lines outside methods (c) x method lines that T received (c) / all method lines of the file (c)
```

- The targets that form the ratio are features, PLATFORM (per rule) and UNREACHED. The PLATFORM share is counted for the rule id of the methods it came from, so even a class-level rule can show fractions in the per-rule values of `report.md` (for example code 50.45 for `library-callback-type-name-cache` in the sample).
- If the method lines of the file have 0 lines of some class (for example, no blank lines inside any method), the code ratio is used instead. If code is also 0 (the file has no methods), those lines go to UNREACHED.
- So files without methods (enums with only constants, records without explicit methods, `package-info.java` and so on) and files whose methods are all unreached put all of their lines outside methods into UNREACHED.
- The share kind of lines outside methods that a feature receives is always `ALLOCATED`.

### 3.6 Exact fractions and display rounding

- All values are computed as exact fractions. In jsonl, json and csv, `code`, `comment`, `blank` and similar values are reduced fractions written as strings (`"3/2"`, or `"2"` for an integer).
- Display values (`codeDisplay` and so on, and the numbers in `report.md`) are rounded half up (HALF_UP; 0.005 becomes 0.01) to two decimal places.
- The sum of rounded values can differ from the grand total by about 0.01. Then the "Reconciliation" section of `report.md` adds a note, and `displayRoundingNotes` in `reconciliation.json` holds the line class, the displayed sum, the grand total and the difference. This does not affect the check with exact values.

In the sample the displayed sums match the grand totals, so there is no note (`displayRoundingNotes` in `reconciliation.json` is empty). When they differ, the note in `report.md` looks like this with `--lang en` (the numbers are an example):

```text
Note: values are shown rounded half up to two decimal places. Because of rounding, the displayed sum differs from the total as follows (the reconciliation with exact values is not affected).
- code: displayed sum 1000.01, total 1000, difference -0.01 (due to rounding; the exact values match)
- blank: displayed sum 200.01, total 200, difference -0.01 (due to rounding; the exact values match)
```

### 3.7 Worked example

Take this `Calc.java`. Both feature A and feature B reach `add` (A's entry point calls it twice, B's once), and nothing calls `legacySum`.

```java
package demo;

import java.util.ArrayList;
import java.util.List;

/** Keeps a running total. */
public class Calc {
    private final List<Integer> values = new ArrayList<>();

    /** Adds a value. */
    public void add(int v) {
        values.add(v);
    }

    // Old API, no longer called.
    int legacySum() {
        int sum = 0;
        for (int v : values) {
            sum += v;
        }
        return sum;
    }
}
// end of file
```

**Step 1: attribution** (lines numbered from 1)

| Line | Content | Class | Belongs to |
|---|---|---|---|
| 1 | `package demo;` | code | outside methods |
| 2 | blank | blank | outside methods (belongs with line 3) |
| 3–4 | `import` | code | outside methods |
| 5 | blank | blank | outside methods (belongs with line 7) |
| 6 | Javadoc | comment | outside methods (belongs with the type declaration on line 7) |
| 7–8 | type declaration, field | code | outside methods |
| 9–10 | blank, Javadoc | blank, comment | `add` (belongs with line 11) |
| 11–13 | `add` | code | `add` |
| 14–15 | blank, comment | blank, comment | `legacySum` (belongs with line 16) |
| 16–22 | `legacySum` | code | `legacySum` |
| 23 | `}` | code | outside methods |
| 24 | `// end of file` | comment | unattributed (no code line below it) |

| Part | code | comment | blank |
|---|---:|---:|---:|
| `add` | 3 | 1 | 1 |
| `legacySum` | 7 | 1 | 1 |
| outside methods | 6 | 1 | 2 |
| unattributed | 0 | 1 | 0 |
| file total | 16 | 4 | 4 |

**Step 2: method lines (EQUAL_REACH)**

- `add`: split equally between the two features. A and B each get code 3/2, comment 1/2, blank 1/2 (share kind `ALLOCATED`).
- `legacySum`: no feature reaches it, so UNREACHED gets code 7, comment 1, blank 1.

**Step 3: lines outside methods**

The method lines add up to code 10, comment 2, blank 2.

| Target | code (6 lines) | comment (1 line) | blank (2 lines) |
|---|---|---|---|
| A | 6 x (3/2) / 10 = 9/10 | 1 x (1/2) / 2 = 1/4 | 2 x (1/2) / 2 = 1/2 |
| B | 9/10 | 1/4 | 1/2 |
| UNREACHED | 6 x 7 / 10 = 21/5 | 1 x 1 / 2 = 1/2 | 2 x 1 / 2 = 1 |

**Step 4: unattributed lines**: comment 1 goes to UNATTRIBUTED.

**Result for this file**

| Target | code | comment | blank |
|---|---:|---:|---:|
| A | 3/2 + 9/10 = 12/5 (2.40) | 1/2 + 1/4 = 3/4 (0.75) | 1/2 + 1/2 = 1 |
| B | 12/5 (2.40) | 3/4 (0.75) | 1 |
| UNREACHED | 7 + 21/5 = 56/5 (11.20) | 1 + 1/2 = 3/2 (1.50) | 1 + 1 = 2 |
| UNATTRIBUTED | 0 | 1 | 0 |
| Total | 16 | 4 | 4 |

`result/shares.csv` has these lines for the file (the `runId` column is left out):

```text
target,featureId,bucket,signature,relativePath,shareKind,matchedRuleId,code,comment,blank,lineScope
FEATURE,A,,,src/main/java/demo/Calc.java,ALLOCATED,,9/10,1/4,1/2,OUTSIDE_METHOD
FEATURE,A,,demo.Calc#add(int),src/main/java/demo/Calc.java,ALLOCATED,,3/2,1/2,1/2,IN_METHOD
FEATURE,B,,,src/main/java/demo/Calc.java,ALLOCATED,,9/10,1/4,1/2,OUTSIDE_METHOD
FEATURE,B,,demo.Calc#add(int),src/main/java/demo/Calc.java,ALLOCATED,,3/2,1/2,1/2,IN_METHOD
BUCKET,,UNREACHED,,src/main/java/demo/Calc.java,,,21/5,1/2,1,OUTSIDE_METHOD
BUCKET,,UNREACHED,demo.Calc#legacySum(),src/main/java/demo/Calc.java,,,7,1,1,IN_METHOD
BUCKET,,UNATTRIBUTED,,src/main/java/demo/Calc.java,,,0,1,0,UNATTRIBUTED
```

**With CALL_COUNT**: in `reach.jsonl` the `callCount` of `add` is 2 for A and 1 for B (both reach kinds are `DIRECT`, so no 1 is added). The lines of `add` are split 2:1, so A gets code 2 and B gets code 1. The 6 code lines outside methods go 6 x 2 / 10 = 6/5 to A, 6 x 1 / 10 = 3/5 to B and 21/5 to UNREACHED.

**After deleting `legacySum`**: `add` is the only method, so all 6 code lines outside methods are split between A and B (3 each). A's code becomes 3/2 + 3 = 9/2 (4.50), more than the 2.40 before (see the [FAQ](#12-faq)).

## 4. Reading each bucket

| Bucket | Lines it receives | `lineScope` in `shares` |
|---|---|---|
| PLATFORM | Every line of files that match a file-level platform rule; the lines of methods that match a class-level or method-level rule, and the share of lines outside methods by that ratio | `WHOLE_FILE`, `IN_METHOD`, `OUTSIDE_METHOD` |
| UNREACHED | The lines of methods that no feature reaches, and the share of lines outside methods by that ratio; the lines outside methods of files without methods | `IN_METHOD`, `OUTSIDE_METHOD` |
| UNATTRIBUTED | Unattributed comments and blank lines ([2](#2-line-attribution-in-a-method-outside-methods-unattributed)) | `UNATTRIBUTED` |
| UNPARSED | Every line of files that could not be parsed | `WHOLE_FILE` |

### PLATFORM (platform and common code)

- Lines that match the platform code definition (`--platform`). They are not split among features. Without a definition it is 0.
- The "Platform and common code" section of `report.md` shows the value per rule (`matchedRuleId` in `result/shares.*`). Each line counts for only the first rule that matches ([6](#6-how-platform-rules-match)).
- Use it to keep common parts out of the feature values. Putting too much into it makes the features look small.

### UNREACHED

Methods that no entry point of any feature leads to. This is not always "unused code": methods called in ways the tool cannot follow land here too. The common causes, including the ones actually present in the sample (UNREACHED is 103.87 code lines, 0.7%), are:

| Cause | Why it is not reached | Example in the sample | What to do |
|---|---|---|---|
| Methods that nobody calls | There is no call expression in the sources | `DocumentNode#column()` | Delete them if they are not used |
| Private constructors of classes with only static methods | Written to prevent instantiation; nobody calls them | `DisplayRounding#<init>()`, `ReportRows#<init>()` and others (1 line each) | Leave them, or use a method-level platform rule (`X#<init>()`) |
| Helpers used only by tests | Test code is not read by default, so there is no caller | `ClasspathSpec#empty()`, `ParsedSources#empty()`, `ScanRequest#of(java.nio.file.Path)` | Delete or leave them. With `--include-tests` the test code is counted too (the grand total grows), and the test code itself is UNREACHED unless test methods are entry points |
| Limits of lambda type inference | The type solver cannot infer the type of a lambda parameter, so calls inside the lambda are unresolved and their callees get no edge | `PlatformMatcher#packageOf(java.lang.String)`, `simpleName(...)` (`RESOLVER_ERROR`), `IntermediateData$UnparsedFile#<init>(...)` (`NOT_IN_SOURCE`) | Check the caller and the expression in `unresolved.jsonl`. If needed, add the callee to the entry points of the feature |
| Methods called by a library | The call is inside the library (including the JDK), not in the sources | `DefaultAllocationEngine$RatioKey#compareTo(...)` (called by `TreeMap`); the JavaParser, Jackson and SnakeYAML callbacks in the platform definition of the sample | Use a class-level platform rule, or add them to the entry points of the feature |
| DI wiring methods and constructors | The framework (such as Spring) calls them, so there is no caller in the sources | The sample avoids this by making the `@Bean` methods of `FsaConfiguration` entry points (see the [sample README](../samples/self-analysis/README.md), in Japanese) | Add the wiring methods to the entry points of the features that use them |
| Files without methods, or with no reached method | The lines outside methods have no ratio to follow, or the ratio is all UNREACHED ([3.5](#35-splitting-the-lines-outside-methods)) | Enums with only constants. In the sample, `report/Format.java` and `suggest/TriggerKind.java` (7 lines each) remain UNREACHED (`core/Bucket.java` and others are PLATFORM through the file-level rule `core-model`) | If they are used, use a file-level platform rule (a class-level rule leaves the lines outside methods) |
| Overrides called only through `Object` | Calls whose receiver type is `Object` are not expanded to overrides in the sources (`toString`, `equals`, `hashCode` and so on) | — | If needed, add them to entry points or use a method-level platform rule |

Declarations of abstract methods in interfaces, abstract classes and enums, and `close()` called implicitly by try-with-resources, are reached when they are called (from 0.1.4; see [7.2](#72-expansion-to-overrides-and-dispatchtargetcount)). Up to 0.1.3, neither had an edge and both went to UNREACHED.

How to check:

- The lines of `result/shares.*` with `bucket` `UNREACHED` and `lineScope` `IN_METHOD` list the unreached methods.
- Look in `intermediate/unresolved.jsonl` for the expression that should call the method (was it left unresolved?).
- Check that the calling method appears in `reach.jsonl`.

### UNATTRIBUTED

- The comments and blank lines after the last code line of a file, and every line of files that have only comments and blank lines ([2](#2-line-attribution-in-a-method-outside-methods-unattributed)).
- Its code is always 0. It is usually small and can be ignored. It is 0 in the sample.

### UNPARSED

- Every line of files that could not be parsed. No methods or calls are taken from them, so reach through such a file is cut as well.
- Main causes: syntax errors, enums declared inside a method (local enums; the parser JavaParser 3.28.2 does not accept them), files with brackets nested more than 1,000 levels, a stack overflow while parsing, and unreadable files (recorded with 0 lines).
- The reason appears in "Files that could not be parsed" under "Items to review" in `report.md`, in `parseFailureReason` of `intermediate/files.jsonl`, and in the diagnostic `PARSE_FAILED`.
- Bytes that are not valid UTF-8 are replaced with U+FFFD and the tool continues, so they alone do not make a file unparsed (diagnostic `ENCODING_INVALID`).

## 5. Share kinds, reach kinds and implicit roles

### Share kinds (`shareKind`)

Lines that go to a feature are summed in three parts (`directCode`, `allocatedCode` and `implicitCode` in `features.*`; jsonl and json also have the comment and blank parts). The three add up to the size of the feature.

| Kind | Lines |
|---|---|
| `DIRECT` | Lines of methods reached by only one feature (reach kind `ENTRY_POINT` or `DIRECT`) |
| `ALLOCATED` | Lines of methods split among several features (reach kind `ENTRY_POINT` or `DIRECT`), and lines outside methods |
| `IMPLICIT` | Lines received from methods whose reach kind is `IMPLICIT_CLASS_FALLBACK` (`IMPLICIT` even when split among several features) |

Lines that go to a bucket have no `shareKind` (empty).

### Reach kinds (`reachKind`)

One per pair of feature and method (`reach.jsonl`).

| Kind | Meaning |
|---|---|
| `ENTRY_POINT` | An entry point of the feature |
| `DIRECT` | Reached by following call edges |
| `IMPLICIT_CLASS_FALLBACK` | Reached through an implicit link ([3.2](#32-reach-which-methods-a-feature-reaches)) |

### Implicit roles (`implicitRole`)

One per method (`methods.jsonl`). The first one that applies, from the top, is used.

| Role | How it is decided |
|---|---|
| `ENTRY_POINT` | Matches an entry point of some feature |
| `INJECT_CONSTRUCTOR` | A constructor with parameters in a type with a Spring component mark (`@Component`, `@Service`, `@Configuration` and so on, including composed annotations in the sources), or a constructor with `@Autowired` |
| `GETTER_SETTER` | A non-static ordinary method that is a getter (`get`, or `is` returning boolean, followed by an upper-case letter; no parameters; the body is only `return x;` or `return this.x;` where x is a field of the type) or a setter (`set` followed by an upper-case letter; one parameter; void; the body is only `this.x = p;` or `x = p;`) |
| `NORMAL` | Anything else |

Only `INJECT_CONSTRUCTOR` and `GETTER_SETTER` are linked implicitly. `NORMAL` methods (for example the private constructor of a class with only static methods) are not.

## 6. How platform rules match

The syntax is described in [the platform code definition in the README](../README.en.md#platform-code-definition-yaml--json--csv). Matching works as follows.

| Granularity | Syntax | What it matches |
|---|---|---|
| File | `file: "<glob>"` | Files whose path relative to the project root (separated by `/`) matches the glob. Only `**`, `*` and `?` are allowed |
| Class | `class: { fqcn: ... }` | Methods whose declaring type has that FQCN, or is a type nested in it (`FQCN$...`) |
| Class | `class: { package: ... }` | Methods whose declaring type is in that package or one of its subpackages |
| Class | `class: { suffix: ... }` | Methods whose declaring type has a simple name (the innermost name for a nested type) ending with that text |
| Class | `class: { annotation: ... }` | Methods whose declaring type itself has an annotation with that FQCN (a mark on an enclosing type is not inherited) |
| Method | `method: "<type FQCN>#<name>(<parameter types>)"` | Methods with that signature. Without the parameters, every overload with that name. Constructors are `#<init>(...)` |

- **File-level rules are checked first.** The file-level rules are checked in the order written, and the whole file counts for the first one that matches. If none matches, the class-level and method-level rules are checked for each method in the order written, and the method counts for the first one that matches.
- **Class-level and method-level rules apply only to method lines.** Lines outside methods (`import`, fields, enum constants, closing braces and so on) are split by the ratio in [3.5](#35-splitting-the-lines-outside-methods). If every method of the file matches a rule, all lines outside methods go to PLATFORM too; but a type without methods (an enum with only constants, a record without explicit methods and so on) stays in UNREACHED even if a class-level rule matches it. To put a whole file into PLATFORM, use a file-level rule (see the comments in the sample `platform.yaml`).
- Methods that match a platform rule are still traversed for reach as usual. Methods they call are split among features unless they match a rule themselves.
- `reachedMethodCount` in `features.*` (the number of reached methods) includes methods that match a platform rule.
- `fsa report --run-dir ... --platform <definition>` reallocates with only the platform definition changed ([8.7](#87-redoing-with-report---run-dir)).

## 7. Unresolved calls and external calls

The tool resolves each call expression with the type solver (the JavaParser symbol solver, which looks for types in the sources, then the JDK, then the dependency JARs), and tries its own resolution when that fails. It never guesses a callee from the name and the number of arguments alone. Each expression ends in one of these results:

| Result | Where it appears | Used for reach |
|---|---|---|
| Edge to a source method | `intermediate/callsites.jsonl` | Yes |
| External call | Only as a count (`call graph: ... external calls` in the `--verbose` log) | No |
| Unresolved call | `intermediate/unresolved.jsonl`, diagnostic `CALL_UNRESOLVED`, "Items to review" in `report.md` | No |
| Ignored (calls to members of local and anonymous classes, array `T[]::new`) | Nowhere | No (those lines are followed as part of the enclosing method) |

### 7.1 External calls and `--classpath`

An **external call** is a call whose callee resolved to a method of the JDK or of a dependency JAR. It also covers calls to implicit members of source types that are not written in the sources (`values()` of an enum, record component accessors and so on). These are not source methods with lines, so they are counted but not turned into edges.

- Exception: when the callee is an overridable JDK or dependency JAR method and source types override it, the call becomes edges to those overrides (for example, with a receiver of the JDK type `Runnable` and a source class `Job` implementing `run()`, an edge to `Job#run()`). This is not done when the declared receiver type is `java.lang.Object` (including unbounded type variables).
- JDK types are resolved with the API of the JDK 25 that runs the tool.
- Dependency JARs are given with `--classpath` (JAR files, or directories with `*.jar` directly inside). Without them, library types are not found, and calls with a library type as receiver or argument become `NOT_IN_SOURCE`. With them, those calls become external calls, and calls whose receiver is a library interface are expanded to the implementations in the sources. In the sample, a `setParent(...)` call on the JavaParser type `TypeSolver` becomes edges to the two source implementations `SafeJarTypeSolver` and `SourceTypeSolver` (`dispatchTargetCount` 2).
- Changing `--classpath` changes the edges and the unresolved calls, so reach and the feature values can change as well.

### 7.2 Expansion to overrides and `dispatchTargetCount`

- A call to an overridable source method becomes edges to every method with a body that actually runs for the declared receiver type and each of its subtypes (duplicates are merged).
- When the statically resolved callee is a source method without a body (an abstract method of an interface, an abstract class or an enum), **an edge to that declaration is added as well**. If the receiver type only inherits the method from a parent interface, the edge goes to the parent's declaration. Calls to default methods and to declarations of types outside the sources (such as `Runnable#run`) are unchanged.
- Static, private and final methods, methods of final classes, constructors and `super.m()` are not expanded.
- When one expression expands to N callees, `callsites.jsonl` has N lines with the same `callSiteId`, one per callee, and each has `dispatchTargetCount` N (counting the abstract declaration; for example, an interface method with two implementations gives 3: the declaration and the two implementations).
- When no callee with a body is found:
  - If the type may be implemented by a lambda, a method reference, an anonymous class or a local class (a type that an anonymous or local class extends or implements, and its parents; or, when the sources contain a lambda or a method reference, a source interface with exactly one abstract method), the call is not unresolved. Only the edge to the abstract declaration is recorded (the implementation's lines are followed as part of the method that creates it).
  - Otherwise the call gets the edge to the abstract declaration and is also unresolved with `NO_IMPLEMENTATION`. The same `callSiteId` appears in both `callsites.jsonl` and `unresolved.jsonl` (with `dispatchTargetCount` 1, counting only the declaration).
- Each resource of a try-with-resources statement is treated as a call to the no-argument `close()` of the static type of the resource (the declared type; for `var`, the type of the initializer; for `try (r)`, the type of the expression; for a type variable, its bound). The call site is at the start of the resource declaration (including `final` and annotations), and each resource is a separate call site. The callee is decided by the same rules as a written `r.close()`: a `close()` of a source type is expanded to overrides, and a `close()` of a JDK or dependency JAR type becomes edges to overrides in source subtypes or an external call. If the type of the resource cannot be found, the call is unresolved (`NOT_IN_SOURCE` and so on).

### 7.3 Examples per reason

These are the values of `reason` in `unresolved.jsonl`. Examples not marked as from the sample were checked by analyzing a small project with 0.1.4.

| Reason | When | Diagnostic severity |
|---|---|---|
| `NOT_IN_SOURCE` | A receiver or argument type is found neither in the sources, nor in the JDK, nor in the dependency JARs | INFO |
| `AMBIGUOUS` | The candidates cannot be narrowed to one callee | WARNING |
| `RECEIVER_UNKNOWN` | The type of the receiver expression is unknown | WARNING |
| `NO_IMPLEMENTATION` | After expansion to overrides, no callee has a body (the edge to the abstract declaration exists separately) | WARNING |
| `RESOLVER_ERROR` | The type solver threw an exception or failed, and the tool's own resolution could not decide either | WARNING |
| `DYNAMIC` | A dynamic call such as reflection | WARNING |
| `NOT_SUPPORTED_YET` | A form not handled yet. Nothing in 0.1.5 assigns this reason (the value only remains in the format) | — |

#### NOT_IN_SOURCE

Using a library type without giving `--classpath`:

```java
import org.example.lib.Client;   // the dependency JAR is not given

Client client = new Client();    // NOT_IN_SOURCE: new Client()
client.send("hi");               // NOT_IN_SOURCE: client.send("hi")
```

- It also appears when type inference stops in the middle of a long `Comparator.comparing(...).thenComparing(...)` chain (sample: `AllocationShare.java:63`), and when an argument type is not found (sample: `new IntermediateData.UnparsedFile(r.relativePath(), ...)` at `IntermediateDataReader.java:392`, where the type of the lambda parameter `r` cannot be inferred).
- A call that resolved to a constructor of a source type but cannot be mapped to a source method is also `NOT_IN_SOURCE`; its diagnostic message is `NOT_IN_SOURCE(unmapped source constructor <type FQCN>): <expression>`.
- What to do: give the dependency JARs with `--classpath`. Calls into library types then become external calls.

#### AMBIGUOUS

When the functional type that a method reference is passed to cannot be determined, so the callee cannot be narrowed to one:

```java
items.sort(Comparator.comparing(Item::name)
        .thenComparing(Item::id, Comparator.reverseOrder()));   // AMBIGUOUS: Item::id
```

- In this example, the outer `items.sort(...)` can also appear as an unresolved call with `RESOLVER_ERROR` (because its argument type cannot be decided).
- It also appears when the sources have several types with the same FQCN and the caller's module cannot pick one, when the number of arguments of an enum constant does not match exactly one enum constructor (none or several), when no single constructor can be chosen for `Type::new`, and when the tool's own resolution cannot tell an argument type or cannot narrow the overloads to one (it does not handle widening primitive conversions such as `int` to `long`).
- All 15 cases in the sample are method references (`AllocationShare::signature`, `Fraction::plus` and so on).

#### RECEIVER_UNKNOWN

When the type of the receiver expression is unknown, for example a call on the parameter of a lambda returned from a branch of a `switch` expression:

```java
Predicate<Item> p = switch (mode) {
    case 1 -> i -> i.label().isEmpty();   // RECEIVER_UNKNOWN: i.label() and i.label().isEmpty()
    default -> i -> true;
};
```

- Here there is no edge to `Item#label()`, so `label()` is UNREACHED unless something else calls it.
- Sample: `m.declaringType()` at `PlatformMatcher.java:103` and others (inside lambdas in `switch` branches).

#### NO_IMPLEMENTATION

When an interface method has no implementation with a body in the sources. A common case is an interface implemented by record component accessors (implicit methods not written in the sources):

```java
public interface Node {
    int line();
    int column();
}

public record Leaf(int line, int column) implements Node {}

node.line();   // NO_IMPLEMENTATION: Leaf#line() is not written in the sources; there is an edge to the declaration Node#line()
```

- The same call site also gets an edge to the declaration (`Node#line()`, `dispatchTargetCount` 1). The declaration is reached, so its lines go to the feature; only `Leaf#line()`, which is not in the sources, is not reached.
- For an interface with exactly one abstract method, when the sources contain a lambda or a method reference, the tool assumes it may be implemented by a lambda and does not make the call unresolved (only the edge to the declaration is recorded; see [7.2](#72-expansion-to-overrides-and-dispatchtargetcount)).
- Sample: `root.line()` at `ConfigFileReader.java:141` and `node.line()` at `TreeChecks.java:103` (the sealed interface `DocumentNode` implemented by records).

#### RESOLVER_ERROR

When the type solver threw an exception or reported that it could not resolve the call, and the tool's own resolution could not decide either. This includes calls whose receiver type the solver knows but which fail on an argument or similar. The diagnostic message carries the simple name of the exception class, as in `RESOLVER_ERROR(UnsupportedOperationException): <expression>` (without parentheses when there was no exception).

```java
// Sample: PlatformMatcher.java:106 (inside a lambda in a switch branch)
case PACKAGE -> m -> {
    String packageName = packageOf(m.declaringType());   // RESOLVER_ERROR(UnsupportedOperationException)
    ...
};
```

- The breakdown of the 36 cases in the sample by cause is in the [sample README](../samples/self-analysis/README.md) (in Japanese). Most are forms JavaParser 3.28.2 cannot handle: lambda type constraints, the types of expressions in `switch` `yield` and lambda bodies, method references with type variables and so on.
- In this example there is no edge to `packageOf`, so `PlatformMatcher#packageOf(java.lang.String)` is UNREACHED.

#### DYNAMIC

When the callee resolved to one of these JDK methods (the real callee cannot be known statically, so it is not used for reach): `Method#invoke`, `Constructor#newInstance`, `Class#newInstance`, `Class#forName`, `MethodHandle#invoke`, `invokeExact` and `invokeWithArguments`.

```java
Class<?> c = Class.forName("demo.Main");   // DYNAMIC
Method m = c.getMethod("run");             // external call
m.invoke(this);                            // DYNAMIC
```

An expression that fails during type resolution gets another reason instead (in the sample, `Class.forName(n, false, ...)` at `TypeNameResolver.java:266` is `NOT_IN_SOURCE`).

### 7.4 How unresolved calls affect the numbers

- Unresolved calls are not edges, so they are **not used for reach**. A method called only through such an expression is not reached and goes to UNREACHED (and nothing is followed beyond it).
- However, a `NO_IMPLEMENTATION` call site also has an edge to the abstract declaration ([7.2](#72-expansion-to-overrides-and-dispatchtargetcount)). The declaration is reached; only the implementation that is not in the sources is not.
- The lines of the calling method itself are split among features as usual, as long as the caller is reached.
- When one expression has several callers (for example a field initializer counted once per constructor), there is one unresolved call per caller. The counts in `report.md` are counted the same way as the lines of `unresolved.jsonl`.
- "Items to review" in `report.md` shows at most 50 examples per reason. All of them are in `intermediate/unresolved.jsonl`.

## 8. Output files and tracing a number

### 8.1 The run directory

Each run of `analyze` and `report` creates a new `<output directory>/<run ID>/` (the run ID is the start time in UTC and 8 random hexadecimal digits, such as `20261128T100000Z-1a2b3c4d`). An existing directory is never written to.

```text
<output directory>/<run ID>/
├── report.md                 summary report (when --format includes md)
├── result/                   allocation results
│   ├── features.jsonl / .csv
│   ├── buckets.jsonl / .csv
│   ├── shares.jsonl / .csv
│   ├── reconciliation.json   (always, written last among the results)
│   └── result.json           (when --format includes json)
└── intermediate/             intermediate data (always; read again by report)
    ├── run.json  files.jsonl  types.jsonl  methods.jsonl  features.jsonl
    ├── callsites.jsonl  unresolved.jsonl  reach.jsonl
    └── platform-rules.jsonl  diagnostics.jsonl
```

The default `--format` is `jsonl,csv,md`. The formats chosen with `--format` decide which of `features`, `buckets`, `shares`, `report.md` and `result.json` are written; `result/reconciliation.json` and `intermediate/` are always written.

### 8.2 Sections of report.md

| Section | Contents |
|---|---|
| (under the title) | Run ID, ruleset version, tool version, start time, allocation mode, and the number of diagnostics (unresolved calls and unparsed files). For a result redone with `report`, the source run ID |
| Reconciliation | For code, comment and blank: grand total, sum of targets, difference and result, with the rounding note. On NG, the exact sum of each target |
| Size by feature | code, comment and blank per feature, the breakdown (code) and the number of reached methods |
| Platform and common code | The value per rule and the total |
| Unreached, unattributed and unparsed | The values of the three buckets |
| Items to review | Unresolved calls per reason with examples, and the files that could not be parsed with the reasons |
| Method | Measurement rules, allocation mode, ruleset version, the CSV formula guard, and the settings used with where each value came from (`argument`, `config`, `default` and so on) |

### 8.3 Files in result/

**features.\* (one line per feature)**

| Column | Meaning |
|---|---|
| `runId`, `rulesetVersion`, `allocationMode` | Run ID, ruleset version, allocation mode |
| `featureId` | Feature |
| `code`, `comment`, `blank` | Size of the feature (exact fractions) |
| `codeDisplay`, `commentDisplay`, `blankDisplay` | Display values (rounded half up to two decimal places) |
| `directCode`, `allocatedCode`, `implicitCode` | Breakdown of code ([5](#5-share-kinds-reach-kinds-and-implicit-roles)) |
| `reachedMethodCount` | Number of methods the feature reached (including methods that match platform rules) |
| `directComment`, `directBlank`, `allocatedComment`, `allocatedBlank`, `implicitComment`, `implicitBlank` | Breakdown of comment and blank (jsonl and json only) |

**buckets.\* (one line per bucket)**: `bucket` (`PLATFORM`, `UNREACHED`, `UNATTRIBUTED`, `UNPARSED`) with `code`, `comment`, `blank` and the display values.

**shares.\* (allocation details)**: one line per target, file, method and line scope. Details with the value 0 are not written.

| Column | Meaning |
|---|---|
| `target` | `FEATURE` or `BUCKET` |
| `featureId`, `bucket` | The target (one of the two) |
| `signature` | The method when `lineScope` is `IN_METHOD`; otherwise empty |
| `relativePath` | The file (path relative to the project root) |
| `shareKind` | Share kind for a feature (`DIRECT`, `ALLOCATED`, `IMPLICIT`); empty for a bucket |
| `matchedRuleId` | Rule id for PLATFORM; otherwise empty |
| `code`, `comment`, `blank` | Lines (exact fractions) |
| `lineScope` | `IN_METHOD` (method lines), `OUTSIDE_METHOD` (share of lines outside methods), `UNATTRIBUTED` (unattributed), `WHOLE_FILE` (file-level platform and unparsed) |

**reconciliation.json**: `status` (`OK` or `NG`), `grandTotals`, `sumOfTargets` (sum per target), `diff` (grand total minus the sum, exact) and `displayRoundingNotes` (the values of the rounding note).

**result.json**: `features`, `buckets`, `shares` and `reconciliation` in one file.

CSV files are UTF-8 (no BOM), LF, quoted as in RFC 4180. Text values that a spreadsheet could read as a formula (starting with `=`, `+`, `-`, `@`, a tab or a CR) are prefixed with `'`.

### 8.4 Files in intermediate/

| File | One line (main fields) |
|---|---|
| `run.json` | The run record: `runId`, `toolVersion`, `startedAt`, `sourceRunId` (the source run ID when made by `report`), `settings` (the settings used and `sourceOfEachValue`), `entrypointDefinitionDigest` |
| `files.jsonl` | File: `module`, `parseStatus`, `parseFailureReason`, `totals`, `inMethod`, `outsideMethod`, `unattributed` |
| `types.jsonl` | Type: `fqcn`, `annotations`, `supertypes`, `isInterface`, `isSpringComponent` |
| `methods.jsonl` | Method: `signature`, `startLine`, `endLine`, `implicitRole`, `inMethod` (lines including the attributed comments and blank lines), `annotations` |
| `features.jsonl` | Feature definition: `featureId`, `description`, `entrypoints` |
| `callsites.jsonl` | Call edge: `callSiteId` (`<file>:<line>:<column>`), `caller`, `callee`, `dispatchTargetCount` |
| `unresolved.jsonl` | Unresolved call: `callSiteId`, `caller`, `expressionText`, `reason` |
| `reach.jsonl` | Reach: `featureId`, `signature`, `reachKind`, `callCount`, `shortestPath` |
| `platform-rules.jsonl` | Platform rule: `ruleId`, `granularity`, `matchBy`, `pattern` |
| `diagnostics.jsonl` | Diagnostic: `severity`, `kind`, `relativePath`, `line`, `message` |

Signatures are `<type FQCN>#<name>(<comma-separated FQCNs of the parameter types>)`. Nested types are separated by `$`, constructors are `<init>`, type arguments are erased, and variable-arity parameters are written as `[]`.

> The output and the intermediate data contain file paths and source fragments of call expressions. You are responsible for where they are stored and who they are shared with.

### 8.5 Reading the fractions

- `"3/2"` is 1.5 lines and `"50/11"` is about 4.545 lines. Integers are written without a denominator, such as `"2"`. Fractions are always reduced.
- Values with a large denominator (such as `"959252219764019986394781732181673707/147166558638034282341190118722800"`) are sums of ratios from many files. Read the display values such as `codeDisplay` instead.
- Adding the fractions gives exactly the grand total. Adding the display values can be off by about 0.01 ([3.6](#36-exact-fractions-and-display-rounding)).

### 8.6 Tracing a number

As an example, trace what the feature `ANALYZE` of the sample received from `src/main/java/cherry/fsa/allocation/AllocationEngine.java`.

1. **features.csv**: the `code` of `ANALYZE` is the sum over all files (displayed as 6518.14). The details show where it came from.
2. **shares.csv**: find the lines with `featureId` `ANALYZE` and this `relativePath` (the `runId` column is left out):

   ```text
   target,featureId,bucket,signature,relativePath,shareKind,matchedRuleId,code,comment,blank,lineScope
   FEATURE,ANALYZE,,,src/main/java/cherry/fsa/allocation/AllocationEngine.java,ALLOCATED,,2,10,1,OUTSIDE_METHOD
   FEATURE,ANALYZE,,cherry.fsa.allocation.AllocationEngine#allocate(cherry.fsa.core.AllocationInput),src/main/java/cherry/fsa/allocation/AllocationEngine.java,ALLOCATED,,1/2,3,1/2,IN_METHOD
   FEATURE,ANALYZE,,cherry.fsa.allocation.AllocationEngine#create(),src/main/java/cherry/fsa/allocation/AllocationEngine.java,ALLOCATED,,3/2,5/2,1/2,IN_METHOD
   ```

3. **methods.jsonl**: `AllocationEngine#create()` spans lines 40 to 42, with `inMethod` code 3, comment 5, blank 1. `AllocationEngine#allocate(...)` (an abstract method declaration) has code 1, comment 6, blank 1.
4. **reach.jsonl**: two features, `ANALYZE` and `REPORT`, reach `create()` as `DIRECT` (the `shortestPath` is `FsaConfiguration#allocationEngine()` -> `AllocationEngine#create()`). It is split equally between them, so `ANALYZE` gets code 3/2, comment 5/2, blank 1/2 (share kind `ALLOCATED` because there are several features). The same two features also reach the abstract declaration `allocate(...)` through the edge to the declaration of the call `allocationEngine.allocate(...)`, so `ANALYZE` gets code 1/2, comment 3, blank 1/2 of it.
5. **files.jsonl**: outside methods the file has code 4, comment 20 (the license header and the Javadoc of the type) and blank 2; its method lines add up to code 4, comment 11, blank 2. The share of `ANALYZE` outside methods is code 4 x (3/2 + 1/2) / 4 = 2, comment 20 x (5/2 + 3) / 11 = 10 and blank 2 x (1/2 + 1/2) / 2 = 1, which matches shares.csv.

To see where the UNREACHED value comes from, look at the lines of `shares.*` with `bucket` `UNREACHED` (`IN_METHOD` lines are the unreached methods, `OUTSIDE_METHOD` lines the shares of lines outside methods by their ratio).

### 8.7 Redoing with `report --run-dir`

`fsa report --run-dir <run directory>` redoes only the allocation and the output from that intermediate data and writes them to a new run directory (the sources are not read again). The new `run.json` (`sourceRunId`) and `report.md` show the source run ID.

- What can change: `--allocation`, `--platform`, `--format`, `--lang`, `--ruleset-version` and `--output-dir`. When not given, `--output-dir` defaults to the parent directory of `--run-dir`, and the others take the value of the source run.
- What cannot change: the entry point definition (it needs the reachability analysis again). If you pass `--entrypoints`, its content must be the same as the definition used for the analysis; otherwise it is an input error (exit code 1). After changing entry points, run `analyze` again.
- The analyzed files, `--classpath`, `--include-tests` and so on can also be changed only with `analyze`.

## 9. Settings that change the numbers

| Setting | What changes |
|---|---|
| `--entrypoints` | The entry points, and so reach, the feature values and UNREACHED (`analyze` only) |
| `--platform` | PLATFORM and the values of the features and UNREACHED; reach does not change (also with `report`) |
| `--allocation` (`EQUAL_REACH`, `CALL_COUNT`) | How lines of methods reached by several features, and lines outside methods, are split (also with `report`) |
| `--classpath` | Which calls are external and which are unresolved, and the expansion of calls on library types to overrides; so reach and the feature values can change (`analyze` only) |
| `--include-tests`, `--module`, `--exclude-module`, `--exclude` | The files counted, so even the grand total changes (`analyze` only) |

Settings that do not change the values: `--format` and `--lang` (only the form and language of the output), `--ruleset-version` (only recorded in the output), `--verbose` (only writes a detailed log to standard error; the number of external calls appears in its `call graph: ... external calls` line), and `--output-dir`.

## 10. Diagnostics

`intermediate/diagnostics.jsonl` records problems the tool could continue past, one per line. `severity` is `WARNING` (may affect the results) or `INFO` (for information only).

| `kind` | Severity | When |
|---|---|---|
| `PARSE_FAILED` | WARNING | A file could not be parsed (its lines go to UNPARSED) |
| `ENCODING_INVALID` | WARNING | Bytes that are not valid UTF-8 were replaced with U+FFFD (line counts do not change) |
| `CALL_UNRESOLVED` | INFO (`NOT_IN_SOURCE`), WARNING (others) | One per unresolved call. The message is `<reason>(<detail>): <expression>` |
| `ENTRYPOINT_NOT_FOUND` | WARNING | No method matches an entry point selector (also shown on standard error) |
| `EQUAL_SPLIT_FALLBACK` | INFO | Under `CALL_COUNT`, a method whose weights sum to 0 was split equally |
| `MESSAGE_FALLBACK` | INFO | An English text was missing and the Japanese one was used |
| `DUPLICATE_SIGNATURE` | WARNING | A type FQCN or method signature appeared twice, so the later one was distinguished as `<FQCN>@<file>:<line>` (a distinguished method does not match entry point selectors) |
| `SYMLINK_SKIPPED` | INFO | A symbolic link pointing outside the project root, or a cyclic one, was not followed |
| `EXCLUDED_BY_DEFAULT` | INFO | A directory containing `.java` files was excluded by the default exclusions (`**/build/**`, `**/target/**`) |
| `SINGLE_MODULE` | INFO | The build definition declares no modules, so the project root was treated as one module |
| `MODULE_NOT_FOUND` | WARNING | A module directory named in the build definition does not exist or points outside the project root |
| `MODULE_DETECTION_INCOMPLETE` | WARNING | The Gradle settings contain forms that cannot be picked up; the tool continued with the modules it found |
| `CLASSPATH_EMPTY_DIRECTORY` | WARNING | A directory given as a dependency JAR location contains no JAR |
| `CLASSPATH_ENTRY_SKIPPED` | WARNING | A dependency JAR (a symbolic link in the directory pointing outside it, over the size limit, or unreadable) or an unreadable class file was not used |
| `CONTRIBUTION_IGNORED` | INFO | A call returned by a plug-in (`CallEdgeContributor`) was dropped because it is not a source method, is a duplicate and so on |

"Diagnostics" under the title of `report.md` counts `CALL_UNRESOLVED` and `PARSE_FAILED`. For the exit codes, see [Exit codes in the README](../README.en.md#exit-codes) (2 when the totals do not reconcile).

## 11. Known limitations

See [Known limitations in the README](../README.en.md#known-limitations) for the full list. These matter most when reading the values:

- The tool follows only the call expressions written in the sources (and the `close()` called implicitly by try-with-resources). Calls from frameworks and libraries, and methods called through reflection are UNREACHED unless you add them to entry points or platform rules ([4](#4-reading-each-bucket)).
- Calls whose receiver type is `Object` are not expanded to overrides in the sources.
- No call is linked from the body type of an enum constant to the static initializer of the enum.
- JDK types are resolved with the JDK 25 API.
- Files that contain an enum declared inside a method cannot be parsed and go to UNPARSED.

## 12. FAQ

**Q. Why is a method that I call UNREACHED?**

Usually one of these:

1. The call expression is unresolved: look in `intermediate/unresolved.jsonl` for the expression (caller and line) that should call the method. If it is there, there is no edge, so the method is not reached ([7.4](#74-how-unresolved-calls-affect-the-numbers)).
2. The caller is not reached: find the lines of `callsites.jsonl` whose `callee` is the method, and check that their `caller` appears in `reach.jsonl`.
3. The call is not in the sources: calls from libraries (such as `compareTo` called by `TreeMap`), calls from DI or tests, and calls through an `Object` receiver ([4](#4-reading-each-bucket)).

From 0.1.4, abstract method declarations and the `close()` of try-with-resources are reached when they are called ([7.2](#72-expansion-to-overrides-and-dispatchtargetcount)).

**Q. Why did the feature values rise when I deleted dead code?**

Because lines outside methods (`import`, fields, closing braces and so on) are split by the ratio of where the method lines of the same file went ([3.5](#35-splitting-the-lines-outside-methods)). Deleting unreached methods shifts the ratio of that file toward the features, so part of the lines outside methods that were in UNREACHED move to the features. In the [worked example](#37-worked-example), deleting `legacySum` raises A's code from 2.40 to 4.50. In the sample, going from 0.1.2 to 0.1.3 deleted unreached methods and raised the feature values by 93.26 lines in total (see the [sample README](../samples/self-analysis/README.md), in Japanese).

**Q. I wrote a class-level platform rule. Why do lines of that class stay in UNREACHED?**

Because class-level rules apply only to method lines, and lines outside methods are split by the ratio. Enum constants and types with only fields have no methods, so they stay in UNREACHED. Use a file-level rule (`file: "**/.../*.java"`) instead ([6](#6-how-platform-rules-match)).

**Q. Where do the lines of a part used by both features A and B go?**

To both, split: equally with `EQUAL_REACH`, or by the ratio of the call counts with `CALL_COUNT`. No line is counted twice, so the sum of the feature values plus the buckets always equals the grand total.

**Q. I added entry points. Why does `report --run-dir` not change the values (or report an error)?**

Changing the entry point definition requires the reachability analysis again, so `report` cannot do it. Run `analyze` again ([8.7](#87-redoing-with-report---run-dir)). If the values still do not change with `analyze`, look for the `ENTRYPOINT_NOT_FOUND` warning (a misspelled signature, parameter types that are not FQCNs and so on).

**Q. Why does the displayed sum differ from the grand total by 0.01?**

Because display values are rounded to two decimal places. The exact fractions match, and the reconciliation stays OK ([3.6](#36-exact-fractions-and-display-rounding)).

**Q. Why is `reachedMethodCount` larger than the number of methods whose lines went to the feature?**

Because methods that match a platform rule are counted too when they are reached (their lines go to PLATFORM).
