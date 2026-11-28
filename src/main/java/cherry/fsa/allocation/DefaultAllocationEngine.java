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

import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.FeatureInput;
import cherry.fsa.core.AllocationInput.FileInput;
import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.ReachInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.AllocationTarget;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.FsaInternalException;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ShareKind;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * 按分の部品の既定の実装（functional-spec.md WF5）。分数で正確に計算し、丸めない。
 */
final class DefaultAllocationEngine implements AllocationEngine {

    @Override
    public AllocationResult allocate(AllocationInput input) {
        if (input.allocationMode() != AllocationMode.EQUAL_REACH) {
            throw new FsaInternalException("allocation mode " + input.allocationMode() + " is not supported in u1");
        }

        SortedSet<String> featureIds = new TreeSet<>();
        for (FeatureInput feature : input.features()) {
            featureIds.add(feature.featureId());
        }

        // 到達：シグネチャごとに、到達した機能（辞書順）
        Map<MethodSignature, SortedSet<String>> reachedBy = new TreeMap<>();
        for (ReachInput reach : input.reaches()) {
            if (!featureIds.contains(reach.featureId())) {
                throw new FsaInternalException("reach refers to an unknown feature: " + reach.featureId());
            }
            reachedBy.computeIfAbsent(reach.signature(), k -> new TreeSet<>()).add(reach.featureId());
        }

        // ファイルごとのメソッド（シグネチャの辞書順）
        Map<String, FileInput> files = new TreeMap<>();
        for (FileInput file : input.files()) {
            if (files.put(file.relativePath(), file) != null) {
                throw new FsaInternalException("duplicate file in allocation input: " + file.relativePath());
            }
        }
        Map<String, List<MethodInput>> methodsByFile = new TreeMap<>();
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

        // 手順 1：全体総量
        LineCounts grandTotals = LineCounts.ZERO;
        for (FileInput file : files.values()) {
            grandTotals = grandTotals.plus(file.totals());
        }

        List<AllocationShare> shares = new ArrayList<>();
        for (FileInput file : files.values()) {
            String path = file.relativePath();
            // 手順 2：解析不可のファイルは全行を UNPARSED（BR8.4）
            if (file.parseStatus() == ParseStatus.UNPARSED) {
                addIfNonZero(
                        shares,
                        AllocationTarget.bucket(Bucket.UNPARSED),
                        null,
                        path,
                        FractionalCounts.of(file.totals()),
                        null);
                continue;
            }

            // 手順 3：メソッドを1つずつ按分する（BR8.1・BR8.2）
            Map<AllocationTarget, Fraction> weights = new TreeMap<>();
            for (MethodInput method : methodsByFile.getOrDefault(path, List.of())) {
                FractionalCounts inMethod = FractionalCounts.of(method.inMethod());
                Set<String> reaching = reachedBy.getOrDefault(method.signature(), new TreeSet<>());
                if (reaching.isEmpty()) {
                    AllocationTarget target = AllocationTarget.bucket(Bucket.UNREACHED);
                    addIfNonZero(shares, target, method.signature(), path, inMethod, null);
                    weights.merge(target, inMethod.total(), Fraction::plus);
                } else {
                    Fraction portion = Fraction.of(1, reaching.size());
                    ShareKind kind = reaching.size() == 1 ? ShareKind.DIRECT : ShareKind.ALLOCATED;
                    FractionalCounts each = inMethod.times(portion);
                    for (String featureId : reaching) {
                        AllocationTarget target = AllocationTarget.feature(featureId);
                        addIfNonZero(shares, target, method.signature(), path, each, kind);
                        weights.merge(target, each.total(), Fraction::plus);
                    }
                }
            }

            // 手順 4：メソッド外の行を、行き先ごとの比率で按分する（BR8.3）
            FractionalCounts outside = FractionalCounts.of(file.outsideMethod());
            Fraction totalWeight = weights.values().stream().reduce(Fraction.ZERO, Fraction::plus);
            if (totalWeight.isZero()) {
                addIfNonZero(shares, AllocationTarget.bucket(Bucket.UNREACHED), null, path, outside, null);
            } else {
                for (Map.Entry<AllocationTarget, Fraction> entry : weights.entrySet()) {
                    AllocationTarget target = entry.getKey();
                    FractionalCounts part = outside.times(entry.getValue().dividedBy(totalWeight));
                    addIfNonZero(shares, target, null, path, part, target.isFeature() ? ShareKind.ALLOCATED : null);
                }
            }

            // 手順 5：未帰属の行（BR8.4）
            addIfNonZero(
                    shares,
                    AllocationTarget.bucket(Bucket.UNATTRIBUTED),
                    null,
                    path,
                    FractionalCounts.of(file.unattributed()),
                    null);
        }

        // 手順 6：機能ごとの合計と内訳（BR8.6）、枠ごとの合計
        Map<String, FractionalCounts[]> perFeatureParts = new TreeMap<>();
        for (String featureId : featureIds) {
            perFeatureParts.put(featureId, zeros(4));
        }
        Map<Bucket, FractionalCounts> buckets = new EnumMap<>(Bucket.class);
        for (Bucket bucket : Bucket.values()) {
            buckets.put(bucket, FractionalCounts.ZERO);
        }
        FractionalCounts sumOfTargets = FractionalCounts.ZERO;
        for (AllocationShare share : shares) {
            sumOfTargets = sumOfTargets.plus(share.counts());
            if (share.target().isFeature()) {
                FractionalCounts[] parts = perFeatureParts.get(share.target().featureId());
                parts[0] = parts[0].plus(share.counts());
                int index = switch (share.shareKind()) {
                    case DIRECT -> 1;
                    case ALLOCATED -> 2;
                    case IMPLICIT -> 3;
                };
                parts[index] = parts[index].plus(share.counts());
            } else {
                buckets.merge(share.target().bucket(), share.counts(), FractionalCounts::plus);
            }
        }
        Map<String, FeatureTotals> perFeature = new TreeMap<>();
        for (Map.Entry<String, FractionalCounts[]> entry : perFeatureParts.entrySet()) {
            FractionalCounts[] parts = entry.getValue();
            FractionalCounts breakdown = parts[1].plus(parts[2]).plus(parts[3]);
            if (!breakdown.equals(parts[0])) {
                throw new FsaInternalException("feature breakdown does not match its total: " + entry.getKey());
            }
            perFeature.put(entry.getKey(), new FeatureTotals(parts[0], parts[1], parts[2], parts[3]));
        }

        // 手順 7：総量の整合（BR8.5）
        Reconciliation reconciliation =
                Reconciliation.of(FractionalCounts.of(grandTotals).minus(sumOfTargets));

        // 手順 8：決まった順に並べる（BR8.7）
        shares.sort(AllocationShare.ORDER);

        return new AllocationResult(
                input.runId(),
                input.allocationMode(),
                shares,
                perFeature,
                buckets,
                grandTotals,
                reconciliation,
                List.of(),
                List.of());
    }

    private static void addIfNonZero(
            List<AllocationShare> shares,
            AllocationTarget target,
            MethodSignature signature,
            String relativePath,
            FractionalCounts counts,
            ShareKind kind) {
        if (!counts.isZero()) {
            shares.add(new AllocationShare(target, signature, relativePath, counts, kind));
        }
    }

    private static FractionalCounts[] zeros(int size) {
        FractionalCounts[] array = new FractionalCounts[size];
        java.util.Arrays.fill(array, FractionalCounts.ZERO);
        return array;
    }
}
