# Rough Mockups — 質問

前提とする上流の成果物：`ideation/intent-capture/intent-statement.md`、`ideation/scope-definition/scope-document.md`、`ideation/scope-definition/intent-backlog.md`。

このツールは画面を持たない CLI ツールです。そのため、ここでは画面のワイヤーフレームではなく、コマンドの使い方・実行中の表示・Markdown レポートの見え方、およびツールと周りのやり取り（システムの関係図）を大まかに描きます。

各質問の (Recommended) は AI の推奨と、その理由です。

## Q1. [プロダクトオーナー] コマンドの形

ツールの使い方（コマンドの形）はどれがよいですか？

A. 用途ごとのサブコマンドに分ける（例：解析して出力する `analyze`、エントリポイント候補のひな形を出す `suggest-entrypoints`、保存済みの中間データから按分と出力をやり直す `report`） (Recommended：候補の抽出や、ルールを変えた再計算を、解析とは別に実行できるため)
B. 1つのコマンドに、オプションで機能を切り替える
C. AI に任せる
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q2. [プロダクトオーナー] 実行中と実行後の表示

ツールを実行している間と終わったときに、画面（ターミナル）に何を出しますか？

A. 段階ごとの進み具合（①→②→③）と、最後に要約（総量の整合の結果、未解決・解析できなかった件数、出力先）を出す (Recommended：10分かかる解析でも進み具合が分かり、結果の信頼度をすぐ確かめられるため)
B. 何も出さず、出力ファイルだけを作る
C. 詳しいログを常に出す
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q3. [プロダクトオーナー] Markdown レポートの言語

Markdown の要約レポートは、どの言語で書きますか？（csv・jsonl の項目名は、プログラムで扱いやすい英語にします）

A. 日本語 (Recommended：読み手はご本人と社内チーム・PM で、根拠として社内や顧客にも見せるため)
B. 英語
C. 実行時に日本語と英語を選べる
D. Not yet defined
X. Other (please specify)

[Answer]: C

## Q4. [開発者] 総量の整合が崩れたときの扱い

万一「各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量」が成り立たなかったとき、どうしますか？

A. 結果は出力したうえで、エラーとして終了し（終了コードを 0 以外にする）、要約とレポートで不一致を明示する (Recommended：数字を根拠として使うため、整合しない結果が気づかれずに使われるのを防げるため)
B. 警告を出すだけで、通常どおり終了する
C. 結果を出力せずに止める
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q5. [開発者] 設定の渡し方

出力先・出力形式・按分方式・除外の指定などは、どう渡しますか？

A. コマンドの引数と設定ファイル（YAML）の両方で渡せる。両方にあれば引数が優先する (Recommended：仕様書に両方が挙がっており、毎回同じ設定はファイルに書いて再実行しやすいため)
B. コマンドの引数だけ
C. 設定ファイルだけ
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- コマンドの形：用途ごとのサブコマンドに分ける（解析して出力する `analyze`、エントリポイント候補のひな形を出す `suggest-entrypoints`、保存済みの中間データから按分と出力をやり直す `report`）（Q1）
- 表示：実行中は段階ごとの進み具合（①→②→③）を出し、最後に要約（総量の整合の結果、未解決・解析できなかった件数、出力先）を出す（Q2）
- Markdown レポートの言語：実行時に日本語と英語を選べる。csv・jsonl の項目名は英語（Q3）
- 総量の整合が崩れたとき：結果は出力したうえでエラー終了し（終了コードを 0 以外にする）、要約とレポートで不一致を明示する（Q4）
- 設定の渡し方：コマンドの引数と設定ファイル（YAML）の両方で渡せる。両方にあれば引数が優先（Q5）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
