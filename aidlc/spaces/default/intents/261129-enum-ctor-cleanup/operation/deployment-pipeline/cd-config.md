# CD Config — enum の this(...) の修正と互換のコードの片づけ（v0.1.3）

上流：`deployment-pipeline-questions.md`（Q1：C）、`.github/workflows/release.yml`、前の作業の `261129-record-ctor-edges/operation/deployment-pipeline/cd-config.md`（同じ流れ）、この作業の `construction/build-and-test/build-and-test-summary.md`。

配布の流れ（CD）は、既存の `release.yml` をそのまま使います。この段階で新しく作るワークフローや設定はありません。

```mermaid
flowchart LR
  T["タグ v0.1.3 の push"] --> V["verify"]
  V --> C["check（3 OS）"]
  C --> B["build（JAR と SHA-256）"]
  B --> D["draft（Releases の下書き）"]
  D --> P["公開（ご本人）"]
```

テキストでの説明：タグ `v0.1.3` を push すると、verify → check（3 OS）→ build → draft が順に動き、Releases に下書きができます。公開はご本人が手で行います。

## この作業での使い方（Q1：C）

この作業ではタグを付けません（ご本人の判断）。`main` の `0.1.3` の版のコミットは push 済みで、3 OS の CI は通っています（Build and Test、実行 `46255543483`）。

あとでリリースするときは、次の手順で行います（前の作業と同じ）。

1. `main` の最新のコミットを push し、3 OS の CI が通ることを確かめる。
2. そのコミットに `v0.1.3` のタグを付けて push する。
3. release.yml の 4 つのジョブが、すべて成功することを確かめる。
4. 下書きの添付（`feature-scale-analyzer-0.1.3.jar`・`.sha256`）を落とし、SHA-256 の一致と `java -jar … --version`（`fsa 0.1.3`）を確かめる。
5. 下書きの本文（日本語と英語）を書く。0.1.2 との違い（入れ子の enum の `this(...)` の修正、互換のコードの片づけ、ローカルの enum の既知の限界、自己計測の数字）を書く。
6. 公開はご本人が行う。
