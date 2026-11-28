## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T20:06:49Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-requirements/security-requirements.md > NFR9.7（zip bomb 対策）、NFR9.6 | 「項目の展開後の大きさが 64 MB を超えるもの」「項目が 100,000 を超える」JAR を使わない、という要件の実装方法が書かれていない。実際の `JarTypeSolver`（3.28.2 のソース）は、コンストラクタで `classPool.appendClassPath(path)` を呼んで javassist に JAR を渡すだけで、項目を読むのは javassist が必要になったときである。ツール側は項目の大きさを見られない。zip の中央ディレクトリに書かれた大きさは偽装でき、`ZipEntry.getSize()` だけでは「展開後の大きさ」を保証できない。JAR の個数・合計の大きさ・開いたままのファイルの数の上限もなく、数百本の依存 JAR を渡す Spring Boot の実運用で資源の枯渇を防ぐ要件になっていない。 | NFR9.7 に、`JarTypeSolver` を作る前に行う事前検査を書く。`ZipFile` で項目数を数え、`.class` 項目を上限つきで実際に読んで展開後の大きさを測る。偽装された大きさに依存しない。あわせて、JAR 1 本の大きさ・全 JAR の合計・本数の上限を決め、超えたときは CLASSPATH_ENTRY_SKIPPED にする。解析が終わったら JAR を閉じる。検査の確かめ（中央ディレクトリの大きさを偽った JAR を含む）もテストに足す。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-requirements/security-requirements.md > NFR1.2 | 「約10万行でツール全体のヒープが 2 GB に収まる（`java -Xmx2g`）」は、上流のどこにも出てこない新しい数字である。requirements.md の NFR1 は「10分以内」だけで、A-02 は「メモリ 16GB 程度」である。しかも要件の書き方は「結果を貯める表は型の数・メソッドの数に比例する」だが、メモリの大半を占めるのは自前の表ではなく javassist の `ClassPool`（`JarTypeSolver` が持つ）が読んだクラスを貯める分と、全 JAR の `knownClasses`（クラス名の表）で、これは依存 JAR の全クラス数に比例し、ソースの型数には比例しない。これでは要件が測るものと実際に増えるものが合っておらず、2 GB が守れるか判断できない。 | 2 GB の根拠（A-02 からの導出か、新しい決定か）を書く。新しい決定ならその出どころを記録する。比例する対象を「ソースの型・メソッド数＋依存 JAR のクラス数」に直す。Build and Test で、依存 JAR を実際に渡した状態（`-Xmx2g`）での測定を確かめに入れる。守れない場合の扱い（上限を上げる、JAR の数を絞る）も決める。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-requirements/security-requirements.md > NFR5.4 | 「JDK の標準のクラスだけ」とあるが、`ReflectionTypeSolver(true)` の絞り込み（`JRE_ONLY`）は、名前が `java.` または `javax.` で始まるかだけを見る（3.28.2 のソース）。ツール自身のクラスパスに `javax.*` を持つライブラリが入れば、それも解決に混ざる。また、解析するのは実行中の JDK 25 であり、対象プロジェクトの Java の版とは限らない。確かめのテストは「ツール自身のクラスと同じ名前の型」だけで、この穴を見ない。 | 要件の書き方を「`java.*`・`javax.*` を実行中の JDK から解決する」に合わせて直す。`javax.*` で解決される型が JDK のモジュール由来のものだけであることを確かめるテストを足すか、既知の制限として書く。JDK の版の違いは制限として明記する。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u3-call-graph/nfr-requirements/tech-stack-decisions.md > 足す依存とライセンス | ライセンスの表は Maven Central の pom と合っている（javaparser-parent 3.28.2 が javassist 3.31.0-GA・guava 33.6.0-jre・checker-qual 3.55.1 を管理し、javassist は MPL 1.1・LGPL 2.1・Apache 2.0、checker-qual は MIT、symbol-solver-core は LGPL・Apache 2.0 の二重）。ただし guava の依存 5 件は版が「guava が決める版」のままで、既存の許可一覧にある `org.jspecify:jspecify` 1.0.1 と guava が求める版が一致するかも未確認である。「ネットワークの API を使わない」の確かめも「ArchUnit で見る」だけで、規則が具体的でない。 | Code Generation の最初のステップで、解決された版をすべて許可一覧に書く。jspecify の版の食い違いは Spring の依存の管理で揃える。guava の `com.google.common.net` などの使用を禁じる ArchUnit の規則を具体的に書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-requirements ...` | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 上流の NFR の対応づけに欠けはない。 |
| Maven Central の pom の確認（curl） | javassist 3.31.0-GA・guava 33.6.0-jre・checker-qual 3.55.1 は javaparser-parent 3.28.2 の管理と一致。guava の依存は 5 件。javassist は三重、checker-qual は MIT、symbol-solver-core は LGPL・Apache の二重。 | 版とライセンスの記述は事実と合う。Apache-2.0 を選べるので Mandated を満たす。 |
| `JarTypeSolver` / `ReflectionTypeSolver` 3.28.2 のソース | `JarTypeSolver` は `ClassPool.appendClassPath` を使い、クラスローダーで読み込まない（NFR5.3 の考えは成り立つ）。`JRE_ONLY` は `java.`・`javax.` の接頭辞だけを見る。 | NFR5.3 は成り立つ。NFR9.7 と NFR5.4 は上の指摘のとおり。 |

### Summary

型の解決の部品の選択、クラスファイルだけを読む方針（NFR5.3）、ライセンスの確認は、実際の pom とソースで裏づけられ、実装できる水準にある。Major は 2 件（NFR9.7 の zip bomb 対策の実装の手段がないこと、NFR1.2 の 2 GB の根拠と比例の対象が合っていないこと）で、READY の条件の範囲内だが、Code Generation の前に直すのが望ましい。
