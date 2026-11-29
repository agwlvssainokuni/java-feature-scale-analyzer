# Logical Components — u5-allocation-output（按分と出力③の完成）

上流の成果物：`construction/u5-allocation-output/nfr-requirements/security-requirements.md`・`tech-stack-decisions.md`、`construction/u5-allocation-output/functional-design/functional-spec.md`・`rules.md`、`inception/contract-design/contract-summary.md`（C5）、`inception/domain-design/components.md`。設計の中身は `security-design.md`。

部品の境界とパッケージ（`cherry.fsa.<部品>`）、依存の向きは u1 のとおりで変えません。外に見せる型は C5 のインターフェースと結果の record、C1 の型だけです（公開と書いたものを除き package-private）。

## 部品の中の要素

| パッケージ | 要素 | 公開 | 役割 |
|---|---|---|---|
| `cherry.fsa.allocation` | `DefaultAllocationEngine`（広げる） | 非公開 | 基盤・2方式・メソッド外・枠・整合・内訳（rules.md BR1〜BR5） |
| `cherry.fsa.allocation` | `PlatformMatcher` | 非公開 | 基盤コード定義の当てはめ（`core.Glob` を使う。BR1） |
| `cherry.fsa.allocation` | `FractionAccumulator` | 非公開 | 分母ごとに足す（security-design 1） |
| `cherry.fsa.allocation` | `DisplayRounding` | 非公開 | HALF_UP の丸めと注記の値（BR4.2） |
| `cherry.fsa.run` | `FileSystemRunStore`（広げる） | 非公開 | 実行のディレクトリ、中間データの書き出しと読み込み（BR6・BR7） |
| `cherry.fsa.run` | `RunDirectories` | 非公開 | 実行のディレクトリの作り方（security-design 3） |
| `cherry.fsa.run` | `BoundedLineReader`・`IntermediateRecordReader`・`IntermediateRecordWriter` | 非公開 | 中間データの jsonl の読み書き（security-design 4） |
| `cherry.fsa.run` | `EntrypointDigest` | 公開（`PUBLIC_NON_CONTRACT_CLASSES` に足す） | 定義の digest（BR6.2）。`digestOf(List<FeatureDefinition>) -> String`（"sha256:<16 進>"）。analyze の RunStore と report の Cli が使う |
| `cherry.fsa.report` | `JsonlReportWriter`・`JsonReportWriter`・`CsvReportWriter`・`MarkdownReportWriter`（広げる）・`CompositeReportWriter` | 非公開 | E6 の各形式（BR8） |
| `cherry.fsa.report` | `CsvFormulaGuard`・`MarkdownText` | 非公開 | 出力の値（security-design 5） |
| `cherry.fsa.messages` | `EnglishMessages`（新規）・`DefaultMessages`（言語を選び、欠けたら日本語に戻す） | 非公開 | BR10.1 |
| `cherry.fsa.cli` | `ReportCommand`（新規）・`AnalyzeCommand`（広げる）・`FsaCommand`（サブコマンドの一覧）・`SummaryPrinter` | `ReportCommand` は公開（picocli） | BR6・BR9 |

## 依存の向き（`run` の許可を契約 C5 に合わせて広げる）

```mermaid
flowchart LR
    cli --> allocation
    cli --> run
    cli --> report
    cli --> messages
    report --> allocation
    report --> messages
    report --> core
    allocation --> core
    run --> core
    run --> scan
    run --> structure
    run --> callgraph
    run --> reach
    run --> definition
```

テキストでの説明：Cli が按分・実行・出力・文言の部品を使います。出力の部品は按分の結果と文言を使い、按分の部品は CoreModel だけを使います。実行の部品（RunStore）は、契約 C5 の `writeIntermediate(Run, ScanResult, StructureResult, CallGraph, ReachResult, List<FeatureDefinition>, List<Diagnostic>)` の引数の型を読むため、`scan`・`structure`・`callgraph`・`reach`・`definition` に依存します。

- ArchitectureRulesTest の許可表の `run` を `{core}` から `{core, scan, structure, callgraph, reach, definition}` に広げる（u1 は writeIntermediate を作っていなかったので、許可表が契約 C5 に追いついていなかった。部品の循環は起きない：これらの部品は `run` に依存しない）。
- `run` は `definition` の `SafeDocuments` を使わない。run.json は `core.InputText.readUtf8`（10 MB の上限）で読み、`run` の中の決まった項目の読み込み（security-design 4 と同じ字句の読み方）で読む。
- `allocation` は `core` だけのまま（按分は値だけを入力にする。ADR-005）。

## 外の依存

- 新しい依存なし。Jackson 3（u1）・jackson-dataformat-csv（u4）。

## スレッドと資源

- すべて主のスレッド。ファイルはどれも try-with-resources で閉じる。明細は流して書く（security-design 6）。
