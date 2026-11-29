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
package cherry.fsa.suggest;

import static org.assertj.core.api.Assertions.assertThat;

import cherry.fsa.core.MethodSignature;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 仮の機能 ID（BR2.2・BR2.3、Q1）のテスト。 */
class FeatureIdNamerTest {

    private static MethodSignature sig(String type, String name, String... parameters) {
        return new MethodSignature(type, name, List.of(parameters));
    }

    @Test
    void classSimpleNameAndMethodNameAreJoinedInUpperSnakeCase() {
        assertThat(FeatureIdNamer.baseId(sig("cherry.app.order.OrderController", "place")))
                .isEqualTo("ORDER_CONTROLLER_PLACE");
        assertThat(FeatureIdNamer.baseId(sig("a.HTTPClientController", "getURLList")))
                .isEqualTo("HTTP_CLIENT_CONTROLLER_GET_URL_LIST");
        assertThat(FeatureIdNamer.baseId(sig("a.Outer$Inner2Job", "run2Now", "java.lang.String[]")))
                .isEqualTo("INNER2_JOB_RUN2_NOW");
    }

    @Test
    void nonAlphanumericsBecomeOneUnderscoreAndInitBecomesInit() {
        assertThat(FeatureIdNamer.baseId(sig("a.Order_$_Api", "__do__it__"))).isEqualTo("API_DO_IT");
        assertThat(FeatureIdNamer.baseId(sig("a.注文Controller", "受付"))).isEqualTo("CONTROLLER");
        assertThat(FeatureIdNamer.baseId(sig("a.注文", "受付"))).isEqualTo(FeatureIdNamer.FALLBACK);
        assertThat(FeatureIdNamer.baseId(sig("a.Factory", MethodSignature.CONSTRUCTOR_NAME)))
                .isEqualTo("FACTORY_INIT");
    }

    @Test
    void longNamesAreCutTo64CharactersLeavingRoomForTheSuffix() {
        String longName = "VeryLongControllerName".repeat(4);
        MethodSignature first = sig("a." + longName, "handle");
        MethodSignature second = sig("b." + longName, "handle");

        Map<MethodSignature, String> ids = FeatureIdNamer.assign(List.of(second, first));

        assertThat(ids.get(first)).hasSize(64).startsWith("VERY_LONG_CONTROLLER_NAME_VERY_LONG");
        assertThat(ids.get(second)).hasSizeLessThanOrEqualTo(64).endsWith("_2");
        assertThat(ids.get(second).substring(0, ids.get(second).length() - 2))
                .isEqualTo(ids.get(first).substring(0, 62).replaceAll("_+$", ""));
        assertThat(ids.values())
                .allMatch(id -> EntrypointCandidate.FEATURE_ID.matcher(id).matches());
    }

    @Test
    void overloadsAndSameSimpleNamesGetNumbersInSignatureOrder() {
        MethodSignature noArgs = sig("a.OrderController", "place");
        MethodSignature withForm = sig("a.OrderController", "place", "a.Form");
        MethodSignature otherPackage = sig("b.OrderController", "place");

        Map<MethodSignature, String> ids = FeatureIdNamer.assign(List.of(otherPackage, withForm, noArgs));

        assertThat(ids.keySet()).containsExactly(noArgs, withForm, otherPackage);
        assertThat(ids.values())
                .containsExactly("ORDER_CONTROLLER_PLACE", "ORDER_CONTROLLER_PLACE_2", "ORDER_CONTROLLER_PLACE_3");
    }

    @Test
    void numberedIdsSkipIdsThatOtherCandidatesAlreadyHave() {
        MethodSignature first = sig("a.Foo", "bar");
        MethodSignature second = sig("a.Foo", "bar", "int");
        MethodSignature natural = sig("a.Foo", "bar_2");

        Map<MethodSignature, String> ids = FeatureIdNamer.assign(List.of(first, second, natural));

        assertThat(ids.get(first)).isEqualTo("FOO_BAR");
        assertThat(ids.get(second)).isEqualTo("FOO_BAR_3");
        assertThat(ids.get(natural)).isEqualTo("FOO_BAR_2");
    }

    @Test
    void sameInputGivesSameIds() {
        List<MethodSignature> signatures =
                List.of(sig("a.X", "m"), sig("a.X", "m", "int"), sig("b.X", "m"), sig("a.Y", "m"));

        assertThat(FeatureIdNamer.assign(signatures)).isEqualTo(FeatureIdNamer.assign(signatures.reversed()));
    }
}
