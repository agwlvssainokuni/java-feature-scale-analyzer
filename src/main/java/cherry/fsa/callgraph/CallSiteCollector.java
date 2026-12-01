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
import com.github.javaparser.Position;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.Node.TreeTraversal;
import com.github.javaparser.ast.body.AnnotationMemberDeclaration;
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.CompactConstructorDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumConstantDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import com.github.javaparser.ast.body.VariableDeclarator;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.MethodReferenceExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.stmt.BlockStmt;
import com.github.javaparser.ast.stmt.ExplicitConstructorInvocationStmt;
import com.github.javaparser.ast.stmt.Statement;
import com.github.javaparser.ast.stmt.TryStmt;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 構文木から呼び出しの式を集め、呼び出し元を決める（BR2.1・BR3.1〜BR3.5、NFR9.8）。
 *
 * <p>走査は再帰を使わず、JavaParser の {@link Node#walk(TreeTraversal, java.util.function.Consumer)}（内部は明示のスタックで回る）で行う（30,000 項の連結式で
 * 再帰の走査が {@link StackOverflowError} にならないようにするため）。構文解析の専用スレッドの上で呼ぶ。
 *
 * <ul>
 *   <li>ラムダ式・無名クラス・ローカルクラスの中は、それを囲むメソッドからの呼び出し（BR3.1）。
 *   <li>インスタンスのフィールドの初期化と初期化ブロックは、{@code this(...)} で渡さない各コンストラクタ（書かれていなければ合成の既定のコンストラクタ）からの呼び出し（BR3.3）。
 *   <li>static のフィールドの初期化・static の初期化ブロック・enum 定数は {@code X#<clinit>()} からの呼び出し（BR3.4）。
 *   <li>書かれていない {@code super()} は、親のクラスがソースにあれば、そのコンストラクタの宣言の位置からの呼び出し（BR3.5）。
 *   <li>try-with-resources の資源は、資源ごとに、暗黙の {@code close()} の呼び出し（位置は資源の宣言の節の始まり）。
 * </ul>
 */
final class CallSiteCollector {

    /** 呼び出しの式の種類。 */
    enum Kind {
        /** メソッドの呼び出し。 */
        METHOD_CALL,
        /** {@code new X(...)}。 */
        OBJECT_CREATION,
        /** {@code this(...)}・{@code super(...)}。 */
        EXPLICIT_CONSTRUCTOR,
        /** メソッド参照。 */
        METHOD_REFERENCE,
        /** enum 定数の作成（enum のコンストラクタの呼び出し）。 */
        ENUM_CONSTANT,
        /** 書かれていない {@code super()}（呼び出し先は決まっている）。 */
        IMPLICIT_SUPER,
        /**
         * try-with-resources の資源が暗黙に呼ぶ {@code close()}（資源ごとに1つ。節は資源の式。呼び出し先は資源の静的な型の、引数のない {@code close()}）。
         */
        IMPLICIT_CLOSE
    }

    /**
     * 集めた呼び出しの式。
     *
     * @param kind 種類
     * @param node 構文木の節
     * @param callers 呼び出し元（1つ以上。初期化はコンストラクタの数だけ）
     * @param ownerType 式を持つ名前のある型の FQCN（enum 定数の本体の中は、その本体の型）
     * @param relativePath ファイル
     * @param line 行
     * @param column 列（メソッドの呼び出しは名前の始まり。try-with-resources の資源は資源の宣言の節の始まり（修飾子・注釈を含む）。ほかは式の始まり）
     * @param callee 決まった呼び出し先（書かれていない {@code super()} だけ。ほかは null）
     */
    record Found(
            Kind kind,
            Node node,
            List<MethodSignature> callers,
            String ownerType,
            String relativePath,
            int line,
            int column,
            @Nullable MethodSignature callee) {

        Found {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(node, "node");
            callers = List.copyOf(callers);
            Objects.requireNonNull(ownerType, "ownerType");
            Objects.requireNonNull(relativePath, "relativePath");
        }

        /**
         * 呼び出し箇所の ID。
         *
         * @return {@code <relativePath>:<line>:<column>}
         */
        String callSiteId() {
            return CallSite.idOf(relativePath, line, column);
        }
    }

    private final ParsedSources parsed;
    private final TypeHierarchy hierarchy;
    private final SyntheticMethods synthetic;
    private final List<Found> found = new ArrayList<>();

    private CallSiteCollector(ParsedSources parsed, TypeHierarchy hierarchy, SyntheticMethods synthetic) {
        this.parsed = parsed;
        this.hierarchy = hierarchy;
        this.synthetic = synthetic;
    }

    /**
     * すべての型の呼び出しの式を集める。
     *
     * @param structure 構造の解析の結果
     * @param hierarchy 型の階層
     * @param synthetic 合成のメソッド
     * @return 呼び出しの式（ファイル・行・列の順）
     */
    static List<Found> collect(StructureResult structure, TypeHierarchy hierarchy, SyntheticMethods synthetic) {
        CallSiteCollector collector = new CallSiteCollector(structure.parsed(), hierarchy, synthetic);
        for (TypeUnit unit : structure.types()) {
            if (unit.kind() == TypeUnit.Kind.ENUM_CONSTANT_BODY) {
                continue; // enum の中で扱う
            }
            structure
                    .parsed()
                    .typeDeclaration(unit.fqcn())
                    .ifPresent(declaration -> collector.collectType(unit, declaration));
        }
        collector.found.sort(Comparator.comparing(Found::relativePath)
                .thenComparingInt(Found::line)
                .thenComparingInt(Found::column)
                .thenComparing(Found::kind));
        return List.copyOf(collector.found);
    }

    private void collectType(TypeUnit unit, TypeDeclaration<?> declaration) {
        String type = unit.fqcn();
        String path = unit.relativePath();
        boolean isInterface = declaration instanceof ClassOrInterfaceDeclaration c && c.isInterface();
        List<MethodSignature> instanceCallers = instanceCallers(type, declaration);
        List<MethodSignature> staticCallers =
                synthetic.staticInitializer(type).map(List::of).orElse(List.of());
        collectMembers(type, path, declaration.getMembers(), instanceCallers, staticCallers, isInterface);

        // 合成の既定のコンストラクタの、書かれていない super()（位置はクラスの宣言）
        if (declaration instanceof ClassOrInterfaceDeclaration c && !c.isInterface()) {
            synthetic
                    .defaultConstructor(type)
                    .ifPresent(constructor -> implicitSuper(type, path, declaration, constructor));
        }
        if (declaration instanceof EnumDeclaration enumeration) {
            for (EnumConstantDeclaration constant : enumeration.getEntries()) {
                Position at = constant.getBegin().orElse(Position.HOME);
                found.add(new Found(Kind.ENUM_CONSTANT, constant, staticCallers, type, path, at.line, at.column, null));
                for (Expression argument : constant.getArguments()) {
                    walk(argument, staticCallers, type, path);
                }
                String bodyType = type + "$" + constant.getNameAsString();
                // enum 定数の本体のフィールドの初期化は、定数を作る enum の static の初期化で動く
                collectMembers(bodyType, path, constant.getClassBody(), staticCallers, staticCallers, false);
            }
        }
    }

    private void collectMembers(
            String type,
            String path,
            List<BodyDeclaration<?>> members,
            List<MethodSignature> instanceCallers,
            List<MethodSignature> staticCallers,
            boolean isInterface) {
        for (BodyDeclaration<?> member : members) {
            switch (member) {
                case MethodDeclaration method ->
                    parsed.signatureOf(method)
                            .ifPresent(signature ->
                                    method.getBody().ifPresent(body -> walk(body, List.of(signature), type, path)));
                case ConstructorDeclaration constructor ->
                    parsed.signatureOf(constructor).ifPresent(signature -> {
                        walk(constructor.getBody(), List.of(signature), type, path);
                        if (!startsWithExplicitInvocation(constructor.getBody())) {
                            implicitSuper(type, path, constructor, signature);
                        }
                    });
                case CompactConstructorDeclaration compact ->
                    parsed.signatureOf(compact)
                            .ifPresent(signature -> walk(compact.getBody(), List.of(signature), type, path));
                case AnnotationMemberDeclaration element ->
                    parsed.signatureOf(element)
                            .ifPresent(signature -> element.getDefaultValue()
                                    .ifPresent(value -> walk(value, List.of(signature), type, path)));
                case FieldDeclaration field -> {
                    List<MethodSignature> callers = field.isStatic() || isInterface ? staticCallers : instanceCallers;
                    for (VariableDeclarator variable : field.getVariables()) {
                        variable.getInitializer().ifPresent(value -> walk(value, callers, type, path));
                    }
                }
                case InitializerDeclaration initializer ->
                    walk(initializer.getBody(), initializer.isStatic() ? staticCallers : instanceCallers, type, path);
                default -> {
                    // 入れ子の名前のある型は、その型として別に集める
                }
            }
        }
    }

    /** BR3.3：インスタンスの初期化を動かすコンストラクタ（this(...) で渡すものを除く。書かれていなければ合成の既定のコンストラクタ）。 */
    private List<MethodSignature> instanceCallers(String type, TypeDeclaration<?> declaration) {
        List<MethodSignature> callers = new ArrayList<>();
        for (BodyDeclaration<?> member : declaration.getMembers()) {
            if (member instanceof ConstructorDeclaration constructor && !startsWithThis(constructor.getBody())) {
                parsed.signatureOf(constructor).ifPresent(callers::add);
            } else if (member instanceof CompactConstructorDeclaration compact) {
                parsed.signatureOf(compact).ifPresent(callers::add);
            }
        }
        if (callers.isEmpty()) {
            synthetic.defaultConstructor(type).ifPresent(callers::add);
        }
        callers.sort(Comparator.naturalOrder());
        return callers;
    }

    private static boolean startsWithThis(BlockStmt body) {
        return firstStatement(body)
                .filter(s -> s instanceof ExplicitConstructorInvocationStmt e && e.isThis())
                .isPresent();
    }

    private static boolean startsWithExplicitInvocation(BlockStmt body) {
        return firstStatement(body)
                .filter(s -> s instanceof ExplicitConstructorInvocationStmt)
                .isPresent();
    }

    private static Optional<Statement> firstStatement(BlockStmt body) {
        return body.getStatements().getFirst();
    }

    /**
     * BR3.5：書かれていない super()。親のクラスがソースにあり、引数のないコンストラクタ（合成を含む）があれば記録する。親がソースにない（Object・依存 JAR
     * のクラス）、enum・record のときは記録しない（Q3）。
     */
    private void implicitSuper(String type, String path, Node declaration, MethodSignature constructor) {
        if (declaration instanceof ConstructorDeclaration c
                && c.getParentNode()
                        .filter(p -> !(p instanceof ClassOrInterfaceDeclaration))
                        .isPresent()) {
            return; // enum のコンストラクタ
        }
        Optional<String> parent = hierarchy.superclass(type);
        if (parent.isEmpty()) {
            return;
        }
        MethodSignature noArgs = new MethodSignature(parent.get(), MethodSignature.CONSTRUCTOR_NAME, List.of());
        Optional<MethodSignature> target = hierarchy
                .method(noArgs)
                .map(MethodUnit::signature)
                .or(() -> synthetic.defaultConstructor(parent.get()).filter(noArgs::equals));
        if (target.isEmpty()) {
            return;
        }
        Position at = declaration.getBegin().orElse(Position.HOME);
        found.add(new Found(
                Kind.IMPLICIT_SUPER, declaration, List.of(constructor), type, path, at.line, at.column, target.get()));
    }

    private void walk(Node root, List<MethodSignature> callers, String type, String path) {
        if (callers.isEmpty()) {
            return;
        }
        root.walk(TreeTraversal.PREORDER, node -> {
            if (node instanceof TryStmt tryStmt) {
                // try の本体の後（例外のときも）に、資源ごとに close() が暗黙に呼ばれる（閉じる順と catch・finally の有無は関係しない）
                for (Expression resource : tryStmt.getResources()) {
                    Position at = resource.getBegin().orElse(Position.HOME);
                    found.add(new Found(Kind.IMPLICIT_CLOSE, resource, callers, type, path, at.line, at.column, null));
                }
                return;
            }
            Kind kind = switch (node) {
                case MethodCallExpr call -> Kind.METHOD_CALL;
                case ObjectCreationExpr creation -> Kind.OBJECT_CREATION;
                case ExplicitConstructorInvocationStmt invocation -> Kind.EXPLICIT_CONSTRUCTOR;
                case MethodReferenceExpr reference -> Kind.METHOD_REFERENCE;
                default -> null;
            };
            if (kind == null) {
                return;
            }
            // メソッドの呼び出しは名前の位置（a.b().c() の b と c を別の箇所にする）
            Optional<Position> position =
                    node instanceof MethodCallExpr call ? call.getName().getBegin() : node.getBegin();
            Position at = position.or(node::getBegin).orElse(Position.HOME);
            found.add(new Found(kind, node, callers, type, path, at.line, at.column, null));
        });
    }
}
