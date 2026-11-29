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
import com.github.javaparser.ast.body.BodyDeclaration;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.InitializerDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.TypeDeclaration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * ソースに書かれていない既定のコンストラクタと、static の初期化を、合成のメソッドとして決める（BR3.4）。
 *
 * <p>既定のコンストラクタ：コンストラクタが1つも書かれていないクラスと enum に {@code X#<init>()}、正準コンストラクタが書かれていない record に {@code
 * X#<init>(成分の型)} を置く。static の初期化：static のフィールドの初期化・static の初期化ブロック・enum 定数を持つ型に {@code X#<clinit>()} を置く。合成のメソッドは行を持たない。
 */
final class SyntheticMethods {

    /** static の初期化の名前。 */
    static final String CLINIT = "<clinit>";

    private final Map<String, MethodSignature> defaultConstructors = new TreeMap<>();
    private final Map<String, MethodSignature> initializers = new TreeMap<>();

    private SyntheticMethods() {}

    /**
     * 構造の解析の結果から決める。構文木を読むので、構文解析の専用スレッドの上で呼ぶ。
     *
     * @param structure 構造の解析の結果
     * @param hierarchy 型の階層（型のメソッド）
     * @return 合成のメソッド
     */
    static SyntheticMethods of(StructureResult structure, TypeHierarchy hierarchy) {
        SyntheticMethods synthetic = new SyntheticMethods();
        ParsedSources parsed = structure.parsed();
        for (TypeUnit unit : structure.types()) {
            Optional<TypeDeclaration<?>> found = parsed.typeDeclaration(unit.fqcn());
            if (unit.kind() == TypeUnit.Kind.ENUM_CONSTANT_BODY || found.isEmpty()) {
                continue;
            }
            TypeDeclaration<?> declaration = found.get();
            List<MethodUnit> constructors = hierarchy.methodsOf(unit.fqcn()).stream()
                    .filter(m ->
                            m.kind() == MethodUnit.Kind.CONSTRUCTOR || m.kind() == MethodUnit.Kind.COMPACT_CONSTRUCTOR)
                    .toList();
            boolean isClass = declaration instanceof ClassOrInterfaceDeclaration c && !c.isInterface();
            if ((isClass || declaration instanceof EnumDeclaration) && constructors.isEmpty()) {
                synthetic.defaultConstructors.put(
                        unit.fqcn(), new MethodSignature(unit.fqcn(), MethodSignature.CONSTRUCTOR_NAME, List.of()));
            } else if (declaration instanceof RecordDeclaration record) {
                List<String> components = new ArrayList<>();
                for (Parameter component : record.getParameters()) {
                    String type = parsed.resolveType(component, component.getType());
                    components.add(component.isVarArgs() ? type + "[]" : type);
                }
                MethodSignature canonical =
                        new MethodSignature(unit.fqcn(), MethodSignature.CONSTRUCTOR_NAME, components);
                if (constructors.stream().noneMatch(m -> m.signature().equals(canonical))) {
                    synthetic.defaultConstructors.put(unit.fqcn(), canonical);
                }
            }
            if (hasStaticInitialization(declaration)) {
                synthetic.initializers.put(unit.fqcn(), new MethodSignature(unit.fqcn(), CLINIT, List.of()));
            }
        }
        return synthetic;
    }

    private static boolean hasStaticInitialization(TypeDeclaration<?> declaration) {
        if (declaration instanceof EnumDeclaration enumeration
                && !enumeration.getEntries().isEmpty()) {
            return true;
        }
        boolean isInterface = declaration instanceof ClassOrInterfaceDeclaration c && c.isInterface();
        for (BodyDeclaration<?> member : declaration.getMembers()) {
            if (member instanceof InitializerDeclaration initializer && initializer.isStatic()) {
                return true;
            }
            if (member instanceof FieldDeclaration field
                    && (field.isStatic() || isInterface)
                    && field.getVariables().stream()
                            .anyMatch(v -> v.getInitializer().isPresent())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 型の既定のコンストラクタ（書かれていないもの）。
     *
     * @param type 型の FQCN
     * @return 合成のコンストラクタ
     */
    Optional<MethodSignature> defaultConstructor(String type) {
        return Optional.ofNullable(defaultConstructors.get(type));
    }

    /**
     * 型の static の初期化。
     *
     * @param type 型の FQCN
     * @return {@code X#<clinit>()}
     */
    Optional<MethodSignature> staticInitializer(String type) {
        return Optional.ofNullable(initializers.get(type));
    }

    /**
     * 合成のメソッドかどうか。
     *
     * @param signature シグネチャ
     * @return 合成なら true
     */
    boolean contains(MethodSignature signature) {
        return signature.equals(defaultConstructors.get(signature.declaringType()))
                || signature.equals(initializers.get(signature.declaringType()));
    }

    /**
     * すべての合成のメソッド（シグネチャの辞書順）。
     *
     * @return 合成のメソッドの並び
     */
    List<MethodSignature> all() {
        TreeSet<MethodSignature> all = new TreeSet<>(defaultConstructors.values());
        all.addAll(initializers.values());
        return List.copyOf(all);
    }
}
