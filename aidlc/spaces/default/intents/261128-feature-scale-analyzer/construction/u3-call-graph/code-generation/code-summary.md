# Code Summary — u3-call-graph（到達解析②の完成）

計画：`code-generation-plan.md`（12 ステップ、すべて完了）。コミット：57c3360〜a5a5acb（ステップごとに 1 つ、`main`、push は未実施）。

## 結果

- `./gradlew clean check` が手元（macOS）で成功。テスト 413 件（失敗・飛ばしなし）、行カバレッジ 92.24%（callgraph 83.97%、reach 98.51%）。Spotless・Error Prone・依存の確認も成功。品質の目標は緩めていない。追加したテストの所要時間は約 5 秒（全体で約 11 秒）、テストのヒープは既定で足りた（`maxHeapSize` は変えていない）。

## ステップごとの中身

| Step | 中身 | 主なファイル |
|---|---|---|
| 1 | javaparser-symbol-solver-core 3.28.2 と推移的な依存（8 行を一覧に追加、ロックファイル更新） | `gradle/*`、`build.gradle.kts`、`gradle.lockfile` |
| 2 | 型の解決の部品の組み立て | `TypeResolution`・`SourceTypeSolver`・`JdkModulePredicate`・`SafeJarTypeSolver` |
| 3 | 依存 JAR の事前の確かめ、本数と合計の上限 | `JarInspector`、`cli/ClasspathExpander` |
| 4 | 型の階層と上書きの判定、貯める表 | `TypeHierarchy`・`ResolutionCache` |
| 5 | 再帰を使わない呼び出しの式の収集、合成のメソッド | `CallSiteCollector`・`SyntheticMethods` |
| 6 | グラフ作りの置き換え、未解決の理由、差し込み口 | `SymbolSolverCallGraphBuilder`・`FallbackResolver`・`CallEdgeContributor`・`CallGraphBuilder`・`CallGraph`・`UnresolvedCall` |
| 7 | 到達・暗黙の紐づけ・最短経路 | `reach/BreadthFirstReachabilityAnalyzer`・`ImplicitLinker`・`ShortestPaths`・`FeatureReach` |
| 8 | つなぎ込み（専用スレッドの上でグラフ作り） | `cli/AnalyzeCommand`、`app/FsaConfiguration` |
| 9 | ArchUnit の規則 3 つ | `ArchitectureRulesTest` |
| 10 | 前の Unit の直し（入力の誤りの表示の加工、Gradle のセミコロンと includeFlat、cloc の版の不一致で失敗） | `cli/InputErrorPrinter`、`scan/GradleSettingsReader`、`cloc/ClocComparisonTest` |
| 11 | end-to-end（フィクスチャ 10 個）、開いたファイルの数、回数で見る性能の確かめ | `app/CallGraphEndToEndTest`、`callgraph/ResourceUsageTest` |
| 12 | 全体の確認 | — |

## 依存のライセンスの確かめ（jar の中の表記と pom）

| 依存 | 版 | 根拠 | 選んだ側 |
|---|---|---|---|
| javaparser-symbol-solver-core | 3.28.2 | pom に LGPL-3.0 と Apache-2.0 | Apache-2.0 |
| javassist | 3.31.0-GA | pom と MANIFEST の Bundle-License に MPL-1.1・LGPL-2.1・Apache-2.0 | Apache-2.0 |
| guava | 33.6.0-jre | META-INF/LICENSE が Apache 2.0 | — |
| failureaccess | 1.0.3 | META-INF/LICENSE が Apache 2.0 | — |
| listenablefuture | 9999.0-empty-to-avoid-conflict-with-guava | 中身のない jar、親の pom が Apache-2.0 | — |
| error_prone_annotations | 2.47.0 | pom が Apache 2.0 | — |
| j2objc-annotations | 3.1 | pom が Apache-2.0 | — |
| checker-qual | 3.55.1 | pom と META-INF/LICENSE.txt が MIT | MIT |

guava は一覧で networkCapable を yes にした（`com.google.common.io.Resources` が URL を読む。使わないことを ArchUnit で確かめる）。jspecify は 1.0.1 のままで一覧と一致。

## 設計から外れた点・決めた点

- **callSiteId の列**：メソッドの呼び出しは、式の始まりではなくメソッドの名前の位置にした（u1 と同じ）。`a.b().c()` の2つの呼び出しの ID が同じになって (callSiteId, caller) の一意が崩れるため。BR2.1 の「式の始まり」と違う点。
- **モジュールの見分け方（BR1.3）**：`StructureResult` はモジュールを持たないので、ファイルのパスからソースの根を求め、末尾の `src/<セット>/java` を除いたものをモジュールとした。データモデルは変えていない。
- **型の名前の結果の表**：JavaParser の `InMemoryCache` は `WeakHashMap` で結果が消え、同じ名前を解き直すため、強い参照で持つ自前の表を `CombinedTypeSolver` に渡した（NFR1.3）。同じ FQCN がソースに複数ある名前は貯めない。
- **上書きの判定**：BR4.1 の型引数の当てはめは、常に規則（構文木と u2 のシグネチャ）で判定する（部品の結果は使わない側）。
- **書かれていない既定・正準のコンストラクタ**：`new X(...)` の引数の数が合い、同じ数の引数のコンストラクタが書かれていなければ、合成の `X#<init>` への呼び出し。enum 定数の作成は `E#<clinit>()` からのコンストラクタの呼び出し。
- **externalCallCount**：式ごとに 1 と数える（初期化の呼び出し元の数は掛けない）。ソースの型の暗黙のメンバー（`values()`・record の読み出し）も外部に数える。
- **BR4.3 のただし書き**：無名・ローカルクラスが実装した型と、ラムダ・メソッド参照があるソースの関数型インターフェースは NO_IMPLEMENTATION にしない。
- **親の `<clinit>` への辺**：TypeUnit の supertypes の先頭がソースのクラスのときだけ。

## 前の Unit のテストの期待値の変更（`AnalyzeEndToEndTest`、理由はコメントに記載）

- Step 6：JDK の呼び出しが外部の呼び出しになり、`new OrderLine(...)` が合成の正準コンストラクタへの呼び出しになったため、未解決 6 → 0 件、呼び出し箇所 3 → 4 件。
- Step 7：呼び出し元のない OrderController の DI コンストラクタが2つの機能へ IMPLICIT_CLASS_FALLBACK で紐づき、機能別の値が変わった（ORDER_CANCEL code 14.19 → 16.57、ORDER_PLACE 20.78 → 23.16、UNREACHED 11.02 → 6.27）。総量の整合は OK のまま。

## レビュー（1回目）の後の直し

- 3dde059：`Type::new` を `Type#<init>(...)` への呼び出しにする（関数型の引数で選ぶ。JDK の型は外部、`T[]::new` は呼び出しにしない）。
- ca2cb25：JDK・依存 JAR の上書きできるメソッドに解決された呼び出しも、ソースの実装へ広げる（実装がないときだけ外部）。
- bd94e8a：自前の解決は、すべての引数の型が分かり型が合うときだけ採用する（名前と引数の数だけで決めない）。依存 JAR なしの `record(bank.withdraw())` の理由を AMBIGUOUS から NOT_IN_SOURCE に（期待値の変更）。
- 8df7838：受け手の型が分かるときは RECEIVER_UNKNOWN にしない（RESOLVER_ERROR か NOT_IN_SOURCE）。
- 258a3ab：受け手の宣言の型が `java.lang.Object`（範囲のない型変数を含む）なら上書きへ広げず外部の呼び出しに（ご本人の判断）。範囲のある型変数は、範囲の型を受け手として広げる。
- 規則（rules.md の BR1.1・BR1.2・BR2.1）を上の動きに合わせて改めた。
- 残る限界：自前の解決は基本の型を広げる変換（int → long）を扱わず AMBIGUOUS にする。`Type::new` は可変長の引数のコンストラクタを選ばない。

## 使い方の説明に書くこと（u7 へ申し送り）

- 受け手の型が `Object`（範囲のない型変数を含む）の呼び出しは、ソースの上書き（`toString`・`equals`・`hashCode` など）へ広げない。そのため、`Object` の型でしか呼ばれない上書きは未到達になる（ご本人の判断。未解決や診断には出ない）。

## 残っている課題

- enum 定数の本体の型から enum の `<clinit>` への辺は張っていない。`<clinit>` は static の初期化のコードがある型にだけ置く。
- `InputErrorPrinter` で理由も 200 文字で切るので、長いパスを含む理由は末尾が欠けることがある。
- 3 OS の CI は push していないため未確認。約10万行での性能は Build and Test で測る。
