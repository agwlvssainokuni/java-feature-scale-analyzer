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
package cherry.fsa;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

/** テストの道具が Java 25 で動くことを確かめる（cicd-pipeline.md 8）。 */
class ToolchainSmokeTest {

    /** Java 25 の構文を含む、ArchUnit に読ませるための型。 */
    sealed interface Shape permits Circle, Square {}

    record Circle(int radius) implements Shape {}

    record Square(int side) implements Shape {}

    static String describe(Shape shape) {
        return switch (shape) {
            case Circle c when c.radius() == 0 -> "point";
            case Circle c -> "circle";
            case Square s -> "square";
        };
    }

    @Test
    void junitAndAssertjRunOnJava25() {
        assertThat(Runtime.version().feature()).isGreaterThanOrEqualTo(25);
        assertThat(describe(new Circle(0))).isEqualTo("point");
        assertThat(describe(new Square(2))).isEqualTo("square");
    }

    @Test
    void archUnitReadsJava25ClassFiles() {
        JavaClasses main = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("cherry.fsa");
        assertThat(main.contain("cherry.fsa.app.FsaApplication")).isTrue();

        JavaClasses tests = new ClassFileImporter().importClasses(Shape.class, Circle.class, Square.class);
        JavaClass circle = tests.get(Circle.class);
        assertThat(circle.isRecord()).isTrue();
        assertThat(circle.getRawInterfaces()).extracting(JavaClass::getName).contains(Shape.class.getName());
    }
}
