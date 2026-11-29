# Phase Check — Construction → Operation

確かめた日：2026-11-29。確かめた段階：CI Pipeline（3.7）の Step 5。対象のコミット：Build and Test の承認の後の `main`。

## 判定

**PASS**。Construction を閉じて次へ進んでよい。この計画の Operation の段階（4.1〜4.7）はすべて SKIP なので、Construction の完了がワークフローの完了になる。

## 確かめたこと

| 確かめ | 結果 | 証跡 |
|---|---|---|
| すべての Unit が作られ、テストされている | u1〜u7 の 7 つとも Code Generation の完了とレビュー（READY）、Unit の確認の区切りの承認が済み。Build and Test で `./gradlew clean check` が成功（テスト 579＋8＋37 件、失敗 0、行カバレッジ 93.02%） | 各 Unit の `code-generation/code-summary.md`、`construction/build-and-test/test-results.md` |
| 各 Unit の Code Generation の追跡に未解決の指摘がない | 7 つの `code-generation/traceability.json` で `aidlc engine sensor-traceability --stage code-generation` がすべて `"pass": true`。u1 の記録の target のうち、後の Unit で置き換えたファイルを指していた 6 行（BR5.1〜BR5.3・NFR5.5 → `definition/DefaultDefinitionLoader.java`・`SafeDocuments.java`、BR6.1・BR6.2 → `callgraph/SymbolSolverCallGraphBuilder.java`）を直してから再実行した。コードとテストは変えていない | `construction/u1-walking-skeleton/code-generation/traceability.json` |
| 段階をまたぐ FR・NFR の関門 | `aidlc engine sensor-traceability --stage build-and-test` が `"pass": true`・`"uncovered": []`（52 個の ID） | `construction/build-and-test/cross-unit-traceability.md` |
| Build and Test の目標 | Target Verification Matrix 112 行：Met 111・N/A 1（`TC/ci-before-merge`、この CI Pipeline が持つ）・Not Met 0・Unverified 0 | `construction/build-and-test/build-and-test-summary.md` |
| CI の関門が Build and Test のコマンドを強制する | `ci.yml` の `check` が 3 OS で `./gradlew check`（Spotless・Error Prone・依存の一覧・checkNotice・`test`・`bootJarTest`・JaCoCo 80%・Linux で cloc の実物との比較）と JAR の起動を動かす。`TC/ci-before-merge` は「main の各コミットで CI を動かし、ご本人が 3 OS の結果を確かめる」で満たす（直接 push の進め方のため必須の確かめにはできない） | `construction/ci-pipeline/ci-config.md` 5、`quality-gates.md` 1 |

## 残っている既知のもの（Construction を止めないもの）

- `release.yml` は最初のタグ `v0.1.0` の push で初めて動く。
- u7 のコードのレビューの Minor：NOTICE の著作権の年の固定、check の JAR と配る JAR を別々にビルド。
- ご本人の判断待ち：NOTICE の言語（英語）、Logback の入手先の書き方。
- README の既知の限界（各 Unit の申し送り）。
