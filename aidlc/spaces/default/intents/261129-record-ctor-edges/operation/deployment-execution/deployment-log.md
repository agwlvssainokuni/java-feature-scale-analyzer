# Deployment Log — record のコンストラクタの辺の修正（v0.1.2）

上流：`deployment-execution-questions.md`（Q1：C）、`operation/deployment-pipeline/cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`。

日：2026-11-29。

| 時点 | したこと | 結果 |
|---|---|---|
| 1 | 手元の `main`（記録のコミットを含む）を push | `origin/main` = `d787f4b` |
| 2 | `d787f4b` の CI を確かめる（run 46248036890） | success：check の ubuntu-24.04・macos-15・windows-2025、dependency-submission |
| 3 | `v0.1.2` のタグ | **付けていない**（ご本人の判断、Q1：C「いまは付けない」） |

- release.yml は動かしていない。Releases の下書きも作っていない。公開済みの版は `v0.1.1`（Latest）と `v0.1.0` のまま。
- `main` の `d787f4b` は 0.1.2 の版で、3 OS の CI が通っている。タグを付けるときは、`cd-config.md` の手順（タグの push → release.yml の 4 つのジョブ → 下書きの確かめ → 本文 → ご本人が公開）で行う。`main` がこの後に進んでいれば、そのときの最新のコミットで CI を確かめてから付ける。
