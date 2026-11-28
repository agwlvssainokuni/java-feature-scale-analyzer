# Logical Components — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-requirements/` の6文書（`performance-requirements.md`・`security-requirements.md`・`scalability-requirements.md`・`reliability-requirements.md`・`observability-requirements.md`・`tech-stack-decisions.md`）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`。この Unit の NFR の設計は `security-design.md`・`reliability-design.md`・`observability-design.md`・`performance-design.md`・`scalability-design.md`。

このツールは1つの実行可能 JAR を1つのプロセスで動かします。サーバー・データベース・キュー・クラウドの資源はありません。論理的な構成要素は、プロセスの中の層と、プロセスの外にあるファイルだけです。

## 構成要素

| 構成要素 | 中身 | 失敗したときの範囲 | NFR の設計が効くところ |
|---|---|---|---|
| 起動の層（`cherry.fsa.app`） | `main`、Spring Boot（Web なし）、`ApplicationRunner`、部品の登録 | プロセス全体（終了コード 3） | 終了コードの流れ（`reliability-design.md` 1）、表示を汚さない（同 3）、Web を起動しない（`security-design.md` 1） |
| コマンドの層（`cherry.fsa.cli`） | picocli のコマンド、解析の流れ（WF1）、進み具合・要約・エラーの表示 | 1回の実行（終了コード 1 / 2 / 3） | 引数と設定を分ける（`reliability-design.md` 2）、表示の3つの経路（`observability-design.md` 1） |
| 解析の部品（11部品） | `scalability-design.md` 1 の表のパッケージ | 1つのファイル（UNPARSED・未解決として続ける）か、1回の実行（内部エラー） | 部品の分離と依存の向き（`scalability-design.md`）、壊れた入力への強さ（`reliability-design.md` 4）、ネットワーク禁止（`security-design.md` 1） |
| 対象のリポジトリ（読むだけ） | 対象ルート配下の `.java` | — | 記号リンクを辿らない（`security-design.md` 3） |
| エントリポイント定義（読むだけ） | YAML のファイル | 1回の実行（終了コード 1） | 安全な読み込み（`security-design.md` 2） |
| 実行ディレクトリ（書くだけ） | `<outputDir>/<runId>/report.md` | 1回の実行 | 外へ書かない（`security-design.md` 3） |
| ターミナル | 標準出力・標準エラー | — | 表示の3つの経路（`observability-design.md` 1） |
| 許可した依存の一覧（ビルドの時） | 同梱するライブラリ・版・ライセンス・通信の機能の有無 | ビルドの失敗 | `security-design.md` 1・5 |

## 共有するもの

- プロセスの中で共有するのは、C1 の不変の値の型だけです。部品どうしで変更できる状態を共有しません。
- ファイルの読み書きは、対象のリポジトリ（読む）と実行ディレクトリ（書く）を分け、同じファイルを読みながら書くことはありません。

## Infrastructure Design へ

配置する先の資源はないため、Infrastructure Design で決めることは、CI（GitHub Actions の3 OS の行列）と、配布物の作り方（実行可能 JAR。仕上げは u7）だけです。
