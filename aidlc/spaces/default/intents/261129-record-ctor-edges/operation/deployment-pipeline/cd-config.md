# CD Config — record のコンストラクタの辺の修正（v0.1.2）

上流：`deployment-pipeline-questions.md`（Q1：A）、`.github/workflows/release.yml`、前の作業の `261129-symbol-resolver-fix/operation/deployment-pipeline/cd-config.md`（同じ流れ）、この作業の `construction/build-and-test/build-and-test-summary.md`。

配布の流れ（CD）は既存の `release.yml` をそのまま使う。この段階で新しく作るワークフローや設定はない。

```mermaid
flowchart LR
  T["タグ v0.1.2 の push"] --> V["verify"]
  V --> C["check（3 OS）"]
  C --> B["build（JAR と SHA-256）"]
  B --> D["draft（Releases の下書き）"]
  D --> P["公開（ご本人）"]
```

テキストでの説明：タグ `v0.1.2` を push すると、verify → check（3 OS）→ build → draft が順に動き、下書きの Release ができる。公開はご本人が手で行う。

## この作業での使い方（deployment-execution で行う）

1. `main` の最新のコミット（記録のコミットを含む）を push し、3 OS の CI が通ることを確かめる。
2. AI がそのコミットに `v0.1.2` のタグを付けて push する（Q1：A）。
3. release.yml の 4 つのジョブがすべて成功することを確かめる。
4. 下書きの添付（`feature-scale-analyzer-0.1.2.jar`・`.sha256`）を落とし、SHA-256 の一致と `java -jar … --version`（`fsa 0.1.2`）、`BOOT-INF/lib` の guava が 33.7.2-jre であることを確かめる。
5. 下書きの本文（日本語と英語）を書く。0.1.1 との違い（record の compact constructor への `new` の辺、入れ子・ローカルの record の `this(...)`、結び付けられないソースのコンストラクタの未解決の記録、自己計測の数字）を書く。
6. 公開はご本人が行う。
