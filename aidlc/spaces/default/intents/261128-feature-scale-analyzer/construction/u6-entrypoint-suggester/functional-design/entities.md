# Entities — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`inception/units-generation/unit-of-work.md`（U6 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（EntrypointCandidate の持ち主）、`inception/contract-design/contract-summary.md`（C6・E2）。規則は `rules.md`。

## Entity Model

```yaml
# source-of-truth: u6-entrypoint-suggester のエンティティ
entities:
  - name: EntrypointCandidate        # 持ち主：EntrypointSuggester（新規）
    identifier: signature
    attributes:
      - { name: signature, type: MethodSignature, required: true, note: "候補のメソッド（u2 の MethodUnit のシグネチャ）" }
      - { name: triggerKind, type: "enum[REQUEST_MAPPING, EVENT_LISTENER, SCHEDULED, RUNNER]", required: true, note: "BR1.6 の順で1つ" }
      - { name: triggerAnnotation, type: string, required: true, note: "メソッドに実際に付いていたアノテーションの FQCN（合成ならその FQCN）。RUNNER は実装したインターフェースの FQCN" }
      - { name: suggestedFeatureId, type: string, required: true, constraints: "英数字・_ の1〜64 文字。候補の中で一意（BR2.2・BR2.3）" }
      - { name: description, type: string, required: true, note: "入口の説明（BR3.1）。例：GET /orders/{id}" }
      - { name: relativePath, type: string, required: true }
      - { name: line, type: int, required: true, note: "メソッドの宣言の始まりの行" }
```

## 関係

- EntrypointCandidate 1 — 1 MethodUnit（u2。signature で結びつく）。
- ひな形の各機能（E2 の features の1件）1 — 1 EntrypointCandidate（Q2）。
- TypeUnit（u2）の annotations・supertypes を、BR1.2・BR1.4 で使う。アノテーション型（@interface）の TypeUnit のアノテーションを、BR1.1 の合成のたどりに使う。
