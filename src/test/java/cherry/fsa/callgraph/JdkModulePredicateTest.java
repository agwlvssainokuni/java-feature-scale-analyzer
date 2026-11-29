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
package cherry.fsa.callgraph;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** JDK のシステムのモジュールだけを通す述語（NFR5.4）と、ソースのモジュールの見分け方（BR1.3）。 */
class JdkModulePredicateTest {

    private final JdkModulePredicate predicate = new JdkModulePredicate();

    @ParameterizedTest
    @CsvSource({
        "java.lang.String, true",
        "java.util.Map.Entry, true",
        "java.lang.Thread.State, true",
        "javax.annotation.processing.Processor, true",
        "jdk.jfr.Event, true",
        "java.base, true",
        "com.google.common.collect.ImmutableList, false",
        "org.springframework.context.ApplicationContext, false",
        "javax.inject.Inject, false",
        "String, false",
        "java, false"
    })
    void passesOnlyTypesOfJdkModules(String name, boolean expected) {
        assertThat(predicate.test(name)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "web/api/src/main/java/com/example/A.java, com.example, web/api",
        "src/main/java/com/example/A.java, com.example, .",
        "core/src/test/java/com/example/ATest.java, com.example, core",
        "com/example/A.java, com.example, .",
        "lib/com/example/A.java, com.example, lib",
        "other/A.java, com.example, other",
        "A.java, '', ."
    })
    void infersTheModuleFromThePathAndPackage(String path, String packageName, String expected) {
        assertThat(SourceTypeSolver.moduleOf(path, packageName)).isEqualTo(expected);
    }
}
