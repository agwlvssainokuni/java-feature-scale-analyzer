# Functional Specification — u5-allocation-output（按分と出力③の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U5 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR4・FR5・FR7、NFR3）、`inception/domain-design/components.md`（AllocationEngine・RunStore・ReportWriter・Messages・Cli、ADR-003・ADR-005）、`inception/contract-design/contract-summary.md`（C1・C5・C7・E1・E5・E6）。回答は `functional-design-questions.md`（Q1〜Q4）。規則は `rules.md`、エンティティは `entities.md`。

## 1. この Unit で仕上げるもの

| 部品 | u1 の最小版 | u5 で仕上げる |
|---|---|---|
| AllocationEngine | EQUAL_REACH、メソッド外の比率、4つの枠、整合 | 基盤・共通枠（BR1）、CALL_COUNT（BR2.2）、メソッド外の細部（BR3.1）、表示の注記（BR4.2）、内訳の3つの行の種類（BR5.1） |
| RunStore | 実行のディレクトリ | 中間データの全ファイル（BR7.2）、読み込み（BR6.1） |
| ReportWriter | md の2節（日本語） | jsonl・json・csv・md の全形式（BR8）、md の6節（BR8.3） |
| Messages | 日本語 | 英語（BR10.1） |
| Cli | analyze | report（BR6）、進み具合と要約の言語（BR9.1）、サブコマンドと終了コード（BR9.2・BR9.3） |

## 2. ワークフロー

### WF1 analyze（③の部分）

1. u4 の入力の確かめが通ったら、実行のディレクトリを作る（BR7.1）。
2. ①②の後で、中間データを書く（BR7.2）。
3. AllocationInput を作り、按分する（BR1〜BR5）。
4. ReportModel を作り、選んだ形式で書く（BR8）。reconciliation.json は必ず書く。
5. 要約を出す（BR9.1）。整合が NG なら終了コード 2（BR4.3）。

### WF2 report

1. 設定を決める（BR6.3。元の実行の値を既定に）。
2. 中間データを読む（schemaVersion を確かめる。BR6.1）。--entrypoints があれば digest を比べる（BR6.2）。
3. 新しい実行のディレクトリを作り、中間データを写す（BR6.1・BR7.1）。
4. AllocationInput を中間データから作り、按分し、書く（WF1 の 3〜5）。

## 3. 状態の移り変わり

### ST1 1つのメソッドの行の行き先（BR1・BR2）

```mermaid
flowchart TD
    M[メソッドの inMethod の行] --> F{ファイルが FILE の基盤}
    F -- はい --> P[PLATFORM]
    F -- いいえ --> R{メソッドが CLASS・METHOD の基盤}
    R -- はい --> P
    R -- いいえ --> N{到達した機能の数}
    N -- 0 --> U[UNREACHED]
    N -- 1 以上 --> A{按分の方式}
    A -- EQUAL_REACH --> E[機能の数で均等]
    A -- CALL_COUNT --> W{重みの合計}
    W -- 0 --> E
    W -- 1 以上 --> C[重みの比]
```

テキストでの説明：ファイル単位の基盤に当てはまればファイル全体が PLATFORM、メソッドが基盤に当てはまればそのメソッドが PLATFORM です。それ以外は、到達した機能がなければ UNREACHED、あれば按分の方式に従って分けます。CALL_COUNT で重みの合計が 0 なら均等に分けて記録します。

## 4. エンティティの関係（entities.md からの写し）

```mermaid
erDiagram
    AllocationResult ||--o{ AllocationShare : "shares"
    AllocationResult ||--o{ FeatureTotals : "perFeature"
    AllocationResult ||--|| Reconciliation : "reconciliation"
    Run ||--|| EffectiveSettings : "settings"
    ReportModel ||--|| AllocationResult : "allocation"
    ReportModel ||--|| Run : "run"
```

テキストでの説明：按分の結果は明細（shares）、機能ごとの合計、整合を持ちます。レポートの元（ReportModel）は、按分の結果と実行の情報を持ちます。

## 5. 規則の要約（rules.md からの写し）

| 群 | 内容 |
|---|---|
| BR1 | 当てはまったメソッドだけ PLATFORM（到達は変えない）、ファイル単位はファイル全体 |
| BR2 | EQUAL_REACH は均等、CALL_COUNT は重み（ENTRY_POINT・IMPLICIT は +1、合計 0 は均等にして記録）、未到達は UNREACHED |
| BR3 | メソッド外はファイルのメソッドの行き先の比率、未帰属は UNATTRIBUTED、解析不可は UNPARSED |
| BR4 | 分数で整合、HALF_UP で丸めて差を注記、NG は全部書いて終了コード 2 |
| BR5 | 内訳は DIRECT・ALLOCATED・IMPLICIT の3つ、行の種類ごと |
| BR6 | report は中間データだけで、schemaVersion と定義の digest を確かめ、元の実行の値を既定に |
| BR7 | 実行のディレクトリは上書きしない、中間データは E5 の形 |
| BR8 | 選んだ形式を共通のデータから、明細は shares、csv は RFC 4180 と ' の付け方、md は6節と理由ごとに 50 件 |
| BR9 | 進み具合と要約、サブコマンド、終了コード |
| BR10 | 日本語と英語の文言 |

## 6. テストのフィクスチャ（按分の規則と総量の整合は、テストを先に書く）

| フィクスチャ・入力 | 確かめること |
|---|---|
| 手で作った AllocationInput（ADR-005） | FR4.1〜FR4.7 の各受け入れ基準（`*Util` の基盤、10/3、9 行を 6 と 3、IMPLICIT の DI コンストラクタ、メソッド外 8 行を 6 と 2、DTO、3つの枠、3.33 ×3 と差 0.01、両方式で OK、内訳の和）。重みの合計 0 の均等。ファイル単位の基盤（解析不可のファイルを含む） |
| 1行を枠から落とす細工の AllocationEngine | FR4.8（出力がすべて作られ、NG と差、終了コード 2） |
| `allocation-e2e`（マルチモジュール、基盤コード定義つき） | FR5.2（jsonl・csv・md で値が一致）、FR5.3（すべてのレコードに runId と rulesetVersion）、FR5.1（2回で2つのディレクトリ）、FR4.9（CALL_COUNT で report、新しい実行 ID と元の実行 ID、違う定義で終了コード 1） |
| カンマ・引用符・改行・`=` 始まりの値 | FR5.4（引用、列がずれない）、Q4（' の付け方） |
| --lang en | FR5.5（6節の見出しと説明文が英語、数値は同じ）、FR5.6（進み具合と要約が英語、OK / NG） |
| 知らないサブコマンド、正常・入力の誤り・不整合・内部エラー | FR7.1・FR7.2 |

## 7. この Unit で作らないもの

- 配布物の仕上げ（実行可能 JAR・NOTICE・使い方の説明。u7）。
- 入力の誤りの文の英語（初版は日本語。rules.md の Assumptions）。
