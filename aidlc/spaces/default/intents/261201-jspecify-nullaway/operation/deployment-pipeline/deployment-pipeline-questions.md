# Deployment Pipeline の質問 — JSpecify と NullAway の組み込み（v0.1.6）

配布の流れは、これまでの版と同じものを使います（既存の `.github/workflows/release.yml`）。

- 流れ：タグの push → verify → 3 OS の check → build → Releases の下書き → 公開
- 配布のやり方（1 つの実行可能 JAR と `.sha256` を Releases に置く）・戻し方・feature flag を使わないことも、これまでと同じです。

いまの状態：`v0.1.5`（Latest）以前は公開済み。`main` の版は 0.1.6 で、ご本人が push 済み（`81a2ddf` の CI は 3 OS すべて成功）。その後に Build and Test の記録のコミット（`605d54c`）があり、まだ push していません。要件 FR5.2（タグ `v0.1.6` を付けて公開する）が残っています。

## Q1. [リリース担当] 次の Deployment Execution で、push・タグ・下書きの確かめ・公開を誰が行いますか？

A. AI がすべて行う。`main` を push して 3 OS の CI を確かめ、そのコミットにタグ `v0.1.6` を付けて push し、release.yml の 4 つのジョブを確かめる。下書きの JAR を落として SHA-256 の一致・`--version`（`fsa 0.1.6`）・JAR の中身（NullAway が入っていない、JSpecify 1.0.1 が入っている）を確かめ、日英のリリースノートを書いて公開する（0.1.5 のときと同じ）
B. AI は下書きの確かめとリリースノートまで行い、公開はご本人が行う
C. AI は push と CI の確かめまで行い、タグ付けから公開まではご本人が行う
X. Other (please specify)

AI の推奨：**A**。0.1.5 のときにご本人の指示で AI が公開まで行った手順と同じで、確かめと記録を残せます。公開の前の確かめで 1 つでも合わなければ、公開せずに止めてご相談します。

[Answer]: C

## Consolidated Summary Confirmation

- 配布の流れは既存の `release.yml` をそのまま使う（タグの push → verify → 3 OS の check → build → 下書き → 公開）。配布のやり方・戻し方・feature flag を使わないことは、これまでと同じ
- Deployment Execution では、AI は `main` の push と 3 OS の CI の確かめまでを行う。タグ `v0.1.6` の付与から下書きの確かめ・公開までは、ご本人が行う（Q1）
- AI はご本人のために、タグを付けてから公開するまでの手順と確かめの項目（SHA-256、`--version`、JAR の中身）と、日英のリリースノートの案を用意する

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
