# CD Config — JSpecify と NullAway の組み込み（v0.1.6）

上流：`deployment-pipeline-questions.md`（Q1：C）、`.github/workflows/release.yml`、`.github/workflows/ci.yml`、この作業の `construction/build-and-test/build-and-test-summary.md`。この refactor の計画には CI Pipeline と Infrastructure Design の段階がないため、既存のワークフローの設定を読んで書いた。

配布の流れ（CD）は、既存の `release.yml` をそのまま使う。この段階で新しく作るワークフローや設定はない。今回足した `nullAwayCanary` は `./gradlew check` に含まれるので、CI と release.yml の check のジョブで、追加の設定なしに 3 OS で動く。

```mermaid
flowchart LR
  P["main の push（AI）"] --> CI["CI（3 OS の check）"]
  T["タグ v0.1.6 の push（ご本人）"] --> V["verify"]
  V --> C["check（3 OS）"]
  C --> B["build（JAR と SHA-256）"]
  B --> D["draft（Releases の下書き）"]
  D --> O["確かめと公開（ご本人）"]
```

テキストでの説明：AI が `main` を push すると CI（3 OS の `./gradlew check`）が動く。ご本人がタグ `v0.1.6` を push すると verify → check（3 OS）→ build → draft が順に動き、Releases に下書きができる。下書きの確かめと公開はご本人が行う。

## Deployment Execution で AI が行うこと（Q1：C）

1. まだ push していない記録のコミットを `main` に push し、そのコミットで 3 OS の CI が通ることを確かめる（`81a2ddf` のコードは CI が 3 OS で成功済み。run 46923433552）。
2. ご本人のために、下の「ご本人が行うこと」の手順と、日英のリリースノートの案（`operation/deployment-execution/release-notes-v0.1.6.md`）を用意する。

## ご本人が行うこと（タグ付けから公開まで）

1. `main` の最新のコミットで 3 OS の CI が通っていることを確かめる。
2. そのコミットに `v0.1.6` のタグを付けて push する（`git tag v0.1.6 && git push origin v0.1.6`）。
3. release.yml の 4 つのジョブ（verify・check・build・draft）がすべて成功することを確かめる。
4. 下書きの添付（`feature-scale-analyzer-0.1.6.jar`・`.sha256`）を落とし、次を確かめる。
   - SHA-256 の一致（`shasum -a 256 -c feature-scale-analyzer-0.1.6.jar.sha256`）
   - `java -jar feature-scale-analyzer-0.1.6.jar --version` が `fsa 0.1.6`
   - JAR の `BOOT-INF/lib/` に NullAway がなく、`jspecify-1.0.1.jar` があること（`unzip -l feature-scale-analyzer-0.1.6.jar | grep -E 'nullaway|jspecify'`）
5. 下書きの本文に、リリースノートの案（日本語と英語）を貼る。0.1.5 との違いは、利用者にとっての振る舞いの違いがないこと、null の検査の導入、自己計測のサンプルの差の説明。
6. 公開する。
