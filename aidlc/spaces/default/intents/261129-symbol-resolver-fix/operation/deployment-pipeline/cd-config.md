# CD Config — 型の解決の不具合の修正（v0.1.1）

上流：`deployment-pipeline-questions.md`（Q1：A、Q2：B）、`.github/workflows/release.yml`、前の作業の `261129-guava-cve-fix/operation/deployment-pipeline/cd-config.md`（同じ流れ）、この作業の `construction/build-and-test/build-and-test-summary.md`。

配布の流れ（CD）は既存の `release.yml` をそのまま使う。この段階で新しく作るワークフローや設定はない。v7 の upload と v8 の download の組み合わせは `v0.1.0` の実行（run 46232856543）で動くことを確かめ済み。

```mermaid
flowchart LR
  T["タグ v0.1.1 の push"] --> V["verify"]
  V --> C["check（3 OS）"]
  C --> B["build（JAR と SHA-256）"]
  B --> D["draft（Releases の下書き）"]
  D --> P["公開（ご本人）"]
```

テキストでの説明：タグ `v0.1.1` を push すると、verify → check（3 OS）→ build → draft が順に動き、下書きの Release ができる。公開はご本人が手で行う。

## この作業での使い方（deployment-execution で行う）

1. `main` の最新のコミットで 3 OS の CI が通っていることを確かめる（記録のコミットがあれば先に push して確かめる）。
2. AI が `git tag v0.1.1 <そのコミット>` を作り、`git push origin v0.1.1` する（Q1：A）。
3. release.yml の 4 つのジョブがすべて成功することを確かめる。
4. 下書きの添付（`feature-scale-analyzer-0.1.1.jar`・`.sha256`）を落とし、SHA-256 の一致と `java -jar … --version`（`fsa 0.1.1`）、`BOOT-INF/lib` の guava が 33.7.2-jre であることを確かめる。
5. 下書きの本文（日本語と英語）を書く。0.1.0 との違い（型の解決の不具合の修正、サンプル）を書く。
6. 公開はご本人が行う。`v0.1.0` の下書きとタグはそのまま残す（Q2：B。公開するかは、後でご本人が決める）。
