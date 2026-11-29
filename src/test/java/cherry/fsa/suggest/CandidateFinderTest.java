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
import static org.assertj.core.api.Assertions.tuple;

import cherry.fsa.structure.StructureResult;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 候補の拾い方（BR1.1〜BR1.6、Q3）のテスト。 */
class CandidateFinderTest {

    @TempDir
    Path temp;

    private List<CandidateFinder.Found> find(StructureResult structure) {
        return CandidateFinder.find(structure, AnnotationCatalog.of(structure.types()));
    }

    private static List<String> signatures(List<CandidateFinder.Found> found) {
        return found.stream().map(f -> f.method().signature().text()).toList();
    }

    @Test
    void fiveStandardKindsAreFound() throws IOException {
        StructureResult structure = new Sources(temp)
                .add("a/OrderController.java", """
                        package a;
                        import org.springframework.web.bind.annotation.GetMapping;
                        import org.springframework.web.bind.annotation.PostMapping;
                        import org.springframework.web.bind.annotation.RequestMapping;
                        import org.springframework.web.bind.annotation.RestController;
                        @RestController
                        @RequestMapping("/orders")
                        class OrderController {
                            @GetMapping("/{id}")
                            String show(String id) { return id; }
                            @PostMapping
                            void place() {}
                            void helper() {}
                        }
                        """)
                .add("a/Listeners.java", """
                        package a;
                        import org.springframework.context.event.EventListener;
                        import org.springframework.scheduling.annotation.Scheduled;
                        class Listeners {
                            @EventListener
                            void onEvent(Object e) {}
                            @Scheduled(fixedDelay = 1000)
                            void tick() {}
                        }
                        """)
                .add("a/Runners.java", """
                        package a;
                        import org.springframework.boot.ApplicationArguments;
                        import org.springframework.boot.ApplicationRunner;
                        import org.springframework.boot.CommandLineRunner;
                        class Cli implements CommandLineRunner {
                            public void run(String... args) {}
                        }
                        class App implements ApplicationRunner {
                            public void run(ApplicationArguments args) {}
                            public void run(String other) {}
                        }
                        """)
                .analyze();

        assertThat(find(structure))
                .extracting(
                        f -> f.method().signature().text(),
                        CandidateFinder.Found::triggerKind,
                        f -> f.triggerAnnotation())
                .containsExactly(
                        tuple(
                                "a.App#run(org.springframework.boot.ApplicationArguments)",
                                TriggerKind.RUNNER,
                                CandidateFinder.APPLICATION_RUNNER),
                        tuple("a.Cli#run(java.lang.String[])", TriggerKind.RUNNER, CandidateFinder.COMMAND_LINE_RUNNER),
                        tuple(
                                "a.Listeners#onEvent(java.lang.Object)",
                                TriggerKind.EVENT_LISTENER,
                                AnnotationCatalog.EVENT_LISTENER),
                        tuple("a.Listeners#tick()", TriggerKind.SCHEDULED, AnnotationCatalog.SCHEDULED),
                        tuple("a.OrderController#place()", TriggerKind.REQUEST_MAPPING, AnnotationCatalog.POST_MAPPING),
                        tuple(
                                "a.OrderController#show(java.lang.String)",
                                TriggerKind.REQUEST_MAPPING,
                                AnnotationCatalog.GET_MAPPING));
    }

    @Test
    void composedAnnotationsAreFollowedTransitivelyAndCyclesEnd() throws IOException {
        StructureResult structure = new Sources(temp)
                .add("c/UseCaseMapping.java", """
                        package c;
                        import org.springframework.web.bind.annotation.PostMapping;
                        @PostMapping("/usecase")
                        @interface UseCaseMapping {}
                        """)
                .add("c/CommandMapping.java", """
                        package c;
                        @UseCaseMapping
                        @CommandMapping
                        @interface CommandMapping {}
                        """)
                .add("c/Api.java", """
                        package c;
                        import org.springframework.web.bind.annotation.RestController;
                        @RestController
                        @interface Api {}
                        """)
                .add("c/Loop.java", """
                        package c;
                        @Loop2
                        @interface Loop {}
                        @Loop
                        @interface Loop2 {}
                        """)
                .add("c/Commands.java", """
                        package c;
                        @Api
                        class Commands {
                            @UseCaseMapping
                            void one() {}
                            @CommandMapping
                            void two() {}
                            @Loop
                            void three() {}
                        }
                        """)
                .add("c/Tx.java", """
                        package c;
                        import org.springframework.transaction.event.TransactionalEventListener;
                        import org.springframework.scheduling.annotation.Schedules;
                        class Tx {
                            @TransactionalEventListener
                            void afterCommit(Object e) {}
                            @Schedules({})
                            void many() {}
                        }
                        """)
                .analyze();

        assertThat(find(structure))
                .extracting(
                        f -> f.method().signature().text(),
                        CandidateFinder.Found::triggerKind,
                        f -> f.triggerAnnotation())
                .containsExactly(
                        tuple("c.Commands#one()", TriggerKind.REQUEST_MAPPING, "c.UseCaseMapping"),
                        tuple("c.Commands#two()", TriggerKind.REQUEST_MAPPING, "c.CommandMapping"),
                        tuple(
                                "c.Tx#afterCommit(java.lang.Object)",
                                TriggerKind.EVENT_LISTENER,
                                AnnotationCatalog.TRANSACTIONAL_EVENT_LISTENER),
                        tuple("c.Tx#many()", TriggerKind.SCHEDULED, AnnotationCatalog.SCHEDULES));
        AnnotationCatalog catalog = AnnotationCatalog.of(structure.types());
        assertThat(catalog.standardsOf("c.Loop")).isEmpty();
        assertThat(catalog.standardsOf("c.CommandMapping")).containsExactly(AnnotationCatalog.POST_MAPPING);
    }

    @Test
    void mappingsOutsideControllersAndOnlyOnTypesAreNotCandidates() throws IOException {
        StructureResult structure = new Sources(temp)
                .add("e/Plain.java", """
                        package e;
                        import org.springframework.web.bind.annotation.GetMapping;
                        import org.springframework.web.bind.annotation.RequestMapping;
                        @RequestMapping("/plain")
                        class Plain {
                            @GetMapping("/x")
                            void x() {}
                        }
                        """)
                .add("e/OnlyType.java", """
                        package e;
                        import org.springframework.stereotype.Controller;
                        import org.springframework.web.bind.annotation.RequestMapping;
                        @Controller
                        @RequestMapping("/only")
                        class OnlyType {
                            void notMapped() {}
                        }
                        """)
                .analyze();

        assertThat(find(structure)).isEmpty();
    }

    @Test
    void methodsWithoutBodyAndInterfacesAreNotCandidates() throws IOException {
        StructureResult structure = new Sources(temp).add("e/Jobs.java", """
                        package e;
                        import org.springframework.scheduling.annotation.Scheduled;
                        import org.springframework.boot.CommandLineRunner;
                        abstract class Jobs {
                            @Scheduled(cron = "0 0 * * * *")
                            abstract void hourly();
                        }
                        interface Runner extends CommandLineRunner {
                            default void run(String... args) {}
                        }
                        """).analyze();

        assertThat(find(structure)).isEmpty();
    }

    @Test
    void abstractRunIsFoundOnceOnTheDeclaringClass() throws IOException {
        StructureResult structure = new Sources(temp)
                .add("r/Base.java", """
                        package r;
                        import org.springframework.boot.CommandLineRunner;
                        abstract class Base implements CommandLineRunner {
                            public void run(String... args) { work(); }
                            abstract void work();
                        }
                        class Child extends Base {
                            void work() {}
                        }
                        class GrandChild extends Child {}
                        """)
                .add("r/Indirect.java", """
                        package r;
                        interface MyRunner extends org.springframework.boot.CommandLineRunner {}
                        class Indirect implements MyRunner {
                            public void run(String[] args) {}
                            public static void run(String a, String b) {}
                        }
                        """)
                .analyze();

        assertThat(signatures(find(structure)))
                .containsExactly("r.Base#run(java.lang.String[])", "r.Indirect#run(java.lang.String[])");
    }

    @Test
    void oneMethodMatchingSeveralKindsBecomesOneCandidateInTheFixedOrder() throws IOException {
        StructureResult structure = new Sources(temp).add("m/Multi.java", """
                        package m;
                        import org.springframework.context.event.EventListener;
                        import org.springframework.scheduling.annotation.Scheduled;
                        import org.springframework.stereotype.Controller;
                        import org.springframework.web.bind.annotation.GetMapping;
                        import org.springframework.boot.CommandLineRunner;
                        @Controller
                        class Multi implements CommandLineRunner {
                            @Scheduled(fixedRate = 1)
                            @EventListener
                            @GetMapping("/m")
                            void all() {}
                            @Scheduled(fixedRate = 1)
                            @EventListener
                            void two() {}
                            @Scheduled(fixedRate = 1)
                            public void run(String... args) {}
                        }
                        """).analyze();

        assertThat(find(structure))
                .extracting(f -> f.method().signature().name(), CandidateFinder.Found::triggerKind)
                .containsExactly(
                        tuple("all", TriggerKind.REQUEST_MAPPING),
                        tuple("run", TriggerKind.SCHEDULED),
                        tuple("two", TriggerKind.EVENT_LISTENER));
    }

    @Test
    void unparsedFilesGiveNoCandidates() throws IOException {
        StructureResult structure = new Sources(temp).add("b/Broken.java", """
                        package b;
                        import org.springframework.context.event.EventListener;
                        class Broken {
                            @EventListener
                            void on(Object e) {
                        """).analyze();

        assertThat(structure.files()).hasSize(1);
        assertThat(find(structure)).isEmpty();
    }
}
