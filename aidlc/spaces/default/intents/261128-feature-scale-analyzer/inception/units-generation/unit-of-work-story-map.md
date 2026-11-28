# Unit と要件の対応 — 機能別コード規模計測ツール（Feature Scale Analyzer）

ユーザーストーリーは作っていない（User Stories は省略）ため、要件定義の要件ID（`inception/requirements-analysis/requirements.md`）で対応づけます。Unit の定義は `unit-of-work.md`、依存関係は `unit-of-work-dependency.md`。

各行に書いた Unit は、その要件の受け入れ基準（AC）をすべて満たし、Functional Design でその AC を追跡します。u1（最初の細い一本）が要件の一部を最小で先に作る場合でも、要件を仕上げて AC を満たす Unit を記しています。

## 機能要件

| 要件 | Unit ID | Directory |
|---|---|---|
| FR1.1 | U4 | u4-inputs |
| FR1.2 | U4 | u4-inputs |
| FR1.3 | U4 | u4-inputs |
| FR1.4 | U4 | u4-inputs |
| FR1.5 | U4 | u4-inputs |
| FR1.6 | U4 | u4-inputs |
| FR1.7 | U4 | u4-inputs |
| FR2.1 | U2 | u2-size-measurement |
| FR2.2 | U2 | u2-size-measurement |
| FR2.3 | U2 | u2-size-measurement |
| FR2.4 | U2 | u2-size-measurement |
| FR2.5 | U2 | u2-size-measurement |
| FR2.6 | U2 | u2-size-measurement |
| FR3.1 | U3 | u3-call-graph |
| FR3.2 | U3 | u3-call-graph |
| FR3.3 | U3 | u3-call-graph |
| FR3.4 | U3 | u3-call-graph |
| FR3.5 | U3 | u3-call-graph |
| FR3.6 | U3 | u3-call-graph |
| FR3.7 | U3 | u3-call-graph |
| FR3.8 | U3 | u3-call-graph |
| FR3.9 | U3 | u3-call-graph |
| FR3.10 | U3 | u3-call-graph |
| FR3.11 | U3 | u3-call-graph |
| FR4.1 | U5 | u5-allocation-output |
| FR4.2 | U5 | u5-allocation-output |
| FR4.3 | U5 | u5-allocation-output |
| FR4.4 | U5 | u5-allocation-output |
| FR4.5 | U5 | u5-allocation-output |
| FR4.6 | U5 | u5-allocation-output |
| FR4.7 | U5 | u5-allocation-output |
| FR4.8 | U5 | u5-allocation-output |
| FR4.9 | U5 | u5-allocation-output |
| FR5.1 | U5 | u5-allocation-output |
| FR5.2 | U5 | u5-allocation-output |
| FR5.3 | U5 | u5-allocation-output |
| FR5.4 | U5 | u5-allocation-output |
| FR5.5 | U5 | u5-allocation-output |
| FR5.6 | U5 | u5-allocation-output |
| FR6.1 | U6 | u6-entrypoint-suggester |
| FR7.1 | U5 | u5-allocation-output |
| FR7.2 | U5 | u5-allocation-output |

## 非機能要件

| 要件 | Unit ID | Directory |
|---|---|---|
| NFR2 | U2 | u2-size-measurement |
| NFR3 | U5 | u5-allocation-output |
| NFR4 | U2; U4 | u2-size-measurement; u4-inputs |
| NFR5 | U1 | u1-walking-skeleton |
| NFR6 | U7 | u7-packaging |
| NFR7 | U1 | u1-walking-skeleton |
| NFR8 | U1 | u1-walking-skeleton |
| NFR9 | U2 | u2-size-measurement |
| NFR10 | U4 | u4-inputs |

| NFR1 | U3; U5 | u3-call-graph; u5-allocation-output |

NFR1（性能：約10万行を10分以内）は、コールグラフの持ち方と型の解決の方式（u3）、按分と出力の計算量（u5）を決める設計上の制約として、両 Unit の設計で扱います。公開 OSS での実測は Build and Test で行います。

## 複数の Unit にまたがるもの

| 内容 | 関係する Unit | 扱い |
|---|---|---|
| 総量の整合（FR4.6） | u1（最小で先に作る）、u5（仕上げ） | u1 で整合の判定とテストを先に作り、u5 で全枠と表示の丸めまで仕上げる |
| CoreModel の値の型（FR1.7・FR4.6 の分数など） | u1（定義）、全 Unit（使用） | u1 で要件の全体に合わせて定義する |
| CLI のコマンド（FR7.1） | u1（analyze）、u5（report と仕上げ）、u6（suggest-entrypoints） | u5 で全サブコマンドの一覧と終了コードを仕上げる |
| OS の違い（NFR4） | u2（改行・BOM）、u4（パスの正規化） | それぞれの範囲でテストする |
| 品質の決まり（NFR7） | u1（ビルド設定と CI）、全 Unit | u1 で JaCoCo と 3 OS の CI を用意し、全 Unit がそれを通す |

## Unit の中での作る順番

| Unit | 順番 |
|---|---|
| u1-walking-skeleton | ビルド設定と CI → CoreModel → 総量の整合のテスト（先に書く）→ 各部品の最小の実装 → フィクスチャでの end-to-end |
| u2-size-measurement | 行の分類の境界ケース → メソッドの範囲の全規則 → 帰属 → 暗黙の役割 → 解析不可 → cloc との比較 |
| u3-call-graph | 型の解決とモジュールをまたぐ解決 → ラムダ・初期化 → インターフェース経由 → 未解決 → 到達の規則（暗黙の紐づけ・種別・最短経路）→ 依存 JAR |
| u4-inputs | モジュール検出 → 定義ファイルの形式 → 設定の優先順位 → 入力の誤り |
| u5-allocation-output | 按分の規則のテスト（先に書く）→ 基盤枠・CALL_COUNT・内訳 → 中間データと report → 出力形式 → 英語の文言 |
| u6-entrypoint-suggester | 候補の抽出 → ひな形の出力 → DefinitionLoader での読み込みの確認 |
| u7-packaging | 実行可能 JAR → LICENSE / NOTICE → 使い方の説明 → リリースの手順 |

## 対応の確認

- 機能要件 42 件すべてに Unit を割り当てました。
- 7 つの Unit すべてに、少なくとも1行があります（u1：NFR5・NFR7・NFR8、u7：NFR6）。
