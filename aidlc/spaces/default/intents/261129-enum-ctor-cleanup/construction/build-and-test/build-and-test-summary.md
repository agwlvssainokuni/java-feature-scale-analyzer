# Build and Test Summary — enum の this(...) の修正と互換のコードの片づけ（v0.1.3）

スコープ bugfix・深さ Minimal・テスト戦略 Minimal・brownfield。対象：`main` の `3fb055f`（push 済み）。

## 全体の結果

**成功**です。失敗したコマンドはありません。当てはまる目標 13 件は、すべて `Met` です。

- ビルド：`./gradlew check` が BUILD SUCCESSFUL。テスト 608 件で失敗 0、行カバレッジ 92.97%（下限 80%）。
- 3 つの OS の CI：実行 `46255543483` の `check` 3 つ（ubuntu-24.04・macos-15・windows-2025）と `dependency-submission` が、すべて success。
- 修正と片づけ：
  - 入れ子の enum の `this(...)` が、正しいコンストラクタへの辺になりました（テスト 7 件。直す前は 5 件が失敗）。
  - 互換のコード 16 件を消しました。期待値は変えずにテストが通り、JAR の 3 つのコマンドも動きました。
- NFR1（自己計測）：
  - UNREACHED は 452.46 → 216.20 行。
  - 到達の集合は同じです。
  - 基準 (3) は、ご本人の判断で読み替えました。
- 性能（NFR4）：mall＋apollo の analyze は 10.27〜10.64 秒（基準 16.22 秒）です。
  - ヒープの最大は 913〜1,013 MB で、基準の 1,547 MB 以内です。
  - 最初の 1 回だけ 1,581 MB で、基準を超えました。測り直した 2 回は基準の内側で、GC の後に残る量も変わらないため、ぶれと判断しました。
  - 未解決の呼び出しは 5,073 件で、0.1.2 と同じです。
- 再現性（NFR5）：OSS の 2 回の analyze と、自己計測とサンプルが一致しました。
- 通信しないこと（NFR3）・サンプルに手元の PC の情報がないこと（FR7）・Dependabot の警告 0 件：すべて確かめました。

## 前提

`build-instructions.md` のとおりです（Java 25、同梱の Gradle Wrapper 9.9.2。環境変数やサービスは要りません）。

## テストの種類（作ったもの）

| 種類 | ファイル | 理由 |
|---|---|---|
| ビルドの手順 | `build-instructions.md` | いつも作る |
| 単体・回帰のテスト | Code Generation の `unit-test-instructions.md`（この段階で実行） | Minimal では、この段階で追加の手順を作らない |
| 結合 | `integration-test-instructions.md` | 片づけで消したものが、実行したときだけ使われる経路で使われていないことを確かめるため |
| 性能 | `performance-test-instructions.md` | NFR4 に測れる目標があるため |
| セキュリティ | `security-test-instructions.md` | NFR3 と、公開するサンプルの情報の確かめのため |
| 結果 | `test-results.md` | いつも作る |
| 要件との対応 | `cross-unit-traceability.md` | いつも作る |

## 残っていること

- Windows と Linux での JAR の実行は、CI の `check` の中の end-to-end のテストで確かめています。手で動かしてはいません。
- リリース（v0.1.3 のタグと公開）は、この後の Deployment の段階で行います。
