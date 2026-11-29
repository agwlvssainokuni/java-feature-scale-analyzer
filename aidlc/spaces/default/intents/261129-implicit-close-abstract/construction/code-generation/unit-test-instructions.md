# Unit Test Instructions — 暗黙の close() と抽象メソッドの宣言の修正

計画は `code-generation-plan.md` です。テストは次の決まりに従います。

- **team.md の Testing Posture（custom）：** 総量の整合のテストは先に書いて、失敗を確かめます。ほかは実装の後に書きます。ただし、再発を防ぐテストも、直す前のコードで失敗することを確かめるために先に書きます。
- **テスト戦略：** Minimal。
- **bugfix の決まり：** 狙いを絞った回帰のテストを足し、既存のテストは通ったままにします。

## テストの道具と設定

既存のまま使います（JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo）。新しい道具は入れません。

## この作業のテストの実行のしかた

再発を防ぐテストと、呼び出しグラフのテスト：

```bash
./gradlew test --tests 'cherry.fsa.callgraph.*'
```

analyze から report までのテストと、総量の整合のテスト（置く場所は `cherry.fsa.app`）：

```bash
./gradlew test --tests 'cherry.fsa.app.*'
```

全体の確かめ（この作業の完了の確認に使う検証コマンド）：

```bash
./gradlew check
```

## 期待するカバレッジ

行カバレッジ 80% 以上です。プロジェクト全体の下限で、変えません。

## テストのデータ

- ①②の呼び出しグラフのテストでは、テストの中でソースの文字列を作ります。既存の `Sources` の補助を使います。
- analyze から report までのテストと、総量の整合のテストのフィクスチャは、`src/test/resources/fixtures/` の下に新しく作ります（ライセンスヘッダーを付ける）。中身は、ソースの `AutoCloseable` を資源にする try-with-resources、インタフェースの抽象メソッドの呼び出し（実装があるもの・ないもの）、抽象クラス、起点です。
- 既存のテストの期待値を変えるのは、計画の Step 5 の 3 か所だけです。按分の end-to-end の期待値は変えません。
