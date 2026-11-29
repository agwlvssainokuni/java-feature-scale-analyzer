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
import cherry.fsa.core.AllocationTarget;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.ShareKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * 按分の規則と総量の整合のテスト（BR8.1〜BR8.7）。実装より先に書く（team.md の Testing Posture）。
 *
 * <p>手で作った {@link AllocationInput} だけで動かし、ほかの部品も Spring も使わない（NFR8.4）。
 */
class DefaultAllocationEngineTest {

    private final AllocationEngine engine = new DefaultAllocationEngine();

    // ---- 入力を組み立てる道具 ----

    private static MethodSignature sig(String type, String name) {
        return new MethodSignature(type, name, List.of());
    }

    private static FeatureInput feature(String id) {
        return new FeatureInput(id, null);
    }

    private static FileInput parsedFile(String path, LineCounts totals, LineCounts outside, LineCounts unattributed) {
        return new FileInput(path, ParseStatus.PARSED, totals, outside, unattributed);
    }

    private static MethodInput method(MethodSignature signature, String path, LineCounts inMethod) {
        return new MethodInput(signature, path, signature.declaringType(), List.of(), ImplicitRole.NORMAL, inMethod);
    }

    private static ReachInput reach(String featureId, MethodSignature signature) {
        return new ReachInput(featureId, signature, ReachKind.DIRECT, 1);
    }

    private static AllocationInput input(
            List<FeatureInput> features, List<FileInput> files, List<MethodInput> methods, List<ReachInput> reaches) {
        return new AllocationInput(
                "20261128T100000Z-1a2b3c4d",
                AllocationMode.EQUAL_REACH,
                features,
                files,
                methods,
                reaches,
                List.of(),
                List.of());
    }

    private static LineCounts code(long code) {
        return new LineCounts(code, 0, 0);
    }

    private static FractionalCounts fcode(Fraction code) {
        return new FractionalCounts(code, Fraction.ZERO, Fraction.ZERO);
    }

    private static List<AllocationShare> sharesTo(AllocationResult result, AllocationTarget target) {
        return result.shares().stream().filter(s -> s.target().equals(target)).toList();
    }

    // ---- BR8.1 均等割り ----

    @Test
    void tenLinesSharedByThreeFeaturesAreTenThirdsEachAndSumToTen() {
        MethodSignature shared = sig("a.Service", "validate");
        AllocationInput in = input(
                List.of(feature("F1"), feature("F2"), feature("F3")),
                List.of(parsedFile("a/Service.java", code(10), LineCounts.ZERO, LineCounts.ZERO)),
                List.of(method(shared, "a/Service.java", code(10))),
                List.of(reach("F1", shared), reach("F2", shared), reach("F3", shared)));

        AllocationResult result = engine.allocate(in);

        Fraction third = Fraction.of(10, 3);
        for (String id : List.of("F1", "F2", "F3")) {
            assertThat(result.perFeature().get(id).total()).isEqualTo(fcode(third));
        }
        Fraction sum =
                result.perFeature().values().stream().map(t -> t.total().code()).reduce(Fraction.ZERO, Fraction::plus);
        assertThat(sum).isEqualTo(Fraction.of(10));
        assertThat(result.reconciliation().isOk()).isTrue();
    }

    @Test
    void oneFeatureIsDirectAndTwoOrMoreAreAllocated() {
        MethodSignature only = sig("a.Service", "register");
        MethodSignature shared = sig("a.Service", "validate");
        AllocationInput in = input(
                List.of(feature("F1"), feature("F2")),
                List.of(parsedFile("a/Service.java", code(6), LineCounts.ZERO, LineCounts.ZERO)),
                List.of(method(only, "a/Service.java", code(2)), method(shared, "a/Service.java", code(4))),
                List.of(reach("F1", only), reach("F1", shared), reach("F2", shared)));

        AllocationResult result = engine.allocate(in);

        AllocationShare onlyShare = result.shares().stream()
                .filter(s -> only.equals(s.signature()))
                .findFirst()
                .orElseThrow();
        assertThat(onlyShare.shareKind()).isEqualTo(ShareKind.DIRECT);
        assertThat(onlyShare.counts()).isEqualTo(fcode(Fraction.of(2)));
        assertThat(result.shares().stream().filter(s -> shared.equals(s.signature())))
                .hasSize(2)
                .allSatisfy(s -> {
                    assertThat(s.shareKind()).isEqualTo(ShareKind.ALLOCATED);
                    assertThat(s.counts()).isEqualTo(fcode(Fraction.of(2)));
                });
        assertThat(result.perFeature().get("F1").direct()).isEqualTo(fcode(Fraction.of(2)));
        assertThat(result.perFeature().get("F1").allocated()).isEqualTo(fcode(Fraction.of(2)));
    }

    // ---- BR8.2 未到達 ----

    @Test
    void unreachedMethodGoesToUnreached() {
        MethodSignature reached = sig("a.Service", "register");
        MethodSignature legacy = sig("a.Service", "legacyExport");
        AllocationInput in = input(
                List.of(feature("F1")),
                List.of(parsedFile("a/Service.java", code(8), LineCounts.ZERO, LineCounts.ZERO)),
                List.of(method(reached, "a/Service.java", code(5)), method(legacy, "a/Service.java", code(3))),
                List.of(reach("F1", reached)));

        AllocationResult result = engine.allocate(in);

        List<AllocationShare> unreached = sharesTo(result, AllocationTarget.bucket(Bucket.UNREACHED));
        assertThat(unreached).hasSize(1);
        assertThat(unreached.getFirst().signature()).isEqualTo(legacy);
        assertThat(unreached.getFirst().shareKind()).isNull();
        assertThat(result.buckets().get(Bucket.UNREACHED)).isEqualTo(fcode(Fraction.of(3)));
    }

    // ---- BR8.3 メソッド外の行の比率按分 ----

    @Test
    void outsideMethodLinesFollowTheRatioOfMethodLines() {
        MethodSignature m1 = sig("a.Service", "big");
        MethodSignature m2 = sig("a.Service", "small");
        AllocationInput in = input(
                List.of(feature("F1"), feature("F2")),
                List.of(parsedFile("a/Service.java", code(48), code(8), LineCounts.ZERO)),
                List.of(method(m1, "a/Service.java", code(30)), method(m2, "a/Service.java", code(10))),
                List.of(reach("F1", m1), reach("F2", m2)));

        AllocationResult result = engine.allocate(in);

        AllocationShare outsideF1 = sharesTo(result, AllocationTarget.feature("F1")).stream()
                .filter(s -> s.signature() == null)
                .findFirst()
                .orElseThrow();
        AllocationShare outsideF2 = sharesTo(result, AllocationTarget.feature("F2")).stream()
                .filter(s -> s.signature() == null)
                .findFirst()
                .orElseThrow();
        assertThat(outsideF1.counts()).isEqualTo(fcode(Fraction.of(6)));
        assertThat(outsideF2.counts()).isEqualTo(fcode(Fraction.of(2)));
        assertThat(outsideF1.shareKind()).isEqualTo(ShareKind.ALLOCATED);
        assertThat(result.perFeature().get("F1").total()).isEqualTo(fcode(Fraction.of(36)));
        assertThat(result.perFeature().get("F2").total()).isEqualTo(fcode(Fraction.of(12)));
    }

    @Test
    void fileWithoutMethodsPutsOutsideLinesIntoUnreached() {
        AllocationInput in = input(
                List.of(feature("F1")),
                List.of(parsedFile(
                        "a/OrderLine.java", new LineCounts(3, 1, 1), new LineCounts(3, 1, 1), LineCounts.ZERO)),
                List.of(),
                List.of());

        AllocationResult result = engine.allocate(in);

        assertThat(result.buckets().get(Bucket.UNREACHED)).isEqualTo(FractionalCounts.of(new LineCounts(3, 1, 1)));
        assertThat(result.perFeature().get("F1").total()).isEqualTo(FractionalCounts.ZERO);
    }

    // ---- BR8.4 未帰属・解析不可・基盤 ----

    @Test
    void unattributedLinesGoToUnattributed() {
        MethodSignature m = sig("a.Service", "run");
        AllocationInput in = input(
                List.of(feature("F1")),
                List.of(parsedFile(
                        "a/Service.java", new LineCounts(4, 2, 1), LineCounts.ZERO, new LineCounts(0, 2, 1))),
                List.of(method(m, "a/Service.java", code(4))),
                List.of(reach("F1", m)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.buckets().get(Bucket.UNATTRIBUTED)).isEqualTo(FractionalCounts.of(new LineCounts(0, 2, 1)));
        assertThat(sharesTo(result, AllocationTarget.bucket(Bucket.UNATTRIBUTED)))
                .singleElement()
                .satisfies(s -> assertThat(s.relativePath()).isEqualTo("a/Service.java"));
    }

    @Test
    void unparsedFileGoesEntirelyToUnparsed() {
        AllocationInput in = input(
                List.of(feature("F1")),
                List.of(new FileInput(
                        "a/Broken.java",
                        ParseStatus.UNPARSED,
                        new LineCounts(5, 2, 1),
                        new LineCounts(5, 2, 1),
                        LineCounts.ZERO)),
                List.of(),
                List.of());

        AllocationResult result = engine.allocate(in);

        assertThat(result.buckets().get(Bucket.UNPARSED)).isEqualTo(FractionalCounts.of(new LineCounts(5, 2, 1)));
        assertThat(result.buckets().get(Bucket.UNREACHED)).isEqualTo(FractionalCounts.ZERO);
        assertThat(result.reconciliation().isOk()).isTrue();
    }

    @Test
    void platformIsAlwaysZeroAndEveryBucketIsPresent() {
        AllocationInput in = input(
                List.of(feature("F1")),
                List.of(parsedFile("a/X.java", code(1), code(1), LineCounts.ZERO)),
                List.of(),
                List.of());

        AllocationResult result = engine.allocate(in);

        assertThat(result.buckets()).containsOnlyKeys(Bucket.values());
        assertThat(result.buckets().get(Bucket.PLATFORM)).isEqualTo(FractionalCounts.ZERO);
    }

    // ---- BR8.5 総量の整合 ----

    @Test
    void reconcilesCodeCommentAndBlankSeparately() {
        MethodSignature m1 = sig("a.Service", "a");
        MethodSignature m2 = sig("a.Service", "b");
        LineCounts in1 = new LineCounts(7, 3, 2);
        LineCounts in2 = new LineCounts(2, 1, 1);
        LineCounts outside = new LineCounts(5, 1, 2);
        LineCounts unattributed = new LineCounts(0, 1, 1);
        LineCounts totals = in1.plus(in2).plus(outside).plus(unattributed);
        AllocationInput in = input(
                List.of(feature("F1"), feature("F2"), feature("F3")),
                List.of(
                        parsedFile("a/Service.java", totals, outside, unattributed),
                        parsedFile("a/Model.java", new LineCounts(4, 1, 1), new LineCounts(4, 1, 1), LineCounts.ZERO)),
                List.of(method(m1, "a/Service.java", in1), method(m2, "a/Service.java", in2)),
                List.of(reach("F1", m1), reach("F2", m1), reach("F3", m1), reach("F2", m2)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.grandTotals()).isEqualTo(totals.plus(new LineCounts(4, 1, 1)));
        assertThat(result.reconciliation().status()).isEqualTo(Reconciliation.Status.OK);
        assertThat(result.reconciliation().diff()).isEqualTo(FractionalCounts.ZERO);
        FractionalCounts sum = result.shares().stream()
                .map(AllocationShare::counts)
                .reduce(FractionalCounts.ZERO, FractionalCounts::plus);
        assertThat(sum).isEqualTo(FractionalCounts.of(result.grandTotals()));
        assertThat(result.sumOfTargets()).isEqualTo(sum);
    }

    @Test
    void mismatchedTotalsAreNgWithTheDifference() {
        // 細工した入力：ファイルの合計 10 行に対して、メソッドとメソッド外の行は 7 行しかない
        MethodSignature m = sig("a.Service", "run");
        AllocationInput in = input(
                List.of(feature("F1")),
                List.of(parsedFile("a/Service.java", new LineCounts(10, 2, 0), code(2), LineCounts.ZERO)),
                List.of(method(m, "a/Service.java", code(5))),
                List.of(reach("F1", m)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.reconciliation().status()).isEqualTo(Reconciliation.Status.NG);
        assertThat(result.reconciliation().diff()).isEqualTo(FractionalCounts.of(new LineCounts(3, 2, 0)));
    }

    // ---- BR8.6 内訳 ----

    @Test
    void breakdownSumsToFeatureTotal() {
        MethodSignature only = sig("a.Service", "register");
        MethodSignature shared = sig("a.Service", "validate");
        AllocationInput in = input(
                List.of(feature("F1"), feature("F2")),
                List.of(parsedFile(
                        "a/Service.java", new LineCounts(9, 2, 1), new LineCounts(3, 0, 0), LineCounts.ZERO)),
                List.of(
                        method(only, "a/Service.java", new LineCounts(2, 1, 0)),
                        method(shared, "a/Service.java", new LineCounts(4, 1, 1))),
                List.of(reach("F1", only), reach("F1", shared), reach("F2", shared)));

        AllocationResult result = engine.allocate(in);

        for (FeatureTotals totals : result.perFeature().values()) {
            assertThat(totals.direct().plus(totals.allocated()).plus(totals.implicit()))
                    .isEqualTo(totals.total());
            assertThat(totals.implicit()).isEqualTo(FractionalCounts.ZERO);
        }
        assertThat(result.perFeature().get("F1").direct()).isEqualTo(FractionalCounts.of(new LineCounts(2, 1, 0)));
    }

    @Test
    void featureWithoutReachIsIncludedWithZero() {
        MethodSignature m = sig("a.Service", "run");
        AllocationInput in = input(
                List.of(feature("F1"), feature("UNUSED")),
                List.of(parsedFile("a/Service.java", code(3), LineCounts.ZERO, LineCounts.ZERO)),
                List.of(method(m, "a/Service.java", code(3))),
                List.of(reach("F1", m)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.perFeature()).containsKey("UNUSED");
        // u5（entities.md）：FeatureTotals に featureId と reachedMethodCount を足したので、0 の値は機能ごとに作る（u1 の FeatureTotals.ZERO
        // から直した）
        assertThat(result.perFeature().get("UNUSED"))
                .isEqualTo(new FeatureTotals(
                        "UNUSED",
                        FractionalCounts.ZERO,
                        FractionalCounts.ZERO,
                        FractionalCounts.ZERO,
                        FractionalCounts.ZERO,
                        0));
    }

    // ---- BR8.7 並び順 ----

    @Test
    void resultDoesNotDependOnInputOrder() {
        MethodSignature a = sig("a.A", "a");
        MethodSignature b = sig("a.B", "b");
        MethodSignature c = sig("a.B", "c");
        List<FeatureInput> features = List.of(feature("F2"), feature("F1"), feature("F3"));
        List<FileInput> files = List.of(
                parsedFile("a/B.java", new LineCounts(9, 1, 1), new LineCounts(2, 0, 0), new LineCounts(0, 1, 0)),
                parsedFile("a/A.java", new LineCounts(5, 1, 0), new LineCounts(1, 0, 0), LineCounts.ZERO));
        List<MethodInput> methods = List.of(
                method(c, "a/B.java", new LineCounts(3, 0, 1)),
                method(a, "a/A.java", new LineCounts(4, 1, 0)),
                method(b, "a/B.java", new LineCounts(4, 0, 0)));
        List<ReachInput> reaches =
                List.of(reach("F3", b), reach("F1", a), reach("F2", b), reach("F1", b), reach("F2", c));

        AllocationResult expected = engine.allocate(input(features, files, methods, reaches));

        Random random = new Random(42);
        for (int i = 0; i < 5; i++) {
            AllocationResult shuffled = engine.allocate(input(
                    shuffle(features, random),
                    shuffle(files, random),
                    shuffle(methods, random),
                    shuffle(reaches, random)));
            assertThat(shuffled).isEqualTo(expected);
        }
        assertThat(expected.perFeature().keySet()).containsExactly("F1", "F2", "F3");
        assertThat(expected.shares()).isSortedAccordingTo(AllocationShare.ORDER);
    }

    private static <T> List<T> shuffle(List<T> list, Random random) {
        List<T> copy = new ArrayList<>(list);
        Collections.shuffle(copy, random);
        return copy;
    }
}
