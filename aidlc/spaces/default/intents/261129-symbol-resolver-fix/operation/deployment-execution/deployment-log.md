# Deployment Log — 型の解決の不具合の修正（v0.1.1）

上流：`deployment-execution-questions.md`（Q1：A）、`operation/deployment-pipeline/cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`。

日：2026-11-29。行った人：AI（タグの push・確かめ・本文。Q1：A）。公開：まだ（ご本人が行う）。

| 時点 | したこと | 結果 |
|---|---|---|
| 1 | 手元の `main`（記録のコミットを含む）を push | `origin/main` = `c96be3a` |
| 2 | `c96be3a` の CI を確かめる（run 46239722020） | success：check の ubuntu-24.04・macos-15・windows-2025、dependency-submission |
| 3 | `git tag v0.1.1 c96be3a`、`git push origin v0.1.1` | タグ `v0.1.1` |
| 4 | release.yml の実行を確かめる（run 46239962489） | success：verify・check（3 OS）・build・draft |
| 5 | 下書きの Release を確かめる | `isDraft: true`、タグ `v0.1.1`、添付 `feature-scale-analyzer-0.1.1.jar`（19,638,487 バイト）と `.sha256`（99 バイト） |
| 6 | 下書きの本文を書く（`gh release edit v0.1.1 --notes-file … --draft=true`） | 日本語と英語。直した不具合・0.1.0 との比較（自己計測と公開 OSS）・そのほかの変更・インストールと SHA-256 の確かめ方・ライセンス。下書きのまま |

- 気づいたこと：`v0.1.0` は 2026-11-29T06:26:47Z にすでに公開されていた（Releases の Latest。型の解決の不具合が見つかる前に、ご本人が公開したもの）。そのため `v0.1.1` の本文の最初に「0.1.0 をお使いの方は、この版に入れ替えてください」と書いた。`v0.1.0` の Release とタグには触れていない（Q2：B）。
- 戻し方の手順（`rollback-runbook.md`）は使わなかった（失敗なし）。データベースの移行：なし。
- 次にすること（ご本人）：`v0.1.1` の下書きの本文を確かめて公開する。公開すると `v0.1.1` が Latest になる。
