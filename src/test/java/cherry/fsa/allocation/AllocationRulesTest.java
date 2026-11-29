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

import cherry.fsa.allocation.AllocationShare.LineScope;
import cherry.fsa.allocation.Reconciliation.DisplayRoundingNote;
import cherry.fsa.core.AllocationInput;
import cherry.fsa.core.AllocationInput.FeatureInput;
import cherry.fsa.core.AllocationInput.FileInput;
import cherry.fsa.core.AllocationInput.MethodInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.Granularity;
import cherry.fsa.core.AllocationInput.PlatformRuleInput.MatchBy;
import cherry.fsa.core.AllocationInput.ReachInput;
import cherry.fsa.core.AllocationInput.TypeAnnotationInput;
import cherry.fsa.core.AllocationMode;
import cherry.fsa.core.AllocationTarget;
import cherry.fsa.core.Bucket;
import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.core.Fraction;
import cherry.fsa.core.FractionalCounts;
import cherry.fsa.core.ImplicitRole;
import cherry.fsa.core.LineClass;
import cherry.fsa.core.LineCounts;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.core.ParseStatus;
import cherry.fsa.core.ReachKind;
import cherry.fsa.core.ShareKind;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * u5 の按分の規則と総量の整合のテスト（rules.md の BR1〜BR5、FR4.1〜FR4.8 の受け入れ基準）。実装より先に書く（team.md の Testing Posture）。
 *
 * <p>手で作った {@link AllocationInput} だけで動かし、ソースも Spring も使わない（ADR-005）。
 */
class AllocationRulesTest {

    private static final String RUN_ID = "20261128T100000Z-1a2b3c4d";

    private final AllocationEngine engine = AllocationEngine.create();

    // ---- 入力を組み立てる道具 ----

    private static MethodSignature sig(String type, String name) {
        return new MethodSignature(type, name, List.of());
    }

    private static FeatureInput feature(String id) {
        return new FeatureInput(id, null);
    }

    private static LineCounts lc(long code, long comment, long blank) {
        return new LineCounts(code, comment, blank);
    }

    private static LineCounts code(long code) {
        return lc(code, 0, 0);
    }

    private static FractionalCounts fc(Fraction code, Fraction comment, Fraction blank) {
        return new FractionalCounts(code, comment, blank);
    }

    private static FractionalCounts fcode(Fraction code) {
        return fc(code, Fraction.ZERO, Fraction.ZERO);
    }

    private static FractionalCounts whole(long code, long comment, long blank) {
        return FractionalCounts.of(lc(code, comment, blank));
    }

    private static FileInput file(String path, LineCounts outside, LineCounts unattributed, LineCounts... methods) {
        LineCounts totals = outside.plus(unattributed);
        for (LineCounts m : methods) {
            totals = totals.plus(m);
        }
        return new FileInput(path, ParseStatus.PARSED, totals, outside, unattributed);
    }

    private static MethodInput method(MethodSignature signature, String path, LineCounts inMethod) {
        return new MethodInput(signature, path, signature.declaringType(), List.of(), ImplicitRole.NORMAL, inMethod);
    }

    private static ReachInput reach(String featureId, MethodSignature signature, ReachKind kind, int callCount) {
        return new ReachInput(featureId, signature, kind, callCount);
    }

    private static ReachInput direct(String featureId, MethodSignature signature) {
        return reach(featureId, signature, ReachKind.DIRECT, 1);
    }

    private static PlatformRuleInput rule(String id, Granularity granularity, MatchBy matchBy, String pattern) {
        return new PlatformRuleInput(id, granularity, pattern, matchBy);
    }

    private static AllocationInput input(
            AllocationMode mode,
            List<FeatureInput> features,
            List<FileInput> files,
            List<MethodInput> methods,
            List<ReachInput> reaches,
            List<PlatformRuleInput> rules,
            List<TypeAnnotationInput> types) {
        return new AllocationInput(RUN_ID, mode, features, files, methods, reaches, rules, types);
    }

    private static AllocationInput input(
            AllocationMode mode,
            List<FeatureInput> features,
            List<FileInput> files,
            List<MethodInput> methods,
            List<ReachInput> reaches) {
        return input(mode, features, files, methods, reaches, List.of(), List.of());
    }

    private static List<AllocationShare> sharesTo(AllocationResult result, AllocationTarget target) {
        return result.shares().stream().filter(s -> s.target().equals(target)).toList();
    }

    private static List<AllocationShare> sharesOf(AllocationResult result, MethodSignature signature) {
        return result.shares().stream()
                .filter(s -> signature.equals(s.signature()))
                .toList();
    }

    private static AllocationShare outsideShare(AllocationResult result, AllocationTarget target, String path) {
        return result.shares().stream()
                .filter(s -> s.target().equals(target)
                        && s.relativePath().equals(path)
                        && s.lineScope() == LineScope.OUTSIDE_METHOD)
                .findFirst()
                .orElseThrow(() -> new AssertionError("no outside share for " + target + " in " + path));
    }

    private static void assertReconciled(AllocationResult result) {
        assertThat(result.reconciliation().isOk()).isTrue();
        FractionalCounts sum = result.shares().stream()
                .map(AllocationShare::counts)
                .reduce(FractionalCounts.ZERO, FractionalCounts::plus);
        assertThat(sum).isEqualTo(FractionalCounts.of(result.grandTotals()));
        FractionalCounts targets = result.reconciliation().sumOfTargets().values().stream()
                .reduce(FractionalCounts.ZERO, FractionalCounts::plus);
        assertThat(targets).isEqualTo(FractionalCounts.of(result.grandTotals()));
        for (FeatureTotals totals : result.perFeature().values()) {
            assertThat(totals.direct().plus(totals.allocated()).plus(totals.implicit()))
                    .as(totals.featureId())
                    .isEqualTo(totals.total());
        }
    }

    // ---- BR1 基盤・共通枠（FR4.1、Q1） ----

    @Test
    void utilClassIsPlatformEvenWhenAFeatureReachesIt() {
        // FR4.1 の受け入れ基準：*Util を基盤に指定し、機能 F がそのメソッドに到達する
        MethodSignature format = sig("a.order.OrderUtil", "format");
        MethodSignature helper = sig("a.order.Helper", "pad");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(
                        file("a/order/OrderUtil.java", LineCounts.ZERO, LineCounts.ZERO, code(6)),
                        file("a/order/Helper.java", LineCounts.ZERO, LineCounts.ZERO, code(4))),
                List.of(
                        method(format, "a/order/OrderUtil.java", code(6)),
                        method(helper, "a/order/Helper.java", code(4))),
                List.of(direct("F", format), direct("F", helper)),
                List.of(rule("util", Granularity.CLASS, MatchBy.SUFFIX, "Util")),
                List.of());

        AllocationResult result = engine.allocate(in);

        assertThat(sharesOf(result, format)).singleElement().satisfies(s -> {
            assertThat(s.target()).isEqualTo(AllocationTarget.bucket(Bucket.PLATFORM));
            assertThat(s.matchedRuleId()).isEqualTo("util");
            assertThat(s.shareKind()).isNull();
            assertThat(s.lineScope()).isEqualTo(LineScope.IN_METHOD);
        });
        // Q1：基盤のメソッドから先の呼び出し先は、基盤に当てはまらなければ到達した機能へふつうに按分する
        assertThat(sharesOf(result, helper)).singleElement().satisfies(s -> {
            assertThat(s.target()).isEqualTo(AllocationTarget.feature("F"));
            assertThat(s.shareKind()).isEqualTo(ShareKind.DIRECT);
        });
        assertThat(result.perFeature().get("F").total()).isEqualTo(whole(4, 0, 0));
        assertThat(result.buckets().get(Bucket.PLATFORM)).isEqualTo(whole(6, 0, 0));
        assertThat(result.platformByRule()).containsEntry("util", whole(6, 0, 0));
        // 到達（u3 の結果）は変えない：F が到達したメソッドの数は基盤のメソッドも含めて 2
        assertThat(result.perFeature().get("F").reachedMethodCount()).isEqualTo(2);
        assertReconciled(result);
    }

    @Test
    void fileRuleMakesEveryLineOfTheFilePlatformIncludingUnparsedFiles() {
        // BR1.2：ファイル単位で当てはまったファイルは、メソッド内・メソッド外・未帰属のすべての行が PLATFORM
        MethodSignature run = sig("a.common.Clock", "now");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(
                        file("a/common/Clock.java", lc(2, 15, 1), lc(0, 1, 0), lc(3, 1, 1)),
                        new FileInput(
                                "a/common/Broken.java",
                                ParseStatus.UNPARSED,
                                lc(5, 2, 1),
                                lc(5, 2, 1),
                                LineCounts.ZERO),
                        new FileInput("a/Other.java", ParseStatus.UNPARSED, lc(1, 0, 0), lc(1, 0, 0), LineCounts.ZERO)),
                List.of(method(run, "a/common/Clock.java", lc(3, 1, 1))),
                List.of(direct("F", run)),
                List.of(rule("common", Granularity.FILE, MatchBy.GLOB, "**/common/*.java")),
                List.of());

        AllocationResult result = engine.allocate(in);

        assertThat(result.shares())
                .filteredOn(s -> s.relativePath().equals("a/common/Clock.java"))
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.target()).isEqualTo(AllocationTarget.bucket(Bucket.PLATFORM));
                    assertThat(s.lineScope()).isEqualTo(LineScope.WHOLE_FILE);
                    assertThat(s.signature()).isNull();
                    assertThat(s.matchedRuleId()).isEqualTo("common");
                    assertThat(s.counts()).isEqualTo(whole(5, 17, 2));
                });
        // 解析できなかったファイルでも、ファイル単位の基盤に当てはまれば PLATFORM（基盤の指定を優先する）
        assertThat(result.shares())
                .filteredOn(s -> s.relativePath().equals("a/common/Broken.java"))
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.target()).isEqualTo(AllocationTarget.bucket(Bucket.PLATFORM));
                    assertThat(s.counts()).isEqualTo(whole(5, 2, 1));
                });
        assertThat(result.buckets().get(Bucket.UNPARSED)).isEqualTo(whole(1, 0, 0));
        assertThat(result.perFeature().get("F").total()).isEqualTo(FractionalCounts.ZERO);
        assertThat(result.platformByRule()).containsEntry("common", whole(10, 19, 3));
        assertReconciled(result);
    }

    @Test
    void fileRulesAreCheckedFirstAndOtherwiseTheFirstWrittenRuleIsRecorded() {
        // BR1.2 の matchedRuleId の決め方：FILE / GLOB の規則を先に（後に書かれていても）、なければ CLASS・METHOD を書いた順
        MethodSignature audit = sig("a.order.OrderService", "audit");
        MethodSignature save = sig("a.order.OrderService", "save");
        MethodSignature format = sig("a.web.FormService", "format");
        List<PlatformRuleInput> rules = List.of(
                rule("by-method", Granularity.METHOD, MatchBy.SIGNATURE, "a.order.OrderService#audit()"),
                rule("by-suffix", Granularity.CLASS, MatchBy.SUFFIX, "Service"),
                rule("by-file", Granularity.FILE, MatchBy.GLOB, "a/order/**"),
                rule("by-package", Granularity.CLASS, MatchBy.PACKAGE, "a.web"));
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(
                        file("a/order/OrderService.java", code(1), LineCounts.ZERO, code(2), code(3)),
                        file("a/web/FormService.java", LineCounts.ZERO, LineCounts.ZERO, code(4))),
                List.of(
                        method(audit, "a/order/OrderService.java", code(2)),
                        method(save, "a/order/OrderService.java", code(3)),
                        method(format, "a/web/FormService.java", code(4))),
                List.of(direct("F", audit), direct("F", save), direct("F", format)),
                rules,
                List.of());

        AllocationResult result = engine.allocate(in);

        assertThat(result.shares())
                .filteredOn(s -> s.relativePath().equals("a/order/OrderService.java"))
                .singleElement()
                .satisfies(s -> assertThat(s.matchedRuleId()).isEqualTo("by-file"));
        // by-suffix と by-package の両方に当てはまるが、先に書いた by-suffix を記録する
        assertThat(sharesOf(result, format))
                .singleElement()
                .satisfies(s -> assertThat(s.matchedRuleId()).isEqualTo("by-suffix"));
        assertThat(result.platformByRule())
                .containsEntry("by-file", whole(6, 0, 0))
                .containsEntry("by-suffix", whole(4, 0, 0))
                .containsEntry("by-method", FractionalCounts.ZERO)
                .containsEntry("by-package", FractionalCounts.ZERO);
        assertReconciled(result);
    }

    @Test
    void classRulesMatchNestedTypesSubpackagesAndDirectAnnotations() {
        // u4 の BR4.6：FQCN は入れ子の型も、PACKAGE は下のパッケージも、ANNOTATION は型に直接付いたものだけ
        MethodSignature inner = sig("a.Outer$Inner", "run");
        MethodSignature deep = sig("b.sub.deep.Thing", "run");
        MethodSignature config = sig("c.AppConfig", "bean");
        MethodSignature nested = sig("c.AppConfig$Nested", "run");
        MethodSignature other = sig("a.OuterX", "run");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(
                        file("a/Outer.java", LineCounts.ZERO, LineCounts.ZERO, code(1)),
                        file("a/OuterX.java", LineCounts.ZERO, LineCounts.ZERO, code(1)),
                        file("b/sub/deep/Thing.java", LineCounts.ZERO, LineCounts.ZERO, code(1)),
                        file("c/AppConfig.java", LineCounts.ZERO, LineCounts.ZERO, code(1), code(1))),
                List.of(
                        method(inner, "a/Outer.java", code(1)),
                        method(other, "a/OuterX.java", code(1)),
                        method(deep, "b/sub/deep/Thing.java", code(1)),
                        method(config, "c/AppConfig.java", code(1)),
                        method(nested, "c/AppConfig.java", code(1))),
                List.of(
                        direct("F", inner),
                        direct("F", other),
                        direct("F", deep),
                        direct("F", config),
                        direct("F", nested)),
                List.of(
                        rule("fqcn", Granularity.CLASS, MatchBy.FQCN, "a.Outer"),
                        rule("pkg", Granularity.CLASS, MatchBy.PACKAGE, "b.sub"),
                        rule("conf", Granularity.CLASS, MatchBy.ANNOTATION, "org.example.Configuration")),
                List.of(
                        new TypeAnnotationInput(
                                "c.AppConfig", "c/AppConfig.java", List.of("org.example.Configuration")),
                        new TypeAnnotationInput("c.AppConfig$Nested", "c/AppConfig.java", List.of())));

        AllocationResult result = engine.allocate(in);

        assertThat(sharesOf(result, inner))
                .singleElement()
                .satisfies(s -> assertThat(s.matchedRuleId()).isEqualTo("fqcn"));
        assertThat(sharesOf(result, deep))
                .singleElement()
                .satisfies(s -> assertThat(s.matchedRuleId()).isEqualTo("pkg"));
        assertThat(sharesOf(result, config))
                .singleElement()
                .satisfies(s -> assertThat(s.matchedRuleId()).isEqualTo("conf"));
        assertThat(sharesOf(result, nested))
                .singleElement()
                .satisfies(s -> assertThat(s.target()).isEqualTo(AllocationTarget.feature("F")));
        assertThat(sharesOf(result, other))
                .singleElement()
                .satisfies(s -> assertThat(s.target()).isEqualTo(AllocationTarget.feature("F")));
        assertReconciled(result);
    }

    @Test
    void outsideLinesOfAFileWithAPlatformMethodGoPartlyToPlatform() {
        // FR4.4：基盤に当てはまったメソッドの分は PLATFORM 枠（規則の id を付ける）
        MethodSignature audit = sig("a.Service", "audit");
        MethodSignature save = sig("a.Service", "save");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(file("a/Service.java", code(4), LineCounts.ZERO, code(3), code(9))),
                List.of(method(audit, "a/Service.java", code(3)), method(save, "a/Service.java", code(9))),
                List.of(direct("F", audit), direct("F", save)),
                List.of(rule("audit", Granularity.METHOD, MatchBy.SIGNATURE, "a.Service#audit")),
                List.of());

        AllocationResult result = engine.allocate(in);

        AllocationShare platform = outsideShare(result, AllocationTarget.bucket(Bucket.PLATFORM), "a/Service.java");
        assertThat(platform.counts()).isEqualTo(whole(1, 0, 0));
        assertThat(platform.matchedRuleId()).isEqualTo("audit");
        assertThat(outsideShare(result, AllocationTarget.feature("F"), "a/Service.java")
                        .counts())
                .isEqualTo(whole(3, 0, 0));
        assertThat(result.platformByRule()).containsEntry("audit", whole(4, 0, 0));
        assertReconciled(result);
    }

    // ---- BR2 按分の方式（FR4.2・FR4.3） ----

    @Test
    void equalReachGivesTenThirdsToEachOfThreeFeatures() {
        // FR4.2 の受け入れ基準
        MethodSignature shared = sig("a.Service", "validate");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F1"), feature("F2"), feature("F3")),
                List.of(file("a/Service.java", LineCounts.ZERO, LineCounts.ZERO, code(10))),
                List.of(method(shared, "a/Service.java", code(10))),
                List.of(
                        direct("F1", shared),
                        reach("F2", shared, ReachKind.IMPLICIT_CLASS_FALLBACK, 0),
                        reach("F3", shared, ReachKind.ENTRY_POINT, 5)));

        AllocationResult result = engine.allocate(in);

        for (String id : List.of("F1", "F2", "F3")) {
            assertThat(result.perFeature().get(id).total()).isEqualTo(fcode(Fraction.of(10, 3)));
        }
        assertReconciled(result);
    }

    @Test
    void callCountSplitsNineLinesIntoSixAndThree() {
        // FR4.3 の1つめの受け入れ基準：F1 から2か所、F2 から1か所で呼ばれる 9 行のメソッド
        MethodSignature shared = sig("a.Service", "validate");
        AllocationInput in = input(
                AllocationMode.CALL_COUNT,
                List.of(feature("F1"), feature("F2")),
                List.of(file("a/Service.java", LineCounts.ZERO, LineCounts.ZERO, code(9))),
                List.of(method(shared, "a/Service.java", code(9))),
                List.of(reach("F1", shared, ReachKind.DIRECT, 2), reach("F2", shared, ReachKind.DIRECT, 1)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.perFeature().get("F1").total()).isEqualTo(whole(6, 0, 0));
        assertThat(result.perFeature().get("F2").total()).isEqualTo(whole(3, 0, 0));
        assertThat(sharesOf(result, shared))
                .allSatisfy(s -> assertThat(s.shareKind()).isEqualTo(ShareKind.ALLOCATED));
        assertThat(result.equalSplitFallbacks()).isEmpty();
        assertReconciled(result);
    }

    @Test
    void callCountAddsOneForEntryPointsAndImplicitLinks() {
        // FR4.3：到達の種別が ENTRY_POINT か IMPLICIT_CLASS_FALLBACK の機能は、呼び出し回数 + 1 を重みにする（重み 1 + 2 = 3 と 0 + 1 = 1）
        MethodSignature shared = sig("a.Service", "run");
        AllocationInput in = input(
                AllocationMode.CALL_COUNT,
                List.of(feature("F1"), feature("F2")),
                List.of(file("a/Service.java", LineCounts.ZERO, LineCounts.ZERO, code(8))),
                List.of(method(shared, "a/Service.java", code(8))),
                List.of(
                        reach("F1", shared, ReachKind.ENTRY_POINT, 2),
                        reach("F2", shared, ReachKind.IMPLICIT_CLASS_FALLBACK, 0)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.perFeature().get("F1").total()).isEqualTo(whole(6, 0, 0));
        assertThat(result.perFeature().get("F2").total()).isEqualTo(whole(2, 0, 0));
        assertReconciled(result);
    }

    @Test
    void implicitConstructorGoesEntirelyToItsFeatureWithoutDividingByZero() {
        // FR4.3 の2つめの受け入れ基準：F にだけ IMPLICIT_CLASS_FALLBACK で紐づく DI コンストラクタ（呼び出し 0 回）
        MethodSignature constructor = new MethodSignature("a.OrderController", "<init>", List.of("a.OrderService"));
        AllocationInput in = input(
                AllocationMode.CALL_COUNT,
                List.of(feature("F")),
                List.of(file("a/OrderController.java", LineCounts.ZERO, LineCounts.ZERO, lc(3, 0, 1))),
                List.of(new MethodInput(
                        constructor,
                        "a/OrderController.java",
                        "a.OrderController",
                        List.of(),
                        ImplicitRole.INJECT_CONSTRUCTOR,
                        lc(3, 0, 1))),
                List.of(reach("F", constructor, ReachKind.IMPLICIT_CLASS_FALLBACK, 0)));

        AllocationResult result = engine.allocate(in);

        assertThat(sharesOf(result, constructor)).singleElement().satisfies(s -> {
            assertThat(s.target()).isEqualTo(AllocationTarget.feature("F"));
            assertThat(s.counts()).isEqualTo(whole(3, 0, 1));
            assertThat(s.shareKind()).isEqualTo(ShareKind.IMPLICIT);
        });
        assertThat(result.equalSplitFallbacks()).isEmpty();
        assertThat(result.diagnostics()).isEmpty();
        assertReconciled(result);
    }

    @Test
    void zeroTotalWeightFallsBackToAnEqualSplitAndIsRecorded() {
        // BR2.2：重みの合計が 0 なら均等に分け、EQUAL_SPLIT_FALLBACK の診断と equalSplitFallbacks に記録する
        MethodSignature shared = sig("a.Service", "run");
        AllocationInput in = input(
                AllocationMode.CALL_COUNT,
                List.of(feature("F1"), feature("F2")),
                List.of(file("a/Service.java", LineCounts.ZERO, LineCounts.ZERO, code(5))),
                List.of(method(shared, "a/Service.java", code(5))),
                List.of(reach("F1", shared, ReachKind.DIRECT, 0), reach("F2", shared, ReachKind.DIRECT, 0)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.perFeature().get("F1").total()).isEqualTo(fcode(Fraction.of(5, 2)));
        assertThat(result.perFeature().get("F2").total()).isEqualTo(fcode(Fraction.of(5, 2)));
        assertThat(result.equalSplitFallbacks()).containsExactly(shared);
        assertThat(result.diagnostics()).singleElement().satisfies(d -> {
            assertThat(d.kind()).isEqualTo(DiagnosticKind.EQUAL_SPLIT_FALLBACK);
            assertThat(d.relativePath()).isEqualTo("a/Service.java");
        });
        assertReconciled(result);
    }

    // ---- BR3 メソッド外・未帰属・解析不可（FR4.4・FR4.5） ----

    @ParameterizedTest
    @EnumSource(AllocationMode.class)
    void outsideEightLinesGoSixAndTwo(AllocationMode mode) {
        // FR4.4 の1つめの受け入れ基準：メソッド内の行が F1 に 30 行・F2 に 10 行入り、メソッド外が 8 行のファイル
        MethodSignature big = sig("a.Service", "big");
        MethodSignature small = sig("a.Service", "small");
        AllocationInput in = input(
                mode,
                List.of(feature("F1"), feature("F2")),
                List.of(file("a/Service.java", code(8), LineCounts.ZERO, code(30), code(10))),
                List.of(method(big, "a/Service.java", code(30)), method(small, "a/Service.java", code(10))),
                List.of(direct("F1", big), direct("F2", small)));

        AllocationResult result = engine.allocate(in);

        AllocationShare f1 = outsideShare(result, AllocationTarget.feature("F1"), "a/Service.java");
        AllocationShare f2 = outsideShare(result, AllocationTarget.feature("F2"), "a/Service.java");
        assertThat(f1.counts()).isEqualTo(whole(6, 0, 0));
        assertThat(f2.counts()).isEqualTo(whole(2, 0, 0));
        assertThat(f1.shareKind()).isEqualTo(ShareKind.ALLOCATED);
        assertThat(f1.signature()).isNull();
        assertReconciled(result);
    }

    @Test
    void dtoWithOnlyFieldsIsUnreached() {
        // FR4.4 の2つめの受け入れ基準：フィールドだけを持つ DTO クラスのファイル
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(file("a/OrderLine.java", lc(3, 16, 1), LineCounts.ZERO)),
                List.of(),
                List.of());

        AllocationResult result = engine.allocate(in);

        assertThat(result.shares()).singleElement().satisfies(s -> {
            assertThat(s.target()).isEqualTo(AllocationTarget.bucket(Bucket.UNREACHED));
            assertThat(s.lineScope()).isEqualTo(LineScope.OUTSIDE_METHOD);
            assertThat(s.shareKind()).isNull();
            assertThat(s.counts()).isEqualTo(whole(3, 16, 1));
        });
        assertReconciled(result);
    }

    @Test
    void eachLineClassUsesItsOwnRatioAndFallsBackToTheCodeRatio() {
        // BR3.1：code・comment・blank のそれぞれで、その行の種類の比率を使う。ファイルのメソッドの comment が 0 なら code の比率を使う
        MethodSignature m1 = sig("a.Service", "a");
        MethodSignature m2 = sig("a.Service", "b");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F1"), feature("F2")),
                List.of(file("a/Service.java", lc(3, 6, 2), LineCounts.ZERO, lc(4, 0, 2), lc(2, 0, 0))),
                List.of(method(m1, "a/Service.java", lc(4, 0, 2)), method(m2, "a/Service.java", lc(2, 0, 0))),
                List.of(direct("F1", m1), direct("F2", m2)));

        AllocationResult result = engine.allocate(in);

        // code は 4:2、comment は（メソッドの comment が 0 なので）code の比率 4:2、blank は 2:0
        assertThat(outsideShare(result, AllocationTarget.feature("F1"), "a/Service.java")
                        .counts())
                .isEqualTo(whole(2, 4, 2));
        assertThat(outsideShare(result, AllocationTarget.feature("F2"), "a/Service.java")
                        .counts())
                .isEqualTo(whole(1, 2, 0));
        assertReconciled(result);
    }

    @Test
    void outsideLinesGoToUnreachedWhenTheirClassAndCodeAreBothZero() {
        // BR3.1：その行の種類の合計が 0 で、code も 0 なら UNREACHED（comment は自分の比率で F に入る）
        MethodSignature m = sig("a.Service", "a");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(file("a/Service.java", lc(1, 2, 3), LineCounts.ZERO, lc(0, 2, 0))),
                List.of(method(m, "a/Service.java", lc(0, 2, 0))),
                List.of(direct("F", m)));

        AllocationResult result = engine.allocate(in);

        assertThat(outsideShare(result, AllocationTarget.feature("F"), "a/Service.java")
                        .counts())
                .isEqualTo(whole(0, 2, 0));
        assertThat(outsideShare(result, AllocationTarget.bucket(Bucket.UNREACHED), "a/Service.java")
                        .counts())
                .isEqualTo(whole(1, 0, 3));
        assertReconciled(result);
    }

    @Test
    void unreachedUnattributedAndUnparsedGoToTheirBuckets() {
        // FR4.5 の受け入れ基準：未到達のメソッド・ファイル末尾のコメント・解析できないファイルを1つずつ含む
        MethodSignature used = sig("a.Service", "used");
        MethodSignature legacy = sig("a.Service", "legacy");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(
                        file("a/Service.java", LineCounts.ZERO, lc(0, 2, 0), code(4), code(3)),
                        new FileInput(
                                "a/Broken.java", ParseStatus.UNPARSED, lc(5, 2, 1), lc(5, 2, 1), LineCounts.ZERO)),
                List.of(method(used, "a/Service.java", code(4)), method(legacy, "a/Service.java", code(3))),
                List.of(direct("F", used)));

        AllocationResult result = engine.allocate(in);

        assertThat(sharesOf(result, legacy)).singleElement().satisfies(s -> {
            assertThat(s.target()).isEqualTo(AllocationTarget.bucket(Bucket.UNREACHED));
            assertThat(s.lineScope()).isEqualTo(LineScope.IN_METHOD);
        });
        assertThat(sharesTo(result, AllocationTarget.bucket(Bucket.UNATTRIBUTED)))
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.lineScope()).isEqualTo(LineScope.UNATTRIBUTED);
                    assertThat(s.counts()).isEqualTo(whole(0, 2, 0));
                });
        assertThat(sharesTo(result, AllocationTarget.bucket(Bucket.UNPARSED)))
                .singleElement()
                .satisfies(s -> {
                    assertThat(s.lineScope()).isEqualTo(LineScope.WHOLE_FILE);
                    assertThat(s.counts()).isEqualTo(whole(5, 2, 1));
                });
        assertThat(result.buckets().get(Bucket.UNREACHED)).isEqualTo(whole(3, 0, 0));
        assertReconciled(result);
    }

    // ---- BR4 総量の整合と表示（FR4.6・FR4.8） ----

    @Test
    void tenLinesForThreeFeaturesReconcileAndNoteTheDisplayDifference() {
        // FR4.6 の1つめの受け入れ基準：正確な値の合計は 10 で OK、表示は 3.33 が3つで、表示上の差 0.01 を注記する
        MethodSignature shared = sig("a.Service", "validate");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F1"), feature("F2"), feature("F3")),
                List.of(file("a/Service.java", LineCounts.ZERO, LineCounts.ZERO, code(10))),
                List.of(method(shared, "a/Service.java", code(10))),
                List.of(direct("F1", shared), direct("F2", shared), direct("F3", shared)));

        AllocationResult result = engine.allocate(in);

        assertReconciled(result);
        assertThat(DisplayRounding.round(result.perFeature().get("F1").total().code()))
                .isEqualByComparingTo("3.33");
        assertThat(result.reconciliation().displayRoundingNotes())
                .singleElement()
                .satisfies(note -> {
                    assertThat(note.lineClass()).isEqualTo(LineClass.CODE);
                    assertThat(note.displayedSum()).isEqualByComparingTo("9.99");
                    assertThat(note.total()).isEqualTo(10);
                    assertThat(note.diff()).isEqualByComparingTo("0.01");
                });
    }

    @Test
    void halfUpRoundingAndNoNoteWhenTheDisplayAddsUp() {
        // BR4.2：HALF_UP（0.005 は 0.01）。表示上の合計が全体総量と合えば注記しない
        assertThat(DisplayRounding.round(Fraction.of(1, 200))).isEqualByComparingTo("0.01");
        assertThat(DisplayRounding.round(Fraction.of(5, 8))).isEqualByComparingTo("0.63");
        assertThat(DisplayRounding.round(Fraction.of(10)).toPlainString()).isEqualTo("10.00");
        MethodSignature shared = sig("a.Service", "validate");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F1"), feature("F2")),
                List.of(file("a/Service.java", LineCounts.ZERO, LineCounts.ZERO, code(10))),
                List.of(method(shared, "a/Service.java", code(10))),
                List.of(direct("F1", shared), direct("F2", shared)));

        assertThat(engine.allocate(in).reconciliation().displayRoundingNotes()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(AllocationMode.class)
    void bothModesReconcileOnAMixedInput(AllocationMode mode) {
        // FR4.6 の2つめの受け入れ基準：同じ入力を EQUAL_REACH と CALL_COUNT のそれぞれで按分しても、どちらでも OK
        AllocationResult result = engine.allocate(mixedInput(mode));

        assertReconciled(result);
        assertThat(result.reconciliation().diff()).isEqualTo(FractionalCounts.ZERO);
        assertThat(result.reconciliation().sumOfTargets())
                .containsKeys(
                        AllocationTarget.feature("F1"),
                        AllocationTarget.feature("F2"),
                        AllocationTarget.feature("F3"),
                        AllocationTarget.bucket(Bucket.PLATFORM),
                        AllocationTarget.bucket(Bucket.UNREACHED),
                        AllocationTarget.bucket(Bucket.UNATTRIBUTED),
                        AllocationTarget.bucket(Bucket.UNPARSED));
    }

    @Test
    void droppingOneLineIsNgWithTheDifferenceAndTheSumOfEachTarget() {
        // FR4.8：1行を枠から落とす細工（ファイルの合計を、行き先へ入る行より 1 行多くする）
        MethodSignature m = sig("a.Service", "run");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F")),
                List.of(new FileInput("a/Service.java", ParseStatus.PARSED, lc(6, 1, 0), code(1), lc(0, 1, 0))),
                List.of(method(m, "a/Service.java", code(4))),
                List.of(direct("F", m)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.reconciliation().status()).isEqualTo(Reconciliation.Status.NG);
        assertThat(result.reconciliation().diff()).isEqualTo(whole(1, 0, 0));
        assertThat(result.reconciliation().sumOfTargets())
                .containsEntry(AllocationTarget.feature("F"), whole(5, 0, 0))
                .containsEntry(AllocationTarget.bucket(Bucket.UNATTRIBUTED), whole(0, 1, 0))
                .containsEntry(AllocationTarget.bucket(Bucket.PLATFORM), FractionalCounts.ZERO);
    }

    // ---- BR5 機能ごとの内訳（FR4.7） ----

    @Test
    void breakdownSeparatesDirectAllocatedAndImplicitForEveryLineClass() {
        // FR4.7 の受け入れ基準：単独で到達するメソッド、他機能と共有するメソッド、暗黙に紐づく getter
        MethodSignature only = sig("a.Service", "register");
        MethodSignature shared = sig("a.Service", "validate");
        MethodSignature getter = sig("a.Service", "getName");
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F"), feature("G")),
                List.of(file("a/Service.java", lc(2, 4, 0), LineCounts.ZERO, lc(3, 1, 1), lc(4, 2, 2), lc(1, 1, 0))),
                List.of(
                        method(only, "a/Service.java", lc(3, 1, 1)),
                        method(shared, "a/Service.java", lc(4, 2, 2)),
                        new MethodInput(
                                getter,
                                "a/Service.java",
                                "a.Service",
                                List.of(),
                                ImplicitRole.GETTER_SETTER,
                                lc(1, 1, 0))),
                List.of(
                        reach("F", only, ReachKind.ENTRY_POINT, 0),
                        direct("F", shared),
                        direct("G", shared),
                        reach("F", getter, ReachKind.IMPLICIT_CLASS_FALLBACK, 0)));

        AllocationResult result = engine.allocate(in);

        FeatureTotals f = result.perFeature().get("F");
        assertThat(f.direct()).isEqualTo(whole(3, 1, 1));
        assertThat(f.implicit()).isEqualTo(whole(1, 1, 0));
        // 共有したメソッドの半分（2・1・1）と、メソッド外の行のうち F の分
        FractionalCounts outsideOfF = outsideShare(result, AllocationTarget.feature("F"), "a/Service.java")
                .counts();
        assertThat(f.allocated()).isEqualTo(whole(2, 1, 1).plus(outsideOfF));
        assertThat(f.direct().plus(f.allocated()).plus(f.implicit())).isEqualTo(f.total());
        assertThat(f.reachedMethodCount()).isEqualTo(3);
        assertThat(result.perFeature().get("G").reachedMethodCount()).isEqualTo(1);
        assertThat(sharesOf(result, getter))
                .singleElement()
                .satisfies(s -> assertThat(s.shareKind()).isEqualTo(ShareKind.IMPLICIT));
        assertReconciled(result);
    }

    @Test
    void implicitShareStaysImplicitWhenSplitWithOtherFeatures() {
        // BR5.1：IMPLICIT_CLASS_FALLBACK のメソッドから受け取った行は、複数の機能で分けていても IMPLICIT。ほかの機能の分は ALLOCATED
        MethodSignature constructor = new MethodSignature("a.C", "<init>", List.of());
        AllocationInput in = input(
                AllocationMode.EQUAL_REACH,
                List.of(feature("F"), feature("G")),
                List.of(file("a/C.java", LineCounts.ZERO, LineCounts.ZERO, code(4))),
                List.of(method(constructor, "a/C.java", code(4))),
                List.of(reach("F", constructor, ReachKind.IMPLICIT_CLASS_FALLBACK, 0), direct("G", constructor)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.perFeature().get("F").implicit()).isEqualTo(whole(2, 0, 0));
        assertThat(result.perFeature().get("G").allocated()).isEqualTo(whole(2, 0, 0));
        assertThat(result.perFeature().get("G").direct()).isEqualTo(FractionalCounts.ZERO);
        assertReconciled(result);
    }

    @Test
    void featureWithoutReachHasZeroTotalsAndKeepsItsId() {
        AllocationInput in = input(
                AllocationMode.CALL_COUNT,
                List.of(feature("F"), feature("UNUSED")),
                List.of(file("a/A.java", LineCounts.ZERO, LineCounts.ZERO, code(2))),
                List.of(method(sig("a.A", "run"), "a/A.java", code(2))),
                List.of(reach("F", sig("a.A", "run"), ReachKind.ENTRY_POINT, 0)));

        AllocationResult result = engine.allocate(in);

        assertThat(result.perFeature().get("UNUSED"))
                .isEqualTo(new FeatureTotals(
                        "UNUSED",
                        FractionalCounts.ZERO,
                        FractionalCounts.ZERO,
                        FractionalCounts.ZERO,
                        FractionalCounts.ZERO,
                        0));
        assertThat(result.perFeature().get("UNUSED").featureId()).isEqualTo("UNUSED");
        assertReconciled(result);
    }

    @Test
    void sharesAreOrderedByTargetPathSignatureAndScope() {
        AllocationResult result = engine.allocate(mixedInput(AllocationMode.EQUAL_REACH));

        assertThat(result.shares()).isSortedAccordingTo(AllocationShare.ORDER);
        assertThat(result.shares()).noneMatch(s -> s.counts().isZero());
    }

    @Test
    void displayRoundingNotesCanBeBuiltForEveryLineClass() {
        // BR4.2：言語によらない値（行の種類・表示上の合計・全体総量・差）
        DisplayRoundingNote note =
                new DisplayRoundingNote(LineClass.BLANK, new BigDecimal("2.99"), 3, new BigDecimal("0.01"));

        assertThat(note.lineClass()).isEqualTo(LineClass.BLANK);
        assertThat(note.total()).isEqualTo(3);
    }

    /** 基盤のメソッド・ファイル単位の基盤・CALL_COUNT の重み・暗黙の紐づけ・未到達・未帰属・解析不可を合わせた入力。 */
    private static AllocationInput mixedInput(AllocationMode mode) {
        MethodSignature a = sig("a.order.OrderService", "register");
        MethodSignature b = sig("a.order.OrderService", "validate");
        MethodSignature c = sig("a.order.OrderService", "<init>");
        MethodSignature d = sig("a.order.OrderUtil", "format");
        MethodSignature e = sig("a.order.OrderService", "legacy");
        MethodSignature g = sig("a.common.Clock", "now");
        List<MethodInput> methods = new ArrayList<>(List.of(
                method(a, "a/order/OrderService.java", lc(7, 3, 2)),
                method(b, "a/order/OrderService.java", lc(5, 1, 1)),
                method(c, "a/order/OrderService.java", lc(3, 0, 1)),
                method(e, "a/order/OrderService.java", lc(2, 2, 0)),
                method(d, "a/order/OrderUtil.java", lc(4, 1, 0)),
                method(g, "a/common/Clock.java", lc(2, 0, 0))));
        return input(
                mode,
                List.of(feature("F3"), feature("F1"), feature("F2")),
                List.of(
                        file(
                                "a/order/OrderService.java",
                                lc(5, 17, 3),
                                lc(0, 1, 1),
                                lc(7, 3, 2),
                                lc(5, 1, 1),
                                lc(3, 0, 1),
                                lc(2, 2, 0)),
                        file("a/order/OrderUtil.java", lc(1, 15, 1), LineCounts.ZERO, lc(4, 1, 0)),
                        file("a/common/Clock.java", lc(1, 15, 0), lc(0, 1, 0), lc(2, 0, 0)),
                        new FileInput(
                                "a/order/Broken.java",
                                ParseStatus.UNPARSED,
                                lc(9, 4, 2),
                                lc(9, 4, 2),
                                LineCounts.ZERO)),
                methods,
                List.of(
                        reach("F1", a, ReachKind.ENTRY_POINT, 0),
                        reach("F1", b, ReachKind.DIRECT, 3),
                        reach("F2", b, ReachKind.DIRECT, 1),
                        reach("F3", b, ReachKind.ENTRY_POINT, 0),
                        reach("F1", c, ReachKind.IMPLICIT_CLASS_FALLBACK, 0),
                        reach("F2", c, ReachKind.IMPLICIT_CLASS_FALLBACK, 0),
                        reach("F1", d, ReachKind.DIRECT, 2),
                        reach("F2", g, ReachKind.DIRECT, 1)),
                List.of(
                        rule("util", Granularity.CLASS, MatchBy.SUFFIX, "Util"),
                        rule("common", Granularity.FILE, MatchBy.GLOB, "a/common/**")),
                List.of());
    }
}
