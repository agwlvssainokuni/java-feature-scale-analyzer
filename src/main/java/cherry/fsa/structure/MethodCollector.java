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

import cherry.fsa.core.MethodSignature;
import com.github.javaparser.Position;
import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.AnnotationMemberDeclaration;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 1つのファイルから、メソッドとして扱う宣言を集める（BR2.1・BR2.2・BR6.1）。
 *
 * <p>最上位の型と名前付きの入れ子の型（メンバー）の、通常のメソッド（本体のないもの・インターフェースの default / static / private を含む）・コンストラクタ・record のコンパクトコンストラクタ・アノテーション型の要素と、enum 定数の本体の中のメソッドを集める。メソッドの中のラムダ式・無名クラス・ローカルクラスは型のメンバーに現れないので集めず、囲むメソッドの範囲の行になる。フィールドの初期化と初期化ブロックの中の無名クラスも集めず、メソッド外の行になる。
 */
final class MethodCollector {

    /**
     * メソッドとして扱う宣言。
     *
     * @param declaration 構文木の宣言（MethodDeclaration・ConstructorDeclaration・CompactConstructorDeclaration・AnnotationMemberDeclaration）
     * @param owner 宣言を持つ型（enum 定数の本体の中なら、その enum 定数）
     * @param declaringType 宣言した型の FQCN（enum 定数の本体は {@code enum の FQCN $ 定数名}）
     * @param signature 正規形のシグネチャ（一意化の前）
     * @param kind 宣言の種類
     * @param hasBody 本体があるか
     * @param isStatic static か
     * @param startLine 構文上の範囲の最初の行
     * @param startColumn 最初の行の中の列
     * @param endLine 構文上の範囲の最後の行
     */
    record Declared(
            BodyDeclaration<?> declaration,
            Node owner,
            String declaringType,
            MethodSignature signature,
            MethodUnit.Kind kind,
            boolean hasBody,
            boolean isStatic,
            int startLine,
            int startColumn,
            int endLine) {

        Declared {
            Objects.requireNonNull(declaration, "declaration");
            Objects.requireNonNull(owner, "owner");
            Objects.requireNonNull(declaringType, "declaringType");
            Objects.requireNonNull(signature, "signature");
            Objects.requireNonNull(kind, "kind");
        }
    }

    private final TypeNameResolver resolver;
    private final List<Declared> result = new ArrayList<>();

    private MethodCollector(TypeNameResolver resolver) {
        this.resolver = resolver;
    }

    /**
     * ファイルの中のメソッドとして扱う宣言を、出てくる順に集める。
     *
     * @param unit 構文木
     * @param resolver 型の名前の解決
     * @return 宣言の並び
     */
    static List<Declared> collect(CompilationUnit unit, TypeNameResolver resolver) {
        MethodCollector collector = new MethodCollector(resolver);
        for (TypeDeclaration<?> type : unit.getTypes()) {
            collector.collectType(type);
        }
        return List.copyOf(collector.result);
    }

    private void collectType(TypeDeclaration<?> type) {
        String fqcn = TypeNameResolver.fqcnOf(type);
        collectMembers(type, type.getMembers(), fqcn);
        if (type instanceof EnumDeclaration enumeration) {
            for (EnumConstantDeclaration constant : enumeration.getEntries()) {
                if (!constant.getClassBody().isEmpty()) {
                    // BR6.1：enum 定数の本体の中のメソッドの宣言した型は「enum の FQCN $ 定数名」
                    collectMembers(constant, constant.getClassBody(), constantBodyName(fqcn, constant));
                }
            }
        }
    }

    /**
     * enum 定数の本体の型の名前。
     *
     * @param enumFqcn enum の FQCN
     * @param constant enum 定数
     * @return {@code enum の FQCN $ 定数名}
     */
    static String constantBodyName(String enumFqcn, EnumConstantDeclaration constant) {
        return enumFqcn + "$" + constant.getNameAsString();
    }

    private void collectMembers(Node owner, NodeList<BodyDeclaration<?>> members, String declaringType) {
        for (BodyDeclaration<?> member : members) {
            if (member instanceof MethodDeclaration method) {
                add(
                        owner,
                        member,
                        declaringType,
                        method.getNameAsString(),
                        parameterTypes(method.getParameters()),
                        MethodUnit.Kind.METHOD,
                        method.getBody().isPresent(),
                        method.isStatic());
            } else if (member instanceof ConstructorDeclaration constructor) {
                add(
                        owner,
                        member,
                        declaringType,
                        MethodSignature.CONSTRUCTOR_NAME,
                        parameterTypes(constructor.getParameters()),
                        MethodUnit.Kind.CONSTRUCTOR,
                        true,
                        false);
            } else if (member instanceof CompactConstructorDeclaration) {
                // BR6.1：コンパクトコンストラクタの引数の型は record の成分の型
                NodeList<Parameter> components =
                        owner instanceof RecordDeclaration record ? record.getParameters() : new NodeList<>();
                add(
                        owner,
                        member,
                        declaringType,
                        MethodSignature.CONSTRUCTOR_NAME,
                        parameterTypes(components),
                        MethodUnit.Kind.COMPACT_CONSTRUCTOR,
                        true,
                        false);
            } else if (member instanceof AnnotationMemberDeclaration element) {
                add(
                        owner,
                        member,
                        declaringType,
                        element.getNameAsString(),
                        List.of(),
                        MethodUnit.Kind.ANNOTATION_ELEMENT,
                        false,
                        false);
            } else if (member instanceof TypeDeclaration<?> nested) {
                collectType(nested);
            }
        }
    }

    private List<String> parameterTypes(NodeList<Parameter> parameters) {
        List<String> types = new ArrayList<>();
        for (Parameter parameter : parameters) {
            String type = resolver.resolveType(parameter, parameter.getType());
            // 可変長引数は配列（末尾に []）
            types.add(parameter.isVarArgs() ? type + "[]" : type);
        }
        return types;
    }

    private void add(
            Node owner,
            BodyDeclaration<?> declaration,
            String declaringType,
            String name,
            List<String> parameterTypes,
            MethodUnit.Kind kind,
            boolean hasBody,
            boolean isStatic) {
        // BR2.2：範囲はアノテーション・修飾子・型引数・宣言の最初の行から、閉じ括弧か ; の行まで（Javadoc は含まない）
        Position begin = declaration.getBegin().orElseThrow();
        Position end = declaration.getEnd().orElseThrow();
        result.add(new Declared(
                declaration,
                owner,
                declaringType,
                new MethodSignature(declaringType, name, parameterTypes),
                kind,
                hasBody,
                isStatic,
                begin.line,
                begin.column,
                end.line));
    }
}
