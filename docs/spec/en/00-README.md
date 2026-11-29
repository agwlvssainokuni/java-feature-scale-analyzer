# Feature Scale Analyzer (fsa) Design Specification

This design specification is the first input handed to the developers who build Feature Scale Analyzer (fsa below) from scratch. It defines the purpose, scope and constraints, the external specification, the processing rules, the non-functional requirements, the internal design, the technology choices, and the practices for development and distribution. Everything written here is decided before development starts.

## How to read

- Chapters 1 to 4 explain what is built, for what purpose, and what is not built.
- Chapters 5 to 15 cover the behaviour visible to users (commands, inputs, outputs) and the rules for measurement, reachability and allocation. The correctness of what is built is judged by these chapters.
- Chapter 16 covers the non-functional requirements, chapters 17 and 18 the internal design and the technology choices, and chapters 19 and 20 the practices for development and release.
- Terms are defined in chapter 4. The text uses them in those meanings.
- `<repo>` in example paths stands for the repository root.

## Contents

### Premises

1. [Purpose and Background](01-purpose.md)
2. [Scope](02-scope.md)
3. [Constraints](03-constraints.md)
4. [Glossary](04-glossary.md)

### External specification

5. [Command Line](05-cli.md)
6. [Input Formats](06-inputs.md)

### Processing rules

7. [Project Scanning and Line Measurement](07-scan-and-measure.md)
8. [Structure and Method Signatures](08-signatures.md)
9. [Call Graph](09-call-graph.md)
10. [Reachability](10-reach.md)
11. [Allocation and Reconciliation](11-allocation.md)

### Outputs and the other commands

12. [Outputs](12-outputs.md)
13. [Regenerating Outputs with report](13-report-command.md)
14. [suggest-entrypoints](14-suggest-entrypoints.md)
15. [Diagnostics](15-diagnostics.md)

### Non-functional requirements and internal design

16. [Non-Functional Requirements](16-non-functional.md)
17. [Components and Design Decisions](17-architecture.md)
18. [Technology Choices](18-tech-stack.md)

### Development and distribution

19. [Development Practices and Testing](19-development.md)
20. [Release and Distribution](20-release.md)

## Related documents

- How to use the tool: [README](../../../README.en.md)
- How to read the outputs: [Report guide](../../report-guide.en.md)
