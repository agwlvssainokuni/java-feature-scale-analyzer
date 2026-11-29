# Logical Components — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`construction/u6-entrypoint-suggester/nfr-requirements/security-requirements.md`・`tech-stack-decisions.md`、`construction/u6-entrypoint-suggester/functional-design/functional-spec.md`・`rules.md`、`inception/contract-design/contract-summary.md`（C6）、`inception/domain-design/components.md`（EntrypointSuggester）。設計の中身は `security-design.md`。

## 部品の中の要素

| パッケージ | 要素 | 公開 | 役割 |
|---|---|---|---|
| `cherry.fsa.suggest` | `EntrypointSuggester` | 公開 | C6 のインターフェース（`suggest`・`writeTemplate`）と `create()` |
| `cherry.fsa.suggest` | `EntrypointCandidate`・`TriggerKind` | 公開 | 候補（entities.md） |
| `cherry.fsa.suggest` | `AnnotationCatalog` | 非公開 | 標準のアノテーションの FQCN と、ソースの合成アノテーションの対応表（BR1.1） |
| `cherry.fsa.suggest` | `CandidateFinder` | 非公開 | BR1.2〜BR1.6 の判定 |
| `cherry.fsa.suggest` | `FeatureIdNamer` | 非公開 | 機能 ID と _2 の付け方（BR2） |
| `cherry.fsa.suggest` | `MappingDescriber` | 非公開 | 構文木からパスと HTTP のメソッドを読んで説明を作る（BR3.1） |
| `cherry.fsa.suggest` | `TemplateWriter`・`TemplateFileWriter` | 非公開 | YAML の組み立てと上書きしない書き出し（security-design 1・2） |
| `cherry.fsa.suggest` | `DefaultEntrypointSuggester` | 非公開 | 上を組み合わせた実装 |
| `cherry.fsa.cli` | `SuggestEntrypointsCommand` | 公開（picocli のコマンド） | `suggest-entrypoints` の流れと表示（BR4.1）。設定は u4 の `SettingsResolver` |
| `cherry.fsa.app` | `FsaConfiguration`（変更） | — | `EntrypointSuggester.create()` を登録し、コマンドに渡す |

## 依存の向き

```mermaid
flowchart LR
    cli --> suggest
    suggest --> structure
    suggest --> scan
    suggest --> core
    structure --> scan
    structure --> core
```

テキストでの説明：Cli が EntrypointSuggester を使い、EntrypointSuggester は StructureAnalyzer の結果（とそれが参照する SourceFile）と CoreModel だけを使います。到達解析・按分・出力の部品には依存しません（ADR-006）。ArchitectureRulesTest の許可表に `suggest → {core, structure, scan}` を足します。

## 外の依存

- 新しい依存なし。Jackson 3 の YAML（u1）と JavaParser（u1）を使う。

## スレッドと資源

- 構文木を読む処理は u2 の構文解析の専用スレッドの上。書き出しは主のスレッド。ファイルはどれも try-with-resources で閉じる。
