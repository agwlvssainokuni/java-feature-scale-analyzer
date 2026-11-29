# 業務の概要（Feature Scale Analyzer）

## 目的

Feature Scale Analyzer（コマンド名 `fsa`、版 0.1.0）は、Java のプロジェクトのソースコードを読み、**機能ごとのコードの規模**（code・comment・blank の行数）を計測するコマンドラインのツールです。機能の起点（エントリポイント）から呼び出しをたどり、各メソッドの行を機能へ按分して、次の整合が成り立つことを確かめて出力します。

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

## 結果の信頼性に関わる既知の不具合（intent symbol-resolver-fix）

このツール自身のリポジトリを解析すると、未解決の呼び出しが 2,896 件（うち `RESOLVER_ERROR` 2,261 件）になり、全体の行の約 62% が「未到達」の枠に入ります。record の読み出し（`file.relativePath()` など）や JDK の呼び出し（`Objects.requireNonNull(...)` など）の型の解決が系統的に失敗し、機能からの到達が途中で切れるためです。機能ごとの規模が小さく、未到達の枠が大きく出るので、record を多く使うプロジェクトでは結果をそのまま信頼できません。原因と直し方の候補は `code-quality-assessment.md` に一度だけまとめています。

## この記録を作った作業との関係

- 最初の全体の記録は intent `guava-cve-fix`（scope `security-patch`）の Reverse Engineering で作りました。同梱している guava の脆弱性（GHSA-xxph-c9ww-hj94）への対策で、依存の解決と同梱物の管理の仕組みが中心でした（`dependencies.md`）。その対策は済んでいます（guava 33.7.2-jre）。
- この版は intent `symbol-resolver-fix`（scope `bugfix`）の焦点の走査で、構造の解析（`cherry.fsa.structure`）と呼び出しの解決（`cherry.fsa.callgraph`）を読み直して足しました。そのほかの部分は前回の記録を引き継いでいます（`reverse-engineering-timestamp.md` の範囲を参照）。
