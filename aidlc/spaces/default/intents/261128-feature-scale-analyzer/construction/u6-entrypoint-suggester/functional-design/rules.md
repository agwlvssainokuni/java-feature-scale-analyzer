# Business Rules — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`inception/units-generation/unit-of-work.md`（U6 の範囲：FR6.1）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR6.1、仮定 A-04、NFR3）、`inception/domain-design/components.md`（EntrypointSuggester・EntrypointCandidate、ADR-006）、`inception/contract-design/contract-summary.md`（C6、E1 の suggest-entrypoints、E2）。回答は `functional-design-questions.md`（Q1〜Q3、すべて A）。エンティティは `entities.md`。

契約 C6 のインターフェース（`EntrypointSuggester.suggest(StructureResult)`・`writeTemplate(List<EntrypointCandidate>, Path)`）は変えません。候補は u2 の StructureResult から拾い、到達解析と按分は使いません（ADR-006）。候補かどうかは MethodUnit のアノテーションと TypeUnit の型の情報（FQCN）で決め、説明のパス（アノテーションの属性の値）だけは StructureResult の `parsed`（ParsedSources。契約 C2 で EntrypointSuggester が使ってよいとしたもの）の構文木から読みます（BR3.1）。

## Rules

```yaml
# source-of-truth: u6-entrypoint-suggester の業務規則
rules:
  # BR1 候補の拾い方（FR6.1、Q3）
  - id: BR1.1
    statement: アノテーションは import から FQCN に解決して比べ、ソースの中の合成アノテーションも推移的にたどる
    category: calculation
    applies_to: EntrypointCandidate
    trigger: 候補を拾うとき
    logic: >
      メソッドと型のアノテーションは u2 が FQCN に解決したもの（MethodUnit.annotations・TypeUnit.annotations）を使う。
      解析対象のソースのアノテーション型（@interface）のうち、下の標準のアノテーションのどれかを付けたものは、その標準のアノテーションと同じものとして扱う。
      合成アノテーションに付いた合成アノテーションも、たどれるだけたどる（同じ型を二度たどらないので循環しても終わる。Q3）。
    violation: なし
    source: FR6.1、Q3
  - id: BR1.2
    statement: Controller のリクエストマッピング付きメソッドを候補にする
    category: calculation
    applies_to: EntrypointCandidate
    trigger: メソッドごと
    logic: >
      メソッドに org.springframework.web.bind.annotation の RequestMapping・GetMapping・PostMapping・PutMapping・DeleteMapping・PatchMapping のどれか（BR1.1 の合成を含む）が付き、
      かつ宣言した型に org.springframework.stereotype.Controller か org.springframework.web.bind.annotation.RestController（BR1.1 の合成を含む）が付いているとき。
      型にだけ付いた RequestMapping は候補にしない（メソッドではないため）。
    violation: なし
    source: FR6.1
  - id: BR1.3
    statement: イベントリスナーと定期実行のメソッドを候補にする
    category: calculation
    applies_to: EntrypointCandidate
    trigger: メソッドごと
    logic: >
      メソッドに org.springframework.context.event.EventListener、org.springframework.transaction.event.TransactionalEventListener、
      org.springframework.scheduling.annotation.Scheduled か Schedules（BR1.1 の合成を含む）が付いているとき。型の印（Component など）は問わない（@Bean で登録される型もあるため）。
    violation: なし
    source: FR6.1、Q3
  - id: BR1.4
    statement: CommandLineRunner・ApplicationRunner を実装したクラスの run を候補にする
    category: calculation
    applies_to: EntrypointCandidate
    trigger: 型ごと
    logic: >
      型の親の型（TypeUnit.supertypes をソースの中で推移的にたどる）に org.springframework.boot.CommandLineRunner か org.springframework.boot.ApplicationRunner があり、
      その型がインターフェースでなく（TypeUnit.isInterface が false）、本体のある（MethodUnit.hasBody）run(java.lang.String[])（CommandLineRunner）か run(org.springframework.boot.ApplicationArguments)（ApplicationRunner）を宣言しているとき。
      抽象クラスの本体のある run も候補にする（子のクラスで動く run は、その宣言の行を持つため。抽象かどうかは型の情報にないので見ない）。
      親のクラスから受け継いだ run は、run を宣言したクラスの側で1回だけ候補にする。
    violation: なし
    source: FR6.1
  - id: BR1.5
    statement: 候補にしないもの
    category: validation
    applies_to: EntrypointCandidate
    trigger: 候補を拾うとき
    logic: >
      本体のないメソッド（MethodUnit.hasBody が false：抽象・インターフェースのメソッド）、解析できなかったファイル（FileMeasurement.parseStatus が UNPARSED）のメソッド（そもそも MethodUnit がない）。
      テストコードは、ProjectScanner の既定のとおり列挙されない（--include-tests を付けたときだけ対象）。
    violation: なし
    source: FR6.1
  - id: BR1.6
    statement: 1つのメソッドは1つの候補にし、当てはまる種類が複数なら決まった順で1つを選ぶ
    category: calculation
    applies_to: EntrypointCandidate.triggerKind
    trigger: 1つのメソッドが複数の規則に当てはまるとき
    logic: REQUEST_MAPPING → EVENT_LISTENER → SCHEDULED → RUNNER の順で先のもの。triggerAnnotation には、メソッドに実際に付いていたアノテーション（合成ならその FQCN）を記録する
    violation: なし
    source: FR6.1

  # BR2 機能 ID の付け方（Q1・Q2）
  - id: BR2.1
    statement: 1つの候補のメソッドを1つの機能にする
    category: calculation
    applies_to: EntrypointCandidate
    trigger: ひな形を作るとき
    logic: 機能ごとの entrypoints は1件（Q2）。まとめるのは利用者がひな形を直して行う
    violation: なし
    source: Q2
  - id: BR2.2
    statement: 仮の機能 ID は、クラスの単純名とメソッド名を大文字の _ 区切りにしてつないだもの
    category: calculation
    applies_to: EntrypointCandidate.suggestedFeatureId
    trigger: 候補ごと
    logic: >
      クラスの単純名は、宣言した型の FQCN の最後の . と $ の後ろ。単語の区切りは、小文字か数字の後の大文字、と、大文字の並びの最後の大文字の後に小文字が続くところ（OrderController → ORDER_CONTROLLER、HTTPClient → HTTP_CLIENT）。
      英数字以外は _ にし、続く _ は1つにまとめ、前後の _ は除く。<init> は INIT にする。例：OrderController#place → ORDER_CONTROLLER_PLACE。
      64 文字を超えるときは、BR2.3 の後ろの付け足しの分を残して切る（E2 の featureId の決まり：英数字・_・-、1〜64 文字）。
    violation: なし
    source: Q1、E2
  - id: BR2.3
    statement: 同じ ID になるものには _2・_3 …を付ける
    category: calculation
    applies_to: EntrypointCandidate.suggestedFeatureId
    trigger: ID が重なるとき（オーバーロード、別のパッケージの同じ名前のクラスなど）
    logic: 候補をシグネチャの辞書順に並べ、最初のものはそのまま、2つめから _2・_3 …を付ける。付けた ID がほかの ID と重なれば、重ならない次の番号にする
    violation: なし
    source: Q1

  # BR3 ひな形の出力（E2、FR6.1 の受け入れ基準）
  - id: BR3.1
    statement: ひな形は E2 の形の YAML で、そのまま analyze に渡して読める
    category: constraint
    applies_to: ひな形
    trigger: 出力するとき
    logic: >
      schemaVersion は "1.0"。features は候補のシグネチャの辞書順。各機能は featureId（BR2）、description、entrypoints（method にメソッドのシグネチャを FR1.7 の正規形で、引数つきで書く。オーバーロードを取り違えないように）。
      description は「GET /orders/{id}」「@EventListener」「@Scheduled」「CommandLineRunner」のような入口の説明。
      リクエストマッピングのパスと HTTP のメソッドは、ParsedSources の構文木から読む：MethodUnit の relativePath の構文木の中で、`ParsedSources.signatureOf` がその候補のシグネチャになるメソッドの宣言と、宣言した型の宣言（`typeDeclaration`）を見つけ、
      それぞれのマッピングのアノテーションの value / path（文字列のリテラルか、文字列のリテラルの並びの最初）を読んで、型の分 + メソッドの分をつなぐ。HTTP のメソッドは GetMapping などの名前か、RequestMapping の method 属性の RequestMethod の名前。
      合成アノテーションのときは、メソッドに付いた合成アノテーションの属性ではなく、その合成アノテーション型の宣言（ソースの @interface）に付いた標準のマッピングのアノテーションの value / path を読む（たどった先の最初のもの）。
      文字列のリテラルでない（定数・式）か見つからなければ、パスを書かず種類の名前だけにする。構文木を読むのは u2 の構文解析の専用スレッドの上（`ParsedSources.onParserThread`）。説明に入れる値は DisplayText で加工する（u4）。
      先頭に、ツールの版と「機能 ID と説明は仮の値です。直してから使ってください」という YAML のコメントを書く（日時は書かない。同じ入力なら同じ出力。NFR3）。
      文字列は YAML の型の指定（タグ）を使わずに書き、必要なら引用する（u4 の安全な読み込みで読める形）。文字コードは UTF-8、改行は LF。
    violation: なし
    source: FR6.1、E2、NFR3
  - id: BR3.2
    statement: 出力先にファイルが既にあれば、上書きせずに入力の誤りにする
    category: validation
    applies_to: ひな形
    trigger: 出力するとき
    logic: >
      E1 のとおり終了コード 1（ファイル・理由・直し方：別の --output を指定するか、既存のファイルを消す）。出力先のディレクトリがなければ入力の誤り。
      書くときは、同じディレクトリの一時ファイルに書いてから出力先の名前を付け、名前を付ける時点で別のファイルができていれば、上書きせず入力の誤り（終了コード 1）にする。
      書き方（一時ファイルの作り方・名前の付け方・失敗のときの後始末）は NFR Design の `construction/u6-entrypoint-suggester/nfr-design/security-design.md` の 2 を正とする（`Files.move` の `ATOMIC_MOVE` は既存のファイルを置き換えうるので使わない。NFR Requirements のレビューで改めた）。
    violation: 入力の誤り（終了コード 1）
    source: E1
  - id: BR3.3
    statement: 候補がなければ「候補なし」と表示し、空のひな形を出力して終了コード 0
    category: calculation
    applies_to: ひな形
    trigger: 候補が0件のとき
    logic: >
      空のひな形は features: [] の YAML（先頭のコメントに「候補がありませんでした。機能を手で書いてください」）。
      u4 のエントリポイント定義は features を1件以上求めるため、空のひな形はそのままでは analyze に渡せない（直して使う前提。FR6.1 の2つめの受け入れ基準は出力までを求める）。
    violation: なし
    source: FR6.1

  # BR4 コマンド（E1 の suggest-entrypoints）
  - id: BR4.1
    statement: suggest-entrypoints は、設定を決め、対象ファイルを列挙して構造を解析し、候補を拾ってひな形を書く
    category: calculation
    applies_to: Cli
    trigger: コマンドの実行
    logic: >
      設定は u4 の SettingsResolver で決める（--project-root は必須、--output・--config・--include-tests・--module・--exclude-module・--exclude・--lang）。
      流れは ProjectScanner → LineClassifier → StructureAnalyzer → EntrypointSuggester（到達解析と按分は動かさない）。入力の誤りは u4 のとおり最大 20 件を表示して終了コード 1、出力は作らない。
      標準出力には進み具合と、種類ごとの候補の数、書いたファイルのパスを出す。解析できなかったファイルがあれば、その数を出す（そのファイルの候補は拾えないため）。
    violation: なし
    source: E1、FR7.1
```

## Assumptions

- BR1.2 で、インターフェースのメソッドに付いたリクエストマッピング（Controller がそのインターフェースを実装する書き方）は拾いません。初版で拾う対象を、Controller のクラスに書かれたメソッドに限ります（A-04 と同じく、定義ファイルには手で書けます）。
- BR1.4 で、`@Bean` のメソッドがラムダで返す CommandLineRunner・ApplicationRunner は拾いません（実装したクラスがないため）。
- BR3.3 の空のひな形は、そのままでは analyze に渡せません（u4 の決まり）。FR6.1 の2つめの受け入れ基準は「空のひな形を出力して終了コード 0」までを求めると解釈しました。
