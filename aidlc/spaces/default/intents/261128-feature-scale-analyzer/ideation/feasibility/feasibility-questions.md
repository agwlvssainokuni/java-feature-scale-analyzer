# Feasibility & Constraints — 質問

前提とする上流の成果物：`ideation/intent-capture/intent-statement.md`（課題・成功基準・初版の範囲）

各質問の (Recommended) は AI の推奨と、その理由です。

## Q1. [開発者] ツールを実行する環境

ツールをどこで実行しますか？対応する OS や、実行方法（手動か自動か）の前提が変わります。

A. 開発者のローカル PC（macOS / Windows / Linux）で手動実行する (Recommended：初版の利用者はご本人と社内チームで、報告の定期実行も不要なため)
B. CI（GitHub Actions など）の中で自動実行する
C. A と B の両方
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q2. [開発者] ツール自身のビルドツール

ツール自体を Maven と Gradle のどちらでビルドしますか？（解析の対象は Maven / Gradle の両方に対応します。ここで決めるのはツール自身のビルドです）

A. Maven (Recommended：設定が宣言的で読みやすく、単一の CLI ツールには十分なため)
B. Gradle（Kotlin DSL）
C. どちらでもよい（AI に任せる）
D. Not yet defined
X. Other (please specify)

[Answer]: B

## Q3. [アーキテクト] モジュールをまたぐ呼び出しの解決方法

呼び出し先のメソッドを正しく特定するには、型の情報が必要です。外部ライブラリ（Spring など）の型をどこまで解決しますか？

A. ソースコードだけで解析する。全モジュールのソースを参照先にし、外部ライブラリの型は「未解決」として記録する
B. 対象リポジトリを事前にビルドし、依存 JAR を読み込んで解決する
C. 基本は A。依存 JAR の場所を指定されたときだけ B のように使う (Recommended：ビルドできない環境でも動き、精度を上げたいときは JAR を渡せるため)
D. Not yet defined
X. Other (please specify)

[Answer]: C

## Q4. [アーキテクト] Java 25 の新しい構文が解析できない場合の扱い

AST 解析ライブラリ（JavaParser など）が Java 25 の新しい構文にまだ完全に対応していない可能性があります（実装前に確認が必要なリスクです）。解析できないファイルがあったとき、どうしますか？

A. 解析できなかったファイルは理由を記録して到達解析から外し、行数の計測（①）だけは独自の行分類で必ず行う (Recommended：総量の整合を崩さず、未解析分を透明に示せるため)
B. 解析できないファイルが1つでもあれば、ツール全体をエラーで止める
C. Java 25 対応がより確実な別のライブラリ（Spoon など）を最初から使う
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q5. [コンプライアンス] 解析対象コードの取り扱い

解析する社内コードや顧客のコードに、取り扱いの制約はありますか？

A. ローカルで完結させ、コードや結果を外部のサービスへ送らない (Recommended：社内・顧客のコードを扱う可能性があるため、最も安全な前提)
B. 特に制約はない
C. 解析結果（行数などの数値）は共有してよいが、ソースコードの断片は出力に含めない
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q6. [開発者] 利用できるオープンソースライブラリの制約

ツールに組み込むオープンソースライブラリ（AST 解析、JSON / YAML の読み書き、CLI 引数の処理など）に、ライセンスや社内承認の制約はありますか？

A. 特に制約はない
B. ライセンス（例：GPL 系は不可）の制約がある
C. 社内での事前承認が必要
D. Not yet defined
X. Other (please specify)

[Answer]: X. 本ツールはApache Licence 2。これと互換性のあるライセンスであること。

## Q7. [プロダクトオーナー] 期限と投入できる工数

初版をいつまでに使える状態にしたいですか？作り込みの深さを決める材料になります。

A. 特に期限はない
B. 1か月以内
C. 3か月以内
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- 実行環境：開発者のローカル PC（macOS / Windows / Linux）で手動実行する（Q1）
- ツール自身のビルド：Gradle（Kotlin DSL）（Q2）
- 型の解決：基本はソースコードだけで解析し、外部ライブラリの型は「未解決」として記録する。依存 JAR の場所が指定されたときだけ、それを使って解決する（Q3）
- 解析できないファイル：理由を記録して到達解析から外す。行数の計測（①）は独自の行分類で必ず行う（Q4）
- コードの取り扱い：ローカルで完結させ、コードや結果を外部のサービスへ送らない（Q5）
- ライセンス：本ツールは Apache License 2.0 で、組み込むライブラリはこれと互換性のあるライセンスであること（Q6）
- 期限：特になし（Q7）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
