# Business Rules — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/units-generation/unit-of-work.md`（U1 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`。回答は `functional-design-questions.md`（Q1〜Q4）。エンティティは `entities.md`。

各規則の「u1 の範囲」は、要件を仕上げる後の Unit との境目を示します。u1 で作る規則は、後の Unit が深めても結果の形が変わらないように、要件の定義に合わせて書いています。按分の規則（BR8）と総量の整合（BR8.5）は、テストを先に書きます（team.md の Testing Posture）。

## Rules

```yaml
# source-of-truth: u1-walking-skeleton の業務規則
rules:
  # BR1 共通の値
  - id: BR1.1
    statement: メソッドのシグネチャは正規形の文字列で表し、その文字列で等しさと並び順を決める
    category: constraint
    applies_to: MethodSignature
    trigger: シグネチャを作るとき・比べるとき・並べるとき
    logic: >
      text は「declaringType#name(parameterTypes をカンマでつなぐ、空白なし)」。
      型引数は消し（List<String> は java.util.List）、可変長引数は配列（String... は java.lang.String[]）、
      コンストラクタの name は <init>。並び順は text の辞書順（文字コード順）。
    violation: 正規形にできない宣言は作らない（構文から必ず作れる）
    source: FR1.7
  - id: BR1.2
    statement: 分数は既約で分母を正にして持ち、足し算・掛け算・比較を正確に行う
    category: calculation
    applies_to: Fraction, FractionalCounts
    trigger: 分数を作るとき・計算するとき
    logic: >
      作るたびに分子と分母を最大公約数で割り、分母が負なら両方の符号を反転する。分母 0 は作らない。
      整数は分母 1。等しさは分子と分母の一致で判定する。桁あふれを起こさない（桁数の上限のない整数）。
    violation: 分母 0 は内部エラー（FsaInternalException、終了コード 3）
    source: FR4.6
  - id: BR1.3
    statement: 定義での引数を省いたメソッドの指定は、その名前のすべてのオーバーロードを指す
    category: constraint
    applies_to: MethodSelector
    trigger: エントリポイントの指定をメソッドに当てはめるとき
    logic: >
      IF parameterTypes が省略 THEN declaringType と name が同じすべてのメソッドに当てはまる。
      IF parameterTypes がある（空の並びを含む） THEN text が完全に一致する1つだけに当てはまる。
    violation: 当てはまるメソッドがなければ BR5.4
    source: FR1.7

  # BR2 対象ファイル（ProjectScanner）
  - id: BR2.1
    statement: u1 は対象ルート直下を1つのモジュールとし、配下の .java ファイルを列挙する
    category: policy
    applies_to: Module, SourceFile
    trigger: analyze の開始
    logic: >
      ルートを modulePath "." の1つのモジュールとする（Maven / Gradle の検出は u4）。
      配下の拡張子 .java のファイルを列挙し、パスに build / target のディレクトリを含むもの、
      src/test 配下のものは外す（既定の除外。指定の変更は u4）。
    violation: 対象ルートが存在しない・ディレクトリでないときは入力の誤り（BR11.1）
    source: FR1.1
  - id: BR2.2
    statement: ファイルのパスは対象ルートからの相対で、区切りを / にそろえ、辞書順に並べる
    category: constraint
    applies_to: SourceFile
    trigger: ファイルを列挙したとき
    logic: OS の区切りを / に置き換え、相対パスの辞書順で以後のすべての処理と出力を並べる
    violation: なし
    source: NFR4

  # BR3 行の分類（LineClassifier）
  - id: BR3.1
    statement: 各行を CODE / COMMENT / BLANK に、状態機械で分類する（u1 は基本の記号だけ）
    category: calculation
    applies_to: FileLineProfile
    trigger: ファイルごと
    logic: >
      状態は「通常」「ブロックコメントの中」「文字列の中」。行コメント（//）は行末まで、
      ブロックコメント（/* */）は行をまたいで続く。文字列（"..."、\" はエスケープ）の中の // や /* は記号とみなさない。
      IF 空白だけ THEN BLANK、ELSE IF コード以外の文字がコメントだけ THEN COMMENT、ELSE CODE。
      コードとコメントが同じ行にあれば CODE。テキストブロック・文字リテラル・BOM・CRLF の境界は u2 で仕上げる。
    violation: なし（どの行も必ず3つのどれかになる）
    source: FR2.1
  - id: BR3.2
    statement: ファイルの code + comment + blank は物理行数と等しい
    category: constraint
    applies_to: FileLineProfile
    trigger: 分類の後
    logic: 改行で区切った行を数え、最終行に改行がなくても1行とする。空のファイルは 0 行
    violation: 一致しなければ内部エラー（終了コード 3）
    source: FR2.2

  # BR4 メソッドの範囲と6区分（StructureAnalyzer）
  - id: BR4.1
    statement: メソッドの範囲は、最初のアノテーション行から本体の閉じ括弧の行までとする（u1 は通常のメソッドとコンストラクタ）
    category: calculation
    applies_to: MethodUnit
    trigger: 構文を解析したファイルごと
    logic: >
      開始行は最初のアノテーション行（なければ修飾子か宣言の最初の行）、終了行は本体の閉じ括弧の行。
      本体の中のラムダ式・無名クラス・ローカルクラスの行は、囲むメソッドの範囲に入る。
      本体のないメソッド・default メソッド・record のコンパクトコンストラクタ・enum 定数の本体・
      名前付きの内部クラスのメソッドは u2 で扱う。
    violation: なし
    source: FR2.3
  - id: BR4.2
    statement: 範囲の中の行はそのメソッドのメソッド内、範囲の外のコード行はメソッド外に数える
    category: calculation
    applies_to: FileMeasurement, MethodUnit
    trigger: 範囲が決まった後
    logic: >
      範囲の中の各行を、その行の分類（BR3.1）でメソッドの inMethod に足す。
      範囲の外の CODE 行（package・import・型の宣言行・フィールド・型の閉じ括弧など）は outsideMethod の code に足す。
      1行に2つの範囲がかかるときは、先に始まるメソッドの行とする。
    violation: なし
    source: FR2.3
  - id: BR4.3
    statement: 範囲の外のコメント行・空行は、直後のコード行の持ち主に属し、後ろにコード行がなければ未帰属とする
    category: calculation
    applies_to: FileMeasurement, MethodUnit
    trigger: 範囲が決まった後
    logic: >
      範囲の外の COMMENT / BLANK 行について、後ろへ向かって最初の「範囲の最初の行」または「範囲の外の CODE 行」を探す。
      IF 範囲の最初の行 THEN そのメソッドの inMethod（comment / blank）。
      IF 範囲の外の CODE 行 THEN outsideMethod（comment / blank）。
      IF 見つからない THEN unattributed（Q2。境界ケースは u2）。
    violation: なし
    source: FR2.4
  - id: BR4.4
    statement: ファイルごとに、各メソッドの inMethod の和 ＋ outsideMethod ＋ unattributed は、code・comment・blank のそれぞれでファイル合計と等しい
    category: constraint
    applies_to: FileMeasurement
    trigger: ファイルの計測の後
    logic: 3つの区分を足してファイル合計（BR3.2）と比べる
    violation: 一致しなければ内部エラー（終了コード 3）
    source: FR2.3
  - id: BR4.5
    statement: u1 の implicitRole は、エントリポイントに指定されたメソッドを ENTRY_POINT、それ以外を NORMAL とする
    category: calculation
    applies_to: MethodUnit
    trigger: メソッドを記録するとき
    logic: IF どれかの機能のエントリポイントの指定に当てはまる（BR1.3） THEN ENTRY_POINT ELSE NORMAL。INJECT_CONSTRUCTOR と GETTER_SETTER は u2
    violation: なし
    source: FR2.5
  - id: BR4.6
    statement: 構文を解析できなかったファイルは、全行をメソッド外とし、解析不可として理由を記録して続ける
    category: policy
    applies_to: FileMeasurement
    trigger: 構文の解析に失敗したとき
    logic: >
      parseStatus を UNPARSED、parseFailureReason に理由を入れ、行の分類（BR3.1）は行う。
      メソッドは記録しない。PARSE_FAILED の診断を残し、ほかのファイルの解析を続ける。
    violation: なし（続けられる問題）
    source: FR2.6

  # BR5 エントリポイント定義（DefinitionLoader）
  - id: BR5.1
    statement: エントリポイント定義は YAML で読み、features・featureId・entrypoints の必須項目を確かめる
    category: validation
    applies_to: FeatureDefinition
    trigger: analyze の開始（解析の前）
    logic: >
      E2 の形で読む。features が1件以上、各 featureId は英数字・_・-の1〜64文字でファイル内で一意、
      entrypoints が1件以上、各 method は正規形（BR1.1）か引数を省いた形として読めること。
      JSON 形式は u4。
    violation: 入力の誤り（BR11.1）。項目名・理由・直し方を示す（行番号は u4 で仕上げる）
    source: FR1.2
  - id: BR5.2
    statement: 定義ファイルは、任意の型を作らない安全な読み方で読む
    category: policy
    applies_to: FeatureDefinition
    trigger: 定義ファイルを読むとき
    logic: 文字列・数値・並び・対応表だけを受け付け、型の指定（タグ）による任意の型の生成を許さない
    violation: 入力の誤り（BR11.1）
    source: NFR10
  - id: BR5.3
    statement: 1つの起点を複数の機能に、1つの機能に複数の起点を指定できる
    category: constraint
    applies_to: FeatureDefinition
    trigger: 到達解析の開始
    logic: 機能ごとに、当てはまるすべてのメソッドを起点にする。同じメソッドが複数の機能の起点でもよい
    violation: なし
    source: FR1.2
  - id: BR5.4
    statement: 見つからない起点は警告して、ほかの起点の解析を続ける
    category: policy
    applies_to: FeatureDefinition
    trigger: 起点をメソッドに当てはめたとき
    logic: IF 当てはまるメソッドが0件 THEN ENTRYPOINT_NOT_FOUND の診断を残す。その機能のほかの起点と、ほかの機能は続ける
    violation: なし（続けられる問題）
    source: FR1.2

  # BR6 コールグラフ（CallGraphBuilder）
  - id: BR6.1
    statement: 呼び出し式ごとに、呼び出し先が同じモジュールのソースの中に1つに決まれば、呼び出し箇所として記録する
    category: calculation
    applies_to: CallSite
    trigger: 解析できたファイルの各メソッドの本体
    logic: >
      メソッド呼び出しと、ソースの中の型の生成（new）を対象にする。受け手の型を、this・自分の型の静的呼び出し・
      宣言された型を持つフィールド・引数・ローカル変数から決め、名前と引数の数と型で呼び出し先を1つに決める。
      callSiteId は「relativePath:line:column」、dispatchTargetCount は 1。
    violation: 1つに決まらなければ BR6.2
    source: FR3.2
  - id: BR6.2
    statement: u1 で解決できない呼び出しは捨てずに、理由つきで未解決として記録し、到達には使わない
    category: policy
    applies_to: UnresolvedCall
    trigger: BR6.1 で呼び出し先が1つに決まらないとき
    logic: >
      reason は、呼び出し先がソースにない（外部ライブラリなど）なら NOT_IN_SOURCE、
      u1 が扱わない書き方（ラムダ・無名クラス・メソッド参照の中、インターフェースや親クラス経由、
      初期化の中など）なら NOT_SUPPORTED_YET、候補が複数なら AMBIGUOUS。CALL_UNRESOLVED の診断も残す（Q1）。
    violation: なし（続けられる問題）
    source: FR3.6

  # BR7 到達（ReachabilityAnalyzer）
  - id: BR7.1
    statement: 機能ごとに、起点から呼び出し箇所を推移的に辿り、到達したメソッドを1回ずつ記録する
    category: calculation
    applies_to: FeatureReach
    trigger: コールグラフができた後
    logic: 起点の集合から幅優先で辿る。辿ったメソッドは再び辿らない（再帰・循環でも終わる）
    violation: なし
    source: FR3.1
  - id: BR7.2
    statement: u1 の到達の種別は、その機能の起点なら ENTRY_POINT、それ以外は DIRECT とする
    category: calculation
    applies_to: FeatureReach
    trigger: 到達を記録するとき
    logic: IF そのメソッドがその機能の起点 THEN ENTRY_POINT ELSE DIRECT（起点が呼ばれてもいても ENTRY_POINT）。IMPLICIT_CLASS_FALLBACK は u3
    violation: なし
    source: FR3.9
  - id: BR7.3
    statement: 機能ごとの呼び出し回数は、その機能が到達した呼び出し元の中にある、そのメソッドへの呼び出し箇所の数とする
    category: calculation
    applies_to: FeatureReach
    trigger: 到達を記録するとき
    logic: callCount = caller がその機能で到達済み、かつ callee がそのメソッドである CallSite の数
    violation: なし
    source: FR3.2
  - id: BR7.4
    statement: どの機能からも到達しないメソッドは未到達とする
    category: calculation
    applies_to: MethodUnit
    trigger: 全機能の到達の後
    logic: どの FeatureReach にも現れないメソッドを未到達とする
    violation: なし
    source: FR3.7

  # BR8 按分と総量の整合（AllocationEngine。テストを先に書く）
  - id: BR8.1
    statement: EQUAL_REACH では、メソッドの行を、到達した機能の数で均等に分ける
    category: calculation
    applies_to: AllocationShare
    trigger: 按分
    logic: >
      到達した機能の数を n とする。各機能に inMethod の code・comment・blank をそれぞれ n 分の 1 ずつ、
      分数（BR1.2）で入れる。IF n = 1 THEN shareKind は DIRECT、IF n >= 2 THEN ALLOCATED。
    violation: なし
    source: FR4.2
  - id: BR8.2
    statement: 未到達のメソッドの行は UNREACHED 枠に入れる
    category: calculation
    applies_to: AllocationShare
    trigger: 按分
    logic: IF 到達した機能が 0 THEN inMethod をすべて UNREACHED
    violation: なし
    source: FR4.5
  - id: BR8.3
    statement: ファイルのメソッド外の行は、そのファイルのメソッドの行が各行き先に入った比率で按分する
    category: calculation
    applies_to: AllocationShare
    trigger: そのファイルのメソッドの按分の後
    logic: >
      行き先ごとの重み w = そのファイルのメソッドからその行き先に入った行（code + comment + blank）の合計。
      W = すべての w の合計。outsideMethod の code・comment・blank のそれぞれに w / W を掛けて、各行き先に入れる
      （機能の分は shareKind ALLOCATED）。IF ファイルにメソッドがない（W = 0） THEN outsideMethod をすべて UNREACHED。
    violation: なし
    source: FR4.4
  - id: BR8.4
    statement: 未帰属の行は UNATTRIBUTED 枠に、解析不可のファイルの行はすべて UNPARSED 枠に入れる
    category: calculation
    applies_to: AllocationShare
    trigger: 按分
    logic: >
      各ファイルの unattributed を UNATTRIBUTED に入れる。IF parseStatus が UNPARSED THEN そのファイルの totals を
      すべて UNPARSED に入れ、BR8.1〜BR8.3 は使わない。PLATFORM 枠は u1 では常に 0（基盤コード定義は u4・u5）。
    violation: なし
    source: FR4.5
  - id: BR8.5
    statement: code・comment・blank のそれぞれで、各機能の合計 ＋ 4つの枠 ＝ 全体総量 が正確な値で等しければ OK、そうでなければ NG とする
    category: constraint
    applies_to: AllocationResult
    trigger: 按分の後
    logic: >
      全体総量はすべてのファイルの totals の和。行き先の合計は、すべての AllocationShare の counts の和（分数）。
      diff = 全体総量 − 行き先の合計。IF diff が3つとも 0 THEN OK ELSE NG。判定は丸める前の値で行う。
    violation: NG は例外ではなく結果。出力を書いた後に終了コード 2（BR10.3）
    source: FR4.6
  - id: BR8.6
    statement: 機能ごとの規模は、直接到達・按分で受け取った分・暗黙の紐づけの内訳を持ち、その和は機能の規模と等しい
    category: calculation
    applies_to: AllocationResult
    trigger: 按分の後
    logic: >
      direct = shareKind DIRECT の和、allocated = ALLOCATED の和、implicit = IMPLICIT の和（u1 では常に 0）。
      total = direct + allocated + implicit。到達が0の機能も、すべて 0 で結果に含める。
    violation: 和が合わなければ内部エラー（終了コード 3）
    source: FR4.7
  - id: BR8.7
    statement: 按分の結果は入力の並びに左右されず、決まった順に並べる
    category: constraint
    applies_to: AllocationResult
    trigger: 結果を作るとき
    logic: 機能は featureId の辞書順、明細は行き先・relativePath・シグネチャの辞書順
    violation: なし
    source: NFR3

  # BR9 実行と出力（RunStore・ReportWriter・Messages）
  - id: BR9.1
    statement: 実行ごとに実行IDを作り、出力先の下に実行IDの名前のディレクトリを新しく作る。既存のディレクトリは上書きしない
    category: policy
    applies_to: Run
    trigger: 設定が確定し、入力の検証が通った後（入力の誤りのときは作らない）
    logic: >
      runId = 開始時刻（UTC、YYYYMMDDTHHMMSSZ）＋「-」＋乱数の8桁の16進。<outputDir>/<runId> がすでにあれば、
      乱数を作り直す（3回まで）。出力先がなければ作る。
    violation: ディレクトリを作れなければ入力の誤り（出力先を直すよう示す。BR11.1）
    source: FR5.1
  - id: BR9.2
    statement: u1 の md レポートは「総量の整合」と「機能別の規模」の2つの節を、日本語で書く
    category: policy
    applies_to: AllocationResult
    trigger: 按分の後
    logic: >
      総量の整合：code・comment・blank ごとに全体総量・行き先の合計・差と、OK / NG の文字。
      機能別の規模：featureId の辞書順に、code・comment・blank と内訳（直接到達・按分で受け取った分）、
      そのあとに4つの枠。表示は小数第2位で四捨五入する。残りの4節と英語は u5。
    violation: なし
    source: FR5.5
  - id: BR9.3
    statement: 丸めたために表示上の合計が全体総量と合わないときは、その旨と差を注記する
    category: calculation
    applies_to: AllocationResult
    trigger: md を書くとき
    logic: code・comment・blank ごとに、丸めた値の和と全体総量を比べ、違えば「表示上の差」として差を書く
    violation: なし（整合の判定には使わない）
    source: FR4.6
  - id: BR9.4
    statement: 表示とレポートの文言は Messages から取り、u1 では日本語だけを持つ
    category: policy
    applies_to: Messages
    trigger: 表示とレポートを書くとき
    logic: 文言は鍵（MessageKey）で取る。英語の文言と、欠けたときの切り替え（MESSAGE_FALLBACK）は u5
    violation: 鍵に文言がなければ内部エラー（終了コード 3。u1 の文言はテストで全鍵を確かめる）
    source: FR5.6

  # BR10 コマンド（Cli）
  - id: BR10.1
    statement: u1 のコマンドは analyze だけで、--project-root・--entrypoints（必須）と --output-dir を受け付ける
    category: validation
    applies_to: EffectiveSettings
    trigger: 起動
    logic: >
      必須の引数がない、知らないサブコマンドやオプション、値のない引数は入力の誤り（BR11.1）。
      按分方式は EQUAL_REACH、言語は ja、ルールのバージョンは "1.0" に固定し、各値の出どころを記録する。
      ほかのオプション（E1）と設定ファイルは u4・u5。
    violation: 入力の誤り（終了コード 1）
    source: FR7.1
  - id: BR10.2
    statement: 実行中は①②③の進み具合を1段階1行で出し、最後に要約を出す
    category: policy
    applies_to: EffectiveSettings
    trigger: analyze の実行中と終わり
    logic: >
      ①規模計測・②到達解析・③按分と出力のそれぞれが終わったら1行。要約は、総量の整合（OK / NG の文字）、
      未解決の呼び出しの件数、解析不可のファイルの件数、出力先。標準出力に出す。
    violation: なし
    source: FR5.6
  - id: BR10.3
    statement: 終了コードは、正常 0・入力の誤り 1・総量の不整合 2・予期しない内部エラー 3 とする
    category: policy
    applies_to: EffectiveSettings
    trigger: 終了
    logic: >
      FsaInputException なら 1（実行ディレクトリは作らない）。整合が NG なら、出力をすべて書いた後に 2。
      それ以外の予期しない例外は FsaInternalException として原因を標準エラーに出し 3。それ以外は 0。
    violation: なし
    source: FR7.2
  - id: BR10.4
    statement: 実行中にネットワークへ接続しない
    category: policy
    applies_to: EffectiveSettings
    trigger: 常に
    logic: どの部品もネットワークを使う機能を持たない。読むのは対象ルートと定義ファイル、書くのは実行ディレクトリだけ
    violation: なし
    source: NFR5

  # BR11 エラーの契約（C7）
  - id: BR11.1
    statement: 続けられない入力の誤りは FsaInputException として Cli まで伝え、何が・なぜ・どう直すかを示す
    category: validation
    applies_to: FsaInputException
    trigger: 入力の検証で誤りを見つけたとき
    logic: >
      file・item・reason・fix を持たせる（line は分かるときだけ。行番号の付け方の仕上げは u4）。
      Cli はこれを標準エラーに日本語で出し、終了コード 1 で終わる（Q3）。
    violation: なし
    source: FR1.6
  - id: BR11.2
    statement: 続けられる問題は例外にせず、診断として記録して続ける
    category: policy
    applies_to: Diagnostic
    trigger: 解析不可・未解決・見つからない起点など
    logic: 各部品は diagnostics を結果に入れて返す。Cli は件数を要約に出す（中間データへの書き出しは u5）
    violation: なし
    source: NFR9
```

## 規則の要約

| ID | 内容 | 種類 | 出典 |
|---|---|---|---|
| BR1.1 | シグネチャの正規形と並び順 | constraint | FR1.7 |
| BR1.2 | 分数の正確な計算 | calculation | FR4.6 |
| BR1.3 | 引数を省いた指定は全オーバーロード | constraint | FR1.7 |
| BR2.1 | ルート直下を1モジュールとし .java を列挙 | policy | FR1.1 |
| BR2.2 | 相対パス・`/` 区切り・辞書順 | constraint | NFR4 |
| BR3.1 | 行の分類（基本の記号） | calculation | FR2.1 |
| BR3.2 | ファイル合計＝物理行数 | constraint | FR2.2 |
| BR4.1 | メソッドの範囲（通常のメソッドとコンストラクタ） | calculation | FR2.3 |
| BR4.2 | メソッド内とメソッド外のコード | calculation | FR2.3 |
| BR4.3 | コメント・空行の帰属と未帰属 | calculation | FR2.4 |
| BR4.4 | 6区分＋未帰属＝ファイル合計 | constraint | FR2.3 |
| BR4.5 | implicitRole は ENTRY_POINT / NORMAL | calculation | FR2.5 |
| BR4.6 | 解析不可のファイルは全行メソッド外で続ける | policy | FR2.6 |
| BR5.1 | エントリポイント定義（YAML）の必須項目 | validation | FR1.2 |
| BR5.2 | 安全な読み込み | policy | NFR10 |
| BR5.3 | 機能と起点の多対多 | constraint | FR1.2 |
| BR5.4 | 見つからない起点は警告して続ける | policy | FR1.2 |
| BR6.1 | 同じモジュールの直接の呼び出しを記録 | calculation | FR3.2 |
| BR6.2 | 解決できない呼び出しは理由つきで未解決 | policy | FR3.6 |
| BR7.1 | 機能ごとの推移的な到達 | calculation | FR3.1 |
| BR7.2 | 到達の種別は ENTRY_POINT / DIRECT | calculation | FR3.9 |
| BR7.3 | 機能ごとの呼び出し回数 | calculation | FR3.2 |
| BR7.4 | 未到達のメソッド | calculation | FR3.7 |
| BR8.1 | EQUAL_REACH の均等割り | calculation | FR4.2 |
| BR8.2 | 未到達は UNREACHED | calculation | FR4.5 |
| BR8.3 | メソッド外の行の比率按分 | calculation | FR4.4 |
| BR8.4 | UNATTRIBUTED と UNPARSED | calculation | FR4.5 |
| BR8.5 | 総量の整合（正確な値で OK / NG） | constraint | FR4.6 |
| BR8.6 | 機能ごとの内訳 | calculation | FR4.7 |
| BR8.7 | 決まった並び順 | constraint | NFR3 |
| BR9.1 | 実行IDと実行ディレクトリ | policy | FR5.1 |
| BR9.2 | md の2節（日本語） | policy | FR5.5 |
| BR9.3 | 表示の丸めの注記 | calculation | FR4.6 |
| BR9.4 | 文言は Messages から（日本語） | policy | FR5.6 |
| BR10.1 | analyze の引数 | validation | FR7.1 |
| BR10.2 | 進み具合と要約の表示 | policy | FR5.6 |
| BR10.3 | 終了コード 0 / 1 / 2 / 3 | policy | FR7.2 |
| BR10.4 | ネットワークに接続しない | policy | NFR5 |
| BR11.1 | 入力の誤りの伝え方 | validation | FR1.6 |
| BR11.2 | 続けられる問題は診断に記録 | policy | NFR9 |
