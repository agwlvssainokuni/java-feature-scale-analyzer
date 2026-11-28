# Unit Test Instructions — u4-inputs（入力の完成）

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。この Unit には按分の規則の変更がないため、すべて実装の後にテストを書く）、テスト戦略 Standard（部品ごとに5〜8件、境界の結合テスト）。

## テストの道具と設定

- JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo（u1 で設定済み）。テストのための追加の依存はない。
- 大きなファイル（10 MB を超えるもの、3 MB を超える YAML）と、記号リンク・名前付きパイプは、テストの中で JUnit の一時ディレクトリに作る（リポジトリに入れない）。

## この Unit のテストの実行のしかた

この Unit のテストのクラスに絞って実行するコマンド：

```bash
./gradlew test --tests 'cherry.fsa.core.*' --tests 'cherry.fsa.scan.*' --tests 'cherry.fsa.definition.*' --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.ArchitectureRulesTest'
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

- 読み込みの部品（SafeDocuments・定義・基盤コード定義・設定・Maven / Gradle の読み取り）のテストは、ファイルを一時ディレクトリに書いて直接呼ぶ（Spring は使わない）。
- 記号リンクと名前付きパイプは、Windows のときだけ、作れなければ理由を残して飛ばす。Linux と macOS では飛ばさない。

## テストのデータ

- マルチモジュールのフィクスチャ：`src/test/resources/fixtures/inputs/`（`maven-multi`・`gradle-multi`・`plain`・`test-and-generated`・`build-package`）。`.java` はライセンスヘッダーと `package` の行を持ち、整形しない。
- 定義ファイルと設定ファイルの正しい例は同じ場所に置き、壊れた例（タグ・別名・XXE・21 件以上の誤りなど）はテストの中で文字列から作る。
