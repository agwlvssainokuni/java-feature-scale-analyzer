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
package cherry.fsa;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 部品の境界とネットワークの禁止（NFR5.1・NFR8.1〜NFR8.3、scalability-design.md 3、security-design.md 1）。
 */
class ArchitectureRulesTest {

    private static final String ROOT = "cherry.fsa";

    /**
     * 部品のパッケージごとに、参照してよいほかの部品（scalability-design.md 2 の依存の向き）。
     *
     * <p>components.md の向き（StructureAnalyzer → LineClassifier、CallGraphBuilder → StructureAnalyzer、ReachabilityAnalyzer →
     * CallGraphBuilder、ReportWriter → Messages、Messages 以外 → CoreModel）に加え、契約 C2〜C5 のインターフェースの引数と結果の型が要る向き
     * （LineClassifier と StructureAnalyzer が受け取る SourceFile、ReachabilityAnalyzer が受け取る StructureResult と FeatureDefinition、
     * ReportModel が持つ AllocationResult）を認める。cli と app は全部品を参照してよい。
     */
    private static final Map<String, Set<String>> ALLOWED = allowed();

    private static Map<String, Set<String>> allowed() {
        Map<String, Set<String>> map = new LinkedHashMap<>();
        map.put("core", Set.of());
        map.put("allocation", Set.of("core"));
        map.put("scan", Set.of("core"));
        map.put("linecount", Set.of("core", "scan"));
        map.put("structure", Set.of("core", "scan", "linecount"));
        map.put("callgraph", Set.of("core", "structure"));
        map.put("definition", Set.of("core"));
        map.put("reach", Set.of("core", "callgraph", "structure", "definition"));
        // RunStore は契約 C5 の writeIntermediate(Run, ScanResult, StructureResult, CallGraph, ReachResult,
        // List<FeatureDefinition>, List<PlatformRuleInput>, List<Diagnostic>)
        // の引数の型を読むため、scan・structure・callgraph・reach・
        // definition に依存する（logical-components.md の依存の向き）。enum-ctor-cleanup FR5：C5 の writeIntermediate は 8 引数の形だけになった
        // （基盤コード定義のない 7 引数の形は src/main からもテストからも呼ばれていなかったため消した）
        map.put("run", Set.of("core", "scan", "structure", "callgraph", "reach", "definition"));
        map.put("messages", Set.of());
        map.put("report", Set.of("core", "allocation", "messages"));
        // EntrypointSuggester は StructureResult（とそれが参照する SourceFile）と CoreModel だけを使う（ADR-006、NFR8）
        map.put("suggest", Set.of("core", "structure", "scan"));
        return map;
    }

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages(ROOT);
    }

    /**
     * インターフェース・record・enum・例外のほかに、公開してよいクラス。構文木を包む ParsedSources と、logical-components.md で「公開」とした入力の読み込みの部品
     * （core の InputText・DisplayText・Glob、definition の SafeDocuments）。
     */
    private static final Set<String> PUBLIC_NON_CONTRACT_CLASSES = Set.of(
            ROOT + ".structure.ParsedSources",
            ROOT + ".core.InputText",
            ROOT + ".core.DisplayText",
            ROOT + ".core.Glob",
            ROOT + ".definition.SafeDocuments",
            // エントリポイント定義の digest（analyze の RunStore と report の Cli が使う。logical-components.md）
            ROOT + ".run.EntrypointDigest");

    @Test
    void componentsExposeOnlyContractTypes() {
        // 部品の外に見せるのは、インターフェース・record・enum・例外（と PUBLIC_NON_CONTRACT_CLASSES）だけ。実装は package-private
        ArchCondition<JavaClass> contractType = new ArchCondition<>("be an interface, record, enum or exception") {
            @Override
            public void check(JavaClass item, ConditionEvents events) {
                boolean ok = item.isInterface()
                        || item.isRecord()
                        || item.isEnum()
                        || item.isAssignableTo(RuntimeException.class)
                        || PUBLIC_NON_CONTRACT_CLASSES.contains(item.getName());
                events.add(new SimpleConditionEvent(item, ok, item.getName() + " is public but not a contract type"));
            }
        };
        classes()
                .that()
                .resideInAnyPackage(packages(ALLOWED.keySet()))
                .and()
                .haveModifier(JavaModifier.PUBLIC)
                .and()
                .areTopLevelClasses()
                .should(contractType)
                .check(classes);
    }

    @Test
    void onlyCliAndAppDependOnSpring() {
        noClasses()
                .that()
                .resideInAPackage(ROOT + "..")
                .and()
                .resideOutsideOfPackages(ROOT + ".cli..", ROOT + ".app..")
                .should()
                .dependOnClassesThat()
                .resideInAnyPackage("org.springframework..", "picocli..")
                .check(classes);
    }

    /**
     * main のクラスがあるパッケージはすべて {@code @NullMarked}（package-info.java）を付ける。NullAway は {@code OnlyNullMarked} で
     * 動くので、付け忘れたパッケージは何も言われずに検査の外になる。それを防ぐ（JSpecify と NullAway の組み込み、Code Generation のレビュー R-01）。
     */
    @Test
    void everyMainPackageIsNullMarked() {
        Set<String> packages = classes.stream()
                .map(JavaClass::getPackageName)
                .collect(Collectors.toCollection(java.util.TreeSet::new));
        List<String> unmarked = packages.stream()
                .filter(name -> !classes.getPackage(name).isAnnotatedWith("org.jspecify.annotations.NullMarked"))
                .toList();
        org.assertj.core.api.Assertions.assertThat(packages).as("main のパッケージ").isNotEmpty();
        org.assertj.core.api.Assertions.assertThat(unmarked)
                .as("@NullMarked の package-info.java がないパッケージ")
                .isEmpty();
    }

    @Test
    void coreAndAllocationArePureJava() {
        classes()
                .that()
                .resideInAnyPackage(ROOT + ".core..", ROOT + ".allocation..")
                .should()
                .onlyDependOnClassesThat()
                .resideInAnyPackage("java..", "org.jspecify.annotations..", ROOT + ".core..", ROOT + ".allocation..")
                .check(classes);
    }

    @Test
    void componentsFollowTheDependencyDirections() {
        Set<String> all = ALLOWED.keySet();
        for (Map.Entry<String, Set<String>> entry : ALLOWED.entrySet()) {
            Set<String> forbidden = all.stream()
                    .filter(p -> !p.equals(entry.getKey()) && !entry.getValue().contains(p))
                    .collect(Collectors.toSet());
            forbidden = new java.util.HashSet<>(forbidden);
            forbidden.add("cli");
            forbidden.add("app");
            noClasses()
                    .that()
                    .resideInAPackage(ROOT + "." + entry.getKey() + "..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(packages(forbidden))
                    .because("components.md の依存の向き（" + entry.getKey() + " → " + entry.getValue() + "）")
                    .check(classes);
        }
    }

    @Test
    void componentsAreFreeOfCycles() {
        slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(classes);
    }

    @Test
    void noNetworkApis() {
        DescribedPredicate<JavaClass> network = new DescribedPredicate<>("a network API") {
            private final Set<String> types = Set.of(
                    "java.net.Socket",
                    "java.net.ServerSocket",
                    "java.net.DatagramSocket",
                    "java.net.MulticastSocket",
                    "java.net.URL",
                    "java.net.URLConnection",
                    "java.net.HttpURLConnection",
                    "java.net.JarURLConnection",
                    "java.net.InetAddress",
                    "java.net.InetSocketAddress",
                    "java.net.SocketAddress",
                    "java.nio.channels.SocketChannel",
                    "java.nio.channels.ServerSocketChannel",
                    "java.nio.channels.DatagramChannel",
                    "java.nio.channels.AsynchronousSocketChannel",
                    "java.nio.channels.AsynchronousServerSocketChannel");
            private final List<String> packages = List.of("java.net.http", "java.rmi", "javax.naming", "javax.net");

            @Override
            public boolean test(JavaClass input) {
                String name = input.getName();
                return types.contains(name)
                        || packages.stream().anyMatch(p -> name.equals(p) || name.startsWith(p + "."));
            }
        };
        noClasses()
                .that()
                .resideInAPackage(ROOT + "..")
                .should()
                .dependOnClassesThat(network)
                .because("実行中にネットワークへ接続しない（NFR5.1、project.md の Forbidden）")
                .check(classes);
    }

    @Test
    void analysedCodeIsNeverLoadedOrRun() {
        // NFR5.1・NFR5.3（security-design.md 1）：依存 JAR はクラスファイルのバイト列として読むだけで、クラスローダーに読み込まない。
        // Guava のネットワークまわりと URL を読む部品を使わない。
        // 構文木に SymbolResolver を付けることの決まりは onlyTypeResolutionAttachesASymbolResolver（symbol-resolver-fix で
        // 「inject しない」から「TypeResolution だけが付けて外す」に改めた）
        noClasses()
                .that()
                .resideInAPackage(ROOT + "..")
                .should()
                .dependOnClassesThat()
                .haveFullyQualifiedName("java.net.URLClassLoader")
                .orShould()
                .dependOnClassesThat()
                .haveFullyQualifiedName(
                        "com.github.javaparser.symbolsolver.resolution.typesolvers.ClassLoaderTypeSolver")
                .orShould()
                .dependOnClassesThat()
                .resideInAPackage("com.google.common.net..")
                .orShould()
                .dependOnClassesThat()
                .haveFullyQualifiedName("com.google.common.io.Resources")
                .because("解析対象のコードを動かさず、ネットワークにも接続しない（NFR5.1・NFR5.3、project.md の Forbidden）")
                .check(classes);
    }

    @Test
    void onlyTypeResolutionAttachesASymbolResolver() {
        // symbol-resolver-fix の FR1.1・FR1.3：JavaParser の symbol solver の一部（record の暗黙の読み出し・正準コンストラクタ、ラムダを引数にする
        // 呼び出しの型の推論など）は構文木の SymbolResolver を要るため、呼び出しグラフを作るあいだだけ構文木に付ける。付けてよいのは
        // callgraph.TypeResolution だけ（解決の部品の根と同じ、クラスを読み込まず通信もしない部品を付け、close() で外す）。ほかの部品は、
        // SymbolResolver を作ることも、構文木に付けること（inject・Node の data・ParserConfiguration の設定）もしない
        String typeResolution = ROOT + ".callgraph.TypeResolution";
        DescribedPredicate<JavaMethodCall> attaches =
                new DescribedPredicate<>("a call that attaches a symbol resolver to syntax trees") {
                    @Override
                    public boolean test(JavaMethodCall call) {
                        String owner = call.getTargetOwner().getName();
                        String name = call.getName();
                        return (owner.equals("com.github.javaparser.symbolsolver.JavaSymbolSolver")
                                        && name.equals("inject"))
                                || (owner.equals("com.github.javaparser.ParserConfiguration")
                                        && name.equals("setSymbolResolver"))
                                || (call.getTargetOwner().isAssignableTo("com.github.javaparser.ast.Node")
                                        && (name.equals("setData") || name.equals("removeData")));
                    }
                };
        noClasses()
                .that()
                .resideInAPackage(ROOT + "..")
                .and()
                .doNotHaveFullyQualifiedName(typeResolution)
                .should()
                .callMethodWhere(attaches)
                .orShould()
                .dependOnClassesThat()
                .haveFullyQualifiedName("com.github.javaparser.symbolsolver.JavaSymbolSolver")
                .orShould()
                .dependOnClassesThat()
                .haveFullyQualifiedName("com.github.javaparser.resolution.SymbolResolver")
                .because("構文木に型の解決の部品を付けるのは TypeResolution だけで、呼び出しグラフを作るあいだに限る（symbol-resolver-fix FR1.3、NFR5.3）")
                .check(classes);
        // TypeResolution の中でも inject は使わない（付けた構文木を覚えて close() で外すため、Node の data で付ける）
        noClasses()
                .that()
                .haveFullyQualifiedName(typeResolution)
                .should()
                .callMethodWhere(new DescribedPredicate<>("JavaSymbolSolver.inject") {
                    @Override
                    public boolean test(JavaMethodCall call) {
                        return call.getTargetOwner()
                                        .getName()
                                        .equals("com.github.javaparser.symbolsolver.JavaSymbolSolver")
                                && call.getName().equals("inject");
                    }
                })
                .check(classes);
    }

    @Test
    void callGraphDoesNotLoadClassesByName() {
        // NFR5.3：callgraph の中では、名前からクラスを読み込む API を使わない
        DescribedPredicate<JavaMethodCall> loadsClasses =
                new DescribedPredicate<>("Class.forName or ClassLoader.loadClass") {
                    @Override
                    public boolean test(JavaMethodCall call) {
                        return (call.getTargetOwner().isEquivalentTo(Class.class)
                                        && call.getName().equals("forName"))
                                || (call.getTargetOwner().isAssignableTo(ClassLoader.class)
                                        && call.getName().equals("loadClass"));
                    }
                };
        noClasses()
                .that()
                .resideInAPackage(ROOT + ".callgraph..")
                .should()
                .callMethodWhere(loadsClasses)
                .because("依存 JAR のクラスを読み込むと、static の初期化として解析対象のコードが動く（NFR5.3）")
                .check(classes);
    }

    @Test
    void onlyCallGraphUsesTheSymbolSolver() {
        // logical-components.md：型の解決の部品（JavaParser の symbol solver）を使うのは callgraph だけ
        noClasses()
                .that()
                .resideInAPackage(ROOT + "..")
                .and()
                .resideOutsideOfPackage(ROOT + ".callgraph..")
                .should()
                .dependOnClassesThat()
                .resideInAPackage("com.github.javaparser.symbolsolver..")
                .check(classes);
    }

    @Test
    void measurementDoesNotUseThePlatformDefaultCharset() {
        // NFR4.2・NFR4.3：計測の部品は、OS の既定の文字コードを使う API を使わない（文字列への変換は UTF-8 を明示する）
        noClasses()
                .that()
                .resideInAnyPackage(ROOT + ".linecount..", ROOT + ".structure..")
                .should()
                .callConstructor(String.class, byte[].class)
                .orShould()
                .callConstructor(String.class, byte[].class, int.class, int.class)
                .orShould()
                .callMethod(String.class, "getBytes")
                .orShould()
                .dependOnClassesThat()
                .areAssignableTo(FileReader.class)
                .orShould()
                .dependOnClassesThat()
                .areAssignableTo(FileWriter.class)
                .orShould()
                .callMethod(Files.class, "readString", Path.class)
                .orShould()
                .callConstructor(InputStreamReader.class, InputStream.class)
                .because("3 つの OS で同じ結果にするため、既定の文字コードに頼らない（NFR4.2・NFR4.3）")
                .check(classes);
    }

    @Test
    void untrustedInputFilesAreReadOnlyThroughInputText() {
        // NFR10.3・NFR10.6（security-design.md 1）：定義ファイル・設定ファイル・ビルド定義は、大きさの上限つきの InputText だけで読む。
        // 解析の対象のソース（.java）は計測の対象で上限を設けないため、AnalyzeCommand の classify（行の分類に渡すバイト列）は対象外
        Set<String> unbounded = Set.of("readAllBytes", "readString", "newBufferedReader", "readAllLines", "lines");
        DescribedPredicate<JavaMethodCall> readsWithoutLimit =
                new DescribedPredicate<>(
                        "a call of Files.readAllBytes/readString/newBufferedReader/readAllLines/lines") {
                    @Override
                    public boolean test(JavaMethodCall call) {
                        boolean reads =
                                call.getTargetOwner().isEquivalentTo(Files.class) && unbounded.contains(call.getName());
                        boolean measuredSource = call.getOriginOwner().getName().equals(ROOT + ".cli.AnalyzeCommand")
                                && call.getOrigin().getName().equals("classify");
                        return reads && !measuredSource;
                    }
                };
        noClasses()
                .that()
                .resideInAnyPackage(ROOT + ".definition..", ROOT + ".cli..", ROOT + ".scan..")
                .should()
                .callMethodWhere(readsWithoutLimit)
                .because("信頼できない入力のファイルは InputText（10 MB・通常のファイル・UTF-8）を通して読む（NFR10.3）")
                .check(classes);
    }

    @Test
    void noPolymorphicTypeHandling() {
        // NFR10.1：Jackson の default typing と @JsonTypeInfo を使わない（任意の型を生成しない）
        DescribedPredicate<JavaMethodCall> defaultTyping =
                new DescribedPredicate<>("a call that enables default typing") {
                    @Override
                    public boolean test(JavaMethodCall call) {
                        return call.getName().equals("activateDefaultTyping")
                                || call.getName().equals("enableDefaultTyping")
                                || call.getName().equals("activateDefaultTypingAsProperty");
                    }
                };
        DescribedPredicate<JavaClass> typeInfo = new DescribedPredicate<>("@JsonTypeInfo") {
            @Override
            public boolean test(JavaClass input) {
                return input.getSimpleName().equals("JsonTypeInfo")
                        || input.getName().endsWith(".JsonTypeInfo$Id")
                        || input.getName().endsWith(".JsonTypeInfo$As");
            }
        };
        noClasses()
                .that()
                .resideInAPackage(ROOT + "..")
                .should()
                .callMethodWhere(defaultTyping)
                .orShould()
                .dependOnClassesThat(typeInfo)
                .because("定義ファイルと設定ファイルは決まった項目の形にだけ読み込む（NFR10.1）")
                .check(classes);
    }

    @Test
    void noProcessesOrScripts() {
        // NFR5.1・NFR10.5：Maven・Gradle を実行せず、settings.gradle(.kts) をスクリプトとして実行しない
        DescribedPredicate<JavaMethodCall> exec = new DescribedPredicate<>("Runtime.exec") {
            @Override
            public boolean test(JavaMethodCall call) {
                return call.getTargetOwner().isEquivalentTo(Runtime.class)
                        && call.getName().equals("exec");
            }
        };
        noClasses()
                .that()
                .resideInAPackage(ROOT + "..")
                .should()
                .dependOnClassesThat()
                .areAssignableTo(ProcessBuilder.class)
                .orShould()
                .callMethodWhere(exec)
                .orShould()
                .dependOnClassesThat()
                .resideInAPackage("javax.script..")
                .because("外のプロセスもスクリプトも実行しない（NFR5.1・NFR10.5、project.md の Forbidden）")
                .check(classes);
    }

    private static String[] packages(Set<String> names) {
        return names.stream().map(n -> ROOT + "." + n + "..").toArray(String[]::new);
    }
}
