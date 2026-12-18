# 4. 用語

[目次](00-README.md)

本文の用語は、この章の意味で使う。項目名・列挙の値は、出力に現れる英語の綴りのまま書く。

## 4.1 入力と対象

| 用語 | 意味 | 詳しい規則 |
|---|---|---|
| 対象ルート（project root） | 解析するプロジェクトのディレクトリ。`--project-root` で指定する。ファイルのパスはすべてここからの相対パス（`/` 区切り）で表す | [走査と行の計測](07-scan-and-measure.md) |
| モジュール（module） | ビルド定義（`pom.xml` の `<modules>`、`settings.gradle(.kts)` の `include`）から見つけたディレクトリ。名前（`modulePath`）は対象ルートからの相対パス（`/` 区切り、末尾の `/` なし）とし、ルートは `.` とする。大文字と小文字は書かれたとおりに区別する | [走査と行の計測](07-scan-and-measure.md) |
| テストコード | モジュールのディレクトリからの相対パスが `src/<名前>/` で始まり、`<名前>` が `test` で始まるか `Test` で終わるもの（例：`src/test`・`src/testFixtures`・`src/integrationTest`）。既定では数えない | [走査と行の計測](07-scan-and-measure.md) |
| 依存 JAR（classpath） | 型の解決に使うために利用者が指定した JAR。指定したときだけ読み、バイト列として読むだけで、クラスを読み込まない | [入力の形式](06-inputs.md) |
| 機能（feature） | エントリポイント定義に書いた 1 つの単位。`featureId` で識別する | [入力の形式](06-inputs.md) |
| 機能エントリポイント（entry point） | ある機能の処理が始まる場所（画面や API の入口、バッチ、イベントの受信など）。エントリポイント定義では、起点にするメソッドをセレクタで指定する。1 つの機能に 1 つ以上 | [入力の形式](06-inputs.md) |
| セレクタ（selector） | `型の FQCN#メソッド名(引数の型,...)`、または引数を省いた `型の FQCN#メソッド名`（同じ名前のすべてのオーバーロード）。宣言した型は `.` を含む FQCN であること（無名のパッケージの型は指定できない） | [入力の形式](06-inputs.md) |
| 起点 | エントリポイント定義のセレクタに当てはまるソースのメソッド。その機能の到達の距離 0 とする | [到達](10-reach.md) |
| エントリポイント定義 | 機能と、その起点のセレクタを並べたファイル（YAML・JSON） | [入力の形式](06-inputs.md) |
| 基盤コード定義 | 機能へ按分せず基盤・共通枠に入れるコードを、ファイル・クラス・メソッドの単位の規則で並べたファイル（YAML・JSON・CSV） | [入力の形式](06-inputs.md) |
| 設定ファイル | オプションの値をまとめて書いたファイル（`fsa.yaml` など。YAML・JSON） | [入力の形式](06-inputs.md) |
| 値の出どころ（`sourceOfEachValue`） | 各設定の値がどこから来たか。`argument`（引数）・`config`（設定ファイル）・`default`（既定値）・`sourceRun`（`report` での元の実行の値）の 4 つ | [コマンドライン](05-cli.md) |
| ルールのバージョン（ruleset version） | 利用者が付ける規則の版の名前（`--ruleset-version`）。計算には影響せず、出力に記録する | [コマンドライン](05-cli.md) |
| フィクスチャ | テスト用に用意する小さなサンプルのプロジェクト | [開発の約束とテスト](19-development.md) |
| cloc | ファイル単位でコード行・コメント行・空行を数える既存のツール。fsa の行の分類の比較の相手とする | [走査と行の計測](07-scan-and-measure.md) |

## 4.2 行の計測

| 用語 | 意味 | 詳しい規則 |
|---|---|---|
| 行の種類（line class） | `CODE`・`COMMENT`・`BLANK` の 3 つ | [走査と行の計測](07-scan-and-measure.md) |
| メソッドの範囲 | メソッドに属す行の範囲。付いたアノテーションの行を含む | [走査と行の計測](07-scan-and-measure.md) |
| 持ち主 | ある行を範囲に含むメソッドのうち、開始行（同じなら開始の列）が最も前のメソッド | [走査と行の計測](07-scan-and-measure.md) |
| 行の帰属 | 各行が属す先。メソッドの中（inMethod：持ち主のメソッド）・メソッド外（outsideMethod：メソッドの範囲の外でコードに属す行）・未帰属（unattributed）の 3 つ | [走査と行の計測](07-scan-and-measure.md) |
| 未帰属（unattributed） | 後ろにコードの行がないコメント行・空行（ファイル末尾の、最後のコードの行より後ろのもの）。按分では `UNATTRIBUTED` の枠に入る | [走査と行の計測](07-scan-and-measure.md) |
| 6 区分 | メソッドの中（inMethod）とメソッド外（outsideMethod）のそれぞれの code・comment・blank の行数の組 | [走査と行の計測](07-scan-and-measure.md) |
| 解析不可（unparsed） | 構文解析できなかったファイル。すべての行をメソッド外とし、按分では `UNPARSED` の枠に入れる。理由は `parseFailureReason` に書く | [走査と行の計測](07-scan-and-measure.md) |

## 4.3 構造とシグネチャ

| 用語 | 意味 | 詳しい規則 |
|---|---|---|
| シグネチャ（signature） | メソッドの正規形 `declaringType#name(type1,type2)` | [構造とシグネチャ](08-signatures.md) |
| ローカルの型 | 構造の解析が記録する型に含まれない、自分か囲む節がメソッドの中のクラス・record・enum の宣言（`LocalClassDeclarationStmt`・`LocalRecordDeclarationStmt`・`LocalEnumDeclarationStmt`）である型。中の呼び出しは囲むメソッドの呼び出しとして扱う | [構造とシグネチャ](08-signatures.md)、[コールグラフ](09-call-graph.md) |
| 子の型 | ソースの中で、直接・間接にその型を継承・実装する名前のある型（無名クラス・ローカルクラスを除く） | [コールグラフ](09-call-graph.md) |
| compact constructor | record の `R(...) { ... }` の形のコンストラクタ（`CompactConstructorDeclaration`）。シグネチャは `R#<init>(成分の型,...)` | [構造とシグネチャ](08-signatures.md) |
| 暗黙の正準コンストラクタ | JavaParser が compact constructor の代わりに record に足す、ソースの位置を持たない（`toAst()` が空の）正準コンストラクタ（`CanonicalRecordConstructor`）。呼び出しの解決でこれに決まったときは、書かれた compact constructor に結び付ける | [コールグラフ](09-call-graph.md) |
| 合成のメソッド（synthetic method） | ソースに書かれていないが、グラフに置くメソッド。既定のコンストラクタ `X#<init>()`、record の正準コンストラクタ `X#<init>(成分の型,...)`、static の初期化 `X#<clinit>()` の 3 種類。行を持たない | [構造とシグネチャ](08-signatures.md) |
| 抽象メソッド（本体のないソースのメソッド） | 本体がなく、static でも native でもない通常のメソッド。インターフェースの抽象メソッド、抽象クラスの抽象メソッド、抽象メソッドを持つ enum の抽象メソッドを含み、アノテーション型の要素は含まない | [コールグラフ](09-call-graph.md) |
| Spring の印 | 型を Spring のコンポーネントとみなすためのアノテーション。標準の 9 つと、それが（推移的に）付いたソースの中のアノテーション型 | [構造とシグネチャ](08-signatures.md) |
| 暗黙の役割（`implicitRole`） | メソッドの役割。`ENTRY_POINT`・`INJECT_CONSTRUCTOR`・`GETTER_SETTER`・`NORMAL` の 4 つ。暗黙の紐づけで使う | [構造とシグネチャ](08-signatures.md) |

## 4.4 呼び出しと到達

| 用語 | 意味 | 詳しい規則 |
|---|---|---|
| 呼び出し箇所（call site） | ソースのメソッド（合成を含む）からソースのメソッド（合成を含む）への、ソース上の 1 つの呼び出しの式（または暗黙の呼び出し）。`<relativePath>:<line>:<column>` で識別する | [コールグラフ](09-call-graph.md) |
| 暗黙の `close()`（`IMPLICIT_CLOSE`） | try-with-resources の資源ごとに、ブロックの終わりで呼ばれる引数のない `close()`。呼び出しの式の種類の 1 つとして扱う | [コールグラフ](09-call-graph.md) |
| 静的な呼び出し回数 | ソース上の呼び出しの式（呼び出し箇所）の数。実行時に何回呼ばれるかではない | [到達](10-reach.md) |
| 外部の呼び出し（external call） | 呼び出し先が JDK・依存 JAR のメソッド、またはソースの型の暗黙のメンバー（record の成分の読み出し、enum の `values()` など）に決まったもの。件数だけを数え、到達に使わず、未解決にもしない | [コールグラフ](09-call-graph.md) |
| 未解決の呼び出し（unresolved call） | 呼び出し先を特定できなかった呼び出しの式。理由つきで記録し、到達には使わない | [コールグラフ](09-call-graph.md) |
| 差し込み口（`CallEdgeContributor`） | 呼び出しのグラフに辺を補う部品を差し込む口。本番の構成では 1 つも登録しない | [コールグラフ](09-call-graph.md) |
| 到達（reach） | 機能の起点から呼び出し箇所をたどって、あるメソッドにたどり着くこと。機能とメソッドの組ごとに記録する | [到達](10-reach.md) |
| 到達の種別（`ReachKind`） | `ENTRY_POINT`（起点）・`DIRECT`（呼び出しをたどって到達）・`IMPLICIT_CLASS_FALLBACK`（暗黙の紐づけ）の 3 つ | [到達](10-reach.md) |
| 暗黙の紐づけ | フレームワークから呼ばれるためソースに呼び出し元のない getter・setter・注入のコンストラクタを、同じクラスのほかのメソッドに到達した機能へ紐づけること | [到達](10-reach.md) |
| 未到達（unreached） | どの機能からも到達しないメソッドの行。按分では `UNREACHED` の枠に入る | [按分と総量の整合](11-allocation.md) |

## 4.5 按分と結果

| 用語 | 意味 | 詳しい規則 |
|---|---|---|
| 按分 | 複数の機能が共通で使うコードの行数を、決めた方式で各機能に分けること | [按分と総量の整合](11-allocation.md) |
| 按分の方式 | `EQUAL_REACH`（到達した機能の数で等しく分ける）と `CALL_COUNT`（その機能からの呼び出しの回数の比で分ける）の 2 つ | [按分と総量の整合](11-allocation.md) |
| 基盤・共通枠（`PLATFORM`） | 基盤コード定義の規則に当てはまった行。どの機能にも按分せず、基盤として別に数える | [按分と総量の整合](11-allocation.md) |
| 未到達・未帰属の枠 | どの機能からも使われていない、またはどこに属するか決められないコード。捨てずに別に数える。`UNREACHED`・`UNATTRIBUTED`・`UNPARSED` の 3 つの枠からなる | [按分と総量の整合](11-allocation.md) |
| 枠（bucket） | 機能以外の行き先。`PLATFORM`（基盤・共通）・`UNREACHED`（未到達）・`UNATTRIBUTED`（未帰属）・`UNPARSED`（解析不可）の 4 つ | [按分と総量の整合](11-allocation.md) |
| 行き先（allocation target） | 行が入る先。`FEATURE`（`featureId` つき）か `BUCKET`（枠つき）のどちらか 1 つ | [按分と総量の整合](11-allocation.md) |
| 明細（share） | 「どのファイル（とメソッド）の、どの範囲の行が、どの行き先へ、どれだけ入ったか」の 1 件 | [出力](12-outputs.md) |
| 内訳の種類（`shareKind`） | 機能への明細の種類。`DIRECT`（直接到達）・`ALLOCATED`（按分で受け取った分）・`IMPLICIT`（暗黙の紐づけ）の 3 つ。枠への明細では `null` | [按分と総量の整合](11-allocation.md) |
| 行の範囲（`lineScope`） | 明細の行の範囲。`IN_METHOD`（メソッドの中）・`OUTSIDE_METHOD`（メソッド外）・`UNATTRIBUTED`（未帰属）・`WHOLE_FILE`（ファイル全体：解析不可とファイル単位の基盤）の 4 つ | [出力](12-outputs.md) |
| 正確な値 | 按分の値を分数で持った値。合計と整合の判定はこの値で行う | [按分と総量の整合](11-allocation.md) |
| 総量の整合（reconciliation） | code・comment・blank のそれぞれで「各機能の合計 ＋ 4 つの枠 ＝ 全体総量」が正確な値で成り立つかの判定（OK／NG） | [按分と総量の整合](11-allocation.md) |
| 表示上の差 | 表示のために丸めた値の和と全体総量の差。整合の判定には使わない | [按分と総量の整合](11-allocation.md) |

## 4.6 実行と出力

| 用語 | 意味 | 詳しい規則 |
|---|---|---|
| 実行（run） | `analyze` か `report` の 1 回の実行。実行 ID と実行のディレクトリを持つ | [出力](12-outputs.md) |
| 実行のディレクトリ | 実行ごとに出力先の下に作るディレクトリ `<出力先>/<実行ID>/`。既にあるものは上書きしない | [出力](12-outputs.md) |
| 中間データ（intermediate data） | 計測と到達解析の結果（`intermediate/*.jsonl` と `run.json`）。`report` が読み直す | [出力](12-outputs.md) |
| 形式の版（`schemaVersion`） | 定義ファイル・設定ファイル・中間データの形の版 | [出力](12-outputs.md) |
| 診断（diagnostic） | 続けられる問題の記録。例外にせず、`intermediate/diagnostics.jsonl` に書く。重さは `WARNING`・`INFO` | [診断](15-diagnostics.md) |
| 入力の誤り | 利用者の入力（オプション・定義ファイル・設定ファイル・中間データ・出力先）の誤り。何が・どこで・なぜ・どう直すかを示して終了コード 1 で終わる | [コマンドライン](05-cli.md) |
| エントリポイントの候補 | `suggest-entrypoints` がアノテーションなどから拾ったメソッド。種類（`triggerKind`）は `REQUEST_MAPPING`・`EVENT_LISTENER`・`SCHEDULED`・`RUNNER` の 4 つ | [suggest-entrypoints](14-suggest-entrypoints.md) |
| ひな形 | `suggest-entrypoints` が出力する、候補を並べたエントリポイント定義（YAML）。仮の機能 ID と説明を人が直してから使う | [suggest-entrypoints](14-suggest-entrypoints.md) |
