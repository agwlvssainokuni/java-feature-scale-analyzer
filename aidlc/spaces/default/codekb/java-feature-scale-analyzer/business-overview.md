# 業務の概要（Feature Scale Analyzer）

## 目的

Feature Scale Analyzer（コマンド名 `fsa`、版 0.1.2）は、Java のプロジェクトのソースコードを読み、**機能ごとのコードの規模**（code・comment・blank の行数）を計測するコマンドラインのツールです。機能の起点（エントリポイント）から呼び出しをたどり、各メソッドの行を機能へ按分して、次の整合が成り立つことを確かめて出力します。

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

## 結果の信頼性に関わる既知の不具合と限界（intent enum-ctor-cleanup）

- **入れ子の enum のコンストラクタの `this(...)`**：クラスの中に入れ子になった enum で、コンストラクタが `this(...)` で別のコンストラクタに委ねると、外側のクラスに引数の合うコンストラクタがある場合に、委ねる先が外側のクラスのコンストラクタと記録されます。その結果、外側のクラスのコンストラクタが機能に入り、enum の委ねる先のコンストラクタは「未到達」になります。未解決の件数には表れません。最上位の enum、record・interface・enum の中の enum、enum 定数の作成は正しく扱われます。
- **ローカルの enum**：メソッドの中で enum を宣言したファイルは、構文を解析できず、ファイル全体が「解析不可」の枠に入ります（使っている JavaParser 3.28.2 の限界）。利用者向けの説明（README の「既知の限界」）にはまだ書かれていません。

原因と直し方の候補は `code-quality-assessment.md` に一度だけまとめています。

前の 2 つの不具合は直りました（同じファイルの「修正済み」の節）：compact constructor を持つ record の `new` が呼び出しとして記録されず約 930 の code の行が「未到達」に入っていたもの（0.1.2、intent record-ctor-edges）と、型の解決の部品がなく record などの解決が系統的に失敗していたもの（0.1.1、intent symbol-resolver-fix）。

## ツール自身のコードの後片付けの候補（intent enum-ctor-cleanup）

ツール自身を計測すると（`samples/self-analysis/`）、「未到達」に、本体からは呼ばれずテストだけが使う古い形のコンストラクタや作り方の補助、どこからも使われない小さなメソッドが残っています。利用者から見た振る舞いには関係しませんが、自己計測の「未到達」を大きく見せます。一覧と、消してよいかの判断は `code-quality-assessment.md` の「技術的な負債」にあります。

## この記録を作った作業との関係

- 最初の全体の記録は intent `guava-cve-fix`（scope `security-patch`）の Reverse Engineering で作りました。同梱している guava の脆弱性（GHSA-xxph-c9ww-hj94）への対策で、依存の解決と同梱物の管理の仕組みが中心でした（`dependencies.md`）。その対策は済んでいます（guava 33.7.2-jre）。
- intent `symbol-resolver-fix`（scope `bugfix`）と intent `record-ctor-edges`（scope `bugfix`）の焦点の走査で、構造の解析（`cherry.fsa.structure`）と呼び出しの解決（`cherry.fsa.callgraph`）を読み直して足しました。どちらの不具合も直っています（0.1.1・0.1.2）。
- この版は intent `enum-ctor-cleanup`（scope `bugfix`）の焦点の走査で、0.1.2 の時点の呼び出しの解決の `this(...)` の扱いと、使われない互換のコードを読み、enum の不具合・ローカルの enum の限界・後片付けの候補を足しました。そのほかの部分は前回までの記録を引き継いでいます（`reverse-engineering-timestamp.md` の範囲を参照）。
