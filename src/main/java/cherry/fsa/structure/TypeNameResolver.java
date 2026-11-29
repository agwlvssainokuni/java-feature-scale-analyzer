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

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.ImportDeclaration;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.CallableDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.nodeTypes.NodeWithTypeParameters;
import com.github.javaparser.ast.type.ArrayType;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.type.PrimitiveType;
import com.github.javaparser.ast.type.Type;
import com.github.javaparser.ast.type.TypeParameter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ソースに書かれた型の名前を、依存 JAR なしで、型引数を消した FQCN（入れ子は {@code $}）にする（BR6.2）。
 *
 * <p>基本型とその配列はそのまま、型変数は最初の上限（なければ {@code java.lang.Object}）。単純名は {@link #resolveSimpleName} の順で探し、決まらなければ書かれたままの名前を返す（呼び出し先の決定では、型の解決の部品の結果を先に使う）。
 */
final class TypeNameResolver {

    private final Set<String> sourceTypes;
    private final ConcurrentHashMap<String, Boolean> jdkClassCache = new ConcurrentHashMap<>();

    TypeNameResolver(Set<String> sourceTypes) {
        this.sourceTypes = Set.copyOf(sourceTypes);
    }

    /**
     * ソースの中の型かどうか。
     *
     * @param fqcn FQCN（{@code $} 区切り）
     * @return ソースの中の型なら true
     */
    boolean isSourceType(String fqcn) {
        return sourceTypes.contains(fqcn);
    }

    /** 型を、型引数を消した FQCN にする。 */
    String resolveType(Node context, Type type) {
        if (type instanceof PrimitiveType primitive) {
            return primitive.asString();
        }
        if (type instanceof ArrayType array) {
            return resolveType(context, array.getComponentType()) + "[]";
        }
        if (type instanceof ClassOrInterfaceType classType) {
            String written = classType.getNameWithScope();
            Optional<String> bound = typeParameterErasure(context, written);
            if (bound.isPresent()) {
                return bound.get();
            }
            return resolveName(context, written).orElse(written);
        }
        return type.asString();
    }

    /**
     * 書かれた名前（{@code Outer.Inner} や {@code java.util.List}）を FQCN にする。
     *
     * @return ソースか JDK に見つかれば FQCN。見つからなければ空
     */
    Optional<String> resolveName(Node context, String written) {
        List<String> segments = List.of(written.split("\\."));
        String first = segments.getFirst();
        Optional<String> base = resolveSimpleName(context, first);
        if (base.isPresent()) {
            // 限定名（Map.Entry）：先頭の名前を解決し、残りを $ でつないだ入れ子の型にする
            StringBuilder name = new StringBuilder(base.get());
            for (String segment : segments.subList(1, segments.size())) {
                name.append('$').append(segment);
            }
            return Optional.of(name.toString());
        }
        if (segments.size() > 1) {
            // 完全修飾名：ソースか JDK の入れ子の型なら $ 区切りにし、そうでなければ書かれたとおり
            return Optional.of(
                    toSourceForm(written).or(() -> toJdkForm(written)).orElse(written));
        }
        return Optional.empty();
    }

    /**
     * 単純名を BR6.2 の順で解決する：(1) 型変数は {@link #resolveType} が先に扱う、(2) 同じファイルの中の型（入れ子を含む）、(3) 単一の型の
     * import、(4) 同じパッケージのソースの中の型、(5) {@code java.lang} の型、(6) オンデマンドの import のうち、そのパッケージのソースの中の型、(7)
     * オンデマンドの import が1つだけならそのパッケージ。
     *
     * <p>(7) は推測なので、型の名前の慣例（大文字で始まる）に従う名前だけに当てはめる（変数の名前や、完全修飾名の先頭のパッケージ名を型にしない）。
     */
    private Optional<String> resolveSimpleName(Node context, String simple) {
        // (2) 囲む型とその入れ子の型（内側から）
        for (String enclosing : enclosingTypeNames(context)) {
            String candidate = enclosing + "$" + simple;
            if (sourceTypes.contains(candidate)) {
                return Optional.of(candidate);
            }
            if (enclosing.endsWith("$" + simple) || enclosing.equals(simple) || enclosing.endsWith("." + simple)) {
                return Optional.of(enclosing);
            }
        }
        Optional<CompilationUnit> unit = context.findCompilationUnit();
        String packageName = unit.flatMap(CompilationUnit::getPackageDeclaration)
                .map(p -> p.getNameAsString())
                .orElse("");
        List<ImportDeclaration> imports = unit.map(u -> (List<ImportDeclaration>) new ArrayList<>(u.getImports()))
                .orElse(List.of());
        // (2) 同じファイルの最上位の型
        if (unit.isPresent()) {
            for (TypeDeclaration<?> type : unit.get().getTypes()) {
                if (type.getNameAsString().equals(simple)) {
                    return Optional.of(qualify(packageName, simple));
                }
            }
        }
        // (3) 単一の型の import
        for (ImportDeclaration imp : imports) {
            if (!imp.isAsterisk()
                    && !imp.isStatic()
                    && imp.getName().getIdentifier().equals(simple)) {
                String name = imp.getNameAsString();
                return Optional.of(toSourceForm(name).or(() -> toJdkForm(name)).orElse(name));
            }
        }
        // (4) 同じパッケージのソースの中の型
        String samePackage = qualify(packageName, simple);
        if (sourceTypes.contains(samePackage)) {
            return Optional.of(samePackage);
        }
        // (5) java.lang の型（実行している JDK にあるもの）
        String javaLang = "java.lang." + simple;
        if (isJdkClass(javaLang)) {
            return Optional.of(javaLang);
        }
        // (6) オンデマンドの import のうち、そのパッケージのソースの中の型
        List<ImportDeclaration> onDemand = imports.stream()
                .filter(imp -> imp.isAsterisk() && !imp.isStatic())
                .toList();
        for (ImportDeclaration imp : onDemand) {
            Optional<String> source = toSourceForm(imp.getNameAsString() + "." + simple);
            if (source.isPresent()) {
                return source;
            }
        }
        // (7) オンデマンドの import が1つだけならそのパッケージ
        if (onDemand.size() == 1 && !simple.isEmpty() && Character.isUpperCase(simple.charAt(0))) {
            String candidate = onDemand.getFirst().getNameAsString() + "." + simple;
            return Optional.of(toJdkForm(candidate).orElse(candidate));
        }
        return Optional.empty();
    }

    /** ドット区切りの名前を、JDK の型の形（入れ子は {@code $}）にする。 */
    private Optional<String> toJdkForm(String dotted) {
        String candidate = dotted;
        int dot = candidate.length();
        while (true) {
            if (isJdkClass(candidate)) {
                return Optional.of(candidate);
            }
            dot = candidate.lastIndexOf('.', dot - 1);
            if (dot <= 0) {
                return Optional.empty();
            }
            candidate = candidate.substring(0, dot) + "$" + candidate.substring(dot + 1);
        }
    }

    /** 囲む型の FQCN（内側から外側へ）。 */
    List<String> enclosingTypeNames(Node context) {
        List<String> names = new ArrayList<>();
        Node node = context;
        while (node != null) {
            if (node instanceof TypeDeclaration<?> type) {
                names.add(fqcnOf(type));
            }
            node = node.getParentNode().orElse(null);
        }
        return names;
    }

    /** 型の宣言の FQCN（入れ子は {@code $}）。ローカルクラス・無名クラスの中は、名前のある外側の型の入れ子として扱う。 */
    static String fqcnOf(TypeDeclaration<?> type) {
        List<String> names = new ArrayList<>();
        Node node = type;
        while (node != null) {
            if (node instanceof TypeDeclaration<?> t) {
                names.addFirst(t.getNameAsString());
            }
            node = node.getParentNode().orElse(null);
        }
        String packageName = type.findCompilationUnit()
                .flatMap(CompilationUnit::getPackageDeclaration)
                .map(p -> p.getNameAsString())
                .orElse("");
        return qualify(packageName, String.join("$", names));
    }

    private Optional<String> typeParameterErasure(Node context, String written) {
        if (written.contains(".")) {
            return Optional.empty();
        }
        Node node = context;
        while (node != null) {
            if (node instanceof CallableDeclaration<?> || node instanceof TypeDeclaration<?>) {
                if (node instanceof NodeWithTypeParameters<?> withParams) {
                    for (TypeParameter parameter : withParams.getTypeParameters()) {
                        if (parameter.getNameAsString().equals(written)) {
                            return Optional.of(
                                    parameter.getTypeBound().isEmpty()
                                            ? "java.lang.Object"
                                            : resolveType(
                                                    node,
                                                    parameter
                                                            .getTypeBound()
                                                            .getFirst()
                                                            .orElseThrow()));
                        }
                    }
                }
            }
            node = node.getParentNode().orElse(null);
        }
        return Optional.empty();
    }

    /** ドット区切りの名前を、ソースの中の型の形（入れ子は {@code $}）にする。 */
    private Optional<String> toSourceForm(String dotted) {
        if (sourceTypes.contains(dotted)) {
            return Optional.of(dotted);
        }
        String candidate = dotted;
        int dot = candidate.lastIndexOf('.');
        while (dot > 0) {
            candidate = candidate.substring(0, dot) + "$" + candidate.substring(dot + 1);
            if (sourceTypes.contains(candidate)) {
                return Optional.of(candidate);
            }
            dot = candidate.lastIndexOf('.', dot - 1);
        }
        return Optional.empty();
    }

    private boolean isJdkClass(String name) {
        return jdkClassCache.computeIfAbsent(name, n -> {
            try {
                Class.forName(n, false, ClassLoader.getPlatformClassLoader());
                return true;
            } catch (ClassNotFoundException | LinkageError e) {
                return false;
            }
        });
    }

    private static String qualify(String packageName, String name) {
        return packageName.isEmpty() ? name : packageName + "." + name;
    }
}
