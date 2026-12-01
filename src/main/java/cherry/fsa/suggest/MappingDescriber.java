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

import cherry.fsa.core.DisplayText;
import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node.TreeTraversal;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ArrayInitializerExpr;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.FieldAccessExpr;
import com.github.javaparser.ast.expr.MemberValuePair;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.NormalAnnotationExpr;
import com.github.javaparser.ast.expr.SingleMemberAnnotationExpr;
import com.github.javaparser.ast.expr.StringLiteralExpr;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 候補の入口の説明を作る（BR3.1）。リクエストマッピングは、構文木からパスと HTTP のメソッドを読む。
 *
 * <p>構文木は {@link ParsedSources} だけから読み、構文解析の専用スレッドの上（{@link ParsedSources#onParserThread}）で、再帰を使わずに走査する。読めるのは文字列のリテラル（か、その並びの最初）だけで、定数や式のときはパスを書かず種類の名前だけにする。説明の値は {@link DisplayText#quote} で加工する。
 */
final class MappingDescriber {

    /** HTTP のメソッドを決めない {@code @RequestMapping} の表示。 */
    static final String ANY_METHOD = "@RequestMapping";

    private static final Map<String, String> HTTP_METHODS = Map.of(
            AnnotationCatalog.GET_MAPPING, "GET",
            AnnotationCatalog.POST_MAPPING, "POST",
            AnnotationCatalog.PUT_MAPPING, "PUT",
            AnnotationCatalog.DELETE_MAPPING, "DELETE",
            AnnotationCatalog.PATCH_MAPPING, "PATCH");

    private static final Set<String> REQUEST_METHODS =
            Set.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "TRACE");

    /** 属性の値の読み取りの結果。 */
    private enum Status {
        /** 属性がない。 */
        ABSENT,
        /** 文字列のリテラルを読めた。 */
        READ,
        /** 定数や式で読めない。 */
        UNREADABLE
    }

    /**
     * 属性の値。
     *
     * @param status 読み取りの結果
     * @param value 読めた値（READ のときだけ）
     */
    private record Attribute(Status status, @Nullable String value) {
        static final Attribute ABSENT = new Attribute(Status.ABSENT, null);
        static final Attribute UNREADABLE = new Attribute(Status.UNREADABLE, null);
    }

    /**
     * 標準のマッピングのアノテーションの書かれた場所。
     *
     * @param expression アノテーションの節
     * @param standard 標準のアノテーションの FQCN
     */
    private record Mapping(AnnotationExpr expression, String standard) {}

    private final ParsedSources parsed;
    private final AnnotationCatalog catalog;
    private final Map<String, Map<MethodSignature, BodyDeclaration<?>>> declarationsByFile = new HashMap<>();

    private MappingDescriber(ParsedSources parsed, AnnotationCatalog catalog) {
        this.parsed = parsed;
        this.catalog = catalog;
    }

    /**
     * 拾ったメソッドの説明を作る。構文木を読む処理は専用スレッドの上で動かす。
     *
     * @param parsed 構文木
     * @param catalog アノテーションの対応表
     * @param found 拾ったメソッド
     * @return シグネチャから説明（found の順）
     */
    static Map<MethodSignature, String> describeAll(
            ParsedSources parsed, AnnotationCatalog catalog, List<CandidateFinder.Found> found) {
        return parsed.onParserThread(() -> {
            MappingDescriber describer = new MappingDescriber(parsed, catalog);
            Map<MethodSignature, String> descriptions = new LinkedHashMap<>();
            for (CandidateFinder.Found f : found) {
                descriptions.put(f.method().signature(), describer.describe(f));
            }
            return Collections.unmodifiableMap(descriptions);
        });
    }

    private String describe(CandidateFinder.Found found) {
        String text = switch (found.triggerKind()) {
            case REQUEST_MAPPING -> describeMapping(found).orElseGet(() -> annotationName(found));
            case EVENT_LISTENER, SCHEDULED -> annotationName(found);
            case RUNNER -> simpleName(found.triggerAnnotation());
        };
        return DisplayText.quote(text);
    }

    /** 種類の名前（メソッドに付いていたアノテーションの単純名。例：{@code @EventListener}）。 */
    private static String annotationName(CandidateFinder.Found found) {
        return "@" + simpleName(found.triggerAnnotation());
    }

    /** HTTP のメソッドとパス（例：{@code GET /orders/{id}}）。読めなければ空。 */
    private Optional<String> describeMapping(CandidateFinder.Found found) {
        MethodUnit method = found.method();
        Optional<BodyDeclaration<?>> declaration = declaration(method);
        if (declaration.isEmpty()) {
            return Optional.empty();
        }
        Optional<Mapping> methodMapping = declaration.get().getAnnotations().stream()
                .filter(a -> resolve(a).equals(found.triggerAnnotation()))
                .findFirst()
                .flatMap(a -> standardMapping(a, found.triggerAnnotation()));
        if (methodMapping.isEmpty()) {
            return Optional.empty();
        }
        Attribute methodPath = path(methodMapping.get().expression());
        Attribute typePath = Attribute.ABSENT;
        Optional<TypeDeclaration<?>> type = parsed.typeDeclaration(method.declaringType());
        if (type.isPresent()) {
            Optional<Mapping> typeMapping = typeMapping(type.get().getAnnotations());
            if (typeMapping.isPresent()) {
                typePath = path(typeMapping.get().expression());
            }
        }
        if (methodPath.status() == Status.UNREADABLE || typePath.status() == Status.UNREADABLE) {
            return Optional.empty();
        }
        String http = httpMethod(methodMapping.get()).orElse(ANY_METHOD);
        return Optional.of(http + " " + join(valueOrEmpty(typePath), valueOrEmpty(methodPath)));
    }

    /** 型に付いた、マッピングのアノテーション（合成を含む）の最初のもの。 */
    private Optional<Mapping> typeMapping(NodeList<AnnotationExpr> annotations) {
        for (AnnotationExpr annotation : annotations) {
            String name = resolve(annotation);
            if (catalog.isAny(name, AnnotationCatalog.MAPPINGS)) {
                return standardMapping(annotation, name);
            }
        }
        return Optional.empty();
    }

    /**
     * 標準のマッピングのアノテーションを見つける。合成アノテーションなら、その {@code @interface} の宣言に付いた標準のマッピングのアノテーションを、たどった先の最初のものにする。
     */
    private Optional<Mapping> standardMapping(AnnotationExpr written, String fqcn) {
        if (AnnotationCatalog.MAPPINGS.contains(fqcn)) {
            return Optional.of(new Mapping(written, fqcn));
        }
        Set<String> visited = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>();
        pending.push(fqcn);
        while (!pending.isEmpty()) {
            String current = pending.pop();
            if (!visited.add(current)) {
                continue;
            }
            Optional<TypeDeclaration<?>> declaration = parsed.typeDeclaration(current);
            if (declaration.isEmpty()) {
                continue;
            }
            NodeList<AnnotationExpr> metas = declaration.get().getAnnotations();
            for (AnnotationExpr meta : metas) {
                String name = resolve(meta);
                if (AnnotationCatalog.MAPPINGS.contains(name)) {
                    return Optional.of(new Mapping(meta, name));
                }
            }
            // 書かれた順にたどるため、逆の順で積む
            for (int i = metas.size() - 1; i >= 0; i--) {
                String name = resolve(metas.get(i));
                if (catalog.isAny(name, AnnotationCatalog.MAPPINGS)) {
                    pending.push(name);
                }
            }
        }
        return Optional.empty();
    }

    /** {@code value} か {@code path} の属性（文字列のリテラルか、文字列のリテラルの並びの最初）。 */
    private static Attribute path(AnnotationExpr annotation) {
        if (annotation instanceof SingleMemberAnnotationExpr single) {
            return literal(single.getMemberValue());
        }
        if (annotation instanceof NormalAnnotationExpr normal) {
            for (MemberValuePair pair : normal.getPairs()) {
                String name = pair.getNameAsString();
                if (name.equals("value") || name.equals("path")) {
                    return literal(pair.getValue());
                }
            }
        }
        return Attribute.ABSENT;
    }

    private static Attribute literal(Expression expression) {
        Expression value = expression;
        if (value instanceof ArrayInitializerExpr array) {
            if (array.getValues().isEmpty()) {
                return Attribute.ABSENT;
            }
            value = array.getValues().getFirst().orElseThrow();
        }
        if (value instanceof StringLiteralExpr string) {
            return new Attribute(Status.READ, string.asString());
        }
        return Attribute.UNREADABLE;
    }

    /** HTTP のメソッド：GetMapping などの名前か、RequestMapping の method 属性の RequestMethod の名前（並びなら最初）。 */
    private static Optional<String> httpMethod(Mapping mapping) {
        String fixed = HTTP_METHODS.get(mapping.standard());
        if (fixed != null) {
            return Optional.of(fixed);
        }
        if (!(mapping.expression() instanceof NormalAnnotationExpr normal)) {
            return Optional.empty();
        }
        for (MemberValuePair pair : normal.getPairs()) {
            if (!pair.getNameAsString().equals("method")) {
                continue;
            }
            Expression value = pair.getValue();
            if (value instanceof ArrayInitializerExpr array) {
                if (array.getValues().isEmpty()) {
                    return Optional.empty();
                }
                value = array.getValues().getFirst().orElseThrow();
            }
            String name;
            if (value instanceof FieldAccessExpr access) {
                name = access.getNameAsString();
            } else if (value instanceof NameExpr simple) {
                name = simple.getNameAsString();
            } else {
                return Optional.empty();
            }
            return REQUEST_METHODS.contains(name) ? Optional.of(name) : Optional.empty();
        }
        return Optional.empty();
    }

    /** 型の分とメソッドの分のパスをつなぐ（{@code /} が重ならず、欠けないように。両方なければ {@code /}）。 */
    static String join(String typePart, String methodPart) {
        String combined;
        if (typePart.isEmpty()) {
            combined = methodPart;
        } else if (methodPart.isEmpty()) {
            combined = typePart;
        } else if (typePart.endsWith("/") && methodPart.startsWith("/")) {
            combined = typePart + methodPart.substring(1);
        } else if (!typePart.endsWith("/") && !methodPart.startsWith("/")) {
            combined = typePart + "/" + methodPart;
        } else {
            combined = typePart + methodPart;
        }
        return combined.startsWith("/") ? combined : "/" + combined;
    }

    private static String valueOrEmpty(Attribute attribute) {
        // 読めた属性は必ず値を持つ（literal() が READ のときだけ値を入れる）
        return attribute.status() == Status.READ ? Objects.requireNonNull(attribute.value()) : "";
    }

    /** 候補のシグネチャになるメソッドの宣言（MethodUnit の relativePath の構文木の中）。 */
    private Optional<BodyDeclaration<?>> declaration(MethodUnit method) {
        Map<MethodSignature, BodyDeclaration<?>> declarations =
                declarationsByFile.computeIfAbsent(method.relativePath(), this::indexDeclarations);
        return Optional.ofNullable(declarations.get(method.signature()));
    }

    /** ファイルの中の、記録したメソッドの宣言の索引。走査は再帰を使わない JavaParser の walk（内部は明示のスタック）で行う。 */
    private Map<MethodSignature, BodyDeclaration<?>> indexDeclarations(String relativePath) {
        Map<MethodSignature, BodyDeclaration<?>> index = new HashMap<>();
        Optional<CompilationUnit> unit = parsed.compilationUnit(relativePath);
        unit.ifPresent(u -> u.walk(TreeTraversal.PREORDER, node -> {
            if (node instanceof BodyDeclaration<?> declaration) {
                parsed.signatureOf(declaration).ifPresent(signature -> index.put(signature, declaration));
            }
        }));
        return index;
    }

    /** アノテーションの名前を、StructureAnalyzer と同じ規則で FQCN にする。 */
    private String resolve(AnnotationExpr annotation) {
        String written = annotation.getNameAsString();
        return parsed.resolveTypeName(annotation, written).orElse(written);
    }

    /** FQCN の最後の {@code .} と {@code $} の後ろ。 */
    static String simpleName(String fqcn) {
        int cut = Math.max(fqcn.lastIndexOf('.'), fqcn.lastIndexOf('$'));
        return fqcn.substring(cut + 1);
    }
}
