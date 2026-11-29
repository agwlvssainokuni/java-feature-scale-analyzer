# CI/CD Pipeline — u5-allocation-output（按分と出力③の完成）

上流の成果物：`construction/u5-allocation-output/nfr-design/security-design.md`（1〜6）・`logical-components.md`、`inception/domain-design/components.md`、`construction/u5-allocation-output/functional-design/functional-spec.md`（6章のフィクスチャ）、`inception/contract-design/contract-summary.md`。CI の全体（3 OS の行列、`./gradlew check`、権限、Actions の固定、テストを先に書くコミットの例外、Linux の cloc）は `construction/u1-walking-skeleton/infrastructure-design/cicd-pipeline.md` のとおりで、変えません。

この Unit は、配置する資源を持たない部品（library）と CLI のサブコマンド（report）です。`.github/workflows/ci.yml` の手順は変えません。変えるのは `./gradlew check` が確かめる中身と ArchUnit の許可表だけで、依存は増えません。

## 1. テストを先に書くコミットの例外（u1 の決まり）

- この Unit は按分の規則と総量の整合を変えるので、team.md の Testing Posture のとおり、按分の規則と整合のテスト（FR4.1〜FR4.8 の受け入れ基準）を先に書いて失敗を確かめてから実装する。
- テストだけのコミットが `main` で `./gradlew check` を失敗させる例外は、u1 の cicd-pipeline.md の決まり（その後の実装のコミットまでの間だけ。コミットのメッセージには u1 のとおり「テストを先に追加（失敗する）」と書く）に従う。CI がそのコミットで失敗するのは想定どおりで、次の実装のコミットで通ることを確かめる。

## 2. `./gradlew check` の中身（追加の分）

| 段階 | 中身 | 止める条件 | 要件 |
|---|---|---|---|
| 按分と整合のテスト（先に書く） | FR4.1〜FR4.8 の受け入れ基準、重みの合計 0、ファイル単位の基盤、matchedRuleId の決め方、内訳の和 | 失敗 | NFR1.5 |
| 性能のテスト（小さく） | 10,000 メソッド × 50 機能、200 機能に分かれるメソッド、CALL_COUNT で分母の種類が 10,000 の入力が、それぞれ数秒で終わり正しい（時間の上限は共有ランナーの差を見込んでゆるく：30 秒） | 失敗 | NFR1.4・NFR1.5 |
| 再現性のテスト | 同じフィクスチャの2回の analyze で、runId・startedAt を除き全ファイルが同じバイト列。report を2回で同じ。analyze と同じ方式の report で値が同じ | 失敗 | NFR3.2・NFR3.3 |
| 書き出しのテスト | 既にある実行 ID のディレクトリ（作り直す）、実行のディレクトリに同じ名前のファイルを先に置く（内部の誤り）、③で失敗しても run.json があり report でやり直せる、値の `../` がファイルの名前に使われない | 失敗 | NFR5.6・NFR5.7 |
| 中間データの読み込みのテスト | 改行のない 2 MB の行・1 MB を超える行・深い入れ子・型の指定・重複キー・後ろに残る字句・UTF-16・知らない enum・壊れた分数・分母 0・負の行数・知らない機能 ID・run.json がない実行のディレクトリで終了コード 1（メモリを使い切らない）。中間データの中の `../` や絶対パスで、ほかのファイルを開かない | 失敗 | NFR10.9〜NFR10.11・NFR10.1 |
| 出力の値のテスト | `|`・改行・制御文字・`=` で始まる値が md・csv・json で壊れない、csv の `'`、csv を一般的な読み込みで読んで列がずれない | 失敗 | NFR10.12・NFR10.7 |
| end-to-end のテスト | `allocation-e2e` で analyze → report（CALL_COUNT・別の基盤コード定義・違うエントリポイント定義で終了コード 1）、--lang en、4 形式で値が一致、整合 NG の細工で終了コード 2、知らないサブコマンドで終了コード 1 | 失敗 | — |
| 境界のテスト（ArchUnit） | 許可表の `run` を、今の `{core}` から `{core, scan, structure, callgraph, reach, definition}` に広げる（`ArchitectureRulesTest.java` の `map.put("run", ...)` の行。理由は logical-components.md の依存の向き）。`EntrypointDigest` を `PUBLIC_NON_CONTRACT_CLASSES` に足す。それ以外の許可表は変えない | 違反 | — |

## 3. メモリの確かめ（NFR1.2・NFR1.6）

- 約10万行での `-Xmx4g` の確かめと、明細の件数・ヒープの最大の記録は、u3 と同じく Build and Test でご本人の PC で行う（`./gradlew check` と CI には入れない）。

## 4. 変えないもの

- 動くきっかけ、行列、権限、Actions の固定、成果物の保存、リリースの手順、Linux の cloc の手順は u1・u2 のとおり。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR1.4 | 2 の性能のテスト |
| NFR1.5 | 2 の按分と整合のテスト・性能のテスト |
| NFR1.6・NFR1.2 | 3 |
| NFR3.2・NFR3.3 | 2 の再現性のテスト |
| NFR5.6・NFR5.7 | 2 の書き出しのテスト |
| NFR10.9・NFR10.10・NFR10.11・NFR10.1 | 2 の中間データの読み込みのテスト |
| NFR10.12・NFR10.7 | 2 の出力の値のテスト |
