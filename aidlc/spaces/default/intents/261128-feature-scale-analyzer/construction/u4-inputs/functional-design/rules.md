# Business Rules — u4-inputs（入力の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U4 の範囲：FR1.1〜FR1.7・NFR10）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR1・NFR10）、`inception/domain-design/components.md`（ProjectScanner・DefinitionLoader・Cli）、`inception/contract-design/contract-summary.md`（C1・C4・C7・E1〜E4）。回答は `functional-design-questions.md`（Q1〜Q6、すべて A）。エンティティは `entities.md`。

u1 の最小版（対象ルートを1つのモジュールとして列挙、YAML のエントリポイント定義だけ、最初の誤り1つで終了）を要件どおりに仕上げます。契約 C4 のインターフェース（`ProjectScanner.scan(ScanRequest)`、`DefinitionLoader.loadEntrypoints(Path)`・`loadPlatformRules(Path)`）は変えません。

## Rules

```yaml
# source-of-truth: u4-inputs の業務規則
rules:
  # BR1 モジュールの検出と選択（ProjectScanner。FR1.1）
  - id: BR1.1
    statement: モジュールは、ビルド定義のファイルを読むだけで検出する（Maven も Gradle も実行しない）
    category: constraint
    applies_to: Module
    trigger: scan のはじめ
    logic: >
      対象ルートの pom.xml を見つければ Maven の検出（BR1.2）、settings.gradle か settings.gradle.kts を見つければ
      Gradle の検出（BR1.3）を行う。両方あれば両方を行い、同じディレクトリのモジュールは1つにまとめる。
      ビルドの道具を動かすと、依存の取得による通信と対象のビルドの中のコードの実行が起きるため、動かさない（Q1、project.md の Forbidden）。
    violation: なし
    source: FR1.1、Q1
  - id: BR1.2
    statement: Maven は pom.xml の <project><modules><module> を、子の pom.xml まで入れ子にたどる
    category: calculation
    applies_to: Module
    trigger: pom.xml があるとき
    logic: >
      XML は DTD と外部の実体を読まない安全な設定で読む（NFR10）。<module> の値は、その pom.xml のあるディレクトリからの相対パス。
      値が pom.xml のファイルを指すときは、そのディレクトリをモジュールとする。<profiles> の中の <modules> は読まない（有効かどうかを決められないため）。
      指すディレクトリがない、または pom.xml がないときは MODULE_NOT_FOUND の警告を残し、そのモジュールを外して続ける。
      対象ルートの外を指すモジュールは MODULE_NOT_FOUND の警告にして外す。一度たどったディレクトリは二度たどらない（循環を止める）。
      pom.xml を XML として読めないときは入力の誤り（BR6.1）。
    violation: 入力の誤り（pom.xml が壊れているとき）
    source: FR1.1、NFR10
  - id: BR1.3
    statement: Gradle は settings.gradle(.kts) の include に文字列で書かれた値だけを拾う
    category: calculation
    applies_to: Module
    trigger: settings.gradle か settings.gradle.kts があるとき
    logic: >
      コメント（// と /* */）を除いた本文から、include の呼び出し（include(...) と include '...' の両方）の引数のうち、
      文字列の値（'...'・"..."。"$" を含むものを除く）を拾う。":a:b" と "a:b" はディレクトリ "a/b" とする。
      Gradle と同じく、途中の "a" もモジュールにする（ディレクトリがあれば。build.gradle がなくてもよい）。
      コメントを除くときは、文字列の中の // と /* はコメントとみなさない（文字列は ' と " の両方、\ のエスケープを考える）。
      文字列でない引数（変数・関数の呼び出し・ループ）、projectDir の付け替え、includeBuild、"$" を含む文字列があれば、
      MODULE_DETECTION_INCOMPLETE の警告を1件残し、拾えたものだけで続ける（Q1）。指すディレクトリがなければ MODULE_NOT_FOUND の警告にして外す。
    violation: なし
    source: FR1.1、Q1
  - id: BR1.4
    statement: 対象ルートは必ずモジュール "." とし、ファイルは、そのファイルを含む最も深いモジュールに属させる
    category: calculation
    applies_to: SourceFile.modulePath
    trigger: ファイルを列挙するとき
    logic: >
      検出の結果、モジュールが "." の1つだけになったとき（pom.xml も settings.gradle(.kts) もない、pom.xml に <modules> がない、
      settings に include がない、のどれでも）は SINGLE_MODULE の INFO を残す（要約に「ルート直下を1つのモジュールとして扱った」と示す。FR1.1 の2つめの受け入れ基準）。
      INFO の文には、ビルド定義がなかったのか、あってもサブモジュールがなかったのかを書き分ける。
      モジュールのディレクトリの外にあるファイル（ルート直下の src など）は "." に属する。
    violation: なし
    source: FR1.1
  - id: BR1.5
    statement: モジュールの名前は、対象ルートからのディレクトリの相対パス（"/" 区切り）とし、ルートは "."
    category: constraint
    applies_to: Module.modulePath
    trigger: 常に
    logic: 例：services/order。末尾の "/" は付けない。大文字と小文字は書かれたとおりに区別する（Q2）
    violation: なし
    source: Q2、NFR4
  - id: BR1.6
    statement: --module で対象を絞り、--exclude-module で外す。どちらも、指したモジュールの下の入れ子のモジュールを含む
    category: calculation
    applies_to: Module.excluded
    trigger: 検出の後
    logic: >
      --module を1つ以上指定すれば、そのモジュールと入れ子のモジュールだけを対象にする（"." を指せば全部）。
      その後で --exclude-module のモジュールと入れ子のモジュールを外す。外したモジュールは Module.excluded = true とし、そのファイルは列挙しない（集計に入らない）。
      検出されていない名前を指したときは入力の誤りにし、見つかったモジュールの一覧を直し方に示す（BR6.1）。
    violation: 入力の誤り（知らないモジュールの名前）
    source: FR1.1、Q2

  # BR2 ファイルの列挙と除外（ProjectScanner。FR1.5）
  - id: BR2.1
    statement: 除外のパターンは、既定の **/build/** と **/target/** に、指定したパターンを足したもの
    category: calculation
    applies_to: SourceFile
    trigger: ファイルを列挙するとき
    logic: >
      パターンは対象ルートからの相対パス（"/" 区切り）に当てる glob。"**" は0個以上のディレクトリ、"*" は "/" を含まない0文字以上、"?" は "/" 以外の1文字。
      大文字と小文字はどの OS でも区別する（OS で結果が変わらないように。NFR4）。ディレクトリが当てはまれば、その下は辿らない。
      指定したパターンは既定に足すもので、既定を消すことはできない。パターンの書き方が誤っていれば入力の誤り（BR6.1）。
      既定の **/build/** は、パッケージ名が build のソースのディレクトリ（例：src/main/java/com/example/build/）も外す。
      このとき .java を含むディレクトリを既定の除外で外したら、EXCLUDED_BY_DEFAULT の INFO を、外したディレクトリごとに1件残す（気づけるように）。
      ただしモジュールの直下の build/・target/（ビルドの出力）は数が多いので記録しない。
    violation: 入力の誤り（書き方の誤り）
    source: FR1.5、E1 の --exclude
  - id: BR2.2
    statement: 各モジュールの src/test と、src の直下で名前が test で始まるか Test で終わるディレクトリをテストコードとする
    category: calculation
    applies_to: SourceFile.isTestCode
    trigger: ファイルを列挙するとき
    logic: >
      モジュールのディレクトリからの相対パスが src/<名前>/ で始まり、<名前> が "test" で始まるか "Test" で終わる（例：test、testFixtures、integrationTest）ファイルは isTestCode = true（Q3）。
      テストコードは既定で列挙しない。--include-tests（設定では includeTests: true）のときだけ列挙する。BR2.1 で外したものは、--include-tests でも入らない（build/generated の下のテストなど）。
    violation: なし
    source: FR1.5、Q3
  - id: BR2.3
    statement: 同じファイルは1回だけ数える
    category: constraint
    applies_to: SourceFile
    trigger: ファイルを列挙するとき
    logic: >
      記号リンクの扱い（対象ルートの外は辿らない・循環を止める）は u1 のとおり。実際のパスが同じファイルは、最初に見つけた相対パスで1回だけ列挙する。
      列挙の順は相対パスの辞書順（OS で変わらない）。
    violation: なし
    source: FR1.1、NFR4

  # BR3 エントリポイント定義（DefinitionLoader。FR1.2・FR1.6・FR1.7・NFR10）
  - id: BR3.1
    statement: エントリポイント定義の形式は、拡張子で決める（.yaml / .yml は YAML、.json は JSON）
    category: validation
    applies_to: FeatureDefinition
    trigger: 読み込むとき
    logic: 項目の構造は E2 のとおりで、どちらの形式でも同じ。ほかの拡張子は入力の誤り
    violation: 入力の誤り
    source: FR1.2
  - id: BR3.2
    statement: 機能ごとに featureId と1件以上の entrypoints を必須とし、featureId はファイルの中で一意
    category: validation
    applies_to: FeatureDefinition
    trigger: 読み込むとき
    logic: >
      featureId は英数字・_・- の1〜64文字（u1 のとおり）。同じ機能の中に同じ method が2回あれば入力の誤り。
      同じ method を別の機能に書くのはよい（1つの起点に複数の機能。多対多）。
      知らない項目名（書き間違い）は入力の誤り。schemaVersion は省略時 "1.0"、1.x 以外は入力の誤り。
    violation: 入力の誤り（ファイル・行・項目・直し方つき。BR6）
    source: FR1.2、FR1.6
  - id: BR3.3
    statement: 定義に書いた起点が解析対象に見つからないときは、警告して、ほかの起点の解析を続ける
    category: validation
    applies_to: FeatureDefinition.entrypoints
    trigger: 起点をメソッドに当てるとき（StructureAnalyzer と ReachabilityAnalyzer）
    logic: >
      ENTRYPOINT_NOT_FOUND の警告（u1 で実装済み）。u4 では、この扱いを end-to-end のテストで確かめる。
    violation: なし（警告）
    source: FR1.2
  - id: BR3.4
    statement: メソッドの指定は FR1.7 の正規形で書き、引数を省けば、その名前のすべてのオーバーロードを指す
    category: validation
    applies_to: MethodSelector
    trigger: method・SIGNATURE の値を読むとき
    logic: >
      「型の FQCN#メソッド名(引数の型,...)」か「型の FQCN#メソッド名」。空白は認めない。コンストラクタは <init>。
      引数の型は FQCN か基本型（int など）、配列は []。次は入力の誤りとし、直し方に正しい書き方を示す：
      型引数（<...>）を含む → 「型引数を消す（例：java.util.List）」、可変長の ...  → 「[] にする」、
      基本型でない "." を含まない型名（String など） → 「FQCN で書く（例：java.lang.String）」。
      入れ子の型は $ で区切る（cherry.app.Outer$Inner）。"." で書いた入れ子の型は見つからず、BR3.3 の警告になる（警告の文に $ の書き方を示す）。
    violation: 入力の誤り
    source: FR1.7
  - id: BR3.5
    statement: 定義ファイルと設定ファイルは、任意の型を生成しない安全な設定で読む
    category: constraint
    applies_to: 定義ファイル、設定ファイル
    trigger: 読み込むとき
    logic: >
      決まった項目の形にだけ読み込み、多態の型の指定は使わない（u1 のとおり）。YAML のタグ（! や !!）、アンカーと別名（& と *）、
      同じキーの重複は入力の誤り。10 MB を超えるファイルは入力の誤り。文字コードは UTF-8（先頭の BOM は読み飛ばす）で、読めないバイトは入力の誤り。
      入れ子の深さは 64 段まで（それを超えれば入力の誤り）。
      読み方：u1 の「record へ一度に読み込む」やり方では最初の誤りで止まり、項目の行も分からないため、
      まず字句の並び（トークン）を読んでタグ・アンカー・別名・重複キー・深さを確かめ、次に位置つきの木（ノード）として読み、
      木を項目ごとに確かめて誤りを集める（BR6.1）。字句として読めない（YAML / JSON の構文の誤り）ときは、その時点で読むのをやめ、それまでの誤りとその構文の誤りを表示する。
    violation: 入力の誤り
    source: NFR10

  # BR4 基盤コード定義（DefinitionLoader。FR1.3）
  - id: BR4.1
    statement: 基盤コード定義の形式は、拡張子で決める（.yaml / .yml は YAML、.json は JSON、.csv は CSV）
    category: validation
    applies_to: PlatformRule
    trigger: 読み込むとき
    logic: YAML と JSON は E3 の構造、CSV は E3 の CSV の形。ほかの拡張子は入力の誤り
    violation: 入力の誤り
    source: FR1.3
  - id: BR4.2
    statement: 1つの規則は、粒度と当て方の組で表し、組み合わせは決まったものだけ
    category: validation
    applies_to: PlatformRule
    trigger: 読み込むとき
    logic: >
      FILE は GLOB、CLASS は FQCN・PACKAGE・SUFFIX・ANNOTATION のどれか、METHOD は SIGNATURE。
      YAML / JSON では、1つの規則に file・class・method のどれか1つだけを書き、class にはどれか1つのキーだけを書く。
      2つ以上書く・1つも書かない・知らないキーは入力の誤り。rules は 0 件でもよい。
    violation: 入力の誤り
    source: FR1.3、E3
  - id: BR4.3
    statement: 規則の id は任意で、省けば定義の中の順番から rule-<番号>（1 から）を振る。id はファイルの中で一意
    category: calculation
    applies_to: PlatformRule.ruleId
    trigger: 読み込むとき
    logic: >
      番号は規則の並びの位置（行番号ではない）。同じ内容を YAML・JSON・CSV のどれで書いても同じ id になるようにするため（FR1.3 の2つめの受け入れ基準）。
      契約 E3 の「rule-<行番号>」をこの形に改める（contract-summary.md を直す）。id の文字は featureId と同じ（英数字・_・-、1〜64文字）。重複は入力の誤り。
    violation: 入力の誤り（重複・形の誤り）
    source: FR1.3
  - id: BR4.4
    statement: 当て方ごとに、値の形を確かめる
    category: validation
    applies_to: PlatformRule.pattern
    trigger: 読み込むとき
    logic: >
      GLOB は BR2.1 と同じ書き方。FQCN と ANNOTATION は "." を含む型の名前（入れ子は $）。ANNOTATION は単純名を認めない（Q5）。
      PACKAGE は "." 区切りの名前。SUFFIX は Java の識別子に使える文字だけ。SIGNATURE は BR3.4 の形（引数を省けば全オーバーロード）。
    violation: 入力の誤り
    source: FR1.3、Q5
  - id: BR4.5
    statement: CSV は RFC 4180 の引用の規則で読み、1行目は見出し id,granularity,matchBy,pattern
    category: validation
    applies_to: PlatformRule
    trigger: CSV を読むとき
    logic: >
      見出しが違えば入力の誤り。各行は4列。空の id は省略（BR4.3）。空の行は読み飛ばす。granularity と matchBy の値は大文字で、BR4.2 の組み合わせだけ。
      規則の行番号（sourceLine）は、その行が始まるファイルの行。
    violation: 入力の誤り
    source: FR1.3、E3
  - id: BR4.6
    statement: 規則が何に当てはまるか（当てはめるのは u5 の AllocationEngine。u4 は意味を決める）
    category: calculation
    applies_to: PlatformRule
    trigger: 按分の前（u5）
    logic: >
      FILE / GLOB：ファイルの相対パスが glob に当てはまる。CLASS / FQCN：型の FQCN が一致するか、その型の入れ子の型（FQCN$...）。
      CLASS / PACKAGE：型のパッケージがそのパッケージか、その下のパッケージ。CLASS / SUFFIX：型の単純名（最後の . と $ の後）がその文字列で終わる。
      CLASS / ANNOTATION：型に直接付いたアノテーションを FQCN に解決したものの中に、その値がある（メタアノテーションはたどらない。入れ子の型は、その型に付いたものだけを見る。Q5）。
      METHOD / SIGNATURE：メソッドのシグネチャが指定に当てはまる（BR3.4）。
      1つの対象に複数の規則が当てはまれば、定義に書いた順で最初の規則だけを記録する（Q4）。どの行が基盤枠に入るかは u5（FR4.1）で決める。
    violation: なし
    source: FR1.3、Q4、Q5

  # BR5 設定（Cli。FR1.4）
  - id: BR5.1
    statement: 設定は、キーごとに「引数 > 設定ファイル > 既定値」で決め、各値の出どころを記録する
    category: calculation
    applies_to: EffectiveSettings
    trigger: コマンドの開始時
    logic: >
      キーは E1 のオプションと E4 の設定ファイルのキー（"--" を除いて lowerCamelCase）。並びの値（format・modules・excludeModules・exclude・classpath）も、
      引数で指定すれば設定ファイルの値をまるごと置き換える（混ぜない）。ただし既定の除外（BR2.1）は常に足す。
      sourceOfEachValue に argument・config・default のどれかを記録する（レポートの算出方法に出す。FR1.4 の受け入れ基準）。
    violation: なし
    source: FR1.4、E1、E4
  - id: BR5.2
    statement: 設定ファイルの中のパスは設定ファイルのある場所から、引数のパスは今の作業ディレクトリから解く
    category: calculation
    applies_to: EffectiveSettings
    trigger: 設定を決めるとき
    logic: 解いたパスは絶対パスにして記録する（E5 の settings）
    violation: なし
    source: E4
  - id: BR5.5
    statement: 依存 JAR の場所（classpath）には、JAR のファイルとディレクトリを指定でき、ディレクトリは直下の *.jar をすべて読む
    category: calculation
    applies_to: EffectiveSettings.classpath
    trigger: 設定を決めるとき
    logic: >
      引数 --classpath は OS のパス区切り（Windows は ;、ほかは :）で並べる。設定ファイルの classpath は並び（BR5.2 のとおり設定ファイルの場所から解く）。
      ディレクトリは直下の名前が .jar で終わるファイル（大文字と小文字を区別しない）を名前の辞書順に並べて展開し、下のディレクトリはたどらない（Q7）。
      展開した後の並びを EffectiveSettings.classpath に入れる（同じ JAR は最初の1つだけ）。存在しないパス、.jar でないファイルは入力の誤り。
      JAR が1つもないディレクトリは CLASSPATH_EMPTY_DIRECTORY の警告にして続ける。JAR の中身を読むのは u3。
    violation: 入力の誤り（ないパス・JAR でないファイル）
    source: FR1.4、E1（契約の未決事項）、Q7
  - id: BR5.3
    statement: 設定ファイルの知らないキー・型の違う値・正しくない値は入力の誤り
    category: validation
    applies_to: EffectiveSettings
    trigger: 設定を決めるとき
    logic: >
      format は jsonl・json・csv・md の1つ以上（重複は1つにまとめる）。allocation は EQUAL_REACH・CALL_COUNT。lang は ja・en。
      rulesetVersion は空でない文字列（英数字・.・-・_、1〜32文字）。schemaVersion は省略時 "1.0"、1.x 以外は入力の誤り。
      引数の値の誤りも同じ扱い。読み方の安全は BR3.5 のとおり。
    violation: 入力の誤り
    source: FR1.4、E4
  - id: BR5.4
    statement: 決めた後で、コマンドの必須の値がなければ入力の誤り
    category: validation
    applies_to: EffectiveSettings
    trigger: 設定を決めた後
    logic: >
      analyze は projectRoot と entrypoints が必須（引数か設定ファイルのどちらかで）。直し方には、引数と設定ファイルのキーの両方の書き方を示す。
      設定を決める部品は analyze・report・suggest-entrypoints で共通にする（report と suggest-entrypoints のつなぎ込みは u5・u6）。
    violation: 入力の誤り
    source: FR1.4、FR1.6

  # BR6 入力の誤りの報告（FR1.6、C7）
  - id: BR6.1
    statement: 入力の誤りは、何が・どこで（ファイルと行）・なぜ・どう直すかを示し、終了コード 1 で終わる
    category: validation
    applies_to: InputProblem
    trigger: 入力の誤りを見つけたとき
    logic: >
      誤りは確かめの段階（WF1 の設定、定義ファイル、モジュール）ごとに集め、1回の表示は最大 20 件、20 件を超えれば「ほかに N 件」と示す（Q6）。
      定義ファイルの段階では、エントリポイント定義と基盤コード定義の誤りを合わせて数える（並びはファイルの順、ファイルの中は行の順）。
      引数の誤りは設定の段階に入れる。構文の誤りで読み続けられない場合は BR3.5 のとおり。
      行は、誤りのある項目が始まる行（YAML / JSON は項目の位置、CSV はその行）。行を決められないとき（ファイルがないなど）は行を示さない。
      表示は標準エラー出力。設定ファイルの誤りがあれば、定義ファイルは読まずに終わる（設定の誤りで定義ファイルの場所が違うことがあるため）。
    violation: なし
    source: FR1.6、Q6、C7
  - id: BR6.2
    statement: 入力の誤りで終わるときは、出力ディレクトリに何も作らない
    category: constraint
    applies_to: Cli
    trigger: analyze の開始時
    logic: >
      設定 → 定義ファイル（エントリポイント・基盤コード）→ モジュールの検出と選択、の順に確かめ、すべて通ってから実行のディレクトリを作る。
    violation: なし
    source: FR1.6
```

## Assumptions

- BR3.4 で「基本型でない "." を含まない型名」を入力の誤りにします。無名のパッケージ（default package）のクラスを起点に指定することはできません。Spring Boot のアプリで無名のパッケージを使うことはまれなためです。
- BR4.3 で、基盤コード定義の省略した id を「行番号」から「並びの番号」に改めます。FR1.3 の受け入れ基準（3形式で結果が同じ）を満たすためで、契約 E3 の説明を直します。
- MODULE_NOT_FOUND・MODULE_DETECTION_INCOMPLETE・SINGLE_MODULE・EXCLUDED_BY_DEFAULT・CLASSPATH_EMPTY_DIRECTORY の診断の種類を `DiagnosticKind` に足します（C7 への互換のある追加）。
- BR5.5 は契約の未決事項（contract-summary.md の E1 の classpath）への答えで、Q7 でご本人が A を選びました。契約の未決事項の表から外し、E1 の `--classpath` の説明に書き足します。
