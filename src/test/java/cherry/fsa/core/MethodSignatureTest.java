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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MethodSignatureTest {

    @Test
    void textIsCanonicalWithoutSpaces() {
        MethodSignature signature =
                new MethodSignature("cherry.app.Order", "place", List.of("java.lang.String", "java.util.List"));

        assertThat(signature.text()).isEqualTo("cherry.app.Order#place(java.lang.String,java.util.List)");
        assertThat(signature).hasToString(signature.text());
    }

    @Test
    void constructorUsesInitName() {
        MethodSignature signature = new MethodSignature("cherry.app.Outer$Inner", "<init>", List.of());

        assertThat(signature.isConstructor()).isTrue();
        assertThat(signature.text()).isEqualTo("cherry.app.Outer$Inner#<init>()");
    }

    @Test
    void varargsAreArrays() {
        MethodSignature signature = new MethodSignature("a.B", "log", List.of("java.lang.String[]"));

        assertThat(signature.text()).isEqualTo("a.B#log(java.lang.String[])");
    }

    @Test
    void orderIsLexicographicByText() {
        MethodSignature b = new MethodSignature("a.B", "m", List.of());
        MethodSignature a2 = new MethodSignature("a.A", "z", List.of());
        MethodSignature a1 = new MethodSignature("a.A", "m", List.of("int"));
        List<MethodSignature> list = new ArrayList<>(List.of(b, a2, a1));

        list.sort(null);

        assertThat(list).containsExactly(a1, a2, b);
    }

    @Test
    void parameterListIsCopied() {
        List<String> types = new ArrayList<>(List.of("int"));
        MethodSignature signature = new MethodSignature("a.B", "m", types);
        types.add("long");

        assertThat(signature.parameterTypes()).containsExactly("int");
    }

    @Test
    void rejectsBlankOrSpacedTokens() {
        assertThatThrownBy(() -> new MethodSignature("", "m", List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MethodSignature("a.B", "m", List.of("java.util.Map<K, V>")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
