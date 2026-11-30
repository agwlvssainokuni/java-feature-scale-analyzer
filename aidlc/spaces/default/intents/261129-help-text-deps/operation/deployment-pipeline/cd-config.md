# CD Config — report --help の説明の修正と依存の更新（v0.1.5）

上流：`deployment-pipeline-questions.md`（Q1：C）、`.github/workflows/release.yml`、`.github/workflows/ci.yml`、この作業の `construction/build-and-test/build-and-test-summary.md`。この bugfix の計画には CI Pipeline と Infrastructure Design の段階がないため、既存のワークフローの設定を読んで書いた。

配布の流れ（CD）は、既存の `release.yml` をそのまま使う。この段階で新しく作るワークフローや設定はない。

```mermaid
flowchart LR
  P["main の push"] --> CI["CI（3 OS の check）"]
  CI --> PR["PR #3・#4 を閉じる"]
  T["タグ v0.1.5 の push（あとで）"] --> V["verify"]
  V --> C["check（3 OS）"]
  C --> B["build（JAR と SHA-256）"]
  B --> D["draft（Releases の下書き）"]
  D --> O["公開（ご本人）"]
```

テキストでの説明：`main` を push すると CI（3 OS の `./gradlew check`）が動き、通ったら PR #3・#4 を閉じる。リリースするときは、タグ `v0.1.5` を push すると verify → check（3 OS）→ build → draft が順に動き、Releases に下書きができる。公開はご本人が手で行う。

## この作業での使い方（Q1：C）

この作業ではタグを付けない（ご本人の判断）。Deployment Execution では次を行う。

1. `main` を push し、そのコミットで 3 OS の CI が通ることを確かめる。
2. CI が通ったら、PR #3（guava）と PR #4（commons-lang3）に、`main` で取り込んだコミット（`7d80485`・`860b085`）を示すコメントを付けて閉じる（FR7.1）。CI が失敗したら閉じず、`main` で直して CI が通ってから閉じる（FR7.2）。

### 1 回目の push の結果と、2 回目の push

- 1 回目の push（`6ca094f`、CI run 46435331893）では、Windows だけ回帰のテストが失敗した（色付けの制御文字で行が見つからなかった）。決まり（`rollback-runbook.md` の 1）どおり、PR #3・#4 は閉じていない。
- Code Generation に戻ってテストを直した（コミット `340e469`）。Deployment Execution で `main` をもう一度 push し、そのコミットで 3 OS の CI が通ってから、PR #3・#4 を閉じる。

## あとでリリースするとき

1. `main` の最新のコミットで 3 OS の CI が通っていることを確かめる。
2. そのコミットに `v0.1.5` のタグを付けて push する。
3. release.yml の 4 つのジョブ（verify・check・build・draft）がすべて成功することを確かめる。
4. 下書きの添付（`feature-scale-analyzer-0.1.5.jar`・`.sha256`）を落とし、SHA-256 の一致と `java -jar … --version`（`fsa 0.1.5`）を確かめる。
5. 下書きの本文（日本語と英語）を書く。0.1.4 との違い（`report --help` の `--output-dir` の説明、guava 33.8.0-jre・error_prone_annotations 2.52.0、ビルドの時だけの commons-lang3 3.22.0、解析の結果は変わらないこと）を書く。
6. 公開はご本人が行う。
