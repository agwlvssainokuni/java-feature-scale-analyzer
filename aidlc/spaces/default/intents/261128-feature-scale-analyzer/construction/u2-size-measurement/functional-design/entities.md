# Entities — u2-size-measurement（規模計測①の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U2 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（FileLineProfile・FileMeasurement・MethodUnit・TypeUnit の持ち主）、`inception/contract-design/contract-summary.md`（C1・C2・C7・E5 の types.jsonl）。規則は `rules.md`。

u1 で作ったエンティティ（`construction/u1-walking-skeleton/functional-design/entities.md`）に、要件で必要な項目を互換のある追加として足します。項目を消したり意味を変えたりはしません。

## Entity Model

```yaml
# source-of-truth: u2-size-measurement で足す・仕上げるエンティティ
entities:
  - name: FileLineProfile            # 持ち主：LineClassifier
    identifier: relativePath
    changes: 項目を追加
    attributes:
      - { name: relativePath, type: string, required: true }
      - { name: lineClasses, type: "list<LineClass>", required: true, constraints: "物理行の数と同じ長さ（BR1.5）" }
      - { name: totals, type: LineCounts, required: true }
      - { name: hasBom, type: boolean, required: true, default: false, note: 追加（BR1.4） }
      - { name: lineTerminators, type: "set<enum[LF, CRLF, CR]>", required: true, note: 追加。混在の確認とテストに使う }
      - { name: decodedText, type: string, required: true, note: 追加。BOM を除き、読めないバイトを置き換えた本文（BR1.6）。構文解析に渡す }
      - { name: diagnostics, type: "list<Diagnostic>", required: true, default: [], note: "ENCODING_INVALID を入れる" }
  - name: FileMeasurement            # 持ち主：StructureAnalyzer
    identifier: relativePath
    changes: 変更なし（u1 の項目で足りる）
    attributes:
      - { name: relativePath, type: string, required: true }
      - { name: sixBucketCounts, type: SixBucketCounts, required: true }
      - { name: unattributed, type: LineCounts, required: true }
      - { name: parseStatus, type: ParseStatus, required: true }
      - { name: parseFailureReason, type: string, required: "UNPARSED のとき", constraints: "行・列と説明（BR5.1）" }
    constraints: [BR2.5]
  - name: MethodUnit                 # 持ち主：StructureAnalyzer
    identifier: signature
    changes: 項目を追加
    attributes:
      - { name: signature, type: MethodSignature, required: true, unique: "実行の中で一意（BR6.5）", constraints: BR6.1 }
      - { name: declaringType, type: string, required: true }
      - { name: relativePath, type: string, required: true }
      - { name: startLine, type: integer, required: true, min: 1, constraints: "構文上の範囲の始まり（BR2.2）" }
      - { name: endLine, type: integer, required: true, constraints: "構文上の範囲の終わり。startLine 以上（BR2.3）" }
      - { name: inMethod, type: LineCounts, required: true, constraints: "持ち主の行だけを数える。持ち主の行がなければ 0（BR2.3）" }
      - { name: annotations, type: "list<string>", required: true, default: [], constraints: "FQCN（BR6.2）" }
      - { name: implicitRole, type: ImplicitRole, required: true, constraints: BR4.1 }
      - { name: kind, type: "enum[METHOD, CONSTRUCTOR, COMPACT_CONSTRUCTOR, ANNOTATION_ELEMENT]", required: true, note: 追加（BR2.1） }
      - { name: hasBody, type: boolean, required: true, note: 追加。本体のないメソッドは false }
      - { name: isStatic, type: boolean, required: true, note: 追加（BR4.4） }
  - name: TypeUnit                   # 持ち主：StructureAnalyzer
    identifier: fqcn
    changes: 項目を追加（components.md の属性まで仕上げる）
    attributes:
      - { name: fqcn, type: string, required: true, unique: "実行の中で一意（重なれば BR6.5 で区別）", constraints: "入れ子は $ 区切り。enum 定数の本体は enum の FQCN $ 定数名" }
      - { name: relativePath, type: string, required: true }
      - { name: kind, type: "enum[CLASS, INTERFACE, ENUM, RECORD, ANNOTATION, ENUM_CONSTANT_BODY]", required: true, note: 追加 }
      - { name: annotations, type: "list<string>", required: true, default: [], constraints: BR6.4 }
      - { name: supertypes, type: "list<string>", required: true, default: [], constraints: BR6.4 }
      - { name: isInterface, type: boolean, required: true }
      - { name: isSpringComponent, type: boolean, required: true, constraints: BR6.3 }
      - { name: enclosingType, type: string, required: false, note: "追加。入れ子の型のとき外側の FQCN" }

value_types:
  - name: ClocExpectation            # テストだけで使う（配布物に含めない）
    description: 保存した cloc の結果の1行（BR7.1）
    attributes:
      - { name: relativePath, type: string, required: true }
      - { name: code, type: integer, required: true }
      - { name: comment, type: integer, required: true }
      - { name: blank, type: integer, required: true }
      - { name: clocVersion, type: string, required: true }
  - name: KnownClocDifference        # テストだけで使う
    description: cloc と意図して違う数え方をする場合（BR7.1、Q1）
    attributes:
      - { name: relativePath, type: string, required: true }
      - { name: bucket, type: "enum[CODE, COMMENT, BLANK]", required: true }
      - { name: reason, type: string, required: true }
```

## 要約

- **FileLineProfile**：BOM の有無、使われた改行の種類、構文解析に渡す本文を足しました。本文を一度だけ作り、LineClassifier と StructureAnalyzer で同じものを使うためです（行の区切りと構文解析の行番号がずれないようにする）。
- **MethodUnit**：宣言の種類・本体の有無・static かを足しました。GETTER_SETTER の判定（BR4.4）とテストに使います。
- **TypeUnit**：components.md の属性（アノテーション・親の型・インターフェースか・コンポーネントか）まで仕上げ、種類と外側の型を足しました。中間データ（E5 の types.jsonl）の書き出しは u5 です。
- **cloc の比較の値**：テストだけで使います。
- C1 の値の型と C2 のインターフェースは変えません。Diagnostic の種類は、ENCODING_INVALID・PARSE_FAILED が C7 にすでにあり、DUPLICATE_SIGNATURE（BR6.5）を互換のある追加として足します。
- シグネチャと型の FQCN は、C1 の AllocationInput・u3 の到達・u5 の中間データでの結合のキーなので、実行の中で一意にします（BR6.5）。
