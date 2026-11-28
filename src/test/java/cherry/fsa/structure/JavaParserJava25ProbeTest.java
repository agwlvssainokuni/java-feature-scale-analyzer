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
package cherry.fsa.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParseResult;
import com.github.javaparser.ParserConfiguration;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.expr.SwitchExpr;
import com.github.javaparser.ast.expr.TypePatternExpr;
import com.github.javaparser.ast.stmt.SwitchEntry;
import com.github.javaparser.ast.type.VarType;
import org.junit.jupiter.api.Test;

/** JavaParser が Java 25 の構文を読めることを確かめる（B1 の前提、raid-log.md R-01）。 */
class JavaParserJava25ProbeTest {

    private static final String SOURCE = """
            package probe;

            import java.util.List;

            public record Order(String id, List<String> lines) {

                public String kind(Object input) {
                    var text = String.valueOf(input);
                    return switch (input) {
                        case String s when s.isBlank() -> "blank";
                        case String s -> "text:" + s;
                        case Integer i -> "number";
                        default -> text;
                    };
                }
            }
            """;

    private static ParseResult<CompilationUnit> parse(String source) {
        ParserConfiguration configuration =
                new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_25);
        return new JavaParser(configuration).parse(source);
    }

    @Test
    void parsesRecordVarAndSwitchPatternsWithGuards() {
        ParseResult<CompilationUnit> result = parse(SOURCE);

        assertThat(result.getProblems()).isEmpty();
        assertThat(result.isSuccessful()).isTrue();
        CompilationUnit unit = result.getResult().orElseThrow();
        assertThat(unit.findAll(RecordDeclaration.class)).hasSize(1);
        assertThat(unit.findAll(VarType.class)).hasSize(1);
        assertThat(unit.findAll(SwitchExpr.class)).hasSize(1);
        assertThat(unit.findAll(TypePatternExpr.class)).hasSize(3);
        assertThat(unit.findAll(SwitchEntry.class).stream()
                        .filter(entry -> entry.getGuard().isPresent())
                        .count())
                .isEqualTo(1);
    }

    @Test
    void reportsProblemsForBrokenSource() {
        ParseResult<CompilationUnit> result = parse("class Broken { void m( { }");

        assertThat(result.isSuccessful()).isFalse();
        assertThat(result.getProblems()).isNotEmpty();
    }
}
