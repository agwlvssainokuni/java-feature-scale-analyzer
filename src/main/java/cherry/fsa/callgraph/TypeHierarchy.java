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

import cherry.fsa.core.MethodSignature;
import cherry.fsa.structure.MethodUnit;
import cherry.fsa.structure.ParsedSources;
import cherry.fsa.structure.StructureResult;
import cherry.fsa.structure.TypeUnit;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Modifier;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.expr.LambdaExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters;
import com.github.javaparser.ast.stmt.LocalClassDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalEnumDeclarationStmt;
import com.github.javaparser.ast.stmt.LocalRecordDeclarationStmt;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.TypeParameter;
import com.github.javaparser.ast.type.WildcardType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * ソースの中の型の階層と上書きの判定（BR4.1〜BR4.3、FR3.4）。
 *
 * <p>子の型は、構造の解析の型（{@link TypeUnit}）の親の型を推移的にたどって決める（無名クラスとローカルクラスは型として記録されないので入らない）。上書きの判定は「同じ名前・同じ引数の数で、各引数の型が、親の型のメソッドの引数の型に、子の型が親の型に渡した型引数を当てはめて型引数を消したものと同じ」で行う（例：{@code
 * Handler<Order>} を実装した {@code handle(Order)} は {@code Handler<T>#handle(T)} を上書きする）。型引数が分からない（raw の継承・ワイルドカード・子の型の型変数）ときは、型変数の引数はどの型とも一致するものとする。結果は
 * {@link ResolutionCache} に貯める。
 */
final class TypeHierarchy {

    /**
     * 親の型に渡した型引数。
     *
     * @param erased 型引数を消した FQCN（決まっていれば）
     * @param typeVariable 子の型の型変数の名前（型変数を渡したとき）
     */
    record Arg(@Nullable String erased, @Nullable String typeVariable) {

        /** 分からない型引数（どの型とも一致する）。 */
        static final Arg UNKNOWN = new Arg(null, null);
    }

    /**
     * 直接の親の型。
     *
     * @param fqcn 親の型の FQCN
     * @param arguments 渡した型引数（書かれた順。raw なら空）
     * @param isClass extends で継承したクラスなら true
     */
    record Supertype(String fqcn, List<Arg> arguments, boolean isClass) {
        Supertype {
            Objects.requireNonNull(fqcn, "fqcn");
            arguments = List.copyOf(arguments);
        }
    }

    private final Map<String, TypeUnit> types = new TreeMap<>();
    private final Map<String, List<MethodUnit>> methodsByType = new TreeMap<>();
    private final Map<MethodSignature, MethodUnit> methods = new HashMap<>();
    private final Map<MethodSignature, CallableDeclaration<?>> declarations = new HashMap<>();
    private final Map<String, List<Supertype>> supertypes = new HashMap<>();
    private final Map<String, List<String>> typeParameters = new HashMap<>();
    private final Map<String, Set<String>> directSubtypes = new TreeMap<>();
    private final Set<String> finalTypes = new HashSet<>();
    private final Set<String> anonymouslyImplemented = new HashSet<>();
    private final Map<String, Map<String, Map<String, Arg>>> bindings = new HashMap<>();
    private final ResolutionCache cache;
    private boolean hasLambdas;

    private TypeHierarchy(ResolutionCache cache) {
        this.cache = cache;
    }

    /**
     * 構造の解析の結果から作る。構文木を読むので、構文解析の専用スレッドの上で呼ぶ。
     *
     * @param structure 構造の解析の結果
     * @param cache 結果を貯める表
     * @return 型の階層
     */
    static TypeHierarchy of(StructureResult structure, ResolutionCache cache) {
        TypeHierarchy hierarchy = new TypeHierarchy(cache);
        ParsedSources parsed = structure.parsed();
        for (MethodUnit method : structure.methods()) {
            hierarchy.methods.put(method.signature(), method);
            hierarchy
                    .methodsByType
                    .computeIfAbsent(method.declaringType(), k -> new ArrayList<>())
                    .add(method);
        }
        for (TypeUnit unit : structure.types()) {
            hierarchy.types.put(unit.fqcn(), unit);
        }
        for (TypeUnit unit : structure.types()) {
            hierarchy.collectSupertypes(unit, parsed);
        }
        hierarchy.supertypes.forEach((type, list) -> {
            for (Supertype supertype : list) {
                hierarchy
                        .directSubtypes
                        .computeIfAbsent(supertype.fqcn(), k -> new TreeSet<>())
                        .add(type);
            }
        });
        for (String path : parsed.relativePaths()) {
            CompilationUnit unit = parsed.compilationUnit(path).orElseThrow();
            hierarchy.collectDeclarations(unit, parsed);
        }
        return hierarchy;
    }

    private void collectSupertypes(TypeUnit unit, ParsedSources parsed) {
        List<Supertype> list = new ArrayList<>();
        List<String> parameters = new ArrayList<>();
        if (unit.kind() == TypeUnit.Kind.ENUM_CONSTANT_BODY) {
            // enum 定数の本体は enum を継承する
            for (String supertype : unit.supertypes()) {
                list.add(new Supertype(supertype, List.of(), true));
            }
        } else {
            Optional<TypeDeclaration<?>> found = parsed.typeDeclaration(unit.fqcn());
            if (found.isPresent()) {
                TypeDeclaration<?> declaration = found.get();
                if (declaration instanceof NodeWithTypeParameters<?> withParameters) {
                    for (TypeParameter parameter : withParameters.getTypeParameters()) {
                        parameters.add(parameter.getNameAsString());
                    }
                }
                switch (declaration) {
                    case ClassOrInterfaceDeclaration c -> {
                        addSupertypes(parsed, declaration, parameters, c.getExtendedTypes(), !c.isInterface(), list);
                        addSupertypes(parsed, declaration, parameters, c.getImplementedTypes(), false, list);
                        if (c.isFinal()) {
                            finalTypes.add(unit.fqcn());
                        }
                    }
                    case EnumDeclaration e -> {
                        addSupertypes(parsed, declaration, parameters, e.getImplementedTypes(), false, list);
                        if (e.getEntries().stream()
                                .allMatch(entry -> entry.getClassBody().isEmpty())) {
                            finalTypes.add(unit.fqcn()); // 本体を持つ定数がなければ上書きされない
                        }
                    }
                    case RecordDeclaration r -> {
                        addSupertypes(parsed, declaration, parameters, r.getImplementedTypes(), false, list);
                        finalTypes.add(unit.fqcn());
                    }
                    default -> {
                        // アノテーション型は親の型を持たない
                    }
                }
            }
        }
        supertypes.put(unit.fqcn(), list);
        typeParameters.put(unit.fqcn(), parameters);
    }

    private static void addSupertypes(
            ParsedSources parsed,
            TypeDeclaration<?> declaration,
            List<String> parameters,
            NodeList<ClassOrInterfaceType> written,
            boolean isClass,
            List<Supertype> into) {
        for (ClassOrInterfaceType type : written) {
            List<Arg> arguments = new ArrayList<>();
            for (Type argument : type.getTypeArguments().orElse(new NodeList<>())) {
                arguments.add(argumentOf(parsed, declaration, parameters, argument));
            }
            into.add(new Supertype(parsed.resolveType(declaration, type), arguments, isClass));
        }
    }

    private static Arg argumentOf(
            ParsedSources parsed, TypeDeclaration<?> declaration, List<String> parameters, Type t) {
        if (t instanceof WildcardType) {
            return Arg.UNKNOWN;
        }
        if (t instanceof ClassOrInterfaceType c && c.getScope().isEmpty() && parameters.contains(c.getNameAsString())) {
            return new Arg(null, c.getNameAsString());
        }
        return new Arg(parsed.resolveType(declaration, t), null);
    }

    private void collectDeclarations(CompilationUnit unit, ParsedSources parsed) {
        for (CallableDeclaration<?> callable : unit.findAll(CallableDeclaration.class)) {
            parsed.signatureOf(callable).ifPresent(signature -> declarations.put(signature, callable));
        }
        for (ObjectCreationExpr creation : unit.findAll(ObjectCreationExpr.class)) {
            if (creation.getAnonymousClassBody().isPresent()) {
                markAnonymous(parsed.resolveType(creation, creation.getType()));
            }
        }
        for (LocalClassDeclarationStmt local : unit.findAll(LocalClassDeclarationStmt.class)) {
            ClassOrInterfaceDeclaration declaration = local.getClassDeclaration();
            for (ClassOrInterfaceType type : declaration.getExtendedTypes()) {
                markAnonymous(parsed.resolveType(declaration, type));
            }
            for (ClassOrInterfaceType type : declaration.getImplementedTypes()) {
                markAnonymous(parsed.resolveType(declaration, type));
            }
        }
        for (LocalRecordDeclarationStmt local : unit.findAll(LocalRecordDeclarationStmt.class)) {
            RecordDeclaration declaration = local.getRecordDeclaration();
            for (ClassOrInterfaceType type : declaration.getImplementedTypes()) {
                markAnonymous(parsed.resolveType(declaration, type));
            }
        }
        for (LocalEnumDeclarationStmt local : unit.findAll(LocalEnumDeclarationStmt.class)) {
            EnumDeclaration declaration = local.getEnumDeclaration();
            for (ClassOrInterfaceType type : declaration.getImplementedTypes()) {
                markAnonymous(parsed.resolveType(declaration, type));
            }
        }
        if (!hasLambdas) {
            hasLambdas = unit.findFirst(LambdaExpr.class).isPresent()
                    || unit.findFirst(MethodReferenceExpr.class).isPresent();
        }
    }

    /** 無名クラス・ローカルの型（クラス・record・enum）が継承・実装した型と、その親の型すべてに印を付ける。 */
    private void markAnonymous(String type) {
        Deque<String> queue = new ArrayDeque<>(List.of(type));
        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            if (anonymouslyImplemented.add(current)) {
                for (Supertype supertype : supertypes.getOrDefault(current, List.of())) {
                    queue.addLast(supertype.fqcn());
                }
            }
        }
    }

    /**
     * ソースの中の型かどうか。
     *
     * @param fqcn FQCN
     * @return ソースの型なら true
     */
    boolean isSourceType(String fqcn) {
        return types.containsKey(fqcn);
    }

    /**
     * ソースのメソッド。
     *
     * @param signature シグネチャ
     * @return メソッド
     */
    Optional<MethodUnit> method(MethodSignature signature) {
        return Optional.ofNullable(methods.get(signature));
    }

    /**
     * 型のメソッド（宣言した順）。
     *
     * @param type 型の FQCN
     * @return メソッドの並び
     */
    List<MethodUnit> methodsOf(String type) {
        return methodsByType.getOrDefault(type, List.of());
    }

    /**
     * 直接の親のクラス（extends。enum 定数の本体なら enum）がソースにあれば、その FQCN。
     *
     * @param type 型の FQCN
     * @return 親のクラス
     */
    Optional<String> superclass(String type) {
        for (Supertype supertype : supertypes.getOrDefault(type, List.of())) {
            if (supertype.isClass() && types.containsKey(supertype.fqcn())) {
                return Optional.of(supertype.fqcn());
            }
        }
        return Optional.empty();
    }

    /**
     * 呼び出し先を広げないメソッドか（BR4.2：static・private・final のメソッド、final のクラスのメソッド、コンストラクタ）。
     *
     * @param method メソッド
     * @return 広げないなら true
     */
    boolean isNonVirtual(MethodSignature method) {
        MethodUnit unit = methods.get(method);
        if (unit == null || unit.kind() != MethodUnit.Kind.METHOD || unit.isStatic()) {
            return true;
        }
        CallableDeclaration<?> declaration = declarations.get(method);
        if (declaration != null && (declaration.isPrivate() || declaration.isFinal())) {
            return true;
        }
        return finalTypes.contains(unit.declaringType());
    }

    /**
     * 本体のない、上書きされるためのソースのメソッドか（インターフェースの抽象メソッド、抽象クラス・enum の抽象メソッド。implicit-close-abstract FR2.1・FR2.5）。static・native
     * のメソッド、アノテーション型の要素は含まない。
     *
     * @param method メソッド
     * @return 抽象メソッドなら true
     */
    boolean isAbstract(MethodSignature method) {
        MethodUnit unit = methods.get(method);
        if (unit == null || unit.kind() != MethodUnit.Kind.METHOD || unit.isStatic() || unit.hasBody()) {
            return false;
        }
        CallableDeclaration<?> declaration = declarations.get(method);
        return declaration == null || !declaration.hasModifier(Modifier.Keyword.NATIVE);
    }

    /**
     * ソースの中の実装が、ラムダ・メソッド参照・無名クラス・ローカルクラスでありうる型か（BR4.3 のただし書き）。
     *
     * <p>無名クラス・ローカルクラスが継承・実装した型（とその親の型）か、ソースにラムダかメソッド参照があり、抽象のメソッドが1つだけのソースのインターフェース。
     *
     * @param type 型の FQCN
     * @return ありうるなら true
     */
    boolean mayBeImplementedAnonymously(String type) {
        if (anonymouslyImplemented.contains(type)) {
            return true;
        }
        TypeUnit unit = types.get(type);
        if (!hasLambdas || unit == null || unit.kind() != TypeUnit.Kind.INTERFACE) {
            return false;
        }
        long abstractMethods = methodsOf(type).stream()
                .filter(m -> m.kind() == MethodUnit.Kind.METHOD && !m.hasBody() && !m.isStatic())
                .count();
        return abstractMethods == 1;
    }

    /**
     * 子の型（直接・間接。自分を含まない。FQCN の辞書順）。
     *
     * @param type 型の FQCN
     * @return 子の型
     */
    List<String> subtypes(String type) {
        return cache.subtypes(type, t -> {
            Set<String> result = new TreeSet<>();
            Deque<String> queue = new ArrayDeque<>(directSubtypes.getOrDefault(t, Set.of()));
            while (!queue.isEmpty()) {
                String current = queue.removeFirst();
                if (!current.equals(t) && result.add(current)) {
                    queue.addAll(directSubtypes.getOrDefault(current, Set.of()));
                }
            }
            return List.copyOf(result);
        });
    }

    /**
     * 上書きできるメソッドへの呼び出しの呼び出し先（BR4.1）。受け手の型とその子の型それぞれで、実際に動くメソッドを集める（重なりは1つにまとめ、シグネチャの辞書順）。
     *
     * @param receiverType 受け手の宣言の型（ソースの型でなければ、メソッドを宣言した型を使う）
     * @param method 解決したメソッドの宣言（ソースのメソッド）
     * @return 本体のある呼び出し先（空なら NO_IMPLEMENTATION の候補）
     */
    List<MethodSignature> dispatchTargets(String receiverType, MethodSignature method) {
        String start = receiverType != null && types.containsKey(receiverType) ? receiverType : method.declaringType();
        Matcher matcher = (type, view) -> own(type, method, view);
        return cache.targets(new ResolutionCache.DispatchKey(start, method), () -> {
            Set<MethodSignature> result = new TreeSet<>();
            result.addAll(runsIn(start, matcher, true));
            for (String subtype : subtypes(start)) {
                result.addAll(runsIn(subtype, matcher, false));
            }
            return List.copyOf(result);
        });
    }

    /**
     * ソースの外（JDK・依存 JAR）の型で宣言された、上書きできるメソッドへの呼び出しの、ソースの中の呼び出し先（BR4.1、FR3.4）。
     *
     * <p>{@link #dispatchTargets} と同じ規則で、各型のインスタンスで実際に動くソースのメソッドを集める。上書きの判定は、ソースの外のメソッドの引数の型を知っている呼び出し側が
     * {@code overrides} で行う。ソースの中に実際に動くメソッドがない型（ソースの外の親のクラスの実装を受け継ぐもの）は数えない。
     *
     * @param start 受け手の宣言の型がソースの型ならその FQCN（インターフェースでも default メソッドを数える）。ソースの外の型なら null
     * @param instanceTypes 受け手になりうるソースの型（start とその子の型、または受け手の型を継承・実装するソースの型）
     * @param overrides ソースのメソッドが、呼び出したソースの外のメソッドを上書きするか
     * @return 本体のある呼び出し先（シグネチャの辞書順。空ならソースの中に実装はない）
     */
    List<MethodSignature> externalDispatchTargets(
            @Nullable String start, Collection<String> instanceTypes, Predicate<MethodUnit> overrides) {
        Matcher matcher = (type, view) -> methodsOf(type).stream()
                .filter(m -> m.kind() == MethodUnit.Kind.METHOD && !m.isStatic())
                .filter(overrides)
                .findFirst();
        Set<MethodSignature> result = new TreeSet<>();
        for (String type : instanceTypes) {
            result.addAll(runsIn(type, matcher, type.equals(start)));
        }
        return List.copyOf(result);
    }

    /**
     * ソースの型が親の型として書いた、ソースの外の型（JDK・依存 JAR・見つからない型。FQCN の辞書順）。
     *
     * @return ソースの外の親の型
     */
    Set<String> externalSupertypes() {
        Set<String> result = new TreeSet<>(directSubtypes.keySet());
        result.removeAll(types.keySet());
        return result;
    }

    /** 型（type）が宣言した、呼び出したメソッドを上書きする（またはそのものの）メソッド。view は型引数の当てはめを見る型。 */
    @FunctionalInterface
    private interface Matcher {
        Optional<MethodUnit> own(String type, String view);
    }

    /** 型 type のインスタンスで、呼び出したメソッドを呼んだときに実際に動くメソッド。 */
    private Set<MethodSignature> runsIn(String type, Matcher matcher, boolean isStart) {
        TypeUnit unit = types.get(type);
        if (unit == null) {
            return Set.of();
        }
        Optional<MethodUnit> own = matcher.own(type, type);
        if (own.isPresent()) {
            return own.get().hasBody() ? Set.of(own.get().signature()) : Set.of();
        }
        boolean isInterface = unit.kind() == TypeUnit.Kind.INTERFACE;
        if (isInterface && !isStart) {
            return Set.of(); // インターフェースのインスタンスはないので、自分の default の上書きだけを数える
        }
        // 親のクラスをたどり、最初に見つかる本体のある実装（親から受け継いだ実装がインターフェースのメソッドを満たす場合を含む）
        List<String> chain = new ArrayList<>(List.of(type));
        if (!isInterface) {
            Set<String> seen = new HashSet<>(chain);
            Optional<String> parent = superclass(type);
            while (parent.isPresent() && seen.add(parent.get())) {
                // 親のクラスがメソッドの型を継承していなくても、子の型から見て同じメソッドならインターフェースのメソッドを満たす
                Optional<MethodUnit> inherited = matcher.own(parent.get(), type);
                if (inherited.isPresent()) {
                    // 抽象のメソッドで止まれば、この型は抽象で、実際に動くものはない
                    return inherited.get().hasBody() ? Set.of(inherited.get().signature()) : Set.of();
                }
                chain.add(parent.get());
                parent = superclass(parent.get());
            }
        }
        return defaults(chain, matcher);
    }

    /** 型の並び（自分と親のクラス）が実装するインターフェースの default メソッドのうち、いちばん具体的なもの。 */
    private Set<MethodSignature> defaults(List<String> chain, Matcher matcher) {
        Map<String, MethodSignature> found = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        for (String type : chain) {
            for (Supertype supertype : supertypes.getOrDefault(type, List.of())) {
                if (!supertype.isClass()) {
                    queue.addLast(supertype.fqcn());
                }
            }
            if (types.containsKey(type) && types.get(type).kind() == TypeUnit.Kind.INTERFACE) {
                queue.addLast(type);
            }
        }
        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            if (!seen.add(current) || !types.containsKey(current)) {
                continue;
            }
            matcher.own(current, current).filter(MethodUnit::hasBody).ifPresent(m -> found.put(current, m.signature()));
            for (Supertype supertype : supertypes.getOrDefault(current, List.of())) {
                queue.addLast(supertype.fqcn());
            }
        }
        // ほかの見つかった default のインターフェースの親にあたるものは、上書きされているので除く
        Set<MethodSignature> result = new TreeSet<>();
        for (Map.Entry<String, MethodSignature> entry : found.entrySet()) {
            boolean overridden = found.keySet().stream()
                    .anyMatch(other ->
                            !other.equals(entry.getKey()) && ancestors(other).contains(entry.getKey()));
            if (!overridden) {
                result.add(entry.getValue());
            }
        }
        return result;
    }

    private Set<String> ancestors(String type) {
        return allBindings(type).keySet();
    }

    /** 型が宣言した、method を上書きする（または method そのものの）メソッド。view は型引数の当てはめを見る型。 */
    private Optional<MethodUnit> own(String type, MethodSignature method, String view) {
        if (type.equals(method.declaringType())) {
            return Optional.ofNullable(methods.get(method));
        }
        for (MethodUnit candidate : methodsOf(type)) {
            if (overrides(candidate, type, method, view)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /**
     * candidate（型 type のメソッド）が method を上書きするか。
     *
     * @param candidate 子の型のメソッド
     * @param type candidate を宣言した型
     * @param method 親の型のメソッド
     * @param view type が method の型を継承していないとき、型引数の当てはめを見る型（type を親に持つ子の型）
     * @return 上書きするなら true
     */
    boolean overrides(MethodUnit candidate, String type, MethodSignature method, String view) {
        MethodSignature signature = candidate.signature();
        if (candidate.kind() != MethodUnit.Kind.METHOD
                || candidate.isStatic()
                || !signature.name().equals(method.name())
                || signature.parameterTypes().size() != method.parameterTypes().size()) {
            return false;
        }
        String declaring = method.declaringType();
        Map<String, Arg> binding = allBindings(type).get(declaring);
        if (binding == null) {
            binding = allBindings(view).get(declaring);
        }
        if (binding == null) {
            return false; // 親の型でない
        }
        CallableDeclaration<?> declaration = declarations.get(method);
        List<String> parameters = typeParameters.getOrDefault(declaring, List.of());
        Set<String> methodParameters = new HashSet<>();
        if (declaration != null) {
            for (TypeParameter parameter : declaration.getTypeParameters()) {
                methodParameters.add(parameter.getNameAsString());
            }
        }
        for (int i = 0; i < signature.parameterTypes().size(); i++) {
            String actual = signature.parameterTypes().get(i);
            Optional<String> variable = declaration == null
                    ? Optional.empty()
                    : typeVariableOf(declaration.getParameter(i), parameters, methodParameters);
            if (variable.isPresent()) {
                String[] parts = variable.get().split("\\[", 2);
                Arg arg = binding.getOrDefault(parts[0], Arg.UNKNOWN);
                if (arg.erased() == null) {
                    continue; // 型引数が分からなければ、どの型とも一致する
                }
                String expected = arg.erased() + (parts.length > 1 ? "[" + parts[1] : "");
                if (!expected.equals(actual)) {
                    return false;
                }
            } else if (!method.parameterTypes().get(i).equals(actual)) {
                return false;
            }
        }
        return true;
    }

    /** 引数の型が、宣言した型の型変数（とその配列）なら {@code T} や {@code T[]} を返す。 */
    private static Optional<String> typeVariableOf(Parameter parameter, List<String> parameters, Set<String> shadowed) {
        Type type = parameter.getType();
        StringBuilder dimensions = new StringBuilder();
        while (type instanceof ArrayType array) {
            dimensions.append("[]");
            type = array.getComponentType();
        }
        if (parameter.isVarArgs()) {
            dimensions.append("[]");
        }
        if (type instanceof ClassOrInterfaceType c
                && c.getScope().isEmpty()
                && parameters.contains(c.getNameAsString())
                && !shadowed.contains(c.getNameAsString())) {
            return Optional.of(c.getNameAsString() + dimensions);
        }
        return Optional.empty();
    }

    /**
     * 型から見た、すべての親の型の型変数への型引数の当てはめ（親の型の FQCN → 型変数 → 型引数）。自分自身は、自分の型変数をそのまま当てはめたものとして含む。
     *
     * @param type 型の FQCN
     * @return 当てはめ
     */
    Map<String, Map<String, Arg>> allBindings(String type) {
        Map<String, Map<String, Arg>> cached = bindings.get(type);
        if (cached != null) {
            return cached;
        }
        Map<String, Map<String, Arg>> result = new LinkedHashMap<>();
        Map<String, Arg> self = new HashMap<>();
        for (String parameter : typeParameters.getOrDefault(type, List.of())) {
            self.put(parameter, new Arg(null, parameter));
        }
        result.put(type, self);
        // 循環した継承（正しくないソース）で止まらないように、求めている途中の型を先に入れておく
        bindings.put(type, result);
        for (Supertype supertype : supertypes.getOrDefault(type, List.of())) {
            List<String> parameters = typeParameters.getOrDefault(supertype.fqcn(), List.of());
            Map<String, Arg> direct = new HashMap<>();
            if (parameters.size() == supertype.arguments().size()) {
                for (int i = 0; i < parameters.size(); i++) {
                    direct.put(parameters.get(i), supertype.arguments().get(i));
                }
            }
            result.putIfAbsent(supertype.fqcn(), direct);
            for (Map.Entry<String, Map<String, Arg>> ancestor :
                    allBindings(supertype.fqcn()).entrySet()) {
                if (ancestor.getKey().equals(supertype.fqcn()) || result.containsKey(ancestor.getKey())) {
                    continue;
                }
                Map<String, Arg> substituted = new HashMap<>();
                ancestor.getValue()
                        .forEach((name, arg) -> substituted.put(
                                name,
                                arg.typeVariable() == null
                                        ? arg
                                        : direct.getOrDefault(arg.typeVariable(), Arg.UNKNOWN)));
                result.put(ancestor.getKey(), substituted);
            }
        }
        return result;
    }
}
