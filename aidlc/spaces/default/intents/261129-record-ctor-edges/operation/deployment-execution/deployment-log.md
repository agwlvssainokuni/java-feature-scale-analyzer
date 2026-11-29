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

## 後日のタグ付け（ご本人の依頼、2026-11-29、message caea1e29）

ご本人が `main` を push した後、「v0.1.2 のタグを付けて」の依頼で行った。

| 時点 | したこと | 結果 |
|---|---|---|
| 4 | `origin/main` = `4d16f70` の CI を確かめる（run 46248464844） | success：check の 3 OS、dependency-submission。`printVersion` は `0.1.2` |
| 5 | `git tag v0.1.2 4d16f70`、`git push origin v0.1.2` | タグ `v0.1.2` |
| 6 | release.yml の実行を確かめる（run 46248783496） | success：verify・check（3 OS）・build・draft |
| 7 | 下書きの Release を確かめる | `isDraft: true`、添付 `feature-scale-analyzer-0.1.2.jar`（19,639,879 バイト）と `.sha256`（99 バイト）。`sha256sum -c` が OK（`dd20959e799e75b09e664eb4b5873d558347143511f3c665db26bf40b4e8d920`）、`--version` が `fsa 0.1.2`、`BOOT-INF/lib` の guava は 33.7.2-jre、commons-lang3 はない |
| 8 | 下書きの本文を書く（`gh release edit v0.1.2 --notes-file … --draft=true`） | 日本語と英語。直した不具合・0.1.1 との比較・インストールと SHA-256 の確かめ方・ライセンス。下書きのまま |

- 次にすること（ご本人）：`v0.1.2` の下書きの本文を確かめて公開する。公開すると `v0.1.2` が Latest になる。
