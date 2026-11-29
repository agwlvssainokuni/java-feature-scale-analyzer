# 15. 診断

[目次](00-README.md)

解析の途中で見つかる問題のうち、処理を続けられるものを「診断」（`Diagnostic`）として記録する。この章で、続けられない誤りとの分け方、診断の項目、重さ（`Severity`）と種類（`DiagnosticKind`）のすべて、それぞれが出る条件と、出力のどこに出るかを定める。

## 15.1 続けられない誤りと続けられる問題

部品の境界での問題は 2 種類に分ける。

| 分類 | 例 | 伝え方 | 実行への影響 |
|---|---|---|---|
| 続けられない誤り | 引数・設定・定義ファイル・ビルド定義・中間データの誤り、出力先の誤り、予期しない内部エラー | 種類を持つ例外として `Cli` まで伝える。`Cli` が表示と終了コードを決める | 実行を止める |
| 続けられる問題 | 1 つのファイルが解析できない、文字コードが不正、呼び出しが解決できない、起点に当てはまるメソッドがない | 例外にせず、各部品が結果の中に理由つきの診断として入れて返す。`Cli` が集める | 処理を続ける。終了コードを変えない |

続けられない誤りの例外は次のとおりとする。終了コードと表示の形は[コマンドライン](05-cli.md)で定める。

| 例外 | 持つもの | 終了コード |
|---|---|---|
| `FsaInputException` | 誤りの並び（1 件ごとに `file`・`line`・`item`・`reason`・`fix`。`file`・`line`・`item` は分かるときだけ）。表示は最大 20 件で、超えた分は件数だけを示す | 1 |
| `FsaSchemaMismatchException`（`FsaInputException` の子） | 中間データの形式の版の違い（[report](13-report-command.md)） | 1 |
| `FsaInternalException` | 予期しない内部エラー（`cause`）。ツールの不具合（不変条件の破れ）を含む | 3 |

- 定義ファイルや設定ファイルに複数の誤りがあれば、止まらずに集め、最大 20 件をまとめて報告する。
- 入力の誤りの表示は「何が（理由）・どこで（ファイル・行・項目）・どう直すか（直し方）」を示す。表示に入る値は 15.7 の加工を通す。
- 総量の整合が NG のときは例外にしない。出力をすべて書いた後で `Cli` が終了コード 2 を決める（[按分](11-allocation.md)）。
- 誤りのときに終了コード 0 で終わらせない。

## 15.2 診断の項目

| 項目 | 型 | 内容 |
|---|---|---|
| `severity` | `Severity` | 15.3 |
| `kind` | `DiagnosticKind` | 15.4 |
| `relativePath` | 文字列か null | 対象ルートからの相対パス（`/` 区切り）。分かるときだけ |
| `line` | 整数か null | 1 以上。分かるときだけ |
| `message` | 文字列 | 英語の内部の説明。入力から来た値は 15.7 で加工済み |

`message` は言語によらず英語とする。利用者向けの表示の文が要るときは、`Messages` が `kind` から作る。

## 15.3 重さ（Severity）

| 重さ | 意味 |
|---|---|
| `WARNING` | 結果に影響しうる問題 |
| `INFO` | 知らせるだけの情報 |

どちらの重さでも解析は止めず、終了コードも変えない。

## 15.4 種類（DiagnosticKind）

種類はこの表の 15 個とし、宣言の順もこの表の順とする。「段階」は診断を作る段階で、①は走査・計測・構造の解析（設定の確かめを含む）、②はコールグラフと到達解析、③は按分と出力である。

| 種類 | 重さ | 段階 | 出るとき | `relativePath`・`line` | `message` の形 |
|---|---|---|---|---|---|
| `PARSE_FAILED` | WARNING | ① | ファイルを構文解析できなかった（[走査と計測](07-scan-and-measure.md)）。ファイルにつき 1 件 | そのファイル・null | 理由の文 |
| `ENCODING_INVALID` | WARNING | ① | ソースに UTF-8 として読めないバイトがあり、U+FFFD に置き換えて続けた。ファイルにつき 1 件 | そのファイル・最初に読めなかった位置の行 | `invalid UTF-8 byte sequence replaced with U+FFFD` |
| `CALL_UNRESOLVED` | 理由が `NOT_IN_SOURCE` なら INFO、ほかは WARNING | ② | 呼び出しが解決できなかった（[コールグラフ](09-call-graph.md)）。未解決の呼び出し 1 件（呼び出し箇所と呼び出し元の組）ごとに 1 件 | 呼び出しのファイル・行 | 15.5 |
| `ENTRYPOINT_NOT_FOUND` | WARNING | ② | エントリポイント定義のセレクタに当てはまるメソッドがない（`analyze` だけ）。セレクタごとに 1 件 | null・null | `no method matches entrypoint <セレクタ> of <featureId>` |
| `MESSAGE_FALLBACK` | INFO | ③ | 英語の文言が欠けていて日本語の文言を使った（[出力](12-outputs.md)）。鍵ごとに 1 件。実行の最後に足す | null・null | `no English text for <鍵>; Japanese was used` |
| `EQUAL_SPLIT_FALLBACK` | INFO | ③ | `CALL_COUNT` で重みの合計が 0 のメソッドを、到達した機能に均等に分けた（[按分](11-allocation.md)）。メソッドごとに 1 件 | メソッドのファイル・null | `call-count weights of <シグネチャ> sum to zero; split equally among <機能の数> features` |
| `SYMLINK_SKIPPED` | INFO | ① | 走査で、壊れた記号リンク、対象ルートの外を指す記号リンク、循環する記号リンクを辿らなかった | 記号リンクの相対パス・null | `broken symbolic link: <例外のクラスの単純名>`・`symbolic link points outside the project root`・`symbolic link cycle` |
| `DUPLICATE_SIGNATURE` | WARNING | ① | 型の FQCN かメソッドのシグネチャが重なり、後のものを区別した（[構造とシグネチャ](08-signatures.md)） | 後のものの宣言のファイル・行 | `duplicate type <FQCN>; distinguished as <区別した名前>`・`duplicate method signature <シグネチャ>; distinguished with <区別した型の名前>` |
| `MODULE_NOT_FOUND` | WARNING | ① | ビルド定義に書かれたモジュールが、パスとして正しくない・対象ルートの外を指す・ディレクトリがない・`pom.xml` がない（Maven）ため、そのモジュールを飛ばした | ビルド定義のファイル・`pom.xml` なら `<module>` の行（Gradle は null） | `module '<値>' was skipped: <理由>`（理由は `not a valid path`・`outside the project root or missing`・`no pom.xml in the module directory`） |
| `MODULE_DETECTION_INCOMPLETE` | WARNING | ① | Gradle の settings に拾えない書き方（文字列でない引数、`includeBuild`、`projectDir` の付け替え、読めないバイトなど）があり、見つかったモジュールだけで続けた | settings のファイル・拾えなかった最初の行 | `some includes could not be read (...); continued with the literal includes only` |
| `SINGLE_MODULE` | INFO | ① | 対象ルート直下を 1 つのモジュールとして扱った（ビルド定義がない、またはサブモジュールがない） | null・null | `no build definition (pom.xml, settings.gradle(.kts)) was found; ...`・`the build definition declares no submodules; ...` |
| `EXCLUDED_BY_DEFAULT` | INFO | ① | `.java` を含むディレクトリを既定の除外（`**/build/**`・`**/target/**`）で外した。モジュールの直下の `build`・`target`（ビルドの出力）は除く | そのディレクトリ・null | `a directory with .java files was excluded by the default patterns <既定の除外>` |
| `CLASSPATH_EMPTY_DIRECTORY` | WARNING | ① | 依存 JAR の場所に指定したディレクトリの直下に JAR が 1 つもない、または一覧を読めない（[入力](06-inputs.md)） | null・null | `no .jar file directly under the classpath directory <パス>`・`cannot list the classpath directory <パス>: <例外のクラスの単純名>` |
| `CLASSPATH_ENTRY_SKIPPED` | WARNING | ①② | 依存 JAR のディレクトリの直下の記号リンクが外を指すため読まなかった（①）。上限を超える・読めない JAR を使わなかった（②）。JAR の中の読めないクラスファイルを「見つからない」として扱った（②。JAR とクラスの組ごとに 1 回） | null・null | `symbolic link <パス> points outside the classpath directory and was not read`・`classpath entry <JAR> was not used: <理由>`・`classpath entry <JAR> cannot be read and was not used: <例外のクラスの名前>`・`class <名前> in <JAR> cannot be read and was treated as not found: <例外のクラスの名前>` |
| `CONTRIBUTION_IGNORED` | INFO | ② | 呼び出しを補う差し込み口（`CallEdgeContributor`）が返した呼び出し箇所を、呼び出し先がソースのメソッドでない・既にある呼び出し箇所と重なるなどの理由で捨てた（[コールグラフ](09-call-graph.md)） | 呼び出しのファイル・行 | `contributed call <呼び出し箇所の ID> <呼び出し元> -> <呼び出し先> was ignored: <理由>` |

- `CONTRIBUTION_IGNORED` は、差し込み口に何も登録しない本番の構成では出ない（差し込み口はテストと将来の拡張のための口とする）。
- 種類を足すときは、既にある種類の意味と重さを変えずに、表の最後に足す（互換のある追加）。

## 15.5 CALL_UNRESOLVED の文

`CALL_UNRESOLVED` の `message` は `<理由>[(<詳細>)]: <式>` の形とする。理由と、理由ごとの重さは[コールグラフ](09-call-graph.md)の未解決の理由で定める。

| 場合 | 形 | 例 |
|---|---|---|
| ふつう | `<理由>: <式>` | `RECEIVER_UNKNOWN: repo.find(id)` |
| `RESOLVER_ERROR` で原因の例外が分かる | `RESOLVER_ERROR(<例外のクラスの単純名>): <式>`（単純名が空の無名のクラスなどは完全な名前） | `RESOLVER_ERROR(IllegalStateException): broken.call()` |
| ソースの型のコンストラクタに解決されたが、ソースのシグネチャに結び付けられない | `NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): <式>` | `NOT_IN_SOURCE(unmapped source constructor cherry.app.Point): new Point(1, 2)` |

- 詳細は `message` の文の中だけに入れ、診断の項目も、未解決の呼び出しの記録（`unresolved.jsonl`）の項目も増やさない。終了コードも変えない。
- `<式>` は構文木の字句から作った式の文で、空白とコメントを 1 つの空白にまとめ、15.7 の加工を通したもの（[コールグラフ](09-call-graph.md)）。
- 理由 `NOT_SUPPORTED_YET` は自前の解決の途中の値とし、最終の理由としては出さない（受け手が分かれば `NOT_IN_SOURCE`、分からなければ `RECEIVER_UNKNOWN` に読み替える）。
- 受け入れの基準：fsa 自身のソースを解析したとき（自己計測）、構文木に型の解決の部品が付いていないこと（`Symbol resolution not configured`）による `RESOLVER_ERROR` を 0 件とし、`--verbose` のログにこの文字列が出ないこととする（[開発の約束とテスト](19-development.md)）。

## 15.6 出力のどこに出るか

| 出る場所 | 中身 |
|---|---|
| `intermediate/diagnostics.jsonl`（[出力](12-outputs.md)） | すべての診断を 1 件 1 行で書く。項目は 15.2 に、すべてのレコードに共通の `runId`・`rulesetVersion` を足したもの。記録の順は、設定 → 走査 → 行の分類（ファイルの順）→ 構造 → コールグラフ → 見つからない起点 → 按分 → 文言の切り替え。①②の診断は中間データと一緒に書き、③の診断（`EQUAL_SPLIT_FALLBACK`）は按分の後で、`MESSAGE_FALLBACK` は実行の最後に追記する |
| `report` の実行の `diagnostics.jsonl`（[report](13-report-command.md)） | 元の実行の①②の診断（`EQUAL_SPLIT_FALLBACK`・`MESSAGE_FALLBACK` を除くすべて）を写し、この実行の按分の段階の診断と `MESSAGE_FALLBACK` を足す |
| 標準出力の要約の行（[コマンドライン](05-cli.md)） | 未解決の呼び出しの件数（`unresolved.jsonl` のレコードの数）と、解析できなかったファイルの件数。`SINGLE_MODULE` があれば、ルート直下を 1 つのモジュールとして扱った旨の行 |
| 標準エラー（`analyze`） | `ENTRYPOINT_NOT_FOUND` は診断に加えて、`--lang` の言語の警告の行を書く（`警告：機能 {featureId} の起点 {セレクタ} に当てはまるメソッドがありません（…）。`）。解析は続ける |
| `report.md`（[出力](12-outputs.md)） | 先頭の行に `CALL_UNRESOLVED` の診断の数と `PARSE_FAILED` の診断の数。「要確認」の節に、未解決の呼び出しの理由ごとの件数と一覧（理由ごとに最初の 50 件）、解析できなかったファイルの一覧 |
| 詳しいログ（`analyze` の `--verbose`） | 診断を 1 件ずつ DEBUG の水準で標準エラーに出す |

`suggest-entrypoints` は診断を記録しない（中間データを作らないため）。解析できなかったファイルの件数だけを標準出力に出す（[suggest-entrypoints](14-suggest-entrypoints.md) 14.9）。

## 15.7 値の加工（DisplayText）

信頼できない入力（定義ファイル・設定ファイル・ビルド定義・ソース・依存 JAR）から来た値を、診断の `message`、入力の誤りの表示（理由・直し方・項目）、ひな形の説明、未解決の呼び出しの式の文に入れるときは、値を入れるところで必ず `DisplayText.quote` を通す。

1. コードポイントで数えて 200 文字を超えれば、200 文字で切って `…` を付ける。
2. 次の文字を `\uXXXX`（16 進の大文字 4 桁）の形にする：制御文字（U+0000〜U+001F・U+007F〜U+009F。改行とタブを含む）、行と段落の区切り（U+2028・U+2029）、双方向の文字の制御（U+061C・U+200E・U+200F・U+202A〜U+202E・U+2066〜U+2069）。
3. null は空の文字列にする。

ターミナルの表示を壊す値や、表示の向きを入れ替えて読み違えさせる値を、見える形にするためである。200 文字を超える値（長いパスなど）は末尾が欠けることを限界として受け入れる。
