# Deployment Pipeline の質問 — enum の this(...) の修正と互換のコードの片づけ（v0.1.3）

配布の流れは、前の作業（`261129-record-ctor-edges`）の Deployment Pipeline と同じものを使います（`.github/workflows/release.yml`：タグ → verify → 3 OS の check → build → Releases の下書き → ご本人が公開）。配布のやり方・承認・戻し方・feature flag の扱いも同じです。いまの公開済みの版は `v0.1.2`（Latest）・`v0.1.1`・`v0.1.0` です。

### Q1. 次の Deployment Execution で、`v0.1.3` のタグの push と下書きの確かめを誰が行いますか？

A. 前と同じく、AI が `main` の最新を push して CI を確かめ、そのコミットにタグ `v0.1.3` を作って push し、release.yml の実行と下書きの中身（JAR と `.sha256`、SHA-256 の一致、`--version` が `fsa 0.1.3`）を確かめ、下書きの本文（日本語と英語。0.1.2 との違い）を書く。公開はご本人が行う
B. ご本人がタグの push から公開まで行い、AI は確かめと記録だけを行う
C. この作業ではタグを付けない
X. Other (please specify)

AI の推奨：**A**。理由：前の 3 つの作業と同じ手順で、確かめと記録をそのまま残せる。公開は利用者に届く取り消しにくい操作なので、ご本人に残す。

[Answer]: C
