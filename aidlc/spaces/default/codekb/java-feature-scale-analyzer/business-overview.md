# 業務の概要（Feature Scale Analyzer）

## 目的

Feature Scale Analyzer（コマンド名 `fsa`、版 0.1.1）は、Java のプロジェクトのソースコードを読み、**機能ごとのコードの規模**（code・comment・blank の行数）を計測するコマンドラインのツールです。機能の起点（エントリポイント）から呼び出しをたどり、各メソッドの行を機能へ按分して、次の整合が成り立つことを確かめて出力します。

> 各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量

## 利用者と使い方

- 利用者：開発者が自分の PC で手動で実行します（サーバーには置きません）。配布物は 1 つの実行可能 JAR（`java -jar feature-scale-analyzer-<版>.jar`）で、Java 25 の実行環境が必要です。
- 3 つのコマンド：
  1. `suggest-entrypoints` — ソースからエントリポイントの候補（Controller のリクエストマッピング、イベントリスナー、`@Scheduled`、Runner など）を拾い、定義ファイルのひな形を書く。
  2. `analyze` — 規模計測 → 到達解析 → 按分と合算 を行い、実行のディレクトリへ結果と中間データを書く。
  3. `report` — 保存済みの中間データから、按分の方式・基盤コード定義・形式・言語を変えて出力だけをやり直す。

## 主な機能

- Maven / Gradle のモジュールを、ビルドを実行せずファイルを読むだけで検出する。
- Java 25 までの構文の解析、行の分類（cloc と比べて検証）。
- 呼び出しの解決（ソース → 実行中の JDK → 指定した依存 JAR）と、到達できる範囲の算出。
- 按分方式 `EQUAL_REACH`・`CALL_COUNT`、分数による正確な計算と、表示の丸めの注記。
- 出力：`report.md`（6 節）、`result/*.jsonl|csv|json`、`result/reconciliation.json`、`intermediate/`。
- 言語：日本語（既定）と英語（`--lang en`）。

## 業務上の約束（ツールの性質）

- 解析は手元で完結し、実行時にネットワークへ接続しない。解析対象のコードや結果を外部へ送らない（project.md の Forbidden。ArchUnit で守る。`code-quality-assessment.md` 参照）。
- 解析対象のコードを読み込んだり動かしたりしない（依存 JAR はクラスファイルのバイト列として読むだけ）。
- Apache License 2.0 で公開し、同梱するライブラリは Apache-2.0 と互換のライセンス（Apache-2.0・EPL-2.0・MIT）に限る。同梱物の一覧・ライセンス・告知は、許可した一覧と NOTICE で管理する（`dependencies.md` 参照）。

## 結果の信頼性に関わる既知の不具合（intent record-ctor-edges）

このツール自身のリポジトリを解析すると、compact constructor（`record R(...) { R { ... } }` の形）を持つ record を `new R(...)` で作る呼び出しが、呼び出しとしても未解決としても記録されずに消えます。本体の record のコンストラクタ 77 のうち 68 に呼び出し元がなく、約 930 の code の行が「未到達」の枠に入ります。未解決の件数には表れないため、利用者からは気づきにくい取りこぼしです。record を多く使い、compact constructor で値を確かめるプロジェクトほど、機能ごとの規模が小さく、未到達の枠が大きく出ます。原因と直し方の候補は `code-quality-assessment.md` に一度だけまとめています。

前の不具合（構文木に型の解決の部品がなく、record の読み出しや JDK の呼び出しの解決が系統的に失敗して全体の約 62% が未到達になっていたもの。intent symbol-resolver-fix）は 0.1.1 で直りました（同じファイルの「修正済み」の節）。

## この記録を作った作業との関係

- 最初の全体の記録は intent `guava-cve-fix`（scope `security-patch`）の Reverse Engineering で作りました。同梱している guava の脆弱性（GHSA-xxph-c9ww-hj94）への対策で、依存の解決と同梱物の管理の仕組みが中心でした（`dependencies.md`）。その対策は済んでいます（guava 33.7.2-jre）。
- 前の版は intent `symbol-resolver-fix`（scope `bugfix`）の焦点の走査で、構造の解析（`cherry.fsa.structure`）と呼び出しの解決（`cherry.fsa.callgraph`）を読み直して足しました。その不具合は 0.1.1 で直っています。
- この版は intent `record-ctor-edges`（scope `bugfix`）の焦点の走査で、同じ 2 つの部品を 0.1.1 の時点で読み直し、compact constructor の呼び出しが消える不具合を足しました。そのほかの部分は前回までの記録を引き継いでいます（`reverse-engineering-timestamp.md` の範囲を参照）。
