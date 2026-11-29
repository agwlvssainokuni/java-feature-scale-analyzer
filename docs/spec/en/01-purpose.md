# 1. Purpose and Background

[Contents](00-README.md)

## 1.1 What is built

Feature Scale Analyzer (fsa below) is a command-line tool (CLI) that counts, for a multi-module Java system, the **actual code size per feature** (the numbers of code, comment and blank lines) in a form whose basis can be explained.

fsa follows calls from the entry points of each feature to decide, per method, "which features use it", and allocates the lines of each method to features. It then checks that "sum of the features + platform bucket + unreached, unattributed and unparsed buckets = grand total" holds, and writes the results.

## 1.2 The problem it solves

In situations such as estimation, a basis for the size per feature is (or will be) required. This is why the tool is built.

Counting per file (cloc and the like) cannot correctly reflect the following two points. fsa solves them.

| Problem | How fsa handles it |
|---|---|
| One file mixes the processing of several features | fsa decides the features that reach each method, and splits lines among features per method |
| It cannot be decided which feature common and platform code counts toward | fsa counts it apart from the features, as the platform bucket (`PLATFORM`). Code used by several features is allocated with the chosen mode |

## 1.3 Uses

The size per feature is used for the following.

1. A basis for estimating development and modification per feature.
2. Allocating maintenance costs and staffing per feature, and explaining that allocation.
3. Input for decisions on refactoring, merging or retiring features, and migration (making the size visible).
4. Measuring the actual size to evaluate the accuracy of estimates.
5. A basis for estimating the amount of testing per feature.

## 1.4 Users and stakeholders

| Role | Involvement | Concern |
|---|---|---|
| Developer | Runs the tool by hand on their own PC, checks the results and reads them | Validity and reproducibility of the measurement rules |
| Members of in-house development teams, PMs and managers | Read the results | Comparing the size per feature, and ease of use in estimation |
| Those who require a basis (in-house superiors, the PMO, estimate reviewers, customers and clients) | Do not read the results directly. Developers and PMs present the basis from the results | The three points below |

What is presented to those who require a basis is the following three points, and the outputs (especially `report.md`) satisfy them.

1. The breakdown of the size per feature (which methods and files contributed how much).
2. The calculation method (measurement rules, allocation mode, ruleset version).
3. The platform bucket and the unreached and unattributed buckets, kept apart from the size of the features.

The scope and priorities of the tool are decided by the requester (the developer).

## 1.5 Properties kept

So that the numbers in the results can be used as a basis, fsa keeps the following three properties.

| Property | Meaning | Detailed rules |
|---|---|---|
| Conservation of the total | Every line goes to exactly one of a feature, `PLATFORM`, `UNREACHED`, `UNATTRIBUTED` or `UNPARSED`. No line is discarded | [Allocation and Reconciliation](11-allocation.md) |
| Explainability | How each value was decided (reach paths, allocation breakdown, reasons for unresolved calls) can be traced from the outputs | [Outputs](12-outputs.md) |
| Reproducibility | The same input, the same settings and the same ruleset version give the same results, except for the run ID and times | [Non-Functional Requirements](16-non-functional.md) |

The tool being "trustworthy" means that the numbers are correct and that a failure is reported correctly (exit code and error text).

What is protected is "the sources under analysis and their analysis results", and not sending them outside is the most important requirement ([Constraints](03-constraints.md)).

## 1.6 Usage flow

fsa is a CLI that a developer runs by hand on their own PC. It is not resident and has no availability or recovery targets. It has no servers, cloud resources or databases.

```mermaid
flowchart LR
  A["suggest-entrypoints<br/>create a template from candidates"] --> B["edit the template<br/>(entry point definition)"]
  B --> C["analyze<br/>measure, reach, allocate, output"]
  C --> D["run directory<br/>report.md, result/, intermediate/"]
  D --> E["report<br/>re-render with another allocation mode, format or language"]
  E --> D
```

Text version of the flow: create a template with `suggest-entrypoints` → a person edits the template into the entry point definition (and writes a platform definition if needed) → `analyze` analyses the project and writes the results to a run directory → if needed, `report` redoes only the allocation and the output from the saved intermediate data.

| Stage | What it does | Detailed rules |
|---|---|---|
| (1) Size measurement | Splits the lines of each file into code, comment and blank, and assigns them to in-method, out-of-method or unattributed | [Project Scanning and Line Measurement](07-scan-and-measure.md), [Structure and Method Signatures](08-signatures.md) |
| (2) Reachability analysis | Builds the call graph from call expressions, follows it from the entry point methods of each feature, and counts the reached methods and the call counts (across modules) | [Call Graph](09-call-graph.md), [Reachability](10-reach.md) |
| (3) Allocation and totals | Decides the target (a feature or a bucket) of each line from the platform definition and the reach results, sums per feature and per bucket, and checks the reconciliation | [Allocation and Reconciliation](11-allocation.md) |

The commands and options are defined in [Command Line](05-cli.md).

The clues users rely on to report a problem are `report.md`, `result/reconciliation.json` and `intermediate/diagnostics.jsonl` in the run directory, and the exit code. Problem reports are received through GitHub Issues, with an input that reproduces the problem without taking the analysed code outside (such as a small example).

## 1.7 Success criteria

| Criterion | Pass condition | How it is checked |
|---|---|---|
| Reconciliation | On a small multi-module fixture, "sum of the features + platform bucket + unreached, unattributed and unparsed buckets = grand total" always holds for each of code, comment and blank | End-to-end tests ([Development Practices and Testing](19-development.md)) |
| Analysis time | A real repository of about 100,000 lines is fully analysed within 10 minutes | Measured on a public multi-module Spring Boot OSS project. If no single project of about 100,000 lines is found, OSS projects of similar size are put under one project root to total about 100,000 lines ([Non-Functional Requirements](16-non-functional.md)) |
| Agreement with cloc | code, comment and blank per file agree with the results of cloc (except for the handling of a lone CR; 2.3 of [Scope](02-scope.md)) | Compared per file on both the fixtures and a public OSS project |
| Explaining differences | When the per-feature values are compared with a manual count, the reasons for the differences can be traced from the outputs | The conditions below are met |

The pass conditions for "the reasons for the differences can be traced" are as follows.

- The size per feature is shown in lines, split into "reached directly" (`DIRECT`), "received through allocation" (`ALLOCATED`) and "implicit link" (`IMPLICIT`).
- Unresolved calls and files that could not be parsed are shown with their counts and lists.

The first acceptance (a thin slice that runs end to end) is that `analyze` on a small fixture runs (1) size measurement → (2) reachability analysis → (3) allocation and totals → `report.md` output to the end, with reconciliation OK and exit code 0.
