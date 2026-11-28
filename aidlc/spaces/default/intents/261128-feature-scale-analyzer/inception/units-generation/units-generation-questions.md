# Units Generation — 質問

前提とする成果物：`inception/domain-design/components.md`（13 部品）、`inception/domain-design/decisions.md`（ADR-001〜ADR-008）、`inception/requirements-analysis/requirements.md`。

ここでは、部品を実装の単位（Unit）にまとめ、Unit どうしの依存関係を決めます。作る順番そのものは次の Delivery Planning で決めます。

すでに決まっていること（質問にしていません）：
- 配布は1つの実行可能 JAR です（team-practices.md）。Unit は別々に配置するものではなく、同じ JAR に入る部分です。
- 最初に、端から端まで通る細い一本（walking skeleton）を作ります（team-practices.md）。最初の Unit は、小さなフィクスチャ1つを入力に ①→②→③ を通して md を出力するところまでを、最小の実装で通します。

各質問の (Recommended) は AI の推奨と、その理由です。

## Q1. [アーキテクト] Unit の分け方

最初の細い一本の後を、どう Unit に分けますか？

A. 最初の細い一本（全部品を最小で通す）＋ 段階ごとに深める Unit：規模計測①の完成、到達解析②の完成、入力（定義ファイル・モジュール検出・設定）の完成、按分と出力③の完成（report コマンドを含む）、エントリポイント候補の抽出、配布物の仕上げ。合計 7 Unit (Recommended：スコープ定義のバックログ B-01〜B-07 と一致し、各 Unit を部品のまとまりごとに単独でテストできるため)
B. 部品ごとに1 Unit（13 Unit）
C. 粗く3 Unit（最初の細い一本、解析の完成、按分と出力の完成）
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q2. [アーキテクト] 依存のない Unit どうしの並行

最初の細い一本の後、互いに依存しない Unit（たとえば規模計測①の完成と到達解析②の完成と入力の完成）は、同時に作ってもよい形にしておきますか？

A. 同時に作れる形にする。依存はコードやテストが本当に必要とするものだけにする (Recommended：依存関係が実態どおりになり、実際に並行するかは後で選べるため)
B. すべて1列に並べる（前の Unit が終わらないと次に進めない依存を付ける）
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q3. [リリースエンジニア] ビルドと CI の置き場所

Gradle のビルド設定（Spotless・Error Prone・JaCoCo）と GitHub Actions の 3 OS の CI を、どの Unit で作りますか？（`main` に取り込むコミットは 3 OS の CI を通すこと、と決めています）

A. ビルド設定と CI は最初の細い一本に含める。実行可能 JAR の作成、LICENSE / NOTICE の同梱、リリースの手順は、最後の配布物の Unit で作る (Recommended：最初のコミットから CI で 3 OS を確かめられ、チームの決まりを最初から守れるため)
B. ビルド設定・CI・配布物を、すべて最後の配布物の Unit で作る
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Unit の分け方：7 Unit。u1 最初の細い一本（全部品を最小で通す）、u2 規模計測①の完成、u3 到達解析②の完成、u4 入力の完成（定義ファイル・モジュール検出・設定）、u5 按分と出力③の完成（report コマンドを含む）、u6 エントリポイント候補の抽出、u7 配布物の仕上げ（Q1）
- 依存：コードやテストが本当に必要とするものだけにし、互いに依存しない Unit は同時に作れる形にする（Q2）
- ビルドと CI：Gradle のビルド設定（Spotless・Error Prone・JaCoCo）と GitHub Actions の 3 OS の CI は u1 に含め、実行可能 JAR・LICENSE / NOTICE・リリースの手順は u7 で作る（Q3）
- 配布は1つの実行可能 JAR で、Unit は同じ JAR に入る部分（決定済み）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
