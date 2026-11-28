# Scalability Design — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-requirements/scalability-requirements.md`（NFR8.1〜NFR8.4）・`tech-stack-decisions.md`（Spring Boot を使ううえでの決めごと）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`（WF1）、`inception/contract-design/contract-summary.md`（C2〜C6）、`inception/domain-design/components.md`（依存の向き）。回答は `nfr-design-questions.md`。

1つのプロセスで動く CLI なので、台数を増やす・データを分けるといった拡張はありません。ここで設計するのは、後の Unit が部品を深めても全体を作り直さずに済む **部品の分け方** です（NFR8）。NFR8.1〜NFR8.3 は `scalability-requirements.md` の書き方を正とします（`tech-stack-decisions.md` の表はその要約です。レビューで指摘された書き方の違いはこの扱いで解きます）。

## 1. パッケージ（NFR8.1）

| パッケージ | 部品 | Spring への依存 |
|---|---|---|
| `cherry.fsa.core` | CoreModel | なし |
| `cherry.fsa.allocation` | AllocationEngine | なし |
| `cherry.fsa.linecount` | LineClassifier | なし |
| `cherry.fsa.structure` | StructureAnalyzer | なし（JavaParser に依存） |
| `cherry.fsa.callgraph` | CallGraphBuilder | なし（JavaParser に依存） |
| `cherry.fsa.reach` | ReachabilityAnalyzer | なし |
| `cherry.fsa.definition` | DefinitionLoader | なし（Jackson に依存） |
| `cherry.fsa.scan` | ProjectScanner | なし |
| `cherry.fsa.run` | RunStore | なし |
| `cherry.fsa.report` | ReportWriter | なし |
| `cherry.fsa.messages` | Messages | なし |
| `cherry.fsa.cli` | Cli（picocli のコマンド、解析の流れ） | picocli と Spring に依存してよい |
| `cherry.fsa.app` | 起動（`main`・`ApplicationRunner`・部品を Spring に登録する設定） | Spring に依存してよい |

- 各部品のパッケージの外に見せるのは、契約のインターフェース・C1 の型・結果の型だけです。実装のクラスは package-private にします。
- 部品の実装を Spring に登録するのは `cherry.fsa.app` の設定のクラスだけです。部品の中には Spring のアノテーションを書きません（NFR8.2。按分などのテストを Spring なしで書けるようにするため）。

## 2. 依存の向き（NFR8.3）

components.md の依存の向き（Cli が全部品を呼ぶ。StructureAnalyzer → LineClassifier、CallGraphBuilder → StructureAnalyzer、ReachabilityAnalyzer → CallGraphBuilder、ReportWriter → Messages、Messages 以外の全部品 → CoreModel）にない参照を禁じます。`cherry.fsa.app` だけは、登録のために全部品の実装を参照してよいとします。

## 3. ArchUnit のテスト（NFR8.1〜NFR8.3）

| 規則 | 内容 |
|---|---|
| 公開の範囲 | 部品のパッケージの外から参照できるのは、決めたインターフェース・型だけ |
| Spring 禁止 | `cherry.fsa.cli` と `cherry.fsa.app` 以外は `org.springframework` を参照しない |
| 依存の向き | 2 の向き以外の、パッケージの間の参照がない。循環がない |
| ネットワーク禁止 | `security-design.md` の 1 |

## 4. 差し替え（NFR8.4）

- 各部品は契約のインターフェースの実装として登録します。Cli はインターフェースだけを受け取ります。
- 按分の部品のテストは、手で作った AllocationInput を渡すだけで動きます（ほかの部品も Spring も要らない）。
- Cli のテストでは、部品を偽物の実装に差し替えて、終了コードの決め方（NFR7.6）を確かめられます。
