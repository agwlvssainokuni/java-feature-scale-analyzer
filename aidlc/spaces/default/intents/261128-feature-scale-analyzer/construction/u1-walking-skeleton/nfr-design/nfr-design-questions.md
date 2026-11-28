# NFR Design の質問 — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-requirements/` の6文書（NFR5.1〜NFR5.11・NFR7.1〜NFR7.11・NFR8.1〜NFR8.4）と、そのレビューの指摘、`construction/u1-walking-skeleton/functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`。

技術はすでに決まっています（`tech-stack-decisions.md`）。ここでは、要件を満たすやり方のうち、ご本人の判断が要る2点だけを聞きます。ほかの細部（終了コードのつなぎ方、Jackson の版のそろえ方、Windows で記号リンクを作れないときのテストの扱いなど）は、設計の文書に決めた内容と理由を書きます。

## Q1. [品質] 同梱するライブラリがネットワークに接続しないことを、どう確かめるか

NFR Requirements のレビューで、「ArchUnit で確かめるのは自分たちのコード（`cherry.fsa`）だけで、Spring Boot・Logback・Jackson・JavaParser などの同梱するライブラリが外へ接続しても気づけない」と指摘されました。ライブラリの中には、使い方によって接続する機能（Logback の遠隔へのログ送信など）を持つものがあります。

A. 同梱するライブラリを「許可した一覧」で固定する。Gradle の依存のロックで、実行時に同梱するライブラリと版を固定し、一覧にないものが入ったらビルドを失敗させる。一覧に足すときは、ライセンスとネットワークを使う機能の有無を確かめて記録する。あわせて、接続しうる機能（遠隔へのログ送信など）を設定で使わないことを決める (Recommended：ライブラリの中身を毎回調べるのは現実的でなく、「入れるときに確かめ、確かめていないものは入らない」仕組みにすれば漏れを防げるため。ライセンスの確認（project.md の Mandated）も同じ一覧で行える)
B. A に加えて、end-to-end のテストで、ツールを別のプロセスで起動し、外への接続がすべて失敗するように設定した状態でも正常に終わることを確かめる
C. 自分たちのコードの ArchUnit のテストだけにする（ライブラリはレビューで確かめる）
X. Other (please specify)

[Answer]: A

## Q2. [運用] `--verbose` の詳しいログの出し先

`--verbose` を付けたときだけ、詳しいログをターミナルに出す決まりです（NFR5.10）。標準出力には、進み具合と要約を決まった形で出します（NFR5.8）。

A. 詳しいログは標準エラーに出す。標準出力は `--verbose` の有無にかかわらず、進み具合と要約だけにする (Recommended：標準出力の形が変わらないため、スクリプトで要約を読む使い方や、end-to-end のテストの比べ方が `--verbose` に左右されないため)
B. 詳しいログも標準出力に、進み具合や要約と混ぜて出す
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Q1：同梱するライブラリは「許可した一覧」で固定する。Gradle の依存のロックで実行時の依存と版を固定し、一覧にないものが入ったらビルドを失敗させる。一覧に足すときはライセンスとネットワークを使う機能の有無を確かめて記録し、接続しうる機能は設定で使わない
- Q2：`--verbose` の詳しいログは標準エラーに出し、標準出力は常に進み具合と要約だけにする

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
