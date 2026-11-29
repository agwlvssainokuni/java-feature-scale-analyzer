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

import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedConstructorDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.model.SymbolReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * ソースの型 {@link #NAME} を、コンストラクタの宣言の位置（{@code toAst()}）を持たない型として返す包み（record-ctor-edges FR4.8 のテスト）。
 *
 * <p>型そのものの宣言の位置は本物のまま（ソースの型として見える）で、{@code getConstructors()} が返すコンストラクタだけが {@code toAst()} に空を返す。ソースの型のコンストラクタに解決されたのに、ソースのシグネチャに結び付けられない場合を作る。ほかの型の名前は内側の部品に任せる。
 */
final class UnmappedConstructorTypeSolver implements TypeSolver {

    static final String NAME = "q.Target";

    private final TypeSolver inner;
    private final Map<ResolvedReferenceTypeDeclaration, ResolvedReferenceTypeDeclaration> wrapped = new HashMap<>();
    private TypeSolver parent;

    UnmappedConstructorTypeSolver(TypeSolver inner) {
        this.inner = inner;
    }

    @Override
    public TypeSolver getParent() {
        return parent;
    }

    @Override
    public void setParent(TypeSolver parent) {
        this.parent = parent;
        inner.setParent(this);
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveType(String name) {
        SymbolReference<ResolvedReferenceTypeDeclaration> reference = inner.tryToSolveType(name);
        if (!name.equals(NAME) || !reference.isSolved()) {
            return reference;
        }
        ResolvedReferenceTypeDeclaration type = reference.getCorrespondingDeclaration();
        return SymbolReference.solved(wrapped.computeIfAbsent(type, UnmappedConstructorTypeSolver::withoutAst));
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        return inner.tryToSolveTypeInModule(qualifiedModuleName, simpleTypeName);
    }

    /** 型の包み：コンストラクタだけを、宣言の位置を持たないものに差し替える。 */
    private static ResolvedReferenceTypeDeclaration withoutAst(ResolvedReferenceTypeDeclaration type) {
        Set<Object> self = identitySet();
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "getConstructors" -> {
                List<ResolvedConstructorDeclaration> constructors = new ArrayList<>();
                for (ResolvedConstructorDeclaration constructor : type.getConstructors()) {
                    constructors.add(constructorWithoutAst(constructor, (ResolvedReferenceTypeDeclaration) proxy));
                }
                yield constructors;
            }
            case "asReferenceType", "asType", "asClass" -> proxy;
            case "equals" -> self.contains(args[0]);
            case "hashCode" -> System.identityHashCode(proxy);
            default -> delegate(type, method, args);
        };
        ResolvedReferenceTypeDeclaration proxy = (ResolvedReferenceTypeDeclaration) Proxy.newProxyInstance(
                UnmappedConstructorTypeSolver.class.getClassLoader(), interfacesOf(type.getClass()), handler);
        self.add(proxy);
        return proxy;
    }

    /** 同じものかを参照で比べる集合（包みの equals に使う）。 */
    private static Set<Object> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    private static ResolvedConstructorDeclaration constructorWithoutAst(
            ResolvedConstructorDeclaration constructor, ResolvedReferenceTypeDeclaration declaringType) {
        Set<Object> self = identitySet();
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "toAst" -> Optional.empty();
            case "declaringType" -> declaringType;
            case "asConstructor" -> proxy;
            case "equals" -> self.contains(args[0]);
            case "hashCode" -> System.identityHashCode(proxy);
            default -> delegate(constructor, method, args);
        };
        ResolvedConstructorDeclaration proxy = (ResolvedConstructorDeclaration) Proxy.newProxyInstance(
                UnmappedConstructorTypeSolver.class.getClassLoader(), interfacesOf(constructor.getClass()), handler);
        self.add(proxy);
        return proxy;
    }

    private static Object delegate(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /** クラスとその親のクラスが実装するインターフェース（公開のものだけ）。 */
    private static Class<?>[] interfacesOf(Class<?> type) {
        Set<Class<?>> interfaces = new LinkedHashSet<>();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                if (java.lang.reflect.Modifier.isPublic(i.getModifiers())) {
                    interfaces.add(i);
                }
            }
        }
        return interfaces.toArray(Class<?>[]::new);
    }
}
