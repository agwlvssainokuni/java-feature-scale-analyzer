# 機能別のコード規模

- 実行ID：20261201T234007Z-97bb3370
- ルールのバージョン：1.0
- ツールの版：0.1.6
- 開始時刻（UTC）：2026-12-01T23:40:07Z
- 按分方式：EQUAL_REACH
- 診断：未解決の呼び出し 91 件、解析不可のファイル 0 件

## 総量の整合

各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量 が成り立つかを、code・comment・blank のそれぞれで確かめます。

| 区分 | 全体総量 | 行き先の合計 | 差 | 判定 |
|---|---:|---:|---:|---|
| code | 14960 | 14960.00 | 0 | OK |
| comment | 6353 | 6353.00 | 0 | OK |
| blank | 1691 | 1691.00 | 0 | OK |

総合の判定：OK（各機能の合計 ＋ 4つの枠 ＝ 全体総量 を、丸める前の正確な値で確かめています）

## 機能別の規模

内訳は、直接到達（その機能だけが到達したメソッドの行）・按分で受け取った分（複数の機能で分けた行と、メソッド外の行）・暗黙の紐づけ（クラス単位で紐づけたメソッドの行）で、3つの和は機能の規模と等しくなります。表示は小数第2位で四捨五入しています。

| 機能 | code | comment | blank | 直接到達（code） | 按分で受け取った分（code） | 暗黙の紐づけ（code） | 到達したメソッド |
|---|---:|---:|---:|---:|---:|---:|---:|
| ANALYZE | 6568.69 | 2376.88 | 627.81 | 2766.00 | 3801.69 | 1.00 | 671 |
| REPORT | 3451.45 | 1134.27 | 357.19 | 1190.00 | 2260.45 | 1.00 | 417 |
| SUGGEST_ENTRYPOINTS | 2578.00 | 1004.92 | 297.83 | 781.00 | 1796.00 | 1.00 | 314 |

## 基盤・共通枠

基盤コード定義に当てはまった行で、機能には按分していません。規則ごとの行数です（1つの行は、定義に書いた順で最初に当てはまった規則に数えます。ファイル単位の規則を先に見ます）。

| 規則 | code | comment | blank |
|---|---:|---:|---:|
| app-bootstrap | 233.00 | 123.00 | 40.00 |
| cli-startup-command-line | 105.00 | 37.00 | 12.00 |
| cli-startup-input-error-printer | 33.00 | 30.00 | 4.00 |
| cli-startup-root-command | 21.00 | 18.00 | 4.00 |
| cli-startup-tool-version | 29.00 | 21.00 | 5.00 |
| core-model | 843.00 | 971.00 | 153.00 |
| library-callback-jar-type-solver | 71.00 | 31.00 | 9.00 |
| library-callback-source-type-solver | 147.00 | 70.00 | 17.00 |
| library-callback-type-name-cache | 50.45 | 0.00 | 12.32 |
| library-callback-yaml-factory | 19.09 | 0.00 | 4.00 |
| library-callback-yaml-parser | 24.55 | 0.00 | 4.00 |
| library-callback-yaml-tree-reader | 193.64 | 12.43 | 20.00 |
| messages | 454.00 | 177.00 | 31.00 |
| 合計 | 2223.73 | 1490.43 | 315.32 |

## 未到達・未帰属・解析不可の枠

未到達はどの機能も到達しないメソッドとそのファイルのメソッド外の行、未帰属はどのメソッドにも型にも属さない行（ファイル末尾のコメントなど）、解析不可は構文を解析できなかったファイルのすべての行です。

| 枠 | code | comment | blank |
|---|---:|---:|---:|
| 未到達（UNREACHED） | 138.13 | 346.50 | 92.85 |
| 未帰属（UNATTRIBUTED） | 0.00 | 0.00 | 0.00 |
| 解析不可（UNPARSED） | 0.00 | 0.00 | 0.00 |

## 要確認

### 未解決の呼び出し

| 理由 | 件数 |
|---|---:|
| NOT_IN_SOURCE | 20 |
| AMBIGUOUS | 15 |
| RECEIVER_UNKNOWN | 16 |
| NO_IMPLEMENTATION | 4 |
| RESOLVER_ERROR | 36 |

#### NOT_IN_SOURCE（20 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 64 | cherry.fsa.allocation.AllocationShare#<clinit>() | Comparator.comparing(AllocationShare::target) .thenComparing(AllocationShare::relativePath) .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder())) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 240 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder#<clinit>() | Comparator.comparing(CallSite::relativePath) .thenComparingInt(CallSite::line) .thenComparingInt(CallSite::column) .thenComparing(CallSite::callee) .thenComparing(CallSite::caller) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 471 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#knownReceiverReason(cherry.fsa.callgraph.CallSiteCollector$Found,cherry.fsa.callgraph.UnresolvedCall$Reason) | call.getArguments() |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 494 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#receiverTypeKnown(com.github.javaparser.ast.expr.Expression) | facade.solve(inner) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 534 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#constructorReference(cherry.fsa.callgraph.CallSiteCollector$Found,com.github.javaparser.ast.expr.MethodReferenceExpr) | facade.convertToUsage(typeExpr.getType()) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 534 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#constructorReference(cherry.fsa.callgraph.CallSiteCollector$Found,com.github.javaparser.ast.expr.MethodReferenceExpr) | typeExpr.getType() |
| src/main/java/cherry/fsa/cli/ConfigFileReader.java | 148 | cherry.fsa.cli.ConfigFileReader#read(java.nio.file.Path) | object.fields() |
| src/main/java/cherry/fsa/cli/ConfigFileReader.java | 213 | cherry.fsa.cli.ConfigFileReader#list(cherry.fsa.definition.DocumentNode) | array.items() |
| src/main/java/cherry/fsa/cli/ReportModels.java | 47 | cherry.fsa.cli.ReportModels#<clinit>() | Comparator.comparing(UnresolvedCall::relativePath) .thenComparingInt(UnresolvedCall::line) .thenComparing(UnresolvedCall::callSiteId) .thenComparing(UnresolvedCall::caller) |
| src/main/java/cherry/fsa/core/AllocationTarget.java | 44 | cherry.fsa.core.AllocationTarget#<clinit>() | Comparator.comparing(AllocationTarget::kind) .thenComparing(AllocationTarget::featureId, Comparator.nullsFirst(Comparator.naturalOrder())) .thenComparing(AllocationTarget::bucket, Comparator.nullsFirs… |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 81 | cherry.fsa.run.FileSystemRunStore#<clinit>() | Comparator.comparing(CallSite::relativePath) .thenComparingInt(CallSite::line) .thenComparingInt(CallSite::column) .thenComparing(CallSite::callee) .thenComparing(CallSite::caller) |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 87 | cherry.fsa.run.FileSystemRunStore#<clinit>() | Comparator.comparing(UnresolvedCall::relativePath) .thenComparingInt(UnresolvedCall::line) .thenComparing(UnresolvedCall::callSiteId) .thenComparing(UnresolvedCall::caller) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 387 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | filePaths.add(r.relativePath()) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 390 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | fileInMethods.put(r.relativePath(), new FileInMethod(line, r.inMethod())) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 391 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | new AllocationInput.FileInput( r.relativePath(), r.parseStatus(), r.totals(), r.outsideMethod(), r.unattributed()) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 395 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | new IntermediateData.UnparsedFile(r.relativePath(), r.parseFailureReason()) |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 192 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | measured.sort(Comparator.comparing(Measured::relativePath) .thenComparingInt(m -> m.declared().startLine()) .thenComparingInt(m -> m.declared().startColumn())) |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 194 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | Comparator.comparing(Measured::relativePath) .thenComparingInt(m -> m.declared().startLine()) .thenComparingInt(m -> m.declared().startColumn()) |
| src/main/java/cherry/fsa/structure/TypeNameResolver.java | 266 | cherry.fsa.structure.TypeNameResolver#isJdkClass(java.lang.String) | Class.forName(n, false, ClassLoader.getPlatformClassLoader()) |
| src/main/java/cherry/fsa/suggest/MappingDescriber.java | 258 | cherry.fsa.suggest.MappingDescriber#httpMethod(cherry.fsa.suggest.MappingDescriber$Mapping) | normal.getPairs() |

#### AMBIGUOUS（15 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 64 | cherry.fsa.allocation.AllocationShare#<clinit>() | AllocationShare::signature |
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 65 | cherry.fsa.allocation.AllocationShare#<clinit>() | AllocationShare::lineScope |
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 66 | cherry.fsa.allocation.AllocationShare#<clinit>() | AllocationShare::matchedRuleId |
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 63 | cherry.fsa.allocation.DefaultAllocationEngine$RatioKey#<clinit>() | RatioKey::ruleId |
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 373 | cherry.fsa.allocation.DefaultAllocationEngine$Run#allocateOutside(java.lang.String,cherry.fsa.core.FractionalCounts,cherry.fsa.core.LineCounts,java.util.Map) | Fraction::plus |
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 382 | cherry.fsa.allocation.DefaultAllocationEngine$Run#allocateOutside(java.lang.String,cherry.fsa.core.FractionalCounts,cherry.fsa.core.LineCounts,java.util.Map) | Fraction::plus |
| src/main/java/cherry/fsa/allocation/FractionAccumulator.java | 48 | cherry.fsa.allocation.FractionAccumulator#add(java.util.Map,cherry.fsa.core.Fraction) | BigInteger::add |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 240 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder#<clinit>() | CallSite::caller |
| src/main/java/cherry/fsa/cli/ReportModels.java | 47 | cherry.fsa.cli.ReportModels#<clinit>() | UnresolvedCall::caller |
| src/main/java/cherry/fsa/core/AllocationTarget.java | 43 | cherry.fsa.core.AllocationTarget#<clinit>() | AllocationTarget::featureId |
| src/main/java/cherry/fsa/core/AllocationTarget.java | 44 | cherry.fsa.core.AllocationTarget#<clinit>() | AllocationTarget::bucket |
| src/main/java/cherry/fsa/definition/SafeDocuments.java | 292 | cherry.fsa.definition.SafeDocuments$TreeReader#createParser(java.lang.String) | this::inspect |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 81 | cherry.fsa.run.FileSystemRunStore#<clinit>() | CallSite::caller |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 87 | cherry.fsa.run.FileSystemRunStore#<clinit>() | UnresolvedCall::caller |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 421 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | LineCounts::plus |

#### RECEIVER_UNKNOWN（16 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 65 | cherry.fsa.allocation.AllocationShare#<clinit>() | Comparator.comparing(AllocationShare::target) .thenComparing(AllocationShare::relativePath) .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder())) .thenComparing(… |
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 66 | cherry.fsa.allocation.AllocationShare#<clinit>() | Comparator.comparing(AllocationShare::target) .thenComparing(AllocationShare::relativePath) .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder())) .thenComparing(… |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 111 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 111 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType().equals(pattern) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 111 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 111 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType().startsWith(pattern + "$") |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 114 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 117 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 117 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | simpleName(m.declaringType()).endsWith(pattern) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 119 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 119 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | typeAnnotations.getOrDefault(m.declaringType(), List.of()).contains(pattern) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 122 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.signature() |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 494 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#receiverTypeKnown(com.github.javaparser.ast.expr.Expression) | facade.solve(inner).isSolved() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 193 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared().startLine() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 194 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 194 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared().startColumn() |

#### NO_IMPLEMENTATION（4 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/cli/ConfigFileReader.java | 142 | cherry.fsa.cli.ConfigFileReader#read(java.nio.file.Path) | root.line() |
| src/main/java/cherry/fsa/definition/EntrypointDefinitionReader.java | 170 | cherry.fsa.definition.EntrypointDefinitionReader#readEntrypoints(cherry.fsa.definition.DocumentNode$ObjectNode,java.lang.String) | list.items().get(j).line() |
| src/main/java/cherry/fsa/definition/TreeChecks.java | 104 | cherry.fsa.definition.TreeChecks#object(cherry.fsa.definition.DocumentNode,java.lang.String,java.lang.String) | node.line() |
| src/main/java/cherry/fsa/definition/TreeChecks.java | 120 | cherry.fsa.definition.TreeChecks#array(cherry.fsa.definition.DocumentNode,java.lang.String,java.lang.String) | node.line() |

#### RESOLVER_ERROR（36 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 127 | cherry.fsa.allocation.DefaultAllocationEngine$Run#index() | methodsByFile .computeIfAbsent(method.relativePath(), k -> new ArrayList<>()) .add(method) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 114 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | packageOf(m.declaringType()) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 117 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | simpleName(m.declaringType()) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 119 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | typeAnnotations.getOrDefault(m.declaringType(), List.of()) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 122 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | selector.matches(m.signature()) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 159 | cherry.fsa.callgraph.CallSiteCollector#collect(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.TypeHierarchy,cherry.fsa.callgraph.SyntheticMethods) | collector.found.sort(Comparator.comparing(Found::relativePath) .thenComparingInt(Found::line) .thenComparingInt(Found::column) .thenComparing(Found::kind)) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 207 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(body, List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 210 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(constructor.getBody(), List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 217 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(compact.getBody(), List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 221 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(value, List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 324 | cherry.fsa.callgraph.CallSiteCollector#walk(com.github.javaparser.ast.Node,java.util.List,java.lang.String,java.lang.String) | position.or(node::getBegin).orElse(Position.HOME) |
| src/main/java/cherry/fsa/callgraph/SourceTypeSolver.java | 104 | cherry.fsa.callgraph.SourceTypeSolver#of(cherry.fsa.structure.StructureResult) | byName.computeIfAbsent(dottedName(unit.fqcn()), k -> new ArrayList<>()) .add(new SourceType(unit.fqcn(), declaration.get(), moduleOf(unit.relativePath(), packageName))) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 281 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#<init>(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.TypeHierarchy,cherry.fsa.callgraph.SyntheticMethods,cherry.fsa.callgraph.Type… | methodsByType .computeIfAbsent(method.declaringType(), k -> new ArrayList<>()) .add(method) |
| src/main/java/cherry/fsa/callgraph/TypeHierarchy.java | 127 | cherry.fsa.callgraph.TypeHierarchy#of(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.ResolutionCache) | hierarchy .methodsByType .computeIfAbsent(method.declaringType(), k -> new ArrayList<>()) .add(method) |
| src/main/java/cherry/fsa/callgraph/TypeHierarchy.java | 140 | cherry.fsa.callgraph.TypeHierarchy#of(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.ResolutionCache) | hierarchy .directSubtypes .computeIfAbsent(supertype.fqcn(), k -> new TreeSet<>()) .add(type) |
| src/main/java/cherry/fsa/callgraph/TypeHierarchy.java | 646 | cherry.fsa.callgraph.TypeHierarchy#allBindings(java.lang.String) | substituted.put( name, arg.typeVariable() == null ? arg : direct.getOrDefault(arg.typeVariable(), Arg.UNKNOWN)) |
| src/main/java/cherry/fsa/callgraph/TypeResolution.java | 110 | cherry.fsa.callgraph.TypeResolution#create(cherry.fsa.structure.StructureResult,java.util.List,java.util.function.UnaryOperator) | elements.add(inner.apply(sourceTypes)) |
| src/main/java/cherry/fsa/callgraph/TypeResolution.java | 111 | cherry.fsa.callgraph.TypeResolution#create(cherry.fsa.structure.StructureResult,java.util.List,java.util.function.UnaryOperator) | elements.add(inner.apply(new ReflectionTypeSolver(new JdkModulePredicate()))) |
| src/main/java/cherry/fsa/callgraph/TypeResolution.java | 114 | cherry.fsa.callgraph.TypeResolution#create(cherry.fsa.structure.StructureResult,java.util.List,java.util.function.UnaryOperator) | elements.add(inner.apply(new SafeJarTypeSolver(s, jar, diagnostics::add))) |
| src/main/java/cherry/fsa/reach/BreadthFirstReachabilityAnalyzer.java | 127 | cherry.fsa.reach.BreadthFirstReachabilityAnalyzer#analyze(cherry.fsa.callgraph.CallGraph,cherry.fsa.structure.StructureResult,java.util.List) | reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature)) |
| src/main/java/cherry/fsa/reach/BreadthFirstReachabilityAnalyzer.java | 176 | cherry.fsa.reach.BreadthFirstReachabilityAnalyzer$Graph#<init>(cherry.fsa.callgraph.CallGraph,cherry.fsa.structure.StructureResult) | outgoing.computeIfAbsent(site.caller(), k -> new ArrayList<>()).add(site) |
| src/main/java/cherry/fsa/reach/ImplicitLinker.java | 73 | cherry.fsa.reach.ImplicitLinker#<init>(java.util.List,java.util.List) | methodsByType .computeIfAbsent(method.declaringType(), k -> new ArrayList<>()) .add(method.signature()) |
| src/main/java/cherry/fsa/reach/ImplicitLinker.java | 79 | cherry.fsa.reach.ImplicitLinker#<init>(java.util.List,java.util.List) | candidates .computeIfAbsent(method.declaringType(), k -> new TreeSet<>()) .add(method.signature()) |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 230 | cherry.fsa.run.FileSystemRunStore#writeIntermediate(cherry.fsa.run.Run,cherry.fsa.scan.ScanResult,cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.CallGraph,cherry.fsa.reach.ReachResult,java.… | reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature)) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 387 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 390 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 390 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.inMethod() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.unattributed() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.parseStatus() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.totals() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.outsideMethod() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 393 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.parseStatus() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 395 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 395 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.parseFailureReason() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 193 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared() |

### 解析できなかったファイル

解析できなかったファイルはありません。

## 算出方法

- 計測の規則：行は cloc と同じ決まりで code・comment・blank に分け、メソッドの中・メソッド外・未帰属に分けて数えました。
- 按分の方式：EQUAL_REACH（メソッドの行を、到達した機能の数で均等に分けました）
- ルールのバージョン：1.0
- csv：先頭に ' を付けた値はありません。

### 使った設定

| 設定 | 値 | 出どころ |
|---|---|---|
| projectRoot | <repo> | config |
| entrypoints | <repo>/samples/self-analysis/entrypoints.yaml | config |
| platform | <repo>/samples/self-analysis/platform.yaml | config |
| config | <repo>/samples/self-analysis/fsa.yaml | argument |
| outputDir | <repo>/samples/self-analysis/output | config |
| format | jsonl,json,csv,md | config |
| allocation | EQUAL_REACH | config |
| rulesetVersion | 1.0 | default |
| lang | ja | config |
| includeTests | false | config |
| modules |  | default |
| excludeModules |  | default |
| exclude | samples/**,buildSrc/**,src/nullawayCanary/** | config |
| classpath | <repo>/build/self-analysis-cp/checker-qual-3.55.1.jar,<repo>/build/self-analysis-cp/comm… | config |
