# 11. Allocation and Reconciliation

[Contents](00-README.md)

This chapter defines the rules of allocation (③), which splits the lines of each file among the features and the 4 buckets using the results of measurement (①; [Project Scanning and Line Measurement](07-scan-and-measure.md)) and reachability analysis (②; [Reachability](10-reach.md)), and the reconciliation that checks the result. In `analyze` and `report`, the same component performs the same calculation.

**Reconciliation is the most important guarantee of this tool.** Every allocation rule puts each line into "exactly one target, exactly once", so the following equation holds with exact values for each of code, comment and blank.

```text
Σ(size of each feature) + PLATFORM + UNREACHED + UNATTRIBUTED + UNPARSED = grand total
```

## 11.1 Allocation input and component boundary

- The allocation component (`AllocationEngine`, implemented by `DefaultAllocationEngine`) receives only the allocation input (`AllocationInput`). It uses neither the sources nor the entities of the scanning, line classification, structure, call graph or reachability components. The result holds `featureId`, signatures and relative paths as values.
- This boundary lets `report` redo the same allocation from the saved intermediate data alone ([Regenerating Outputs with report](13-report-command.md)). The allocation component is testable with a hand-built `AllocationInput` alone.
- The platform definition is matched in the allocation component. The results of reachability analysis (the reach records) are not changed.

Contents of `AllocationInput`:

| Item | Content |
|---|---|
| `runId` | Run ID |
| `allocationMode` | `EQUAL_REACH`, `CALL_COUNT` |
| `features` | List of features (`featureId`, description). Features with no reach are included |
| `files` | Per file: `relativePath`, `parseStatus`, `totals`, `outsideMethod`, `unattributed` |
| `methods` | Per method: `signature`, `relativePath`, `declaringType`, `annotations`, `implicitRole`, `inMethod` |
| `reaches` | Per (feature, method) pair: `featureId`, `signature`, `reachKind`, `callCount` |
| `platformRules` | Rules of the platform definition (`ruleId`, `granularity`, `pattern`, `matchBy`; in definition order) |
| `typeAnnotations` | Per type: FQCN, relative path, and the annotations placed directly on the type (resolved names) |

The meaning of the line-count triples (`totals`, `inMethod` and so on) is defined in [Project Scanning and Line Measurement](07-scan-and-measure.md), and the reach kinds (`ENTRY_POINT`, `DIRECT`, `IMPLICIT_CLASS_FALLBACK`) and `callCount` in [Reachability](10-reach.md). If the input has duplicate features, files or reaches (feature, signature), a reach that points to an unknown feature, or a method that points to an unknown file, it is an internal error (exit code 3).

## 11.2 Order per file

Files are processed in lexicographic order of relative path, and in each file targets are decided in the following order. Shares whose line counts are all 0 are not created.

1. **File-granularity platform rule**: look at the `FILE`/`GLOB` rules in definition order; if a rule matches, all lines of the file (`totals`) go to `PLATFORM` (the share's `lineScope` is `WHOLE_FILE` and `matchedRuleId` is that rule's id). This applies whether or not the file was parsed. Done.
2. **Unparsed**: if the file could not be parsed (`parseStatus` is `UNPARSED`), all lines go to `UNPARSED` (`WHOLE_FILE`). The allocation of methods and out-of-method lines is not used. Done.
3. **Methods**: the file's methods, in lexicographic order of signature, get targets by the rules of 11.4 (`IN_METHOD`). The total per target is kept as the basis of the out-of-method ratio.
4. **Out-of-method**: split by the ratio of 11.6 (`OUTSIDE_METHOD`).
5. **Unattributed**: the unattributed lines (`unattributed`) go to `UNATTRIBUTED` (`lineScope` is also `UNATTRIBUTED`).

An unparsed file that matches a file-granularity platform rule goes to `PLATFORM`, but it stays in the list of files that could not be parsed (the items-to-review section of 12.8 in [Outputs](12-outputs.md), and `parseStatus` in `files.jsonl`).

The **grand total** is the sum of the `totals` of all files (for each of code, comment and blank; integers).

The 4 buckets:

| Bucket | Lines |
|---|---|
| `PLATFORM` (platform bucket) | Lines matched by a rule of the platform definition |
| `UNREACHED` (unreached) | Lines of methods that no feature reaches, and the out-of-method lines in their ratio |
| `UNATTRIBUTED` (unattributed) | Lines that belong to no method and no type declaration |
| `UNPARSED` (unparsed) | All lines of files whose syntax could not be parsed |

## 11.3 Platform rule matching

Lines that match the platform definition (format in [Input Formats](06-inputs.md)) are not allocated to features and go to `PLATFORM`.

| Granularity / matchBy | Applies to | Matches when |
|---|---|---|
| `FILE`/`GLOB` | file | the whole relative path matches the glob ([Input Formats](06-inputs.md)) |
| `CLASS`/`FQCN` | method | the declaring type equals the pattern or starts with `pattern$` (nested types and enum constant bodies included) |
| `CLASS`/`PACKAGE` | method | the package of the declaring type (before the last `.`) equals the pattern or starts with `pattern.` (sub-packages included) |
| `CLASS`/`SUFFIX` | method | the simple name of the declaring type (after the last `.` and `$`) ends with the pattern (case-sensitive) |
| `CLASS`/`ANNOTATION` | method | the annotations placed directly on the declaring type itself (names resolved to FQCNs; [Structure and Method Signatures](08-signatures.md)) include one equal to the pattern. For a nested type, only the annotations on that type are considered (annotations of enclosing types are not) |
| `METHOD`/`SIGNATURE` | method | the method's signature matches the selector (the same matching as entry point selectors; [Reachability](10-reach.md)) |

Matching priority:

1. First, only the `FILE` rules are checked in definition order. The first matching rule becomes the `matchedRuleId` of the whole file, and all lines of the file (in-method, out-of-method and unattributed) go to `PLATFORM`.
2. If none matches, for each method the `CLASS` and `METHOD` rules are checked in definition order, and the first matching one is used.
3. A line is counted only for the first rule that matches.

Platform lines and reach:

- The lines (`inMethod`) of a method matched by a rule are not allocated to features even if features reach the method; they go to `PLATFORM`, and the share's `matchedRuleId` records the rule id. The reach records (`reach.jsonl`) are not changed.
- Methods called by a platform method are allocated to the features that reach them as usual, unless they match a rule themselves. Reach is neither stopped at platform code nor traced again.
- `CLASS` and `METHOD` rules apply only to method lines. Out-of-method lines (fields, enum constants, imports and so on) are split by the ratio of 11.6, so only the matched methods' share of them goes to `PLATFORM` (for that rule), and the rest goes to other targets. To put all lines of a file into the platform bucket, use a `FILE` rule.

## 11.4 Targets of a method

A method that no rule matches gets its targets from the set R of features that reach it.

- If R is empty, all lines of the method (`inMethod`) go to `UNREACHED`.
- Otherwise, a weight w_f (11.5) is decided for each feature f ∈ R, and f receives `inMethod × w_f / Σw` (for each of code, comment and blank; exact fractions).

Share kind (`shareKind`):

| Kind | Condition |
|---|---|
| `IMPLICIT` | f's reach kind for this method is `IMPLICIT_CLASS_FALLBACK` (`IMPLICIT` even when split among several features) |
| `DIRECT` | not the above, and R has exactly one feature (only f reaches it). The reach kind is `ENTRY_POINT` or `DIRECT` |
| `ALLOCATED` | not the above, and R has two or more features. Out-of-method lines (11.6) are always `ALLOCATED` |

## 11.5 Weights (EQUAL_REACH, CALL_COUNT)

The allocation mode is chosen with `--allocation` ([Command Line](05-cli.md)).

| Mode | Weight w_f | Share of feature f |
|---|---|---|
| `EQUAL_REACH` | 1 for all. A feature whose reach kind is `IMPLICIT_CLASS_FALLBACK` is also counted as a reaching feature | `inMethod × 1/n` (n is the size of R) |
| `CALL_COUNT` | the `callCount` of f's reach of this method, plus 1 if the reach kind is `ENTRY_POINT` or `IMPLICIT_CLASS_FALLBACK` | `inMethod × w_f / Σw` |

- `CALL_COUNT` adds 1 because entry point methods and implicitly linked methods have no caller inside the feature, and their weight would otherwise be 0.
- For a method whose `CALL_COUNT` weights sum to 0 (a defensive rule), every weight becomes 1 and the lines are split equally; an `EQUAL_SPLIT_FALLBACK` info diagnostic (`INFO`; [Diagnostics](15-diagnostics.md)) is recorded, and the method is recorded in `equalSplitFallbacks` of the allocation result.

Example: method `add` has `inMethod` code 3. Features A and B reach it with `DIRECT`; `callCount` is 2 for A and 1 for B.

| Mode | A | B |
|---|---|---|
| `EQUAL_REACH` | 3 × 1/2 = 3/2 | 3/2 |
| `CALL_COUNT` | 3 × 2/3 = 2 | 3 × 1/3 = 1 |

## 11.6 Ratio for out-of-method lines

The out-of-method lines of a file (package, imports, type declaration lines, fields, closing braces and so on; `outsideMethod`) are split, per line class, by the ratio in which the file's method lines went to targets. If no method is reached, they are unreached. As fewer methods are unreached, the out-of-method lines move to the features' side according to that ratio.

- Basis S_k: the total of the lines of all the file's methods that went to target k (a feature, `UNREACHED`, or `PLATFORM` per rule) in 11.3 and 11.4, as a (code, comment, blank) triple.
- M: the total `inMethod` of all the file's methods (including methods matched by rules).

For each line class L (`CODE`, `COMMENT`, `BLANK`, in that order) whose out-of-method count n_L is not 0:

1. Choose the basis class B. B = L if M_L > 0. Otherwise B = `CODE` if M_code > 0. Otherwise put all n_L into `UNREACHED` and go to the next L.
2. For each k whose basis value s_kB (the B value of S_k) is not 0, k receives `n_L × s_kB / M_B`.

- The out-of-method lines of a file without methods (a type with only fields, for example) and of a file none of whose methods is reached go to `UNREACHED`. When the whole file matches a `FILE` rule, everything goes to `PLATFORM` by step 1 of 11.2.
- Shares to features have `shareKind` `ALLOCATED`; shares to `PLATFORM` have as `matchedRuleId` the id of the rule that formed the basis.
- No special handling depends on the shape of the file, such as a file with an enum of constants only (this ratio applies as is).

Alternatives rejected:

| Alternative | Reason for rejection |
|---|---|
| Put all out-of-method lines into `UNATTRIBUTED` | Type declarations and fields are part of the size of the features that use the type's methods; feature sizes would come out too small |
| Put all out-of-method lines into `PLATFORM` | Lines unrelated to the platform definition would enter the platform bucket, and its meaning would break down |
| Split by the ratio of the sum of code, comment and blank, without distinguishing line classes | Methods that have only comments or blanks would skew the ratio per line class. With a ratio per line class, "the ratio among targets" is kept as is for each class |

**Worked example** (EQUAL_REACH): in a file `Calc.java` with the following line counts, features A and B reach `add`, and no feature reaches `legacySum`.

| Part | code | comment | blank |
|---|---:|---:|---:|
| `add` | 3 | 1 | 1 |
| `legacySum` | 7 | 1 | 1 |
| Out-of-method | 6 | 1 | 2 |
| Unattributed | 0 | 1 | 0 |
| File total (`totals`) | 16 | 4 | 4 |

Method lines: A and B each receive code 3/2, comment 1/2, blank 1/2 (`ALLOCATED`); `UNREACHED` receives code 7, comment 1, blank 1. M = code 10, comment 2, blank 2.

Out-of-method lines:

| Target | code (6 lines) | comment (1 line) | blank (2 lines) |
|---|---|---|---|
| A | 6 × (3/2) ÷ 10 = 9/10 | 1 × (1/2) ÷ 2 = 1/4 | 2 × (1/2) ÷ 2 = 1/2 |
| B | 9/10 | 1/4 | 1/2 |
| UNREACHED | 6 × 7 ÷ 10 = 21/5 | 1 × 1 ÷ 2 = 1/2 | 2 × 1 ÷ 2 = 1 |

Result for this file:

| Target | code | comment | blank |
|---|---:|---:|---:|
| A | 3/2 + 9/10 = 12/5 | 1/2 + 1/4 = 3/4 | 1/2 + 1/2 = 1 |
| B | 12/5 | 3/4 | 1 |
| UNREACHED | 7 + 21/5 = 56/5 | 1 + 1/2 = 3/2 | 1 + 1 = 2 |
| UNATTRIBUTED | 0 | 1 | 0 |
| Total | 12/5 + 12/5 + 56/5 = 16 | 3/4 + 3/4 + 3/2 + 1 = 4 | 1 + 1 + 2 = 4 |

The totals equal the file's `totals` (16, 4, 4) exactly (11.9). If `legacySum` is removed, the 6 out-of-method code lines are all split between A and B (3 each), and A's code becomes 3/2 + 3 = 9/2.

## 11.7 Feature totals and breakdown

- Size of a feature = the sum of all shares to that feature (for each of code, comment and blank).
- Breakdown: the sums of the `DIRECT` (directly reached), `ALLOCATED` (received by allocation) and `IMPLICIT` (implicit link) shares, for each of code, comment and blank. The three sums equal the size of the feature. If they do not, it is an internal error (exit code 3).
- `reachedMethodCount`: the number of source methods the feature reaches (the number of reach records; methods whose lines went to `PLATFORM` because of a rule are counted too).
- Features with no reach are included in the results with all values 0. The 4 buckets are always present in the results, even when 0.
- `PLATFORM` lines per rule (`platformByRule`): kept for every rule of the definition (including rules with 0 lines). Everything that went in by file granularity, by method granularity, and by the out-of-method ratio is counted for that rule.

The allocation result (`AllocationResult`) holds `runId`, `allocationMode`, the shares (`shares`), the totals per feature (`FeatureTotals`), the totals of the 4 buckets, the grand total, the reconciliation (`Reconciliation`), `equalSplitFallbacks`, the allocation-stage diagnostics, and `platformByRule`.

## 11.8 Exact values (fractions)

- Allocation values are computed and kept exactly as fractions (rational numbers), because with floating point the difference does not become 0 owing to rounding errors.
- A fraction (`Fraction`) holds its numerator and denominator as integers with no limit on digits (`BigInteger`). Every time one is made it is divided by the greatest common divisor to make it irreducible, and if the denominator is negative the signs of numerator and denominator are flipped. An integer has denominator 1. Equality is decided by equal numerator and denominator.
- A fraction with denominator 0 is never made. An attempt to make one is an internal error (`FsaInternalException`, exit code 3).
- The string form is `numerator/denominator` (e.g. `"10/3"`), or just the numerator for an integer (e.g. `"5"`, `"2650"`). The fraction columns of the output JSON and csv are written in this form ([Outputs](12-outputs.md)).
- Totals per feature and per bucket add numerators as integers per denominator (with no common-denominator reduction at each addition), and bring them to the least common multiple of the denominators and reduce only once when taken out (`FractionAccumulator`). This keeps the amount of calculation proportional to the number of distinct denominators, even with `CALL_COUNT` when there are many kinds of denominators.
- The allocation of each method is computed only once, and that value is used both for the shares and for the totals per target.

## 11.9 Reconciliation

For each of code, comment and blank, the following is computed with exact fractions before rounding.

```text
sum of targets = Σ(size of each feature) + PLATFORM + UNREACHED + UNATTRIBUTED + UNPARSED
diff           = grand total − sum of targets
```

- `OK` if all three diffs are 0; `NG` if any one is not 0. There is no tolerance.
- The sum of targets equals the sum of all shares (every share belongs to exactly one target).
- The result holds the diff (per line class) and the total per target (`sumOfTargets`: features in `featureId` order, then the 4 buckets), both for `OK` and for `NG`.
- `NG` is treated as a result, not as an exception. fsa writes all outputs and ends with exit code 2, and shows `NG` and the diff in the summary on standard output and in `report.md` (the reconciliation section of `report.md` also shows a table of the total per target; 12.8 in [Outputs](12-outputs.md)).

**Example**: 2 files with a grand total of code 10. Features A, B and C reach the same method (code 4), and in addition `PLATFORM` 3, `UNREACHED` 2, `UNATTRIBUTED` 1 and `UNPARSED` 0.

| Target | code (exact value) |
|---|---:|
| A | 4/3 |
| B | 4/3 |
| C | 4/3 |
| PLATFORM | 3 |
| UNREACHED | 2 |
| UNATTRIBUTED | 1 |
| UNPARSED | 0 |
| Sum of targets | 4/3 × 3 + 3 + 2 + 1 + 0 = 10 |

diff = 10 − 10 = 0, so `OK`. In the `Calc.java` example of 11.6 as well, code 12/5 + 12/5 + 56/5 + 0 = 16, and the diff is 0.

## 11.10 Display rounding

- Display values (the `*Display` columns of the outputs and the numbers in `report.md`) are rounded `HALF_UP` to two decimal places (0.005 becomes 0.01; `DisplayRounding`). Rounding happens only on output, and the reconciliation never uses rounded values.
- **Display rounding notes**: for each line class, the sum of the rounded values of every target (all features and the 4 buckets) is the "displayed sum". For each line class whose displayed sum differs from the grand total, a note `{lineClass, displayedSum, total, diff}` is made (`diff = total − displayedSum`, signed). Notes are kept as language-independent values (`displayRoundingNotes`), and the sentences in `report.md` are built from the texts of 12.9 in [Outputs](12-outputs.md). Notes do not affect the reconciliation result.

Examples:

| Exact values | Display values | Displayed sum | Grand total | Note diff |
|---|---|---:|---:|---:|
| A, B, C = 1/3 each (other targets 0) | 0.33, 0.33, 0.33 | 0.99 | 1 | 0.01 |
| A, B, C = 2/3 each (other targets 0) | 0.67, 0.67, 0.67 | 2.01 | 2 | -0.01 |

In both, the exact values give 1/3 × 3 = 1 and 2/3 × 3 = 2, and the reconciliation is `OK`.

## 11.11 Fixed order

The allocation result does not depend on the order of the input.

- Features are in lexicographic order of `featureId`.
- Shares (`shares`) are ordered by target (features first, in lexicographic order of `featureId`; then buckets, in the order `PLATFORM`, `UNREACHED`, `UNATTRIBUTED`, `UNPARSED`), `relativePath`, signature (none first), `lineScope` (in the order `IN_METHOD`, `OUTSIDE_METHOD`, `UNATTRIBUTED`, `WHOLE_FILE`), and `matchedRuleId` (none first).
- `equalSplitFallbacks` is in lexicographic order of signature.
- Files are processed in lexicographic order of relative path, and the methods in a file in lexicographic order of signature (11.2).
