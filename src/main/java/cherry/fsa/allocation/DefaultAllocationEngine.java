/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.fsa.allocation;

import cherry.fsa.allocation.AllocationShare.LineScope;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.FeatureInput;
import cherry.fsa.core.AllocationInput.FileInput;
import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.ReachInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.AllocationTarget;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Diagnostic;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.ShareKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;

/**
 * 按分の部品の既定の実装（rules.md の BR1〜BR5）。分数で正確に計算し、丸めない（表示の丸めは注記の値を作るときだけ）。
 *
 * <p>ファイルごとに、ファイル単位の基盤 → 解析不可 → メソッド（基盤・機能・未到達）→ メソッド外 → 未帰属 の順に行き先を決める（functional-spec.md
 * ST1）。メソッドごとの按分は1回だけ計算し、明細と行き先の合計の両方に使う（security-design.md 1）。
 */
final class DefaultAllocationEngine implements AllocationEngine {

    /** メソッド外の行の比率の元：行き先と、PLATFORM のときの規則の id。 */
    private record RatioKey(
            AllocationTarget target, @Nullable String ruleId) implements Comparable<RatioKey> {
        private static final Comparator<RatioKey> ORDER = Comparator.comparing(RatioKey::target)
                .thenComparing(RatioKey::ruleId, Comparator.nullsFirst(Comparator.naturalOrder()));

        @Override
        public int compareTo(RatioKey other) {
            return ORDER.compare(this, other);
        }
    }

    @Override
    public AllocationResult allocate(AllocationInput input) {
        return new Run(input).allocate();
    }

    /** 1回の按分の作業場所。 */
    private static final class Run {

        private final AllocationInput input;
        private final PlatformMatcher matcher;
        private final TreeSet<String> featureIds = new TreeSet<>();
        private final Map<MethodSignature, SortedMap<String, ReachInput>> reachesBySignature = new TreeMap<>();
        private final Map<String, FileInput> files = new TreeMap<>();
        private final Map<String, List<MethodInput>> methodsByFile = new TreeMap<>();

        private final List<AllocationShare> shares = new ArrayList<>();
        private final Map<AllocationTarget, FractionAccumulator> targetTotals = new TreeMap<>();
        private final Map<String, FractionAccumulator[]> breakdown = new TreeMap<>();
        private final Map<String, FractionAccumulator> platformByRule = new TreeMap<>();
        private final List<MethodSignature> equalSplitFallbacks = new ArrayList<>();
        private final List<Diagnostic> diagnostics = new ArrayList<>();

        Run(AllocationInput input) {
            this.input = input;
            this.matcher = new PlatformMatcher(input.platformRules(), input.typeAnnotations());
            index();
        }

        private void index() {
            for (FeatureInput feature : input.features()) {
                if (!featureIds.add(feature.featureId())) {
                    throw new FsaInternalException("duplicate feature in allocation input: " + feature.featureId());
                }
            }
            for (ReachInput reach : input.reaches()) {
                if (!featureIds.contains(reach.featureId())) {
                    throw new FsaInternalException("reach refers to an unknown feature: " + reach.featureId());
                }
                SortedMap<String, ReachInput> byFeature =
                        reachesBySignature.computeIfAbsent(reach.signature(), k -> new TreeMap<>());
                if (byFeature.put(reach.featureId(), reach) != null) {
                    throw new FsaInternalException(
                            "duplicate reach in allocation input: " + reach.featureId() + " " + reach.signature());
                }
            }
            for (FileInput file : input.files()) {
                if (files.put(file.relativePath(), file) != null) {
                    throw new FsaInternalException("duplicate file in allocation input: " + file.relativePath());
                }
            }
            for (MethodInput method : input.methods()) {
                if (!files.containsKey(method.relativePath())) {
                    throw new FsaInternalException("method refers to an unknown file: " + method.signature());
                }
                methodsByFile
                        .computeIfAbsent(method.relativePath(), k -> new ArrayList<>())
                        .add(method);
            }
            for (List<MethodInput> methods : methodsByFile.values()) {
                methods.sort(Comparator.comparing(MethodInput::signature));
            }
            for (String featureId : featureIds) {
                targetTotals.put(AllocationTarget.feature(featureId), new FractionAccumulator());
                breakdown.put(featureId, new FractionAccumulator[] {
                    new FractionAccumulator(), new FractionAccumulator(), new FractionAccumulator()
                });
            }
            for (Bucket bucket : Bucket.values()) {
                targetTotals.put(AllocationTarget.bucket(bucket), new FractionAccumulator());
            }
            for (PlatformRuleInput rule : input.platformRules()) {
                platformByRule.put(rule.ruleId(), new FractionAccumulator());
            }
        }

        AllocationResult allocate() {
            LineCounts grandTotals = LineCounts.ZERO;
            for (FileInput file : files.values()) {
                grandTotals = grandTotals.plus(file.totals());
                allocateFile(file);
            }

            Map<String, FeatureTotals> perFeature = new TreeMap<>();
            // 機能と枠の合計の入れ物は index() ですべての機能と枠について作ってある
            for (String featureId : featureIds) {
                FractionalCounts total = Objects.requireNonNull(targetTotals.get(AllocationTarget.feature(featureId)))
                        .total();
                FractionAccumulator[] parts = Objects.requireNonNull(breakdown.get(featureId));
                FeatureTotals totals = new FeatureTotals(
                        featureId,
                        total,
                        parts[0].total(),
                        parts[1].total(),
                        parts[2].total(),
                        reachedMethodCount(featureId));
                if (!totals.direct()
                        .plus(totals.allocated())
                        .plus(totals.implicit())
                        .equals(total)) {
                    throw new FsaInternalException("feature breakdown does not match its total: " + featureId);
                }
                perFeature.put(featureId, totals);
            }
            Map<Bucket, FractionalCounts> buckets = new EnumMap<>(Bucket.class);
            for (Bucket bucket : Bucket.values()) {
                buckets.put(
                        bucket,
                        Objects.requireNonNull(targetTotals.get(AllocationTarget.bucket(bucket)))
                                .total());
            }

            // 総量の整合（BR4.1）：行き先ごとの合計を足し、全体総量との差を正確な値で見る
            Map<AllocationTarget, FractionalCounts> sumOfTargets = new TreeMap<>();
            FractionalCounts sum = FractionalCounts.ZERO;
            for (Map.Entry<String, FeatureTotals> entry : perFeature.entrySet()) {
                sumOfTargets.put(
                        AllocationTarget.feature(entry.getKey()),
                        entry.getValue().total());
                sum = sum.plus(entry.getValue().total());
            }
            for (Map.Entry<Bucket, FractionalCounts> entry : buckets.entrySet()) {
                sumOfTargets.put(AllocationTarget.bucket(entry.getKey()), entry.getValue());
                sum = sum.plus(entry.getValue());
            }
            Reconciliation reconciliation = Reconciliation.of(
                    FractionalCounts.of(grandTotals).minus(sum),
                    sumOfTargets,
                    DisplayRounding.notes(sumOfTargets.values(), grandTotals));

            Map<String, FractionalCounts> rules = new TreeMap<>();
            for (Map.Entry<String, FractionAccumulator> entry : platformByRule.entrySet()) {
                rules.put(entry.getKey(), entry.getValue().total());
            }
            shares.sort(AllocationShare.ORDER);
            equalSplitFallbacks.sort(Comparator.naturalOrder());
            return new AllocationResult(
                    input.runId(),
                    input.allocationMode(),
                    shares,
                    perFeature,
                    buckets,
                    grandTotals,
                    reconciliation,
                    equalSplitFallbacks,
                    diagnostics,
                    rules);
        }

        private int reachedMethodCount(String featureId) {
            int count = 0;
            for (Map.Entry<MethodSignature, SortedMap<String, ReachInput>> entry : reachesBySignature.entrySet()) {
                if (entry.getValue().containsKey(featureId)) {
                    count++;
                }
            }
            return count;
        }

        private void allocateFile(FileInput file) {
            String path = file.relativePath();
            // BR1.2：ファイル単位の基盤は、解析できたかどうかによらずファイルのすべての行
            Optional<String> fileRule = matcher.fileRule(path);
            if (fileRule.isPresent()) {
                add(
                        AllocationTarget.bucket(Bucket.PLATFORM),
                        null,
                        path,
                        LineScope.WHOLE_FILE,
                        FractionalCounts.of(file.totals()),
                        null,
                        fileRule.get());
                return;
            }
            // BR3.2：解析できなかったファイルは全行を UNPARSED
            if (file.parseStatus() == ParseStatus.UNPARSED) {
                add(
                        AllocationTarget.bucket(Bucket.UNPARSED),
                        null,
                        path,
                        LineScope.WHOLE_FILE,
                        FractionalCounts.of(file.totals()),
                        null,
                        null);
                return;
            }

            // メソッドごとの行き先（BR1.1・BR2）と、メソッド外の比率の元（BR3.1）
            Map<RatioKey, FractionAccumulator> ratio = new TreeMap<>();
            LineCounts inMethodTotal = LineCounts.ZERO;
            for (MethodInput method : methodsByFile.getOrDefault(path, List.of())) {
                inMethodTotal = inMethodTotal.plus(method.inMethod());
                allocateMethod(method, ratio);
            }

            allocateOutside(path, FractionalCounts.of(file.outsideMethod()), inMethodTotal, ratio);

            add(
                    AllocationTarget.bucket(Bucket.UNATTRIBUTED),
                    null,
                    path,
                    LineScope.UNATTRIBUTED,
                    FractionalCounts.of(file.unattributed()),
                    null,
                    null);
        }

        private void allocateMethod(MethodInput method, Map<RatioKey, FractionAccumulator> ratio) {
            FractionalCounts inMethod = FractionalCounts.of(method.inMethod());
            String path = method.relativePath();
            MethodSignature signature = method.signature();
            Optional<String> rule = matcher.methodRule(method);
            if (rule.isPresent()) {
                AllocationTarget target = AllocationTarget.bucket(Bucket.PLATFORM);
                add(target, signature, path, LineScope.IN_METHOD, inMethod, null, rule.get());
                ratio.computeIfAbsent(new RatioKey(target, rule.get()), k -> new FractionAccumulator())
                        .add(inMethod);
                return;
            }
            SortedMap<String, ReachInput> reaching = reachesBySignature.getOrDefault(signature, new TreeMap<>());
            if (reaching.isEmpty()) {
                AllocationTarget target = AllocationTarget.bucket(Bucket.UNREACHED);
                add(target, signature, path, LineScope.IN_METHOD, inMethod, null, null);
                ratio.computeIfAbsent(new RatioKey(target, null), k -> new FractionAccumulator())
                        .add(inMethod);
                return;
            }
            Map<String, Long> weights = weights(reaching, method);
            long weightSum = 0;
            for (long weight : weights.values()) {
                weightSum += weight;
            }
            for (Map.Entry<String, ReachInput> entry : reaching.entrySet()) {
                // weights() は reaching のすべての機能に重みを入れる
                Fraction portion = Fraction.of(Objects.requireNonNull(weights.get(entry.getKey())), weightSum);
                FractionalCounts counts = inMethod.times(portion);
                ShareKind kind;
                if (entry.getValue().reachKind() == ReachKind.IMPLICIT_CLASS_FALLBACK) {
                    kind = ShareKind.IMPLICIT;
                } else {
                    kind = reaching.size() == 1 ? ShareKind.DIRECT : ShareKind.ALLOCATED;
                }
                AllocationTarget target = AllocationTarget.feature(entry.getKey());
                add(target, signature, path, LineScope.IN_METHOD, counts, kind, null);
                ratio.computeIfAbsent(new RatioKey(target, null), k -> new FractionAccumulator())
                        .add(counts);
            }
        }

        /** 機能ごとの重み（BR2.1・BR2.2）。CALL_COUNT で合計が 0 なら均等にして記録する。 */
        private Map<String, Long> weights(SortedMap<String, ReachInput> reaching, MethodInput method) {
            Map<String, Long> weights = new TreeMap<>();
            if (input.allocationMode() == AllocationMode.EQUAL_REACH) {
                reaching.keySet().forEach(id -> weights.put(id, 1L));
                return weights;
            }
            long sum = 0;
            for (Map.Entry<String, ReachInput> entry : reaching.entrySet()) {
                ReachInput reach = entry.getValue();
                boolean plusOne = reach.reachKind() == ReachKind.ENTRY_POINT
                        || reach.reachKind() == ReachKind.IMPLICIT_CLASS_FALLBACK;
                long weight = (long) reach.callCount() + (plusOne ? 1 : 0);
                weights.put(entry.getKey(), weight);
                sum += weight;
            }
            if (sum == 0) {
                reaching.keySet().forEach(id -> weights.put(id, 1L));
                equalSplitFallbacks.add(method.signature());
                diagnostics.add(Diagnostic.info(
                        DiagnosticKind.EQUAL_SPLIT_FALLBACK,
                        method.relativePath(),
                        null,
                        "call-count weights of " + method.signature().text() + " sum to zero; split equally among "
                                + reaching.size() + " features"));
            }
            return weights;
        }

        /** メソッド外の行を、ファイルのメソッドの行き先の比率で行の種類ごとに分ける（BR3.1）。 */
        private void allocateOutside(
                String path,
                FractionalCounts outside,
                LineCounts inMethodTotal,
                Map<RatioKey, FractionAccumulator> ratio) {
            if (outside.isZero()) {
                return;
            }
            Map<RatioKey, FractionalCounts> sources = new TreeMap<>();
            for (Map.Entry<RatioKey, FractionAccumulator> entry : ratio.entrySet()) {
                sources.put(entry.getKey(), entry.getValue().total());
            }
            Map<RatioKey, EnumMap<LineClass, Fraction>> parts = new TreeMap<>();
            RatioKey unreached = new RatioKey(AllocationTarget.bucket(Bucket.UNREACHED), null);
            for (LineClass lineClass : LineClass.values()) {
                Fraction lines = DisplayRounding.of(outside, lineClass);
                if (lines.isZero()) {
                    continue;
                }
                // その行の種類の合計が 0 なら code の比率、code も 0 なら UNREACHED
                LineClass basis = count(inMethodTotal, lineClass) > 0
                        ? lineClass
                        : (inMethodTotal.code() > 0 ? LineClass.CODE : null);
                if (basis == null) {
                    part(parts, unreached).merge(lineClass, lines, Fraction::plus);
                    continue;
                }
                Fraction base = Fraction.of(count(inMethodTotal, basis));
                for (Map.Entry<RatioKey, FractionalCounts> source : sources.entrySet()) {
                    Fraction weight = DisplayRounding.of(source.getValue(), basis);
                    if (weight.isZero()) {
                        continue;
                    }
                    part(parts, source.getKey()).merge(lineClass, lines.times(weight.dividedBy(base)), Fraction::plus);
                }
            }
            for (Map.Entry<RatioKey, EnumMap<LineClass, Fraction>> entry : parts.entrySet()) {
                EnumMap<LineClass, Fraction> p = entry.getValue();
                AllocationTarget target = entry.getKey().target();
                add(
                        target,
                        null,
                        path,
                        LineScope.OUTSIDE_METHOD,
                        new FractionalCounts(
                                p.getOrDefault(LineClass.CODE, Fraction.ZERO),
                                p.getOrDefault(LineClass.COMMENT, Fraction.ZERO),
                                p.getOrDefault(LineClass.BLANK, Fraction.ZERO)),
                        target.isFeature() ? ShareKind.ALLOCATED : null,
                        entry.getKey().ruleId());
            }
        }

        private static EnumMap<LineClass, Fraction> part(
                Map<RatioKey, EnumMap<LineClass, Fraction>> parts, RatioKey key) {
            return parts.computeIfAbsent(key, k -> new EnumMap<>(LineClass.class));
        }

        private static long count(LineCounts counts, LineClass lineClass) {
            return switch (lineClass) {
                case CODE -> counts.code();
                case COMMENT -> counts.comment();
                case BLANK -> counts.blank();
            };
        }

        /** 明細を1件足し、行き先・内訳・規則ごとの合計にも足す（0 の明細は作らない）。 */
        private void add(
                AllocationTarget target,
                @Nullable MethodSignature signature,
                String relativePath,
                LineScope lineScope,
                FractionalCounts counts,
                @Nullable ShareKind kind,
                @Nullable String ruleId) {
            if (counts.isZero()) {
                return;
            }
            shares.add(new AllocationShare(target, signature, relativePath, lineScope, counts, kind, ruleId));
            Objects.requireNonNull(targetTotals.get(target), "target").add(counts);
            if (target.isFeature()) {
                // 機能への明細は内訳の種類と機能の ID を必ず持つ（AllocationShare と AllocationTarget のコンストラクタが確かめる）
                int index = switch (Objects.requireNonNull(kind)) {
                    case DIRECT -> 0;
                    case ALLOCATED -> 1;
                    case IMPLICIT -> 2;
                };
                Objects.requireNonNull(breakdown.get(Objects.requireNonNull(target.featureId())))[index].add(counts);
            } else if (ruleId != null) {
                platformByRule
                        .computeIfAbsent(ruleId, k -> new FractionAccumulator())
                        .add(counts);
            }
        }
    }
}
