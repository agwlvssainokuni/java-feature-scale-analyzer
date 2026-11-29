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

import com.github.javaparser.ast.AccessSpecifier;
import com.github.javaparser.resolution.MethodUsage;
import com.github.javaparser.resolution.TypeSolver;
import com.github.javaparser.resolution.declarations.ResolvedMethodDeclaration;
import com.github.javaparser.resolution.declarations.ResolvedReferenceTypeDeclaration;
import com.github.javaparser.resolution.logic.MethodResolutionCapability;
import com.github.javaparser.resolution.model.SymbolReference;
import com.github.javaparser.resolution.types.ResolvedVoidType;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 型 {@code org.lib.Broken} を、メソッド {@code call()} だけを持つ型として返す包み。そのメソッドの宣言は、宣言した型を求めると {@code IllegalStateException} を投げる（symbol-resolver-fix
 * FR1.4 のテスト。呼び出し先が決まった後で部品が失敗する場合を作る）。ほかの型の名前は内側の部品に任せる。
 */
final class BrokenTypeSolver implements TypeSolver {

    static final String NAME = "org.lib.Broken";

    private final TypeSolver inner;
    private TypeSolver parent;

    BrokenTypeSolver(TypeSolver inner) {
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
        if (name.equals(NAME)) {
            return SymbolReference.solved(brokenType());
        }
        return inner.tryToSolveType(name);
    }

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveTypeInModule(
            String qualifiedModuleName, String simpleTypeName) {
        return inner.tryToSolveTypeInModule(qualifiedModuleName, simpleTypeName);
    }

    private static ResolvedReferenceTypeDeclaration brokenType() {
        Object[] self = new Object[1];
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "getQualifiedName", "getId" -> NAME;
            case "getName", "getClassName" -> "Broken";
            case "getPackageName" -> "org.lib";
            case "isClass", "isType", "isReferenceType" -> true;
            case "asReferenceType", "asType", "asClass" -> proxy;
            case "toAst" -> Optional.empty();
            case "solveMethod" ->
                args[0].equals("call")
                        ? SymbolReference.solved(brokenMethod((ResolvedReferenceTypeDeclaration) self[0]))
                        : SymbolReference.unsolved();
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "BrokenType";
            default -> defaultValue(method.getReturnType());
        };
        ResolvedReferenceTypeDeclaration type = (ResolvedReferenceTypeDeclaration) Proxy.newProxyInstance(
                BrokenTypeSolver.class.getClassLoader(),
                new Class<?>[] {ResolvedReferenceTypeDeclaration.class, MethodResolutionCapability.class},
                handler);
        self[0] = type;
        return type;
    }

    private static ResolvedMethodDeclaration brokenMethod(ResolvedReferenceTypeDeclaration type) {
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "getName" -> "call";
            case "declaringType" -> throw new IllegalStateException("broken declaring type");
            case "toAst" -> Optional.empty();
            case "getReturnType" -> ResolvedVoidType.INSTANCE;
            case "accessSpecifier" -> AccessSpecifier.PUBLIC;
            case "getQualifiedName" -> NAME + ".call";
            case "getQualifiedSignature" -> NAME + ".call()";
            case "getSignature" -> "call()";
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "BrokenMethod of " + type;
            default -> defaultValue(method.getReturnType());
        };
        return (ResolvedMethodDeclaration) Proxy.newProxyInstance(
                BrokenTypeSolver.class.getClassLoader(), new Class<?>[] {ResolvedMethodDeclaration.class}, handler);
    }

    private static Object defaultValue(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == Optional.class) {
            return Optional.empty();
        }
        if (type == List.class || type == Collection.class) {
            return List.of();
        }
        if (type == Set.class) {
            return Set.of();
        }
        if (type == Map.class) {
            return Map.of();
        }
        if (type == MethodUsage.class) {
            throw new UnsupportedOperationException("method usage");
        }
        return null;
    }
}
