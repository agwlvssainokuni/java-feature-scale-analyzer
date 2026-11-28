# Contract Summary — 機能別コード規模計測ツール（Feature Scale Analyzer）

上流の成果物：`inception/units-generation/unit-of-work.md`（7 Unit）、`inception/units-generation/unit-of-work-dependency.md`（依存関係）、`inception/domain-design/components.md`（13 部品・CoreModel・AllocationInput）、`inception/requirements-analysis/requirements.md`（FR1〜FR7、NFR1〜NFR10）。回答は `contract-design-questions.md`（Q1〜Q5）。

このツールは1つの実行可能 JAR です。Unit の間の契約は、同じ JAR の中で部品が受け渡す Java の型と呼び出し方です（ネットワーク越しの API はありません。NFR5）。外部との契約は、利用者が書くファイル、コマンドの引数と終了コード、出力するファイルです。

## Contracts

| # | Provider Unit | Consumer | Mechanism | Owner |
|---|---|---|---|---|
| C1 | u1-walking-skeleton（CoreModel） | u2, u3, u4, u5, u6 | shared schema（Java の record と enum） | u1 |
| C2 | u1-walking-skeleton → u2-size-measurement（LineClassifier・StructureAnalyzer） | u3, u5, u6 | Java のインターフェース（同じ JAR の中の同期呼び出し） | u2 |
| C3 | u1-walking-skeleton → u3-call-graph（CallGraphBuilder・ReachabilityAnalyzer） | u5 | Java のインターフェース | u3 |
| C4 | u1-walking-skeleton → u4-inputs（DefinitionLoader・ProjectScanner・設定） | u3, u5, u6 | Java のインターフェース | u4 |
| C5 | u1-walking-skeleton → u5-allocation-output（AllocationEngine・RunStore・ReportWriter・Messages） | Cli（u5 が仕上げる。u7 は Cli を通して使う） | Java のインターフェース | u5 |
| C6 | u6-entrypoint-suggester（EntrypointSuggester） | u7（Cli から） | Java のインターフェース | u6 |
| C7 | 全 Unit | Cli | エラーの契約（例外の種類と診断の記録） | u1 |
| E1 | Cli のコマンド（analyze：u1 が作り u5 が仕上げる、report：u5、suggest-entrypoints：u6） | External: 利用者（ターミナル） | CLI（引数・標準出力・終了コード） | コマンドごと：analyze と report は u5、suggest-entrypoints は u6。共通のオプション（--config・--lang・--help・--version）と終了コードは u5 |
| E2 | u4-inputs（DefinitionLoader） | External: 利用者が書くエントリポイント定義 | ファイル形式（YAML / JSON） | u4 |
| E3 | u4-inputs（DefinitionLoader） | External: 利用者が書く基盤コード定義 | ファイル形式（YAML / JSON / CSV） | u4 |
| E4 | u4-inputs（Cli の設定） | External: 利用者が書く設定ファイル | ファイル形式（YAML） | u4 |
| E5 | u5-allocation-output（RunStore） | External: `report` コマンドと、検証する人・スクリプト | ファイル形式（JSON Lines・JSON。schemaVersion つき） | u5 |
| E6 | u5-allocation-output（ReportWriter） | External: 読む人・表計算・BI・スクリプト | ファイル形式（jsonl / json・csv・md） | u5 |

「→」は、u1 で最小の形を作り、矢印の先の Unit が仕上げて持ち主になることを表します。

## C1 共通の値の型（CoreModel）

パッケージ：`cherry.fsa.core`。すべて不変（record または enum）です。

```yaml
# shared-schema: CoreModel（cherry.fsa.core）
schemaVersion: "1.0"
types:
  MethodSignature:            # FR1.7 の正規形
    fields:
      declaringType: string   # FQCN（入れ子は $ で区切る。例：cherry.app.Outer$Inner）
      name: string            # コンストラクタは "<init>"
      parameterTypes: [string]  # 型引数を消した FQCN。可変長は "java.lang.String[]"
    text: "<declaringType>#<name>(<parameterTypes をカンマ区切り、空白なし>)"
    order: text の辞書順
  LineCounts:
    fields: { code: int, comment: int, blank: int }
  SixBucketCounts:
    fields:
      inMethod: LineCounts
      outsideMethod: LineCounts
  Fraction:                   # FR4.6 の正確な値
    fields: { numerator: BigInteger, denominator: BigInteger }   # 分母は正、既約
    json: "分子/分母 の文字列（例：\"10/3\"）。整数は \"5\""
  FractionalCounts:
    fields: { code: Fraction, comment: Fraction, blank: Fraction }
  Bucket:                     # 機能以外の枠
    enum: [PLATFORM, UNREACHED, UNATTRIBUTED, UNPARSED]
  AllocationTarget:
    oneOf:
      - { kind: FEATURE, featureId: string }
      - { kind: BUCKET, bucket: Bucket }
  ImplicitRole:
    enum: [ENTRY_POINT, INJECT_CONSTRUCTOR, GETTER_SETTER, NORMAL]   # この順で優先（FR2.5）
  ReachKind:
    enum: [ENTRY_POINT, DIRECT, IMPLICIT_CLASS_FALLBACK]             # この順で優先（FR3.9）
  AllocationMode:
    enum: [EQUAL_REACH, CALL_COUNT]
  ShareKind:                  # FR4.7 の内訳
    enum: [DIRECT, ALLOCATED, IMPLICIT]
  AllocationInput:            # 按分の入力（ADR-005）
    fields:
      runId: string
      allocationMode: AllocationMode
      features: [{ featureId: string, description: string? }]
      files:
        - relativePath: string           # "/" 区切り、対象ルートからの相対
          parseStatus: { enum: [PARSED, UNPARSED] }
          totals: LineCounts
          outsideMethod: LineCounts      # メソッド外（未帰属を除く）
          unattributed: LineCounts
      methods:
        - signature: MethodSignature
          relativePath: string
          declaringType: string
          annotations: [string]          # FQCN
          implicitRole: ImplicitRole
          inMethod: LineCounts
      reaches:
        - featureId: string
          signature: MethodSignature
          reachKind: ReachKind
          callCount: int                 # その機能の到達範囲にある呼び出し箇所の数（FR3.2）
      platformRules:                     # E3 を読んだ結果
        - ruleId: string
          granularity: { enum: [FILE, CLASS, METHOD] }
          pattern: string
          matchBy: { enum: [GLOB, FQCN, PACKAGE, SUFFIX, ANNOTATION, SIGNATURE] }
      typeAnnotations:                   # クラス単位の基盤指定（アノテーション）に使う
        - fqcn: string
          relativePath: string
          annotations: [string]
```

## C2〜C6 部品のインターフェース

パッケージは部品ごとに `cherry.fsa.<部品名を小文字にしたもの>` です（例：`cherry.fsa.linecount`）。外に見せるのは、下のインターフェースと C1 の型と、各部品の結果の record だけです。ほかは package-private にします。境界の違反は ArchUnit のテストで検出します（contract-design Q1）。

```yaml
# java-interface: 部品のインターフェース（すべて同期呼び出し、同じ JAR の中）
interfaces:
  ProjectScanner:            # C4（u4 が仕上げる）
    scan(ScanRequest) -> ScanResult
    ScanRequest: { projectRoot: Path, modules: [string]?, excludeModules: [string], excludePatterns: [glob], includeTests: boolean }
    ScanResult:  { modules: [Module], sourceFiles: [SourceFile], diagnostics: [Diagnostic] }
  LineClassifier:            # C2（u2 が仕上げる）
    classify(SourceFile, byte[] content) -> FileLineProfile
    FileLineProfile: { relativePath, lineClasses: [CODE|COMMENT|BLANK], totals: LineCounts, diagnostics: [Diagnostic] }
  StructureAnalyzer:         # C2（u2 が仕上げる）
    analyze(List<SourceFile>, Map<relativePath, FileLineProfile>, Set<MethodSelector> entrypoints) -> StructureResult   # 定義での指定のまま受け取る（引数を省いた指定は、メソッドの一覧ができるまで展開できないため。u1 の Code Generation で変更）
    StructureResult: { files: [FileMeasurement], methods: [MethodUnit], types: [TypeUnit], parsed: ParsedSources, diagnostics: [Diagnostic] }
    # ParsedSources は構文木への参照。CallGraphBuilder と EntrypointSuggester だけが使う（不透明な型として渡す）
  CallGraphBuilder:          # C3（u3 が仕上げる）
    build(StructureResult, ClasspathSpec) -> CallGraph
    CallGraph: { callSites: [CallSite], unresolved: [UnresolvedCall], diagnostics: [Diagnostic] }
    CallEdgeContributor:     # FR3.5 の差し込み口（初版は実装なし）
      contribute(StructureResult, CallGraph) -> [CallSite]
  ReachabilityAnalyzer:      # C3（u3 が仕上げる）
    analyze(CallGraph, StructureResult, List<FeatureDefinition>) -> ReachResult
    ReachResult: { reaches: [FeatureReach], unreachedMethods: [MethodSignature], diagnostics: [Diagnostic] }
  DefinitionLoader:          # C4（u4 が仕上げる）
    loadEntrypoints(Path) -> List<FeatureDefinition>        # E2
    loadPlatformRules(Path) -> List<PlatformRule>           # E3
  AllocationEngine:          # C5（u5 が仕上げる）
    allocate(AllocationInput) -> AllocationResult
    AllocationResult: { runId, allocationMode, shares: [AllocationShare], perFeature, buckets, grandTotals: LineCounts,
                        reconciliation: { status: OK|NG, diff: FractionalCounts }, equalSplitFallbacks: [MethodSignature],
                        diagnostics: [Diagnostic] }   # 均等割りへの切り替えは kind: EQUAL_SPLIT_FALLBACK として diagnostics にも入れる
    # Cli は各部品の diagnostics をまとめて RunStore に渡し、RunStore が intermediate/diagnostics.jsonl に書く
  RunStore:                  # C5（u5 が仕上げる）
    createRun(EffectiveSettings, sourceRunId?) -> Run
    writeIntermediate(Run, ScanResult, StructureResult, CallGraph, ReachResult, List<FeatureDefinition>, List<Diagnostic>) -> void   # E5
    writeDiagnostics(Run, List<Diagnostic>) -> void   # 按分の段階の diagnostics を追記する
    readIntermediate(Path runDirectory) -> IntermediateData       # schemaVersion を確かめる
    IntermediateData: { run: Run, allocationInput: AllocationInput, entrypointDefinitionDigest: string, diagnostics: [Diagnostic] }
  ReportWriter:              # C5（u5 が仕上げる）
    write(ReportModel, Set<Format>, Language, Path runDirectory) -> List<Path>   # E6
  Messages:                  # C5（u5 が仕上げる）
    text(MessageKey, Language, Object... args) -> String
  EntrypointSuggester:       # C6（u6）
    suggest(StructureResult) -> List<EntrypointCandidate>
    writeTemplate(List<EntrypointCandidate>, Path output) -> void   # E2 の形で書く
```

## C7 エラーの契約

```yaml
# error-contract（contract-design Q4）
fatal:                         # 続けられない誤り：例外で Cli まで伝える
  FsaInputException:           # 入力の誤り（FR1.6・FR4.9・FR7.1）
    fields: { file: Path?, line: int?, item: string?, reason: string, fix: string }
    exitCode: 1
  FsaSchemaMismatchException:  # 中間データの版が違う（E5）
    extends: FsaInputException
    exitCode: 1
  FsaInternalException:        # 予期しない内部エラー（FR7.2）
    exitCode: 3
result:                        # 結果としての不整合（例外ではない）
  reconciliation.status == NG: # FR4.8
    exitCode: 2                # 出力を書いた後で Cli が決める
recoverable:                   # 続けられる問題：例外にせず diagnostics に記録して続ける（NFR9）
  Diagnostic:
    fields:
      severity: { enum: [WARNING, INFO] }
      kind: { enum: [PARSE_FAILED, ENCODING_INVALID, CALL_UNRESOLVED, ENTRYPOINT_NOT_FOUND, MESSAGE_FALLBACK, EQUAL_SPLIT_FALLBACK] }
      relativePath: string?
      line: int?
      message: string          # 英語の内部の説明。表示は Messages が kind から作る
```

## E1 コマンドの契約

起動：`java -jar feature-scale-analyzer-<version>.jar <subcommand> [options]`。以下では `fsa` と書きます。

```yaml
# cli-contract（FR7・FR1.4・rough-mockups Q1）
subcommands:
  analyze:
    options:
      --project-root: { type: path, required: true }
      --entrypoints:  { type: path, required: true }        # E2
      --platform:     { type: path, required: false }       # E3
      --config:       { type: path, required: false }       # E4
      --output-dir:   { type: path, default: "./fsa-out" }
      --format:       { type: "jsonl|json|csv|md のカンマ区切り", default: "jsonl,csv,md" }
      --allocation:   { type: "EQUAL_REACH|CALL_COUNT", default: EQUAL_REACH }
      --ruleset-version: { type: string, default: "1.0" }
      --lang:         { type: "ja|en", default: ja }          # レポートとターミナル表示（RA-Q9）
      --include-tests: { type: flag, default: false }
      --module:       { type: string, repeatable: true }      # 対象モジュールの明示
      --exclude-module: { type: string, repeatable: true }
      --exclude:      { type: glob, repeatable: true }        # 既定に追加："**/build/**", "**/target/**"
      --classpath:    { type: "パスの並び（OS のパス区切り）。JAR かディレクトリ（直下の *.jar）", required: false }   # FR3.11、u4 の BR5.5
  report:
    options:
      --run-dir:      { type: path, required: true }          # 元の実行のディレクトリ
      --entrypoints:  { type: path, required: false }         # 渡すときは中間データと一致すること（FR4.9）
      --platform:     { type: path, required: false }
      --config, --output-dir, --format, --allocation, --ruleset-version, --lang: { analyze と同じ }
  suggest-entrypoints:
    options:
      --project-root: { type: path, required: true }
      --output:       { type: path, default: "./entrypoints.yaml" }   # 既にあれば上書きせず終了コード 1
      --config, --include-tests, --module, --exclude-module, --exclude, --lang: { analyze と同じ }
global:
  --help: 全オプションの一覧
  --version: ツールの版
precedence: "引数 > 設定ファイル > 既定値"     # FR1.4
stdout: 進み具合（1段階1行）と要約。状態は OK / NG の文字（FR5.6）
stderr: エラー（何が・どこで・なぜ・どう直すか）
exitCodes: { 0: 正常, 1: 入力の誤り, 2: 総量の不整合, 3: 予期しない内部エラー }   # FR7.2
```

## E2 エントリポイント定義

```yaml
# file-schema: エントリポイント定義（YAML。JSON でも同じ構造）
schemaVersion: "1.0"            # 省略時は "1.0"
features:                       # 必須。1件以上
  - featureId: ORDER_PLACE      # 必須。英数字・_・-（1〜64文字）。ファイル内で一意
    description: 受注登録       # 任意
    entrypoints:                # 必須。1件以上
      - method: cherry.app.order.OrderController#place(cherry.app.order.OrderForm)   # FR1.7 の正規形
      - method: cherry.app.order.OrderBatch#run                                       # 引数を省くと全オーバーロード
  - featureId: ORDER_CANCEL
    entrypoints:
      - method: cherry.app.order.OrderController#cancel
# 同じ method を複数の featureId に書いてよい（1つの起点に複数機能。FR1.2）
```

## E3 基盤コード定義

```yaml
# file-schema: 基盤コード定義（YAML。JSON でも同じ構造）
schemaVersion: "1.0"
rules:                          # 必須。0件でもよい
  - id: common-util             # 任意。省略時は規則の並びの番号から "rule-<番号>"（1 から）を振る（3形式で同じ id になるように。u4 の Functional Design で変更）
    file: "**/common/**/*.java"           # ファイル単位（glob、"/" 区切り）
  - class: { package: cherry.app.common }  # クラス単位：package / fqcn / suffix / annotation のどれか1つ
  - class: { suffix: Util }
  - class: { annotation: org.springframework.context.annotation.Configuration }
  - method: cherry.app.order.OrderService#audit(java.lang.String)   # メソッド単位（FR1.7 の正規形）
```

```yaml
# file-schema: 基盤コード定義（CSV）
header: "id,granularity,matchBy,pattern"     # 1行目は見出し（必須）
rows:
  - "common-util,FILE,GLOB,**/common/**/*.java"
  - ",CLASS,SUFFIX,Util"
  - ",METHOD,SIGNATURE,\"cherry.app.order.OrderService#audit(java.lang.String)\""
rules: "RFC 4180 の引用規則。granularity は FILE|CLASS|METHOD、matchBy は GLOB|FQCN|PACKAGE|SUFFIX|ANNOTATION|SIGNATURE"
```

## E4 設定ファイル

```yaml
# file-schema: 設定ファイル（YAML）。キーは E1 のオプション名から "--" を除き lowerCamelCase にしたもの
schemaVersion: "1.0"
projectRoot: ../target-repo     # パスは設定ファイルのある場所からの相対で解釈する
entrypoints: ./entrypoints.yaml
platform: ./platform.yaml
outputDir: ./fsa-out
format: [jsonl, csv, md]
allocation: EQUAL_REACH
rulesetVersion: "1.0"
lang: ja
includeTests: false
modules: []
excludeModules: []
exclude: ["**/generated/**"]
classpath: []
# 知らないキーは入力の誤り（終了コード 1）とし、キーの書き間違いに気づけるようにする
```

## E5 中間データ

実行ディレクトリ：`<outputDir>/<runId>/`。`runId` は `YYYYMMDDTHHMMSSZ-<8桁の16進>`（例：`20261128T100000Z-1a2b3c4d`）。既存のディレクトリは上書きしません（FR5.1）。

```yaml
# file-schema: 中間データ（JSON Lines。各行は1つの JSON。キーは lowerCamelCase）
schemaVersion: "1.0"            # 互換のない変更で大きい方の番号を上げる（contract-design Q2）
files:
  intermediate/run.json:        # 1つの JSON
    { schemaVersion, runId, rulesetVersion, toolVersion, startedAt, sourceRunId, settings, entrypointDefinitionDigest }
    settings:                   # 実際に使った設定（E4 と同じキー。パスは絶対パスに解決したもの）と、各値の出どころ
      { command, projectRoot, entrypoints, platform, config, outputDir, format, allocation, rulesetVersion, lang,
        includeTests, modules, excludeModules, exclude, classpath,
        sourceOfEachValue: { <キー>: "argument|config|default" } }
  intermediate/features.jsonl:  # 機能の一覧（エントリポイント定義を読んだ結果。到達が 0 件の機能も含む）
    { runId, rulesetVersion, featureId, description, entrypoints }   # entrypoints は FR1.7 の正規形の並び
  intermediate/platform-rules.jsonl:   # 使った基盤コード定義（report で --platform を渡さないときに使う）
    { runId, rulesetVersion, ruleId, granularity, matchBy, pattern }
  intermediate/files.jsonl:     # 1ファイル1行
    { runId, rulesetVersion, relativePath, module, parseStatus, parseFailureReason, totals, inMethod, outsideMethod, unattributed }
  intermediate/types.jsonl:
    { runId, rulesetVersion, fqcn, relativePath, annotations, supertypes, isInterface, isSpringComponent }
  intermediate/methods.jsonl:
    { runId, rulesetVersion, signature, relativePath, startLine, endLine, implicitRole, inMethod, annotations }
  intermediate/callsites.jsonl:
    { runId, rulesetVersion, callSiteId, caller, callee, relativePath, line, column, dispatchTargetCount }
  intermediate/unresolved.jsonl:
    { runId, rulesetVersion, callSiteId, caller, expressionText, reason, relativePath, line }
  intermediate/reach.jsonl:
    { runId, rulesetVersion, featureId, signature, reachKind, callCount, shortestPath }   # shortestPath はシグネチャの並び
  intermediate/diagnostics.jsonl:
    { runId, rulesetVersion, severity, kind, relativePath, line, message }
reading:
  - report は run.json の schemaVersion の大きい方の番号が違えば読まない（FsaSchemaMismatchException、終了コード 1）
  - 知らないキーは無視する（項目の追加は互換のある変更）
  - entrypointDefinitionDigest は、正規化したエントリポイント定義の SHA-256。report に渡された定義と比べる（FR4.9）
  - report の AllocationInput の作り方：features は features.jsonl から、platformRules は --platform が渡されればそのファイルから、なければ platform-rules.jsonl から、files・methods・reaches・typeAnnotations は files / methods / reach / types の各 jsonl から組み立てる
note: expressionText にはソースコードの断片が入る。出力先は利用者が管理する（decisions.md ADR-004）
```

## E6 結果の出力

```yaml
# file-schema: 結果の出力（キーと列名は lowerCamelCase。値は FR4.6 の正確な値を分数の文字列で持ち、表示用の丸めた値も持つ）
files:
  result/features.jsonl | result/features.csv:   # 機能ごと
    columns: [runId, rulesetVersion, allocationMode, featureId, code, comment, blank,
              codeDisplay, commentDisplay, blankDisplay,
              directCode, allocatedCode, implicitCode, reachedMethodCount]
  result/buckets.jsonl | result/buckets.csv:     # 枠ごと
    columns: [runId, rulesetVersion, allocationMode, bucket, code, comment, blank, codeDisplay, commentDisplay, blankDisplay]
  result/shares.jsonl | result/shares.csv:       # 按分の明細
    columns: [runId, target, featureId, bucket, signature, relativePath, shareKind, matchedRuleId, code, comment, blank]
  result/reconciliation.json:
    { runId, status: "OK|NG", grandTotals, sumOfTargets, diff, displayRoundingNotes }
  result/result.json:            # --format json のとき。上の内容を1つの JSON にまとめたもの
  report.md:                     # FR5.5 の6節。言語は --lang
csv:
  encoding: UTF-8（BOM なし）
  newline: LF
  quoting: RFC 4180（カンマ・引用符・改行を含む値は二重引用符で囲む）   # FR5.4
display:
  rounding: 小数第2位で四捨五入（*Display 列と md）
  note: 丸めで表示上の合計がずれたら reconciliation.json の displayRoundingNotes と md に差を書く（FR4.6）
order: 機能は featureId の辞書順、明細は target・relativePath・signature の辞書順（NFR3）
```

## 契約の持ち主と変更の決まり

- 各契約の持ち主は、上の表の Owner の Unit です。持ち主の Unit の Functional Design で、細部（項目の型・検証の規則）を決めます。この文書の形と食い違う変更は、この文書を先に直してから行います。
- 互換のある変更（項目・列・任意のキー・enum の値の追加）は、持ち主の Unit だけで行えます。読む側は、知らない項目を無視します。ただし E4 の設定ファイルは、書き間違いに気づけるよう、知らないキーを入力の誤りにします。
- 互換のない変更（項目の削除・名前の変更・意味の変更）は、使う側の Unit の設計と合わせて行い、ファイル形式なら `schemaVersion` の大きい方の番号を上げます。
- C1（CoreModel）は u1 で要件の全体に合わせて定義します。後の Unit で型を足すときは、互換のある変更として加えます。
- 外部との契約（E1〜E6）の変更は、ツールのバージョン（SemVer）にも反映します。初版は 0.1.0 なので、1.0.0 までは互換のない変更があり得ることを、使い方の説明に書きます。

## Open questions

| Contract | Question | Blocks |
|---|---|---|
| C2 | StructureResult の `parsed`（構文木への参照）の具体的な型は、選ぶ AST 解析ライブラリで決まる。ライブラリの選定（raid-log.md R-01：Java 25 の構文への対応とライセンスの確認）を、u1 に着手する前の条件として Delivery Planning に渡す。選定までは、`parsed` を不透明な型として扱う | u1, u2 |
| E1 | 設定ファイルの `classpath` と `--classpath` で、ディレクトリ（`*.jar` をすべて読む）を指定できるようにするか（解決済み：u4 の Functional Design Q7 で A。ディレクトリは直下の `*.jar` を辞書順に読み、下はたどらない） | なし |
