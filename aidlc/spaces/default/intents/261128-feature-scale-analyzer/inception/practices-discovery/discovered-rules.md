# Discovered Rules — 機能別コード規模計測ツール（Feature Scale Analyzer）

> 下書き（インタビュー前）：ご本人が Feasibility で明言した、守らなければならない制約だけを載せています（constraint-register.md の C-10・C-11、feasibility-questions.md の Q5・Q6）。コミットメッセージを日本語で書くルールは `project.md` に記録済みのため、ここには載せていません。

## Mandated

- ALWAYS 本ツールは Apache License 2.0 のもとで公開・配布する。
- ALWAYS 本ツールに組み込んで配布するライブラリは、Apache License 2.0 と互換性のあるライセンスのものだけを選び、採用前にライセンスを確認する（GPL 系など互換性のないものは使わない）。

## Forbidden

- NEVER 解析対象のコードや解析結果を外部のサービスへ送らない（解析はローカルで完結させ、実行時にネットワークへ接続する機能を持たない）。
