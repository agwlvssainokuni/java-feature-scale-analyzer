# Functional Specification — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/units-generation/unit-of-work.md`（U1 の範囲と担うこと）、`inception/units-generation/unit-of-work-story-map.md`（U1 は NFR5・NFR7・NFR8 を持ち、FR1.7 の正規形と FR4.6 の総量の整合を最小で先に作る）、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（13 部品と呼ぶ順番）、`inception/contract-design/contract-summary.md`（C1〜C7・E1・E2・E5）。回答は `functional-design-questions.md`（Q1〜Q4）。ユーザーストーリーは作っていない（User Stories は省略）ため、要件ID で追跡します。

データの形の正は `entities.md`、判断の規則の正は `rules.md` です。この文書は、処理の流れ（ワークフロー）と状態の移り変わりの正です。

## 1. この Unit で通すもの

`fsa analyze --project-root <フィクスチャ> --entrypoints <定義>` を実行すると、①規模計測 → ②到達解析 → ③按分 → md 出力 が最後まで動き、総量の整合が OK になり、終了コード 0 で終わること。これを end-to-end のテストで確かめます（bolt-plan.md の B1 の完了の条件）。

全13部品のうち、u1 は EntrypointSuggester（u6）以外の 12 部品を、境界（入出力の型）だけは契約どおりに、中身は最小で作ります。部品ごとの u1 の範囲は `rules.md` の各規則に書いています。部品の分離（NFR8）は、部品ごとのパッケージと、部品の外に見せるものを契約の型に限ることで守ります（contract-summary.md の C2〜C6）。

## 2. ワークフロー

### WF1 analyze（正常の流れ）

1. Cli が引数を読み、EffectiveSettings を決める（BR10.1）。必須の引数がなければ WF2 へ。
2. Cli が DefinitionLoader にエントリポイント定義を読ませる（BR5.1・BR5.2）。誤りがあれば WF2 へ。
3. Cli が対象ルートを確かめ、ProjectScanner に対象ファイルを列挙させる（BR2.1・BR2.2）。
4. ここで入力の検証が終わる。Cli が RunStore に実行を作らせ、runId と実行ディレクトリを受け取る（BR9.1）。
5. **①規模計測**：各ファイルについて LineClassifier が行を分類し（BR3.1・BR3.2）、StructureAnalyzer がメソッドの範囲・6区分・帰属・implicitRole を決める（BR4.1〜BR4.6）。解析できないファイルは解析不可として続ける（BR4.6）。終わったら進み具合を1行出す（BR10.2）。
6. **②到達解析**：CallGraphBuilder が呼び出し箇所と未解決の呼び出しを記録し（BR6.1・BR6.2）、ReachabilityAnalyzer が機能ごとの到達・到達の種別・呼び出し回数・未到達を決める（BR7.1〜BR7.4）。見つからない起点は警告して続ける（BR5.4）。終わったら1行出す。
7. Cli が①②の結果から AllocationInput を組み立てる（C1。platformRules は空）。
8. **③按分**：AllocationEngine が按分と総量の整合を行う（BR8.1〜BR8.7）。
9. ReportWriter が実行ディレクトリに `report.md` を書く（BR9.2・BR9.3・BR9.4）。終わったら③の1行を出す。
10. Cli が要約（整合の OK / NG、未解決の件数、解析不可の件数、出力先）を出す（BR10.2）。
11. 整合が OK なら終了コード 0、NG なら 2（BR10.3）。

```mermaid
sequenceDiagram
    participant U as 利用者
    participant C as Cli
    participant D as DefinitionLoader
    participant P as ProjectScanner
    participant R as RunStore
    participant L as LineClassifier
    participant S as StructureAnalyzer
    participant G as CallGraphBuilder
    participant A as ReachabilityAnalyzer
    participant E as AllocationEngine
    participant W as ReportWriter
    U->>C: fsa analyze
    C->>D: loadEntrypoints
    C->>P: scan
    C->>R: createRun
    C->>L: classify（ファイルごと）
    C->>S: analyze
    C->>G: build
    C->>A: analyze
    C->>E: allocate(AllocationInput)
    C->>W: write(md)
    C-->>U: 進み具合・要約・終了コード
```

<!-- Text fallback: 利用者が fsa analyze を実行すると、Cli が DefinitionLoader で定義を読み、ProjectScanner で対象ファイルを得て、RunStore で実行を作る。次に LineClassifier と StructureAnalyzer で①、CallGraphBuilder と ReachabilityAnalyzer で②、AllocationEngine で③を行い、ReportWriter が md を書く。最後に Cli が進み具合・要約・終了コードを返す。StructureAnalyzer が LineClassifier の結果を使うなどの部品間の受け渡しは Cli を通して行う。 -->

### WF2 入力の誤り（Q3）

1. 手順 1〜3 のどこかで、必須の引数がない・知らないオプション・定義ファイルが読めない・項目が欠けている・対象ルートがない、のどれかを見つける。
2. その部品は FsaInputException（何が・なぜ・どう直すか）を投げる（BR11.1）。
3. Cli は標準エラーに日本語で表示し、終了コード 1 で終わる。実行ディレクトリは作らない（手順 4 の前のため）。

### WF3 総量の不整合

1. 手順 8 で整合が NG になる（BR8.5）。
2. 手順 9・10 はそのまま行う。md の総量の整合の節と要約に「NG」と差を出す。
3. 終了コード 2 で終わる（BR10.3）。

u1 の規則どおりなら NG にはなりません。NG の流れは、テストで按分の結果を細工して確かめます（FR4.8 の受け入れ基準と同じ考え方。仕上げは u5）。

### WF4 予期しない内部エラー

1. どこかで想定外の例外、または内部の不変条件の破れ（BR1.2 の分母 0、BR3.2・BR4.4・BR8.6 の不一致）が起きる。
2. Cli は FsaInternalException として原因を標準エラーに出し、終了コード 3 で終わる（BR10.3）。

### WF5 按分の手順（AllocationEngine の中）

1. 全体総量を、すべてのファイルの totals の和として求める。
2. 解析不可のファイルの totals を UNPARSED に入れる（BR8.4）。
3. 解析できたファイルごとに、メソッドを1つずつ按分する。到達した機能が 0 なら UNREACHED（BR8.2）、1つ以上なら均等割り（BR8.1）。
4. そのファイルのメソッド外の行を、手順 3 の行き先ごとの比率で按分する。メソッドがなければ UNREACHED（BR8.3）。
5. そのファイルの未帰属の行を UNATTRIBUTED に入れる（BR8.4）。
6. 機能ごとの合計と内訳（BR8.6）、枠ごとの合計を求める。
7. 行き先の合計を全体総量と比べ、OK / NG と差を決める（BR8.5）。
8. 決まった順に並べて返す（BR8.7）。

## 3. 状態の移り変わり

### ST1 行の分類の状態機械（LineClassifier、BR3.1）

| 今の状態 | 読んだもの | 次の状態 | その行に付くもの |
|---|---|---|---|
| 通常 | `//` | 通常（行末まで読み飛ばす） | コメント |
| 通常 | `/*` | ブロックコメントの中 | コメント |
| 通常 | `"` | 文字列の中 | コード |
| 通常 | 空白以外のその他 | 通常 | コード |
| ブロックコメントの中 | `*/` | 通常 | コメント |
| ブロックコメントの中 | その他 | ブロックコメントの中 | コメント（空白だけならなし） |
| 文字列の中 | `\` と次の1文字 | 文字列の中 | コード |
| 文字列の中 | `"` | 通常 | コード |

行の終わりに、付いたものにコードがあれば CODE、コメントだけなら COMMENT、何もなければ BLANK とします。「文字列の中」で行が終わったときは、u1 では「通常」に戻します（テキストブロックは u2）。

```mermaid
stateDiagram-v2
    [*] --> Normal
    Normal --> BlockComment: ブロックコメントの開始
    BlockComment --> Normal: ブロックコメントの終了
    Normal --> InString: 二重引用符
    InString --> InString: エスケープ
    InString --> Normal: 二重引用符か行末
    Normal --> Normal: 行コメントかその他
```

<!-- Text fallback: 状態は Normal（通常）・BlockComment（ブロックコメントの中）・InString（文字列の中）の3つ。Normal で /* を読むと BlockComment、*/ で Normal に戻る。Normal で二重引用符を読むと InString、エスケープはそのまま InString、二重引用符か行末で Normal に戻る。Normal で // を読むと行末までコメントとして Normal のまま。 -->

### ST2 1回の実行の状態（Cli）

| 状態 | 次へ進む条件 | 失敗したとき |
|---|---|---|
| 設定の確定 | 引数が正しい | 終了コード 1（実行を作らない） |
| 入力の検証 | 定義と対象ルートが正しい | 終了コード 1（実行を作らない） |
| 実行の作成 | 実行ディレクトリができた | 終了コード 1（出力先を直す） |
| ①規模計測 | 全ファイルを処理した | 内部エラーなら 3 |
| ②到達解析 | 全機能を辿った | 内部エラーなら 3 |
| ③按分と出力 | md を書いた | 内部エラーなら 3 |
| 終了 | 整合 OK なら 0、NG なら 2 | — |

## 4. エンティティの関係（entities.md からの写し）

```mermaid
erDiagram
    EffectiveSettings ||--|| Run : "runId"
    Module ||--o{ SourceFile : "持つ"
    SourceFile ||--|| FileLineProfile : "行の分類"
    FileLineProfile ||--|| FileMeasurement : "6区分"
    SourceFile ||--o{ MethodUnit : "宣言する"
    SourceFile ||--o{ TypeUnit : "宣言する"
    MethodUnit ||--o{ CallSite : "呼び出し元・先"
    MethodUnit ||--o{ UnresolvedCall : "呼び出し元"
    FeatureDefinition ||--o{ FeatureReach : "到達"
    MethodUnit ||--o{ FeatureReach : "到達される"
    AllocationResult ||--o{ AllocationShare : "明細"
```

<!-- Text fallback: 実行の設定は実行1つに対応する。モジュールはソースファイルを持ち、ソースファイルごとに行の分類と6区分の計測が1つある。ソースファイルはメソッドと型を宣言する。メソッドは呼び出し箇所の呼び出し元・呼び出し先になり、未解決の呼び出しの呼び出し元にもなる。機能とメソッドの組ごとに到達が記録される。按分の結果は按分の明細を持つ。按分の結果と明細は、ほかのエンティティを ID の値でだけ持つ。 -->

AllocationResult と AllocationShare は、featureId・シグネチャ・パスを値として持ち、ほかの部品のエンティティを参照しません（components.md、ADR-005）。

## 5. 規則の要約（rules.md からの写し）

- 共通の値：シグネチャの正規形（BR1.1）、正確な分数（BR1.2）、引数を省いた指定（BR1.3）
- 入力：ルートを1モジュールとして列挙（BR2.1・BR2.2）、YAML のエントリポイント定義（BR5.1〜BR5.4）
- ①規模計測：行の分類（BR3.1・BR3.2）、メソッドの範囲・6区分・帰属・役割・解析不可（BR4.1〜BR4.6）
- ②到達解析：直接の呼び出しと未解決（BR6.1・BR6.2）、到達・種別・回数・未到達（BR7.1〜BR7.4）
- ③按分：均等割り・各枠・メソッド外の比率・総量の整合・内訳・並び順（BR8.1〜BR8.7）
- 出力と表示：実行ディレクトリ（BR9.1）、md の2節と丸めの注記（BR9.2・BR9.3）、文言（BR9.4）、引数・進み具合・終了コード・ネットワークなし（BR10.1〜BR10.4）、エラーの契約（BR11.1・BR11.2）

## 6. フィクスチャ（Q4）

end-to-end のテストに使う、1モジュールの小さな Spring Boot 風のソースです（Spring の依存は持たず、アノテーションの名前だけを使えればよい）。

| ファイル | 中身 | 通すもの |
|---|---|---|
| `OrderController` | Service をコンストラクタで受け取る。`place(String)` と `cancel(String)` が、それぞれ Service を直接呼ぶ | 起点（ENTRY_POINT）、直接の呼び出し。コンストラクタは u1 では未到達（暗黙の紐づけは u3） |
| `OrderService` | 2つの機能が共有する `validate(...)`、`place` だけが呼ぶ `register(...)`、どこからも呼ばれない `legacyExport()`。`validate` は `var` と switch のパターンを使い、外部ライブラリのメソッドを1回呼ぶ。最後のクラスの閉じ括弧の後にコメント | 分数の按分（1/2）、DIRECT と ALLOCATED、UNREACHED、未解決（NOT_IN_SOURCE）、UNATTRIBUTED |
| `OrderLine` | フィールドだけの record（メソッドなし） | メソッドのないファイルのメソッド外 → UNREACHED |
| エントリポイント定義 | `ORDER_PLACE`（`place`）と `ORDER_CANCEL`（`cancel`。引数を省いた指定） | 引数ありの指定と省いた指定（BR1.3） |

確かめること：

- 総量の整合が code・comment・blank のそれぞれで OK になり、終了コードが 0 になる
- `validate` の行が2つの機能に半分ずつ入る。`register` の行は `ORDER_PLACE` にだけ DIRECT で入る
- `legacyExport()` とコンストラクタ、`OrderLine` の行が UNREACHED に、ファイル末尾のコメントが UNATTRIBUTED に入る
- 未解決の呼び出しが1件以上あり、要約に件数が出る
- PLATFORM と UNPARSED は 0 になる（基盤のクラスと構文エラーのファイルは含めない。u5・u2 で扱う）

各行の期待値（行数）は、フィクスチャを作るときにテストの中に書きます。按分と総量の整合のテストは、手で作った AllocationInput でも先に書きます（team.md の Testing Posture）。

## 7. この Unit で作らないもの

| 内容 | 作る Unit |
|---|---|
| テキストブロック・文字リテラル・BOM・CRLF・不正な文字コード、メソッドの範囲の全規則、INJECT_CONSTRUCTOR / GETTER_SETTER、型の情報の全体 | u2 |
| モジュールをまたぐ解決、ラムダ・初期化・インターフェース経由の呼び出し、暗黙の紐づけ、最短経路、依存 JAR、差し込み口 | u3 |
| Maven / Gradle のモジュール検出、JSON の定義、基盤コード定義、設定ファイル、除外の指定、行番号つきのエラー表示 | u4 |
| 基盤枠、CALL_COUNT、中間データと report コマンド、jsonl / json / csv、md の残りの4節と英語、全サブコマンドの一覧 | u5 |
| エントリポイント候補の抽出 | u6 |
| 実行可能 JAR・LICENSE / NOTICE・使い方の説明 | u7 |

ビルド設定と 3 OS の CI（NFR7）も u1 で用意しますが、処理の振る舞いではないため、この文書では扱いません（Code Generation で作ります）。
