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

import cherry.fsa.core.DiagnosticKind;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import cherry.fsa.testing.TestJars;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import com.github.javaparser.symbolsolver.javaparsermodel.JavaParserFacade;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 型の解決の部品の組み立て（Step 2、BR1.1・BR1.3、NFR5.3〜NFR5.5、security-design.md 1）。 */
class TypeResolutionTest {

    @TempDir
    Path temp;

    private static final String MONEY = """
            package lib;
            public class Money {
                public int cents() { return 0; }
            }
            """;

    private <T> T withResolution(StructureResult structure, List<Path> jars, Function<TypeResolution, T> task) {
        return structure.parsed().onParserThread(() -> {
            try (TypeResolution resolution = TypeResolution.create(structure, jars, UnaryOperator.identity())) {
                return task.apply(resolution);
            }
        });
    }

    private static boolean solved(TypeResolution resolution, String name) {
        return resolution.root().tryToSolveType(name).isSolved();
    }

    @Test
    void resolvesSourceJdkAndJarTypesInThatOrder() throws IOException {
        Path jar = TestJars.compileToJar(temp.resolve("w"), temp.resolve("lib.jar"), Map.of("lib/Money.java", MONEY));
        StructureResult structure = new Sources(temp.resolve("p"))
                .add("b/src/main/java/b/B.java", "package b;\npublic class B {}\n")
                .analyze();

        List<Boolean> results = withResolution(
                structure,
                List.of(jar),
                r -> List.of(
                        solved(r, "b.B"),
                        solved(r, "java.lang.String"),
                        solved(r, "lib.Money"),
                        solved(r, "lib.Nothing")));

        assertThat(results).containsExactly(true, true, true, false);
    }

    @Test
    void resolvesNestedJdkTypes() throws IOException {
        StructureResult structure =
                new Sources(temp).add("a/A.java", "package a;\nclass A {}\n").analyze();

        List<Boolean> results = withResolution(
                structure,
                List.of(),
                r -> List.of(
                        solved(r, "java.util.Map.Entry"),
                        solved(r, "java.lang.Thread.State"),
                        solved(r, "javax.annotation.processing.Processor")));

        assertThat(results).containsExactly(true, true, true);
    }

    @Test
    void doesNotResolveTypesOfTheToolsOwnClasspath() throws IOException {
        StructureResult structure =
                new Sources(temp).add("a/A.java", "package a;\nclass A {}\n").analyze();

        List<Boolean> results = withResolution(
                structure,
                List.of(),
                r -> List.of(
                        solved(r, "com.google.common.collect.ImmutableList"),
                        solved(r, "org.springframework.context.ApplicationContext"),
                        solved(r, "com.github.javaparser.JavaParser"),
                        solved(r, "cherry.fsa.core.MethodSignature")));

        assertThat(results).containsExactly(false, false, false, false);
    }

    @Test
    void sameFqcnInTwoModulesPicksTheCallersModule() throws IOException {
        StructureResult structure = new Sources(temp)
                .add("m1/src/main/java/dup/Same.java", "package dup;\npublic class Same {}\n")
                .add("m2/src/main/java/dup/Same.java", "package dup;\npublic class Same {}\n")
                .analyze();
        Map<String, TypeDeclaration<?>> byPath = new LinkedHashMap<>();
        for (TypeUnit unit : structure.types()) {
            byPath.put(
                    unit.relativePath(),
                    structure.parsed().typeDeclaration(unit.fqcn()).orElseThrow());
        }

        List<Object> results = withResolution(structure, List.of(), r -> {
            SourceTypeSolver source = r.sourceTypes();
            source.beginExpression("m1");
            Object first = r.root()
                    .tryToSolveType("dup.Same")
                    .getCorrespondingDeclaration()
                    .toAst()
                    .orElseThrow();
            source.beginExpression("m2");
            Object second = r.root()
                    .tryToSolveType("dup.Same")
                    .getCorrespondingDeclaration()
                    .toAst()
                    .orElseThrow();
            source.beginExpression(".");
            boolean third = r.root().tryToSolveType("dup.Same").isSolved();
            return List.of(first, second, third, source.ambiguousHit());
        });

        assertThat(results.get(0)).isSameAs(byPath.get("m1/src/main/java/dup/Same.java"));
        assertThat(results.get(1)).isSameAs(byPath.get("m2/src/main/java/dup/Same.java"));
        assertThat(results.subList(2, 4)).containsExactly(false, true);
    }

    @Test
    void brokenClassFileFallsThroughToTheNextJar() throws IOException {
        Path broken = TestJars.write(
                temp.resolve("broken.jar"),
                Map.of("lib/Money.class", "not a class file".getBytes(StandardCharsets.UTF_8)),
                null);
        Path good = TestJars.compileToJar(temp.resolve("w"), temp.resolve("good.jar"), Map.of("lib/Money.java", MONEY));
        StructureResult structure = new Sources(temp.resolve("p"))
                .add("a/A.java", "package a;\nclass A {}\n")
                .analyze();

        List<Object> results = withResolution(structure, List.of(broken, good), r -> {
            SymbolReference<ResolvedReferenceTypeDeclaration> money = r.root().tryToSolveType("lib.Money");
            List<String> methods = money.getCorrespondingDeclaration().getDeclaredMethods().stream()
                    .map(ResolvedMethodDeclaration::getName)
                    .toList();
            // 同じ名前をもう一度引いても、警告は増えない（結果は表に貯まる）
            r.root().tryToSolveType("lib.Money");
            return List.of(methods, r.diagnostics());
        });

        assertThat(results.get(0)).isEqualTo(List.of("cents"));
        assertThat((List<?>) results.get(1))
                .hasSize(1)
                .allSatisfy(d -> assertThat(((cherry.fsa.core.Diagnostic) d).kind())
                        .isEqualTo(DiagnosticKind.CLASSPATH_ENTRY_SKIPPED));
    }

    @Test
    void doesNotFollowTheManifestClassPath() throws IOException {
        Path dir = Files.createDirectories(temp.resolve("jars"));
        TestJars.compileToJar(
                temp.resolve("w1"),
                dir.resolve("b.jar"),
                Map.of("lib/Hidden.java", "package lib;\npublic class Hidden {}\n"));
        Path a = TestJars.write(
                dir.resolve("a.jar"),
                TestJars.compile(
                        temp.resolve("w2"), Map.of("lib/Visible.java", "package lib;\npublic class Visible {}\n")),
                "b.jar");
        StructureResult structure = new Sources(temp.resolve("p"))
                .add("a/A.java", "package a;\nclass A {}\n")
                .analyze();

        List<Boolean> results =
                withResolution(structure, List.of(a), r -> List.of(solved(r, "lib.Visible"), solved(r, "lib.Hidden")));

        assertThat(results).containsExactly(true, false);
    }

    @Test
    void resolvingAJarTypeDoesNotRunItsStaticInitializer() throws IOException {
        Path marker = temp.resolve("marker.txt");
        String literal = marker.toAbsolutePath().toString().replace("\\", "\\\\");
        Path jar = TestJars.compileToJar(
                temp.resolve("w"), temp.resolve("boom.jar"), Map.of("lib/Boom.java", """
                        package lib;
                        public class Boom {
                            static {
                                try {
                                    java.nio.file.Files.createFile(java.nio.file.Path.of("%s"));
                                } catch (java.io.IOException e) {
                                    throw new RuntimeException(e);
                                }
                            }
                            public static int go() { return 1; }
                        }
                        """.formatted(literal)));
        StructureResult structure =
                new Sources(temp.resolve("p")).add("a/A.java", """
                        package a;
                        import lib.Boom;
                        class A {
                            int run() { return Boom.go(); }
                        }
                        """).analyze();

        String resolved = withResolution(structure, List.of(jar), r -> {
            MethodCallExpr call = structure
                    .parsed()
                    .compilationUnit("a/A.java")
                    .orElseThrow()
                    .findFirst(MethodCallExpr.class)
                    .orElseThrow();
            r.sourceTypes().beginExpression(".");
            return r.facade().solve(call).getCorrespondingDeclaration().getQualifiedSignature();
        });

        assertThat(resolved).isEqualTo("lib.Boom.go()");
        assertThat(marker).doesNotExist();
    }

    @Test
    void closeReleasesTheStaticFacades() throws IOException {
        StructureResult structure =
                new Sources(temp).add("a/A.java", "package a;\nclass A {}\n").analyze();

        boolean same = structure.parsed().onParserThread(() -> {
            TypeResolution resolution = TypeResolution.create(structure, List.of(), UnaryOperator.identity());
            JavaParserFacade before = resolution.facade();
            resolution.close();
            // JavaParserFacade は equals を持たないので、同じものかどうかを比べる
            return JavaParserFacade.get(resolution.root()).equals(before);
        });

        assertThat(same).isFalse();
    }
}
