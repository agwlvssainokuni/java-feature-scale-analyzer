# Logical Components — u3-call-graph（到達解析②の完成）

上流の成果物：`construction/u3-call-graph/nfr-requirements/security-requirements.md`・`tech-stack-decisions.md`、`construction/u3-call-graph/functional-design/functional-spec.md`・`rules.md`、`inception/contract-design/contract-summary.md`（C3）。設計の中身は `security-design.md`。

部品の境界とパッケージ（`cherry.fsa.<部品>`）、依存の向きは u1 のとおりで変えません。外に見せる型は C3 のインターフェースと結果の record、C1 の型だけで、下の要素は package-private にします（公開と書いたものを除く）。

## 部品の中の要素

| パッケージ | 要素 | 公開 | 役割 |
|---|---|---|---|
| `cherry.fsa.callgraph` | `CallGraphBuilder.create(List<CallEdgeContributor>)` | 公開 | 差し込み口の登録（BR5.1、C3 への互換のある追加） |
| `cherry.fsa.callgraph` | `CallEdgeContributor` | 公開 | 差し込み口（C3） |
| `cherry.fsa.callgraph` | `TypeResolution` | 非公開 | `CombinedTypeSolver` の組み立て（security-design 1） |
| `cherry.fsa.callgraph` | `SourceTypeSolver` | 非公開 | u2 の構文木から型を引く |
| `cherry.fsa.callgraph` | `JdkModulePredicate` | 非公開 | `ReflectionTypeSolver` に渡す述語。JDK のシステムのモジュールだけを通す |
| `cherry.fsa.callgraph` | `SafeJarTypeSolver` | 非公開 | `JarTypeSolver` を包み、例外を「見つからない」に変える（security-design 1 の 3） |
| `cherry.fsa.callgraph` | `JarInspector` | 非公開 | 依存 JAR の事前の確かめ（`JarFile` で、実際に読む見方と同じに数える。security-design 2） |
| `cherry.fsa.callgraph` | `ResolutionCache` | 非公開 | メソッドの宣言 → 子の型の実装の一覧、型 → 子の型の一覧だけを貯める（型の名前の結果は `CombinedTypeSolver` の表に任せる） |
| `cherry.fsa.callgraph` | `TypeHierarchy` | 非公開 | 子の型の一覧、型引数の当てはめ、上書きの判定、受け継いだ実装（BR4.1） |
| `cherry.fsa.callgraph` | `CallSiteCollector` | 非公開 | 再帰を使わない走査で呼び出しの式を集め、呼び出し元を決める（BR3） |
| `cherry.fsa.callgraph` | `SyntheticMethods` | 非公開 | 合成の `<init>()`・`<clinit>()`（BR3.4） |
| `cherry.fsa.callgraph` | `SymbolSolverCallGraphBuilder` | 非公開 | 上を組み合わせた C3 の実装（u1 の `SourceOnlyCallGraphBuilder` を置き換え、その自前の解決は BR1.1 の戻り先として `FallbackResolver` に残す） |
| `cherry.fsa.reach` | `ShortestPaths` | 非公開 | 距離と直前のメソッド、経路（BR8.1） |
| `cherry.fsa.reach` | `ImplicitLinker` | 非公開 | 暗黙の紐づけの手順（BR7.2） |
| `cherry.fsa.reach` | `BreadthFirstReachabilityAnalyzer` | 非公開 | u1 の実装を広げる（`<clinit>` の辺、紐づけ、経路） |
| `cherry.fsa.cli` | `ClasspathExpander`（変更） | 非公開 | 依存 JAR の本数と合計の大きさの上限（security-design 2） |

## 依存の向き（変更なし）

```mermaid
flowchart LR
    reach --> callgraph
    reach --> structure
    reach --> definition
    callgraph --> structure
    callgraph --> core
    reach --> core
```

テキストでの説明：CallGraphBuilder は StructureAnalyzer の結果（構文木と型の情報）と CoreModel を使い、ReachabilityAnalyzer は CallGraph・StructureResult・FeatureDefinition を使います。u1 の ArchitectureRulesTest の許可表のとおりで、変えません。型の解決の部品（JavaParser の symbol solver）を使うのは `callgraph` だけです。

## ArchUnit で足す規則

- `URLClassLoader`・`ClassLoaderTypeSolver`・`JavaSymbolSolver.inject`・`com.google.common.net`・`com.google.common.io.Resources` を使わない。`cherry.fsa.callgraph` の中で `Class.forName` と `ClassLoader.loadClass` を使わない（security-design 1）。
- `com.github.javaparser.symbolsolver` を使うのは `cherry.fsa.callgraph` だけ。

## 外の依存

| 依存 | 使う部品 | 配布物 | ライセンス |
|---|---|---|---|
| `javaparser-symbol-solver-core` 3.28.2（新規） | `callgraph` | 含める | Apache-2.0 の側 |
| `javassist`・`guava`・guava の依存・`checker-qual`（新規、推移的） | `callgraph`（間接） | 含める | Apache-2.0（javassist は Apache-2.0 の側）、checker-qual は MIT |
| `javaparser-core`（u1） | `structure`・`callgraph` | 含める | Apache-2.0 の側 |

## スレッドと資源

- グラフ作りは u2 の専用スレッド1本の上で行う（並列にしない。結果の順を決まったものにするため）。到達は主のスレッド。
- `JarTypeSolver` には閉じる手段がないため、javassist の `ClassPool.cacheOpenedJarFile` を false にして、クラスファイルを読むたびに JAR を開いて閉じる（security-design 1 の 4）。グラフ作りが終わったら `JavaParserFacade.clearInstances()` で静的な表を手放す（security-design 1 の 5）。
