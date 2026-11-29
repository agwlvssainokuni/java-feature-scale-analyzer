# Rollback Runbook — 暗黙の close() と抽象メソッドの宣言の修正（v0.1.4）

上流：`deployment-strategy.md`、`cd-config.md`、前の作業の `261129-enum-ctor-cleanup/operation/deployment-pipeline/rollback-runbook.md`（同じ手順）、team.md の Deployment。

この作業ではタグを付けません（Q1：C）。次の手順は、あとで `v0.1.4` を出すときに使います。

## 1. 公開の前に失敗したとき（下書きまで）

| 起きたこと | すること |
|---|---|
| verify で止まった（タグが main の上にない、版が違う） | 原因を直し、`git push --delete origin v0.1.4` と `git tag -d v0.1.4` でタグを消して、正しいコミットに付け直す |
| check・build で止まった | main を直し、CI が 3 OS で通ってから、タグを消して付け直す |
| draft で止まった | 原因を調べる。途中の下書きがあれば `gh release delete v0.1.4 --yes` で消し、直してからワークフローを再実行するか、タグを付け直す |
| 下書きの JAR の確かめが合わない | 下書きとタグを消し、原因を直してから付け直す |

公開していない `v0.1.4` のタグと下書きは、消して付け直してかまいません。`v0.1.3`（下書き）・`v0.1.2`・`v0.1.1`・`v0.1.0` には触れません。

## 2. 公開した後に問題が見つかったとき

- 公開した Release とタグは消さない。Release の本文に問題を書く。
- 利用者は一つ前の公開済みの版（`v0.1.2`）を使う。
- 直しは新しいパッチの版（`0.1.5`）として出す。

## 3. 連絡

- 開発者はご本人お一人。問題は GitHub の Issues と、CI の失敗・Dependabot alerts のメールで知る。
