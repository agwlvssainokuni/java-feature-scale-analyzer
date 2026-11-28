# Intent Backlog — 機能別コード規模計測ツール（Feature Scale Analyzer）

範囲は `scope-document.md`（S-01〜S-12）。上流は `ideation/intent-capture/intent-statement.md`、`ideation/feasibility/feasibility-assessment.md`、`ideation/feasibility/constraint-register.md`。

優先度は MoSCoW（Must / Should / Could / Won't）です。作る順番は「最小の通しの流れを先に、そのあと深める」方針（scope-definition Q6）に従います。

## バックログ（作業のまとまりの候補）

| 順 | ID | まとまり | 含む範囲 | 優先度 | 依存 | 理由 |
|------|------|------|------|------|------|------|
| 1 | B-01 | 最小の通しの流れ | フィクスチャ上で、①の行分類 → ②の直接呼び出しの到達 → ③の EQUAL_REACH 按分 → md 出力までを通す。総量の整合を確認 | Must | なし | 成功指標の「総量の整合」を最初から確かめるため（S-03、S-12） |
| 2 | B-02 | 規模計測の完成 | 文字列・テキストブロック・コメントの境界、6区分、直前のコメント・空行の帰属、未帰属枠、暗黙利用の区分（getter/setter など） | Must | B-01 | cloc との一致の成功指標（S-01） |
| 3 | B-03 | 到達解析の完成 | モジュールをまたぐ解決、ラムダ・無名クラス、DI・getter/setter の扱い、未到達・未解決の記録、依存 JAR の利用 | Must | B-01 | 機能別の値の精度と、差異の理由の追跡（S-02、S-10、S-11） |
| 4 | B-04 | 入力の完成 | Maven / Gradle のモジュール自動検出と除外、エントリポイント定義・基盤コード定義（JSON / YAML、基盤は CSV も）、テストコードの扱い | Must | B-01 | 実プロジェクトを解析するため（S-06、S-08、S-09） |
| 5 | B-05 | 按分と出力の完成 | 基盤・共通枠、CALL_COUNT、jsonl / json・csv 出力、中間データの保存（runId・ルールのバージョンなど） | Must | B-02、B-03、B-04 | 全出力形式と2つの按分方式（S-03、S-04、S-05） |
| 6 | B-06 | エントリポイント候補の自動抽出 | アノテーションから候補を拾い、定義ファイルのひな形として出力 | Should | B-04 | 定義ファイルを作る手間を減らす。本体の計測には必須ではない（S-07） |
| 7 | B-07 | 実プロジェクトでの検証 | 公開の Spring Boot マルチモジュール OSS（約10万行）での解析時間の測定と、cloc との比較 | Must | B-05 | 成功指標「約10万行を 10 分以内」の確認（intent-statement.md） |
| — | B-08 | 呼び出しを補う個別ルール | Stream / Optional / CompletableFuture / Spring のテンプレートなどの呼び出しを補うルール。初版は差し込み口のみ | Could | B-03 | 仕様書で「必要に応じて」とされている |
| — | B-09 | バイトコード解析による補助 | 差し込み口だけ用意する | Won't | — | 初版の対象外（scope-document.md O-01） |

## 依存関係

```mermaid
flowchart LR
    B01["B-01 最小の通しの流れ"] --> B02["B-02 規模計測"]
    B01 --> B03["B-03 到達解析"]
    B01 --> B04["B-04 入力"]
    B02 --> B05["B-05 按分と出力"]
    B03 --> B05
    B04 --> B05
    B04 --> B06["B-06 候補の自動抽出"]
    B05 --> B07["B-07 実プロジェクトで検証"]
```

<!-- Text fallback: B-01 を最初に作り、そのあと B-02・B-03・B-04 を作る。B-05 は B-02・B-03・B-04 がそろってから作る。B-06 は B-04 のあと。B-07 は B-05 のあとに行う。 -->

## Assumptions & Open Questions

- ここでのまとまりは作業の候補です。実装の単位（Unit）への分け方は、後のステージ（Units Generation）で決め直します。[assumption]
