# Discovered Rules — 機能別コード規模計測ツール（Feature Scale Analyzer）

> ご本人が明言した、守らなければならない制約だけを載せています（constraint-register.md の C-10・C-11、feasibility-questions.md の Q5・Q6、practices-discovery-questions.md の Q8）。コミットメッセージを日本語で書くルールは `project.md` に記録済みのため、ここには載せていません。

## Mandated

- ALWAYS 本ツールは Apache License 2.0 のもとで公開・配布する。
- ALWAYS 配布物に含めるライブラリは Apache License 2.0 と互換性のあるライセンスのものだけを選び、採用前にライセンスを確認する（配布物に含まれないビルド時だけの道具は対象外）。

## Forbidden

- NEVER 解析対象のコードや解析結果を外部のサービスへ送らない（解析はローカルで完結させ、実行時にネットワークへ接続する機能を持たない）。
