# Entities — u3-call-graph（到達解析②の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U3 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（CallSite・UnresolvedCall・FeatureReach の持ち主）、`inception/contract-design/contract-summary.md`（C1・C3・C7・E5）。規則は `rules.md`。

u1 で作ったエンティティに、要件で必要な項目と値を互換のある追加として足します。項目を消したり意味を変えたりはしません（CallSite と UnresolvedCall の一意の条件だけを、BR2.1 のとおり「(callSiteId, caller, callee)」「(callSiteId, caller)」に改めます）。

## Entity Model

```yaml
# source-of-truth: u3-call-graph で足す・仕上げるエンティティ
entities:
  - name: CallSite                   # 持ち主：CallGraphBuilder
    identifier: "(callSiteId, caller, callee)"
    changes: 一意の条件を改める。dispatchTargetCount に実際の値を入れる
    attributes:
      - { name: callSiteId, type: string, required: true, constraints: "<relativePath>:<line>:<column>。1つの式に呼び出し先や呼び出し元が複数なら同じ値（BR2.1）" }
      - { name: caller, type: MethodSignature, required: true, note: "合成のメソッド（<init>()・<clinit>()）のこともある（BR3.4）" }
      - { name: callee, type: MethodSignature, required: true }
      - { name: relativePath, type: string, required: true }
      - { name: line, type: int, required: true }
      - { name: column, type: int, required: true }
      - { name: dispatchTargetCount, type: int, required: true, constraints: "1 以上。BR4.1 の呼び出し先の数" }
  - name: UnresolvedCall             # 持ち主：CallGraphBuilder
    identifier: "(callSiteId, caller)"
    changes: 理由の値を追加、一意の条件を改める
    attributes:
      - { name: callSiteId, type: string, required: true }
      - { name: caller, type: MethodSignature, required: true }
      - { name: expressionText, type: string, required: true, note: "DisplayText で加工する" }
      - { name: reason, type: "enum[NOT_IN_SOURCE, NOT_SUPPORTED_YET, AMBIGUOUS, RECEIVER_UNKNOWN, NO_IMPLEMENTATION, DYNAMIC, RESOLVER_ERROR]", required: true, note: "RECEIVER_UNKNOWN・NO_IMPLEMENTATION・DYNAMIC・RESOLVER_ERROR を追加（BR6.1）" }
      - { name: relativePath, type: string, required: true }
      - { name: line, type: int, required: true }
  - name: CallGraph                  # 持ち主：CallGraphBuilder
    changes: 項目を追加
    attributes:
      - { name: callSites, type: "list<CallSite>", required: true }
      - { name: unresolved, type: "list<UnresolvedCall>", required: true }
      - { name: syntheticMethods, type: "list<MethodSignature>", required: true, default: [], note: "追加。BR3.4 の合成のメソッド" }
      - { name: externalCallCount, type: int, required: true, default: 0, note: "追加。BR1.2 の外部の呼び出しの数" }
      - { name: diagnostics, type: "list<Diagnostic>", required: true }
  - name: ClasspathSpec              # 持ち主：CallGraphBuilder
    changes: 変更なし（u4 が展開した JAR の並びが入る）
    attributes:
      - { name: entries, type: "list<Path>", required: true }
  - name: CallEdgeContributor        # 持ち主：CallGraphBuilder（差し込み口）
    changes: 新規（契約 C3 のとおり）
    attributes:
      - { name: "contribute(StructureResult, CallGraph)", type: "list<CallSite>", required: true, note: "初版の本番の構成では登録しない（BR5.1）。登録は CallGraphBuilder.create(List<CallEdgeContributor>)" }
  - name: FeatureReach               # 持ち主：ReachabilityAnalyzer
    identifier: "featureId + signature"
    changes: 項目を追加
    attributes:
      - { name: featureId, type: string, required: true }
      - { name: signature, type: MethodSignature, required: true, constraints: "ソースのメソッド（合成を除く）" }
      - { name: reachKind, type: ReachKind, required: true }
      - { name: callCount, type: int, required: true }
      - { name: shortestPath, type: "list<MethodSignature>", required: true, note: "追加。起点から始まり signature で終わる（BR8.1）。途中に合成のメソッドが入ることがある" }
  - name: ReachResult                # 持ち主：ReachabilityAnalyzer
    changes: 変更なし
    attributes:
      - { name: reaches, type: "list<FeatureReach>", required: true }
      - { name: unreachedMethods, type: "list<MethodSignature>", required: true }
      - { name: diagnostics, type: "list<Diagnostic>", required: true }
```

## 関係

- MethodUnit（u2）1 — 0..* CallSite（caller・callee）。合成のメソッドは CallGraph.syntheticMethods にだけある。
- FeatureDefinition（u4）1 — 0..* FeatureReach。FeatureReach は MethodUnit 1つに対応する。
- TypeUnit（u2）の supertypes を推移的にたどって、BR4.1 の子の型を決める。
- MethodUnit.implicitRole（u2）の GETTER_SETTER・INJECT_CONSTRUCTOR を、BR7.2 で使う。
