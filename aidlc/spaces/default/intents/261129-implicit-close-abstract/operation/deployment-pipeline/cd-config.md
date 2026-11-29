# CD Config — 暗黙の close() と抽象メソッドの宣言の修正（v0.1.4）

上流：`deployment-pipeline-questions.md`（Q1：C）、`.github/workflows/release.yml`、前の作業の `261129-enum-ctor-cleanup/operation/deployment-pipeline/cd-config.md`（同じ流れ）、この作業の `construction/build-and-test/build-and-test-summary.md`。

配布の流れ（CD）は、既存の `release.yml` をそのまま使います。この段階で新しく作るワークフローや設定はありません。

```mermaid
flowchart LR
  T["タグ v0.1.4 の push"] --> V["verify"]
  V --> C["check（3 OS）"]
  C --> B["build（JAR と SHA-256）"]
  B --> D["draft（Releases の下書き）"]
  D --> P["公開（ご本人）"]
```

テキストでの説明：タグ `v0.1.4` を push すると、verify → check（3 OS）→ build → draft が順に動き、Releases に下書きができます。公開はご本人が手で行います。

## この作業での使い方（Q1：C）

この作業ではタグを付けません（ご本人の判断）。`main` の `0.1.4` の版のコミットは push 済みで、3 OS の CI は通っています（Build and Test、実行 `46275942723`）。

あとでリリースするときは、次の手順で行います（前の作業と同じ）。

1. `main` の最新のコミットを push し、3 OS の CI が通ることを確かめる。
2. そのコミットに `v0.1.4` のタグを付けて push する。
3. release.yml の 4 つのジョブが、すべて成功することを確かめる。
4. 下書きの添付（`feature-scale-analyzer-0.1.4.jar`・`.sha256`）を落とし、SHA-256 の一致と `java -jar … --version`（`fsa 0.1.4`）を確かめる。
5. 下書きの本文（日本語と英語）を書く。0.1.3 との違い（暗黙の `close()` への辺、抽象メソッドの宣言への辺、誤記の修正、自己計測の数字）を書く。
6. 公開はご本人が行う。
