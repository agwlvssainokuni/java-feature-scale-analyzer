## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T20:10:25Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-design/security-design.md > 2 依存 JAR の事前の確かめ | 事前の確かめは `ZipInputStream`（ローカルヘッダーを先頭から順に読む見方）で数えるが、実際にクラスを読むのは `JarTypeSolver`（javassist の `JarClassPath`）で、こちらは中央ディレクトリ（`JarFile.entries()`）を見て、クラスを `jar:` URL で 1 つずつ丸ごと読み込む（JavaParser 3.28.2 の `JarTypeSolver.registerKnownClassesFor`、javassist 3.31.0-GA の `JarClassPath` で確認）。2 つの見方がずれる zip（中央ディレクトリの複数の項目が同じ展開データを指す重なり型の zip bomb、ローカルヘッダーと中央ディレクトリで大きさや項目の数が食い違う zip）は、流し読みでは小さく見えても、実際の読み込みでは項目の数も展開後の大きさも上限を超える。「項目 64 MB・100,000 項目・1 GB」の上限が、実際に読む対象に対して効くと言えない。テスト（偽装した中央ディレクトリ）も、流し読みの見方に対するものにしか書けない | 確かめを、実際に読む見方と同じものにする。例：`ZipFile`/`JarFile` で中央ディレクトリの項目の数と各項目の宣言サイズを先に見て上限と比べ、そのうえで各項目を `getInputStream` で読んで実際の展開バイト数を数える。あわせて、重なった項目（同じ位置を指す項目）を持つ JAR を拒否する。設計に「どの見方で数えるか」と、重なり型の zip を作るテストを書く | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-design/logical-components.md > スレッドと資源（および security-design.md 2 の「同時に開く JAR の数は本数の上限で抑えられる」） | 「`JarTypeSolver` が開いた JAR は、グラフ作りが終わったら閉じる（`TypeResolution` を try-with-resources で使う）」は、使う API からは実現できない。`JarTypeSolver` は `Closeable` ではなく `classPool` は private final で、閉じる手段がない。javassist の `JarClassPath.openClassfile` は `jar:file:` URL の接続を使い、`ClassPool.cacheOpenedJarFile` の既定が true のため、JDK が開いた JAR のハンドルを共有の表に持ち続ける。解決に要った JAR だけ開くが、上限 1,000 本のうち多くが実際に使われれば、開いたまま残るファイルの数が OS の上限（macOS の既定は 256）を超え得る。超えると `openClassfile` が `NotFoundException("broken jar file?")` を投げ、`JarTypeSolver` が `IllegalStateException` にして、利用者には原因の分からない RESOLVER_ERROR の群れとして現れる | 閉じる方法を実際にできるものへ直す。例：`ClassPool.cacheOpenedJarFile = false`（static。処理全体に効くのでツールの起動時に 1 回だけ設定し、理由を書く）にして、読むたびに閉じる。同時に開く数を本数の上限で抑えるという記述は、実際の仕組みに合わせて書き直す。多数の JAR を指定した場合のテストか、少なくとも OS のファイル数の上限に触れたときの扱い（警告）を決める | New |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-design/security-design.md > 2（最後の項目）と 4 例外の扱い | 壊れたクラスファイルの扱いが 2 か所で食い違う。2 では「その型を『見つからない』として扱う」、4 では「例外を式ごとに捕まえて RESOLVER_ERROR」。実際の `CombinedTypeSolver`（3.28.2）は既定の例外の扱い（`ExceptionHandlers.IGNORE_NONE`）で、子の解決の部品が投げた例外をそのまま投げ直し（`tryToSolveType` の `if (!exceptionHandler.test(e)) throw e;`）、その名前の結果（見つからない）は貯めない。結果として、(a) 壊れた JAR が先にあると、後ろの正常な JAR にある同じ名前の型まで探されず、(b) 同じ名前を式のたびに解決し直して同じ例外を出すので、NFR1.3（失敗も貯めて二度試さない）にも反する。設計に例外の扱いの指定も、JAR ごとの包みの記述もない | `JarTypeSolver` を包んで例外を「見つからない」に変える（または `CombinedTypeSolver` に例外の扱いを渡す）と決め、その結果が貯まることを書く。2 と 4 の記述を 1 つにそろえ、壊れたクラスを持つ JAR の後ろに正常な JAR を置いたテストを確かめ方に加える | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-design/security-design.md > 1 の 2（JdkModuleTypeSolver） | 2 つの点で NFR5.4 の絞り込みが成り立つか不明。(1) `ReflectionTypeSolver(true)` の絞り込み（`JRE_ONLY`）は名前が `java.` か `javax.` で始まるものだけを通すので、wrapper の「`jdk.` のモジュール」は到達しない（`jdk.*` の型は解決されない）。(2) `ClassLoaderTypeSolver.tryToSolveType` は `ReflectionFactory.typeDeclarationFor(clazz, getRoot())` で作り、`getRoot()` は親をたどる。wrapper が内側の `ReflectionTypeSolver` に `setParent` を渡さないと、内側が根になり、JDK の型の中の型の参照が wrapper の絞り込みを通らない。また継承した `tryToSolveTypeInModule` も内側の `tryToSolveType` を直接呼ぶ | `jdk.` を扱うなら `ReflectionTypeSolver(Predicate)` で述語を渡し、扱わないなら記述から消す。wrapper が `setParent`・`tryToSolveTypeInModule` も包んで絞り込みを通すことを設計に書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-design/security-design.md > 5 性能（ResolutionCache）、logical-components.md > ResolutionCache | `CombinedTypeSolver`（3.28.2）は自前で `InMemoryCache` を持ち、失敗した名前も貯める（`tryToSolveType` の末尾）。「型の名前 → 解決の結果」の `ResolutionCache` はこれと重なる。何を新しく貯めるのか（メソッドの宣言 → 子の型の実装の一覧だけか）が曖昧で、NFR1.3 の単体テストが何を数えるのかも決まらない | 型の名前の表は既存のものを使うと明記し、`ResolutionCache` はメソッドの宣言ごとの結果だけを持つと範囲を絞る（または重ねる理由を書く） | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-design/security-design.md > 3（構文木の走査と型の解決） | u2 の構文木（`JavaParserStructureAnalyzer` の `new ParserConfiguration().setLanguageLevel(JAVA_25)`）は記号の解決の部品を持たないで作られている。これらの構文木で式を解決するには、`JavaSymbolSolver.inject(cu)` を各 `CompilationUnit` に行うか、`JavaParserFacade` を直接使う必要があるが、設計はどちらも書かない。前者は共有の構文木に `setData` する変更で、u2 の読み取り専用の前提に触れる。後者は `JavaParserFacade` が型の解決の部品ごとの静的な表を持つ点の扱いも要る | 解決の呼び出しの仕方（`inject` か `JavaParserFacade`）と、共有の構文木への影響・静的な表の扱いを決めて書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-design/logical-components.md > ArchUnit で足す規則 | security-design.md の 1 は「`Class.forName` に利用者の JAR を渡すこと」も ArchUnit で禁じると書くが、logical-components.md の規則の一覧にはない。そもそも「渡す先が利用者の JAR か」は ArchUnit では判定できない | 禁じる規則を `Class.forName`・`ClassLoader.loadClass` の使用そのものを `callgraph` で禁じる形にするか、その行を security-design から消して一覧と合わせる | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-design | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 要件 ID の対応は通る。上の指摘は対応の欠けではなく、設計が前提にする API の動きとの食い違い |
| JavaParser 3.28.2 / javassist 3.31.0-GA のソースの確認 | `Node.walk(PREORDER)` は `Stack` を使う反復で、非再帰の主張は成り立つ。`JarTypeSolver`・`JarClassPath`・`CombinedTypeSolver`・`ReflectionTypeSolver` は上の指摘のとおり | 走査の設計は妥当。JAR まわりの 3 点は設計の前提が API と合わない |

### Summary

走査を非再帰にする設計と、要件との対応は妥当。一方、zip bomb の確かめが実際に読む見方と別で、JAR を閉じる仕組みが API 上できず、壊れたクラスの扱いが `CombinedTypeSolver` の実際の動きと食い違う。Major が 3 件あるため NOT-READY。
