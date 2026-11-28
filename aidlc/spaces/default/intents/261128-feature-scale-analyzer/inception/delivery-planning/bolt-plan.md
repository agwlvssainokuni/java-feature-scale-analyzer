# Bolt Plan — 機能別コード規模計測ツール（Feature Scale Analyzer）

上流の成果物：`inception/units-generation/unit-of-work.md`・`unit-of-work-dependency.md`・`unit-of-work-story-map.md`（7 Unit・依存関係・要件との対応）、`inception/contract-design/contract-summary.md`（契約）、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`、`inception/practices-discovery/team-practices.md`。回答は `delivery-planning-questions.md`（Q1〜Q5）。

**Bolt**（ボルト）は、作業の一部を1回作り切り、動くものができるまでの1つの区切りです。この計画では 1つの Bolt に1つの Unit を入れ、1つずつ順番に作ります（Q2・Q3）。

## 進め方（チームの決まりから）

- ブランチ：`main` へ直接コミットし、squash はしません。コミットはこまめに、メッセージは日本語で書きます（team-practices.md の Way of Working）。
- 最初の細い一本：B1（u1）は **walking skeleton**（全体を最後まで通して動く最小の版）です。B1 が動いて確認と承認が終わるまで、後の Bolt には進みません（team-practices.md の Walking Skeleton）。
- テスト：按分の規則と総量の整合はテストを先に書き、それ以外は実装の後に書きます。JaCoCo の行カバレッジ 80% と 3 OS の CI を守ります（team-practices.md の Testing Posture）。

## Bolt の順番

| 順 | Bolt | Unit | 細い一本 | 依存先（すべて先に完了） |
|---|---|---|---|---|
| 1 | B1 | u1-walking-skeleton | ✔ | なし |
| 2 | B2 | u2-size-measurement | | u1 |
| 3 | B3 | u4-inputs | | u1 |
| 4 | B4 | u3-call-graph | | u1, u2, u4 |
| 5 | B5 | u5-allocation-output | | u2, u3, u4 |
| 6 | B6 | u6-entrypoint-suggester | | u2, u4 |
| 7 | B7 | u7-packaging | | u5, u6 |

この順番は依存関係（`unit-of-work-dependency.md`）を守っています。依存のない u2 と u4 のうち u2 を先にしたのは、Java 25 の構文解析の不確実さを早く確かめるためです（`risk-and-sequencing-rationale.md`）。

## B1 — u1-walking-skeleton（最初の細い一本）

- **前提**：AST 解析ライブラリを選定してから着手します。Java 25 の構文への対応と、ライセンスが Apache License 2.0 と互換であることを確かめます（raid-log.md R-01、contract-summary.md の未決の点）。GitHub のリポジトリはあります（Q4）。
- **完了の条件**：
  - Gradle のビルド設定（Java 25 の toolchain・Spotless・Error Prone・JaCoCo 行 80%）と、GitHub Actions の 3 OS の CI がある
  - CoreModel の値の型（契約 C1）を要件の全体に合わせて定義している
  - 総量の整合のテストを先に書き、それが通っている
  - 小さなフィクスチャ（1モジュール、Controller → Service の直接の呼び出し、Java 25 の構文を少し含む）に `fsa analyze` を実行すると、EQUAL_REACH で按分され、md レポートが出て、総量の整合が OK になる。この流れを end-to-end のテストで確かめる
  - `./gradlew check` が 3 OS の CI で通る
- **確かめたいこと**：選んだ AST 解析ライブラリが Java 25 の構文を読めること。部品をつなぐと、①→②→③→md で総量の整合が保たれること。
- **見せるもの**：フィクスチャに対して `fsa analyze` を実行し、ターミナルの要約（整合 OK）と report.md を見せる。

## B2 — u2-size-measurement（規模計測①の完成）

- **完了の条件**：FR2.1〜FR2.6 と NFR2・NFR4（改行・BOM）・NFR9 の受け入れ基準を満たす。cloc と比べる境界ケースのフィクスチャで、ファイルごとの code / comment / blank が cloc と一致する。
- **確かめたいこと**：テキストブロック・入れ子・record・enum・解析できないファイルを含めても、6区分の合計がファイル合計と一致し、cloc とも一致すること。
- **見せるもの**：境界ケースのフィクスチャでの計測結果と、cloc の結果との比較。

## B3 — u4-inputs（入力の完成）

- **完了の条件**：FR1.1〜FR1.7 と NFR4（パスの正規化）・NFR10 の受け入れ基準を満たす。Maven 構成と Gradle 構成のマルチモジュールのフィクスチャで、モジュールが検出される。定義ファイルと設定ファイルが契約 E2〜E4 の形で読める。
- **確かめたいこと**：利用者が書くファイルと、対象リポジトリの構成を正しく読めること。誤りのとき、何をどう直せばよいかが伝わること。
- **見せるもの**：Maven / Gradle のフィクスチャのモジュール一覧と、わざと誤った定義ファイルへのエラー表示。

## B4 — u3-call-graph（到達解析②の完成）

- **完了の条件**：FR3.1〜FR3.11 の受け入れ基準を満たす。モジュールをまたぐ解決、インターフェース経由、ラムダ・メソッド参照・初期化、暗黙の紐づけ、最短経路、未解決の記録が、フィクスチャのテストで確かめられる。性能の目標（NFR1）を、グラフの持ち方の設計上の制約とする。
- **確かめたいこと**：呼び出し先の解決の精度が、Spring の典型的な書き方（インターフェース経由・DI・ラムダ）で実用になること（ご本人の心配 Q5）。
- **見せるもの**：マルチモジュールのフィクスチャでの機能ごとの到達メソッドと最短経路、未解決の呼び出しの一覧。

## B5 — u5-allocation-output（按分と出力③の完成）

- **完了の条件**：FR4.1〜FR4.9・FR5.1〜FR5.6・FR7.1〜FR7.2 と NFR3 の受け入れ基準を満たす。按分の規則と総量の整合のテストを先に書く。全出力形式（jsonl / json・csv・md）で値が一致し、`report` コマンドで按分方式と基盤コード定義を変えて出し直せる。
- **確かめたいこと**：数字が正しく、根拠（内訳・算出方法・枠）を出力から説明できること。
- **見せるもの**：同じフィクスチャを EQUAL_REACH と CALL_COUNT で出し、`report` で出し直した結果と、日本語・英語の report.md。

## B6 — u6-entrypoint-suggester（エントリポイント候補の抽出）

- **完了の条件**：FR6.1 の受け入れ基準を満たす。出力したひな形を、そのまま `analyze` で読める。
- **確かめたいこと**：定義ファイルを作る手間が減ること。
- **見せるもの**：フィクスチャに `fsa suggest-entrypoints` を実行して出たひな形。

## B7 — u7-packaging（配布物の仕上げ）

- **完了の条件**：NFR6 を満たす。依存ライブラリを同梱した実行可能 JAR（版 0.1.0）が作れ、`java -jar` で3つの OS から起動できる。LICENSE と、同梱ライブラリのライセンス表記（NOTICE）を含む。使い方の説明とリリースの手順がある。
- **確かめたいこと**：利用者が JAR だけで使い始められること。
- **見せるもの**：JAR で `--help` と `analyze` を実行した結果。

## Construction の進め方

- 1つの Unit ずつ、その Unit の設計からコードまでを終えてから次の Unit に進みます（unit-major、直列）。Unit ごとに、完了の確認（チェックポイント）があります。
- 各 Unit の完了は、ご本人が認めた検証コマンドで確かめます。提案するコマンドは `./gradlew check` です。単体テスト、フィクスチャでの end-to-end テスト、Spotless、Error Prone、JaCoCo の行カバレッジ 80% の確認を含みます（team-practices.md）。
- 公開 OSS での解析時間（NFR1）と cloc との一致（NFR2）の実測は、Build and Test で行います。その前に検証用の OSS を選びます（requirements.md の残る課題）。
