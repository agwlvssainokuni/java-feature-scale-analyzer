# Unit Test Instructions — enum の this(...) の修正と互換のコードの片づけ

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。按分の規則の変更はないので実装の後にテストを書く。ただし enum の再発を防ぐテストは、直す前のコードで失敗することを確かめるため先に書く）、テスト戦略 Minimal、bugfix の決まり（狙いを絞った回帰のテストを足し、既存のテストは通ったままにする）。

## テストの道具と設定

- 既存のまま：JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo。新しい道具は入れない。

## この作業のテストの実行のしかた

再発を防ぐテストと呼び出しグラフのテスト：

```bash
./gradlew test --tests 'cherry.fsa.callgraph.*'
```

片づけの後に、既存のテストがすべて通ったままであることの確かめ：

```bash
./gradlew test
```

この作業の完了の確認に使う検証コマンド：

```bash
./gradlew check
```

## 期待するカバレッジ

- 行カバレッジ 80% 以上（プロジェクト全体の下限。変えない）。使われないコードを消すので、行カバレッジは下がらない見込み。

## テストのデータ

- enum の再発を防ぐテストのフィクスチャは `src/test/resources/fixtures/callgraph/` の下に新しく作る（クラスの中の enum 2 つの形、クラスの中の record の中の enum、本体を持つ enum の定数、既定の形へ委ねる enum、最上位の enum。ライセンスヘッダーを付ける）。
- 片づけで書き換えるテストは、作り方（コンストラクタ・作るメソッド）だけを変え、期待値は変えない。
- 実行可能 JAR での確かめ（`analyze`・`report`・`suggest-entrypoints`）は、既存の end-to-end のフィクスチャに対して `build/` の下に出力して行う。
