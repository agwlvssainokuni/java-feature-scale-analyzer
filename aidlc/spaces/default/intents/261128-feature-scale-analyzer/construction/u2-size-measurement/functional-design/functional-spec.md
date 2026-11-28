# Functional Specification — u2-size-measurement（規模計測①の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U2：LineClassifier と StructureAnalyzer を要件どおりに仕上げる）、`inception/units-generation/unit-of-work-story-map.md`（FR2.1〜FR2.6・NFR2・NFR4・NFR9）、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`（C2 の `LineClassifier.classify`・`StructureAnalyzer.analyze`）。回答は `functional-design-questions.md`（Q1〜Q6）。ユーザーストーリーはないため、要件ID で追跡します。

データの形の正は `entities.md`、判断の規則の正は `rules.md` です。この文書は処理の流れと状態の移り変わりの正です。

## 1. この Unit で仕上げるもの

| 部品 | u1 の最小版 | u2 で仕上げる |
|---|---|---|
| LineClassifier | 行コメント・ブロックコメント・文字列（エスケープ） | テキストブロック・文字リテラル・CR・BOM・不正な文字コード（BR1.1〜BR1.6） |
| StructureAnalyzer | 通常のメソッドとコンストラクタ、基本の帰属、ENTRY_POINT / NORMAL | 全種類のメソッドの範囲・重なり・入れ子（BR2）、帰属の全規則（BR3）、INJECT_CONSTRUCTOR・GETTER_SETTER（BR4）、型の情報の全体（BR6） |
| テスト | フィクスチャ1つ | 境界の場合のフィクスチャと cloc との比較（BR7） |

部品の外に見せるもの（C2 のインターフェース）は変えません。Cli・按分・出力は変わりません。

## 2. ワークフロー

### WF1 1つのファイルの計測

1. Cli が、ProjectScanner が列挙したファイルのバイト列を読む。読めなければ、行のない FileLineProfile（totals 0、理由つき）を作り、StructureAnalyzer がそのファイルを UNPARSED にする（BR5.2）。次のファイルへ。
2. LineClassifier が、BOM を除き（BR1.4）、UTF-8 で読む。読めないバイトは置き換え、ENCODING_INVALID を残す（BR1.6）。
3. LineClassifier が、改行（LF・CRLF・CR）で行に分け、状態機械（ST1）で各行を分類し、合計を確かめる（BR1.5）。
4. StructureAnalyzer が、手順 2 の本文を Java 25 として構文解析する。失敗すれば BR5.1 で UNPARSED にし、手順 8 へ。
5. StructureAnalyzer が、型を集め（BR6.4）、Spring の印を決め（BR6.3。独自の印は全ファイルの型を集めた後に決める。WF2）、メソッドを集めて範囲を決める（BR2.1〜BR2.3）。
6. 範囲の中の行をメソッドに、範囲の外の CODE 行をメソッド外に数え（BR2.4）、コメント・空行の帰属を決める（BR3.1〜BR3.3）。
7. implicitRole を付ける（BR4.1〜BR4.4）。
8. 6区分＋未帰属＝ファイル合計を確かめる（BR2.5）。

### WF2 全ファイルを通した2段の処理（StructureAnalyzer の中）

Spring の独自の印（BR6.3）と型の名前の解決（BR6.2 の (4)・(6)）は、ほかのファイルの型を知らないと決められません。そのため StructureAnalyzer は2段で処理します。

1. 第1段：全ファイルを構文解析し、型の一覧（FQCN・アノテーション・親の型）を作る。
2. 印を決める：標準の印を持つアノテーション型から始め、印が付いたアノテーション型を、増えなくなるまで印に加える。
3. 第2段：ファイルごとに WF1 の手順 5〜8 を行う。シグネチャと INJECT_CONSTRUCTOR の判定には、第1段の型の一覧と手順 2 の印を使う。
4. 全ファイルの後に、シグネチャと型の FQCN が重なっていないかを確かめ、重なれば後のものを区別して DUPLICATE_SIGNATURE を残す（BR6.5）。

構文木はファイルごとに一度だけ作り、2段で使い回します（`ParsedSources` として CallGraphBuilder にも渡す。C2）。

### WF3 cloc との比較（テスト。BR7）

1. 境界の場合のフィクスチャ（3章）を用意する。
2. 保存した cloc の結果（ファイルごとの code / comment / blank と cloc の版）を読む。
3. 各フィクスチャを LineClassifier で数え、保存した結果と比べる。違いが既知の違いの一覧にあれば通す。
4. cloc がパスにあれば、実際の cloc を実行して同じ比べ方をする。なければ理由を残して飛ばす。

## 3. 状態の移り変わり

### ST1 行の分類の状態機械（BR1.1〜BR1.3）

| 今の状態 | 読んだもの | 次の状態 | その行に付くもの |
|---|---|---|---|
| 通常 | `//` | 通常（行末まで読み飛ばす） | コメント |
| 通常 | `/*` | ブロックコメントの中 | コメント |
| 通常 | `"""` ＋行末まで空白 | テキストブロックの中 | コード |
| 通常 | `"` | 文字列の中 | コード |
| 通常 | `'` | 文字リテラルの中 | コード |
| 通常 | 空白以外のその他 | 通常 | コード |
| ブロックコメントの中 | `*/` | 通常 | コメント |
| 文字列の中・文字リテラルの中・テキストブロックの中 | `\` と次の1文字 | 同じ | コード |
| 文字列の中 | `"` | 通常 | コード |
| 文字列の中・文字リテラルの中 | 行末 | 通常（閉じていない） | — |
| 文字リテラルの中 | `'` | 通常 | コード |
| テキストブロックの中 | `"""`（`\` で始まらない） | 通常 | コード |
| テキストブロックの中 | 行末 | テキストブロックの中 | 空白だけの行は BLANK、それ以外は CODE（BR1.3） |

```mermaid
stateDiagram-v2
    [*] --> Normal
    Normal --> BlockComment: ブロックコメントの開始
    BlockComment --> Normal: ブロックコメントの終了
    Normal --> InString: 二重引用符
    InString --> Normal: 二重引用符か行末
    Normal --> InChar: 一重引用符
    InChar --> Normal: 一重引用符か行末
    Normal --> TextBlock: 三重の二重引用符
    TextBlock --> Normal: 三重の二重引用符
```

<!-- Text fallback: 状態は Normal（通常）・BlockComment（ブロックコメントの中）・InString（文字列の中）・InChar（文字リテラルの中）・TextBlock（テキストブロックの中）の5つ。Normal から、ブロックコメントの開始で BlockComment、二重引用符で InString、一重引用符で InChar、三重の二重引用符で TextBlock に移り、それぞれの終わりの記号で Normal に戻る。InString と InChar は行末でも Normal に戻り、TextBlock と BlockComment は行をまたいで続く。どの状態でもエスケープは次の1文字と合わせて読み飛ばす。 -->

### ST2 メソッドの範囲の決め方（BR2）

```mermaid
flowchart TD
    A[宣言] --> B{メソッドの中の<br/>ラムダ・無名・ローカル?}
    B -- はい --> C[囲むメソッドの行]
    B -- いいえ --> D{フィールドの初期化か<br/>初期化ブロックの中?}
    D -- はい --> E[メソッド外]
    D -- いいえ --> F{メソッドとする宣言?<br/>BR2.1}
    F -- はい --> G[独立したメソッド<br/>開始は最初のアノテーション等<br/>終了は閉じ括弧か ;]
    F -- いいえ --> E
```

<!-- Text fallback: 宣言ごとに、まずメソッドの中のラムダ式・無名クラス・ローカルクラスかを見て、そうなら囲むメソッドの行にする。次にフィールドの初期化か初期化ブロックの中かを見て、そうならメソッド外にする。それ以外で BR2.1 のメソッドとする宣言なら独立したメソッドとし、開始は最初のアノテーション・修飾子・型引数・宣言の行、終了は本体の閉じ括弧か末尾の ; の行。どれでもなければメソッド外。 -->

## 4. エンティティの関係（entities.md からの写し）

```mermaid
erDiagram
    SourceFile ||--|| FileLineProfile : "行の分類"
    FileLineProfile ||--|| FileMeasurement : "6区分"
    SourceFile ||--o{ TypeUnit : "宣言する"
    TypeUnit ||--o{ MethodUnit : "持つ"
    TypeUnit ||--o| TypeUnit : "外側の型"
```

<!-- Text fallback: ソースファイルごとに行の分類が1つあり、それにもとづいて6区分の計測が1つある。ソースファイルは型を宣言し、型はメソッドを持つ。入れ子の型は外側の型を1つ持つ。 -->

## 5. 規則の要約（rules.md からの写し）

- 行の分類：状態機械、文字列・文字・テキストブロックの中のコメント記号はコード、テキストブロックの中の空行は BLANK（cloc に合わせる）、LF・CRLF・CR と BOM、合計＝物理行数、不正な文字コードは置き換えて続ける（BR1.1〜BR1.6）
- メソッドの範囲：メソッドとする宣言、範囲の始まりと終わり、重なり、メソッド外、6区分の合計（BR2.1〜BR2.5）
- 帰属：直後のコードの持ち主、後ろにコードがなければ未帰属、範囲の中はそのメソッド（BR3.1〜BR3.3）
- implicitRole：優先順位、ENTRY_POINT、INJECT_CONSTRUCTOR（Spring の印か @Autowired）、GETTER_SETTER（厳密）（BR4.1〜BR4.4）
- 解析不可：構文の失敗と読み込みの失敗（BR5.1・BR5.2）
- シグネチャと型：正規形、依存 JAR なしの名前の解決、Spring の標準と独自の印、型の情報（BR6.1〜BR6.4）
- cloc との比較：保存した結果と既知の違い、手元の cloc（BR7.1・BR7.2）

## 6. 境界の場合のフィクスチャ（テスト）

LF・UTF-8 の場合は `src/test/resources/fixtures/measurement/` に、1つの場合を1ファイルで置きます（team.md の Code Style のとおり、フィクスチャにもライセンスヘッダーを付け、整形はしない）。CRLF・CR・混在・BOM・Shift_JIS の場合は、`.gitattributes` の LF への統一とライセンスヘッダーの付与で中身が変わってしまうため、ファイルとして置かず、テストの中でバイト列として作って一時ディレクトリに書き出します（BR7.3）。

| 場合 | 確かめること | 規則 |
|---|---|---|
| テキストブロック（空行・`//`・`"` を含む） | 空行は BLANK、ほかは CODE、中の記号はコメントでない | BR1.2・BR1.3 |
| 文字リテラル（`'"'`、`'\''`、`'/'`） | 文字列の状態に入らない | BR1.2 |
| 文字列の中の `//`・`/*` | CODE | BR1.2 |
| CRLF のファイル・CR のファイル・LF と CRLF の混在 | 物理行数と合計が一致し、LF の同じ内容と同じ結果 | BR1.4・BR1.5 |
| BOM 付き | BOM なしと同じ結果 | BR1.4 |
| Shift_JIS のコメントを含むファイル | 行数が同じ、ENCODING_INVALID、構文解析は通る | BR1.6 |
| アノテーション2行・宣言1行・本体3行・閉じ括弧1行 | メソッド内のコードが7行（FR2.3 の AC） | BR2.2 |
| 抽象メソッド・default メソッド・record のコンパクトコンストラクタ・enum 定数の本体のメソッド・アノテーション型の要素 | それぞれ1つのメソッド。record の成分の並びと enum の定数の並びはメソッド外（FR2.3 の AC） | BR2.1・BR2.4 |
| 1行に2つのメソッド（2つ目の本体も同じ行） | 行は先のメソッド。後のメソッドは startLine ≦ endLine のまま inMethod が 0 | BR2.3 |
| 同じ FQCN の型を持つ2つのファイル | 後のものの declaringType を区別し、DUPLICATE_SIGNATURE | BR6.5 |
| enum 定数の本体のメソッド | declaringType は enum の FQCN $ 定数名 | BR6.1 |
| 限定名（`Map.Entry`）・完全修飾名・基本型の引数 | シグネチャの正規形 | BR6.2 |
| メソッドの中のラムダ・無名クラス・ローカルクラス | 囲むメソッドの行 | BR2.1 |
| フィールドの初期化の中の無名クラス | メソッド外 | BR2.1 |
| 名前付きの内部クラスのメソッド | 独立したメソッド（FQCN は $ 区切り） | BR2.1・BR6.1 |
| メソッド A の後の空行2・Javadoc 3・アノテーション1・メソッド B | 空行と Javadoc は B（FR2.4 の AC） | BR3.1 |
| 最後の閉じ括弧の後の空行とコメント | 未帰属（FR2.4 の AC） | BR3.2 |
| フィールドの前のコメント | メソッド外（FR2.4 の AC） | BR3.1 |
| 単純な getter・ログを含む getter・@Service の引数つきコンストラクタ・起点に指定した getter | GETTER_SETTER・NORMAL・INJECT_CONSTRUCTOR・ENTRY_POINT（FR2.5 の AC） | BR4 |
| 流れるような setter・is* で boolean 以外 | NORMAL | BR4.4 |
| 独自の印（`@UseCase` に `@Component`）のクラスのコンストラクタ | INJECT_CONSTRUCTOR | BR4.3・BR6.3 |
| 構文エラーのファイル | UNPARSED、理由、全行メソッド外、ほかのファイルは変わらない（FR2.6 の AC） | BR5.1 |
| 総称型・可変長・入れ子の型の引数 | シグネチャの正規形 | BR6.1・BR6.2 |

cloc の保存した結果は、このフィクスチャ一式に対して作ります（BR7.1）。

## 7. この Unit で作らないもの

| 内容 | 作る Unit |
|---|---|
| 呼び出しの解決（依存 JAR を使った型の解決を含む）、暗黙の紐づけ | u3 |
| モジュールの検出、除外の指定、パスの正規化の仕上げ | u4 |
| 中間データ（files / types / methods の jsonl）の書き出し、公開 OSS での cloc との比較の実測 | u5・Build and Test |
