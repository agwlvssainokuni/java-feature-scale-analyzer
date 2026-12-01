# 業務の概要（Feature Scale Analyzer）

## 目的

Feature Scale Analyzer（コマンド名 `fsa`、版 0.1.5。`build.gradle.kts:26`。intent help-text-deps の記録ではタグ `v0.1.5` まで公開済み）は、Java のプロジェクトのソースコードを読み、**機能ごとのコードの規模**（code・comment・blank の行数）を計測するコマンドラインのツールです。機能の起点（エントリポイント）から呼び出しをたどり、各メソッドの行を機能へ按分して、次の整合が成り立つことを確かめて出力します。

> 各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量

## 利用者と使い方

- 利用者：開発者が自分の PC で手動で実行します（サーバーには置きません）。配布物は 1 つの実行可能 JAR（`java -jar feature-scale-analyzer-<版>.jar`）で、Java 25 の実行環境が必要です。
- 3 つのコマンド：
  1. `suggest-entrypoints` — ソースからエントリポイントの候補（Controller のリクエストマッピング、イベントリスナー、`@Scheduled`、Runner など）を拾い、定義ファイルのひな形を書く。
  2. `analyze` — 規模計測 → 到達解析 → 按分と合算 を行い、実行のディレクトリへ結果と中間データを書く。
  3. `report` — 保存済みの中間データから、按分の方式・基盤コード定義・形式・言語を変えて出力だけをやり直す。出力先を指定しなければ、`--run-dir` の親のディレクトリ（ふつうは元の実行と同じ出力先）に新しい実行のディレクトリを作る（`api-documentation.md`）。

## 主な機能

- Maven / Gradle のモジュールを、ビルドを実行せずファイルを読むだけで検出する。
- Java 25 までの構文の解析、行の分類（cloc と比べて検証）。
- 呼び出しの解決（ソース → 実行中の JDK → 指定した依存 JAR）と、到達できる範囲の算出。
- 按分方式 `EQUAL_REACH`・`CALL_COUNT`、分数による正確な計算と、表示の丸めの注記。
- 出力：`report.md`（6 節）、`result/*.jsonl|csv|json`、`result/reconciliation.json`、`intermediate/`。
- 言語：日本語（既定）と英語（`--lang en`）。`--help` の文は日本語だけ。

## 業務上の約束（ツールの性質）

- 解析は手元で完結し、実行時にネットワークへ接続しない。解析対象のコードや結果を外部へ送らない（project.md の Forbidden。ArchUnit で守る。`code-quality-assessment.md` 参照）。
- 解析対象のコードを読み込んだり動かしたりしない（依存 JAR はクラスファイルのバイト列として読むだけ）。
- Apache License 2.0 で公開し、同梱するライブラリは Apache-2.0 と互換のライセンス（Apache-2.0・EPL-2.0・MIT）に限る。同梱物の一覧・ライセンス・告知は、許可した一覧と NOTICE で管理する（`dependencies.md` 参照）。
- 版はセマンティックバージョニング。リリースの後は `version` をリリースした版のまま置き、次の変更を始めるときにその変更を出す版へ直接上げる（`-SNAPSHOT` は使わない。`README.md:220`）。

## 今の作業：null 安全性の確かめの導入（intent jspecify-nullaway、0.1.5 の時点）

- 目的：JSpecify（全パッケージの `package-info.java` に `@NullMarked`）と NullAway（Error Prone のプラグイン、JSpecifyMode、main のコードだけ、ERROR）をビルドに組み込む。ツールの振る舞いと解析の結果は変えない（scope refactor）。
- 今の状態：`package-info.java` は 1 つもなく、NullAway もない。JSpecify 1.0.1 は Spring 経由で既に同梱されている（`dependencies.md`）。
- NullAway を有効にしたときに直す必要がありそうな箇所の種類と量の見込み、ビルドとテストの規則で気をつけることは `code-quality-assessment.md` の「null 安全性」に一度だけまとめています。

## 0.1.5 に入れた変更（intent help-text-deps、済み）

1. `report --help` の `--output-dir` の説明を、実際の既定（`--run-dir` の親）に合わせる。
2. 同梱の guava を 33.7.2-jre から 33.8.0-jre へ（推移的に error_prone_annotations が 2.50.0 から 2.52.0）。lockfile・許可した一覧・NOTICE・設計書をそろえる。0.1.5 の時点の `gradle.lockfile` と Version Catalog はこの版になっている（`dependencies.md`）。
3. ビルドの時だけの commons-lang3 を 3.21.0 から 3.22.0 へ。Version Catalog（17 行）は 3.22.0 になっている。

(1) のコードはこの回は読み直していません。intent help-text-deps の時点で書いた触る場所と気をつけることは `code-quality-assessment.md` の「intent help-text-deps の変更で気をつけること」に残しています。

## 結果の信頼性に関わる既知の不具合と限界（intent implicit-close-abstract、0.1.3 の時点）

> この節は 0.1.3 の時点の記録です。`docs/report-guide.md`（0.1.4）は、抽象メソッドの宣言と try-with-resources の `close()` が 0.1.4 から呼び出しがあれば届くと書いています（306 行・702 行）。intent jspecify-nullaway でも呼び出しの解決の振る舞いは確かめ直していません（`SymbolSolverCallGraphBuilder` に `Kind.IMPLICIT_CLOSE` の分岐があることだけを見た）。

- **try-with-resources が暗黙に呼ぶ `close()`**：`try (Res r = ...) { ... }` の終わりに言語の決まりで呼ばれる `close()` は、ソースに呼び出しの式がないため、呼び出しとして記録されません。その `close()` と、その中からだけ呼ばれるメソッドは「未到達」に入ります。未解決にも診断にも出ません。自己計測では 3 つの `close()`（code 25 行）が当たります。
- **インタフェース・抽象クラスの抽象メソッドの宣言**：呼び出しは本体のある実装へだけつなぐため、呼ばれている抽象メソッドの宣言そのものは「未到達」に入ります。さらに、抽象メソッドが 1 つのインタフェースで、ソースのどこかにラムダかメソッド参照があると、実装が見つからない呼び出しを、辺にも未解決にもせずに黙って捨てます（例：`VerboseLogging#enable()` はラムダで実装され、`AnalyzeCommand` から呼ばれているのに、何も記録されない）。自己計測では 30 メソッド・39 行が当たり、`cli/VerboseLogging.java`・`callgraph/CallEdgeContributor.java` はファイルごと「未到達」です。
- **文書と文の誤記**：設定ファイルは `.json` も読むのに、拡張子の誤りの文と `--config` の説明・README は YAML だけを書いている。README の出力の表に「`reconciliation.json` と `intermediate/` は `--format` によらず必ず書く」がない。`core` の enum などの Javadoc に、作る途中の「u1 では〜」という古い記述が残る。（0.1.4 の時点では、`--config` の説明は「YAML / JSON」、README の見出しも「（YAML / JSON）」、出力の表にも「`--format` によらず必ず書く」があることを intent help-text-deps で見た。）
- **ローカルの enum**：メソッドの中で enum を宣言したファイルは、構文を解析できず、ファイル全体が「解析不可」の枠に入ります（使っている JavaParser 3.28.2 の限界）。0.1.3 で README の「既知の限界」に書かれました。

原因・直し方の候補・誤記の一覧は `code-quality-assessment.md` に一度だけまとめています。

前の 3 つの不具合は直りました（同じファイルの「修正済み」の節）：クラスの中に入れ子になった enum の `this(...)` が外側のクラスのコンストラクタへの辺になっていたもの（0.1.3、intent enum-ctor-cleanup）、compact constructor を持つ record の `new` が呼び出しとして記録されず約 930 の code の行が「未到達」に入っていたもの（0.1.2、intent record-ctor-edges）と、型の解決の部品がなく record などの解決が系統的に失敗していたもの（0.1.1、intent symbol-resolver-fix）。

## ツール自身のコードの後片付け（intent enum-ctor-cleanup、0.1.3 で済み）

ツール自身を計測すると（`samples/self-analysis/`）、「未到達」に、本体からは呼ばれずテストだけが使う古い形のコンストラクタや作り方の補助が残っていました。0.1.3 でそのうち 16 件を消し、自己計測の「未到達」は code 452.46 行から 216.20 行（1.5%）になりました。残る「未到達」の多くは、上の暗黙の `close()` と抽象メソッドの宣言です（`code-quality-assessment.md` の「技術的な負債」）。

## この記録を作った作業との関係

- 最初の全体の記録は intent `guava-cve-fix`（scope `security-patch`）の Reverse Engineering で作りました。同梱している guava の脆弱性（GHSA-xxph-c9ww-hj94）への対策で、依存の解決と同梱物の管理の仕組みが中心でした（`dependencies.md`）。その対策は済んでいます（guava 33.7.2-jre、0.1.5 で 33.8.0-jre）。
- intent `symbol-resolver-fix`（scope `bugfix`）と intent `record-ctor-edges`（scope `bugfix`）の焦点の走査で、構造の解析（`cherry.fsa.structure`）と呼び出しの解決（`cherry.fsa.callgraph`）を読み直して足しました。どちらの不具合も直っています（0.1.1・0.1.2）。
- intent `enum-ctor-cleanup`（scope `bugfix`）の焦点の走査で、0.1.2 の時点の呼び出しの解決の `this(...)` の扱いと、使われない互換のコードを読み、enum の不具合・ローカルの enum の限界・後片付けの候補を足しました。
- intent `implicit-close-abstract`（scope `bugfix`）の焦点の走査で、0.1.3 の時点の `callgraph`・`reach`・`core`・`cli`・`definition` と README・`docs/` を読み、暗黙の `close()`・抽象メソッドの宣言の 2 つの不具合と、文書と文の誤記の一覧を足しました。
- intent `help-text-deps`（scope `bugfix`）の焦点の走査で、0.1.4 の時点の `ReportCommand`・ビルドの定義・`buildSrc`・Version Catalog・許可した一覧・NOTICE・`BootJarContentsTest`・README・設計書 `docs/spec/`（18 章が中心）を読み、0.1.5 の 3 つの変更が触る場所を足しました。
- この版は intent `jspecify-nullaway`（scope `refactor`）の焦点の走査で、0.1.5 の時点のビルドの定義（Error Prone の設定・依存の構成）と `src/main/java/` の全体を null の扱いの観点で読み、`code-quality-assessment.md` の「null 安全性」と、`technology-stack.md`・`dependencies.md` の JSpecify と NullAway の記述、版の更新（0.1.5 の時点の値）を足しました。そのほかの部分は前回までの記録を引き継いでいます（`reverse-engineering-timestamp.md` の範囲を参照）。
