# Components — 機能別コード規模計測ツール（Feature Scale Analyzer）

上流の成果物：`inception/requirements-analysis/requirements.md`（FR1〜FR7、NFR1〜NFR10）、`inception/practices-discovery/team-practices.md`。回答は `domain-design-questions.md`（Q1〜Q6）。設計判断の記録は `decisions.md`（ADR-001〜ADR-008）。

部品の分け方は、仕様書 §7 と NFR8（計測・到達解析・按分・出力・CLI を疎結合に分ける）に、本ステージの回答 Q1〜Q6 を合わせたものです。ここで決めるのは論理的な部品とその責務・データの持ち主までで、データの型や項目の詳細は Functional Design、部品をどう Unit にまとめるかは Units Generation で決めます。

## Component Catalogue

```yaml
components:
  - name: CoreModel
    summary: 全部品が共有する値の型（シグネチャ・行数の組・分数の行数・枠の種類など）だけを持つ
    behaviour: >
      処理は持たず、不変の値の型だけを定義する。メソッドのシグネチャは FR1.7 の正規形
      （FQCN#名前(引数の型,...)、型引数は消す、可変長は配列、コンストラクタは <init>）で表し、
      等しさと並び順（辞書順）を定める。行数の組は code / comment / blank の3つを持つ。
      分数の行数は分子・分母の整数で正確に表し（FR4.6）、足し算と等しさの判定ができる。
      枠の種類は 機能 / PLATFORM / UNREACHED / UNATTRIBUTED / UNPARSED。
      implicitRole（ENTRY_POINT / INJECT_CONSTRUCTOR / GETTER_SETTER / NORMAL）と
      到達の種別（ENTRY_POINT / DIRECT / IMPLICIT_CLASS_FALLBACK）の列挙と優先順位も持つ。
      按分の入力（AllocationInput）を値の型として持つ：ファイルごとの6区分の行数と解析の状態、
      メソッドごとの行数と所属ファイル・宣言する型・implicitRole、機能ごとの到達（featureId・シグネチャ・
      到達の種別・呼び出し回数）、機能の一覧、基盤コードの指定（粒度とパターン）、この按分の実行ID（runId）と按分方式。どれも ID（featureId・
      シグネチャ・パス・ruleId）を値として持ち、他の部品のエンティティを参照しない。
      analyze では Cli が各部品の結果からこの値を組み立て、report では RunStore が中間データから同じ値を組み立てる。
    responsibilities:
      - 部品の間で受け渡す値の型と、その等しさ・並び順の定義
      - 分数の正確な計算（足し算・掛け算・比較）
      - 按分の入力（AllocationInput）の型の定義
    depends_on: []
    dependents:
      - component: Cli
        interaction: 設定と結果の受け渡し
      - component: DefinitionLoader
        interaction: シグネチャとパターンの表現
      - component: ProjectScanner
        interaction: ファイルパスとモジュールの表現
      - component: LineClassifier
        interaction: 行数の組の表現
      - component: StructureAnalyzer
        interaction: シグネチャ・行数の組・implicitRole の表現
      - component: CallGraphBuilder
        interaction: シグネチャと呼び出し箇所の表現
      - component: ReachabilityAnalyzer
        interaction: 到達の種別の表現
      - component: AllocationEngine
        interaction: 分数の行数と枠の種類
      - component: RunStore
        interaction: 中間データの各値の表現
      - component: ReportWriter
        interaction: 出力する値の表現
      - component: EntrypointSuggester
        interaction: シグネチャの表現
    external_dependencies: []
    entities: []

  - name: Cli
    summary: サブコマンドを受け付け、部品を順に呼んで解析・按分・出力を進め、表示と終了コードを決める
    behaviour: >
      analyze / suggest-entrypoints / report の3つのサブコマンドを持つ（FR7.1）。
      引数と設定ファイル（YAML）を読み、両方にあれば引数を優先して実際の設定を決める（FR1.4）。
      設定が確定してから RunStore に実行を作らせて runId を受け取り、その runId を設定に結びつける
      （入力の誤りで終わるときは実行を作らない。FR1.6）。
      analyze では各部品の結果から CoreModel の按分の入力（AllocationInput）を組み立てて AllocationEngine に渡す。
      analyze では ProjectScanner → LineClassifier → StructureAnalyzer → CallGraphBuilder →
      ReachabilityAnalyzer → RunStore（中間データの保存）→ AllocationEngine → ReportWriter の順に呼ぶ。
      report では RunStore から中間データを読み、AllocationEngine と ReportWriter だけを呼ぶ。
      中間データと異なるエントリポイント定義が渡されたら analyze の再実行を求めて終了コード 1（FR4.9）。
      進み具合を1段階1行、最後に要約を表示し、文言は Messages から選んだ言語で取る（FR5.6）。
      終了コードは 正常 0 / 入力の誤り 1 / 総量の不整合 2 / 予期しない内部エラー 3（FR7.2）。
      ネットワークには接続しない（NFR5）。
    responsibilities:
      - コマンドと引数の解釈、設定の優先順位の適用
      - 各部品を呼ぶ順番の組み立て（解析の流れの持ち主）
      - 進み具合・要約・エラーの表示と終了コード
    depends_on:
      - component: CoreModel
        interaction: 値の型を使う
        style: sync
      - component: DefinitionLoader
        interaction: エントリポイント定義と基盤コード定義を読む
        style: sync
      - component: ProjectScanner
        interaction: モジュールと対象ファイルを得る
        style: sync
      - component: LineClassifier
        interaction: ファイルごとの行の分類を得る
        style: sync
      - component: StructureAnalyzer
        interaction: メソッドの範囲と6区分を得る
        style: sync
      - component: CallGraphBuilder
        interaction: コールグラフを作る
        style: sync
      - component: ReachabilityAnalyzer
        interaction: 機能ごとの到達を得る
        style: sync
      - component: AllocationEngine
        interaction: 按分と総量の整合を得る
        style: sync
      - component: RunStore
        interaction: 実行の作成、中間データの保存と読み直し
        style: sync
      - component: ReportWriter
        interaction: 選んだ形式で出力する
        style: sync
      - component: EntrypointSuggester
        interaction: エントリポイント候補のひな形を作る
        style: sync
      - component: Messages
        interaction: 表示文言を取る
        style: sync
    dependents: []
    external_dependencies:
      - name: ファイルシステム（設定ファイル）
        kind: other
        purpose: YAML 設定ファイルを読む
    entities:
      - name: EffectiveSettings
        identifier: runId
        attributes: [command, projectRoot, entrypointsPath, platformPath, outputDir, formats, allocationMode, rulesetVersion, reportLanguage, includeTests, excludePatterns, classpath, sourceOfEachValue]
        references:
          - entity: Run
            owned_by: RunStore
            relationship: 1回の実行の設定は、その実行1つに対応する

  - name: DefinitionLoader
    summary: 機能エントリポイント定義と基盤コード定義を読み、正しさを確かめる
    behaviour: >
      エントリポイント定義は JSON / YAML、基盤コード定義は JSON / YAML / CSV を読む（FR1.2・FR1.3）。
      任意の型を生成しない安全な設定で読み込む（NFR10）。featureId の欠落・形式の誤りは、
      ファイル・行・欠けた項目・直し方つきの入力の誤りとして返す（FR1.6）。
      メソッドの指定は FR1.7 の正規形で受け取り、引数を省いた指定は「その名前のすべてのオーバーロード」と解釈する。
      同じ内容なら、どの形式で書いても同じ定義になる。
    responsibilities:
      - 定義ファイルの読み込みと検証
      - 機能とエントリポイントの多対多の関係の保持
      - 基盤コードの指定（ファイル・クラス・メソッドの粒度）の保持
    depends_on:
      - component: CoreModel
        interaction: シグネチャとパターンの型を使う
        style: sync
    dependents:
      - component: Cli
        interaction: 定義を読ませる
    external_dependencies:
      - name: JSON / YAML / CSV の読み込みライブラリ
        kind: other
        purpose: 定義ファイルの解析（Apache-2.0 と互換のものに限る）
    entities:
      - name: FeatureDefinition
        identifier: featureId
        attributes: [featureId, entrypoints, description]
      - name: PlatformRule
        identifier: ruleId
        attributes: [ruleId, granularity, pattern, sourceFile, sourceLine]

  - name: ProjectScanner
    summary: 解析対象のモジュールを見つけ、集計する .java ファイルを決める
    behaviour: >
      Maven（pom.xml の modules）と Gradle（settings.gradle / settings.gradle.kts の include）から
      サブモジュールを再帰的に見つける。どちらもなければルート直下を1つのモジュールとする（FR1.1）。
      除外パターン（build/・target/・自動生成コードなど）と、テストコードを含めるかの指定を当てはめる（FR1.5）。
      パスは対象ルートからの相対パスで、区切りを / にそろえる（NFR4）。同じファイルを2回数えない。
    responsibilities:
      - モジュールの検出と除外
      - 対象ファイルの列挙と、パスの正規化
    depends_on:
      - component: CoreModel
        interaction: パスとモジュールの型を使う
        style: sync
    dependents:
      - component: Cli
        interaction: 対象ファイルの一覧を得る
    external_dependencies:
      - name: ファイルシステム（解析対象のリポジトリ）
        kind: other
        purpose: ビルド定義とソースファイルを読む
    entities:
      - name: Module
        identifier: modulePath
        attributes: [modulePath, buildSystem, sourceRoots, excluded]
      - name: SourceFile
        identifier: relativePath
        attributes: [relativePath, modulePath, isTestCode]

  - name: LineClassifier
    summary: AST を使わない状態機械で、ファイルの各行を CODE / COMMENT / BLANK に分類する
    behaviour: >
      文字列・テキストブロック・文字リテラル・エスケープ・行コメント・ブロックコメントを考慮する（FR2.1）。
      コードとコメントが同じ行にあれば CODE。文字列やテキストブロックの中の // や /* はコメントとみなさない。
      改行が LF / CRLF のどちらでも、先頭に BOM があっても正しく数え（NFR4）、
      不正な文字コードでも行の分類は続けて、その件を記録する（NFR9）。
      ファイルの code + comment + blank は物理行数と一致する（FR2.2）。AST で解析できないファイルでも必ず動く（FR2.6）。
    responsibilities:
      - 行ごとの分類（cloc 互換）
      - ファイル合計の算出
    depends_on:
      - component: CoreModel
        interaction: 行数の組の型を使う
        style: sync
    dependents:
      - component: Cli
        interaction: ファイルごとの行の分類を得る
      - component: StructureAnalyzer
        interaction: 6区分と帰属の判定に、行ごとの分類を使う
    external_dependencies: []
    entities:
      - name: FileLineProfile
        identifier: relativePath
        attributes: [relativePath, lineClasses, totals, encodingIssues]
        references:
          - entity: SourceFile
            owned_by: ProjectScanner
            relationship: 1つのソースファイルに1つの行の分類がある

  - name: StructureAnalyzer
    summary: AST でメソッドの範囲を見つけ、行を6区分に振り分け、暗黙の役割を決める
    behaviour: >
      メソッドの範囲は最初のアノテーション行から閉じ括弧（本体がなければ ;）の行まで。コンストラクタ・
      本体のないメソッド・インターフェースの default メソッド・record のコンパクトコンストラクタもメソッド。
      ラムダ・無名クラス・ローカルクラスの行は囲むメソッドの行（FR2.3）。
      コメント・空行は直後のコードに属し、後ろにコードがない行は未帰属（FR2.4）。
      implicitRole を ENTRY_POINT > INJECT_CONSTRUCTOR > GETTER_SETTER > NORMAL の優先順で1つ付ける（FR2.5）。
      6区分の合計は code・comment・blank のそれぞれでファイル合計と一致させる。
      AST で解析できないファイルは、全行をメソッド外とし、理由つきで解析不可として記録する（FR2.6）。
      型の情報（FQCN・アノテーション・親クラスとインターフェース）も集め、後の部品が使えるようにする。
    responsibilities:
      - Java ソースの構文解析
      - メソッドの範囲と6区分、コメント・空行の帰属
      - 暗黙の役割の判定と、型の情報の収集
    depends_on:
      - component: CoreModel
        interaction: シグネチャ・行数の組・implicitRole の型を使う
        style: sync
      - component: LineClassifier
        interaction: 行ごとの分類を受け取り、6区分に振り分ける
        style: sync
    dependents:
      - component: Cli
        interaction: メソッドの範囲と6区分を得る
      - component: CallGraphBuilder
        interaction: 構文木と型の情報から呼び出しを解決する
      - component: EntrypointSuggester
        interaction: アノテーションつきのメソッドを拾う
    external_dependencies:
      - name: AST 解析ライブラリ（JavaParser などの候補）
        kind: third-party-api
        purpose: Java 25 のソースの構文解析と型の解決（選定は後のステージ。Apache-2.0 と互換のものに限る）
    entities:
      - name: MethodUnit
        identifier: signature
        attributes: [signature, declaringType, relativePath, lineRange, inMethodCounts, implicitRole]
        references:
          - entity: SourceFile
            owned_by: ProjectScanner
            relationship: 各メソッドは1つのソースファイルにある
      - name: TypeUnit
        identifier: fqcn
        attributes: [fqcn, relativePath, annotations, supertypes, isInterface, isSpringComponent]
        references:
          - entity: SourceFile
            owned_by: ProjectScanner
            relationship: 各型は1つのソースファイルにある
      - name: FileMeasurement
        identifier: relativePath
        attributes: [relativePath, sixBucketCounts, unattributedCounts, parseStatus, parseFailureReason]
        references:
          - entity: FileLineProfile
            owned_by: LineClassifier
            relationship: 各ファイルの計測は、そのファイルの行の分類にもとづく

  - name: CallGraphBuilder
    summary: 全メソッドについて、呼び出し箇所ごとの呼び出し関係（コールグラフ）を作る
    behaviour: >
      呼び出し式ごとに、呼び出し元・呼び出し先・ファイル・行を記録する（FR3.2）。モジュールをまたいで解決する（FR3.1）。
      ラムダ・無名クラス・メソッド参照の中の呼び出しは囲むメソッドから、フィールドの初期化と初期化ブロックの中の呼び出しは
      そのクラスの各コンストラクタからの呼び出しとする（FR3.3）。
      インターフェースや親クラスのメソッドへの呼び出しは、ソース中のすべての実装への呼び出しとし、実装の数を記録する（FR3.4）。
      呼び出し先を特定できない呼び出しは、理由つきで未解決として記録する（FR3.6）。
      依存 JAR が指定されたときだけ、型の解決に使う（FR3.11）。
      呼び出しを補うルールの差し込み口を持ち、初版では差し込み口だけを用意する（FR3.5）。
    responsibilities:
      - 呼び出し先の解決と、呼び出し箇所の記録
      - 未解決の呼び出しの記録
      - 呼び出しを補うルールの差し込み口
    depends_on:
      - component: CoreModel
        interaction: シグネチャと呼び出し箇所の型を使う
        style: sync
      - component: StructureAnalyzer
        interaction: 構文木・メソッド・型の情報を使う
        style: sync
    dependents:
      - component: Cli
        interaction: コールグラフを作らせる
      - component: ReachabilityAnalyzer
        interaction: コールグラフを辿る
    external_dependencies:
      - name: 依存 JAR（任意）
        kind: other
        purpose: 指定されたときだけ、外部ライブラリの型の解決に使う
    entities:
      - name: CallSite
        identifier: callSiteId
        attributes: [callSiteId, caller, callee, relativePath, line, column, dispatchTargetCount]
        references:
          - entity: MethodUnit
            owned_by: StructureAnalyzer
            relationship: 各呼び出し箇所は、呼び出し元のメソッド1つの中にあり、呼び出し先のメソッドを1つ指す
      - name: UnresolvedCall
        identifier: callSiteId
        attributes: [callSiteId, caller, expressionText, reason, relativePath, line]
        references:
          - entity: MethodUnit
            owned_by: StructureAnalyzer
            relationship: 各未解決の呼び出しは、呼び出し元のメソッド1つの中にある

  - name: ReachabilityAnalyzer
    summary: 機能ごとにエントリポイントからコールグラフを辿り、到達したメソッドと到達の種別・呼び出し回数・最短経路を決める
    behaviour: >
      機能ごとにエントリポイントから推移的に辿る。再帰や循環があっても各メソッドは1回だけ数える（FR3.1）。
      機能ごとの呼び出し回数は、その機能が到達した範囲にある呼び出し箇所の数（FR3.2）。
      呼び出し元のない GETTER_SETTER と INJECT_CONSTRUCTOR は、同じクラスのほかのメソッドに到達した機能へ
      IMPLICIT_CLASS_FALLBACK として紐づけ、どの機能も到達しなければ未到達とする（FR3.8）。
      到達の種別は ENTRY_POINT > DIRECT > IMPLICIT_CLASS_FALLBACK の優先順で1つ（FR3.9）。
      最短経路を1本記録し、複数あれば呼び出し元のシグネチャの辞書順で先を選ぶ（FR3.10）。
      どの機能からも到達しないメソッドを未到達として記録する（FR3.7）。見つからない起点は警告して続ける（FR1.2）。
    responsibilities:
      - 機能ごとの到達の判定
      - 暗黙の紐づけ、到達の種別、呼び出し回数、最短経路
      - 未到達のメソッドの判定
    depends_on:
      - component: CoreModel
        interaction: 到達の種別とシグネチャの型を使う
        style: sync
      - component: CallGraphBuilder
        interaction: コールグラフを辿る
        style: sync
    dependents:
      - component: Cli
        interaction: 機能ごとの到達を得る
    external_dependencies: []
    entities:
      - name: FeatureReach
        identifier: featureId + signature
        attributes: [featureId, signature, reachKind, callCount, shortestPath]
        references:
          - entity: FeatureDefinition
            owned_by: DefinitionLoader
            relationship: 各到達は1つの機能についてのもの
          - entity: MethodUnit
            owned_by: StructureAnalyzer
            relationship: 各到達は1つのメソッドについてのもの

  - name: AllocationEngine
    summary: 基盤コードを当てはめ、按分方式に従って行を機能と枠に分け、総量の整合を確かめる
    behaviour: >
      基盤コード定義に当てはまるファイル・クラス・メソッドの行は PLATFORM 枠に入れる（FR4.1）。
      EQUAL_REACH は到達した機能の数で均等に、CALL_COUNT は機能ごとの重み（呼び出し回数、
      ENTRY_POINT と IMPLICIT_CLASS_FALLBACK は ＋1）の比で分け、重みの合計が 0 なら均等に分けて記録する（FR4.2・FR4.3）。
      メソッド外の行は、そのファイルのメソッドの行が入った比率で按分する（FR4.4）。
      残りの行は UNREACHED / UNATTRIBUTED / UNPARSED に入れる（FR4.5）。
      値は分数で正確に保持し、code・comment・blank のそれぞれで「各機能 ＋ 各枠 ＝ 全体総量」が正確に等しいかを判定する（FR4.6）。
      機能ごとの内訳（直接到達・按分で受け取った分・暗黙の紐づけ）を作る（FR4.7）。
      入力は CoreModel の按分の入力（AllocationInput）だけで、ソースも解析の部品も使わない
      （report コマンドで使うため。FR4.9）。結果も featureId・シグネチャ・パス・ruleId を値として持つ。
    responsibilities:
      - 基盤コード定義の当てはめ
      - 按分方式（EQUAL_REACH / CALL_COUNT）の適用
      - 総量の整合の判定と、機能ごとの内訳
    depends_on:
      - component: CoreModel
        interaction: 分数の行数と枠の種類を使う
        style: sync
    dependents:
      - component: Cli
        interaction: 按分と整合の判定を行わせる
    external_dependencies: []
    entities:
      - name: AllocationResult
        identifier: runId
        attributes: [runId, allocationMode, perFeatureTotals, perFeatureBreakdown, bucketTotals, grandTotals, reconciliationStatus, reconciliationDiff, equalSplitFallbacks]
        # runId は AllocationInput から受け取った値として持ち、RunStore の Run は参照しない
      - name: AllocationShare
        identifier: runId + target + signature-or-path
        attributes: [target, featureId, signature, relativePath, counts, shareKind, matchedRuleId]
        references:
          - entity: AllocationResult
            owned_by: AllocationEngine
            relationship: 各按分の分は、1つの按分の結果に属する

  - name: RunStore
    summary: 実行ごとのディレクトリと実行IDを作り、①②の中間データを書き出し・読み直す
    behaviour: >
      出力先の下に実行IDを含む名前のディレクトリを作り、既存の実行のディレクトリは上書きしない（FR5.1）。
      ①②の結果を JSON Lines で書き出し、各レコードに runId と rulesetVersion を付ける（FR5.3）。
      report コマンドのために中間データを読み直し、使ったエントリポイント定義と比べられるようにする（FR4.9）。
      再計算のときは新しい実行IDを作り、元の実行IDを記録する。
      中間データの形（項目の構成）はこの部品だけが持つ。読み直した中間データから、CoreModel の
      按分の入力（AllocationInput）を組み立てて返す。
      出力ディレクトリはローカルにだけ作り、場所と共有は利用者が管理する（中間データにはソースの断片が入りうる）。
    responsibilities:
      - 実行IDと実行ディレクトリの管理
      - 中間データの形の定義と、書き出し・読み直し
    depends_on:
      - component: CoreModel
        interaction: 中間データの各値の型を使う
        style: sync
    dependents:
      - component: Cli
        interaction: 実行の作成と中間データの保存・読み直し
    external_dependencies:
      - name: ファイルシステム（出力ディレクトリ）
        kind: other
        purpose: 実行ディレクトリと中間データの読み書き
      - name: JSON の読み書きライブラリ
        kind: other
        purpose: JSON Lines の書き出しと読み直し（Apache-2.0 と互換のものに限る）
    entities:
      - name: Run
        identifier: runId
        attributes: [runId, rulesetVersion, startedAt, toolVersion, sourceRunId, runDirectory, entrypointDefinitionDigest]

  - name: ReportWriter
    summary: 按分の結果と中間データを、jsonl / json / csv / md の形式で書き出す
    behaviour: >
      選ばれた形式をすべて、同じ結果から作る。どの形式でも値は同じ（FR5.2）。
      csv の項目名は英語で、カンマ・引用符・改行を含む値は正しく引用する（FR5.4）。
      md レポートは6節（総量の整合・機能別の規模と内訳・基盤枠・未到達/未帰属/解析不可・要確認・算出方法）を、
      選んだ言語で書く（FR5.5）。表示は小数第2位に丸め、丸めで合計がずれたら注記する（FR4.6）。
      並び順は決まった順にする（NFR3）。
    responsibilities:
      - 出力形式ごとの書き出し
      - 表示用の丸めと注記
    depends_on:
      - component: CoreModel
        interaction: 出力する値の型を使う
        style: sync
      - component: Messages
        interaction: md レポートの見出しと説明文を取る
        style: sync
    dependents:
      - component: Cli
        interaction: 結果を書き出させる
    external_dependencies:
      - name: ファイルシステム（実行ディレクトリ）
        kind: other
        purpose: 出力ファイルの書き込み
    entities: []

  - name: EntrypointSuggester
    summary: アノテーションからエントリポイントの候補を拾い、エントリポイント定義のひな形を作る
    behaviour: >
      @RestController / @Controller のリクエストマッピング付きメソッド、@EventListener、@Scheduled、
      CommandLineRunner / ApplicationRunner の run メソッドを候補にする（FR6.1）。
      機能IDには仮の値を入れ、ひな形はそのまま analyze に渡しても読める形にする。
      候補がなければ空のひな形を作る。
    responsibilities:
      - 候補となるメソッドの抽出
      - ひな形（YAML）の作成
    depends_on:
      - component: CoreModel
        interaction: シグネチャの型を使う
        style: sync
      - component: StructureAnalyzer
        interaction: アノテーションつきのメソッドと型の情報を使う
        style: sync
    dependents:
      - component: Cli
        interaction: 候補のひな形を作らせる
    external_dependencies: []
    entities:
      - name: EntrypointCandidate
        identifier: signature
        attributes: [signature, triggerAnnotation, suggestedFeatureId]
        references:
          - entity: MethodUnit
            owned_by: StructureAnalyzer
            relationship: 各候補は1つのメソッドを指す

  - name: Messages
    summary: ターミナル表示と md レポートの文言を、日本語と英語で持つ
    behaviour: >
      文言を言語ごとに持ち、同じ指定で CLI とレポートの言語をそろえる（FR5.5・FR5.6）。
      ある言語に文言が欠けていれば、もう一方の言語の文言を使い、その件を記録する。
    responsibilities:
      - 言語ごとの文言の提供
    depends_on: []
    dependents:
      - component: Cli
        interaction: 表示文言を取る
      - component: ReportWriter
        interaction: レポートの文言を取る
    external_dependencies: []
    entities: []
```

## Component Diagram

```mermaid
graph LR
    Cli -->|定義を読む| DefinitionLoader
    Cli -->|対象ファイル| ProjectScanner
    Cli -->|行の分類| LineClassifier
    Cli -->|6区分| StructureAnalyzer
    Cli -->|コールグラフ| CallGraphBuilder
    Cli -->|到達| ReachabilityAnalyzer
    Cli -->|按分と整合| AllocationEngine
    Cli -->|中間データ| RunStore
    Cli -->|出力| ReportWriter
    Cli -->|候補| EntrypointSuggester
    Cli -->|文言| Messages
    StructureAnalyzer -->|行の分類を使う| LineClassifier
    CallGraphBuilder -->|構文木と型| StructureAnalyzer
    ReachabilityAnalyzer -->|グラフを辿る| CallGraphBuilder
    EntrypointSuggester -->|アノテーション| StructureAnalyzer
    ReportWriter -->|文言| Messages
```

<!-- Text fallback: Cli が全部品を呼ぶ。StructureAnalyzer は LineClassifier を、CallGraphBuilder は StructureAnalyzer を、ReachabilityAnalyzer は CallGraphBuilder を、EntrypointSuggester は StructureAnalyzer を、ReportWriter は Messages を使う。Messages 以外の全部品は CoreModel（共通の値の型）を使うが、図では省略している。循環はない。 -->

すべての部品（Messages を除く）は CoreModel を使いますが、図が読みにくくなるため矢印は省いています。

## Component Summary

| Component | Purpose | Depends On | Dependents | Entities Owned |
|---|---|---|---|---|
| CoreModel | 共有する値の型 | なし | Messages 以外の全部品 | なし |
| Cli | コマンド・設定・流れの組み立て・表示・終了コード | 全部品 | なし | EffectiveSettings |
| DefinitionLoader | 定義ファイルの読み込みと検証 | CoreModel | Cli | FeatureDefinition, PlatformRule |
| ProjectScanner | モジュールの検出と対象ファイルの列挙 | CoreModel | Cli | Module, SourceFile |
| LineClassifier | 行の分類（AST なし） | CoreModel | Cli, StructureAnalyzer | FileLineProfile |
| StructureAnalyzer | メソッドの範囲・6区分・暗黙の役割 | CoreModel, LineClassifier | Cli, CallGraphBuilder, EntrypointSuggester | MethodUnit, TypeUnit, FileMeasurement |
| CallGraphBuilder | 呼び出し箇所ごとのコールグラフ | CoreModel, StructureAnalyzer | Cli, ReachabilityAnalyzer | CallSite, UnresolvedCall |
| ReachabilityAnalyzer | 機能ごとの到達 | CoreModel, CallGraphBuilder | Cli | FeatureReach |
| AllocationEngine | 基盤の当てはめ・按分・整合 | CoreModel | Cli | AllocationResult, AllocationShare |
| RunStore | 実行IDと中間データ | CoreModel | Cli | Run |
| ReportWriter | 形式ごとの出力 | CoreModel, Messages | Cli | なし |
| EntrypointSuggester | 候補の抽出とひな形 | CoreModel, StructureAnalyzer | Cli | EntrypointCandidate |
| Messages | 日本語・英語の文言 | なし | Cli, ReportWriter | なし |

## Entity Ownership

| Entity | Owning Component | Identifier | Attributes | References |
|---|---|---|---|---|
| EffectiveSettings | Cli | runId | command, projectRoot, entrypointsPath, platformPath, outputDir, formats, allocationMode, rulesetVersion, reportLanguage, includeTests, excludePatterns, classpath, sourceOfEachValue | Run |
| FeatureDefinition | DefinitionLoader | featureId | featureId, entrypoints, description | なし |
| PlatformRule | DefinitionLoader | ruleId | ruleId, granularity, pattern, sourceFile, sourceLine | なし |
| Module | ProjectScanner | modulePath | modulePath, buildSystem, sourceRoots, excluded | なし |
| SourceFile | ProjectScanner | relativePath | relativePath, modulePath, isTestCode | なし |
| FileLineProfile | LineClassifier | relativePath | relativePath, lineClasses, totals, encodingIssues | SourceFile |
| MethodUnit | StructureAnalyzer | signature | signature, declaringType, relativePath, lineRange, inMethodCounts, implicitRole | SourceFile |
| TypeUnit | StructureAnalyzer | fqcn | fqcn, relativePath, annotations, supertypes, isInterface, isSpringComponent | SourceFile |
| FileMeasurement | StructureAnalyzer | relativePath | relativePath, sixBucketCounts, unattributedCounts, parseStatus, parseFailureReason | FileLineProfile |
| CallSite | CallGraphBuilder | callSiteId | callSiteId, caller, callee, relativePath, line, column, dispatchTargetCount | MethodUnit |
| UnresolvedCall | CallGraphBuilder | callSiteId | callSiteId, caller, expressionText, reason, relativePath, line | MethodUnit |
| FeatureReach | ReachabilityAnalyzer | featureId + signature | featureId, signature, reachKind, callCount, shortestPath | FeatureDefinition, MethodUnit |
| AllocationResult | AllocationEngine | runId | runId, allocationMode, perFeatureTotals, perFeatureBreakdown, bucketTotals, grandTotals, reconciliationStatus, reconciliationDiff, equalSplitFallbacks | なし（runId は AllocationInput から受け取った値として持つ） |
| AllocationShare | AllocationEngine | runId + target + signature-or-path | target, featureId, signature, relativePath, counts, shareKind, matchedRuleId | AllocationResult（featureId・signature・ruleId は値として持つ） |
| Run | RunStore | runId | runId, rulesetVersion, startedAt, toolVersion, sourceRunId, runDirectory, entrypointDefinitionDigest | なし |
| EntrypointCandidate | EntrypointSuggester | signature | signature, triggerAnnotation, suggestedFeatureId | MethodUnit |

## External Dependencies

| Component | Dependency | Kind | Purpose |
|---|---|---|---|
| Cli | ファイルシステム（設定ファイル） | other | YAML 設定ファイルを読む |
| DefinitionLoader | JSON / YAML / CSV の読み込みライブラリ | other | 定義ファイルの解析（Apache-2.0 互換に限る） |
| ProjectScanner | ファイルシステム（解析対象のリポジトリ） | other | ビルド定義とソースファイルを読む |
| StructureAnalyzer | AST 解析ライブラリ（JavaParser などの候補） | third-party-api | Java 25 の構文解析と型の解決（選定は後のステージ） |
| CallGraphBuilder | 依存 JAR（任意） | other | 指定時だけ型の解決に使う |
| RunStore | ファイルシステム（出力ディレクトリ） | other | 実行ディレクトリと中間データの読み書き |
| RunStore | JSON の読み書きライブラリ | other | JSON Lines の書き出しと読み直し（Apache-2.0 互換に限る） |
| ReportWriter | ファイルシステム（実行ディレクトリ） | other | 出力ファイルの書き込み |

ネットワークに接続する外部の依存はありません（NFR5）。

## Rationale

| Component | なぜ独立した部品か |
|---|---|
| CoreModel | 共通の内部データモデル（仕様書 §6.3）を1か所で定義し、部品の間で同じ値を同じ形で受け渡すため。按分の入力（AllocationInput）もここに置き、analyze と report で同じ入力の型を使う（ADR-005） |
| Cli | 解析の流れ（どの部品をどの順で呼ぶか）と、利用者とのやり取り（引数・表示・終了コード）は、解析の規則とは変わる理由が違うため（ADR-008） |
| DefinitionLoader | 利用者が書くファイルの形式と検証は、解析の規則と独立に変わるため |
| ProjectScanner | Maven / Gradle の構成の読み方は、ソースの中身の解析と関係がないため |
| LineClassifier | cloc との一致を AST と無関係に確かめ、AST で解析できないファイルでも必ず動かすため（ADR-001） |
| StructureAnalyzer | AST の扱い（ライブラリへの依存）と、メソッドの範囲・帰属の規則を1か所に閉じ込めるため（ADR-001） |
| CallGraphBuilder | 型の解決と呼び出しの記録は難しさの種類が違い、グラフは1回作れば全機能で使い回せるため（ADR-002） |
| ReachabilityAnalyzer | 機能ごとの到達・暗黙の紐づけ・最短経路の規則を、グラフの作り方と別に確かめるため（ADR-002） |
| AllocationEngine | 按分と整合の規則はテストを先に書く対象で（team-practices.md）、値だけを入力にして report コマンドでも使うため（ADR-003） |
| RunStore | analyze と report が中間データの同じ形を確実に使い、形の変更を1か所に閉じ込めるため（ADR-004） |
| ReportWriter | 出力形式の追加・変更が、解析や按分に影響しないようにするため |
| EntrypointSuggester | 到達解析や按分と無関係に動き、拾う対象を増やすときにこの部品だけを直せばよいため（ADR-006） |
| Messages | CLI とレポートの言語を同じ指定でそろえ、言語の追加を1か所で済ませるため（ADR-007） |

### Alternatives Rejected

- 規模計測を1つの部品にまとめる案：AST で解析できないファイルの行の分類まで AST の都合に引きずられるため採らない（ADR-001）。
- 到達解析を1つの部品にまとめる案：型の解決と到達の規則が混ざり、別々にテストしにくくなるため採らない（ADR-002）。
- 基盤コードの当てはめを到達解析で行う案：基盤コード定義を変えて report で出し直せなくなるため採らない（ADR-003）。
- 中間データを各部品が自分で書き出す案：analyze と report で形がずれる危険があるため採らない（ADR-004）。
- 各部品が自分用の型を持つ案：境目の変換が増え、シグネチャや分数の扱いがずれる危険があるため採らない（ADR-005）。
- 候補の抽出を CLI に置く案と、文言を各部品に持たせる案：変わる理由が別のものを混ぜることになるため採らない（ADR-006・ADR-007）。
