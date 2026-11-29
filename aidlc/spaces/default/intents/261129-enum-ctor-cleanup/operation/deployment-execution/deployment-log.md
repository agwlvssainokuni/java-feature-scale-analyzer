# Deployment Log — enum の this(...) の修正と互換のコードの片づけ（v0.1.3）

上流：`deployment-execution-questions.md`、`operation/deployment-pipeline/deployment-pipeline-questions.md`（Q1：C）、`cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`。

日：2026-11-29。

| 時点 | したこと | 結果 |
|---|---|---|
| 1 | 版 0.1.3 のコードと記録を含む `main` を push（Build and Test、ご本人の判断「AI が push する」、message 41c19f3d） | `origin/main` = `3fb055f` |
| 2 | `3fb055f` の CI を確かめる（run 46255543483） | success：check の ubuntu-24.04・macos-15・windows-2025、dependency-submission |
| 3 | `v0.1.3` のタグ | **付けていない**（ご本人の判断、Deployment Pipeline の Q1：C） |

- release.yml は動かしていません。Releases の下書きも作っていません。公開済みの版は `v0.1.2`（Latest）・`v0.1.1`・`v0.1.0` のままです。
- `main` の `3fb055f` は版 0.1.3 で、3 OS の CI が通っています。その後のコミットは、AI-DLC の記録（`aidlc/` の下）だけです。
- タグを付けるときは、`cd-config.md` の手順（タグの push → release.yml の 4 つのジョブ → 下書きの確かめ → 本文 → ご本人が公開）で行います。`main` がこの後に進んでいれば、そのときの最新のコミットで CI を確かめてから付けます。

## 後日のタグ付け（ご本人の依頼、2026-11-29、message 9403a2cb）

「タグつけて。説明も入れて。」の依頼で行った。

| 時点 | したこと | 結果 |
|---|---|---|
| 4 | 手元の `main`（記録のコミット 6 つ）を push | `origin/main` = `287a14a` |
| 5 | `287a14a` の CI を確かめる（run 46256325144） | success：check の 3 OS、dependency-submission |
| 6 | `git tag v0.1.3 287a14a`、`git push origin v0.1.3` | タグ `v0.1.3` |
| 7 | release.yml の実行を確かめる（run 46256507605） | success：verify・check（3 OS）・build・draft |
| 8 | 下書きの Release を確かめる | `isDraft: true`、添付 `feature-scale-analyzer-0.1.3.jar`（19,637,934 バイト）と `.sha256`（99 バイト）。`shasum -a 256 -c` が OK（`4cc7fbabdd5c09475b3e4bc0a9e08b37c1a682a34c98b43844caca1bd5a93b4e`）、`--version` が `fsa 0.1.3` |
| 9 | 下書きの本文を書く（`gh release edit v0.1.3 --notes-file … --draft=true`） | 日本語と英語。直した不具合・片づけ・ローカルの enum の限界・0.1.2 との比較・インストールと SHA-256 の確かめ方・ライセンス。下書きのまま |

- 次にすること（ご本人）：`v0.1.3` の下書きの本文を確かめて公開する。公開すると `v0.1.3` が Latest になる。
