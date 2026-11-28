# Entities — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/units-generation/unit-of-work.md`（U1 の範囲）、`inception/units-generation/unit-of-work-story-map.md`（U1 が扱う要件）、`inception/requirements-analysis/requirements.md`（FR1.7・FR4.6 ほか）、`inception/domain-design/components.md`（部品とエンティティの持ち主）、`inception/contract-design/contract-summary.md`（C1 共通の値の型・C7 エラーの契約・E1 コマンド・E2 エントリポイント定義・E5 実行ID）。回答は `functional-design-questions.md`（Q1〜Q4）。

u1 は全部品を最小で通す Unit です。共通の値の型（C1）は要件の全体に合わせてここで定義し（unit-of-work.md の全体の方針）、部品ごとのエンティティは u1 で使う項目だけを持ちます。後の Unit が項目を足すときは、互換のある追加として加えます（contract-summary.md の変更の決まり）。

## Entity Model

```yaml
# source-of-truth: u1-walking-skeleton のエンティティ
value_types:                      # C1 共通の値の型（持ち主：CoreModel。すべて不変）
  - name: MethodSignature
    description: メソッドの正規形（FR1.7）。等しさと並び順は text で決まる
    attributes:
      - { name: declaringType, type: string, required: true, constraints: "FQCN。入れ子の型は $ で区切る" }
      - { name: name, type: string, required: true, constraints: "コンストラクタは <init>" }
      - { name: parameterTypes, type: "list<string>", required: true, default: [], constraints: "型引数を消した FQCN。可変長引数は配列（末尾に []）" }
    derived:
      - { name: text, rule: BR1.1 }
  - name: MethodSelector
    description: 定義ファイルでのメソッドの指定。引数を省くと、その名前のすべてのオーバーロードを指す（FR1.7）
    attributes:
      - { name: declaringType, type: string, required: true }
      - { name: name, type: string, required: true }
      - { name: parameterTypes, type: "list<string>", required: false, constraints: "省略（なし）と空の並び（引数なし）を区別する" }
  - name: LineCounts
    description: code / comment / blank の行数の組
    attributes:
      - { name: code, type: integer, required: true, min: 0 }
      - { name: comment, type: integer, required: true, min: 0 }
      - { name: blank, type: integer, required: true, min: 0 }
  - name: SixBucketCounts
    description: メソッド内とメソッド外の行数の組（FR2.3）
    attributes:
      - { name: inMethod, type: LineCounts, required: true }
      - { name: outsideMethod, type: LineCounts, required: true }
  - name: Fraction
    description: 正確な分数の行数（FR4.6）
    attributes:
      - { name: numerator, type: "integer（桁数の上限なし）", required: true }
      - { name: denominator, type: "integer（桁数の上限なし）", required: true, min: 1 }
    constraints: [BR1.2]
  - name: FractionalCounts
    description: code / comment / blank の分数の組
    attributes:
      - { name: code, type: Fraction, required: true }
      - { name: comment, type: Fraction, required: true }
      - { name: blank, type: Fraction, required: true }
  - name: AllocationTarget
    description: 行の行き先。機能か、機能以外の枠のどちらか1つ
    attributes:
      - { name: kind, type: enum, allowed: [FEATURE, BUCKET], required: true }
      - { name: featureId, type: string, required: "kind が FEATURE のとき" }
      - { name: bucket, type: enum, allowed: [PLATFORM, UNREACHED, UNATTRIBUTED, UNPARSED], required: "kind が BUCKET のとき" }
  - name: ImplicitRole
    enum: [ENTRY_POINT, INJECT_CONSTRUCTOR, GETTER_SETTER, NORMAL]
    description: この順で優先（FR2.5）。u1 が付けるのは ENTRY_POINT と NORMAL だけ（BR4.5）
  - name: ReachKind
    enum: [ENTRY_POINT, DIRECT, IMPLICIT_CLASS_FALLBACK]
    description: この順で優先（FR3.9）。u1 が付けるのは ENTRY_POINT と DIRECT だけ（BR7.2）
  - name: AllocationMode
    enum: [EQUAL_REACH, CALL_COUNT]
    description: u1 が使うのは EQUAL_REACH だけ（BR8.1）
  - name: ShareKind
    enum: [DIRECT, ALLOCATED, IMPLICIT]
    description: 機能ごとの内訳の種類（FR4.7）。u1 が付けるのは DIRECT と ALLOCATED だけ（BR8.6）
  - name: LineClass
    enum: [CODE, COMMENT, BLANK]
  - name: ParseStatus
    enum: [PARSED, UNPARSED]
  - name: Diagnostic
    description: 続けられる問題の記録（C7 の recoverable）
    attributes:
      - { name: severity, type: enum, allowed: [WARNING, INFO], required: true }
      - { name: kind, type: enum, allowed: [PARSE_FAILED, ENCODING_INVALID, CALL_UNRESOLVED, ENTRYPOINT_NOT_FOUND, MESSAGE_FALLBACK, EQUAL_SPLIT_FALLBACK], required: true }
      - { name: relativePath, type: string, required: false }
      - { name: line, type: integer, required: false, min: 1 }
      - { name: message, type: string, required: true, constraints: "英語の内部の説明。表示の文言は Messages が kind から作る" }
  - name: AllocationInput
    description: 按分の入力（C1。ADR-005）。AllocationEngine はこれだけを受け取る
    attributes:
      - { name: runId, type: string, required: true }
      - { name: allocationMode, type: AllocationMode, required: true }
      - { name: features, type: "list<{featureId, description?}>", required: true }
      - { name: files, type: "list<{relativePath, parseStatus, totals: LineCounts, outsideMethod: LineCounts, unattributed: LineCounts}>", required: true }
      - { name: methods, type: "list<{signature, relativePath, declaringType, annotations, implicitRole, inMethod: LineCounts}>", required: true }
      - { name: reaches, type: "list<{featureId, signature, reachKind, callCount}>", required: true }
      - { name: platformRules, type: list, required: true, default: [], constraints: "u1 では常に空（基盤コード定義は u4・u5）" }
      - { name: typeAnnotations, type: list, required: true, default: [] }

entities:
  - name: EffectiveSettings          # 持ち主：Cli
    identifier: runId
    description: 1回の実行で実際に使った設定。u1 は analyze の主要な引数だけを持つ
    attributes:
      - { name: command, type: enum, allowed: [analyze], required: true }
      - { name: projectRoot, type: path, required: true, constraints: "存在するディレクトリ" }
      - { name: entrypointsPath, type: path, required: true, constraints: "読める YAML ファイル" }
      - { name: outputDir, type: path, required: true, default: "./fsa-out" }
      - { name: allocationMode, type: AllocationMode, required: true, default: EQUAL_REACH }
      - { name: rulesetVersion, type: string, required: true, default: "1.0" }
      - { name: reportLanguage, type: enum, allowed: [ja], required: true, default: ja }
      - { name: sourceOfEachValue, type: "map<key, argument|default>", required: true }
    relationships:
      - { to: Run, cardinality: "1:1", direction: "EffectiveSettings -> Run（runId で結ぶ）" }
  - name: Run                        # 持ち主：RunStore
    identifier: runId
    attributes:
      - { name: runId, type: string, required: true, unique: true, constraints: "YYYYMMDDTHHMMSSZ-<8桁の16進>（E5。BR9.1）" }
      - { name: rulesetVersion, type: string, required: true }
      - { name: startedAt, type: "timestamp（UTC）", required: true }
      - { name: toolVersion, type: string, required: true }
      - { name: runDirectory, type: path, required: true, unique: true, constraints: "<outputDir>/<runId>。既存なら作らない" }
  - name: FeatureDefinition          # 持ち主：DefinitionLoader
    identifier: featureId
    attributes:
      - { name: featureId, type: string, required: true, unique: "定義ファイルの中で一意", constraints: "英数字・_・-、1〜64文字" }
      - { name: description, type: string, required: false }
      - { name: entrypoints, type: "list<MethodSelector>", required: true, min: 1 }
  - name: Module                     # 持ち主：ProjectScanner
    identifier: modulePath
    attributes:
      - { name: modulePath, type: string, required: true, constraints: "u1 では常にルート（\".\"）" }
      - { name: buildSystem, type: enum, allowed: [NONE], required: true, constraints: "u1 は Maven / Gradle を見ない（u4）" }
  - name: SourceFile                 # 持ち主：ProjectScanner
    identifier: relativePath
    attributes:
      - { name: relativePath, type: string, required: true, unique: true, constraints: "対象ルートからの相対。区切りは /" }
      - { name: modulePath, type: string, required: true }
      - { name: isTestCode, type: boolean, required: true, default: false }
    relationships:
      - { to: Module, cardinality: "N:1", direction: "SourceFile -> Module" }
  - name: FileLineProfile            # 持ち主：LineClassifier
    identifier: relativePath
    attributes:
      - { name: relativePath, type: string, required: true }
      - { name: lineClasses, type: "list<LineClass>", required: true, constraints: "物理行の数と同じ長さ" }
      - { name: totals, type: LineCounts, required: true }
    relationships:
      - { to: SourceFile, cardinality: "1:1", direction: "FileLineProfile -> SourceFile" }
  - name: FileMeasurement            # 持ち主：StructureAnalyzer
    identifier: relativePath
    attributes:
      - { name: relativePath, type: string, required: true }
      - { name: sixBucketCounts, type: SixBucketCounts, required: true }
      - { name: unattributed, type: LineCounts, required: true }
      - { name: parseStatus, type: ParseStatus, required: true }
      - { name: parseFailureReason, type: string, required: "parseStatus が UNPARSED のとき" }
    constraints: [BR4.4]
    relationships:
      - { to: FileLineProfile, cardinality: "1:1", direction: "FileMeasurement -> FileLineProfile" }
  - name: MethodUnit                 # 持ち主：StructureAnalyzer
    identifier: signature
    attributes:
      - { name: signature, type: MethodSignature, required: true, unique: true }
      - { name: declaringType, type: string, required: true }
      - { name: relativePath, type: string, required: true }
      - { name: startLine, type: integer, required: true, min: 1 }
      - { name: endLine, type: integer, required: true, constraints: "startLine 以上" }
      - { name: inMethod, type: LineCounts, required: true }
      - { name: annotations, type: "list<string>", required: true, default: [] }
      - { name: implicitRole, type: ImplicitRole, required: true, default: NORMAL }
    relationships:
      - { to: SourceFile, cardinality: "N:1", direction: "MethodUnit -> SourceFile" }
  - name: TypeUnit                   # 持ち主：StructureAnalyzer
    identifier: fqcn
    description: u1 では呼び出しの解決に使う最小の情報だけを持つ（アノテーション・親の型は u2）
    attributes:
      - { name: fqcn, type: string, required: true, unique: true }
      - { name: relativePath, type: string, required: true }
  - name: CallSite                   # 持ち主：CallGraphBuilder
    identifier: callSiteId
    attributes:
      - { name: callSiteId, type: string, required: true, unique: true, constraints: "<relativePath>:<line>:<column>（BR6.1）" }
      - { name: caller, type: MethodSignature, required: true }
      - { name: callee, type: MethodSignature, required: true }
      - { name: relativePath, type: string, required: true }
      - { name: line, type: integer, required: true, min: 1 }
      - { name: column, type: integer, required: true, min: 1 }
      - { name: dispatchTargetCount, type: integer, required: true, default: 1, constraints: "u1 では常に 1" }
    relationships:
      - { to: MethodUnit, cardinality: "N:1", direction: "CallSite -> MethodUnit（caller・callee）" }
  - name: UnresolvedCall             # 持ち主：CallGraphBuilder
    identifier: callSiteId
    attributes:
      - { name: callSiteId, type: string, required: true, unique: true }
      - { name: caller, type: MethodSignature, required: true }
      - { name: expressionText, type: string, required: true }
      - { name: reason, type: enum, allowed: [NOT_IN_SOURCE, NOT_SUPPORTED_YET, AMBIGUOUS], required: true }
      - { name: relativePath, type: string, required: true }
      - { name: line, type: integer, required: true, min: 1 }
    relationships:
      - { to: MethodUnit, cardinality: "N:1", direction: "UnresolvedCall -> MethodUnit（caller）" }
  - name: FeatureReach               # 持ち主：ReachabilityAnalyzer
    identifier: "featureId + signature"
    attributes:
      - { name: featureId, type: string, required: true }
      - { name: signature, type: MethodSignature, required: true }
      - { name: reachKind, type: ReachKind, required: true }
      - { name: callCount, type: integer, required: true, min: 0 }
    relationships:
      - { to: FeatureDefinition, cardinality: "N:1", direction: "FeatureReach -> FeatureDefinition" }
      - { to: MethodUnit, cardinality: "N:1", direction: "FeatureReach -> MethodUnit" }
  - name: AllocationShare            # 持ち主：AllocationEngine
    identifier: "target + signature-or-path"
    attributes:
      - { name: target, type: AllocationTarget, required: true }
      - { name: signature, type: MethodSignature, required: "メソッド内の行の分のとき" }
      - { name: relativePath, type: string, required: true }
      - { name: counts, type: FractionalCounts, required: true }
      - { name: shareKind, type: ShareKind, required: "target が機能のとき" }
    relationships:
      - { to: AllocationResult, cardinality: "N:1", direction: "AllocationShare -> AllocationResult" }
  - name: AllocationResult           # 持ち主：AllocationEngine
    identifier: runId
    attributes:
      - { name: runId, type: string, required: true }
      - { name: allocationMode, type: AllocationMode, required: true }
      - { name: shares, type: "list<AllocationShare>", required: true }
      - { name: perFeature, type: "map<featureId, {total: FractionalCounts, direct: FractionalCounts, allocated: FractionalCounts, implicit: FractionalCounts}>", required: true, constraints: "到達が 0 の機能も 0 で持つ" }
      - { name: buckets, type: "map<Bucket, FractionalCounts>", required: true, constraints: "4つの枠をすべて持つ（0 でも）" }
      - { name: grandTotals, type: LineCounts, required: true }
      - { name: reconciliation, type: "{status: OK|NG, diff: FractionalCounts}", required: true }
      - { name: diagnostics, type: "list<Diagnostic>", required: true, default: [] }
    constraints: [BR8.5]

errors:                              # C7 エラーの契約（持ち主：u1）
  - name: FsaInputException
    attributes: [file?, line?, item?, reason, fix]
    exitCode: 1
  - name: FsaSchemaMismatchException
    extends: FsaInputException
    exitCode: 1
    note: 型だけを定義する。投げるのは u5（report コマンド）
  - name: FsaInternalException
    attributes: [cause]
    exitCode: 3
```

## 要約

- **共通の値の型**（CoreModel）：シグネチャ（`MethodSignature`）と定義での指定（`MethodSelector`）、行数の組、分数（`Fraction`）、枠と行き先、各種の列挙、診断（`Diagnostic`）、按分の入力（`AllocationInput`）。C1 のとおり要件の全体に合わせて定義し、u1 が使わない値（`INJECT_CONSTRUCTOR`・`CALL_COUNT` など）も列挙には含めます。
- **部品ごとのエンティティ**：components.md の持ち主のとおりです。u1 では、モジュールはルート1つだけ、型の情報は FQCN とパスだけ、呼び出しの実装の数は常に 1 です。
- **エラー**：C7 の3つの例外の型を u1 で定義します（Q3）。中間データの版違いの例外は型だけを用意し、使うのは u5 です。
- `MethodSelector` は、引数を省いた指定（すべてのオーバーロード）と引数なしの指定を区別するために、`MethodSignature` と別の値にしました（FR1.7）。
