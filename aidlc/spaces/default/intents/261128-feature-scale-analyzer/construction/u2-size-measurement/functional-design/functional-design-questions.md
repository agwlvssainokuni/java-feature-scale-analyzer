# Functional Design の質問 — u2-size-measurement（規模計測①の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U2 の範囲：FR2.1〜FR2.6・NFR2・NFR4・NFR9、型の情報 TypeUnit）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（LineClassifier・StructureAnalyzer）、`inception/contract-design/contract-summary.md`（C2）。u1 で作った最小版（`construction/u1-walking-skeleton/functional-design/rules.md` の BR3・BR4）を土台に仕上げます。

要件で決まっていること（行の分類・6区分・帰属・implicitRole の優先順位・解析不可の扱い）は聞き直しません。要件だけでは決められない点を聞きます。

## Q1. [開発] cloc と要件の数え方が食い違うとき

NFR2 は「ファイルごとの code / comment / blank が cloc と一致する」ことを求めます。一方、FR2.1 は「テキストブロックの中の空行は CODE」「文字列の中の `//` や `/*` はコメントとみなさない」と決めています。cloc は空白だけの行を、文字列やテキストブロックの中でも空行（blank）として数えます。また文字列の中のコメント記号の扱いも、cloc は完全ではありません。仮定 A-01 は「cloc と食い違えば cloc に合わせて直す」としています。

A. 空行だけは cloc に合わせる（テキストブロックの中の空行は BLANK）。文字列の中のコメント記号は正しく扱う（コメントにしない）。cloc と食い違う既知の場合は、cloc との比較のテストで「既知の違い」として一覧にして理由を書く (Recommended：A-01 の方針どおり空行は cloc に合わせて比較しやすくし、コメント記号は誤って数えると規模が正しくなくなるため正しさを優先する)
B. すべて cloc に合わせる（cloc が誤るときも cloc の数え方を再現する）
C. すべて FR2.1 のとおりにし、cloc と違う点は既知の違いとして書く
X. Other (please specify)

[Answer]: A

## Q2. [品質] cloc との比較のテストのやり方（NFR2）

A. cloc の結果を前もってファイルに保存してリポジトリに入れ（使った cloc の版も書く）、テストではその保存した結果と比べる。手元に cloc があるときだけ、実際の cloc と比べるテストも動かす (Recommended：3 OS の CI に cloc を入れなくても毎回比べられ、外部の道具の版で結果が変わるのも防げるため)
B. CI に cloc を入れて、毎回実際の cloc と比べる
C. 保存した結果とだけ比べる（実際の cloc とは比べない）
X. Other (please specify)

[Answer]: A

## Q3. [開発] Spring のコンポーネントの見分け方（INJECT_CONSTRUCTOR の判定）

FR2.5 の INJECT_CONSTRUCTOR は「`@Component` 系のアノテーションを持つクラス」のコンストラクタです。依存 JAR がなくても判定できる必要があります。

A. Spring の標準の印（`@Component`・`@Service`・`@Repository`・`@Controller`・`@RestController`・`@Configuration`）を import から FQCN に解決して判定する。加えて、解析対象のソースの中で `@Component` 系が付いている独自のアノテーション（例：自前の `@UseCase`）も印とみなす (Recommended：Spring Boot のアプリでよくある独自の印を、依存 JAR なしで拾えるため)
B. Spring の標準の印だけで判定する
C. 印の一覧を設定ファイルで指定できるようにする（既定は標準の印）
X. Other (please specify)

[Answer]: A

## Q4. [開発] GETTER_SETTER の判定の厳しさ

FR2.5 は「本体がフィールド1つの読み取り（`return this.x;` / `return x;`）または書き込み（`this.x = x;`）だけの、`get*` / `is*` / `set*` という名前のメソッド」としています。

A. 書かれたとおり厳密に判定する。`return this;` を返す流れるような setter、引数を変換してから入れる setter、`is*` で boolean 以外を返すものは NORMAL とする (Recommended：要件の文言どおりで判定がぶれず、暗黙の紐づけ（FR3.8）に入るメソッドを狭く保てるため)
B. 流れるような setter（`this.x = x; return this;`）も GETTER_SETTER に含める
X. Other (please specify)

[Answer]: A

## Q5. [開発] フィールドの初期化の中の無名クラス・ラムダの行

FR2.3 は「ラムダ式・無名クラス・ローカルクラスの行は、それを囲むメソッドの行」とし、「フィールドの宣言と初期化」はメソッド外としています。フィールドの初期化の中に無名クラスやラムダがある場合（例：`private final Comparator<X> c = new Comparator<>() { public int compare(...) {...} };`）が決まっていません。

A. フィールドの初期化の一部として、すべてメソッド外にする（無名クラスの中のメソッドも独立したメソッドとしない） (Recommended：FR2.3 の「フィールドの宣言と初期化はメソッド外」に合い、FR3.3 でフィールドの初期化の中の呼び出しを各コンストラクタからとみなす扱いとも揃うため)
B. 無名クラスの中のメソッドは、それぞれ独立したメソッドとする（ラムダはメソッド外）
X. Other (please specify)

[Answer]: A

## Q6. [開発] 文字コードが不正なファイル（NFR9）

UTF-8 として読めないバイトを含むファイルの扱いです（BOM のない Shift_JIS のファイルなど）。

A. 不正なバイトを置き換え文字にして読み、行の分類と構文解析はそのまま行う。ENCODING_INVALID の診断を残す。構文解析に失敗すれば、ふつうどおり UNPARSED にする (Recommended：行数は改行のバイトで決まるため置き換えても変わらず、ほかのファイルの解析も止めずに済むため)
B. 別の文字コード（Shift_JIS など）を順に試して読む
C. そのファイルは UNPARSED にして、行の分類だけ行う
X. Other (please specify)

[Answer]: A
