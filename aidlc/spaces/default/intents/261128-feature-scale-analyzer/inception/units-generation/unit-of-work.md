# Units of Work — 機能別コード規模計測ツール（Feature Scale Analyzer）

上流の成果物：`inception/domain-design/components.md`（13 部品）、`inception/domain-design/decisions.md`（ADR-001〜ADR-008）、`inception/requirements-analysis/requirements.md`（FR1〜FR7、NFR1〜NFR10）。回答は `units-generation-questions.md`（Q1〜Q3、計画の承認済み）。依存関係は `unit-of-work-dependency.md`、要件との対応は `unit-of-work-story-map.md`。

## 全体の方針

- 配布は1つの実行可能 JAR です（team-practices.md）。Unit は別々に配置するものではなく、同じ JAR に入るコードのまとまりです。
- u1 は最初の細い一本（walking skeleton）です。全部品を最小の実装で通し、小さなフィクスチャ1つで ①→②→③→md 出力までを実際に動かします。u2 以降は、部品のまとまりごとに要件を満たすところまで深めます。
- 共通の値の型（CoreModel）は u1 で要件の全体に合わせて定義します。後の Unit で型を足す必要が出たら、その Unit で追加します。

## Unit の一覧

| Unit ID | Directory | 名前 | 種類 | 配置 | 大きさ |
|---|---|---|---|---|---|
| U1 | u1-walking-skeleton | 最初の細い一本 | service | 実行可能 JAR の本体（embedded） | L |
| U2 | u2-size-measurement | 規模計測①の完成 | library | 同じ JAR に入る（embedded） | M |
| U3 | u3-call-graph | 到達解析②の完成 | library | 同じ JAR に入る（embedded） | L |
| U4 | u4-inputs | 入力の完成 | library | 同じ JAR に入る（embedded） | M |
| U5 | u5-allocation-output | 按分と出力③の完成 | library | 同じ JAR に入る（embedded） | L |
| U6 | u6-entrypoint-suggester | エントリポイント候補の抽出 | library | 同じ JAR に入る（embedded） | S |
| U7 | u7-packaging | 配布物の仕上げ | packaging | 配布物（standalone の実行可能 JAR） | S |

## U1 u1-walking-skeleton — 最初の細い一本

- **説明**：全部品を最小で通す一本。`fsa analyze` で小さなフィクスチャ（1モジュール、Controller から Service への直接の呼び出しを持つ）を解析し、EQUAL_REACH で按分して md レポートを出し、総量の整合が OK になるところまでを動かします。
- **含む部品と範囲**：
  - CoreModel：シグネチャの正規形（FR1.7）、行数の組、分数の行数（FR4.6）、枠の種類、implicitRole、到達の種別、按分の入力（AllocationInput）の型
  - Cli：`analyze` だけ。主要な引数（対象・エントリポイント定義・出力先）、進み具合と要約の表示（日本語）、終了コード 0 / 2
  - ProjectScanner：ルート直下を1モジュールとして `.java` を列挙
  - LineClassifier：基本の分類（行コメント・ブロックコメント・空行・文字列の中の記号）
  - StructureAnalyzer：AST によるメソッドの範囲と6区分（通常のメソッドとコンストラクタ）
  - DefinitionLoader：YAML のエントリポイント定義だけ
  - CallGraphBuilder：同じモジュール内の直接の呼び出し
  - ReachabilityAnalyzer：直接の到達
  - AllocationEngine：EQUAL_REACH、メソッド外の行の按分、UNREACHED / UNATTRIBUTED、総量の整合
  - RunStore：実行ディレクトリと実行ID
  - ReportWriter：md の総量の整合と機能別の規模の節
  - Messages：日本語の文言
  - ビルド：Gradle（Kotlin DSL）、Java 25 の toolchain、Spotless（palantir-java-format・ライセンスヘッダー）、Error Prone、JaCoCo（行 80%）、`.editorconfig` / `.gitattributes`
  - CI：GitHub Actions で macOS / Windows / Linux の `./gradlew check`
- **担うこと**：部品のつながりと、総量の整合を最初に確かめること。AST 解析ライブラリの Java 25 対応を早く確かめること（raid-log.md R-01）。
- **実装上の注意**：按分と総量の整合のテストを先に書きます（team-practices.md の Testing Posture）。各部品は、後の Unit で深めやすいよう、境界（入出力の型）を要件に合わせて作ります。

## U2 u2-size-measurement — 規模計測①の完成

- **説明**：LineClassifier と StructureAnalyzer を要件どおりに仕上げます。
- **範囲**：テキストブロック・文字リテラル・エスケープ・BOM・CRLF・不正な文字コード（FR2.1・FR2.2・NFR4・NFR9）、メソッドの範囲の全規則（アノテーション・本体のないメソッド・default メソッド・record・enum・入れ子。FR2.3）、コメント・空行の帰属（FR2.4）、implicitRole の判定（FR2.5）、解析不可ファイル（FR2.6）、型の情報（TypeUnit）。
- **担うこと**：cloc との一致（NFR2）の境界のテスト。
- **実装上の注意**：cloc と比べる境界ケースのフィクスチャを用意します。

## U3 u3-call-graph — 到達解析②の完成

- **説明**：CallGraphBuilder と ReachabilityAnalyzer を要件どおりに仕上げます。
- **範囲**：モジュールをまたぐ解決と循環（FR3.1）、呼び出し箇所の記録（FR3.2）、ラムダ・無名クラス・メソッド参照・初期化（FR3.3）、インターフェース・親クラス経由（FR3.4）、呼び出しを補う差し込み口（FR3.5）、未解決（FR3.6）、未到達（FR3.7）、暗黙の紐づけ（FR3.8）、到達の種別（FR3.9）、最短経路（FR3.10）、依存 JAR（FR3.11）。
- **担うこと**：型の解決の精度と、到達の規則。
- **実装上の注意**：到達の規則は、手で作った小さなグラフでもテストします（ADR-002）。暗黙の紐づけとインターフェース経由の呼び出しには、u2 の implicitRole と型の情報を使います。性能の目標（NFR1：約10万行を10分以内）を、グラフの持ち方と型の解決の方式の設計上の制約とします。

## U4 u4-inputs — 入力の完成

- **説明**：DefinitionLoader・ProjectScanner と、Cli の設定まわりを要件どおりに仕上げます。
- **範囲**：Maven / Gradle のモジュール検出と除外（FR1.1）、エントリポイント定義の JSON / YAML と多対多（FR1.2）、基盤コード定義の JSON / YAML / CSV（FR1.3）、引数と設定ファイルの優先順位（FR1.4）、除外とテストコード（FR1.5）、入力の誤り（FR1.6）、シグネチャの正規形の解釈（FR1.7）、安全な読み込み（NFR10）。
- **担うこと**：利用者が書くファイルと、対象リポジトリの構成の読み取り。
- **実装上の注意**：Maven 構成と Gradle 構成のマルチモジュールのフィクスチャを用意します。

## U5 u5-allocation-output — 按分と出力③の完成

- **説明**：AllocationEngine・RunStore・ReportWriter・Messages と、Cli の `report` コマンドを要件どおりに仕上げます。
- **範囲**：基盤・共通枠（FR4.1）、EQUAL_REACH と CALL_COUNT（FR4.2・FR4.3）、メソッド外の行（FR4.4）、各枠（FR4.5）、総量の整合と表示の丸め（FR4.6）、機能ごとの内訳（FR4.7）、整合しないとき（FR4.8）、`report` コマンド（FR4.9）、出力先（FR5.1）、全出力形式（FR5.2）、中間データ（FR5.3）、csv（FR5.4）、md の6節と英語（FR5.5）、ターミナル表示の言語（FR5.6）、サブコマンドと終了コード（FR7.1・FR7.2）。
- **担うこと**：数字の正しさと、その説明（根拠を求める側が重視する内訳・算出方法・枠）。
- **実装上の注意**：按分の規則と総量の整合のテストを先に書きます。全出力形式で値が一致することを end-to-end で確かめます。性能の目標（NFR1）を、按分と出力の計算量の設計上の制約とします。

## U6 u6-entrypoint-suggester — エントリポイント候補の抽出

- **説明**：EntrypointSuggester と、Cli の `suggest-entrypoints` コマンドを作ります。
- **範囲**：FR6.1（拾う対象のアノテーション、ひな形の YAML、候補なし）。
- **担うこと**：定義ファイルを作る手間を減らすこと。
- **実装上の注意**：出力したひな形を、そのまま DefinitionLoader で読めることを確かめます。

## U7 u7-packaging — 配布物の仕上げ

- **説明**：配布物を作ります。
- **範囲**：依存ライブラリを同梱した実行可能 JAR、LICENSE（Apache License 2.0）と同梱ライブラリのライセンス表記（NOTICE）、`--help` と使い方の説明、バージョン 0.1.0、リリースの手順（タグ `vX.Y.Z`）。
- **担うこと**：`java -jar` で3つの OS から起動できること（team-practices.md の Deployment）。
- **実装上の注意**：同梱するライブラリのライセンスが Apache License 2.0 と互換であることを確かめます（project.md の Mandated）。

## 非機能要件の扱い

NFR1（性能）は u3・u5 の設計上の制約とし、NFR2（cloc との一致）は u2 で境界のテストを行います。どちらも公開 OSS での実測は Build and Test で行います（requirements.md の残る課題）。NFR3〜NFR10 は、関係する Unit の範囲に含めています（`unit-of-work-story-map.md`）。
