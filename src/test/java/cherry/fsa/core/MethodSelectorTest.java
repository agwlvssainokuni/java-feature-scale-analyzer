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
package cherry.fsa.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class MethodSelectorTest {

    private static final MethodSignature RUN_NO_ARGS = new MethodSignature("a.Batch", "run", List.of());
    private static final MethodSignature RUN_STRING =
            new MethodSignature("a.Batch", "run", List.of("java.lang.String"));
    private static final MethodSignature STOP = new MethodSignature("a.Batch", "stop", List.of());

    @Test
    void omittedArgumentsMatchAllOverloads() {
        MethodSelector selector = MethodSelector.parse("a.Batch#run");

        assertThat(selector.isAllOverloads()).isTrue();
        assertThat(selector.matches(RUN_NO_ARGS)).isTrue();
        assertThat(selector.matches(RUN_STRING)).isTrue();
        assertThat(selector.matches(STOP)).isFalse();
    }

    @Test
    void emptyParenthesesMatchOnlyNoArgumentMethod() {
        MethodSelector selector = MethodSelector.parse("a.Batch#run()");

        assertThat(selector.isAllOverloads()).isFalse();
        assertThat(selector.parameterTypes()).isEmpty();
        assertThat(selector.matches(RUN_NO_ARGS)).isTrue();
        assertThat(selector.matches(RUN_STRING)).isFalse();
    }

    @Test
    void explicitArgumentsMatchExactly() {
        MethodSelector selector = MethodSelector.parse("a.Batch#run(java.lang.String)");

        assertThat(selector.matches(RUN_STRING)).isTrue();
        assertThat(selector.matches(RUN_NO_ARGS)).isFalse();
        assertThat(selector.text()).isEqualTo("a.Batch#run(java.lang.String)");
    }

    @Test
    void differentTypeDoesNotMatch() {
        assertThat(MethodSelector.parse("a.Other#run").matches(RUN_NO_ARGS)).isFalse();
    }

    @Test
    void rejectsMalformedText() {
        for (String text : List.of("run", "#run", "a.B#", "a.B#run(", "a.B#run)", "a.B#m(x)(y)", "a.B#m(int, long)")) {
            assertThatThrownBy(() -> MethodSelector.parse(text)).as(text).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
