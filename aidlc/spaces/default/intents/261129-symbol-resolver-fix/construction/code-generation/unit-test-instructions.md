# Unit Test Instructions — 型の解決の不具合の修正

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。按分の規則の変更はないので実装の後にテストを書く。ただし再発を防ぐテストは、直す前のコードで失敗することを確かめるため先に書く）、テスト戦略 Minimal、bugfix の決まり（狙いを絞った回帰のテストを足し、既存のテストは通ったままにする）。

## テストの道具と設定

- 既存のまま：JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo。新しい道具は入れない。

## この作業のテストの実行のしかた

再発を防ぐテストと呼び出しグラフのテスト：

```bash
./gradlew test --tests 'cherry.fsa.callgraph.*'
```

設計の規則（構文木に型の解決の仕組みを付けてよい部品）：

```bash
./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'
```

この作業の完了の確認に使う検証コマンド（既存のテストがすべて通ったままであることを含む）：

```bash
./gradlew check
```

## 期待するカバレッジ

- 行カバレッジ 80% 以上（プロジェクト全体の下限。変えない）。

## テストのデータ

- 再発を防ぐテストのフィクスチャは `src/test/resources/fixtures/callgraph/` の下に新しく作る（record・compact constructor・ラムダ・stream・入れ子の型を含む小さな Java のソース。ライセンスヘッダーを付ける）。
- このプロジェクト自身の計測（`samples/self-analysis/`）はテストではなく、手で動かして結果を確かめる。
