# Logical Components — u4-inputs（入力の完成）

上流の成果物：`construction/u4-inputs/nfr-requirements/security-requirements.md`・`tech-stack-decisions.md`、`construction/u4-inputs/functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`（C1・C4）。設計の中身は `security-design.md`。

部品の境界とパッケージ（`cherry.fsa.<部品>`）、依存の向きは u1 のとおりで変えません。外に見せる型は C4 のインターフェースと結果の record、C1 の型だけで、下の部品の中のものは package-private にします（ただし公開と書いたもの）。

## 部品の中の要素

| パッケージ | 要素 | 公開 | 役割 |
|---|---|---|---|
| `cherry.fsa.core` | `InputText` | 公開 | 信頼できない入力のファイルを、大きさの上限つきで読む唯一の入口（security-design 1） |
| `cherry.fsa.core` | `Glob` | 公開 | 除外の glob（scan）と、基盤コード定義の FILE / GLOB の当てはめ（u5 の allocation）の両方が使う。allocation は core にしか依存できない（ArchitectureRulesTest の許可表）ため core に置く |
| `cherry.fsa.core` | `DisplayText` | 公開 | 診断と誤りの文に入れる値の加工（security-design 6） |
| `cherry.fsa.core` | `InputProblem`、`FsaInputException` の problems | 公開 | 入力の誤りの集まり（entities.md、C7 への互換のある追加） |
| `cherry.fsa.core` | `DiagnosticKind` に MODULE_NOT_FOUND・MODULE_DETECTION_INCOMPLETE・SINGLE_MODULE・EXCLUDED_BY_DEFAULT・CLASSPATH_EMPTY_DIRECTORY・CLASSPATH_ENTRY_SKIPPED | 公開 | C7 への互換のある追加 |
| `cherry.fsa.scan` | `MavenModuleReader` | 非公開 | pom.xml の `<modules>` を StAX で読む（security-design 3） |
| `cherry.fsa.scan` | `GradleSettingsReader` | 非公開 | settings.gradle(.kts) の include の文字列を拾う（functional-spec ST1） |
| `cherry.fsa.scan` | `ModuleResolver` | 非公開 | 検出の結果をまとめ、選択と除外を当てる（BR1.4〜BR1.6） |
| `cherry.fsa.scan` | `DefaultProjectScanner` | 非公開 | 上を組み合わせて列挙する（u1 の実装を広げる） |
| `cherry.fsa.definition` | `SafeDocuments`、`DocumentNode` | 公開 | YAML / JSON / CSV を位置つきの木として安全に読む（security-design 2）。Cli の設定ファイルの読み込みも使う |
| `cherry.fsa.definition` | `EntrypointDefinitionReader`、`PlatformRuleReader` | 非公開 | 木を E2・E3 の項目に照らして確かめ、FeatureDefinition・PlatformRule にする |
| `cherry.fsa.definition` | `PlatformRule` | 公開 | 基盤コードの規則（entities.md） |
| `cherry.fsa.definition` | `DefaultDefinitionLoader` | 非公開 | C4 の `DefinitionLoader` の実装（u1 の `YamlDefinitionLoader` を置き換える） |
| `cherry.fsa.cli` | `SettingsResolver`、`ConfigFileReader` | 非公開 | 引数・設定ファイル・既定値から EffectiveSettings を決める（BR5）。analyze・report・suggest-entrypoints で共通 |
| `cherry.fsa.cli` | `ClasspathExpander` | 非公開 | 依存 JAR のディレクトリの展開（BR5.5） |
| `cherry.fsa.cli` | `InputErrorPrinter` | 非公開 | 入力の誤りを最大 20 件、標準エラー出力に書く（BR6.1） |

## 依存の向き（変更なし）

```mermaid
flowchart LR
    cli --> definition
    cli --> scan
    definition --> core
    scan --> core
```

テキストでの説明：Cli は DefinitionLoader と ProjectScanner を使い、どちらも CoreModel だけに依存します。`scan` と `definition` は互いに依存しません。`Glob` は `scan` と u5 の `allocation` の両方が使うので `core` に置き、ArchitectureRulesTest の許可表（`allocation` は `core` だけ）は変えません。

## 外の依存

| 依存 | 使う部品 | 配布物 | ライセンス |
|---|---|---|---|
| `jackson-dataformat-csv`（新規、版は Spring Boot の BOM） | `definition` | 含める | Apache-2.0（許可した一覧に足す） |
| `jackson-databind`・`jackson-dataformat-yaml`（u1） | `definition` | 含める | Apache-2.0 |
| JDK の StAX（`java.xml`） | `scan` | JDK | — |

## スレッドと資源

- 入力の読み込みはすべて主のスレッドで1回ずつ行います（並列にしない）。ファイルはどれも try-with-resources で閉じます。
- 大きさの上限（10 MB）と深さの上限（64 段）で、1つのファイルの読み込みに使うメモリは数十 MB に収まります。
