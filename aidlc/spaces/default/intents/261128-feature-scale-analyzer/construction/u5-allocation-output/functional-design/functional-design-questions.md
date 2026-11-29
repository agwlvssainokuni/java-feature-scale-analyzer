# Functional Design の質問 — u5-allocation-output（按分と出力③の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U5 の範囲：FR4.1〜FR4.9・FR5.1〜FR5.6・FR7.1・FR7.2）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR4・FR5・FR7）、`inception/domain-design/components.md`（AllocationEngine・RunStore・ReportWriter・Messages・Cli、ADR-003・ADR-005）、`inception/contract-design/contract-summary.md`（C1・C5・C7・E1・E5・E6）。u1 で作った最小版（EQUAL_REACH、md の2節、日本語だけ、analyze だけ）を土台に仕上げます。

要件と契約で決まっていること（按分の2方式と重み、メソッド外の比率、4つの枠、分数での整合、丸めと注記、内訳の3区分、終了コード、report の再計算、中間データの項目、md の6節、日英の切り替え）は聞き直しません。要件だけでは決められない点を聞きます。

## Q1. [開発] 基盤コードのメソッドから先の呼び出し先の扱い（FR4.1）

FR4.1 は「基盤コード定義に当てはまるファイル・クラス・メソッドの行は PLATFORM 枠に入れる」としています。基盤のメソッド（例：`OrderUtil.format`）が呼ぶ、基盤に当てはまらないメソッドの扱いです。

A. 到達はそのまま（u3 の結果を変えない）で、基盤に当てはまったメソッドの行だけを PLATFORM 枠にする。基盤のメソッドから先の呼び出し先は、到達した機能へふつうに按分する (Recommended：どの行が基盤になるかが定義だけで決まり、利用者が予想しやすいため。先の呼び出し先も基盤にしたければ、その定義を足せばよい)
B. 基盤のメソッドからしか到達しないメソッドも PLATFORM 枠にする（到達をたどり直す）
C. 基盤のメソッドを到達の途中で止める（その先は、ほかの経路で到達しなければ未到達）
X. Other (please specify)

[Answer]: A

## Q2. [開発] 出力に含める按分の明細（FR5.2・FR5.4、「根拠を求める側」）

A. 集計（機能別・枠別）に加えて、メソッドとファイルのメソッド外ごとに「どの機能・枠へ何行（分数と丸めた値）入ったか」の明細を出す。jsonl は `result/allocations.jsonl`、json は `report.json` の中、csv は `allocations.csv` として、集計の `features.csv`・`buckets.csv` とは別のファイルにする (Recommended：数字の根拠を1行ずつ確かめられ、表計算で絞り込める。集計のファイルは小さいまま保てるため)
B. 集計（機能別・枠別）だけを出す（明細は中間データから利用者が組み立てる）
C. 明細は jsonl と json にだけ出し、csv は集計だけにする
X. Other (please specify)

[Answer]: A

## Q3. [開発] Markdown レポートの「要確認」の一覧の長さ（FR5.5）

未解決の呼び出しは、大きなリポジトリでは数千件になることがあります。

A. 理由ごとの件数を全部出し、一覧は理由ごとに最初の 50 件（ファイル・行の順）までにして「ほかに N 件。すべては unresolved の jsonl / csv を見てください」と書く。解析不可のファイルは全件を出す (Recommended：レポートが読める長さに収まり、全件は機械で扱える形式で確かめられるため。解析不可のファイルは数が少なく、1件ずつ直す対象なので全件を出す)
B. 未解決の呼び出しも解析不可のファイルも全件を出す
C. 件数だけを出し、一覧は出さない
X. Other (please specify)

[Answer]: A

## Q4. [セキュリティ] csv を表計算ソフトで開いたときの式の実行を防ぐか（FR5.4）

値が `=`・`+`・`-`・`@` で始まると、表計算ソフトが式として実行することがあります（u4 から申し送った点）。この csv の値は、シグネチャ・パス・機能 ID・説明（解析対象のソースから来た値）です。

A. 文字列の値がこれらの文字かタブ・CR で始まるときだけ、先頭に `'` を付けて出す（数値の列には付けない）。付けたことは csv の説明（レポートの算出方法の節）に書く (Recommended：信頼できないソースから来た値で、利用者の PC の表計算ソフトが式を動かすのを防げる。ふつうのシグネチャやパスはこれらの文字で始まらないので、値が変わることはほとんどない)
B. 何もしない（値をそのまま出す）
C. すべての文字列の値の先頭に `'` を付ける
X. Other (please specify)

[Answer]: A
