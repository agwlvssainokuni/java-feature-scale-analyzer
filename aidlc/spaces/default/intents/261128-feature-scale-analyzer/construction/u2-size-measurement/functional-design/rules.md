# Business Rules — u2-size-measurement（規模計測①の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U2 の範囲）、`inception/units-generation/unit-of-work-story-map.md`（FR2.1〜FR2.6・NFR2・NFR4・NFR9 は U2）、`inception/requirements-analysis/requirements.md`（FR2・FR1.7・仮定 A-01）、`inception/domain-design/components.md`（LineClassifier・StructureAnalyzer）、`inception/contract-design/contract-summary.md`（C1・C2・C7）。回答は `functional-design-questions.md`（Q1〜Q6）。エンティティは `entities.md`。

u1 の最小版（行の分類の基本の記号、通常のメソッドとコンストラクタ、基本の帰属、ENTRY_POINT / NORMAL）を、要件どおりに仕上げます。契約 C2 のインターフェース（`LineClassifier.classify`、`StructureAnalyzer.analyze(..., Set<MethodSelector>)`）は変えません。

## Rules

```yaml
# source-of-truth: u2-size-measurement の業務規則
rules:
  # BR1 行の分類（LineClassifier。FR2.1・FR2.2・NFR4・NFR9）
  - id: BR1.1
    statement: 各行を、状態機械で CODE / COMMENT / BLANK のどれか1つに分類する
    category: calculation
    applies_to: FileLineProfile
    trigger: ファイルごと
    logic: >
      状態は「通常」「ブロックコメントの中」「文字列の中」「文字リテラルの中」「テキストブロックの中」。
      行の終わりに、その行で読んだものにコード（空白とコメント以外の文字）が1つでもあれば CODE、
      コメントだけなら COMMENT、空白だけ（または何もない）なら BLANK。コードとコメントが同じ行にあれば CODE。
    violation: なし（どの行も必ず3つのどれかになる）
    source: FR2.1
  - id: BR1.2
    statement: 文字列・文字リテラル・テキストブロックの中の // や /* はコメントとみなさない
    category: calculation
    applies_to: FileLineProfile
    trigger: 文字列・文字リテラル・テキストブロックの中を読むとき
    logic: >
      " で文字列、' で文字リテラル、""" で始まり行末まで空白だけのものでテキストブロックに入る。
      \ は次の1文字と合わせて読み飛ばす（\" \' \\ を含む）。テキストブロックは、\ で始まらない """ で閉じる。
      これらの中の記号はすべてコードとして扱う。文字列と文字リテラルが行末で閉じていなければ、行末で通常に戻す（構文の誤り。構文解析は BR5.1 に任せる）。
    violation: なし
    source: FR2.1
  - id: BR1.3
    statement: テキストブロックの中の空白だけの行は BLANK、それ以外の行は CODE とする（cloc に合わせる）
    category: calculation
    applies_to: FileLineProfile
    trigger: テキストブロックの中の行
    logic: >
      IF 行が空白だけ THEN BLANK ELSE CODE（Q1）。FR2.1 の本文と受け入れ基準は「テキストブロックの中の空行は CODE」だが、
      仮定 A-01（cloc と食い違えば cloc に合わせて直す）に従ってこの規則で置き換える。cloc は空白だけの行を文字列の中でも blank と数えるため。
      FR2.1 の受け入れ基準の該当の項目（テキストブロックの中の空行 → CODE）は、この Unit のテストでは BLANK として確かめる。
    violation: なし
    source: FR2.1（仮定 A-01 による調整）
  - id: BR1.4
    statement: 改行は LF・CRLF・CR のどれでも1行の終わりとし、先頭の BOM は行の中身に数えない
    category: calculation
    applies_to: FileLineProfile
    trigger: バイト列を行に分けるとき
    logic: >
      CRLF は1つの改行。単独の CR と LF もそれぞれ1つの改行（Java の言語仕様の行の終わり）。
      ファイルの先頭の UTF-8 の BOM（EF BB BF）は読み飛ばし、1行目の中身に含めない。
      空白は、空白・タブ・改ページと、Unicode の空白文字とする。
    violation: なし
    source: NFR4
  - id: BR1.5
    statement: ファイルの code + comment + blank は物理行数と等しい
    category: constraint
    applies_to: FileLineProfile
    trigger: 分類の後
    logic: >
      物理行数 = 改行の数。ただし最後の改行の後に文字があれば、その行も1行と数える。空のファイルは 0 行。
      改行で終わるファイルの最後に、空の行を足さない。
    violation: 一致しなければ内部エラー（終了コード 3）
    source: FR2.2
  - id: BR1.6
    statement: UTF-8 として読めないバイトは置き換え文字にして読み、行の分類を続ける
    category: policy
    applies_to: FileLineProfile
    trigger: 読めないバイトを見つけたとき
    logic: >
      読めないバイトを U+FFFD に置き換える（行の区切りはバイトの LF・CR で決まるため、行数は変わらない）。
      ファイルごとに1件、最初に見つけた行の番号つきで ENCODING_INVALID の診断を残す。
      構文解析（BR2）も置き換えた文字列で行い、失敗すれば BR5.1 に従う（Q6）。
    violation: なし（続けられる問題）
    source: NFR9

  # BR2 メソッドの範囲と6区分（StructureAnalyzer。FR2.3）
  - id: BR2.1
    statement: メソッドとして扱う宣言を決める
    category: constraint
    applies_to: MethodUnit
    trigger: 構文を解析したファイルごと
    logic: >
      メソッドとする：通常のメソッド、コンストラクタ、record のコンパクトコンストラクタ、本体のないメソッド
      （abstract・インターフェースの抽象メソッド・native）、インターフェースの default / static / private メソッド、
      アノテーション型の要素の宣言、名前付きの内部クラス（メンバークラス）のメソッド、enum 定数の本体の中のメソッド。
      メソッドとしない（囲むメソッドの行にする）：メソッドの中のラムダ式・無名クラス・ローカルクラスとその中のメソッド。
      メソッドとしない（メソッド外にする）：フィールドの初期化と初期化ブロックの中のラムダ式・無名クラスとその中のメソッド（Q5）。
    violation: なし
    source: FR2.3
  - id: BR2.2
    statement: メソッドの範囲は、最初のアノテーション行（なければ修飾子・型引数・宣言の最初の行）から、本体の閉じ括弧の行（本体がなければ末尾の ; の行）まで
    category: calculation
    applies_to: MethodUnit
    trigger: メソッドを記録するとき
    logic: >
      開始行 = アノテーション・修飾子・型引数・戻り値の型・名前のうち、最も前の行。Javadoc とコメントは範囲に含めない（BR3 で帰属を決める）。
      終了行 = 本体の閉じ括弧の行、または本体のない宣言の ; の行（アノテーション型の要素の default 値を含む）。
      範囲の中の行は、その行の分類（BR1）でメソッドの inMethod に数える。
    violation: なし
    source: FR2.3
  - id: BR2.3
    statement: 1行に2つのメソッドの範囲がかかるときは、先に始まるメソッドの行とする
    category: calculation
    applies_to: MethodUnit
    trigger: 範囲が重なるとき
    logic: >
      MethodUnit の startLine・endLine は、構文上の範囲（BR2.2）をそのまま記録し、常に startLine ≦ endLine とする。
      行の持ち主は、その行を範囲に含むメソッドのうち、開始行（同じなら開始の列）が最も前のメソッドとする。
      inMethod には、そのメソッドが持ち主の行だけを数える。持ち主の行が1つもないメソッド（1行に2つの本体がある場合の後のメソッドなど）は、
      inMethod が 0 になる。BR3.1 の「範囲の最初の行」は、そのメソッドが持ち主である最初の行とし、持ち主の行がないメソッドには
      コメント・空行は帰属しない（次の持ち主へ進む）。行番号から囲むメソッドを探す処理（u3）は、構文上の範囲を使う。
    violation: なし
    source: FR2.3
  - id: BR2.4
    statement: メソッドの範囲の外の CODE 行はメソッド外とする
    category: calculation
    applies_to: FileMeasurement
    trigger: 範囲が決まった後
    logic: >
      package・import、型の宣言行（record の成分の並びを含む）、フィールドの宣言と初期化、初期化ブロック（static を含む）、
      enum の定数の並び（本体の中のメソッドを除く）、型の閉じ括弧は、メソッド外の code。
    violation: なし
    source: FR2.3
  - id: BR2.5
    statement: 各メソッドの inMethod の和 ＋ outsideMethod ＋ unattributed は、code・comment・blank のそれぞれでファイル合計と等しい
    category: constraint
    applies_to: FileMeasurement
    trigger: ファイルの計測の後
    logic: 3つの区分を足してファイル合計（BR1.5）と比べる
    violation: 一致しなければ内部エラー（終了コード 3）
    source: FR2.3

  # BR3 コメント・空行の帰属（FR2.4）
  - id: BR3.1
    statement: メソッドの範囲の外のコメント行・空行は、直後のコード行の持ち主に属する
    category: calculation
    applies_to: FileMeasurement, MethodUnit
    trigger: 範囲が決まった後
    logic: >
      範囲の外の COMMENT / BLANK 行から後ろへ、最初の「メソッドの範囲の最初の行」または「範囲の外の CODE 行」を探す。
      IF メソッドの範囲の最初の行 THEN そのメソッドの inMethod（comment / blank）。
      IF 範囲の外の CODE 行 THEN outsideMethod（comment / blank）。
      したがって、前のメソッドの閉じ括弧の次の行から次のメソッドの最初の行の直前までのコメント・空行は、次のメソッドに属する。
    violation: なし
    source: FR2.4
  - id: BR3.2
    statement: 後ろにコード行がないコメント行・空行は未帰属とする
    category: calculation
    applies_to: FileMeasurement
    trigger: BR3.1 で見つからないとき
    logic: ファイル末尾の、最後の CODE 行より後ろのコメント行・空行を unattributed に数える
    violation: なし
    source: FR2.4
  - id: BR3.3
    statement: メソッドの範囲の中のコメント行・空行は、そのメソッドに属する
    category: calculation
    applies_to: MethodUnit
    trigger: 範囲の中の行
    logic: BR2.2 の範囲の中の行は、分類にかかわらずそのメソッドの inMethod に数える
    violation: なし
    source: FR2.4

  # BR4 暗黙の利用の区分（implicitRole。FR2.5）
  - id: BR4.1
    statement: 各メソッドに implicitRole を1つ付け、複数に当てはまるときは ENTRY_POINT > INJECT_CONSTRUCTOR > GETTER_SETTER > NORMAL の順で先のものとする
    category: calculation
    applies_to: MethodUnit
    trigger: メソッドを記録するとき
    logic: BR4.2〜BR4.4 を上から順に確かめ、最初に当てはまったものを付ける。どれにも当てはまらなければ NORMAL
    violation: なし
    source: FR2.5
  - id: BR4.2
    statement: ENTRY_POINT は、エントリポイント定義の指定（MethodSelector）に当てはまるメソッド
    category: calculation
    applies_to: MethodUnit
    trigger: メソッドを記録するとき
    logic: 渡された指定のどれかに MethodSelector.matches で当てはまれば ENTRY_POINT（引数を省いた指定は全オーバーロード）
    violation: なし
    source: FR2.5
  - id: BR4.3
    statement: INJECT_CONSTRUCTOR は、Spring のコンポーネントのクラスの引数を持つコンストラクタ、または @Autowired が付いたコンストラクタ
    category: calculation
    applies_to: MethodUnit
    trigger: コンストラクタを記録するとき
    logic: >
      IF 宣言する型が Spring のコンポーネント（BR6.3）で、引数が1つ以上 THEN INJECT_CONSTRUCTOR。
      IF @Autowired（org.springframework.beans.factory.annotation.Autowired）が付いている THEN INJECT_CONSTRUCTOR。
      record のコンパクトコンストラクタは、record の成分が1つ以上あれば「引数を持つ」とし、宣言する型がコンポーネントなら同じ規則で判定する。
    violation: なし
    source: FR2.5
  - id: BR4.4
    statement: GETTER_SETTER は、フィールド1つを読むだけ・書くだけの get* / is* / set* のメソッド（厳密に判定する）
    category: calculation
    applies_to: MethodUnit
    trigger: メソッドを記録するとき
    logic: >
      static でないこと。getter：名前が get に大文字が続く（または is に大文字が続き、戻り値の型が boolean か java.lang.Boolean）、
      引数なし、本体の文が `return x;` か `return this.x;` の1つだけで、x が宣言する型のフィールド。
      setter：名前が set に大文字が続く、引数が1つ、戻り値が void、本体の文が `this.x = p;` か `x = p;` の1つだけで、
      x が宣言する型のフィールド、p がその引数。流れるような setter（`return this;` を含む）、変換してから入れるもの、
      ログなど別の文を含むものは NORMAL（Q4）。
    violation: なし
    source: FR2.5

  # BR5 解析できなかったファイル（FR2.6・NFR9）
  - id: BR5.1
    statement: 構文解析できなかったファイルは、全行をメソッド外とし、解析不可として理由を記録して続ける
    category: policy
    applies_to: FileMeasurement
    trigger: 構文解析が失敗したとき、または解析の結果に問題が1つでもあるとき
    logic: >
      parseStatus を UNPARSED にし、parseFailureReason に最初の問題の行・列と説明を入れる。行の分類（BR1）は行う。
      メソッドと型は記録しない。帰属（BR3）は行わず、COMMENT / BLANK も含めて全行を outsideMethod に数える（unattributed は 0）。
      PARSE_FAILED の診断を残し、ほかのファイルの解析を続ける。
    violation: なし（続けられる問題）
    source: FR2.6
  - id: BR5.2
    statement: 1つのファイルの読み込みの失敗（読めない・消えた）は、そのファイルを解析不可として続ける
    category: policy
    applies_to: FileMeasurement
    trigger: ファイルを読む入出力の失敗
    logic: >
      ファイルのバイト列は Cli が読んで LineClassifier に渡す（C2 の classify(SourceFile, byte[])）。読めなければ、Cli は
      行のない FileLineProfile（totals 0、理由つき）を作って StructureAnalyzer に渡し、StructureAnalyzer はそのファイルを
      totals 0 の UNPARSED の FileMeasurement にする。理由と PARSE_FAILED の診断を残し、ほかのファイルを続ける。
    violation: なし（続けられる問題）
    source: NFR9

  # BR6 シグネチャと型の情報（TypeUnit。FR1.7・FR2.5）
  - id: BR6.1
    statement: メソッドのシグネチャを FR1.7 の正規形で作る
    category: calculation
    applies_to: MethodUnit
    trigger: メソッドを記録するとき
    logic: >
      declaringType は FQCN（入れ子の型は $ で区切る）。enum 定数の本体の中のメソッドの declaringType は
      「enum の FQCN $ 定数名」（例：cherry.app.Op$PLUS）とし、その本体も TypeUnit として記録する（BR6.4）。
      コンストラクタの名前は <init>。引数の型は、型引数を消し（型変数は最初の上限、なければ java.lang.Object）、
      可変長引数は配列（末尾に []）、入れ子の型は $ で区切った FQCN にする。型の名前の解決は BR6.2。
      record のコンパクトコンストラクタの引数の型は、record の成分の型とする。
    violation: なし
    source: FR1.7
  - id: BR6.5
    statement: シグネチャは実行の中で一意にし、重なれば後のものを区別して診断を残す
    category: constraint
    applies_to: MethodUnit, TypeUnit
    trigger: 全ファイルの型とメソッドを集めた後
    logic: >
      同じ FQCN の型が複数のファイルにある、または型の名前が解決できずに異なるメソッドが同じ text になる場合、
      relativePath・startLine の順で最初のものはそのままにし、後のものの declaringType の後ろに「@<relativePath>:<startLine>」を付けて区別する。
      DUPLICATE_SIGNATURE の診断（C7 の kind に互換のある追加）を残す。区別したメソッドは、引数を省いた指定でも
      引数を書いた指定でも、エントリポイントの指定には当てはまらない（正規形でないため）。行はほかのメソッドと同じく数える。
    violation: なし（続けられる問題）
    source: FR1.7
  - id: BR6.2
    statement: ソースに書かれた型の単純名を、依存 JAR なしで FQCN に解決する
    category: calculation
    applies_to: MethodUnit, TypeUnit
    trigger: 型の名前を FQCN にするとき
    logic: >
      次の順で最初に決まったものを使う：(1) 型変数、(2) 同じファイルの中の型（入れ子を含む）、(3) 単一の型の import、
      (4) 同じパッケージのソースの中の型、(5) java.lang の型（実行している JDK にあるもの）、
      (6) オンデマンドの import のうち、そのパッケージのソースの中の型、(7) オンデマンドの import が1つだけならそのパッケージ。
      決まらなければ、書かれた名前のままにする（呼び出しの解決での精度は u3 が仕上げる）。
      基本型（int など）とその配列はそのまま。完全修飾名（java.util.List）は書かれたとおり。限定名（Map.Entry）は、
      先頭の名前を上の順で解決し、残りを $ でつないだ入れ子の型とする（java.util.Map$Entry）。
    violation: なし
    source: FR1.7
  - id: BR6.3
    statement: Spring のコンポーネントは、標準の印と、ソースの中の独自の印で見分ける
    category: calculation
    applies_to: TypeUnit
    trigger: 型を記録するとき
    logic: >
      標準の印：org.springframework.stereotype.Component・Service・Repository・Controller、
      org.springframework.web.bind.annotation.RestController・ControllerAdvice・RestControllerAdvice、
      org.springframework.context.annotation.Configuration、org.springframework.boot.autoconfigure.SpringBootApplication。
      独自の印：解析対象のソースの中のアノテーション型で、印（標準または独自）が付いているもの（推移的に）。
      アノテーションは BR6.2 で FQCN に解決して比べる。型に印が1つでもあれば isSpringComponent（Q3）。
    violation: なし
    source: FR2.5
  - id: BR6.4
    statement: 型ごとに、FQCN・ファイル・アノテーション・親の型・種類を記録する
    category: calculation
    applies_to: TypeUnit
    trigger: 型の宣言ごと（入れ子・enum・record・インターフェース・アノテーション型と、enum 定数の本体を含む。ローカルクラスと無名クラスは除く）
    logic: >
      annotations と supertypes（extends・implements）は BR6.2 で FQCN に解決し、型引数を消して記録する。
      isInterface はインターフェースとアノテーション型で true。並びは書かれた順。
    violation: なし
    source: FR2.5

  # BR7 cloc との比較（NFR2）
  - id: BR7.1
    statement: cloc の結果を保存したものとファイルごとに比べ、既知の違いの一覧にないずれは失敗とする
    category: validation
    applies_to: FileLineProfile
    trigger: テスト（Build の check）
    logic: >
      境界の場合を集めたフィクスチャごとに、保存した cloc の結果（ファイルごとの code / comment / blank と cloc の版）と比べる。
      一致しないファイルが既知の違いの一覧（ファイル・区分・理由）にあれば通し、なければ失敗にする。
      既知の違いの一覧には、文字列の中のコメント記号のように、cloc が誤って数え、このツールが正しく数える場合だけを書く（Q1）。
    violation: テストの失敗
    source: NFR2
  - id: BR7.3
    statement: 改行・BOM・文字コードの境界のフィクスチャは、リポジトリの変換と整形に影響されない形で用意する
    category: policy
    applies_to: FileLineProfile
    trigger: テストのフィクスチャを用意するとき
    logic: >
      .gitattributes（LF に統一）と Spotless（ライセンスヘッダー・整形）は、ファイルの改行・先頭のバイト・文字コードを変えうる。
      そのため、CRLF・CR・混在・BOM・Shift_JIS の場合はファイルとして置かず、テストの中でバイト列として作り、
      JUnit の一時ディレクトリに書き出してから数える（cloc との比較もその書き出したファイルで行う）。
      保存する cloc の結果は、このバイト列から決まった内容で作る。LF・UTF-8 の場合だけをファイルのフィクスチャとして置く。
    violation: なし
    source: NFR4
  - id: BR7.2
    statement: 手元に cloc があるときだけ、実際の cloc とも比べる
    category: validation
    applies_to: FileLineProfile
    trigger: テスト（cloc がパスにあるとき）
    logic: >
      cloc を同じフィクスチャに実行して BR7.1 と同じ比べ方をする。cloc がなければ、このテストは理由を残して飛ばす（Q2）。
      保存した結果と実際の cloc の版が違えば、その旨をテストの記録に出す。
    violation: テストの失敗
    source: NFR2
```

## 規則の要約

| ID | 内容 | 出典 |
|---|---|---|
| BR1.1〜BR1.3 | 状態機械による行の分類。文字列・文字・テキストブロックの中のコメント記号はコード。テキストブロックの中の空行は BLANK（cloc に合わせる） | FR2.1 |
| BR1.4 | LF・CRLF・CR と BOM | NFR4 |
| BR1.5 | ファイル合計＝物理行数 | FR2.2 |
| BR1.6 | 不正な文字コードは置き換えて続ける | NFR9 |
| BR2.1〜BR2.5 | メソッドとする宣言、範囲、重なり、メソッド外、6区分の合計 | FR2.3 |
| BR3.1〜BR3.3 | コメント・空行の帰属と未帰属 | FR2.4 |
| BR4.1〜BR4.4 | implicitRole の優先順位と各判定（getter / setter は厳密） | FR2.5 |
| BR5.1・BR5.2 | 解析不可と読み込みの失敗 | FR2.6・NFR9 |
| BR6.1〜BR6.4 | シグネチャの正規形（enum 定数の本体を含む）、型の名前の解決（限定名・完全修飾名・基本型）、Spring の印、型の情報 | FR1.7・FR2.5 |
| BR6.5 | シグネチャの一意性（重なれば後のものを区別し診断） | FR1.7 |
| BR7.1・BR7.2 | cloc の保存した結果と実物との比較 | NFR2 |
| BR7.3 | 改行・BOM・文字コードの境界はテストの中でバイト列として作る | NFR4 |
