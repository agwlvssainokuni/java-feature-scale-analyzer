# 出力の読み方ガイド

[English](report-guide.en.md)

Feature Scale Analyzer（fsa）0.1.5 の出力を読むための説明書です。機能ごとの規模をどう数え、どう分けているか、各枠（PLATFORM・UNREACHED・UNATTRIBUTED・UNPARSED）や未解決の呼び出しの理由（NOT_IN_SOURCE など）がどういうときに出るかを説明します。

- ここに書いた規則は、0.1.5 のソース（`src/main/java/cherry/fsa/`）の動きに合わせています。
- 例の多くは、このツール自身を計測したサンプル [`samples/self-analysis/output/20261130T130149Z-f318c259/`](../samples/self-analysis/output/20261130T130149Z-f318c259/) から取っています（以下「サンプル」）。
- 小さな例（[計算の例](#37-計算の例)・[理由ごとの例](#73-理由ごとの例)）は、0.1.4 の JAR で実際に解析して値を確かめています。
- オプション・定義ファイルの書き方・出力ファイルの一覧は [README の「出力の読み方」](../README.md#出力の読み方) にもあります。
- すべての規則・項目を細かく書いた設計書は [`spec/ja/`](spec/ja/00-README.md) です。

## 目次

1. [何を数えるか](#1-何を数えるか)
2. [行の帰属：メソッド内・メソッド外・未帰属](#2-行の帰属メソッド内メソッド外未帰属)
3. [機能の規模の求め方](#3-機能の規模の求め方)
4. [枠ごとの読み方](#4-枠ごとの読み方)
5. [内訳の種類・到達の種類・暗黙の役割](#5-内訳の種類到達の種類暗黙の役割)
6. [基盤コード定義の当てはめ](#6-基盤コード定義の当てはめ)
7. [未解決の呼び出しと外部の呼び出し](#7-未解決の呼び出しと外部の呼び出し)
8. [出力ファイルと、数字のたどり方](#8-出力ファイルと数字のたどり方)
9. [数字を変える設定](#9-数字を変える設定)
10. [診断](#10-診断)
11. [既知の限界](#11-既知の限界)
12. [よくある質問](#12-よくある質問)

## 1. 何を数えるか

対象は、対象ルートの下の `.java` ファイルです。既定では、テストコード（モジュールの `src/test*`・`src/*Test` の下）と、`**/build/**`・`**/target/**` の下は数えません（`--include-tests`・`--exclude` などで変えられます）。

各ファイルの物理行を、次の 3 つに分けます。

| 行の種類 | どういう行か |
|---|---|
| code | コードを含む行。コードとコメントが同じ行にあれば code |
| comment | コメントだけの行（`/*`・`*/` だけの行や、`/** ... */` の中の文字のある行を含む） |
| blank | 空白だけの行。ブロックコメントやテキストブロックの中の、空白だけの行も blank |

- 改行は LF・CRLF・単独の CR のどれも 1 行の終わりとします。最後の行に改行がなくても 1 行です。先頭の UTF-8 の BOM は数えません。
- 文字列・文字リテラル・テキストブロックの中の `//` や `/*` はコメントとみなしません。
- 単独の CR の扱いだけ cloc と違います（[README の既知の限界](../README.md#既知の限界)）。

そのうえで、すべての行を次のどれか 1 つに入れ、code・comment・blank のそれぞれで必ず次の式が成り立つことを確かめます。

```text
各機能の合計 ＋ PLATFORM ＋ UNREACHED ＋ UNATTRIBUTED ＋ UNPARSED ＝ 全体総量
```

- 確かめは丸める前の正確な分数で行います。成り立たなければ、出力をすべて書いたうえで終了コード 2 で終わり、`report.md` に行き先ごとの合計（正確な値）の表を出します。
- 結果は `report.md` の「総量の整合」の節と `result/reconciliation.json` に出ます。

## 2. 行の帰属：メソッド内・メソッド外・未帰属

按分の前に、各行が「どのメソッドのものか」を決めます。ここでいう **メソッド** は次の宣言です。

- 最上位の型と、名前のある入れ子の型（メンバーの型）の、通常のメソッド（本体のない抽象メソッド、インターフェースの default・static・private のメソッドを含む）・コンストラクタ・record のコンパクトコンストラクタ・アノテーション型の要素
- enum 定数の本体（`RED { ... }`）の中のメソッド（宣言した型は `enum の FQCN$定数名`）

メソッドとして扱わないものもあります。

- ラムダ式・無名クラス・ローカルクラス（メソッドの中で宣言したクラスや record）は、それを囲むメソッドの行です。その中に書いたメソッドも、囲むメソッドの行に数えます。
- フィールドの初期化や初期化ブロックの中の無名クラスは、メソッド外の行です。
- 書かれていない既定のコンストラクタと static の初期化（`<clinit>`）は、到達の計算には使いますが（[3.2](#32-到達どのメソッドに届いたか)）、行を持ちません。

### 行の持ち主の決め方

1. **メソッドの範囲**：最初のアノテーション（なければ修飾子・型引数・宣言）の行から、本体の閉じ括弧の行（本体がなければ `;` の行）まで。Javadoc は範囲に含みません。範囲の中の行は、コメント・空行も含めてそのメソッドの行です。範囲が重なる行は、先に始まるメソッドの行にします。
2. **範囲の外のコメント・空行**：下へ向かって最初に出てくる「メソッドの範囲の行」か「範囲の外のコード行」と同じところに属します。
   - メソッドの直前の Javadoc と空行は、そのメソッドの行になります。サンプルの `AllocationEngine#allocate(...)` は範囲が 33 行目の 1 行だけですが、直前の空行と Javadoc の 6 行を含めて「code 1・comment 6・blank 1」です（`intermediate/methods.jsonl` の `startLine`・`endLine`・`inMethod`）。
   - ファイル先頭のライセンスヘッダーは、次の `package` の行（範囲の外のコード行）と同じく、メソッド外の行です。
   - 最後のメソッドとクラスの閉じ括弧の間のコメントは、閉じ括弧の行と同じく、メソッド外の行です。
3. **未帰属**：下にメソッドの行も範囲の外のコード行もないコメント・空行です。実際には、ファイルの最後のコード行より後ろのコメント・空行（ファイル末尾のコメントなど）と、コメント・空行しかないファイルの行です。

結果として、各ファイルで次が成り立ちます（`intermediate/files.jsonl` の `inMethod`・`outsideMethod`・`unattributed`・`totals`）。

```text
各メソッドの行の和 ＋ メソッド外の行 ＋ 未帰属の行 ＝ ファイルの行数
```

メソッド外の行は、`package`・`import`・型の宣言の行・フィールド・enum の定数・閉じ括弧と、それらに属するコメント・空行です。入れ子の型の宣言の行やフィールドも、そのファイルのメソッド外の行です（型ごとではなく、ファイルごとにまとめます）。

## 3. 機能の規模の求め方

### 3.1 全体の流れ

1. **規模計測**：ファイルの行を数え、構文を解析してメソッドと型を集め、行の持ち主を決める（[2](#2-行の帰属メソッド内メソッド外未帰属)）。
2. **到達解析**：呼び出しをたどるグラフを作り、各機能の起点から届くメソッドを求める（[3.2](#32-到達どのメソッドに届いたか)）。
3. **按分と出力**：ファイルごとに、行を機能と枠へ分け（[3.3](#33-ファイルごとの按分の順序)）、合計して出力する。

`fsa report --run-dir` は、保存済みの中間データから 3. だけをやり直します（[8.7](#87-report---run-dir-でやり直す)）。

### 3.2 到達：どのメソッドに届いたか

- **起点**：エントリポイント定義に書いたメソッドです。引数を省いた指定は、同じ名前のすべてのオーバーロードに当てはまります。当てはまるメソッドがなければ、警告 `ENTRYPOINT_NOT_FOUND` を出して続けます（その機能はその起点から何も届きません）。
- **呼び出しの辺**：解決できた呼び出しの式（`intermediate/callsites.jsonl` の 1 行）を「呼び出し元 → 呼び出し先」の辺にします。上書きできるメソッドへの呼び出しは、上書きしたメソッドへ広げます。抽象メソッドへの呼び出しは宣言への辺も作り、try-with-resources の資源は暗黙の `close()` への呼び出しとして扱います（[7.2](#72-上書きへの広げ方と-dispatchtargetcount)）。解決できなかった呼び出し（`unresolved.jsonl`）は辺にしません。
- **呼び出し元の決め方**：
  - ラムダ式・無名クラス・ローカルクラスの中の呼び出しは、それを囲むメソッドからの呼び出しです。
  - インスタンスのフィールドの初期化と初期化ブロックの中の呼び出しは、`this(...)` で他へ委ねない各コンストラクタ（書かれていなければ合成の既定のコンストラクタ）からの呼び出しです。
  - static のフィールドの初期化・static の初期化ブロック・enum 定数の作成は、`X#<clinit>()` からの呼び出しです。
  - 書かれていない `super()` は、親のクラスがソースにあれば、そのコンストラクタへの呼び出しです。
- **static の初期化**：クラス X のどれかのメンバーに届けば `X#<clinit>()` にも届くものとし、`X#<clinit>()` からは親のクラスの `<clinit>()` にも届くものとしてたどります。そのため、static のフィールドの初期化の中の呼び出しは、そのクラスが使われれば届きます。
- **暗黙の紐づけ**：誰からも呼ばれていない（自分自身からの呼び出しを除く）getter・setter と、注入のためのコンストラクタは、同じクラス（宣言した型が同じもの。入れ子の型は別のクラス）のほかのメソッドに起点か呼び出しで届いた機能へ紐づけます（到達の種類 `IMPLICIT_CLASS_FALLBACK`）。紐づけた後もたどり続け、増えなくなるまでくり返します。getter・setter・注入のためのコンストラクタの決め方は [5](#5-内訳の種類到達の種類暗黙の役割) を見てください。
- **呼び出し回数 `callCount`**：その機能が届いた呼び出し元（合成のものと紐づけたものを含む）の中にある、そのメソッドを呼び出し先とする呼び出し箇所の数です。1 つの式が上書きへ広がったときは、広がった先それぞれに 1 です。フィールドの初期化の中の式は、コンストラクタの数だけ数えます。`CALL_COUNT` の按分にだけ使います。
- **最短の経路 `shortestPath`**：起点からそのメソッドまでの、呼び出しの数が最も少ない経路です。同じ長さの経路が複数あれば、各段でシグネチャの辞書順で最小の呼び出し元を選びます。合成のメソッド（`<clinit>()` など）を含むことがあります。

結果は機能とメソッドの組ごとに `intermediate/reach.jsonl` に出ます。どの機能からも届かないメソッドは、ここに出ません。

### 3.3 ファイルごとの按分の順序

各ファイルの行を、次の順で行き先へ入れます。前の手順で行き先が決まった行は、後の手順では扱いません。

```mermaid
flowchart TD
  A["ファイル"] --> B{"ファイル単位の基盤の規則に当てはまる？"}
  B -- はい --> P["全行を PLATFORM"]
  B -- いいえ --> C{"構文を解析できた？"}
  C -- いいえ --> U["全行を UNPARSED"]
  C -- はい --> D["メソッドの行：クラス・メソッド単位の基盤なら PLATFORM、届いた機能があれば機能へ分け、なければ UNREACHED"]
  D --> E["メソッド外の行：そのファイルのメソッドの行の行き先の比率で、行の種類ごとに分ける"]
  E --> F["未帰属の行を UNATTRIBUTED"]
```

図を文で書くと次のとおりです。

1. **ファイル単位の基盤**：基盤コード定義のファイル単位（`file:` の glob）の規則に当てはまれば、ファイルのすべての行（メソッド内・メソッド外・未帰属）を PLATFORM に入れて終わりです。解析できなかったファイルでも当てはまれば PLATFORM です（解析不可のファイルの一覧には残ります）。
2. **解析不可**：構文を解析できなかったファイルは、すべての行を UNPARSED に入れて終わりです。
3. **メソッドの行**：メソッドごとに、次の順で決めます。
   1. クラス単位・メソッド単位の基盤の規則に当てはまれば、そのメソッドの行をすべて PLATFORM に入れます。機能が届いていても、機能へは分けません。
   2. どの機能も届いていなければ、UNREACHED に入れます。
   3. 届いた機能があれば、その機能たちへ分けます（[3.4](#34-メソッドの行の分け方)）。
4. **メソッド外の行**：手順 3 の結果の比率で分けます（[3.5](#35-メソッド外の行の分け方)）。
5. **未帰属の行**：UNATTRIBUTED に入れます。

到達（`reach.jsonl`）は基盤の規則で変わりません。基盤のメソッドから呼んだ先のメソッドは、それ自身が規則に当てはまらなければ、届いた機能へふつうに分けます。

### 3.4 メソッドの行の分け方

届いた機能が 1 つなら、メソッドの行はすべてその機能のものです。複数なら、按分の方式（`--allocation`）の重みの比で分けます。code・comment・blank のどれにも同じ比を使います。

| 方式 | 機能ごとの重み |
|---|---|
| `EQUAL_REACH`（既定） | どの機能も 1（届いた機能の数で等しく分ける）。暗黙の紐づけで届いた機能も数える |
| `CALL_COUNT` | その機能での `callCount`。到達の種類が `ENTRY_POINT` か `IMPLICIT_CLASS_FALLBACK` の機能は `callCount + 1` |

`CALL_COUNT` で重みの合計が 0 になったメソッドは、等しく分け、診断 `EQUAL_SPLIT_FALLBACK`（INFO）を出します。

### 3.5 メソッド外の行の分け方

メソッド外の行は、**そのファイルのメソッドの行が、どの行き先へどれだけ入ったか** の比率で分けます。比率は行の種類ごとに別々に取ります。

```text
行き先 T が受け取るメソッド外の行（行の種類 c）
  ＝ メソッド外の行の数（c） × T が受け取ったメソッドの行（c） ÷ そのファイルのメソッドの行の合計（c）
```

- 比率の元になる行き先は、機能・PLATFORM（規則ごと）・UNREACHED です。PLATFORM の分は、その元になったメソッドの規則の id に数えます。そのため、クラス単位の規則でも、`report.md` の規則ごとの値に端数が出ることがあります（サンプルの `library-callback-type-name-cache` の code 50.45 など）。
- ある行の種類で、ファイルのメソッドの行の合計が 0 なら（例：メソッドに blank の行が 1 つもない）、code の比率を使います。code も 0 なら（メソッドが 1 つもないファイル）、その行は UNREACHED です。
- そのため、メソッドを持たないファイル（定数だけの enum、明示のメソッドのない record、`package-info.java` など）と、どのメソッドにも届かないファイルは、メソッド外の行がすべて UNREACHED になります。
- 機能が受け取るメソッド外の行の内訳の種類は、いつも `ALLOCATED` です。

### 3.6 正確な分数と表示の丸め

- 値はすべて分数で正確に計算します。jsonl・json・csv の `code`・`comment`・`blank` などは、約分した分数の文字列（`"3/2"`、整数なら `"2"`）です。
- 表示の値（`codeDisplay` など、`report.md` の数字）は、小数第 2 位で四捨五入（HALF_UP。0.005 は 0.01）した値です。
- 丸めた値を足すと、全体総量と 0.01 ほど違うことがあります。そのときは `report.md` の「総量の整合」の節に注記を出し、`reconciliation.json` の `displayRoundingNotes` に行の種類・表示上の合計・全体総量・差を出します。正確な値での判定には影響しません。

サンプルでは表示上の合計が全体総量と一致するので、注記は出ていません（`reconciliation.json` の `displayRoundingNotes` は空）。ずれたときの `report.md` の注記は次の形です（数字は例です）：

```text
注記：表示は小数第2位で四捨五入しています。丸めのため、表示上の合計が全体総量と次のとおり違います（正確な値での整合の判定には影響しません）。
- code：表示上の合計 1000.01、全体総量 1000、差 -0.01（丸めのため。正確な値では一致）
- blank：表示上の合計 200.01、全体総量 200、差 -0.01（丸めのため。正確な値では一致）
```

### 3.7 計算の例

次の `Calc.java` を考えます。`add` は機能 A と機能 B の両方から届き（A の起点が 2 回、B の起点が 1 回呼ぶ）、`legacySum` はどこからも呼ばれません。

```java
package demo;

import java.util.ArrayList;
import java.util.List;

/** Keeps a running total. */
public class Calc {
    private final List<Integer> values = new ArrayList<>();

    /** Adds a value. */
    public void add(int v) {
        values.add(v);
    }

    // Old API, no longer called.
    int legacySum() {
        int sum = 0;
        for (int v : values) {
            sum += v;
        }
        return sum;
    }
}
// end of file
```

**手順 1：行の帰属**（行番号は上から 1 から）

| 行 | 中身 | 種類 | 帰属 |
|---|---|---|---|
| 1 | `package demo;` | code | メソッド外 |
| 2 | 空行 | blank | メソッド外（下の 3 行目に属する） |
| 3–4 | `import` | code | メソッド外 |
| 5 | 空行 | blank | メソッド外（7 行目に属する） |
| 6 | Javadoc | comment | メソッド外（7 行目の型の宣言に属する） |
| 7–8 | 型の宣言・フィールド | code | メソッド外 |
| 9–10 | 空行・Javadoc | blank・comment | `add`（11 行目に属する） |
| 11–13 | `add` | code | `add` |
| 14–15 | 空行・コメント | blank・comment | `legacySum`（16 行目に属する） |
| 16–22 | `legacySum` | code | `legacySum` |
| 23 | `}` | code | メソッド外 |
| 24 | `// end of file` | comment | 未帰属（下にコード行がない） |

| 区分 | code | comment | blank |
|---|---:|---:|---:|
| `add` | 3 | 1 | 1 |
| `legacySum` | 7 | 1 | 1 |
| メソッド外 | 6 | 1 | 2 |
| 未帰属 | 0 | 1 | 0 |
| ファイルの合計 | 16 | 4 | 4 |

**手順 2：メソッドの行（EQUAL_REACH）**

- `add`：2 つの機能で等しく分けます。A・B それぞれ code 3/2、comment 1/2、blank 1/2（内訳の種類は `ALLOCATED`）。
- `legacySum`：どの機能も届かないので、UNREACHED に code 7、comment 1、blank 1。

**手順 3：メソッド外の行**

メソッドの行の合計は code 10、comment 2、blank 2 です。

| 行き先 | code（6 行） | comment（1 行） | blank（2 行） |
|---|---|---|---|
| A | 6 × (3/2) ÷ 10 ＝ 9/10 | 1 × (1/2) ÷ 2 ＝ 1/4 | 2 × (1/2) ÷ 2 ＝ 1/2 |
| B | 9/10 | 1/4 | 1/2 |
| UNREACHED | 6 × 7 ÷ 10 ＝ 21/5 | 1 × 1 ÷ 2 ＝ 1/2 | 2 × 1 ÷ 2 ＝ 1 |

**手順 4：未帰属の行**：comment 1 を UNATTRIBUTED に入れます。

**このファイルの結果**

| 行き先 | code | comment | blank |
|---|---:|---:|---:|
| A | 3/2 ＋ 9/10 ＝ 12/5（2.40） | 1/2 ＋ 1/4 ＝ 3/4（0.75） | 1/2 ＋ 1/2 ＝ 1 |
| B | 12/5（2.40） | 3/4（0.75） | 1 |
| UNREACHED | 7 ＋ 21/5 ＝ 56/5（11.20） | 1 ＋ 1/2 ＝ 3/2（1.50） | 1 ＋ 1 ＝ 2 |
| UNATTRIBUTED | 0 | 1 | 0 |
| 合計 | 16 | 4 | 4 |

`result/shares.csv` には、このファイルについて次の行が出ます（`runId` の列は省いています）。

```text
target,featureId,bucket,signature,relativePath,shareKind,matchedRuleId,code,comment,blank,lineScope
FEATURE,A,,,src/main/java/demo/Calc.java,ALLOCATED,,9/10,1/4,1/2,OUTSIDE_METHOD
FEATURE,A,,demo.Calc#add(int),src/main/java/demo/Calc.java,ALLOCATED,,3/2,1/2,1/2,IN_METHOD
FEATURE,B,,,src/main/java/demo/Calc.java,ALLOCATED,,9/10,1/4,1/2,OUTSIDE_METHOD
FEATURE,B,,demo.Calc#add(int),src/main/java/demo/Calc.java,ALLOCATED,,3/2,1/2,1/2,IN_METHOD
BUCKET,,UNREACHED,,src/main/java/demo/Calc.java,,,21/5,1/2,1,OUTSIDE_METHOD
BUCKET,,UNREACHED,demo.Calc#legacySum(),src/main/java/demo/Calc.java,,,7,1,1,IN_METHOD
BUCKET,,UNATTRIBUTED,,src/main/java/demo/Calc.java,,,0,1,0,UNATTRIBUTED
```

**CALL_COUNT にしたとき**：`reach.jsonl` で `add` の `callCount` は A が 2、B が 1 です（どちらも到達の種類は `DIRECT` なので 1 を足しません）。`add` の行は 2:1 に分かれ、A は code 2、B は code 1 になります。メソッド外の code 6 行は、A が 6 × 2 ÷ 10 ＝ 6/5、B が 6 × 1 ÷ 10 ＝ 3/5、UNREACHED が 21/5 です。

**`legacySum` を消したとき**：メソッドの行は `add` だけになり、メソッド外の code 6 行はすべて A・B で分けます（3 ずつ）。A の code は 3/2 ＋ 3 ＝ 9/2（4.50）になり、消す前の 2.40 より増えます（[よくある質問](#12-よくある質問)）。

## 4. 枠ごとの読み方

| 枠 | 入る行 | `shares` の `lineScope` |
|---|---|---|
| PLATFORM | ファイル単位の基盤の規則に当てはまったファイルのすべての行。クラス単位・メソッド単位の規則に当てはまったメソッドの行と、その比率で分けたメソッド外の行 | `WHOLE_FILE`・`IN_METHOD`・`OUTSIDE_METHOD` |
| UNREACHED | どの機能も届かないメソッドの行と、その比率で分けたメソッド外の行。メソッドのないファイルのメソッド外の行 | `IN_METHOD`・`OUTSIDE_METHOD` |
| UNATTRIBUTED | 未帰属のコメント・空行（[2](#2-行の帰属メソッド内メソッド外未帰属)） | `UNATTRIBUTED` |
| UNPARSED | 構文を解析できなかったファイルのすべての行 | `WHOLE_FILE` |

### PLATFORM（基盤・共通枠）

- 基盤コード定義（`--platform`）に当てはまった行です。機能へは分けません。定義がなければ 0 です。
- `report.md` の「基盤・共通枠」の節に規則ごとの値が出ます（`result/shares.*` の `matchedRuleId`）。1 つの行は最初に当てはまった 1 つの規則にだけ数えます（[6](#6-基盤コード定義の当てはめ)）。
- 共通部品を機能の値から外したいときに使います。広げすぎると、機能の値が小さく見えます。

### UNREACHED（未到達）

どの機能の起点からもたどれなかったメソッドです。「使われていないコード」とは限りません。ツールがたどれない呼ばれ方をしているメソッドも入ります。サンプル（UNREACHED は code 103.87 行、0.7%）で実際に入っているものを含め、よくある原因は次のとおりです。

| 原因 | なぜ届かないか | サンプルの例 | どうするか |
|---|---|---|---|
| どこからも呼ばれないメソッド | 呼び出しの式がソースにない | `DocumentNode#column()` | 使わないなら消す |
| static のメソッドだけのクラスの `private` コンストラクタ | 作らせないための書き方で、誰も呼ばない | `DisplayRounding#<init>()`、`ReportRows#<init>()` など（各 1 行） | そのままでよい。外したいならメソッド単位の基盤の規則（`X#<init>()`）にする |
| テストからだけ使うメソッド | 既定ではテストコードを読まないので、呼び出し元がない | `ClasspathSpec#empty()`、`ParsedSources#empty()`、`ScanRequest#of(java.nio.file.Path)` | 消すか、そのままにする。`--include-tests` を付けるとテストコードも数え（全体総量が増える）、テストのメソッドを起点にしない限りテストコード自身も UNREACHED になる |
| ラムダの型の推論の限界 | ラムダの引数の型を型の解決の部品が推論できず、その中の呼び出しが未解決になり、呼び出し先へ辺がない | `PlatformMatcher#packageOf(java.lang.String)`・`simpleName(...)`（`RESOLVER_ERROR`）、`IntermediateData$UnparsedFile#<init>(...)`（`NOT_IN_SOURCE`） | `unresolved.jsonl` で呼び出し元と式を確かめる。必要なら呼び出し先を機能の起点に足す |
| ライブラリから呼ばれるメソッド | 呼び出しがライブラリ（JDK を含む）の中にあり、ソースにない | `DefaultAllocationEngine$RatioKey#compareTo(...)`（`TreeMap` が呼ぶ）。サンプルの基盤の定義にある JavaParser・Jackson・SnakeYAML の差し込み口 | クラス単位の基盤の規則にするか、機能の起点に足す |
| DI の組み立てのメソッド・コンストラクタ | フレームワーク（Spring など）が呼ぶので、ソースの中に呼び出し元がない | サンプルでは `FsaConfiguration` の `@Bean` のメソッドを起点に入れて避けている（[サンプルの README](../samples/self-analysis/README.md)） | 組み立てのメソッドを、使う機能の起点に足す |
| メソッドのないファイル・どのメソッドにも届かないファイル | メソッド外の行の比率の元がないか、すべて UNREACHED（[3.5](#35-メソッド外の行の分け方)） | 定数だけの enum。サンプルでは `report/Format.java`・`suggest/TriggerKind.java`（各 7 行）が UNREACHED に残っている（`core/Bucket.java` などはファイル単位の規則 `core-model` で PLATFORM） | 使われているならファイル単位の基盤の規則にする（クラス単位の規則ではメソッド外の行は残る） |
| `Object` の型でしか呼ばれない上書き | 受け手の型が `Object` の呼び出しは、ソースの上書き（`toString`・`equals`・`hashCode` など）へ広げない | — | 必要なら起点に足すか、メソッド単位の基盤の規則にする |

インターフェース・抽象クラス・enum の抽象メソッドの宣言と、try-with-resources が暗黙に呼ぶ `close()` は、呼び出しがあれば届きます（0.1.4 から。[7.2](#72-上書きへの広げ方と-dispatchtargetcount)）。0.1.3 までは、どちらも辺がなく UNREACHED に入っていました。

確かめ方：

- `result/shares.*` で `bucket` が `UNREACHED`、`lineScope` が `IN_METHOD` の行が、届かないメソッドの一覧です。
- そのメソッドを呼ぶはずの式が `intermediate/unresolved.jsonl` にないか（未解決になっていないか）を見ます。
- 呼び出し元のメソッドが `reach.jsonl` に出ているかを見ます。

### UNATTRIBUTED（未帰属）

- ファイルの最後のコード行より後ろのコメント・空行と、コメント・空行しかないファイルの行です（[2](#2-行の帰属メソッド内メソッド外未帰属)）。
- code は必ず 0 です。ふつうは小さな値で、気にしなくてかまいません。サンプルでは 0 です。

### UNPARSED（解析不可）

- 構文を解析できなかったファイルのすべての行です。メソッドも呼び出しも取れないので、そのファイルを通る到達も切れます。
- 主な原因：構文の誤り、メソッドの中で宣言した enum（ローカルの enum。解析器 JavaParser 3.28.2 が受け付けない）、括弧の入れ子が 1,000 段を超えるファイル、解析中のスタックあふれ、読めないファイル（読めなかったファイルは行数 0 で記録）。
- 理由は `report.md` の「要確認」の「解析できなかったファイル」、`intermediate/files.jsonl` の `parseFailureReason`、診断 `PARSE_FAILED` に出ます。
- UTF-8 として読めないバイトは U+FFFD に置き換えて続けるので、それだけでは解析不可になりません（診断 `ENCODING_INVALID`）。

## 5. 内訳の種類・到達の種類・暗黙の役割

### 内訳の種類（`shareKind`）

機能へ入った行は、次の 3 つに分けて合計します（`features.*` の `directCode`・`allocatedCode`・`implicitCode`。jsonl・json には comment・blank の内訳もあります）。3 つの和は機能の規模と等しくなります。

| 種類 | 入る行 |
|---|---|
| `DIRECT` | 1 つの機能だけが届いた（到達の種類が `ENTRY_POINT` か `DIRECT`）メソッドの行 |
| `ALLOCATED` | 複数の機能で分けたメソッドの行（到達の種類が `ENTRY_POINT` か `DIRECT`）と、メソッド外の行 |
| `IMPLICIT` | 到達の種類が `IMPLICIT_CLASS_FALLBACK` のメソッドから受け取った行（複数の機能で分けていても `IMPLICIT`） |

枠へ入った行には `shareKind` はありません（空）。

### 到達の種類（`reachKind`）

機能とメソッドの組ごとに 1 つです（`reach.jsonl`）。

| 種類 | 意味 |
|---|---|
| `ENTRY_POINT` | その機能の起点 |
| `DIRECT` | 呼び出しの辺をたどって届いた |
| `IMPLICIT_CLASS_FALLBACK` | 暗黙の紐づけで届いた（[3.2](#32-到達どのメソッドに届いたか)） |

### 暗黙の役割（`implicitRole`）

メソッドごとに 1 つです（`methods.jsonl`）。上から順に、最初に当てはまったものを付けます。

| 役割 | 決め方 |
|---|---|
| `ENTRY_POINT` | エントリポイント定義のどれかの起点に当てはまる |
| `INJECT_CONSTRUCTOR` | Spring のコンポーネントの印（`@Component`・`@Service`・`@Configuration` など。ソースの中の合成アノテーションも含む）の付いた型の、引数のあるコンストラクタ。または `@Autowired` の付いたコンストラクタ |
| `GETTER_SETTER` | static でない通常のメソッドで、getter（`get` か、boolean を返す `is` の後が大文字、引数なし、本体が `return x;` か `return this.x;` だけで x がその型のフィールド）か setter（`set` の後が大文字、引数 1 つ、void、本体が `this.x = p;` か `x = p;` だけ） |
| `NORMAL` | それ以外 |

暗黙の紐づけの対象は `INJECT_CONSTRUCTOR` と `GETTER_SETTER` だけです。`NORMAL` のメソッド（例：static のメソッドだけのクラスの `private` コンストラクタ）は紐づけません。

## 6. 基盤コード定義の当てはめ

書き方は [README の基盤コード定義](../README.md#基盤コード定義yaml--json--csv) にあります。当てはめの決まりは次のとおりです。

| 粒度 | 書き方 | 当てはまるもの |
|---|---|---|
| ファイル単位 | `file: "<glob>"` | 対象ルートからの相対パス（区切りは `/`）が glob に合うファイル。使える記号は `**`・`*`・`?` |
| クラス単位 | `class: { fqcn: ... }` | 宣言した型の FQCN が一致するか、その型の中の入れ子の型（`FQCN$...`）のメソッド |
| クラス単位 | `class: { package: ... }` | 宣言した型のパッケージが一致するか、そのサブパッケージにあるメソッド |
| クラス単位 | `class: { suffix: ... }` | 宣言した型の単純名（入れ子の型ならいちばん内側の名前）がその文字で終わるメソッド |
| クラス単位 | `class: { annotation: ... }` | 宣言した型そのものに、その FQCN のアノテーションが付いたメソッド（外側の型の印は受け継がない） |
| メソッド単位 | `method: "<型の FQCN>#<名前>(<引数の型>)"` | シグネチャが一致するメソッド。引数を省くと同じ名前のすべてのオーバーロード。コンストラクタは `#<init>(...)` |

- **ファイル単位の規則を先に見ます**。ファイル単位の規則を定義に書いた順に見て、最初に当てはまった規則にファイル全体を数えます。どれも当てはまらなければ、メソッドごとにクラス単位・メソッド単位の規則を書いた順に見て、最初に当てはまった規則に数えます。
- **クラス単位・メソッド単位の規則は、メソッドの行にだけ当てはまります**。メソッド外の行（`import`・フィールド・enum の定数・閉じ括弧など）は、[3.5](#35-メソッド外の行の分け方) の比率で分けます。そのファイルのメソッドがすべて規則に当てはまればメソッド外の行もすべて PLATFORM になりますが、メソッドのない型（定数だけの enum、明示のメソッドのない record など）は、クラス単位の規則に当てはまっても UNREACHED のままです。ファイルごと基盤にしたいときはファイル単位の規則を使います（サンプルの `platform.yaml` のコメント）。
- 基盤の規則に当てはまったメソッドも、到達の計算ではふつうにたどります。そこから呼んだメソッドは、規則に当てはまらなければ機能へ分けます。
- `features.*` の `reachedMethodCount`（到達したメソッドの数）には、基盤の規則に当てはまったメソッドも含みます。
- `fsa report --run-dir ... --platform <定義>` で、基盤の定義だけを変えて按分し直せます（[8.7](#87-report---run-dir-でやり直す)）。

## 7. 未解決の呼び出しと外部の呼び出し

ツールは各呼び出しの式を、型の解決の部品（JavaParser の symbol solver。ソース → JDK → 依存 JAR の順に型を探す）で解決し、うまくいかないときは自前の解決を試します。名前と引数の数だけで推測して当てることはしません。式ごとの結果は次のどれかです。

| 結果 | どこに出るか | 到達に使うか |
|---|---|---|
| ソースのメソッドへの辺 | `intermediate/callsites.jsonl` | 使う |
| 外部の呼び出し | 数だけ（`--verbose` のログの `call graph: ... external calls`） | 使わない |
| 未解決の呼び出し | `intermediate/unresolved.jsonl`、診断 `CALL_UNRESOLVED`、`report.md` の「要確認」 | 使わない |
| 無視（ローカルクラス・無名クラスのメンバーへの呼び出し、配列の `T[]::new`） | どこにも出ない | 使わない（その行は囲むメソッドとしてたどられる） |

### 7.1 外部の呼び出しと `--classpath`

**外部の呼び出し** は、呼び出し先が JDK か依存 JAR のメソッドに決まった呼び出しです。ソースの型の暗黙のメンバー（enum の `values()`、record の部品の読み出しなど、ソースに書かれていないもの）への呼び出しも含みます。行を持つソースのメソッドではないので、辺にせず、数えるだけです。

- 例外：呼び出し先が上書きできる JDK・依存 JAR のメソッドで、ソースの型がそれを上書きしていれば、その上書きへの辺にします（例：受け手の型が JDK の `Runnable` で、ソースの `Job` が `run()` を実装していれば `Job#run()` への辺）。ただし受け手の宣言の型が `java.lang.Object`（範囲のない型変数を含む）なら広げません。
- JDK の型は、ツールを動かしている JDK 25 の API で解決します。
- 依存 JAR は `--classpath` で渡します（JAR か、`*.jar` を直下に持つディレクトリ）。渡さないと、ライブラリの型が見つからず、その型を受け手や引数にする呼び出しが `NOT_IN_SOURCE` になります。渡すと、それらは外部の呼び出しになり、ライブラリのインターフェースを受け手にした呼び出しはソースの実装へ広がります。サンプルでは、JavaParser の `TypeSolver` を受け手にした `setParent(...)` の呼び出しが、ソースの 2 つの実装（`SafeJarTypeSolver`・`SourceTypeSolver`）への辺になっています（`dispatchTargetCount` は 2）。
- `--classpath` を変えると、辺と未解決の呼び出しが変わるので、到達と機能の値も変わることがあります。

### 7.2 上書きへの広げ方と `dispatchTargetCount`

- 上書きできるソースのメソッドへの呼び出しは、受け手の宣言の型とその子の型それぞれで実際に動く、本体のあるメソッドのすべてへの辺にします（重なりは 1 つにまとめます）。
- 静的に決まった呼び出し先が本体のないソースのメソッド（インターフェースの抽象メソッド、抽象クラス・enum の抽象メソッド）なら、**その宣言への辺も作ります**。受け手の型が親のインターフェースのメソッドを受け継いでいるだけなら、親の宣言への辺です。default メソッドと、ソースの外の型（`Runnable#run` など）の宣言への呼び出しは、これまでどおりです。
- static・private・final のメソッド、final のクラスのメソッド、コンストラクタ、`super.m()` は広げません。
- 1 つの式が N 個の呼び出し先に広がると、`callsites.jsonl` に同じ `callSiteId` の行が呼び出し先ごとに N 行出て、どの行も `dispatchTargetCount` は N です（抽象メソッドの宣言を含めた数。例：実装が 2 つのインターフェースのメソッドなら、宣言と 2 つの実装で 3）。
- 本体のある呼び出し先が 1 つもないとき：
  - 実装がラムダ・メソッド参照・無名クラス・ローカルクラスでありうる型（無名クラス・ローカルクラスが継承・実装した型と、その親の型。または、ソースにラムダかメソッド参照があるときの、抽象メソッドが 1 つだけのソースのインターフェース）なら、未解決にしません。抽象メソッドの宣言への辺だけを作ります（実装の行は、それを作った場所の囲むメソッドとしてたどられます）。
  - それ以外は、抽象メソッドの宣言への辺に加えて、`NO_IMPLEMENTATION` の未解決にもします。同じ `callSiteId` が `callsites.jsonl` と `unresolved.jsonl` の両方に出ます（`dispatchTargetCount` は宣言だけを数えた 1）。
- try-with-resources は、資源ごとに、資源の静的な型（宣言の型。`var` なら初期化の式の型、`try (r)` なら式の型、型変数なら範囲の型）の引数のない `close()` への呼び出しとして扱います。呼び出し箇所の位置は資源の宣言の始まり（`final` や注釈を含む）で、資源が複数なら資源ごとに別の呼び出し箇所です。呼び出し先の決め方は書かれた `r.close()` と同じで、ソースの型の `close()` なら上書きへ広げ、JDK・依存 JAR の型の `close()` ならソースの子の型の上書きへの辺か外部の呼び出しにします。資源の型が見つからなければ未解決（`NOT_IN_SOURCE` など）です。

### 7.3 理由ごとの例

`unresolved.jsonl` の `reason` の値です。サンプルと書いたもの以外の例は、0.1.4 で小さなプロジェクトを実際に解析して確かめた結果です。

| 理由 | 出るとき | 診断の重さ |
|---|---|---|
| `NOT_IN_SOURCE` | 受け手や引数の型が、ソースにも JDK にも依存 JAR にも見つからない | INFO |
| `AMBIGUOUS` | 呼び出し先の候補を 1 つに決められない | WARNING |
| `RECEIVER_UNKNOWN` | 受け手の式の型が分からない | WARNING |
| `NO_IMPLEMENTATION` | 上書きへ広げた結果、本体のある呼び出し先がない（抽象メソッドの宣言への辺は別にある） | WARNING |
| `RESOLVER_ERROR` | 型の解決の部品が例外を投げるか失敗し、自前の解決でも決まらない | WARNING |
| `DYNAMIC` | リフレクションなどの動的な呼び出し | WARNING |
| `NOT_SUPPORTED_YET` | まだ扱わない書き方。0.1.5 には、この理由を付ける処理はない（値として残っているだけ） | — |

#### NOT_IN_SOURCE

`--classpath` を渡さずに、ライブラリの型を使ったとき：

```java
import org.example.lib.Client;   // 依存 JAR を渡していない

Client client = new Client();    // NOT_IN_SOURCE：new Client()
client.send("hi");               // NOT_IN_SOURCE：client.send("hi")
```

- ほかに、長い `Comparator.comparing(...).thenComparing(...)` の連鎖の途中で型の推論が切れたもの（サンプル：`AllocationShare.java:63`）や、引数の型が見つからないもの（サンプル：`IntermediateDataReader.java:392` の `new IntermediateData.UnparsedFile(r.relativePath(), ...)`。ラムダの引数 `r` の型が推論できない）もあります。
- ソースの型のコンストラクタに解決されたのにソースのメソッドに結び付けられないときも `NOT_IN_SOURCE` で、診断のメッセージが `NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): 式` になります。
- どうするか：依存 JAR を `--classpath` で渡します。ライブラリの型の呼び出しなら、渡せば外部の呼び出しになります。

#### AMBIGUOUS

メソッド参照が受け取る関数型が決まらず、呼び出し先を 1 つに決められないとき：

```java
items.sort(Comparator.comparing(Item::name)
        .thenComparing(Item::id, Comparator.reverseOrder()));   // AMBIGUOUS：Item::id
```

- この例では、外側の `items.sort(...)` も `RESOLVER_ERROR` の未解決の呼び出しとして出ることがあります（引数の型が決まらないため）。
- ほかに、同じ FQCN の型がソースに複数あって呼び出し元のモジュールで 1 つに決められないとき、enum 定数の引数の数に合うコンストラクタが 1 つに決まらない（ないか、複数ある）とき、`Type::new` のコンストラクタを 1 つに選べないとき、自前の解決で引数の型が分からないか合うオーバーロードが 1 つに決まらないとき（自前の解決は、基本の型を広げる変換 `int` → `long` を扱いません）にも出ます。
- サンプルの 15 件は、すべてメソッド参照です（`AllocationShare::signature`・`Fraction::plus` など）。

#### RECEIVER_UNKNOWN

受け手の式の型が分からないとき。たとえば `switch` 式の分岐で返すラムダの引数を受け手にした呼び出し：

```java
Predicate<Item> p = switch (mode) {
    case 1 -> i -> i.label().isEmpty();   // RECEIVER_UNKNOWN：i.label() と i.label().isEmpty()
    default -> i -> true;
};
```

- この例では `Item#label()` への辺がないので、`label()` はほかから呼ばれていなければ UNREACHED です。
- サンプル：`PlatformMatcher.java:103` の `m.declaringType()` など（`switch` の分岐のラムダの中）。

#### NO_IMPLEMENTATION

インターフェースのメソッドに、ソースの中の本体のある実装がないとき。よくあるのは、record の部品の読み出し（ソースに書かれていない暗黙のメソッド）でインターフェースを実装する場合です。

```java
public interface Node {
    int line();
    int column();
}

public record Leaf(int line, int column) implements Node {}

node.line();   // NO_IMPLEMENTATION：Leaf#line() はソースに書かれていない。宣言 Node#line() への辺はある
```

- 同じ呼び出し箇所に、宣言（`Node#line()`）への辺もできます（`dispatchTargetCount` は 1）。宣言は届くので、その行は機能に入ります。届かないのは、ソースに書かれていない `Leaf#line()` だけです。
- 抽象メソッドが 1 つだけのインターフェースで、ソースにラムダかメソッド参照があると、ラムダで実装されうるとみなして未解決にしません（宣言への辺だけを作ります。[7.2](#72-上書きへの広げ方と-dispatchtargetcount)）。
- サンプル：`ConfigFileReader.java:141` の `root.line()`、`TreeChecks.java:103` の `node.line()`（sealed interface `DocumentNode` を record で実装）。

#### RESOLVER_ERROR

型の解決の部品が例外を投げたか、解決できないと返し、自前の解決でも決まらないとき。受け手の型は部品で分かるのに、引数などでつまずいたものも含みます。診断のメッセージには、原因の例外のクラスの単純名が `RESOLVER_ERROR(UnsupportedOperationException): 式` の形で付きます（例外がなければ括弧なし）。

```java
// サンプル：PlatformMatcher.java:106（switch の分岐のラムダの中）
case PACKAGE -> m -> {
    String packageName = packageOf(m.declaringType());   // RESOLVER_ERROR(UnsupportedOperationException)
    ...
};
```

- サンプルの 36 件の原因の内訳は [サンプルの README](../samples/self-analysis/README.md) にあります。多くはラムダの型の制約、`switch` の `yield` やラムダの本体の中の式の型、型変数を含むメソッド参照など、JavaParser 3.28.2 が扱えない形です。
- この例では `packageOf` への辺がないので、`PlatformMatcher#packageOf(java.lang.String)` が UNREACHED になっています。

#### DYNAMIC

呼び出し先が次の JDK のメソッドに決まったとき（呼び出し先を静的に決められないので、到達に使いません）：`Method#invoke`、`Constructor#newInstance`、`Class#newInstance`、`Class#forName`、`MethodHandle#invoke`・`invokeExact`・`invokeWithArguments`。

```java
Class<?> c = Class.forName("demo.Main");   // DYNAMIC
Method m = c.getMethod("run");             // 外部の呼び出し
m.invoke(this);                            // DYNAMIC
```

型の解決でつまずいた式は、ほかの理由になります（サンプルの `TypeNameResolver.java:266` の `Class.forName(n, false, ...)` は `NOT_IN_SOURCE`）。

### 7.4 未解決の呼び出しが値に与える影響

- 未解決の呼び出しは辺にしないので、**到達に使いません**。その式でしか呼ばれないメソッドは届かず、UNREACHED に入ります（そこから先もたどられません）。
- ただし `NO_IMPLEMENTATION` は、同じ呼び出し箇所に抽象メソッドの宣言への辺があります（[7.2](#72-上書きへの広げ方と-dispatchtargetcount)）。宣言は届き、届かないのはソースにない実装だけです。
- 呼び出し元のメソッド自身の行は、呼び出し元に届いていれば、ふつうに機能へ分けます。
- 1 つの式に呼び出し元が複数あるとき（フィールドの初期化をコンストラクタの数だけ数えるときなど）は、呼び出し元ごとに 1 件です。`report.md` の件数も `unresolved.jsonl` の行数と同じ数え方です。
- `report.md` の「要確認」には理由ごとに最大 50 件の見本を出します。すべては `intermediate/unresolved.jsonl` にあります。

## 8. 出力ファイルと、数字のたどり方

### 8.1 実行のディレクトリ

`analyze` と `report` は、実行のたびに `<出力先>/<実行ID>/` を新しく作ります（実行 ID は開始時刻（UTC）と 16 進 8 桁の乱数で、`20261128T100000Z-1a2b3c4d` のような形）。既にあるディレクトリには書きません。

```text
<出力先>/<実行ID>/
├── report.md                 要約のレポート（--format に md があるとき）
├── result/                   按分の結果
│   ├── features.jsonl / .csv
│   ├── buckets.jsonl / .csv
│   ├── shares.jsonl / .csv
│   ├── reconciliation.json   （形式によらず必ず、結果のファイルの最後に書く）
│   └── result.json           （--format に json があるとき）
└── intermediate/             中間データ（形式によらず書く。report が読み直す）
    ├── run.json  files.jsonl  types.jsonl  methods.jsonl  features.jsonl
    ├── callsites.jsonl  unresolved.jsonl  reach.jsonl
    └── platform-rules.jsonl  diagnostics.jsonl
```

既定の `--format` は `jsonl,csv,md` です。`--format` で選んだ形式の `features`・`buckets`・`shares` と `report.md`・`result.json` を書き、`result/reconciliation.json` と `intermediate/` はいつも書きます。

### 8.2 report.md の節

| 節 | 中身 |
|---|---|
| （見出しの下） | 実行 ID、ルールのバージョン、ツールの版、開始時刻、按分方式、診断の数（未解決の呼び出しと解析不可のファイル）。`report` で作り直したときは元の実行 ID |
| 総量の整合 | code・comment・blank ごとの全体総量・行き先の合計・差・判定と、丸めの注記。NG なら行き先ごとの合計（正確な値） |
| 機能別の規模 | 機能ごとの code・comment・blank、内訳（code）、到達したメソッドの数 |
| 基盤・共通枠 | 規則ごとの値と合計 |
| 未到達・未帰属・解析不可の枠 | 3 つの枠の値 |
| 要確認 | 理由ごとの未解決の呼び出しの数と見本、解析できなかったファイルと理由 |
| 算出方法 | 計測の規則・按分方式・ルールのバージョン、csv の式の防ぎ、使った設定と各値の出どころ（`argument`・`config`・`default` など） |

### 8.3 result/ のファイル

**features.\*（機能ごとに 1 行）**

| 列 | 意味 |
|---|---|
| `runId`・`rulesetVersion`・`allocationMode` | 実行 ID・ルールのバージョン・按分方式 |
| `featureId` | 機能 |
| `code`・`comment`・`blank` | 機能の規模（正確な分数） |
| `codeDisplay`・`commentDisplay`・`blankDisplay` | 表示の値（小数第 2 位で四捨五入） |
| `directCode`・`allocatedCode`・`implicitCode` | code の内訳（[5](#5-内訳の種類到達の種類暗黙の役割)） |
| `reachedMethodCount` | その機能が届いたメソッドの数（基盤の規則に当てはまったものを含む） |
| `directComment`・`directBlank`・`allocatedComment`・`allocatedBlank`・`implicitComment`・`implicitBlank` | comment・blank の内訳（jsonl・json だけ） |

**buckets.\*（枠ごとに 1 行）**：`bucket`（`PLATFORM`・`UNREACHED`・`UNATTRIBUTED`・`UNPARSED`）と、`code`・`comment`・`blank`・表示の値。

**shares.\*（按分の明細）**：行き先・ファイル・メソッド・行の範囲ごとに 1 行です。値が 0 の明細は出しません。

| 列 | 意味 |
|---|---|
| `target` | `FEATURE` か `BUCKET` |
| `featureId`・`bucket` | 行き先（どちらか一方） |
| `signature` | `lineScope` が `IN_METHOD` のときのメソッド。ほかは空 |
| `relativePath` | ファイル（対象ルートからの相対パス） |
| `shareKind` | 機能への分の内訳の種類（`DIRECT`・`ALLOCATED`・`IMPLICIT`）。枠への分は空 |
| `matchedRuleId` | PLATFORM への分の規則の id。ほかは空 |
| `code`・`comment`・`blank` | 行数（正確な分数） |
| `lineScope` | `IN_METHOD`（メソッドの行）・`OUTSIDE_METHOD`（メソッド外の行の按分）・`UNATTRIBUTED`（未帰属）・`WHOLE_FILE`（ファイル単位の基盤と解析不可） |

**reconciliation.json**：`status`（`OK`・`NG`）、`grandTotals`（全体総量）、`sumOfTargets`（行き先ごとの合計）、`diff`（全体総量 − 合計、正確な値）、`displayRoundingNotes`（丸めの注記の値）。

**result.json**：`features`・`buckets`・`shares`・`reconciliation` を 1 つにまとめたものです。

csv は UTF-8（BOM なし）・LF・RFC 4180 の引用です。表計算ソフトで式として読まれうる文字の値（`=`・`+`・`-`・`@`・タブ・CR で始まるもの）の先頭には `'` を付けます。

### 8.4 intermediate/ のファイル

| ファイル | 1 行の中身（主な項目） |
|---|---|
| `run.json` | 実行の記録：`runId`・`toolVersion`・`startedAt`・`sourceRunId`（`report` で作ったときの元の実行 ID）・`settings`（使った設定と `sourceOfEachValue`）・`entrypointDefinitionDigest` |
| `files.jsonl` | ファイル：`module`・`parseStatus`・`parseFailureReason`・`totals`・`inMethod`・`outsideMethod`・`unattributed` |
| `types.jsonl` | 型：`fqcn`・`annotations`・`supertypes`・`isInterface`・`isSpringComponent` |
| `methods.jsonl` | メソッド：`signature`・`startLine`・`endLine`・`implicitRole`・`inMethod`（帰属したコメント・空行を含む行数）・`annotations` |
| `features.jsonl` | 機能の定義：`featureId`・`description`・`entrypoints` |
| `callsites.jsonl` | 呼び出しの辺：`callSiteId`（`<ファイル>:<行>:<列>`）・`caller`・`callee`・`dispatchTargetCount` |
| `unresolved.jsonl` | 未解決の呼び出し：`callSiteId`・`caller`・`expressionText`・`reason` |
| `reach.jsonl` | 到達：`featureId`・`signature`・`reachKind`・`callCount`・`shortestPath` |
| `platform-rules.jsonl` | 基盤の規則：`ruleId`・`granularity`・`matchBy`・`pattern` |
| `diagnostics.jsonl` | 診断：`severity`・`kind`・`relativePath`・`line`・`message` |

シグネチャは `<型の FQCN>#<名前>(<引数の型の FQCN をカンマ区切り>)` です。入れ子の型は `$` で区切り、コンストラクタは `<init>`、型引数は消し、可変長の引数は `[]` にします。

> 出力と中間データには、ファイルのパスと、呼び出しの式のソースの断片が入ります。置き場所と共有の範囲は利用者が管理してください。

### 8.5 分数の読み方

- `"3/2"` は 1.5 行、`"50/11"` は約 4.545 行です。整数は `"2"` のように分母なしで書きます。いつも約分してあります。
- 分母が大きい値（`"959252219764019986394781732181673707/147166558638034282341190118722800"` など）は、多くのファイルの比率の和だからです。読むときは `codeDisplay` などの表示の値を使ってください。
- 分数のまま足せば、全体総量とちょうど一致します。表示の値を足すと 0.01 ほどずれることがあります（[3.6](#36-正確な分数と表示の丸め)）。

### 8.6 数字をたどる

例として、サンプルの機能 `ANALYZE` が `src/main/java/cherry/fsa/allocation/AllocationEngine.java` から受け取った値をたどります。

1. **features.csv**：`ANALYZE` の `code` は全ファイルの合計（表示 6518.14）です。どのファイル・メソッドから来たかは、明細で見ます。
2. **shares.csv**：`featureId` が `ANALYZE`、`relativePath` がこのファイルの行を探します（`runId` の列は省いています）。

   ```text
   target,featureId,bucket,signature,relativePath,shareKind,matchedRuleId,code,comment,blank,lineScope
   FEATURE,ANALYZE,,,src/main/java/cherry/fsa/allocation/AllocationEngine.java,ALLOCATED,,2,10,1,OUTSIDE_METHOD
   FEATURE,ANALYZE,,cherry.fsa.allocation.AllocationEngine#allocate(cherry.fsa.core.AllocationInput),src/main/java/cherry/fsa/allocation/AllocationEngine.java,ALLOCATED,,1/2,3,1/2,IN_METHOD
   FEATURE,ANALYZE,,cherry.fsa.allocation.AllocationEngine#create(),src/main/java/cherry/fsa/allocation/AllocationEngine.java,ALLOCATED,,3/2,5/2,1/2,IN_METHOD
   ```

3. **methods.jsonl**：`AllocationEngine#create()` は 40〜42 行で、`inMethod` は code 3・comment 5・blank 1 です。`AllocationEngine#allocate(...)`（抽象メソッドの宣言）は code 1・comment 6・blank 1 です。
4. **reach.jsonl**：`create()` には `ANALYZE` と `REPORT` の 2 つの機能が `DIRECT` で届いています（`shortestPath` は `FsaConfiguration#allocationEngine()` → `AllocationEngine#create()`）。2 つで等しく分けるので、`ANALYZE` は code 3/2・comment 5/2・blank 1/2 です（複数の機能なので内訳の種類は `ALLOCATED`）。抽象メソッドの宣言 `allocate(...)` にも、`allocationEngine.allocate(...)` の呼び出しの宣言への辺で同じ 2 つの機能が届くので、`ANALYZE` は code 1/2・comment 3・blank 1/2 です。
5. **files.jsonl**：このファイルのメソッド外の行は code 4・comment 20（ライセンスヘッダーと型の Javadoc）・blank 2、メソッドの行の合計は code 4・comment 11・blank 2 です。`ANALYZE` のメソッド外の分は、code 4 × (3/2 ＋ 1/2) ÷ 4 ＝ 2、comment 20 × (5/2 ＋ 3) ÷ 11 ＝ 10、blank 2 × (1/2 ＋ 1/2) ÷ 2 ＝ 1 で、shares.csv の値と一致します。

逆に、UNREACHED の値がどこから来たかは、`shares.*` で `bucket` が `UNREACHED` の行を見ます（`IN_METHOD` が届かないメソッド、`OUTSIDE_METHOD` がその比率で入ったメソッド外の行）。

### 8.7 `report --run-dir` でやり直す

`fsa report --run-dir <実行のディレクトリ>` は、その中間データから按分と出力だけをやり直し、新しい実行のディレクトリに書きます（ソースは読み直しません）。新しい `run.json` の `sourceRunId` と `report.md` に、元の実行 ID が出ます。

- 変えられるもの：`--allocation`・`--platform`・`--format`・`--lang`・`--ruleset-version`・`--output-dir`。指定しなければ、`--output-dir` は `--run-dir` の親のディレクトリを、ほかは元の実行の値を使います。
- 変えられないもの：エントリポイント定義（到達解析のやり直しが要るため）。`--entrypoints` を渡すときは、解析したときの定義と中身が同じでなければならず、違えば入力の誤り（終了コード 1）になります。起点を変えたときは `analyze` を実行し直してください。
- 対象のファイル・`--classpath`・`--include-tests` なども、`analyze` でしか変えられません。

## 9. 数字を変える設定

| 設定 | 変わるもの |
|---|---|
| `--entrypoints` | 起点が変わり、到達・機能の値・UNREACHED が変わる（`analyze` だけ） |
| `--platform` | PLATFORM と、機能・UNREACHED の値。到達は変わらない（`report` でも変えられる） |
| `--allocation`（`EQUAL_REACH`・`CALL_COUNT`） | 複数の機能が届いたメソッドの行と、メソッド外の行の分け方（`report` でも変えられる） |
| `--classpath` | 外部の呼び出しと未解決の呼び出しの分かれ方、ライブラリの型を受け手にした呼び出しの上書きへの広がり。そのため到達と機能の値も変わりうる（`analyze` だけ） |
| `--include-tests`・`--module`・`--exclude-module`・`--exclude` | 数えるファイルが変わり、全体総量から変わる（`analyze` だけ） |

値を変えないもの：`--format`・`--lang`（出力の形と言語だけ）、`--ruleset-version`（出力に記録するだけ）、`--verbose`（詳しいログを標準エラーに出すだけ。外部の呼び出しの数は、このログの `call graph: ... external calls` で見られます）、`--output-dir`。

## 10. 診断

`intermediate/diagnostics.jsonl` に、続けられる問題を 1 件 1 行で出します。`severity` は `WARNING`（結果に影響しうる）か `INFO`（知らせるだけ）です。

| `kind` | 重さ | 出るとき |
|---|---|---|
| `PARSE_FAILED` | WARNING | 構文を解析できなかった（そのファイルは UNPARSED） |
| `ENCODING_INVALID` | WARNING | UTF-8 として読めないバイトを U+FFFD に置き換えた（行数は変わらない） |
| `CALL_UNRESOLVED` | INFO（`NOT_IN_SOURCE`）・WARNING（ほか） | 未解決の呼び出し 1 件ごと。メッセージは `理由(詳しい情報): 式` の形 |
| `ENTRYPOINT_NOT_FOUND` | WARNING | エントリポイントの指定に当てはまるメソッドがない（標準エラーにも出る） |
| `EQUAL_SPLIT_FALLBACK` | INFO | `CALL_COUNT` で重みの合計が 0 のメソッドを等しく分けた |
| `MESSAGE_FALLBACK` | INFO | 英語の文言が欠けていて日本語を使った |
| `DUPLICATE_SIGNATURE` | WARNING | 型の FQCN かメソッドのシグネチャが重なったので、後のものを `<FQCN>@<ファイル>:<行>` で区別した（区別したメソッドはエントリポイントの指定に当てはまらない） |
| `SYMLINK_SKIPPED` | INFO | 対象ルートの外を指すか循環する記号リンクを辿らなかった |
| `EXCLUDED_BY_DEFAULT` | INFO | `.java` を含むディレクトリを既定の除外（`**/build/**`・`**/target/**`）で外した |
| `SINGLE_MODULE` | INFO | ビルド定義にモジュールがなく、ルート直下を 1 つのモジュールとして扱った |
| `MODULE_NOT_FOUND` | WARNING | ビルド定義に書かれたモジュールのディレクトリがないか、対象ルートの外を指す |
| `MODULE_DETECTION_INCOMPLETE` | WARNING | Gradle の settings に拾えない書き方があり、見つかったモジュールだけで続けた |
| `CLASSPATH_EMPTY_DIRECTORY` | WARNING | 依存 JAR の場所に指定したディレクトリに JAR が 1 つもない |
| `CLASSPATH_ENTRY_SKIPPED` | WARNING | 依存 JAR（ディレクトリの直下の記号リンクが外を指す、上限を超える、読めない）か、読めないクラスファイルを使わなかった |
| `CONTRIBUTION_IGNORED` | INFO | 差し込みの部品（`CallEdgeContributor`）が返した呼び出しを、ソースのメソッドでない・重なるなどの理由で捨てた |

`report.md` の見出しの下の「診断」は、`CALL_UNRESOLVED` と `PARSE_FAILED` の数です。終了コードの意味は [README の終了コード](../README.md#終了コード) にあります（総量の整合が NG なら 2）。

## 11. 既知の限界

詳しくは [README の既知の限界](../README.md#既知の限界) を見てください。値の読み方に特にかかわるのは次のものです。

- ツールはソースに書かれた呼び出しの式（と、try-with-resources が暗黙に呼ぶ `close()`）だけをたどります。フレームワークやライブラリからの呼び出し、リフレクションで呼ばれるメソッドは、起点に足すか基盤の規則にしない限り UNREACHED になります（[4](#4-枠ごとの読み方)）。
- 受け手の型が `Object` の呼び出しは、ソースの上書きへ広げません。
- enum 定数の本体の型から、enum の static の初期化への呼び出しはつなぎません。
- JDK の型は JDK 25 の API で解決します。
- メソッドの中で宣言した enum を含むファイルは解析できず、UNPARSED になります。

## 12. よくある質問

**Q. 呼んでいるはずのメソッドが UNREACHED なのはなぜ？**

多くは次のどれかです。

1. 呼び出しの式が未解決：`intermediate/unresolved.jsonl` で、そのメソッドを呼ぶはずの式（呼び出し元・行）を探します。あれば辺がないので届きません（[7.4](#74-未解決の呼び出しが値に与える影響)）。
2. 呼び出し元に届いていない：`callsites.jsonl` で `callee` がそのメソッドの行を探し、その `caller` が `reach.jsonl` に出ているかを見ます。
3. 呼び出しがソースにない：ライブラリからの呼び出し（`TreeMap` が呼ぶ `compareTo` など）、DI やテストからの呼び出し、`Object` の型を受け手にした呼び出し（[4](#4-枠ごとの読み方)）。

抽象メソッドの宣言と try-with-resources の `close()` は、0.1.4 から呼び出しがあれば届きます（[7.2](#72-上書きへの広げ方と-dispatchtargetcount)）。

**Q. デッドコードを消したら、機能の値が増えたのはなぜ？**

メソッド外の行（`import`・フィールド・閉じ括弧など）は、そのファイルのメソッドの行の行き先の比率で分けるからです（[3.5](#35-メソッド外の行の分け方)）。未到達のメソッドを消すと、そのファイルの比率が機能の側へ寄り、それまで UNREACHED に入っていたメソッド外の行の一部が機能へ移ります。[計算の例](#37-計算の例)では、`legacySum` を消すと A の code が 2.40 から 4.50 になります。サンプルの 0.1.2 → 0.1.3 でも、未到達のメソッドを消して機能の値が合わせて 93.26 行増えました（[サンプルの README](../samples/self-analysis/README.md)）。

**Q. クラス単位の基盤の規則を書いたのに、そのクラスの行が UNREACHED に残るのはなぜ？**

クラス単位の規則はメソッドの行にだけ当てはまり、メソッド外の行は比率で分けるからです。enum の定数やフィールドだけの型は、メソッドがないので UNREACHED に残ります。ファイル単位の規則（`file: "**/.../*.java"`）を使ってください（[6](#6-基盤コード定義の当てはめ)）。

**Q. 機能 A と B の両方で使う部品の行は、どちらに入るの？**

両方に分けます。`EQUAL_REACH` なら等しく、`CALL_COUNT` なら呼び出し回数の比で分けます。同じ行を二重に数えることはないので、機能の値の和に枠を足すと、いつも全体総量と一致します。

**Q. 起点を足したのに、`report --run-dir` で値が変わらない（またはエラーになる）のはなぜ？**

エントリポイント定義を変えるには到達解析のやり直しが要るので、`report` では変えられません。`analyze` を実行し直してください（[8.7](#87-report---run-dir-でやり直す)）。`analyze` でも値が変わらないときは、`ENTRYPOINT_NOT_FOUND` の警告（シグネチャの書き間違い、引数の型が FQCN でないなど）を確かめてください。

**Q. 表示の合計が全体総量と 0.01 違うのはなぜ？**

表示の値を小数第 2 位で丸めているからです。正確な分数では一致しており、整合の判定は OK のままです（[3.6](#36-正確な分数と表示の丸め)）。

**Q. `reachedMethodCount` が、機能の行に入ったメソッドの数より多いのはなぜ？**

基盤の規則に当てはまったメソッドも、届いていれば数えるからです（その行は PLATFORM に入ります）。
