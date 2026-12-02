# Deployment Log — JSpecify と NullAway の組み込み（v0.1.6）

上流：`operation/deployment-pipeline/cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`、`deployment-execution-questions.md`。

内容は `deployment-execution-questions.md` の要約でご本人の確認を受けた。Deployment Pipeline の Q1（C）どおり、AI はタグを付けず、release.yml は動かしていない。この段階で行ったのは、push、3 OS の CI の確かめ、ご本人がタグ付けから公開までを行うための手順とリリースノートの案の用意である。

| 時刻（UTC） | 出来事 | 結果 |
|---|---|---|
| 2026-12-02 頃 | ご本人が `main` を push（`998baf3` までのコードと `81a2ddf` までの記録） | CI run 46923433552（`81a2ddf`）：check（ubuntu-24.04・macos-15・windows-2025）と dependency-submission がすべて成功 |
| 2026-12-02 16:21 | AI が `main` を push（`81a2ddf..893e429`。Build and Test と Deployment Pipeline の記録） | — |
| 2026-12-02 16:21〜16:24 | CI run 46924802134（`893e429`） | 成功：check（ubuntu-24.04・macos-15・windows-2025）と dependency-submission がすべて成功 |
| — | リリースノートの案（日英）を用意 | `release-notes-v0.1.6.md`。SHA-256 の値は下書きができてから入れる |

## 追記：v0.1.6 のリリース（この作業の承認の後）

Deployment Execution の承認（`257dc61`）の後、ご本人が `257dc61` を push し、その CI（run 46925625355）が 3 OS すべてで成功した。その後、ご本人の指示（「v0.1.6 のタグを付けてリリース」）で、Deployment Pipeline の Q1 の C（タグから公開まではご本人）を改め、AI がタグ付けから公開までを行った。手順は `cd-config.md` の「ご本人が行うこと」のとおり。

| 時刻（UTC、2026-12-02） | 出来事 | 結果 |
|---|---|---|
| 16:32 | タグ `v0.1.6` を `257dc61` に付けて push | — |
| 16:32〜16:37 | release.yml の run 46926475719 | 成功：verify・check（ubuntu-24.04・macos-15・windows-2025）・build・draft がすべて成功 |
| 16:37〜16:38 | 下書きの確かめ（`smoke-test-results.md` の追記） | SHA-256・`--version`・JAR の中身がすべて期待どおり |
| 16:38 | 日英のリリースノートを付けて公開 | v0.1.6 が Latest。Assets は `feature-scale-analyzer-0.1.6.jar` と `.sha256` |

- 公開先：https://github.com/agwlvssainokuni/java-feature-scale-analyzer/releases/tag/v0.1.6
- 公開したリリースノート（日英）：`release-notes-v0.1.6.md`（SHA-256 の値を入れたもの）
- 戻し方：`rollback-runbook.md` の 3 のとおり、利用者は 0.1.5 の JAR を使えば戻せる。公開済みのタグと版の番号は使い回さない。

## ご本人の次の作業（リリースの前に書いたもの。上の追記のとおり、AI が行って済んだ）

`operation/deployment-pipeline/cd-config.md` の「ご本人が行うこと」の手順 1〜6（タグ `v0.1.6` の付与と push、release.yml の 4 つのジョブの確かめ、下書きの JAR の確かめ、リリースノートを貼って公開）。

## 環境・データ

- データベースの移行：ない。依存するサービス：ない。配布の時間帯：決まりはない。AWS：使わない。
- Dependabot の開いている警告：0 件。開いている PR：0 件。
