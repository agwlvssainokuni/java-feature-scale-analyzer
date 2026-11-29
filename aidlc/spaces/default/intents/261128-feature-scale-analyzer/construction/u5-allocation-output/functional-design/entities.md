# Entities — u5-allocation-output（按分と出力③の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U5 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（AllocationShare・AllocationResult・Run・ReportModel の持ち主）、`inception/contract-design/contract-summary.md`（C1・C5・E5・E6）。規則は `rules.md`。

u1 で作ったエンティティに、要件で必要な項目を互換のある追加として足します。項目を消したり意味を変えたりはしません。

## Entity Model

```yaml
# source-of-truth: u5-allocation-output で足す・仕上げるエンティティ
entities:
  - name: AllocationShare            # 持ち主：AllocationEngine（E6 の shares の1行）
    changes: 項目を追加
    attributes:
      - { name: target, type: AllocationTarget, required: true, note: "FEATURE（featureId）か BUCKET（bucket）" }
      - { name: signature, type: MethodSignature, required: false, note: "メソッドの行のとき。メソッド外・未帰属・解析不可のファイルのときは空" }
      - { name: relativePath, type: string, required: true }
      - { name: lineScope, type: "enum[IN_METHOD, OUTSIDE_METHOD, UNATTRIBUTED, WHOLE_FILE]", required: true, note: "追加。どの行の分か" }
      - { name: shareKind, type: ShareKind, required: false, note: "機能への行だけ DIRECT・ALLOCATED・IMPLICIT（BR5.1）。枠への行は null（u1 の不変条件：target が機能のときだけ shareKind を持つ。変えない）" }
      - { name: matchedRuleId, type: string, required: false, note: "PLATFORM のとき、当てはまった規則の id（BR1）" }
      - { name: counts, type: FractionalCounts, required: true }
  - name: FeatureTotals              # 持ち主：AllocationEngine
    changes: 内訳を3つの行の種類に広げる
    attributes:
      - { name: featureId, type: string, required: true }
      - { name: total, type: FractionalCounts, required: true }
      - { name: direct, type: FractionalCounts, required: true }
      - { name: allocated, type: FractionalCounts, required: true }
      - { name: implicit, type: FractionalCounts, required: true, constraints: "direct + allocated + implicit = total（BR5.1）" }
      - { name: reachedMethodCount, type: int, required: true }
  - name: AllocationResult           # 持ち主：AllocationEngine（C5）
    changes: 項目を追加
    attributes:
      - { name: "runId, allocationMode, shares, perFeature, buckets, grandTotals, reconciliation, equalSplitFallbacks, diagnostics", type: "C5 のとおり", required: true }
      - { name: platformByRule, type: "map<ruleId, FractionalCounts>", required: true, note: "追加。md の基盤・共通枠の節（規則ごとの行数）" }
  - name: Reconciliation             # 持ち主：AllocationEngine
    changes: 項目を追加
    attributes:
      - { name: status, type: "enum[OK, NG]", required: true }
      - { name: diff, type: FractionalCounts, required: true }
      - { name: sumOfTargets, type: "map<target, FractionalCounts>", required: true, note: "追加（BR4.1）" }
      - { name: displayRoundingNotes, type: "list<{lineClass: enum[CODE, COMMENT, BLANK], displayedSum: decimal, total: int, diff: decimal}>", required: true, note: "追加（BR4.2）。言語によらない値で持ち、md の文は Messages で作る（json には値だけを書く）" }
  - name: Run                        # 持ち主：RunStore
    changes: 項目を追加
    attributes:
      - { name: runId, type: string, required: true, constraints: "YYYYMMDDTHHMMSSZ-<8 桁の 16 進>" }
      - { name: directory, type: Path, required: true }
      - { name: startedAt, type: Instant, required: true }
      - { name: sourceRunId, type: string, required: false, note: "report のとき元の実行 ID" }
      - { name: settings, type: EffectiveSettings, required: true }
  - name: EffectiveSettings          # 持ち主：Cli
    changes: 値の出どころに sourceRun を追加（BR6.3）
    attributes:
      - { name: sourceOfEachValue, type: "map<string, enum[argument, config, default, sourceRun]>", required: true }
  - name: IntermediateData           # 持ち主：RunStore（C5）
    changes: 変更なし（C5 のとおり）
  - name: ReportModel                # 持ち主：ReportWriter
    changes: 6節の中身を持つよう広げる
    attributes:
      - { name: run, type: Run, required: true }
      - { name: allocation, type: AllocationResult, required: true }
      - { name: unresolvedCountsByReason, type: "map<Reason, int>", required: true }
      - { name: unresolvedSamples, type: "map<Reason, list<UnresolvedCall>>", required: true, constraints: "理由ごとに 50 件まで（BR8.3）" }
      - { name: unparsedFiles, type: "list<{relativePath, reason}>", required: true }
      - { name: diagnosticsSummary, type: "map<DiagnosticKind, int>", required: true }
      - { name: csvFormulaGuarded, type: boolean, required: true, note: "csv で ' を付けた値があったか（算出方法の節）" }
```

## 関係

- AllocationInput（C1）→ AllocationEngine → AllocationResult（shares・perFeature・buckets・reconciliation）。
- AllocationResult と Run と中間データの件数 → ReportModel → ReportWriter（E6 の各形式）。
- Run 1 — 1 EffectiveSettings。report の Run は sourceRunId で元の Run を指す。
