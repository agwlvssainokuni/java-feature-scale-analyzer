## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29 (依頼文に `Date for this review:` の行がなかったため、実行環境の今日の日付を使った)
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | src/test/resources/fixtures/callgraph/multi-module/settings.gradle.kts:1、src/test/resources/fixtures/inputs/（gradle-multi・maven-multi・definitions の各ファイルの先頭のコメント）、src/test/java/cherry/fsa/suggest/TemplateWriterTest.java:34、src/test/java/cherry/fsa/ArchitectureRulesTest.java:73 | 「作った途中の段階の名前（u3・u4・u5）」がテスト側のコメントとフィクスチャに残っている。要件 FR4.4 の対象は `src/main` だけなので要件違反ではないが、「利用者にも読む人にも意味がない」という同じ理由が当てはまる | 今回は直さなくてもよい。直す場合は、コメントだけを今の振る舞いの説明に書き換える（ArchUnit の規則の本体は変えない）。直さないなら、その旨を code-summary の FR4.4 の行に書く | New |
| R-02 | Minor | docs/report-guide.md 7.3「AMBIGUOUS」の例（docs/report-guide.en.md も同じ） | 例のコード（`items.sort(Comparator.comparing(Item::name).thenComparing(Item::id, Comparator.reverseOrder()))`）を 0.1.4 の JAR で解析すると、`Item::id` が AMBIGUOUS になるだけでなく、外側の `items.sort(...)` も RESOLVER_ERROR の未解決として出る。文書は「AMBIGUOUS：Item::id」しか書いていないので誤りではないが、読者が同じ例を試すと行が 1 件多く見える | 例の下に「外側の `items.sort(...)` も RESOLVER_ERROR になることがある」と 1 行足す（日英とも）。急がない | New |

### 確かめたこと（観点ごと）

**1. 暗黙の close()（CallSiteCollector / implicitClose）**
- 宣言・`var`・`try (r)`・`try (this.f)`・型変数・複数の資源・`final` や注釈つきの資源・ラムダの中の資源は、ImplicitCloseEdgesTest が位置と呼び出し先の数まで確かめている。呼び出し元は囲むメソッドになる。
- 呼び出し箇所の ID は資源の宣言の節の始まり（行：列）で、資源どうしでも `new` の式とも重ならない。書かれた `r.close()` は別の位置にあるので二重にならない。
- `isVirtualCall`・`receiverTypeOf`・`Receiver` に IMPLICIT_CLOSE を足してあり、ソースの型は上書きへ広げ、JDK の型は外部の呼び出し、型が見つからなければ未解決（NOT_IN_SOURCE）になる。
- ビルド済みの 0.1.4 の JAR で、`interface Conn extends AutoCloseable {}`（close を再宣言しない）と `abstract class Base implements AutoCloseable`（close を持たない）を資源にした例を実行した。どちらもソースの実装の `close()` への辺ができ、機能の行数に入った。

**2. 抽象メソッドの宣言への辺（sourceCallee / isAbstract）**
- `isAbstract` は種類が METHOD で、static でも本体ありでも native でもないものだけを抽象とみなす。アノテーションの要素（`ANNOTATION_ELEMENT`）は種類で除かれる。default メソッドと外部の宣言は、これまでの経路のまま。
- 宣言を足す `TreeSet` は宣言と実装の重なりを取り除く。`dispatchTargetCount` は宣言を含めた数で、同じ呼び出し箇所のどの行も同じ値になる（AbstractDeclarationEdgesTest・SymbolSolverCallGraphBuilderTest・CallGraphEndToEndTest で確認）。
- 実装がないときは、宣言への辺と NO_IMPLEMENTATION の未解決が同じ呼び出し箇所に並ぶ。ラムダだけの実装は辺だけを作り、未解決にしない。仕様書 7.4 の 6 と report-guide 7.2 の記述と合っている。
- super の呼び出しは `isVirtualCall` が false なので従来どおり。

**3. テスト**
- 新しい 3 本のテスト（ImplicitCloseEdgesTest・AbstractDeclarationEdgesTest・CloseAbstractEndToEndTest）は、直す前のコードには IMPLICIT_CLOSE の辺も宣言への辺もないので、期待値の辺・呼び出し箇所の数・按分の値が一致せず失敗する作りになっている。直す前のコードでの失敗は、ここでは再現していない（作業ツリーを戻す操作をしないため）。`code-generation-plan` と code-summary の記録に頼った。
- 変えた既存の期待値 3 か所（`containsExactly(2,2)`→`(3,3,3)`、`Bank#pay() 2`→宣言を含めた 3 と `PaymentService#pay() 3`・`Gateway#send() 1` の追加、`hasSize(150)`→`200`）は、どれも抽象メソッドの宣言が 1 件ずつ増えることで説明できる。
- 総量の整合の確認（`assertExactReconciliation`）は、出力した値を正確な分数で足し直し、files.jsonl の合計と reconciliation.json の総量の両方と比べている。EQUAL_REACH と CALL_COUNT の両方で、機能ごとの値と行ごとの明細まで固定している。analyze → report の往復では、呼び出し箇所の行の数と未解決の件数が二重に数えられないことも確かめている。
- フィクスチャ 8 ファイルの先頭に Apache License 2.0 のヘッダー（著作者は agwlvssainokuni）がある。
- `./gradlew test --tests 'cherry.fsa.callgraph.*' --tests 'cherry.fsa.app.*' --offline` は成功した（出力なし、終了は正常）。

**4. 文言の修正**
- E1・E2（拡張子の文と `--config` の説明）は `ConfigFileReader` と 3 つのコマンドで直っている。E7〜E17 は表のとおりで、E14 は `UnresolvedCall` の Javadoc、E13・E12 などは Javadoc のみ。E18（`CallEdgeContributor`）は diff に含まれず、手を付けていない。
- `src/main` の差分から、コメントと Javadoc 以外の行だけを抜き出して見た。残ったのは暗黙の close() と抽象メソッドの変更、`--config` の説明文字列、拡張子の誤りの文、`TryStmt` の import だけで、ほかの振る舞いの変更は見つからなかった。利用者に見える文言の変更（`--config` の説明と拡張子の誤りの文）は E1・E2 の意図どおり。
- `src/main` に `u1`〜`u7` は残っていない（grep で 0 件）。

**5. 文書（日英）**
- 見出しの数は日英で一致している（report-guide は両方 46、specification は両方 93）。文書内のリンクとアンカーは、4 ファイルとも解けないものがなかった。
- 仕様書 7.4 の 5・6、7.8 の NO_IMPLEMENTATION の行、report-guide の 7.2・7.4・8 章周辺が新しい振る舞い（共存と `dispatchTargetCount`）に直っている。0.1.3 の性能の記録や「0.1.3 までは UNREACHED だった」という過去の事実は残している。
- **7.3 の例について（開発者の報告の確認）**：「例が 0.1.4 でも 0.1.3 でも再現しない」という報告は、コードと実行から見て当たらない。0.1.4 の JAR で小さなプロジェクトを解析した結果は次のとおり。
  - `Client client = new Client(); client.send("hi");`（依存 JAR なし）は、どちらも NOT_IN_SOURCE。
  - `Class.forName("demo.Main")` は DYNAMIC。`c.getMethod("run").invoke(this)` も DYNAMIC。
  - `Comparator.comparing(Item::name).thenComparing(Item::id, ...)` の `Item::id` は AMBIGUOUS。外側の `items.sort(...)` は RESOLVER_ERROR になる（上の Minor）。
  
  文書の例は正しいので、直す必要はない。

**6. 版**
- `build.gradle.kts` が 0.1.4。README・README.en.md・docs のコマンド例と版の表記は 0.1.4 になっている。`feature-scale-analyzer-0.1.3.jar` は、コマンドやインストールの例にも残っていない（残る 0.1.3 は性能の記録・版の比べなどの過去の事実だけ）。

**7. samples/self-analysis**
- `/Users/`・`/home/`・`C:\Users`・`/private/`・`/var/folders`・`agawa` を grep したが、samples 配下に 1 件もない。
- README の数値は `20261129T134614Z-7ed5aec3` の出力と一致した（ファイル 150・メソッド 921・呼び出し箇所 2,597・未解決 91・全体総量 14,773・ANALYZE 6,518.14・REPORT 3,410.27・SUGGEST_ENTRYPOINTS 2,564.81・基盤 2,175.91・UNREACHED 103.87／comment 170.71・到達の組 1,402）。旧い実行の出力は削除されている。
- 0.1.3 と 0.1.4 の比べは、同じ 0.1.4 のソースを両方の JAR で測ったと明記してある。未解決が同じ 91 件で、到達は増えただけという書き方は出力と矛盾しない。0.1.3 の JAR の列の値はこちらでは再現できなかった（その JAR を持っていない）。

**8. 制約**
- 新しい同梱ライブラリはなく、`build.gradle.kts` の変更は版だけ。`MethodResolutionLogic` は既存の JavaParser の一部。ネットワークへの接続は足していない。出力の形（列・フィールド）は変えていない。ArchitectureRulesTest はコメントも含め差分にない。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew test --tests 'cherry.fsa.callgraph.*' --tests 'cherry.fsa.app.*' --offline` | PASS | 呼び出しグラフと end-to-end のテストが、今の作業ツリーで通る |
| 0.1.4 の JAR を使った小さなフィクスチャの解析（`build/review-fixture` に置いた確認用で、レビューのためだけのもの） | 期待どおり | 暗黙の close() の継承の形と、文書 7.3 の 3 つの例を確かめた |
| 文書のアンカーの確認（4 ファイル） | 解けないリンクなし | 日英で見出しの数が一致 |
| `u1`〜`u7`・絶対パス・0.1.3 の JAR 名の grep | `src/main` と samples は 0 件 | テスト側のコメントに残る分は Minor に記載 |

### Summary

①②の実装は、既存の上書きの規則に素直に乗っており、宣言を含む `dispatchTargetCount`・NO_IMPLEMENTATION との共存・総量の整合まで、テストと文書とサンプルが互いに合っている。Critical と Major はなく、Minor が 2 件（テスト側に残る段階名のコメント、7.3 の AMBIGUOUS の例の補足）だけなので、このまま承認してよい。
