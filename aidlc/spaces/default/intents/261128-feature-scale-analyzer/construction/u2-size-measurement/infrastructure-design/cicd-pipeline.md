# CI/CD Pipeline — u2-size-measurement（規模計測①の完成）

上流の成果物：`construction/u2-size-measurement/nfr-design/security-design.md`（1：壊れた入力、2：OS の違い、3：cloc との一致）・`logical-components.md`、`inception/domain-design/components.md`、`construction/u2-size-measurement/functional-design/functional-spec.md`（6章のフィクスチャ、WF3）、`inception/contract-design/contract-summary.md`。CI の全体（3 OS の行列、`./gradlew check`、権限、Actions の固定、テストを先に書くコミットの例外）は `construction/u1-walking-skeleton/infrastructure-design/cicd-pipeline.md` のとおりで、変えません。

この Unit は、配置する資源を持たない部品（library）です。CI に足すのは、cloc の実物との比較だけです。

## 1. 足すもの：Linux のジョブで cloc を入れる（NFR2.2）

- `.github/workflows/ci.yml` の行列のうち、`ubuntu-24.04` のときだけ、`./gradlew check` の前に cloc を入れる手順を足す。
- cloc は版を固定して入れる：公開されている cloc の決まった版（`cloc-<版>.pl` の1ファイル）を取得し、SHA-256 を照らしてから実行できるようにする。版と SHA-256 は `ci.yml` に書き、保存した cloc の結果（`src/test/resources/cloc/expected.csv` の1行目）の版と同じにする（NFR Design のレビューの指摘：版の固定）。
- 取得に失敗したら、そのジョブは失敗にする（実物との比較が黙って飛ばされないようにする）。macOS と Windows のジョブには入れない（手元に cloc がないものとして、保存した結果との比較だけを動かす）。
- cloc を取得するのは CI のビルドの時だけで、ツールの実行時の通信ではない（NFR5.1 の対象外。配布物にも含めない）。

## 2. `./gradlew check` の中身（追加の分）

| 段階 | 中身 | 止める条件 | 要件 |
|---|---|---|---|
| 単体のテスト | 行の分類・メソッドの範囲・帰属・implicitRole・型の情報の境界のテスト。改行・BOM・Shift_JIS・深い入れ子はテストの中でバイト列として作る | 失敗 | NFR9.1〜NFR9.4・NFR4.1・NFR9.5 |
| cloc との比較 | 保存した結果と既知の違いの一覧との比較。cloc があれば実物とも比べる（Linux の CI では必ずある） | 一覧にない違い、一覧の不備（理由が空・ファイルがない・違いがない行） | NFR2.1〜NFR2.3 |
| 境界のテスト（ArchUnit） | 計測の部品が OS の既定の文字コードを使う API を使わない。部品の境界と依存の向き、ネットワークの API の禁止は u1 のとおり | 違反 | NFR4.2・NFR4.3・NFR5.1・NFR8.1・NFR8.3 |
| 依存の確認 | 同梱する依存は増えない（許可した一覧のとおり） | 一覧との食い違い | NFR5.2 |

## 3. 変えないもの

- 動くきっかけ、行列、権限、Actions の固定、成果物の保存、リリースの手順は u1 のとおり。
- テストを先に書くコミットの例外は u1 のとおり（この Unit には按分の規則の変更はないため、使わない見込み）。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR2.1〜NFR2.3 | 1、2 の cloc との比較 |
| NFR4.1〜NFR4.3 | 2 の単体のテストと ArchUnit。3 OS の行列（u1） |
| NFR9.1〜NFR9.5 | 2 の単体のテスト |
| NFR5.1・NFR5.2 | 2 の ArchUnit と依存の確認。1 の cloc の取得はビルドの時だけ |
| NFR8.1・NFR8.3 | 2 の ArchUnit |
