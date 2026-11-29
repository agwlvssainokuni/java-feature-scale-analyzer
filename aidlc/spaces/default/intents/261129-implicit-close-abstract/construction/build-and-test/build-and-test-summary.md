# Build and Test Summary — 暗黙の close() と抽象メソッドの宣言の修正（v0.1.4）

スコープは bugfix、深さは Minimal、テスト戦略は Minimal、既存のコードへの変更（brownfield）です。対象は `main` の `ed7d0bc`（push 済み）です。

## 全体の結果

**成功**です。失敗したコマンドはありません。当てはまる目標 14 件は、すべて `Met` です。

- **ビルド**：`./gradlew check` が BUILD SUCCESSFUL でした。テストの失敗は 0 件で、行カバレッジは 92.9%（下限 80%）です。
- **3 つの OS の CI**：実行 `46275942723` で、`check` の 3 つ（ubuntu-24.04・macos-15・windows-2025）と `dependency-submission` が、すべて success でした。
- **修正**：
  - 暗黙の `close()` が辺になりました。
  - 抽象メソッドの宣言が到達するようになりました。
  - 再発を防ぐテストを 22 件足しました。直す前は失敗し、直した後は通ります。
- **NFR1（自己計測）**：同じ 0.1.4 のソースを、0.1.3 の JAR と 0.1.4 の JAR で測って比べました。
  - UNREACHED が 112.32 行減りました。サンプルの値は 216.20 → 103.87 行です。
  - 0.1.3 で到達していたメソッドは、すべて到達のままです。
  - 総量の整合の差は 0 です。
- **性能（NFR4）**：mall＋apollo の analyze は 10.91 秒・10.94 秒でした（基準は 15.96 秒）。ヒープの最大は 1,249 MB・1,221 MB でした（基準は 1,520 MB）。未解決の呼び出しは 5,073 件で、0.1.3 と同じです。
- **再現性（NFR5）**：OSS の 2 回の analyze の出力が一致しました。自己計測の出力も、コミット済みのサンプルと一致しました。
- **そのほかの確かめ**：通信しないこと（NFR3）、サンプルに手元の PC の情報がないこと（FR7）、Dependabot の警告が 0 件であることを確かめました。

## 前提

`build-instructions.md` のとおりです。Java 25 と、同梱の Gradle Wrapper 9.9.2 があれば足ります。環境変数やサービスは要りません。

## テストの種類（作ったもの）

| 種類 | ファイル | 理由 |
|---|---|---|
| ビルドの手順 | `build-instructions.md` | いつも作る |
| 単体・回帰のテスト | Code Generation の `unit-test-instructions.md`（この段階で実行） | Minimal では、この段階で追加の手順を作らない |
| 結合 | `integration-test-instructions.md` | 呼び出し箇所が増え、辺と NO_IMPLEMENTATION が同じ呼び出し箇所に併存しても、analyze から report までが通ることを確かめるため |
| 性能 | `performance-test-instructions.md` | NFR4 に測れる目標があるため |
| セキュリティ | `security-test-instructions.md` | NFR3 と、公開するサンプルの中身を確かめるため |
| 結果 | `test-results.md` | いつも作る |
| 要件との対応 | `cross-unit-traceability.md` | いつも作る |

## 残っていること

- Windows と Linux では、JAR を手で動かしていません。CI の `check` の中の end-to-end のテストで確かめています。
- リリース（v0.1.4 のタグと公開）は、この後の Deployment の段階で行います。v0.1.3 は、まだ下書きのままです。
