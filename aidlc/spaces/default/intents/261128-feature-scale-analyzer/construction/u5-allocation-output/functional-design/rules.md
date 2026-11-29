# Business Rules — u5-allocation-output（按分と出力③の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U5 の範囲：FR4.1〜FR4.9・FR5.1〜FR5.6・FR7.1・FR7.2）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR4・FR5・FR7、NFR3）、`inception/domain-design/components.md`（AllocationEngine・RunStore・ReportWriter・Messages・Cli、ADR-003・ADR-005）、`inception/contract-design/contract-summary.md`（C1・C5・C7・E1・E5・E6）。回答は `functional-design-questions.md`（Q1〜Q4、すべて A）。エンティティは `entities.md`。

u1 の最小版（EQUAL_REACH、md の2節、日本語だけ、analyze だけ。u1 の rules.md の BR8〜BR10）を要件どおりに仕上げます。契約 C5 のインターフェース（`AllocationEngine.allocate`、`RunStore.createRun`・`writeIntermediate`・`writeDiagnostics`・`readIntermediate`、`ReportWriter.write`、`Messages.text`）と、E5・E6 のファイルの形は変えません（足すのは互換のある項目だけ）。按分の規則と総量の整合のテストは、先に書いて失敗を確かめてから実装します（team.md の Testing Posture）。

## Rules

```yaml
# source-of-truth: u5-allocation-output の業務規則
rules:
  # BR1 基盤・共通枠（AllocationEngine。FR4.1、Q1）
  - id: BR1.1
    statement: 基盤コード定義に当てはまったメソッドの行は、到達した機能があっても、機能に按分せず PLATFORM 枠に入れる
    category: calculation
    applies_to: AllocationShare
    trigger: メソッドごと
    logic: >
      当てはめの意味は u4 の基盤コード定義の規則（FILE / GLOB・CLASS の4種・METHOD / SIGNATURE、定義に書いた順で最初の規則だけ）。
      当てはまったメソッドの inMethod の行は PLATFORM（matchedRuleId に規則の id を記録）。到達（u3 の結果）は変えない。
      基盤のメソッドから先の呼び出し先は、そのメソッド自身が当てはまらなければ、到達した機能へふつうに按分する（Q1）。
    violation: なし
    source: FR4.1、Q1
  - id: BR1.2
    statement: ファイル単位（FILE / GLOB）で当てはまったファイルは、メソッド内・メソッド外・未帰属のすべての行を PLATFORM 枠に入れる
    category: calculation
    applies_to: AllocationShare
    trigger: ファイルごと
    logic: >
      解析できなかったファイル（UNPARSED）でも、ファイル単位で当てはまれば PLATFORM にする（基盤の指定を優先し、解析不可のファイルの一覧には残す）。
      FILE の規則がメソッドの規則より後に書かれていても、ファイル単位の当てはまりを先に見る（ファイルのすべての行が1つの規則に結びつく）。
      matchedRuleId の決め方：まず FILE / GLOB の規則だけを定義に書いた順に見て、最初に当てはまった規則をファイル全体の matchedRuleId にする。どれも当てはまらなければ、メソッドごとに CLASS・METHOD の規則を定義に書いた順に見て、最初に当てはまった規則にする（BR1.1）。u4 の「書いた順で最初の1つ」を、粒度の大きい FILE を先にする形で細かくしたもの。
    violation: なし
    source: FR4.1、FR4.4

  # BR2 按分の方式（FR4.2・FR4.3）
  - id: BR2.1
    statement: EQUAL_REACH は、メソッドの行を到達した機能の数で均等に分ける（IMPLICIT_CLASS_FALLBACK の機能も数える）
    category: calculation
    applies_to: AllocationShare
    trigger: 基盤に当てはまらず、1つ以上の機能が到達したメソッド
    logic: 各機能に inMethod × 1/n（分数）。u1 の BR8.1 のとおり
    violation: なし
    source: FR4.2
  - id: BR2.2
    statement: CALL_COUNT は、メソッドの行を機能ごとの重みの比で分ける
    category: calculation
    applies_to: AllocationShare
    trigger: 基盤に当てはまらず、1つ以上の機能が到達したメソッド
    logic: >
      重みは、その機能での呼び出し回数（u3 の FeatureReach.callCount）。到達の種別が ENTRY_POINT か IMPLICIT_CLASS_FALLBACK の機能は、呼び出し回数 + 1。
      各機能に inMethod × 重み / 重みの合計（分数）。重みの合計が 0 なら EQUAL_REACH と同じく均等に分け、EQUAL_SPLIT_FALLBACK の診断と equalSplitFallbacks にそのメソッドを記録する。
    violation: なし
    source: FR4.3
  - id: BR2.3
    statement: どの機能も到達しないメソッドの行は UNREACHED 枠に入れる
    category: calculation
    applies_to: AllocationShare
    trigger: 基盤に当てはまらないメソッド
    logic: u1 の BR8.2 のとおり
    violation: なし
    source: FR4.5

  # BR3 メソッド外・未帰属・解析不可（FR4.4・FR4.5）
  - id: BR3.1
    statement: ファイルのメソッド外の行は、そのファイルのメソッドの行がどの機能・枠にどれだけ入ったかの比率で按分する
    category: calculation
    applies_to: AllocationShare
    trigger: ファイルごと（BR1.2 のファイル単位の基盤を除く）
    logic: >
      比率の元は、そのファイルのすべてのメソッドの inMethod の行が入った先（機能・PLATFORM・UNREACHED）ごとの合計。code・comment・blank のそれぞれで、その行の種類の比率を使う。
      ある行の種類で、ファイルのメソッドの行の合計が 0 のときは、code の比率を使い、code も 0 なら UNREACHED にする。
      メソッドがない（フィールドだけの DTO など）・どのメソッドも到達しないときは UNREACHED（FR4.4）。shareKind は ALLOCATED。
    violation: なし
    source: FR4.4
  - id: BR3.2
    statement: 未帰属の行は UNATTRIBUTED 枠、解析できなかったファイルの行はすべて UNPARSED 枠に入れる
    category: calculation
    applies_to: AllocationShare
    trigger: ファイルごと
    logic: u1 の枠の規則のとおり。ただし BR1.2 のファイル単位の基盤に当てはまったファイルは PLATFORM
    violation: なし
    source: FR4.5

  # BR4 総量の整合と表示（FR4.6・FR4.8）
  - id: BR4.1
    statement: 按分の値は分数で正確に持ち、code・comment・blank のそれぞれで「各機能の合計 ＋ 4つの枠 ＝ 全体総量」なら OK
    category: calculation
    applies_to: Reconciliation
    trigger: 按分の後
    logic: u1 の整合の規則のとおり。差（diff）は全体総量 − 合計で、行の種類ごとに持つ。NG のときは、行き先ごとの合計（sumOfTargets）も記録する
    violation: NG（終了コード 2。BR4.3）
    source: FR4.6
  - id: BR4.2
    statement: 表示は小数第2位で四捨五入し、表示上の合計が全体総量と合わないときは、その旨と差を注記する
    category: calculation
    applies_to: 表示の値
    trigger: 出力するとき
    logic: >
      四捨五入は HALF_UP（0.005 は 0.01）。表示上の合計は、表示の値（丸めた値）を足したもの。全体総量は整数なのでそのまま。
      差がある行の種類ごとに displayRoundingNotes に値（行の種類・表示上の合計・全体総量・差）を記録する（言語によらない値。json・jsonl にはこの値を書く）。
      md には Messages の文（「表示上の合計 X、全体総量 Y、差 Z（丸めのため。正確な値では一致）」と英語の文）で、--lang の言語で書く。
    violation: なし
    source: FR4.6
  - id: BR4.3
    statement: 整合が NG のときは、すべての出力を書いたうえで終了コード 2 で終わり、要約とレポートに NG と差を示す
    category: constraint
    applies_to: Cli、ReportWriter
    trigger: NG のとき
    logic: 要約の行に「総量の整合：NG」と行の種類ごとの差、md の「総量の整合」の節に行き先ごとの合計と差の表を出す
    violation: なし
    source: FR4.8

  # BR5 機能ごとの内訳（FR4.7）
  - id: BR5.1
    statement: 機能ごとの規模を、直接到達・按分で受け取った分・暗黙の紐づけに分け、その和は機能の規模と等しい
    category: calculation
    applies_to: FeatureTotals
    trigger: 按分の後
    logic: >
      DIRECT：到達の種別が ENTRY_POINT か DIRECT で、その機能だけに入ったメソッドの行（1 機能に全行）。
      IMPLICIT：到達の種別が IMPLICIT_CLASS_FALLBACK のメソッドからその機能が受け取った行（複数の機能で分けていても IMPLICIT）。
      ALLOCATED：それ以外（ENTRY_POINT / DIRECT で複数の機能に分けた行と、BR3.1 のメソッド外の行）。
      内訳は code・comment・blank のそれぞれで持つ（E6 の features の列は code の3つ。comment・blank の内訳は json / jsonl に足す）。
    violation: なし
    source: FR4.7

  # BR6 再計算（report コマンド。FR4.9）
  - id: BR6.1
    statement: report は、元の実行の中間データだけから AllocationInput を作り、按分と出力だけをやり直す
    category: calculation
    applies_to: Cli（report）、RunStore
    trigger: report の実行
    logic: >
      --run-dir の intermediate/run.json の schemaVersion の大きい方の番号が違えば読まない（FsaSchemaMismatchException、終了コード 1）。
      AllocationInput の組み立ては E5 の reading のとおり（基盤コード定義は --platform があればそれ、なければ platform-rules.jsonl）。ソースは読まない。
      新しい実行 ID で、--output-dir（既定は元の実行と同じ出力先）の下に新しい実行のディレクトリを作る。sourceRunId に元の実行 ID を記録し、算出方法の節に書く。
      新しい実行のディレクトリには、その実行だけで読め、report を重ねられるように、中間データの一式を書く：
      files・types・methods・callsites・unresolved・reach・features の jsonl は元のレコードを写し、runId だけを新しい実行 ID に書き換える（rulesetVersion は、①②を計算したときの値なので元のまま）。
      platform-rules.jsonl は、この実行で使った基盤コード定義（--platform を渡せばそのファイルを読んだもの、渡さなければ元の platform-rules.jsonl）を新しい runId で書く。
      diagnostics.jsonl は、①②の段階の診断だけを写し（③の段階の種類 EQUAL_SPLIT_FALLBACK・MESSAGE_FALLBACK を除く）、runId を書き換え、この実行の③の段階の診断を足す。
      run.json は新しく書く（新しい runId・この実行の rulesetVersion と settings・sourceRunId・元の entrypointDefinitionDigest を引き継ぐ）。
    violation: 入力の誤り（schemaVersion・読めない中間データ）
    source: FR4.9、E5
  - id: BR6.2
    statement: report に渡したエントリポイント定義が中間データと違えば、analyze の再実行を求めて終了コード 1
    category: validation
    applies_to: Cli（report）
    trigger: --entrypoints を渡したとき
    logic: >
      渡した定義を u4 で読み、正規化した内容の SHA-256 を、run.json の entrypointDefinitionDigest と比べる。
      正規化：機能を featureId の辞書順に並べ、各機能を {"featureId", "description"（ないときは空の文字列）, "entrypoints"（各 method を正規形の文字列にし、辞書順に並べて重複を除いた並び）} にした JSON の配列を、キーを辞書順に・空白なしで書いた UTF-8 のバイト列（Jackson の ORDER_MAP_ENTRIES_BY_KEYS と SORT_PROPERTIES_ALPHABETICALLY）。analyze の BR7.2 も同じ作り方で digest を書く。
      定義の書き方（YAML か JSON か、字下げ、機能と起点の順、コメント）が違っても、中身が同じなら同じ digest になる。
      違えば「エントリポイント定義が解析したときと違います。analyze を実行し直してください」と示す（出力は作らない）。
    violation: 入力の誤り（終了コード 1）
    source: FR4.9
  - id: BR6.3
    statement: report で指定しなかった設定は、元の実行の値を使う
    category: calculation
    applies_to: EffectiveSettings
    trigger: report の設定を決めるとき
    logic: >
      allocation・rulesetVersion・lang・format・platform は、引数 > 設定ファイル > 元の実行の値（run.json の settings）の順で決め、出どころを argument・config・sourceRun で記録する（sourceRun を値の出どころに足す。互換のある追加）。
      解析の範囲に関わる設定（projectRoot・modules・exclude・includeTests・classpath）は元の実行の値をそのまま写す（report では変えられない）。
    violation: なし
    source: FR4.9、FR1.4

  # BR7 実行と中間データ（RunStore。FR5.1・FR5.3、E5）
  - id: BR7.1
    statement: 実行ごとに新しい実行のディレクトリを作り、既にあるディレクトリは上書きしない
    category: constraint
    applies_to: Run
    trigger: 実行の開始（入力の確かめが通った後。u4 の BR6.2）
    logic: >
      実行 ID は YYYYMMDDTHHMMSSZ-<8 桁の 16 進の乱数>（E5）。`Files.createDirectory` で作り、既にあれば別の乱数で作り直す（最大 16 回）。
      出力先のディレクトリがなければ作る（`createDirectories`）。
    violation: 内部の誤り（16 回とも重なったとき）
    source: FR5.1
  - id: BR7.2
    statement: 中間データは E5 の形の JSON Lines と JSON で書き、すべてのレコードに runId と rulesetVersion を入れる
    category: constraint
    applies_to: IntermediateData
    trigger: analyze の構造の解析・到達の後
    logic: >
      files・types・methods・callsites・unresolved・reach・features・platform-rules・diagnostics の jsonl と run.json。並びは NFR3 の決まった順（E5・E6 の order）。
      分数は「分子/分母」の文字列（C1 の Fraction）。文字コードは UTF-8、改行は LF。entrypointDefinitionDigest は BR6.2 の SHA-256。
    violation: なし
    source: FR5.3、E5

  # BR8 結果の出力（ReportWriter。FR5.2・FR5.4、E6、Q2・Q4）
  - id: BR8.1
    statement: 選んだ形式だけを、共通の内部データ（ReportModel）から書く
    category: calculation
    applies_to: ReportWriter
    trigger: 按分の後
    logic: >
      jsonl → result/features.jsonl・buckets.jsonl・shares.jsonl、csv → result/features.csv・buckets.csv・shares.csv、json → result/result.json、md → report.md。
      result/reconciliation.json は形式によらず必ず書く。shares は按分の明細（メソッドごと・ファイルのメソッド外と未帰属ごとに、どの機能・枠へ何行。Q2）。
      どの形式でも、機能ごと・枠ごとの値（正確な値と丸めた値）は同じ（FR5.2 の受け入れ基準）。
    violation: なし
    source: FR5.2、Q2、E6
  - id: BR8.2
    statement: csv は RFC 4180 の引用、UTF-8（BOM なし）、LF で書き、表計算ソフトで式として動く値の先頭に ' を付ける
    category: constraint
    applies_to: csv
    trigger: csv を書くとき
    logic: >
      カンマ・引用符・改行を含む値は二重引用符で囲む（FR5.4）。列名は英語の lowerCamelCase（E6）。
      文字列の列の値が =・+・-・@・タブ・CR で始まるときだけ、先頭に ' を付ける（数値・分数の列には付けない。Q4）。付けたことは md の算出方法の節に書く。
    violation: なし
    source: FR5.4、Q4
  - id: BR8.3
    statement: Markdown レポートは6節で、言語は --lang に従い、数値は言語によらず同じ
    category: calculation
    applies_to: report.md
    trigger: md を書くとき
    logic: >
      節：総量の整合、機能別の規模（内訳つき）、基盤・共通枠（規則ごとの行数）、未到達・未帰属・解析不可の枠、要確認、算出方法（計測の規則・按分の方式・ルールのバージョン・使った設定と出どころ・元の実行 ID・csv の ' の扱い）。
      要確認：未解決の呼び出しは理由ごとの件数をすべて出し、一覧は理由ごとに最初の 50 件（relativePath・line の順）で、残りは「ほかに N 件」と書いて unresolved の jsonl を案内する。解析できなかったファイルは全件（Q3）。
      見出しと説明文は Messages から取る。値（パス・シグネチャ・説明）は Markdown の表を壊さないよう `|` と改行を逃がし、DisplayText で加工する。
    violation: なし
    source: FR5.5、Q3

  # BR9 ターミナル表示・コマンド・終了コード（FR5.6・FR7.1・FR7.2）
  - id: BR9.1
    statement: 実行中は段階ごとに1行の進み具合を出し、最後に要約を出す。言語は --lang、状態は OK / NG の文字
    category: calculation
    applies_to: Cli
    trigger: analyze・report の実行
    logic: >
      analyze は ①規模計測 → ②到達解析 → ③按分と出力 の3行、report は ③の1行。要約は総量の整合（OK / NG と NG のときの差）、未解決・解析不可の件数、出力先（実行のディレクトリ）。
      色は使ってもよいが、文字だけで意味が分かるようにする。
    violation: なし
    source: FR5.6
  - id: BR9.2
    statement: サブコマンドは analyze・suggest-entrypoints・report。知らないサブコマンドは一覧を示して終了コード 1
    category: validation
    applies_to: Cli
    trigger: コマンドの解釈
    logic: --help は全オプションの一覧、--version はツールの版。サブコマンドがない・知らないときは、使えるサブコマンドの一覧と --help を案内して終了コード 1
    violation: 入力の誤り（終了コード 1）
    source: FR7.1
  - id: BR9.3
    statement: 終了コードは、正常 0・入力の誤り 1・総量の不整合 2・予期しない内部エラー 3
    category: constraint
    applies_to: Cli
    trigger: 終わるとき
    logic: 内部エラーは、例外の種類と短い説明（DisplayText で加工）と「--verbose で詳しく見られる」を標準エラーに出す（スタックトレースは --verbose のときだけ）
    violation: なし
    source: FR7.2

  # BR10 文言（Messages。FR5.5・FR5.6）
  - id: BR10.1
    statement: 表示とレポートの文言は、日本語と英語の両方を持ち、--lang で選ぶ
    category: constraint
    applies_to: Messages
    trigger: 文言を取るとき
    logic: >
      すべての MessageKey に日本語と英語を用意する（テストで欠けがないことを確かめる）。u6 の SUGGEST_* の鍵も英語を足す。
      万一英語がない鍵は日本語に戻し、MESSAGE_FALLBACK の診断を1回だけ残す。
      入力の誤りの理由と直し方（u4 の FsaInputException の文）は、初版では日本語のまま（Assumptions）。
    violation: なし
    source: FR5.5、FR5.6
```

## Assumptions

- Q2 の明細のファイル名は、契約 E6 のとおり `shares`（`result/shares.jsonl`・`result/shares.csv`、json は `result/result.json` の中）にします。質問の文の `allocations` は、E6 の `shares` と同じものです。
- BR6.3 で、report の設定の出どころに `sourceRun`（元の実行の値）を足します。report で按分の方式だけを変えたいとき、ほかの設定を元の実行のまま引き継ぐためです。E1 の report の既定値は「元の実行の値」と読み替えます。
- BR10.1 で、入力の誤りの文（u4）は初版では日本語のままにします。FR5.6 が言語を求めるのは、進み具合と要約の表示です。
- BR1.2 で、解析できないファイルでもファイル単位の基盤に当てはまれば PLATFORM にします（基盤の指定を優先）。解析不可の一覧には残します。
