# 機能別のコード規模

- 実行ID：20261129T104629Z-c28cc609
- ルールのバージョン：1.0
- ツールの版：0.1.3
- 開始時刻（UTC）：2026-11-29T10:46:29Z
- 按分方式：EQUAL_REACH
- 診断：未解決の呼び出し 91 件、解析不可のファイル 0 件

## 総量の整合

各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量 が成り立つかを、code・comment・blank のそれぞれで確かめます。

| 区分 | 全体総量 | 行き先の合計 | 差 | 判定 |
|---|---:|---:|---:|---|
| code | 14678 | 14678.00 | 0 | OK |
| comment | 6060 | 6060.00 | 0 | OK |
| blank | 1655 | 1655.00 | 0 | OK |

総合の判定：OK（各機能の合計 ＋ 4つの枠 ＝ 全体総量 を、丸める前の正確な値で確かめています）

注記：表示は小数第2位で四捨五入しています。丸めのため、表示上の合計が全体総量と次のとおり違います（正確な値での整合の判定には影響しません）。
- code：表示上の合計 14678.01、全体総量 14678、差 -0.01（丸めのため。正確な値では一致）
- blank：表示上の合計 1655.01、全体総量 1655、差 -0.01（丸めのため。正確な値では一致）

## 機能別の規模

内訳は、直接到達（その機能だけが到達したメソッドの行）・按分で受け取った分（複数の機能で分けた行と、メソッド外の行）・暗黙の紐づけ（クラス単位で紐づけたメソッドの行）で、3つの和は機能の規模と等しくなります。表示は小数第2位で四捨五入しています。

| 機能 | code | comment | blank | 直接到達（code） | 按分で受け取った分（code） | 暗黙の紐づけ（code） | 到達したメソッド |
|---|---:|---:|---:|---:|---:|---:|---:|
| ANALYZE | 6357.53 | 2141.31 | 599.06 | 2650.00 | 3706.53 | 1.00 | 644 |
| REPORT | 3381.71 | 1026.54 | 344.27 | 1182.00 | 2198.71 | 1.00 | 402 |
| SUGGEST_ENTRYPOINTS | 2546.66 | 884.26 | 284.27 | 774.00 | 1771.66 | 1.00 | 302 |

## 基盤・共通枠

基盤コード定義に当てはまった行で、機能には按分していません。規則ごとの行数です（1つの行は、定義に書いた順で最初に当てはまった規則に数えます。ファイル単位の規則を先に見ます）。

| 規則 | code | comment | blank |
|---|---:|---:|---:|
| app-bootstrap | 229.00 | 106.00 | 38.00 |
| cli-startup-command-line | 105.00 | 37.00 | 12.00 |
| cli-startup-input-error-printer | 33.00 | 30.00 | 4.00 |
| cli-startup-root-command | 19.00 | 17.00 | 4.00 |
| cli-startup-tool-version | 29.00 | 21.00 | 5.00 |
| core-model | 811.00 | 955.00 | 150.00 |
| library-callback-jar-type-solver | 70.00 | 30.00 | 9.00 |
| library-callback-source-type-solver | 146.00 | 69.00 | 16.00 |
| library-callback-type-name-cache | 50.45 | 0.00 | 12.32 |
| library-callback-yaml-factory | 19.05 | 0.00 | 4.00 |
| library-callback-yaml-parser | 24.50 | 0.00 | 4.00 |
| library-callback-yaml-tree-reader | 191.90 | 9.44 | 20.00 |
| messages | 448.00 | 161.00 | 29.00 |
| 合計 | 2175.91 | 1435.44 | 307.32 |

## 未到達・未帰属・解析不可の枠

未到達はどの機能も到達しないメソッドとそのファイルのメソッド外の行、未帰属はどのメソッドにも型にも属さない行（ファイル末尾のコメントなど）、解析不可は構文を解析できなかったファイルのすべての行です。

| 枠 | code | comment | blank |
|---|---:|---:|---:|
| 未到達（UNREACHED） | 216.20 | 572.45 | 120.09 |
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
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 63 | cherry.fsa.allocation.AllocationShare#<clinit>() | Comparator.comparing(AllocationShare::target) .thenComparing(AllocationShare::relativePath) .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder())) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 237 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder#<clinit>() | Comparator.comparing(CallSite::relativePath) .thenComparingInt(CallSite::line) .thenComparingInt(CallSite::column) .thenComparing(CallSite::callee) .thenComparing(CallSite::caller) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 402 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#knownReceiverReason(cherry.fsa.callgraph.CallSiteCollector$Found,cherry.fsa.callgraph.UnresolvedCall$Reason) | call.getArguments() |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 425 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#receiverTypeKnown(com.github.javaparser.ast.expr.Expression) | facade.solve(inner) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 465 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#constructorReference(cherry.fsa.callgraph.CallSiteCollector$Found,com.github.javaparser.ast.expr.MethodReferenceExpr) | facade.convertToUsage(typeExpr.getType()) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 465 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#constructorReference(cherry.fsa.callgraph.CallSiteCollector$Found,com.github.javaparser.ast.expr.MethodReferenceExpr) | typeExpr.getType() |
| src/main/java/cherry/fsa/cli/ConfigFileReader.java | 143 | cherry.fsa.cli.ConfigFileReader#read(java.nio.file.Path) | object.fields() |
| src/main/java/cherry/fsa/cli/ConfigFileReader.java | 208 | cherry.fsa.cli.ConfigFileReader#list(cherry.fsa.definition.DocumentNode) | array.items() |
| src/main/java/cherry/fsa/cli/ReportModels.java | 46 | cherry.fsa.cli.ReportModels#<clinit>() | Comparator.comparing(UnresolvedCall::relativePath) .thenComparingInt(UnresolvedCall::line) .thenComparing(UnresolvedCall::callSiteId) .thenComparing(UnresolvedCall::caller) |
| src/main/java/cherry/fsa/core/AllocationTarget.java | 42 | cherry.fsa.core.AllocationTarget#<clinit>() | Comparator.comparing(AllocationTarget::kind) .thenComparing(AllocationTarget::featureId, Comparator.nullsFirst(Comparator.naturalOrder())) .thenComparing(AllocationTarget::bucket, Comparator.nullsFirs… |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 80 | cherry.fsa.run.FileSystemRunStore#<clinit>() | Comparator.comparing(CallSite::relativePath) .thenComparingInt(CallSite::line) .thenComparingInt(CallSite::column) .thenComparing(CallSite::callee) .thenComparing(CallSite::caller) |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 86 | cherry.fsa.run.FileSystemRunStore#<clinit>() | Comparator.comparing(UnresolvedCall::relativePath) .thenComparingInt(UnresolvedCall::line) .thenComparing(UnresolvedCall::callSiteId) .thenComparing(UnresolvedCall::caller) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 384 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | filePaths.add(r.relativePath()) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 387 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | fileInMethods.put(r.relativePath(), new FileInMethod(line, r.inMethod())) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 388 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | new AllocationInput.FileInput( r.relativePath(), r.parseStatus(), r.totals(), r.outsideMethod(), r.unattributed()) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | new IntermediateData.UnparsedFile(r.relativePath(), r.parseFailureReason()) |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 188 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | measured.sort(Comparator.comparing(Measured::relativePath) .thenComparingInt(m -> m.declared().startLine()) .thenComparingInt(m -> m.declared().startColumn())) |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 190 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | Comparator.comparing(Measured::relativePath) .thenComparingInt(m -> m.declared().startLine()) .thenComparingInt(m -> m.declared().startColumn()) |
| src/main/java/cherry/fsa/structure/TypeNameResolver.java | 266 | cherry.fsa.structure.TypeNameResolver#isJdkClass(java.lang.String) | Class.forName(n, false, ClassLoader.getPlatformClassLoader()) |
| src/main/java/cherry/fsa/suggest/MappingDescriber.java | 256 | cherry.fsa.suggest.MappingDescriber#httpMethod(cherry.fsa.suggest.MappingDescriber$Mapping) | normal.getPairs() |

#### AMBIGUOUS（15 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 63 | cherry.fsa.allocation.AllocationShare#<clinit>() | AllocationShare::signature |
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 64 | cherry.fsa.allocation.AllocationShare#<clinit>() | AllocationShare::lineScope |
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 65 | cherry.fsa.allocation.AllocationShare#<clinit>() | AllocationShare::matchedRuleId |
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 61 | cherry.fsa.allocation.DefaultAllocationEngine$RatioKey#<clinit>() | RatioKey::ruleId |
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 368 | cherry.fsa.allocation.DefaultAllocationEngine$Run#allocateOutside(java.lang.String,cherry.fsa.core.FractionalCounts,cherry.fsa.core.LineCounts,java.util.Map) | Fraction::plus |
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 377 | cherry.fsa.allocation.DefaultAllocationEngine$Run#allocateOutside(java.lang.String,cherry.fsa.core.FractionalCounts,cherry.fsa.core.LineCounts,java.util.Map) | Fraction::plus |
| src/main/java/cherry/fsa/allocation/FractionAccumulator.java | 48 | cherry.fsa.allocation.FractionAccumulator#add(java.util.Map,cherry.fsa.core.Fraction) | BigInteger::add |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 237 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder#<clinit>() | CallSite::caller |
| src/main/java/cherry/fsa/cli/ReportModels.java | 46 | cherry.fsa.cli.ReportModels#<clinit>() | UnresolvedCall::caller |
| src/main/java/cherry/fsa/core/AllocationTarget.java | 41 | cherry.fsa.core.AllocationTarget#<clinit>() | AllocationTarget::featureId |
| src/main/java/cherry/fsa/core/AllocationTarget.java | 42 | cherry.fsa.core.AllocationTarget#<clinit>() | AllocationTarget::bucket |
| src/main/java/cherry/fsa/definition/SafeDocuments.java | 289 | cherry.fsa.definition.SafeDocuments$TreeReader#createParser(java.lang.String) | this::inspect |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 80 | cherry.fsa.run.FileSystemRunStore#<clinit>() | CallSite::caller |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 86 | cherry.fsa.run.FileSystemRunStore#<clinit>() | UnresolvedCall::caller |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 418 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | LineCounts::plus |

#### RECEIVER_UNKNOWN（16 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 64 | cherry.fsa.allocation.AllocationShare#<clinit>() | Comparator.comparing(AllocationShare::target) .thenComparing(AllocationShare::relativePath) .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder())) .thenComparing(… |
| src/main/java/cherry/fsa/allocation/AllocationShare.java | 65 | cherry.fsa.allocation.AllocationShare#<clinit>() | Comparator.comparing(AllocationShare::target) .thenComparing(AllocationShare::relativePath) .thenComparing(AllocationShare::signature, Comparator.nullsFirst(Comparator.naturalOrder())) .thenComparing(… |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 103 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 103 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType().equals(pattern) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 103 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 103 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType().startsWith(pattern + "$") |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 106 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 109 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 109 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | simpleName(m.declaringType()).endsWith(pattern) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 111 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.declaringType() |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 111 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | typeAnnotations.getOrDefault(m.declaringType(), List.of()).contains(pattern) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 114 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | m.signature() |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 425 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#receiverTypeKnown(com.github.javaparser.ast.expr.Expression) | facade.solve(inner).isSolved() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 189 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared().startLine() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 190 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 190 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared().startColumn() |

#### NO_IMPLEMENTATION（4 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/cli/ConfigFileReader.java | 137 | cherry.fsa.cli.ConfigFileReader#read(java.nio.file.Path) | root.line() |
| src/main/java/cherry/fsa/definition/EntrypointDefinitionReader.java | 168 | cherry.fsa.definition.EntrypointDefinitionReader#readEntrypoints(cherry.fsa.definition.DocumentNode$ObjectNode,java.lang.String) | list.items().get(j).line() |
| src/main/java/cherry/fsa/definition/TreeChecks.java | 103 | cherry.fsa.definition.TreeChecks#object(cherry.fsa.definition.DocumentNode,java.lang.String,java.lang.String) | node.line() |
| src/main/java/cherry/fsa/definition/TreeChecks.java | 119 | cherry.fsa.definition.TreeChecks#array(cherry.fsa.definition.DocumentNode,java.lang.String,java.lang.String) | node.line() |

#### RESOLVER_ERROR（36 件）

| ファイル | 行 | 呼び出し元 | 式 |
|---|---:|---|---|
| src/main/java/cherry/fsa/allocation/DefaultAllocationEngine.java | 125 | cherry.fsa.allocation.DefaultAllocationEngine$Run#index() | methodsByFile .computeIfAbsent(method.relativePath(), k -> new ArrayList<>()) .add(method) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 106 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | packageOf(m.declaringType()) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 109 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | simpleName(m.declaringType()) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 111 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | typeAnnotations.getOrDefault(m.declaringType(), List.of()) |
| src/main/java/cherry/fsa/allocation/PlatformMatcher.java | 114 | cherry.fsa.allocation.PlatformMatcher#methodPredicate(cherry.fsa.core.AllocationInput$PlatformRuleInput) | selector.matches(m.signature()) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 152 | cherry.fsa.callgraph.CallSiteCollector#collect(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.TypeHierarchy,cherry.fsa.callgraph.SyntheticMethods) | collector.found.sort(Comparator.comparing(Found::relativePath) .thenComparingInt(Found::line) .thenComparingInt(Found::column) .thenComparing(Found::kind)) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 200 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(body, List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 203 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(constructor.getBody(), List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 210 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(compact.getBody(), List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 214 | cherry.fsa.callgraph.CallSiteCollector#collectMembers(java.lang.String,java.lang.String,java.util.List,java.util.List,java.util.List,boolean) | walk(value, List.of(signature), type, path) |
| src/main/java/cherry/fsa/callgraph/CallSiteCollector.java | 309 | cherry.fsa.callgraph.CallSiteCollector#walk(com.github.javaparser.ast.Node,java.util.List,java.lang.String,java.lang.String) | position.or(node::getBegin).orElse(Position.HOME) |
| src/main/java/cherry/fsa/callgraph/SourceTypeSolver.java | 101 | cherry.fsa.callgraph.SourceTypeSolver#of(cherry.fsa.structure.StructureResult) | byName.computeIfAbsent(dottedName(unit.fqcn()), k -> new ArrayList<>()) .add(new SourceType(unit.fqcn(), declaration.get(), moduleOf(unit.relativePath(), packageName))) |
| src/main/java/cherry/fsa/callgraph/SymbolSolverCallGraphBuilder.java | 278 | cherry.fsa.callgraph.SymbolSolverCallGraphBuilder$Builder#<init>(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.TypeHierarchy,cherry.fsa.callgraph.SyntheticMethods,cherry.fsa.callgraph.Type… | methodsByType .computeIfAbsent(method.declaringType(), k -> new ArrayList<>()) .add(method) |
| src/main/java/cherry/fsa/callgraph/TypeHierarchy.java | 125 | cherry.fsa.callgraph.TypeHierarchy#of(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.ResolutionCache) | hierarchy .methodsByType .computeIfAbsent(method.declaringType(), k -> new ArrayList<>()) .add(method) |
| src/main/java/cherry/fsa/callgraph/TypeHierarchy.java | 138 | cherry.fsa.callgraph.TypeHierarchy#of(cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.ResolutionCache) | hierarchy .directSubtypes .computeIfAbsent(supertype.fqcn(), k -> new TreeSet<>()) .add(type) |
| src/main/java/cherry/fsa/callgraph/TypeHierarchy.java | 628 | cherry.fsa.callgraph.TypeHierarchy#allBindings(java.lang.String) | substituted.put( name, arg.typeVariable() == null ? arg : direct.getOrDefault(arg.typeVariable(), Arg.UNKNOWN)) |
| src/main/java/cherry/fsa/callgraph/TypeResolution.java | 110 | cherry.fsa.callgraph.TypeResolution#create(cherry.fsa.structure.StructureResult,java.util.List,java.util.function.UnaryOperator) | elements.add(inner.apply(sourceTypes)) |
| src/main/java/cherry/fsa/callgraph/TypeResolution.java | 111 | cherry.fsa.callgraph.TypeResolution#create(cherry.fsa.structure.StructureResult,java.util.List,java.util.function.UnaryOperator) | elements.add(inner.apply(new ReflectionTypeSolver(new JdkModulePredicate()))) |
| src/main/java/cherry/fsa/callgraph/TypeResolution.java | 114 | cherry.fsa.callgraph.TypeResolution#create(cherry.fsa.structure.StructureResult,java.util.List,java.util.function.UnaryOperator) | elements.add(inner.apply(new SafeJarTypeSolver(s, jar, diagnostics::add))) |
| src/main/java/cherry/fsa/reach/BreadthFirstReachabilityAnalyzer.java | 125 | cherry.fsa.reach.BreadthFirstReachabilityAnalyzer#analyze(cherry.fsa.callgraph.CallGraph,cherry.fsa.structure.StructureResult,java.util.List) | reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature)) |
| src/main/java/cherry/fsa/reach/BreadthFirstReachabilityAnalyzer.java | 174 | cherry.fsa.reach.BreadthFirstReachabilityAnalyzer$Graph#<init>(cherry.fsa.callgraph.CallGraph,cherry.fsa.structure.StructureResult) | outgoing.computeIfAbsent(site.caller(), k -> new ArrayList<>()).add(site) |
| src/main/java/cherry/fsa/reach/ImplicitLinker.java | 72 | cherry.fsa.reach.ImplicitLinker#<init>(java.util.List,java.util.List) | methodsByType .computeIfAbsent(method.declaringType(), k -> new ArrayList<>()) .add(method.signature()) |
| src/main/java/cherry/fsa/reach/ImplicitLinker.java | 78 | cherry.fsa.reach.ImplicitLinker#<init>(java.util.List,java.util.List) | candidates .computeIfAbsent(method.declaringType(), k -> new TreeSet<>()) .add(method.signature()) |
| src/main/java/cherry/fsa/run/FileSystemRunStore.java | 229 | cherry.fsa.run.FileSystemRunStore#writeIntermediate(cherry.fsa.run.Run,cherry.fsa.scan.ScanResult,cherry.fsa.structure.StructureResult,cherry.fsa.callgraph.CallGraph,cherry.fsa.reach.ReachResult,java.… | reaches.sort(Comparator.comparing(FeatureReach::featureId).thenComparing(FeatureReach::signature)) |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 384 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 387 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 387 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.inMethod() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 389 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.unattributed() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 389 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 389 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.parseStatus() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 389 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.totals() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 389 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.outsideMethod() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 390 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.parseStatus() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.relativePath() |
| src/main/java/cherry/fsa/run/IntermediateDataReader.java | 392 | cherry.fsa.run.IntermediateDataReader$Reading#readAll() | r.parseFailureReason() |
| src/main/java/cherry/fsa/structure/JavaParserStructureAnalyzer.java | 189 | cherry.fsa.structure.JavaParserStructureAnalyzer#analyze(java.util.List,java.util.Map,java.util.Set) | m.declared() |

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
| exclude | samples/**,buildSrc/** | config |
| classpath | <repo>/build/self-analysis-cp/checker-qual-3.55.1.jar,<repo>/build/self-analysis-cp/comm… | config |
