# Unit Test Instructions — u1-walking-skeleton（最初の細い一本）

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom：按分と総量の整合はテストを先に、ほかは実装の後）、テスト戦略 Standard（部品ごとに5〜8件、境界の結合テスト）。

## テストの道具と設定

- JUnit 5（JUnit Jupiter）と AssertJ。部品の境界とネットワークの禁止は ArchUnit。end-to-end のテストだけ Spring Boot のテストの部品を使う。どれもテスト時だけの依存で、配布物に含めない（team.md）。
- JaCoCo：`./gradlew check` で報告を作り、行カバレッジ 80% 未満で失敗する（Step 2 で設定）。
- 設定は `build.gradle.kts` の `tasks.test`（`useJUnitPlatform()`）と JaCoCo の確認のタスク。
- テストのパッケージは本体と同じ `cherry.fsa.<部品名>`（package-private の実装をテストするため）。

## この Unit のテストの実行のしかた

このリポジトリのソースは、いまはすべて u1 のものです。u1 のテストは、テストのパッケージ `cherry.fsa` の下にあるものです。後の Unit が入ったら、この絞り込みを u1 のテストのクラスの一覧に置き換えます。

この Unit のテストを実行するコマンド（Step 2 から使える）：

```bash
./gradlew test --tests 'cherry.fsa.*'
```

部品ごとに絞るときの例（各ステップの最後に使う）：

```bash
./gradlew test --tests 'cherry.fsa.allocation.*'
```

行カバレッジの確認は、上のコマンドとは別に実行します（テストがすべて通っていても、カバレッジの不足だけで失敗することがあるため）：

```bash
./gradlew jacocoTestCoverageVerification
```

この Unit の完了の確認に使う検証コマンド（Delivery Planning で記録済み）：

```bash
./gradlew check
```

## 期待するカバレッジ

- 行カバレッジ 80% 以上（プロジェクト全体の下限。team.md・mvp の下限）。全体のテストで Build and Test が確かめます。`jacocoTestCoverageVerification` だけが下限で失敗し、テストがすべて通っている場合は、テストの失敗ではなくその旨を結果に記録します。
- 下限の設定は下げません。

## 偽物と差し替え

- 按分の部品（`DefaultAllocationEngine`）は、手で作った `AllocationInput` だけでテストし、ほかの部品も Spring も使わない。
- コマンドの部品（`AnalyzeCommand`）のテストでは、各部品のインターフェースを手で書いた偽物の実装に差し替える（モックのライブラリは使わない）。
- ファイルを使うテストは、JUnit の一時ディレクトリ（`@TempDir`）の中だけで読み書きする。
- 時刻と乱数は、`Clock` と `RandomGenerator` を固定の値にして渡す（runId を決まった値にするため）。
- 記号リンクのテストは、記号リンクを作れない環境では、前提が満たされないとして理由を残して飛ばす。

## テストのデータ

- 部品のテストのソースや定義は、テストの中に文字列で書くか、`src/test/resources/<部品名>/` に置く。
- end-to-end のフィクスチャは `src/test/resources/fixtures/walking-skeleton/`。期待する行数はテストの中に書く。
- テストのデータのファイルは UTF-8・LF にする（`.gitattributes` で固定）。改行の違いを試すテストは、CRLF の内容をテストの中で作る。

## 変更の依頼への対応（Step 22〜25）

- Step 22 でフィクスチャの `.java` にライセンスヘッダーを付けると、ファイルの行数が増える。`AnalyzeEndToEndTest` などフィクスチャの行数を期待するテストの値を、ヘッダーの行を含めた数に直す（ヘッダーはメソッド外のコメント）。総量の整合が OK のままであることも確かめる。
- Step 23・24 は振る舞いを変えないため、既存のテスト（終了コード 0 / 1 / 2 / 3、標準出力の形、Web サーバーがないこと）がそのまま通ることで確かめる。
- 各ステップの確かめには、上の `./gradlew test --tests 'cherry.fsa.*'`（または部品ごとの絞り込み）を使い、最後に `./gradlew check` を実行する。

## 先に書くテスト（Step 7）

- `cherry.fsa.allocation.DefaultAllocationEngineTest` を先に書き、`./gradlew test --tests 'cherry.fsa.allocation.*'` が失敗することを確かめてからコミットする（そのコミットでは CI が失敗する。`infrastructure-design-questions.md` Q1）。
- Step 8 で実装し、同じコマンドが通ることを確かめる。
