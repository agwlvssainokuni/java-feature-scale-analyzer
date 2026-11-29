# Unit Test Instructions — u6-entrypoint-suggester（エントリポイント候補の抽出）

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。この Unit には按分の規則の変更がないため、すべて実装の後にテストを書く）、テスト戦略 Standard（部品ごとに5〜8件、境界の結合テスト）。

## テストの道具と設定

- JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo（u1 で設定済み）。追加の依存はない。
- 構造の解析の結果は、フィクスチャのソースか、テストの中の文字列のソースを u2 の StructureAnalyzer に通して作る（Spring の JAR は要らない）。

## この Unit のテストの実行のしかた

この Unit のテストのクラスに絞って実行するコマンド：

```bash
./gradlew test --tests 'cherry.fsa.suggest.*' --tests 'cherry.fsa.ArchitectureRulesTest'
```

end-to-end のテスト（`cherry.fsa.app` の `*EndToEndTest`）とコマンドのテストも含めて確かめるとき：

```bash
./gradlew test --tests 'cherry.fsa.app.*' --tests 'cherry.fsa.cli.*'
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

- 書き出しの失敗の分岐（`createLink` の失敗・書き込みの失敗）は、`TemplateFileWriter` の `FileOps` をテストで差し替えて通す。
- 記号リンクのテストは、記号リンクを作れない Windows の環境だけ、理由を残して飛ばす。権限のテストは POSIX の OS だけ。

## テストのデータ

- `src/test/resources/fixtures/suggest/`（`suggest-basic`・`suggest-composed`・`suggest-edge`・`suggest-none`）。`.java` はライセンスヘッダーと `package` の行を持ち、整形しない。
- YAML の記号・改行・制御文字・長い値を含むパスのソースは、テストの中で文字列から作る。
