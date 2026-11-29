# Deployment Pipeline の質問 — record のコンストラクタの辺の修正（v0.1.2）

配布の流れは、前の作業（`261129-symbol-resolver-fix`）の Deployment Pipeline で決めたものをそのまま使います（`.github/workflows/release.yml`：タグ → verify → 3 OS の check → build → Releases の下書き → ご本人が公開）。配布のやり方・承認・戻し方・feature flag の扱いも同じです（前の作業の `operation/deployment-pipeline/deployment-strategy.md`・`rollback-runbook.md`）。いまの公開済みの版は `v0.1.1`（Latest）と `v0.1.0` です。

### Q1. 次の Deployment Execution で、`v0.1.2` のタグの push と下書きの確かめを誰が行いますか？

A. 前と同じく、AI が `main` の最新を push して CI を確かめ、そのコミットにタグ `v0.1.2` を作って push し、release.yml の実行と下書きの中身（JAR と `.sha256`、SHA-256 の一致、`--version` が `fsa 0.1.2`）を確かめ、下書きの本文（日本語と英語。0.1.1 との違い）を書く。公開はご本人が行う
B. ご本人がタグの push から公開まで行い、AI は確かめと記録だけを行う
C. この作業ではタグを付けない
X. Other (please specify)

AI の推奨：**A**。理由：前の 2 つの作業と同じ手順で、確かめと記録をそのまま残せる。公開は利用者に届く取り消しにくい操作なので、ご本人に残す。

[Answer]: A
