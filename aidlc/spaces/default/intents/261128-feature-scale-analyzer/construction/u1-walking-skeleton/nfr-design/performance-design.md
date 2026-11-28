# Performance Design — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-requirements/performance-requirements.md`（NFR7.10・NFR7.11）・`tech-stack-decisions.md`、`construction/u1-walking-skeleton/functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`。回答は `nfr-design-questions.md`。

性能の目標（NFR1：約10万行を10分以内）は u3・u5 の範囲です。u1 では、テストが遅くならないことと、後で速くするときに作り直さずに済む形を決めます。キャッシュ・接続の使い回し・非同期の処理は使いません（外部の呼び出しがないため）。

## 設計

| 要件 | 設計 |
|---|---|
| NFR7.10（end-to-end のテスト1回が30秒以内） | end-to-end のテストは、ツールの起動（Spring のコンテキストの作成を含む）を場合ごと（正常・入力の誤り・`--verbose` など）に1回ずつ行い、1回で1つの場合だけを試す。フィクスチャは数ファイルに抑え、1回の起動が数秒で終わるようにする |
| NFR7.11（`./gradlew check` 全体が10分以内） | 按分・行の分類・シグネチャなど部品のテストは Spring なしで動かす（NFR8.2）。Spring を起動するテストは end-to-end のものに限る。Gradle のビルドキャッシュを CI で使う |

## 後の Unit のための形

- ファイルは1つずつ読み、行の分類と構造の解析をファイルごとに行います。部品のインターフェース（C2）はファイルの並びを受け取る形なので、u3・u5 で並列にしても呼ぶ側は変わりません。
- 分数（BR1.2）は任意の桁の整数で持つため、按分の数が多いと計算が重くなりえます。u5 で、約10万行の対象での時間を測って判断します。
