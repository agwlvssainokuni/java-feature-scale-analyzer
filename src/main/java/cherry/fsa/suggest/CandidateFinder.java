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

import cherry.fsa.core.ParseStatus;
import cherry.fsa.structure.FileMeasurement;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 候補の拾い方（BR1.2〜BR1.6、WF2 の 2・3）。
 *
 * <p>候補かどうかは MethodUnit のアノテーションと TypeUnit の型の情報（FQCN）だけで決め、構文木は読まない。
 */
final class CandidateFinder {

    /** {@code CommandLineRunner} の FQCN。 */
    static final String COMMAND_LINE_RUNNER = "org.springframework.boot.CommandLineRunner";

    /** {@code ApplicationRunner} の FQCN。 */
    static final String APPLICATION_RUNNER = "org.springframework.boot.ApplicationRunner";

    private static final String RUN = "run";
    private static final List<String> COMMAND_LINE_RUNNER_PARAMETERS = List.of("java.lang.String[]");
    private static final List<String> APPLICATION_RUNNER_PARAMETERS =
            List.of("org.springframework.boot.ApplicationArguments");

    /**
     * 拾ったメソッド（機能 ID と説明を付ける前）。
     *
     * @param method メソッド
     * @param triggerKind 種類
     * @param triggerAnnotation 実際に付いていたアノテーションの FQCN（RUNNER は実装したインターフェースの FQCN）
     */
    record Found(MethodUnit method, TriggerKind triggerKind, String triggerAnnotation) {
        Found {
            Objects.requireNonNull(method, "method");
            Objects.requireNonNull(triggerKind, "triggerKind");
            Objects.requireNonNull(triggerAnnotation, "triggerAnnotation");
        }
    }

    private final AnnotationCatalog catalog;
    private final Map<String, TypeUnit> types = new HashMap<>();

    private CandidateFinder(AnnotationCatalog catalog, List<TypeUnit> typeUnits) {
        this.catalog = catalog;
        for (TypeUnit type : typeUnits) {
            types.put(type.fqcn(), type);
        }
    }

    /**
     * 候補を拾う。
     *
     * @param structure 構造の解析の結果
     * @param catalog アノテーションの対応表
     * @return 拾ったメソッド（シグネチャの辞書順）
     */
    static List<Found> find(StructureResult structure, AnnotationCatalog catalog) {
        return new CandidateFinder(catalog, structure.types()).find(structure);
    }

    private List<Found> find(StructureResult structure) {
        Set<String> unparsed = new HashSet<>();
        for (FileMeasurement file : structure.files()) {
            if (file.parseStatus() == ParseStatus.UNPARSED) {
                unparsed.add(file.relativePath());
            }
        }
        List<Found> found = new ArrayList<>();
        for (MethodUnit method : structure.methods()) {
            // BR1.5：本体のないメソッド、解析できなかったファイルのメソッド、コンストラクタなどは候補にしない
            if (!method.hasBody()
                    || method.kind() != MethodUnit.Kind.METHOD
                    || unparsed.contains(method.relativePath())) {
                continue;
            }
            classify(method).ifPresent(found::add);
        }
        found.sort(Comparator.comparing(f -> f.method().signature()));
        return List.copyOf(found);
    }

    /** BR1.6 の順（REQUEST_MAPPING → EVENT_LISTENER → SCHEDULED → RUNNER）で、最初に当てはまった種類にする。 */
    private Optional<Found> classify(MethodUnit method) {
        if (isController(method.declaringType())) {
            Optional<String> mapping = catalog.firstOf(method.annotations(), AnnotationCatalog.MAPPINGS);
            if (mapping.isPresent()) {
                return Optional.of(new Found(method, TriggerKind.REQUEST_MAPPING, mapping.get()));
            }
        }
        Optional<String> listener = catalog.firstOf(method.annotations(), AnnotationCatalog.EVENT_LISTENERS);
        if (listener.isPresent()) {
            return Optional.of(new Found(method, TriggerKind.EVENT_LISTENER, listener.get()));
        }
        Optional<String> scheduled = catalog.firstOf(method.annotations(), AnnotationCatalog.SCHEDULERS);
        if (scheduled.isPresent()) {
            return Optional.of(new Found(method, TriggerKind.SCHEDULED, scheduled.get()));
        }
        return runnerOf(method).map(runner -> new Found(method, TriggerKind.RUNNER, runner));
    }

    /** BR1.2：宣言した型に Controller の印（合成を含む）が付いているか。 */
    private boolean isController(String declaringType) {
        TypeUnit type = types.get(declaringType);
        return type != null
                && catalog.firstOf(type.annotations(), AnnotationCatalog.CONTROLLERS)
                        .isPresent();
    }

    /**
     * BR1.4：インターフェースでない型が CommandLineRunner・ApplicationRunner を（ソースの中で推移的に）実装し、そのメソッドが対応する run なら、そのインターフェースの FQCN。
     */
    private Optional<String> runnerOf(MethodUnit method) {
        if (!RUN.equals(method.signature().name()) || method.isStatic()) {
            return Optional.empty();
        }
        TypeUnit type = types.get(method.declaringType());
        if (type == null || type.isInterface()) {
            return Optional.empty();
        }
        Set<String> supertypes = allSupertypes(type);
        List<String> parameters = method.signature().parameterTypes();
        if (supertypes.contains(COMMAND_LINE_RUNNER) && parameters.equals(COMMAND_LINE_RUNNER_PARAMETERS)) {
            return Optional.of(COMMAND_LINE_RUNNER);
        }
        if (supertypes.contains(APPLICATION_RUNNER) && parameters.equals(APPLICATION_RUNNER_PARAMETERS)) {
            return Optional.of(APPLICATION_RUNNER);
        }
        return Optional.empty();
    }

    /** 親の型を、ソースの中の型を通して推移的に集める（同じ型を二度たどらない）。 */
    private Set<String> allSupertypes(TypeUnit start) {
        Set<String> seen = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>(start.supertypes());
        while (!pending.isEmpty()) {
            String current = pending.pop();
            if (!seen.add(current)) {
                continue;
            }
            TypeUnit type = types.get(current);
            if (type != null) {
                pending.addAll(type.supertypes());
            }
        }
        return seen;
    }
}
