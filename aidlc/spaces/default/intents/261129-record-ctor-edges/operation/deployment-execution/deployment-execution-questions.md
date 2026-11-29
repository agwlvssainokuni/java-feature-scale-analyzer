# Deployment Execution の質問 — record のコンストラクタの辺の修正（v0.1.2）

上流：`operation/deployment-pipeline/cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`。

## 配布の前の確かめ（記録）

- `origin/main` の `90a04ac` で CI（3 OS の check と dependency-submission）が成功している（run 46246928478）。開いた Dependabot alerts は 0 件。手元の `main` は、その後に AI-DLC の記録のコミット（`aidlc/` の下だけ）が進んでいて、まだ push していない。
- データベースの移行・依存するサービス：ない。配布の時間帯の決まり：ない。AWS：使わない。

## 質問

### Q1. どのコミットに `v0.1.2` のタグを付けて、いま配布の流れを動かしますか？

A. 手元の `main`（記録のコミットを含む最新）を push し、その CI が 3 OS で通るのを確かめてから、その先頭のコミットに `v0.1.2` を付けて push する
B. すでに CI が通っている `90a04ac` に `v0.1.2` を付けて push する
C. いまはタグを付けない
X. Other (please specify)

AI の推奨：**A**。理由：前の作業と同じで、配布物と記録の版がそろう。

[Answer]: A（Deployment Pipeline の Q1 でご本人が選んだ A「AI が `main` の最新を push して CI を確かめ、そのコミットにタグ `v0.1.2` を作って push する」が、この質問の答えを含む。message 225559ff）
