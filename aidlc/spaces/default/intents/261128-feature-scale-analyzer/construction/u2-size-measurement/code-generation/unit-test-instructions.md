# Unit Test Instructions — u2-size-measurement（規模計測①の完成）

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。この Unit には按分の規則の変更がないため、すべて実装の後にテストを書く）、テスト戦略 Standard（部品ごとに5〜8件、境界の結合テスト）。

## テストの道具と設定

- JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo（u1 で設定済み）。追加の依存はない。
- テストだけの道具 `cherry.fsa.testing.ByteFixtures`（改行・BOM・文字コード・深い入れ子のバイト列を作り、一時ディレクトリに書き出す）。

## この Unit のテストの実行のしかた

この Unit のテストのクラスに絞って実行するコマンド：

```bash
./gradlew test --tests 'cherry.fsa.linecount.*' --tests 'cherry.fsa.structure.*' --tests 'cherry.fsa.cloc.*' --tests 'cherry.fsa.ArchitectureRulesTest'
```

`ClocComparisonTest` は `cherry.fsa.cloc` パッケージに置く。手元に cloc がなければ、実物との比較だけが理由を残して飛ばされる。CI の Linux のジョブと同じく cloc を必須にして確かめるとき：

```bash
FSA_REQUIRE_CLOC=true ./gradlew test --tests 'cherry.fsa.cloc.*'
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

- LineClassifier と StructureAnalyzer のテストは、ソースを文字列やバイト列で渡して直接呼ぶ（Spring は使わない）。
- 読めないファイルのテストは、一時ディレクトリの中のファイルの読み取りの権限を外して作る。権限を外せない環境（Windows など）では、理由を残して飛ばす。

## テストのデータ

- LF・UTF-8 の境界の場合：`src/test/resources/fixtures/measurement/`（ライセンスヘッダーと `package` の行を持つ。整形しない）。
- CRLF・CR・混在・BOM・Shift_JIS・深い入れ子：テストの中で `ByteFixtures` が作る（リポジトリの改行の変換と整形の影響を受けないため）。
- cloc の保存した結果：`src/test/resources/cloc/expected.csv`（1行目に cloc の版）、既知の違い：`src/test/resources/cloc/known-differences.csv`。
