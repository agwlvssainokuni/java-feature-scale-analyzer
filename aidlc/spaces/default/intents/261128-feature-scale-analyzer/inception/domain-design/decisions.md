# Architecture Decisions — 機能別コード規模計測ツール（Feature Scale Analyzer）

上流の成果物：`inception/requirements-analysis/requirements.md`、`inception/practices-discovery/team-practices.md`。部品の一覧は `components.md`。回答は `domain-design-questions.md`（Q1〜Q6）。

各 ADR のセキュリティ・コンプライアンスの欄は、inception の決まり（主要な設計判断にはセキュリティとコンプライアンスへの影響を書く）に従っています。このツールはローカルで完結し、ネットワークに接続しません（NFR5）。そのため、多くの判断で影響は限られます。

## ADR-001: 規模計測（①）を「行の分類」と「構造の解析」に分ける

### Status: Accepted（2026-11-28、domain-design Q1）

### Context

規模計測には、行を CODE / COMMENT / BLANK に分ける処理（FR2.1・FR2.2）と、AST でメソッドの範囲を見つけて6区分に振り分ける処理（FR2.3〜FR2.5）があります。cloc との一致（NFR2）は前者だけで決まります。AST 解析ライブラリが Java 25 の構文に完全には対応していない可能性があり（raid-log.md R-01）、解析できないファイルでも行の分類は必ず行う必要があります（FR2.6）。

### Decision

LineClassifier（AST を使わない状態機械）と StructureAnalyzer（AST でメソッドの範囲・6区分・帰属・暗黙の役割を決める）の2つの部品に分けます。StructureAnalyzer は LineClassifier の結果を受け取って振り分けます。

### Consequences

- 良い点：cloc との一致を AST と無関係にテストできます。AST が失敗しても、行の分類と総量は必ず出ます。
- 悪い点：同じファイルを2つの部品で読むため、読む回数が増えます（性能は NFR Design で確かめます）。
- セキュリティ・コンプライアンス：影響なし。

### Alternatives Rejected

- 1つの部品にまとめる：AST の構文解析に失敗したとき、行の分類まで巻き込まれやすくなるため採りません。

## ADR-002: 到達解析（②）を「コールグラフの構築」と「到達の判定」に分ける

### Status: Accepted（2026-11-28、domain-design Q2）

### Context

到達解析には、型を解決して呼び出し箇所ごとの関係を作る処理（FR3.2〜FR3.6・FR3.11）と、機能ごとにエントリポイントから辿って到達・暗黙の紐づけ・最短経路を決める処理（FR3.1・FR3.7〜FR3.10）があります。前者は難しい型の解決を含み、後者は規則の組み合わせです。

### Decision

CallGraphBuilder（全メソッドのコールグラフ）と ReachabilityAnalyzer（機能ごとの到達）に分けます。グラフは1回だけ作り、すべての機能で使い回します。

### Consequences

- 良い点：到達の規則を、手で作った小さなグラフでテストできます。機能が増えてもグラフは作り直しません。
- 悪い点：グラフ全体をメモリに持つ必要があります（約10万行の規模で問題ないかは NFR Design で確かめます）。
- セキュリティ・コンプライアンス：影響なし。

### Alternatives Rejected

- 1つの部品にまとめる：型の解決の失敗と到達の規則の誤りを切り分けにくくなるため採りません。
- 機能ごとにグラフを作る：同じ解決を機能の数だけ繰り返し、解析時間の目標（NFR1）を満たしにくいため採りません。

## ADR-003: 基盤コード定義の当てはめを按分（③）で行う

### Status: Accepted（2026-11-28、要件 FR4.9 から決まる）

### Context

基盤コード定義を変えて、解析をやり直さずに `report` コマンドで出し直せることが要件です（FR4.9）。到達解析の時点で基盤コードを外してしまうと、定義を変えたときに②をやり直す必要があります。

### Decision

到達解析は基盤コードも含めてすべて行い、AllocationEngine が按分のときに基盤コード定義を当てはめて PLATFORM 枠に入れます（FR4.1）。

### Consequences

- 良い点：基盤コード定義の見直しが速く試せます。中間データに基盤の判断が混ざりません。
- 悪い点：基盤コードを経由する到達も記録されるため、中間データが少し大きくなります。
- セキュリティ・コンプライアンス：影響なし。

### Alternatives Rejected

- 到達解析で基盤コードを外す：FR4.9 を満たせないため採りません。

## ADR-004: 中間データの形と読み書きを RunStore に集める

### Status: Accepted（2026-11-28、domain-design Q3）

### Context

①②の中間データは、analyze で書き出し、report で読み直します（FR4.9・FR5.3）。実行ID・ルールのバージョンを全レコードに付ける必要があります。

### Decision

RunStore が実行IDと実行ディレクトリを作り、中間データの形（項目の構成）を定義し、書き出しと読み直しを担います。ほかの部品は中間データの形を知りません。

### Consequences

- 良い点：analyze と report が必ず同じ形を使います。形を変えるときは RunStore だけを直します。
- 悪い点：①②の結果を RunStore の形へ詰め替える処理が要ります。
- セキュリティ・コンプライアンス：中間データにはソースコードの断片（未解決の呼び出しの式の文字列）が入りえます。出力はローカルの出力ディレクトリだけで、外部へは送りません（NFR5）。出力ディレクトリの場所と共有は利用者が管理する前提とし、ツールは出力先を外部に置かず、レポートの算出方法の節に「中間データにはソースの断片が含まれる」ことを明記します。ファイルの権限など詳しい扱いは NFR Design で決めます。

### Alternatives Rejected

- 各部品が自分の結果を書き出す：analyze と report で形がずれる危険があるため採りません。

## ADR-005: 共通の値の型を CoreModel に置く

### Status: Accepted（2026-11-28、domain-design Q4）

### Context

メソッドのシグネチャ（FR1.7）、行数の組、分数の行数（FR4.6）、枠の種類、implicitRole、到達の種別は、ほぼすべての部品で使います。仕様書 §6.3 は、出力形式を「共通の内部データモデル」から作ることを求めています。

### Decision

処理を持たない共通の部品 CoreModel に、これらの不変の値の型を置きます。等しさ・並び順・分数の計算もここで定めます。

按分の入力（AllocationInput：ファイルとメソッドの行数、機能ごとの到達、機能の一覧、基盤コードの指定）も CoreModel の値の型にします。これらは featureId・シグネチャ・パス・ruleId を値として持ち、他の部品のエンティティを参照しません。analyze では Cli が各部品の結果から、report では RunStore が中間データから、同じ AllocationInput を組み立てます。こうして AllocationEngine は CoreModel だけに依存します（ADR-008 の「値だけを受け取る」の値の持ち主は CoreModel です）。

### Consequences

- 良い点：シグネチャの正規形や分数の計算が1か所で決まり、部品の間でずれません。
- 悪い点：CoreModel を変えると多くの部品に影響します。CoreModel には値の型だけを置き、規則は入れません。
- セキュリティ・コンプライアンス：影響なし。

### Alternatives Rejected

- 各部品が自分用の型を持つ：境目の変換が増え、シグネチャの比較や分数の扱いがずれる危険があるため採りません。
- 按分の入力の型を RunStore に持たせる：AllocationEngine が RunStore に依存し、按分の規則のテストに中間データの形が入り込むため採りません。

## 追跡の範囲について

`traceability.json` では、このステージの決まりに従って機能要件（FR）だけを部品に対応づけています。非機能要件（NFR）は NFR Requirements のステージで追跡します。部品の分け方に直接効いた NFR は、次の ADR で扱っています：NFR8（疎結合）は ADR-008、NFR2（cloc との一致）は ADR-001、NFR5（ネットワークなし）は ADR-004、NFR10（安全な読み込み）は components.md の DefinitionLoader。

## ADR-006: エントリポイント候補の抽出を独立した部品にする

### Status: Accepted（2026-11-28、domain-design Q5）

### Context

`suggest-entrypoints` コマンド（FR6.1）は、到達解析や按分を使わず、アノテーションつきのメソッドを拾うだけです。拾う対象のアノテーションは、今後増える可能性があります（requirements.md A-04）。

### Decision

EntrypointSuggester を独立した部品にし、StructureAnalyzer の結果（型とメソッドのアノテーション）を使って候補を拾います。

### Consequences

- 良い点：拾う対象を増やすときは、この部品だけを直します。
- 悪い点：部品が1つ増えます。
- セキュリティ・コンプライアンス：影響なし。

### Alternatives Rejected

- CLI の中に置く：CLI がアノテーションの規則まで持つことになり、変わる理由が混ざるため採りません。

## ADR-007: 表示文言を Messages に集める

### Status: Accepted（2026-11-28、domain-design Q6）

### Context

md レポートとターミナル表示は、同じ指定で日本語と英語を切り替えます（FR5.5・FR5.6、RA-Q9）。

### Decision

Messages が言語ごとの文言を持ち、Cli と ReportWriter がそこから文言を取ります。ある言語の文言が欠けていれば、もう一方の言語を使ってその件を記録します。

### Consequences

- 良い点：表示の言語が必ずそろいます。言語の追加は1か所で済みます。
- 悪い点：文言を変えるとき、Cli と ReportWriter の両方の表示を確かめる必要があります。
- セキュリティ・コンプライアンス：影響なし。

### Alternatives Rejected

- 各部品が自分の文言を持つ：同じ言葉の訳がずれる危険があるため採りません。

## ADR-008: 解析の流れの組み立てを Cli が持ち、解析の部品どうしは必要なデータだけでつなぐ

### Status: Accepted（2026-11-28、仕様書 §7・NFR8 から決まる）

### Context

analyze と report では、呼ぶ部品と順番が違います（report は中間データから按分と出力だけを行う。FR4.9）。部品は疎結合にする必要があります（NFR8）。

### Decision

どの部品をどの順で呼ぶかは Cli が決めます。解析の部品どうしの依存は、データを使う関係（StructureAnalyzer → LineClassifier、CallGraphBuilder → StructureAnalyzer、ReachabilityAnalyzer → CallGraphBuilder、EntrypointSuggester → StructureAnalyzer）だけにします。AllocationEngine と ReportWriter は、値だけを受け取り、ソースや解析の部品に依存しません。依存の向きに循環はありません。

### Consequences

- 良い点：report コマンドは、解析の部品を一切使わずに動きます。各部品は単独でテストできます。
- 悪い点：Cli が多くの部品に依存します。Cli には流れの組み立てと表示だけを置き、規則は入れません。
- セキュリティ・コンプライアンス：影響なし。

### Alternatives Rejected

- 流れを組み立てる専用の部品を Cli と別に作る：コマンドが3つだけの初版では部品が増えるだけで利点が小さいため採りません。必要になったら Cli から切り出します。
- 各部品が次の部品を呼ぶ（数珠つなぎ）：report のように途中から始める流れが作りにくく、部品が密に結びつくため採りません。
