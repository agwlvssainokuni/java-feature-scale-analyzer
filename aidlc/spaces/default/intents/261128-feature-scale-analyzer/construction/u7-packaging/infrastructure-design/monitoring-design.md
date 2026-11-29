# Monitoring Design — u7-packaging（配布物の仕上げ）

上流の成果物：`construction/u7-packaging/nfr-design/security-design.md`、`construction/u7-packaging/infrastructure-design/infrastructure-specification.md`、`inception/requirements-analysis/requirements.md`（NFR5）、team.md の Deployment。

このツールは利用者の PC で動く CLI で、実行時にネットワークへ接続しません（NFR5）。そのため、動いているツールから利用の様子や誤りを集める仕組み（テレメトリ・遠隔のログ）は作りません。見張るのは、ビルドとリリースの流れだけです。

## 1. 見張るもの

| 対象 | 見方 | 気づいたときにすること |
|---|---|---|
| main の CI（`ci.yml`） | GitHub Actions の結果（3 OS）。失敗は GitHub の通知でご本人に届く | 直してから次の Unit・リリースへ進む（team.md：main は 3 OS で通る） |
| リリースのワークフロー（`release.yml`） | タグを push した後の結果。どのジョブで止まったか（verify・check・build・draft） | verify で止まればタグか版を直す（公開済みでないタグは消して付け直す）。check で止まれば main を直して新しいパッチの版で出す |
| 下書きの Release | 添付の JAR と `.sha256` があること、手元で `sha256sum -c` が通ること、`java -jar ... --version` の版 | 公開の前にご本人が確かめる |
| draft のジョブの途中の失敗 | `gh release create` が途中で止まり、添付の欠けた下書きが残る | ご本人が、その下書き（公開していないもの）を GitHub の画面か `gh release delete <タグ> --yes` で消してから、ワークフローを再実行する（Actions の「Re-run failed jobs」）。下書きが残ったままだと、同じタグの確かめ（NFR6.10）で止まる。公開済みの Release は消さない |
| 利用者からの知らせ | GitHub の Issues | 再現できる入力（解析対象を外へ出さない形で）を書いてもらう。修正はパッチの版 |

## 2. 動いているツールの中で見えるもの（利用者の PC）

- 実行の結果は、出力先の実行のディレクトリ（report.md・reconciliation.json・intermediate/diagnostics.jsonl）と、終了コード（0・1・2・3）に残る（u1〜u5）。利用者が問題を知らせるときの手がかりになる。
- 詳しいログは `--verbose` のときだけ標準エラーに出す（u1）。ファイルにも遠隔にも送らない。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR6.6・NFR6.8 | 1（CI とリリースのワークフローの結果、下書きの確かめ） |
| NFR6.10 | 1（公開済みのタグを使い回さない直し方） |
