# Functional Specification — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`inception/units-generation/unit-of-work.md`（U6 の範囲：FR6.1）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR6.1・A-04・NFR3）、`inception/domain-design/components.md`（EntrypointSuggester、ADR-006）、`inception/contract-design/contract-summary.md`（C6・E1・E2）。回答は `functional-design-questions.md`（Q1〜Q3）。規則は `rules.md`、エンティティは `entities.md`。

## 1. この Unit で作るもの

| 部品 | 作るもの |
|---|---|
| EntrypointSuggester（新規、`cherry.fsa.suggest`） | 候補の拾い方（BR1）、機能 ID（BR2）、ひな形の出力（BR3） |
| Cli（`suggest-entrypoints` コマンド） | 設定・列挙・構造の解析・候補・出力の流れと表示（BR4） |

## 2. ワークフロー

### WF1 suggest-entrypoints

1. 設定を決める（u4 の SettingsResolver。--project-root は必須）。誤りは最大 20 件を表示して終了コード 1。
2. 出力先を確かめる：ディレクトリがない、ファイルが既にある → 入力の誤り（BR3.2）。
3. モジュールを検出し、ファイルを列挙する（u4）。
4. 行を分類し、構造を解析する（u2。構文解析の専用スレッドの上）。
5. 候補を拾う（BR1）→ 機能 ID を付ける（BR2）。
6. ひな形を一時ファイルに書いてから名前を変える（BR3.1・BR3.2）。候補がなければ空のひな形（BR3.3）。
7. 標準出力に要約（種類ごとの候補の数、書いたファイル、解析できなかったファイルの数。候補なしなら「候補なし」）。終了コード 0。

### WF2 候補の拾い方（EntrypointSuggester.suggest）

1. ソースのアノテーション型から、標準のアノテーションへの対応表を作る（合成を推移的に。BR1.1）。
2. Controller の型（BR1.2）と、CommandLineRunner・ApplicationRunner を実装した型（BR1.4）を決める。
3. 各メソッドについて、BR1.2〜BR1.4 のどれに当てはまるかを決め、BR1.5 の除外を当て、BR1.6 の順で1つにする。
4. シグネチャの辞書順に並べ、機能 ID と説明を付ける（BR2・BR3.1）。

## 3. 状態の移り変わり

この Unit には、長く続く状態はありません（1回のコマンドで完結する）。1つのメソッドの判定は次のとおりです。

```mermaid
flowchart TD
    M[メソッド] --> B{本体がある・解析できた}
    B -- いいえ --> X[候補にしない]
    B -- はい --> R{マッピングあり かつ 型が Controller}
    R -- はい --> C1[REQUEST_MAPPING]
    R -- いいえ --> E{EventListener 系}
    E -- はい --> C2[EVENT_LISTENER]
    E -- いいえ --> S{Scheduled 系}
    S -- はい --> C3[SCHEDULED]
    S -- いいえ --> N{Runner の run}
    N -- はい --> C4[RUNNER]
    N -- いいえ --> X
```

テキストでの説明：本体のないメソッドと解析できなかったファイルのメソッドは候補にしません。それ以外は、Controller のリクエストマッピング、イベントリスナー、定期実行、Runner の run の順に当てはめ、最初に当てはまった種類の候補にします。

## 4. エンティティの関係（entities.md からの写し）

```mermaid
erDiagram
    MethodUnit ||--o| EntrypointCandidate : "signature"
    EntrypointCandidate ||--|| TemplateFeature : "1 候補 = 1 機能"
```

テキストでの説明：候補は u2 のメソッド1つに対応し、ひな形の機能1つになります。

## 5. 規則の要約（rules.md からの写し）

| 群 | 内容 |
|---|---|
| BR1 | FQCN で比べ合成をたどる。Controller のマッピング、イベントリスナー、定期実行、Runner の run。本体のないもの・解析不可は除く。1 メソッド 1 候補 |
| BR2 | 1 候補 1 機能。ID はクラスの単純名＋メソッド名の大文字の _ 区切り、重なれば _2 … |
| BR3 | E2 の YAML でそのまま読める、説明にパス、日時は書かない。既存のファイルは上書きしない。候補なしは空のひな形で終了コード 0 |
| BR4 | 設定 → 列挙 → 構造 → 候補 → 出力。到達と按分は動かさない |

## 6. テストのフィクスチャ

| フィクスチャ | 中身 | 確かめること |
|---|---|---|
| `suggest-basic` | `@RestController` のクラス（型の `@RequestMapping("/orders")` とメソッドの `@GetMapping("/{id}")`・`@PostMapping`）、`@EventListener` のメソッド、`@Scheduled` のメソッド、`CommandLineRunner` の実装、`ApplicationRunner` の実装 | 5 種類がひな形に出る。ひな形を直さずに analyze に渡して読める（FR6.1 の1つめの受け入れ基準） |
| `suggest-composed` | 独自の `@UseCaseMapping`（`@PostMapping` を付けた合成）と、それを付けた合成の合成、`@TransactionalEventListener` | 合成を推移的にたどって拾う（Q3） |
| `suggest-edge` | `@Controller` でないクラスの `@GetMapping`、抽象メソッドの `@Scheduled`、同じ単純名の Controller が2つのパッケージに、オーバーロード、64 文字を超える名前、`HTTPClientController` | 拾わないもの、ID の _2、切り詰め、単語の区切り |
| `suggest-none` | 候補のないソース | 「候補なし」、空のひな形、終了コード 0（FR6.1 の2つめの受け入れ基準） |

出力先に既にファイルがあるとき（終了コード 1、上書きしない）と、同じ入力で2回出力して同じ内容になることも確かめます。フィクスチャの `.java` にはライセンスヘッダーと `package` の行を付け、整形はしません。

## 7. この Unit で作らないもの

- Spring Batch のジョブやメッセージング（Kafka など）のリスナー（A-04）。
- `--lang en` の英語の表示（u5 の Messages で仕上げる）。u6 は日本語の文言を Messages のキーとして用意する。
