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

import cherry.fsa.structure.TypeUnit;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 標準のアノテーションの FQCN と、ソースの中の合成アノテーションの対応表（BR1.1、Q3）。
 *
 * <p>解析対象のソースのアノテーション型（{@code @interface}）のうち、標準のアノテーションを付けたものは、その標準のアノテーションと同じものとして扱う。合成アノテーションに付いた合成アノテーションも推移的にたどる。同じ型を二度たどらないので、循環しても終わる。
 */
final class AnnotationCatalog {

    private static final String WEB = "org.springframework.web.bind.annotation.";

    /** {@code @RequestMapping}。 */
    static final String REQUEST_MAPPING = WEB + "RequestMapping";

    /** {@code @GetMapping}。 */
    static final String GET_MAPPING = WEB + "GetMapping";

    /** {@code @PostMapping}。 */
    static final String POST_MAPPING = WEB + "PostMapping";

    /** {@code @PutMapping}。 */
    static final String PUT_MAPPING = WEB + "PutMapping";

    /** {@code @DeleteMapping}。 */
    static final String DELETE_MAPPING = WEB + "DeleteMapping";

    /** {@code @PatchMapping}。 */
    static final String PATCH_MAPPING = WEB + "PatchMapping";

    /** {@code @Controller}。 */
    static final String CONTROLLER = "org.springframework.stereotype.Controller";

    /** {@code @RestController}。 */
    static final String REST_CONTROLLER = WEB + "RestController";

    /** {@code @EventListener}。 */
    static final String EVENT_LISTENER = "org.springframework.context.event.EventListener";

    /** {@code @TransactionalEventListener}。 */
    static final String TRANSACTIONAL_EVENT_LISTENER =
            "org.springframework.transaction.event.TransactionalEventListener";

    /** {@code @Scheduled}。 */
    static final String SCHEDULED = "org.springframework.scheduling.annotation.Scheduled";

    /** {@code @Schedules}。 */
    static final String SCHEDULES = "org.springframework.scheduling.annotation.Schedules";

    /** リクエストマッピングのアノテーション（BR1.2）。 */
    static final Set<String> MAPPINGS =
            Set.of(REQUEST_MAPPING, GET_MAPPING, POST_MAPPING, PUT_MAPPING, DELETE_MAPPING, PATCH_MAPPING);

    /** Controller の印（BR1.2）。 */
    static final Set<String> CONTROLLERS = Set.of(CONTROLLER, REST_CONTROLLER);

    /** イベントリスナーのアノテーション（BR1.3）。 */
    static final Set<String> EVENT_LISTENERS = Set.of(EVENT_LISTENER, TRANSACTIONAL_EVENT_LISTENER);

    /** 定期実行のアノテーション（BR1.3）。 */
    static final Set<String> SCHEDULERS = Set.of(SCHEDULED, SCHEDULES);

    /** 標準のアノテーションのすべて。 */
    static final Set<String> STANDARD = union(MAPPINGS, CONTROLLERS, EVENT_LISTENERS, SCHEDULERS);

    private final Map<String, TypeUnit> annotationTypes;
    private final Map<String, Set<String>> standards = new HashMap<>();

    private AnnotationCatalog(Map<String, TypeUnit> annotationTypes) {
        this.annotationTypes = annotationTypes;
    }

    /**
     * ソースの型から対応表を作る。
     *
     * @param types 構造の解析の結果の型
     * @return 対応表
     */
    static AnnotationCatalog of(List<TypeUnit> types) {
        Map<String, TypeUnit> annotationTypes = new HashMap<>();
        for (TypeUnit type : types) {
            if (type.kind() == TypeUnit.Kind.ANNOTATION) {
                annotationTypes.put(type.fqcn(), type);
            }
        }
        return new AnnotationCatalog(annotationTypes);
    }

    /**
     * アノテーションが同じものとして扱われる標準のアノテーション。
     *
     * @param annotation アノテーションの FQCN
     * @return 標準のアノテーションの FQCN（標準でも合成でもなければ空）
     */
    Set<String> standardsOf(String annotation) {
        Set<String> cached = standards.get(annotation);
        if (cached != null) {
            return cached;
        }
        Set<String> found = new HashSet<>();
        Set<String> visited = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>();
        pending.push(annotation);
        while (!pending.isEmpty()) {
            String current = pending.pop();
            if (!visited.add(current)) {
                continue;
            }
            if (STANDARD.contains(current)) {
                found.add(current);
                continue;
            }
            TypeUnit type = annotationTypes.get(current);
            if (type != null) {
                for (String meta : type.annotations()) {
                    pending.push(meta);
                }
            }
        }
        Set<String> result = Collections.unmodifiableSet(found);
        standards.put(annotation, result);
        return result;
    }

    /**
     * アノテーションが、標準のアノテーションの群のどれかと同じものとして扱われるか。
     *
     * @param annotation アノテーションの FQCN
     * @param group 標準のアノテーションの群
     * @return 当てはまれば true
     */
    boolean isAny(String annotation, Set<String> group) {
        for (String standard : standardsOf(annotation)) {
            if (group.contains(standard)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 書かれた順で、群に当てはまる最初のアノテーション。
     *
     * @param annotations 書かれたアノテーションの FQCN
     * @param group 標準のアノテーションの群
     * @return 当てはまったアノテーション（書かれた FQCN。合成ならその FQCN）
     */
    Optional<String> firstOf(List<String> annotations, Set<String> group) {
        for (String annotation : annotations) {
            if (isAny(annotation, group)) {
                return Optional.of(annotation);
            }
        }
        return Optional.empty();
    }

    /**
     * ソースの中のアノテーション型かどうか。
     *
     * @param fqcn FQCN
     * @return ソースの {@code @interface} なら true
     */
    boolean isSourceAnnotation(String fqcn) {
        return annotationTypes.containsKey(fqcn);
    }

    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        Set<String> all = new LinkedHashSet<>();
        for (Set<String> set : sets) {
            all.addAll(set);
        }
        return Collections.unmodifiableSet(all);
    }
}
