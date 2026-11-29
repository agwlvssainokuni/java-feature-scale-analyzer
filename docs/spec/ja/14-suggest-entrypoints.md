# 14. suggest-entrypoints

[目次](00-README.md)

`suggest-entrypoints` は、解析対象のソースのアノテーションと型の情報からエントリポイントの候補を拾い、[エントリポイント定義](06-inputs.md)のひな形（YAML）として書き出すコマンドである。機能 ID と説明には仮の値を入れ、利用者が直してから `analyze` に渡す前提とする。オプションは [コマンドライン](05-cli.md) で定める。

## 14.1 使いどころ

初めて解析するときの流れは次のとおりとする。

1. `suggest-entrypoints` でひな形を出す。
2. 利用者が、機能 ID と説明、機能とエントリポイントの対応を直す（複数のメソッドを 1 つの機能にまとめるのも、このとき利用者が行う）。
3. 必要なら[基盤コード定義](06-inputs.md)を書く。
4. `analyze` を実行する。

候補が 1 つ以上あるひな形は、直さずにそのまま `analyze` に渡しても読み込める形とする（14.7）。

## 14.2 流れ

1. 設定を決める（引数・設定ファイル・既定値。[コマンドライン](05-cli.md)）。
2. 出力先を作業ディレクトリから解き（絶対パスにして正規化する）、解析の前に確かめる（14.8 の 1）。誤りなら何も解析せずに終了コード 1 で終わる。
3. モジュールを検出してファイルを列挙し（[走査](07-scan-and-measure.md)）、行を分類して構造を解析する（[構造とシグネチャ](08-signatures.md)）。`--include-tests` を付けたときだけテストのコードも対象にする。
4. 候補を拾い（14.3・14.4）、仮の機能 ID（14.5）と説明（14.6）を付ける。
5. ひな形を組み立てて（14.7）書き出す（14.8）。候補が 0 件でも空のひな形を書き、終了コード 0 で終わる。
6. 標準出力に要約を書く（14.9）。

コールグラフ・到達・按分は動かさない。中間データも実行のディレクトリも作らず、診断（[診断](15-diagnostics.md)）も記録しない。書くのはひな形の出力先の 1 つのファイルだけである。

## 14.3 候補の種類

候補は、構造の解析で記録した通常のメソッド（`MethodUnit.Kind.METHOD`）で本体のあるものから拾う。候補かどうかは、メソッドと型に付いたアノテーションを、構造の解析と同じ規則（import から FQCN に解決した名前。[構造とシグネチャ](08-signatures.md)）で比べて決める。構文木は読まない（説明を作るときだけ読む。14.6）。

| 種類（`TriggerKind`） | 条件 | `triggerAnnotation` |
|---|---|---|
| `REQUEST_MAPPING` | 宣言した型に `org.springframework.stereotype.Controller` か `org.springframework.web.bind.annotation.RestController`（合成を含む）が付き、メソッドに `org.springframework.web.bind.annotation` の `RequestMapping`・`GetMapping`・`PostMapping`・`PutMapping`・`DeleteMapping`・`PatchMapping` のどれか（合成を含む）が付いている | メソッドに書かれた順で、条件に当てはまった最初のアノテーションの FQCN（合成ならその合成アノテーションの FQCN） |
| `EVENT_LISTENER` | メソッドに `org.springframework.context.event.EventListener` か `org.springframework.transaction.event.TransactionalEventListener`（合成を含む）が付いている。型の印（`@Component` など）は問わない | 同上 |
| `SCHEDULED` | メソッドに `org.springframework.scheduling.annotation.Scheduled` か `org.springframework.scheduling.annotation.Schedules`（合成を含む）が付いている。型の印は問わない | 同上 |
| `RUNNER` | メソッド名が `run` で static でなく、宣言した型がインターフェースでなく、その型が親の型をソースの中の型を通して推移的にたどって `org.springframework.boot.CommandLineRunner` を実装し引数が `(java.lang.String[])`、または `org.springframework.boot.ApplicationRunner` を実装し引数が `(org.springframework.boot.ApplicationArguments)` | 実装したインターフェースの FQCN |

- **合成アノテーション**：解析対象のソースのアノテーション型（`@interface`）のうち、上の表の標準のアノテーションが付いたものは、その標準のアノテーションと同じものとして扱う。合成アノテーションに付いた合成アノテーションも推移的にたどる。同じ型は二度たどらない（循環しても終わる）。
- **種類が複数に当てはまるとき**：1 つのメソッドは 1 つの候補とし、`REQUEST_MAPPING` → `EVENT_LISTENER` → `SCHEDULED` → `RUNNER` の順で先に当てはまった種類を選ぶ。
- **抽象クラスの `run`**：抽象クラスが宣言した本体のある `run` も候補にする。それを受け継いだ子のクラスの側では候補にしない（宣言したクラスの側で 1 回だけ）。
- **並び**：候補はシグネチャの辞書順に並べる。

候補は次の項目を持つ（`EntrypointCandidate`）：`signature`・`triggerKind`・`triggerAnnotation`・`suggestedFeatureId`（14.5）・`description`（14.6）・`relativePath`（宣言したファイル）・`line`（宣言の始まりの行。1 以上）。

## 14.4 拾わないもの

| 拾わないもの | 理由 |
|---|---|
| 本体のないメソッド（抽象メソッド・インターフェースの抽象メソッド） | 起点として動く本体がない |
| 通常のメソッドでないもの（コンストラクタ・record のコンパクトコンストラクタ・アノテーション型の要素） | 入口として呼ばれるものではない |
| 解析できなかったファイル（`UNPARSED`）のメソッド | メソッドの境界とアノテーションが分からない。件数は標準出力に出す（14.9） |
| 型にだけ付いた `@RequestMapping` | 入口はメソッドである。型の分はパスとして説明に使う（14.6） |
| static の `run` | Spring Boot が呼ぶ `run` ではない |
| インターフェースのメソッドに付いたリクエストマッピング、`@Bean` のメソッドがラムダで返す Runner | 構造の解析の情報だけでは本体のあるメソッドと結び付けられない。利用者が手で書く |
| ほかの種類の入口（メッセージのリスナーなど） | 対象外と決めた。利用者が手で書く |
| テストのコード（`--include-tests` を付けないとき） | 走査の対象外（[走査](07-scan-and-measure.md)） |

## 14.5 仮の機能 ID

仮の機能 ID は、宣言した型の単純名とメソッド名から作る（例：`cherry.app.order.OrderController#place(...)` → `ORDER_CONTROLLER_PLACE`）。

1. 型の単純名は、宣言した型の FQCN の最後の `.` と `$` の後ろとする。
2. 単純名とメソッド名のそれぞれで、ASCII の「小文字か数字の後の大文字」と「大文字の並びの最後の大文字で、後ろに小文字が続くもの」の前に `_` を入れる（`OrderController` → `Order_Controller`、`HTTPClient` → `HTTP_Client`）。
3. `単純名_メソッド名` の ASCII の英数字以外を `_` にし、続く `_` を 1 つにまとめ、前後の `_` を除いて大文字にする（`<init>` は `INIT`）。結果が空なら `FEATURE` とする。
4. 64 文字を超えれば 64 文字で切り、切った後ろに残る `_` を除く（63 文字以下になることがある）。
5. 同じ ID になる候補は、シグネチャの辞書順に並べ、最初のものはそのまま、2 つめから `_2`・`_3`…を付ける。番号を振る前に、ほかの候補がそのまま持つ ID をすべて押さえ、付けた ID がそれらや既に付けた ID と重なれば、重ならない次の番号にする。番号を付けても 64 文字に収まるよう、付け足す分（`_2` など）を残して元の ID を切り、切った後ろの `_` を除く。

できた ID は `[A-Za-z0-9_]{1,64}` の形で、候補の中で一意である。例：`cherry.fsa.app.FsaRunner#run(...)` → `FSA_RUNNER_RUN`。

## 14.6 説明

| 種類 | 説明 |
|---|---|
| `REQUEST_MAPPING` | `<HTTP のメソッド> <パス>`（例：`GET /orders/{id}`） |
| `EVENT_LISTENER`・`SCHEDULED` | `@<triggerAnnotation の単純名>`（例：`@EventListener`） |
| `RUNNER` | インターフェースの単純名（`CommandLineRunner`・`ApplicationRunner`） |

`REQUEST_MAPPING` の説明は、構文木から次のように作る。構文木を読む処理は、構文解析の専用スレッド（[構造とシグネチャ](08-signatures.md)）の上で、再帰を使わずに走査して行う。

- **マッピングのアノテーション**：メソッドに書かれた `triggerAnnotation` を使う。合成アノテーションなら、その `@interface` の宣言に付いた標準のマッピングのアノテーション（たどった先で最初に見つかったもの）を使う。型の分は、型に付いたマッピングのアノテーション（合成を含む）の最初のものを使う。
- **パス**：型の分とメソッドの分のそれぞれで、`value` か `path` 属性（1 つだけの値の書き方を含む）の文字列のリテラルか、文字列のリテラルの並びの最初の値を読む。空の並びと属性がないものは空とする。型の分 + メソッドの分を、`/` が重ならず欠けないようにつなぎ、`/` で始める。両方とも空なら `/` とする。
- **HTTP のメソッド**：`GetMapping`・`PostMapping`・`PutMapping`・`DeleteMapping`・`PatchMapping` はその名前（`GET` など）。`RequestMapping` は `method` 属性の `RequestMethod` の名前（並びなら最初）で、`GET`・`HEAD`・`POST`・`PUT`・`PATCH`・`DELETE`・`OPTIONS`・`TRACE` のどれかのときだけ使う。決まらなければ `@RequestMapping` と書く（例：`@RequestMapping /orders`）。
- **読めないとき**：型の分かメソッドの分のパスが定数や式で、文字列のリテラルとして読めなければ、パスを書かず `@<triggerAnnotation の単純名>` だけにする。メソッドの宣言が構文木の中で見つからないときも同じとする。

説明の値は `DisplayText`（[診断](15-diagnostics.md) 15.7）で加工してから入れる。

## 14.7 ひな形の形

ひな形は[エントリポイント定義](06-inputs.md)の形の YAML とする。

```yaml
# fsa <ツールの版> が出力したエントリポイント定義のひな形です。
# 機能 ID と説明は仮の値です。直してから使ってください。
schemaVersion: "1.0"
features:
- featureId: "ORDER_CONTROLLER_PLACE"
  description: "POST /orders"
  entrypoints:
  - method: "cherry.app.order.OrderController#place(cherry.app.order.OrderForm)"
```

- **先頭のコメント**：1 行目はツールの版つきの `# fsa <ツールの版> が出力したエントリポイント定義のひな形です。`。版の文字列が `[A-Za-z0-9.-]{1,64}` に当てはまらなければ版を書かず `# fsa が出力したエントリポイント定義のひな形です。` とする。2 行目は `# 機能 ID と説明は仮の値です。直してから使ってください。`。コメントは `--lang` によらず日本語とする。日時は書かない。
- **本体**：`schemaVersion` は `"1.0"`。`features` は候補のシグネチャの辞書順。各機能は `featureId`（14.5）・`description`（14.6）・`entrypoints` を持ち、`entrypoints` は 1 件だけで、その `method` に引数の並びつきの正規形のシグネチャ（[構造とシグネチャ](08-signatures.md)）を書く。1 つの候補のメソッドを 1 つの機能にする。
- **候補がないとき**：3 行目に `# 候補がありませんでした。機能を手で書いてください。` を足し、`features: []`（空の並び）とする。空のひな形は、そのままでは `analyze` が「`features` が空」の入力の誤りにする。利用者が機能を書いてから使う前提とする。
- **YAML の書き方**：文字列をつないで YAML を作らず、Jackson の YAML の木（`ObjectNode`）を組み立てて書く。`MINIMIZE_QUOTES` を無効と明示して文字列を必ず二重引用符で囲み、`WRITE_DOC_START_MARKER` を無効にして `---` を書かず、`SPLIT_LINES` を無効にして長い値を折り返さない。木には型の情報がないので、タグ・アンカー・別名は出ない。改行・制御文字・YAML の記号を含む値も、1 つの文字列として読み戻せる。並びの字下げは Jackson の YAML の既定の書き方に従う（上の例は形を示すもの）。
- **バイト列**：Jackson の出力の `\r\n` と `\r` を `\n` に置き換えて改行を LF にそろえ、末尾を改行で終え、UTF-8 のバイト列にする。どの OS でも同じバイト列になる。
- **決定性**：同じ入力・同じ設定なら、ひな形は 1 バイトも違わない（日時を書かない、候補はシグネチャの辞書順、ID の番号の振り方も決まった順）。

## 14.8 書き出し

ひな形の出力先に既にあるファイルは、どの経路でも決して上書きしない（`TemplateFileWriter`）。

1. **解析の前の確かめ**：出力先が既にある名前（ファイル・ディレクトリ・記号リンク。宛先のない記号リンクを含む。`LinkOption.NOFOLLOW_LINKS` で存在を見る）なら、入力の誤り（終了コード 1）とする。記号リンクの先も記号リンクも置き換えない。出力先の親のディレクトリがない、またはディレクトリでないときも入力の誤りとする（`--output` には既にあるディレクトリの中のファイルのパスを指定する）。
2. **書くときの確かめ**：書き出しの直前に、1 と同じ確かめをもう一度行う。
3. **一時ファイル**：出力先と同じディレクトリに一時ファイル `.fsa-suggest-<16 桁の 16 進の乱数>.tmp` を `Files.createFile` で作る。乱数は `SecureRandom` から取る。名前が既にあれば別の乱数で作り直し、16 回まで試す。権限は、ふつうにファイルを作ったときと同じ（umask に従う既定）とし、`Files.createTempFile` の 0600 にはしない。内容を書き、ディスクへ書き出す（`force`）。
4. **名前付け**：`Files.createLink(出力先, 一時ファイル)`（ハードリンク）で出力先の名前を付ける。ハードリンクは名前が既にあれば（宛先のない記号リンクを含む）必ず失敗するので、確かめと名前付けの間に別のファイルができても上書きしない。`FileAlreadyExistsException` なら入力の誤りとする。
5. **ハードリンクを作れないとき**：それ以外の例外（`UnsupportedOperationException` か任意の `IOException`。理由は OS とロケールで違うので見分けない）なら、`Files.newOutputStream(出力先, CREATE_NEW, WRITE, NOFOLLOW_LINKS)` で出力先に直接書く。開くときに名前が既にあれば入力の誤りとする。書き込みに失敗したら、作った出力先を消して壊れたファイルを残さない。
6. **後片づけ**：どの経路でも、最後（`finally`）に一時ファイルを消す。消せなければ、標準エラーに `警告：一時ファイルを消せませんでした：<パス>` と書く（パスは `DisplayText` で加工する）。
7. **書けないとき**：書き出しの途中の `IOException`（ディスクがいっぱい・権限がないなど）は、ファイル・理由（`出力先に書き込めませんでした（<例外のクラスの単純名>）。`）・直し方（出力先のディレクトリの権限と空き容量を確かめるか、別の `--output` を指定する）つきの入力の誤り（終了コード 1）とする。

| 場面 | 理由の文 | 直し方の文 |
|---|---|---|
| 出力先が既にある | `出力先にファイルが既にあります（上書きしません）。` | `別の --output を指定するか、既存のファイルを消してください。` |
| 親のディレクトリがない | `出力先のディレクトリがありません。` | `既にあるディレクトリの中のパスを --output に指定してください。` |
| `--output` が空かパスとして正しくない | `--output のパス「<値>」が正しくありません。` | `正しいパスを指定してください。` |

どれも項目は `--output` とし、表示の形は[コマンドライン](05-cli.md)の入力の誤りの形に従う。

採らなかった案：`Files.move` の `ATOMIC_MOVE` で一時ファイルを出力先へ移す案は、既にあるファイルを置き換えうるため採らない。

限界：ハードリンクを作れないファイルシステムで直接書いている途中にプロセスが強制終了されたときだけ、途中までのファイルが残ることがある。

## 14.9 ターミナル表示

標準出力には `--lang` の言語で次の行を順に書く。数値は桁区切りなしで書く。

| 時点 | 文言（ja） | 文言（en） |
|---|---|---|
| 構造の解析の後 | `構造の解析が終わりました（ファイル {件数} 件、メソッド {件数} 件）` | `Structure analysis finished ({0} files, {1} methods)` |
| ひな形を書いた後、候補があるとき | `候補：リクエストマッピング {件数} 件、イベントリスナー {件数} 件、定期実行 {件数} 件、CommandLineRunner・ApplicationRunner {件数} 件（合計 {件数} 件）` | `Candidates: {0} request mappings, {1} event listeners, {2} scheduled methods, {3} CommandLineRunner/ApplicationRunner ({4} in total)` |
| ひな形を書いた後、候補がないとき | `候補なし：エントリポイントの候補が見つかりませんでした。空のひな形を出力します。` | `No candidates: no entry point candidates were found. An empty template is written.` |
| 解析できなかったファイルがあるとき | `解析できなかったファイルが {件数} 件あります（そのファイルの候補は拾えません）。` | `{0} files could not be parsed (their candidates are not picked up).` |
| 最後 | `ひな形を書きました：{出力先}（機能 ID と説明は仮の値です。直してから analyze に渡してください）` | `Template written: {0} (feature IDs and descriptions are placeholders; edit them before passing the file to analyze)` |

- 出力先は絶対パスで、区切りを `/` にそろえ、`DisplayText` で加工して表示する。
- 入力の誤り・引数の誤り・内部エラーの表示は[コマンドライン](05-cli.md)の決まりに従う。`suggest-entrypoints` に `--verbose` はない。
- 一時ファイルを消せなかったときの警告（14.8 の 6）だけは、`--lang` によらず日本語で標準エラーに書く。
