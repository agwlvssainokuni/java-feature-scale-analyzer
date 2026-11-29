# Deployment Log — 暗黙の close() と抽象メソッドの宣言の修正（v0.1.4）

上流：`deployment-execution-questions.md`、`operation/deployment-pipeline/deployment-pipeline-questions.md`（Q1：C）、`cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`。

日：2026-11-30。

| 時点 | したこと | 結果 |
|---|---|---|
| 1 | 版 0.1.4 のコードと記録を含む `main` を push（Build and Test、ご本人の判断「AI が push する」、message af86cec2） | `origin/main` = `ed7d0bc` |
| 2 | `ed7d0bc` の CI を確かめる（run 46275942723） | success：check の ubuntu-24.04・macos-15・windows-2025、dependency-submission |
| 3 | `v0.1.4` のタグ | **付けていない**（ご本人の判断、Deployment Pipeline の Q1：C） |

- release.yml は動かしていません。Releases の下書きも作っていません。公開済みの版は `v0.1.3`（Latest。ご本人が 2026-11-29 に公開）・`v0.1.2`・`v0.1.1`・`v0.1.0` のままです。
- `main` の `ed7d0bc` は版 0.1.4 で、3 OS の CI が通っています。その後のコミットは、AI-DLC の記録（`aidlc/` の下）だけです。
- タグを付けるときは、`cd-config.md` の手順（タグの push → release.yml の 4 つのジョブ → 下書きの確かめ → 本文 → ご本人が公開）で行います。`main` がこの後に進んでいれば、そのときの最新のコミットで CI を確かめてから付けます。

## 後日のタグ付け（ご本人の依頼、2026-11-30、message 470ec9a5）

ご本人が `main` を push した後（message d11f61b7）、「タグつけて」の依頼で行った。

| 時点 | したこと | 結果 |
|---|---|---|
| 4 | `origin/main` = `d1dee84` の CI を確かめる（run 46276813310） | success：check の 3 OS、dependency-submission |
| 5 | `git tag v0.1.4 d1dee84`、`git push origin v0.1.4` | タグ `v0.1.4` |
| 6 | release.yml の実行を確かめる（run 46277511779） | success：verify・check（3 OS）・build・draft |
| 7 | 下書きの Release を確かめる | `isDraft: true`、添付 `feature-scale-analyzer-0.1.4.jar`（19,639,456 バイト）と `.sha256`（99 バイト）。`shasum -a 256 -c` が OK（`1065ec3eca8c5f8f2de41e996cdaee7b27d761fca745e0b1a5fa31cb3fe1b663`）、`--version` が `fsa 0.1.4` |
| 8 | 下書きの本文を書く（`gh release edit v0.1.4 --notes-file … --draft=true`） | 日本語と英語。直した不具合・そのほかの変更・0.1.3 との比較・インストールと SHA-256 の確かめ方・ライセンス。下書きのまま |

- 次にすること（ご本人）：`v0.1.4` の下書きの本文を確かめて公開する。公開すると `v0.1.4` が Latest になる。
