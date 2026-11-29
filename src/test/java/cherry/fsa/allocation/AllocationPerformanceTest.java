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

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.FeatureInput;
import cherry.fsa.core.AllocationInput.FileInput;
import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.ReachInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 按分の性能の小さなテスト（NFR1.4・NFR1.5、cicd-pipeline.md 2）。結果が正しく、共有ランナーの差を見込んだ 30 秒以内に終わることを確かめる。
 */
class AllocationPerformanceTest {

    private final AllocationEngine engine = AllocationEngine.create();

    private static String featureId(int i) {
        return String.format(Locale.ROOT, "F%03d", i);
    }

    private static MethodSignature sig(int file, int method) {
        return new MethodSignature(
                String.format(Locale.ROOT, "p.C%04d", file), String.format(Locale.ROOT, "m%02d", method), List.of());
    }

    private static String path(int file) {
        return String.format(Locale.ROOT, "p/C%04d.java", file);
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void tenThousandMethodsReachedByFiftyFeatures() {
        int fileCount = 1_000;
        int methodsPerFile = 10;
        int featureCount = 50;
        LineCounts inMethod = new LineCounts(3, 1, 1);
        LineCounts outside = new LineCounts(2, 1, 0);
        List<FeatureInput> features = new ArrayList<>();
        for (int f = 0; f < featureCount; f++) {
            features.add(new FeatureInput(featureId(f), null));
        }
        List<FileInput> files = new ArrayList<>();
        List<MethodInput> methods = new ArrayList<>();
        List<ReachInput> reaches = new ArrayList<>();
        for (int file = 0; file < fileCount; file++) {
            LineCounts totals = outside;
            for (int m = 0; m < methodsPerFile; m++) {
                MethodSignature signature = sig(file, m);
                methods.add(new MethodInput(
                        signature, path(file), signature.declaringType(), List.of(), ImplicitRole.NORMAL, inMethod));
                totals = totals.plus(inMethod);
                for (int f = 0; f < featureCount; f++) {
                    reaches.add(new ReachInput(featureId(f), signature, ReachKind.DIRECT, 1));
                }
            }
            files.add(new FileInput(path(file), ParseStatus.PARSED, totals, outside, LineCounts.ZERO));
        }

        AllocationResult result = engine.allocate(new AllocationInput(
                "perf", AllocationMode.EQUAL_REACH, features, files, methods, reaches, List.of(), List.of()));

        // 明細はメソッド内 10,000 × 50 件と、メソッド外 1,000 × 50 件
        assertThat(result.shares()).hasSize(10_000 * 50 + 1_000 * 50);
        assertThat(result.reconciliation().isOk()).isTrue();
        // 1ファイルは メソッド 10 個 × (3, 1, 1) ＋ メソッド外 (2, 1, 0) ＝ (32, 11, 10)。これを 1,000 ファイル分、50 機能で均等に分ける
        FractionalCounts each =
                FractionalCounts.of(new LineCounts(32_000, 11_000, 10_000)).times(Fraction.of(1, featureCount));
        for (FeatureTotals totals : result.perFeature().values()) {
            assertThat(totals.total()).isEqualTo(each);
            assertThat(totals.allocated()).isEqualTo(each);
            assertThat(totals.reachedMethodCount()).isEqualTo(10_000);
        }
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void methodSplitAmongTwoHundredFeatures() {
        int featureCount = 200;
        MethodSignature shared = sig(0, 0);
        List<FeatureInput> features = new ArrayList<>();
        List<ReachInput> reaches = new ArrayList<>();
        for (int f = 0; f < featureCount; f++) {
            features.add(new FeatureInput(featureId(f), null));
            reaches.add(new ReachInput(featureId(f), shared, ReachKind.DIRECT, f + 1));
        }
        LineCounts lines = new LineCounts(7, 3, 1);
        for (AllocationMode mode : AllocationMode.values()) {
            AllocationResult result = engine.allocate(new AllocationInput(
                    "perf",
                    mode,
                    features,
                    List.of(new FileInput(path(0), ParseStatus.PARSED, lines, LineCounts.ZERO, LineCounts.ZERO)),
                    List.of(new MethodInput(
                            shared, path(0), shared.declaringType(), List.of(), ImplicitRole.NORMAL, lines)),
                    reaches,
                    List.of(),
                    List.of()));

            assertThat(result.reconciliation().isOk()).as(mode.name()).isTrue();
            FractionalCounts sum = result.perFeature().values().stream()
                    .map(FeatureTotals::total)
                    .reduce(FractionalCounts.ZERO, FractionalCounts::plus);
            assertThat(sum).isEqualTo(FractionalCounts.of(lines));
            if (mode == AllocationMode.EQUAL_REACH) {
                assertThat(result.perFeature().get(featureId(0)).total())
                        .isEqualTo(FractionalCounts.of(lines).times(Fraction.of(1, featureCount)));
            } else {
                // 重みは呼び出し回数 1〜200、合計は 200 × 201 / 2 ＝ 20,100
                assertThat(result.perFeature().get(featureId(199)).total())
                        .isEqualTo(FractionalCounts.of(lines).times(Fraction.of(200, 20_100)));
            }
        }
    }

    @Test
    @Timeout(value = 30, unit = TimeUnit.SECONDS)
    void callCountWithTenThousandDifferentDenominators() {
        // CALL_COUNT で、メソッドごとに重みの合計がすべて違う（分母の種類が 10,000）
        int methodCount = 10_000;
        LineCounts inMethod = new LineCounts(5, 1, 1);
        List<FileInput> files = new ArrayList<>();
        List<MethodInput> methods = new ArrayList<>();
        List<ReachInput> reaches = new ArrayList<>();
        Set<Long> weightSums = new HashSet<>();
        for (int i = 0; i < methodCount; i++) {
            MethodSignature signature = sig(i, 0);
            files.add(new FileInput(path(i), ParseStatus.PARSED, inMethod, LineCounts.ZERO, LineCounts.ZERO));
            methods.add(new MethodInput(
                    signature, path(i), signature.declaringType(), List.of(), ImplicitRole.NORMAL, inMethod));
            reaches.add(new ReachInput("A", signature, ReachKind.DIRECT, i + 1));
            reaches.add(new ReachInput("B", signature, ReachKind.DIRECT, 1));
            weightSums.add((long) i + 2);
        }

        AllocationResult result = engine.allocate(new AllocationInput(
                "perf",
                AllocationMode.CALL_COUNT,
                List.of(new FeatureInput("A", null), new FeatureInput("B", null)),
                files,
                methods,
                reaches,
                List.of(),
                List.of()));

        assertThat(weightSums).hasSize(methodCount);
        assertThat(result.reconciliation().isOk()).isTrue();
        assertThat(result.perFeature()
                        .get("A")
                        .total()
                        .plus(result.perFeature().get("B").total()))
                .isEqualTo(FractionalCounts.of(new LineCounts(50_000, 10_000, 10_000)));
        assertThat(result.equalSplitFallbacks()).isEmpty();
    }
}
