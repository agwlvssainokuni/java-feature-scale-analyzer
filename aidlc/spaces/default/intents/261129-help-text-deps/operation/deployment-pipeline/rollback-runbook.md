# Rollback Runbook — report --help の説明の修正と依存の更新（v0.1.5）

上流：`deployment-strategy.md`、`cd-config.md`、team.md の Deployment。

## 1. push の後に CI が失敗したとき（この作業）

| 起きたこと | すること |
|---|---|
| ある OS で `./gradlew check` が失敗した | PR #3・#4 は閉じない（FR7.2）。原因を調べ、`main` で直すコミットを足して push し、3 OS で通ってから閉じる。履歴を書き換える操作（force push）はしない |
| 依存の更新が原因と分かった | `gradle/libs.versions.toml` の版を 0.1.4 の版（guava 33.7.2-jre・commons-lang3 3.21.0）に戻すコミットを作り、`./gradlew dependencies --write-locks` で lockfile を作り直し、許可した一覧と NOTICE（`./gradlew generateNotice` の出力）も同じコミットで戻す。PR は開いたままにする |

## 2. あとでリリースするとき、公開の前に失敗したとき（下書きまで）

| 起きたこと | すること |
|---|---|
| verify で止まった（タグが main の上にない、版が違う） | 原因を直し、`git push --delete origin v0.1.5` と `git tag -d v0.1.5` でタグを消して、正しいコミットに付け直す |
| check・build で止まった | main を直し、CI が 3 OS で通ってから、タグを消して付け直す |
| draft で止まった | 途中の下書きがあれば `gh release delete v0.1.5 --yes` で消し、直してからワークフローを再実行するか、タグを付け直す |
| 下書きの JAR の確かめが合わない | 下書きとタグを消し、原因を直してから付け直す |

公開していない `v0.1.5` のタグと下書きは、消して付け直してかまわない。公開済みの版（`v0.1.4` 以前）には触れない。

## 3. 公開した後に問題が見つかったとき

- 公開した Release とタグは消さない。Release の本文に問題を書く。
- 利用者は一つ前の公開済みの版（`v0.1.4`）を使う。解析の結果は 0.1.4 と同じなので、戻しても数値は変わらない。
- 直しは新しいパッチの版（`0.1.6`）として出す。

## 4. 連絡

- 開発者はご本人お一人。問題は GitHub の Issues と、CI の失敗・Dependabot alerts のメールで知る。
