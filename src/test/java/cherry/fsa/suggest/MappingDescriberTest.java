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

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 説明のパスと HTTP のメソッド（BR3.1）のテスト。 */
class MappingDescriberTest {

    private static final String CONTROLLER_IMPORTS = """
            package a;
            import org.springframework.web.bind.annotation.*;
            """;

    @TempDir
    Path temp;

    private static Map<String, String> describe(StructureResult structure) {
        AnnotationCatalog catalog = AnnotationCatalog.of(structure.types());
        Map<MethodSignature, String> descriptions =
                MappingDescriber.describeAll(structure.parsed(), catalog, CandidateFinder.find(structure, catalog));
        Map<String, String> byName = new TreeMap<>();
        descriptions.forEach((signature, text) -> byName.put(signature.name(), text));
        return byName;
    }

    private Map<String, String> describeController(String body) throws IOException {
        return describe(
                new Sources(temp).add("a/C.java", CONTROLLER_IMPORTS + body).analyze());
    }

    @Test
    void typeAndMethodPathsAreJoined() throws IOException {
        Map<String, String> descriptions = describeController("""
                @RestController
                @RequestMapping("/orders")
                class C {
                    @GetMapping("/{id}") void show() {}
                    @PostMapping void place() {}
                    @PutMapping("items") void put() {}
                    @DeleteMapping(path = "/{id}") void delete() {}
                    @PatchMapping(value = {"/a", "/b"}) void patch() {}
                }
                """);

        assertThat(descriptions)
                .containsEntry("show", "GET /orders/{id}")
                .containsEntry("place", "POST /orders")
                .containsEntry("put", "PUT /orders/items")
                .containsEntry("delete", "DELETE /orders/{id}")
                .containsEntry("patch", "PATCH /orders/a");
    }

    @Test
    void requestMappingMethodAttributeGivesTheHttpMethod() throws IOException {
        Map<String, String> descriptions = describeController("""
                @org.springframework.stereotype.Controller
                class C {
                    @RequestMapping(value = "/x", method = RequestMethod.POST) void post() {}
                    @RequestMapping(path = "/y/", method = {RequestMethod.GET, RequestMethod.HEAD}) void get() {}
                    @RequestMapping("z") void any() {}
                    @RequestMapping void root() {}
                    @RequestMapping(value = "/w", method = {}) void none() {}
                }
                """);

        assertThat(descriptions)
                .containsEntry("post", "POST /x")
                .containsEntry("get", "GET /y/")
                .containsEntry("any", "@RequestMapping /z")
                .containsEntry("root", "@RequestMapping /")
                .containsEntry("none", "@RequestMapping /w");
    }

    @Test
    void constantsAndExpressionsLeaveOnlyTheKindName() throws IOException {
        Map<String, String> descriptions = describeController("""
                @RestController
                @RequestMapping("/base")
                class C {
                    static final String P = "/p";
                    @GetMapping(P) void constant() {}
                    @GetMapping("/a" + "/b") void expression() {}
                    @GetMapping({P}) void arrayOfConstant() {}
                }
                @RestController
                @RequestMapping(C.P)
                class D {
                    @GetMapping("/ok") void typeConstant() {}
                }
                """);

        assertThat(descriptions)
                .containsEntry("constant", "@GetMapping")
                .containsEntry("expression", "@GetMapping")
                .containsEntry("arrayOfConstant", "@GetMapping")
                .containsEntry("typeConstant", "@GetMapping");
    }

    @Test
    void composedAnnotationsUseThePathOfTheStandardAnnotationOnTheInterface() throws IOException {
        StructureResult structure = new Sources(temp)
                .add("a/UseCaseMapping.java", CONTROLLER_IMPORTS + """
                        @PostMapping("/usecases")
                        @interface UseCaseMapping {}
                        """)
                .add("a/CommandMapping.java", """
                        package a;
                        @UseCaseMapping
                        @interface CommandMapping {}
                        """)
                .add("a/ApiPrefix.java", CONTROLLER_IMPORTS + """
                        @RequestMapping("/api")
                        @interface ApiPrefix {}
                        """)
                .add("a/C.java", CONTROLLER_IMPORTS + """
                        @RestController
                        @ApiPrefix
                        class C {
                            @UseCaseMapping void direct() {}
                            @CommandMapping void nested() {}
                        }
                        """)
                .analyze();

        assertThat(describe(structure))
                .containsEntry("direct", "POST /api/usecases")
                .containsEntry("nested", "POST /api/usecases");
    }

    @Test
    void otherKindsUseTheAnnotationOrInterfaceName() throws IOException {
        StructureResult structure = new Sources(temp).add("a/Jobs.java", """
                        package a;
                        import org.springframework.context.event.EventListener;
                        import org.springframework.scheduling.annotation.Scheduled;
                        import org.springframework.boot.CommandLineRunner;
                        class Jobs implements CommandLineRunner {
                            @EventListener void on(Object e) {}
                            @Scheduled(fixedDelay = 1) void tick() {}
                            public void run(String... args) {}
                        }
                        """).analyze();

        assertThat(describe(structure))
                .containsEntry("on", "@EventListener")
                .containsEntry("tick", "@Scheduled")
                .containsEntry("run", "CommandLineRunner");
    }

    @Test
    void controlCharactersAreEscapedAndLongValuesAreCut() throws IOException {
        String longPath = "/" + "x".repeat(300);
        Map<String, String> descriptions = describeController("""
                @RestController
                class C {
                    @GetMapping("/a\\nb\\u001b[31m") void control() {}
                    @GetMapping("%s") void longer() {}
                }
                """.formatted(longPath));

        assertThat(descriptions.get("control")).isEqualTo("GET /a\\u000Ab\\u001B[31m");
        assertThat(descriptions.get("longer")).isEqualTo(DisplayText.quote("GET " + longPath));
        assertThat(descriptions
                        .get("longer")
                        .codePointCount(0, descriptions.get("longer").length()))
                .isEqualTo(DisplayText.MAX_CODE_POINTS + 1);
    }

    @Test
    void pathsAreJoinedWithoutDoubleOrMissingSlashes() {
        assertThat(MappingDescriber.join("", "")).isEqualTo("/");
        assertThat(MappingDescriber.join("/a/", "/b")).isEqualTo("/a/b");
        assertThat(MappingDescriber.join("a", "b")).isEqualTo("/a/b");
        assertThat(MappingDescriber.join("/a", "")).isEqualTo("/a");
        assertThat(MappingDescriber.join("", "b")).isEqualTo("/b");
    }

    @Test
    void sourcesWithoutSyntaxTreesFallBackToTheKindName() throws IOException {
        StructureResult structure =
                new Sources(temp).add("a/C.java", CONTROLLER_IMPORTS + """
                        @RestController
                        class C {
                            @GetMapping("/x") void show() {}
                        }
                        """).analyze();
        StructureResult withoutTrees = new StructureResult(
                structure.files(),
                structure.methods(),
                structure.types(),
                cherry.fsa.structure.ParsedSources.empty(),
                structure.diagnostics());

        assertThat(describe(withoutTrees)).containsEntry("show", "@GetMapping");
    }
}
