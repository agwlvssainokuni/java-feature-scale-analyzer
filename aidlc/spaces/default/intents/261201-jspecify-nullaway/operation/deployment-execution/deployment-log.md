# Deployment Log — JSpecify と NullAway の組み込み（v0.1.6）

上流：`operation/deployment-pipeline/cd-config.md`・`deployment-strategy.md`・`rollback-runbook.md`、`construction/build-and-test/test-results.md`、`deployment-execution-questions.md`。

内容は `deployment-execution-questions.md` の要約でご本人の確認を受けた。Deployment Pipeline の Q1（C）どおり、AI はタグを付けず、release.yml は動かしていない。この段階で行ったのは、push、3 OS の CI の確かめ、ご本人がタグ付けから公開までを行うための手順とリリースノートの案の用意である。

| 時刻（UTC） | 出来事 | 結果 |
|---|---|---|
| 2026-12-02 頃 | ご本人が `main` を push（`998baf3` までのコードと `81a2ddf` までの記録） | CI run 46923433552（`81a2ddf`）：check（ubuntu-24.04・macos-15・windows-2025）と dependency-submission がすべて成功 |
| 2026-12-02 16:21 | AI が `main` を push（`81a2ddf..893e429`。Build and Test と Deployment Pipeline の記録） | — |
| 2026-12-02 16:21〜16:24 | CI run 46924802134（`893e429`） | 成功：check（ubuntu-24.04・macos-15・windows-2025）と dependency-submission がすべて成功 |
| — | リリースノートの案（日英）を用意 | `release-notes-v0.1.6.md`。SHA-256 の値は下書きができてから入れる |

## ご本人の次の作業

`operation/deployment-pipeline/cd-config.md` の「ご本人が行うこと」の手順 1〜6（タグ `v0.1.6` の付与と push、release.yml の 4 つのジョブの確かめ、下書きの JAR の確かめ、リリースノートを貼って公開）。

## 環境・データ

- データベースの移行：ない。依存するサービス：ない。配布の時間帯：決まりはない。AWS：使わない。
- Dependabot の開いている警告：0 件。開いている PR：0 件。
