# Delivery Planning — 質問

前提とする成果物：`inception/units-generation/unit-of-work.md`・`unit-of-work-dependency.md`（7 Unit と依存関係）、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`、`inception/practices-discovery/team-practices.md`。

ここでは、Unit をどの順番で作るかを決めます。作る単位を **Bolt**（ボルト。作業の一部を1回作り切り、動くものができるまでの1つの区切り）と呼びます。

依存関係から決まっていること：u1 が最初です。u2 と u4 は u1 の後に作れます。u3 は u2 と u4 の後、u6 は u2 と u4 の後、u5 は u2・u3・u4 の後、u7 は u5 と u6 の後です。最初の u1 は、端から端まで通る細い一本（walking skeleton。全体を最後まで通して動く最小の版）です（team-practices.md）。

各質問の (Recommended) は AI の推奨と、その理由です。

## Q1. [デリバリー] u1 の後に何から作るか

u1 の後の順番を、どの考え方で決めますか？

A. リスクの高いものから：u2（Java 25 の構文解析）→ u4（入力）→ u3（型の解決と到達。最も不確実）→ u5（按分と出力）→ u6（候補の抽出）→ u7（配布物） (Recommended：AST 解析と型の解決という最大の不確実さ（raid-log.md R-01・R-02）を早く確かめ、価値の小さい u6（Should）を後に回せるため)
B. 価値の高いものから：u2 → u4 → u3 → u5 → u7 を先に終え、u6 は最後
C. 点数で決める（WSJF：価値・急ぎ度・リスクの減り方を大きさで割った点数。高い順に作る）
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q2. [デリバリー] 1つの Bolt の大きさ

1つの Bolt に、いくつの Unit を入れますか？

A. 1つの Bolt に1つの Unit（7 Bolt） (Recommended：区切りごとに確認でき、問題が小さいうちに見つかるため)
B. 関係する Unit をまとめる（例：u2 と u4、u5 と u6 と u7）
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q3. [デリバリー] Bolt を同時に作るか

依存のない Bolt（u1 の後の u2 と u4 など）を、同時に作りますか？

A. 1つずつ順番に作る（1つの Unit の設計からコードまでを終えてから次へ） (Recommended：開発者がご本人お一人で、確認も1つずつのほうが楽なため。後から並行に切り替えられる)
B. 依存のない Bolt は同時に作る（Unit ごとに別の作業用コピーで作り、`main` に取り込む）
C. Not yet defined
X. Other (please specify)

[Answer]: A

## Q4. [リリースエンジニア] 外部に頼るもの：GitHub のリポジトリ

3 つの OS の CI（GitHub Actions）は、u1 から使います。そのための GitHub のリポジトリはありますか？（ご自身の環境の事実なので推奨はありません）

A. すでにある（このリポジトリを push 済み、または push できる）
B. u1 の着手前に作る
C. GitHub は使わない（CI はあとで決める）
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q5. [デリバリー] 一番の心配

この開発で一番心配なのは何ですか？早めに手当てします。（select all that apply）

A. Java 25 の構文を AST 解析ライブラリが読めるか（R-01）
B. 呼び出し先の解決の精度（インターフェース・DI・外部ライブラリ。R-02）
C. 約10万行を10分で解析できるか（NFR1）
D. cloc との一致（NFR2）
X. Other (please specify)

[Answer]: A, B

## Consolidated Summary Confirmation

- 作る順番：u1（最初の細い一本）の後は、リスクの高いものから。u2 → u4 → u3 → u5 → u6 → u7（Q1）
- Bolt の大きさ：1つの Bolt に1つの Unit。全部で 7 Bolt（Q2）
- 並行：1つずつ順番に作る。1つの Unit の設計からコードまでを終えてから次へ（Q3）
- GitHub のリポジトリ：すでにある。u1 から 3 OS の CI を使う（Q4）
- 一番の心配：Java 25 の構文解析（R-01）と、呼び出し先の解決の精度（R-02）。u1 の着手前に AST 解析ライブラリを選定し、u1 で Java 25 の構文を、u3 で解決の精度を早めに確かめる（Q5）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
