# Deployment Log — report --help の説明の修正と依存の更新（v0.1.5）

上流：`operation/deployment-pipeline/cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`、`deployment-execution-questions.md`。

Deployment Pipeline の Q1（C）どおり、タグは付けず、release.yml は動かしていない。この段階で行ったのは、push、3 OS の CI の確かめ、PR #3・#4 の扱い（要件の FR7）である。

| 時刻（UTC、2026-11-30） | 出来事 | 結果 |
|---|---|---|
| 14:06 | 1 回目の push（`eeabe9b..6ca094f`） | — |
| 14:08 | Dependabot が PR #3・#4 を自動で閉じた（「依存がもう新しいため不要」） | PR #3・#4 は CLOSED |
| 14:06〜14:09 | CI run 46435331893（`6ca094f`） | 失敗：check（windows-2025）だけ。ubuntu・macos・dependency-submission は成功 |
| — | 原因の調べと判断 | 回帰のテストが、Windows で色付けの制御文字の入ったヘルプの出力から行を見つけられなかった。ご本人の判断で Code Generation に戻って直した（Step 13、コミット `340e469`）。Build and Test・Deployment Pipeline をもう一度通した |
| 14:36 | 2 回目の push（`6ca094f..027de12`） | — |
| 14:36〜14:39 | CI run 46440839483（`027de12`） | 成功：check（ubuntu-24.04・macos-15・windows-2025）と dependency-submission がすべて成功 |
| — | PR #3・#4 にコメント | 取り込んだコミット（`7d80485`・`860b085`）と、CI の成功（run 46440839483）を書いた。どちらも閉じたまま |

## 追記：v0.1.5 のリリース（この作業の承認の後）

Deployment Execution の承認（`d1e5d6d`）の後に、ご本人の指示（「v0.1.5 のタグを付けてリリース」）で、Deployment Pipeline の Q1 の C を改めてリリースした。手順は `cd-config.md` の「あとでリリースするとき」のとおり。

| 時刻（UTC、2026-11-30） | 出来事 | 結果 |
|---|---|---|
| 14:40 | タグ `v0.1.5` を `d1e5d6d` に付けて push（`main` の 3 OS の CI は run 46440839483 で成功済み） | — |
| 14:44〜14:48 | release.yml の run 46442247947 | 成功：verify・check（ubuntu-24.04・macos-15・windows-2025）・build・draft がすべて成功 |
| 14:48〜14:49 | 下書きの確かめ（`smoke-test-results.md` の追記） | SHA-256・`--version`・`report --help`・同梱の guava がすべて期待どおり |
| 14:49 | 日英のリリースノートを付けて公開 | v0.1.5 が Latest。Assets は `feature-scale-analyzer-0.1.5.jar` と `.sha256` |

- 公開先：https://github.com/agwlvssainokuni/java-feature-scale-analyzer/releases/tag/v0.1.5
- 公開したリリースノート（日英）：`release-notes-v0.1.5.md`
- 戻し方：`rollback-runbook.md` のとおり、利用者は 0.1.4 の JAR を使えば戻せる。公開済みのタグと版の番号は使い回さない。

## 要件 FR7 との関係

- FR7.1（CI が通った後に、取り込んだコミットを示すコメントを付けて閉じる）：PR は、1 回目の push の直後に Dependabot が自動で閉じた。CI が通る前に閉じた点は要件の順番と違う。ただしこれはこちらの操作ではなく、Dependabot の決まった振る舞い（取り込まれた更新の PR を閉じる）による。CI が通った後に、要件どおりのコメントを付けた。
- FR7.2（CI が失敗したら閉じない）：こちらからは閉じていない。1 回目の CI の失敗の間は、`main` で直すことを優先した。

## 環境・データ

- データベースの移行：ない。依存するサービス：ない。配布の時間帯：決まりはない。AWS：使わない。
- Dependabot の開いている警告：0 件（2 回目の push の後）。
