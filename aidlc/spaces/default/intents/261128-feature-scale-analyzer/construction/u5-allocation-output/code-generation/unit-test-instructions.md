# Unit Test Instructions — u5-allocation-output（按分と出力③の完成）

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。按分の規則と総量の整合は先にテストを書いて失敗を確かめてから実装し、それ以外は実装の後にテストを書く）、テスト戦略 Standard（部品ごとに5〜8件、境界の結合テスト）。

## テストの道具と設定

- JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo（u1 で設定済み）。追加の依存はない。
- 按分のテストは、AllocationInput（C1 の値）を手で組み立てて AllocationEngine に渡す（ADR-005。Spring もソースも使わない）。

## この Unit のテストの実行のしかた

按分の規則と総量の整合のテスト（Step 1 で先に書き、失敗を確かめる）：

```bash
./gradlew test --tests 'cherry.fsa.allocation.*'
```

この Unit のテストのクラスに絞って実行するコマンド：

```bash
./gradlew test --tests 'cherry.fsa.allocation.*' --tests 'cherry.fsa.run.*' --tests 'cherry.fsa.report.*' --tests 'cherry.fsa.messages.*' --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.ArchitectureRulesTest'
```

end-to-end のテスト（`cherry.fsa.app` の `*EndToEndTest`）も含めて確かめるとき：

```bash
./gradlew test --tests 'cherry.fsa.app.*'
```

行カバレッジの確認は別に実行する：

```bash
./gradlew jacocoTestCoverageVerification
```

この Unit の完了の確認に使う検証コマンド：

```bash
./gradlew check
```

## 期待するカバレッジ

- 行カバレッジ 80% 以上（プロジェクト全体の下限）。全体のテストで Build and Test が確かめる。下限の設定は下げない。

## 偽物と差し替え

- 整合 NG の確かめ（FR4.8）は、1行を枠から落とすよう細工した AllocationEngine をテストの中で差し込む。
- ③で失敗する確かめは、失敗する ReportWriter をテストの中で差し込む。
- 時計と乱数（実行 ID）は、RunStore.create の Clock と RandomGenerator をテストで固定する。

## テストのデータ

- 按分：テストの中で組み立てる AllocationInput。
- end-to-end：`src/test/resources/fixtures/allocation/allocation-e2e/`（マルチモジュール、エントリポイント定義・基盤コード定義つき）。`.java` はライセンスヘッダーと `package` の行を持ち、整形しない。
- 壊れた中間データは、テストの中で一時ディレクトリに作る。
