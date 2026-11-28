# Unit Dependencies — 機能別コード規模計測ツール（Feature Scale Analyzer）

Unit の定義は `unit-of-work.md`。部品の依存は `inception/domain-design/components.md`。この文書は依存関係（どの Unit がどの Unit を必要とするか）だけを示します。作る順番は Delivery Planning で決めます。

## 依存関係（機械が読む形）

```yaml
units:
  - name: u1-walking-skeleton
    kind: service
    depends_on: []
  - name: u2-size-measurement
    kind: library
    depends_on: [u1-walking-skeleton]
  - name: u3-call-graph
    kind: library
    depends_on: [u1-walking-skeleton]
  - name: u4-inputs
    kind: library
    depends_on: [u1-walking-skeleton]
  - name: u5-allocation-output
    kind: library
    depends_on: [u2-size-measurement, u3-call-graph, u4-inputs]
  - name: u6-entrypoint-suggester
    kind: library
    depends_on: [u2-size-measurement, u4-inputs]
  - name: u7-packaging
    kind: packaging
    depends_on: [u5-allocation-output, u6-entrypoint-suggester]
```

## 依存の図

```mermaid
graph LR
    u1["u1-walking-skeleton"]
    u2["u2-size-measurement"]
    u3["u3-call-graph"]
    u4["u4-inputs"]
    u5["u5-allocation-output"]
    u6["u6-entrypoint-suggester"]
    u7["u7-packaging"]
    u2 --> u1
    u3 --> u1
    u4 --> u1
    u5 --> u2
    u5 --> u3
    u5 --> u4
    u6 --> u2
    u6 --> u4
    u7 --> u5
    u7 --> u6
```

<!-- Text fallback: 矢印は「左が右に依存する」。u2・u3・u4 は u1 に依存する。u5 は u2・u3・u4 に依存する。u6 は u2・u4 に依存する。u7 は u5・u6 に依存する。循環はない。 -->

## 依存の理由

| Unit | 依存先 | 理由 |
|---|---|---|
| u2-size-measurement | u1 | u1 の LineClassifier・StructureAnalyzer・CoreModel・ビルド設定の上に規則を足すため |
| u3-call-graph | u1 | u1 の CallGraphBuilder・ReachabilityAnalyzer と、StructureAnalyzer の基本（メソッドの範囲）を使うため |
| u4-inputs | u1 | u1 の DefinitionLoader・ProjectScanner・Cli の上に規則を足すため |
| u5-allocation-output | u2, u3, u4 | 全出力形式と report コマンドの end-to-end のテストに、6区分・暗黙の役割（u2）、呼び出し回数・到達の種別・最短経路（u3）、基盤コード定義と設定（u4）の実際の値が必要なため |
| u6-entrypoint-suggester | u2, u4 | アノテーションと型の情報（u2 の TypeUnit）を使い、出力したひな形を u4 の DefinitionLoader で読めることを確かめるため |
| u7-packaging | u5, u6 | 配布物に全コマンドと全機能を含めるため |

## Unit の間のつなぎ目

| つなぎ目 | 種類 | 内容 |
|---|---|---|
| CoreModel の値の型 | 共有の型 | 全 Unit が使う。u1 で要件の全体に合わせて定義する |
| AllocationInput | 共有の型 | u1 で定義し、u3（到達の値）・u4（基盤コード定義）・u5（按分）が使う |
| 中間データの形 | 共有のデータ | RunStore が持つ。u1 で最小の形を作り、u5 で report コマンドが読み直せる形に仕上げる |
| Cli のコマンド | 呼び出し | u1 で `analyze`、u5 で `report`、u6 で `suggest-entrypoints` を加える |

## 同時に作れる Unit

- u1 の後、u2・u3・u4 は互いに依存しないので、同時に作れます。それぞれ自分の範囲のコードとテストが、u1 の上だけで通るように作ります。
- u2 と u4 の後、u6 は u3・u5 と並行して作れます。
- 依存の向きを守る並べ方は複数あります。どれを選ぶかは Delivery Planning で決めます。

## 最初の細い一本について

最初の細い一本（walking skeleton）は u1 です。依存先がないので、最初に作れます。u1 だけで、小さなフィクスチャ1つに対して `fsa analyze` を実行し、①→②→③→md 出力と総量の整合までが動きます。後の Unit がなくても動く形にします。
