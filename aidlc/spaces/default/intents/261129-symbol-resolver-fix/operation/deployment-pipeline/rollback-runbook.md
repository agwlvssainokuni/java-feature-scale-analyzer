# Rollback Runbook — 型の解決の不具合の修正（v0.1.1）

上流：`deployment-strategy.md`、`cd-config.md`、前の作業の `261129-guava-cve-fix/operation/deployment-pipeline/rollback-runbook.md`（同じ手順）、team.md の Deployment。

## 1. 公開の前に失敗したとき（下書きまで）

| 起きたこと | すること |
|---|---|
| verify で止まった（タグが main の上にない、版が違う） | 原因を直し、`git push --delete origin v0.1.1` と `git tag -d v0.1.1` でタグを消して、正しいコミットに付け直す |
| check・build で止まった | main を直し、CI が 3 OS で通ってから、タグを消して付け直す |
| draft で止まった | 原因を調べる。途中の下書きがあれば `gh release delete v0.1.1 --yes` で消し、直してからワークフローを再実行するか、タグを付け直す |
| 下書きの JAR の確かめが合わない | 下書きとタグを消し、原因を直してから付け直す |

公開していない `v0.1.1` のタグと下書きは、消して付け直してよい。`v0.1.0` のタグと下書きには触れない（Q2：B）。

## 2. 公開した後に問題が見つかったとき

- 公開した Release とタグは消さない。Release の本文に問題を書く。
- 利用者は一つ前の公開済みの版を使う（`v0.1.1` が最初に公開する版なら、前の版はない。本文で使わないよう知らせる）。
- 直しは新しいパッチの版（`0.1.2`）として出す。

## 3. 連絡

- 開発者はご本人お一人。問題は GitHub の Issues と、CI の失敗・Dependabot alerts のメールで知る。
