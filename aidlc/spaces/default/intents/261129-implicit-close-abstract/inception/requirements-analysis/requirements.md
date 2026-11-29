# Requirements — 暗黙の close() と抽象メソッドの宣言の修正（bugfix、v0.1.4）

元の依頼：「①と②を bugfix で直して。あと誤記あったら修正。 0.1.4 に。」（`project-description`）
- ①：try-with-resources が暗黙に呼ぶ `close()` への辺がない。
- ②：インタフェースの抽象メソッドの宣言が、呼ばれていても到達にならない。実装がラムダのときは、呼び出しが何も記録されない。

答え：`requirements-analysis-questions.md`（Q1：A、Q2：A、Q3：A）。
コードの資料：`inception/reverse-engineering/developer-scan.md`（原因・影響・誤記の一覧 E1〜E20）、`aidlc/spaces/default/codekb/java-feature-scale-analyzer/`。

## 依頼の分析

- **目的**：呼ばれているのに未到達になっている 2 種類のメソッド（暗黙の `close()`、抽象メソッドの宣言）を到達にする。これにより、機能の値と未到達の枠を、実際のコードの使われ方に近づける。あわせて、文とコメントの誤記をなくす。
- **種類**：不具合の修正と、文・コメント・文書の誤記の修正。
- **範囲**：
  - `callgraph/CallSiteCollector.java`・`callgraph/SymbolSolverCallGraphBuilder.java`（必要なら `TypeHierarchy.java`）
  - 誤記のあるソース（`cli`・`core`・`callgraph` の Javadoc とメッセージ）
  - `README.md`・`README.en.md`、`docs/specification*.md`・`docs/report-guide*.md`
  - 版（`build.gradle.kts`）、`samples/self-analysis/`
- **原因①**：`CallSiteCollector#walk`（`CallSiteCollector.java:291-312`）が、try-with-resources の資源を呼び出しの式として集めない。
- **原因②**：`SymbolSolverCallGraphBuilder.Builder#sourceCallee`（`SymbolSolverCallGraphBuilder.java:1045-1066`）が、本体のある実装（`TypeHierarchy#dispatchTargets`）にだけ辺を作る。実装がないときは、ソースにラムダかメソッド参照があると何も記録しない（`TypeHierarchy#mayBeImplementedAnonymously`、335〜347 行）。

## 機能の要件

- **FR1 暗黙の `close()` の呼び出しを記録する**（Q2：A）
  - **FR1.1** try-with-resources の資源ごとに、資源の静的な型の、引数のない `close()` への呼び出しを 1 つ記録する。
    - 資源の静的な型は、宣言の形では宣言の型、`var` では初期化の式の型、`try (r)`・`try (this.f)` では式の型とする。
    - 呼び出し元は、資源の式を囲むメソッドとする。ラムダ・無名クラス・ローカルクラスの中なら、今の決まりどおり囲むメソッドにする。
    - 呼び出し箇所の位置は、資源の式の始まりとする。資源が複数なら、資源ごとに別の呼び出し箇所にする。
    - catch・finally の有無や、閉じる順は関係しない。
  - **FR1.2** 呼び出し先は、書かれた `r.close()` と同じ規則で決める。
    - ソースの型が `close()` を宣言していれば、そのメソッドへの辺にし、上書きへ広げる。final のクラスなら広げない。
    - `close()` がソースの外にあるもの（JDK・依存 JAR の型）は、ソースの子の型が上書きしていればその上書きへの辺、そうでなければ外部の呼び出しとして数える。
    - 型が分からないときは、明示の呼び出しと同じく未解決（NOT_IN_SOURCE など）として記録する。
  - **FR1.3** `dispatchTargetCount` は、ほかの式と同じく、その呼び出し箇所の呼び出し先の数にする。
  - **FR1.4** 端の形（R-05）：
    - 資源の型が型変数（`<T extends AutoCloseable>` の `T`）のときは、上限の型の `close()` を呼び出し先にする（上限がソースの型なら辺、ソースの外なら外部の呼び出し）。
    - 資源の型の `close()` が、ソースのインタフェースや抽象クラスの抽象メソッドのときは、FR1 と FR2 を合わせて扱う。つまり、宣言への辺と、ソースの実装への辺の両方を作る。
    - `final` や注釈の付いた資源の呼び出し箇所の位置は、資源の宣言の節の始まり（修飾子を含む。JavaParser の節の begin）とする。
- **FR2 抽象メソッドの宣言への辺を作る**（Q1：A）
  - **FR2.1** 静的に決まった呼び出し先が、本体のないソースのメソッドのときは、その宣言も呼び出し先に加える。仮想の呼び出しの場合も、メソッド参照の場合も同じ。本体のないソースのメソッドとは、インタフェースの抽象メソッドと、抽象クラスの抽象メソッドのこと。本体のある実装への辺（上書きへの広げ）は、今のまま残す。
  - **FR2.2** `dispatchTargetCount` は、宣言を含めた呼び出し先の数にする（同じ呼び出し箇所の行の数と同じ値）。
  - **FR2.3** 本体のある実装がソースに 1 つもないときの扱い：
    - 宣言への辺を作ったうえで、今までどおり NO_IMPLEMENTATION の未解決も記録する。このとき、同じ呼び出し箇所が `callsites.jsonl` と `unresolved.jsonl` の両方に出る。
    - ラムダかメソッド参照で実装されうるとき（`mayBeImplementedAnonymously`）は、今と同じく未解決にしない。宣言への辺だけを作り、「何も記録しない」はなくす。
  - **FR2.4** default メソッド、ソースの外の型（`Runnable#run` など）の宣言への呼び出し、本体のあるメソッドへの呼び出しの結果は変えない。
  - **FR2.5** 端の形（R-05）：
    - 足す宣言は、静的に解決された宣言とする。受け手の型が親のインタフェースのメソッドを受け継いでいるだけなら、その親の宣言になる。
    - 抽象メソッドを持つ enum の抽象メソッドも「本体のないソースのメソッド」として扱い、宣言への辺を作る。
    - `Object` のメソッド（`equals` など）を再宣言したインタフェースへの呼び出しは、静的な呼び出し先がそのインタフェースの宣言になるので、宣言への辺を作る。
- **FR3 再発を防ぐテスト**（bugfix の決まり）
  - **FR3.1** ① について、次の形で、資源の型の `close()` への辺（またはその上書きへの辺）ができることを確かめる。
    - 宣言の形、`var`、`try (r)`、複数の資源、catch・finally つき、ラムダの中
    - ソースの子の型が `close()` を上書きするもの
    - 資源の型の `close()` がソースのインタフェースの抽象メソッドのもの（宣言と実装の両方への辺）
  - **FR3.2** ① について、JDK の型の資源は外部の呼び出しとして数えられ、型が見つからない資源は未解決になることを確かめる。
  - **FR3.3** ② について、次の呼び出しで宣言への辺ができ、宣言が到達することを確かめる。
    - インタフェースの抽象メソッド（実装が複数のもの、実装がないもの、ラムダだけで実装されるもの）
    - 抽象クラスの抽象メソッド
    - 抽象メソッドへのメソッド参照
    - 親のインタフェースから受け継いだ抽象メソッドの呼び出し（親の宣言への辺）
    - 抽象メソッドを持つ enum の抽象メソッドの呼び出し
  - **FR3.4** ② について、実装がないときに NO_IMPLEMENTATION も残ること、ラムダだけのときに未解決にならないこと、`dispatchTargetCount` が宣言を含む数であることを確かめる。
    - あわせて、同じ呼び出し箇所が辺と NO_IMPLEMENTATION の両方に出る入力で、analyze から report（中間データの読み直し）までを通すテストを足す（R-03）。
    - そのテストで確かめること：report が中間データを読めること、要約の呼び出し箇所の数が `callsites.jsonl` の呼び出し箇所 ID の数と一致すること、未解決の件数が `unresolved.jsonl` の行の数と一致すること（二重に数えない）、総量の整合が OK であること。
  - **FR3.7** 総量の整合（R-04、team.md の Testing Posture のとおり先に書く）：①②を含む小さなフィクスチャで、EQUAL_REACH と CALL_COUNT のそれぞれについて、次の 2 つを確かめるテストを修正の前に書き、直す前のコードで失敗することを確かめてから直す。
    - 「各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量」が正確な分数で成り立つこと。
    - 宣言と `close()` の行が機能に入ること（期待値を書く）。
  - **FR3.5** 直す前のコードで、FR3.1・FR3.3・FR3.7 のテストが失敗することを確かめる。
    - 確かめ方：再発を防ぐテストを書いた後、直す前のコードのまま `./gradlew test --tests 'cherry.fsa.callgraph.*'` を実行し、失敗したテストの名前を code-summary に書く。
    - 失敗している状態はコミットしない（テストと修正を 1 つのコミットにする）。
  - **FR3.6** 今の振る舞いを確かめている既存のテストは、新しい振る舞いに合わせて期待値を直す。変える期待値は、①②の変更で説明できるものだけとし、1 つずつ code-summary に書く。
    - 該当するもの：`SymbolSolverCallGraphBuilderTest#interfaceCallsExpandToImplementationsOrNoImplementation`、同 `#typeNamesAndOverrideListsAreResolvedOnlyOnce`、`CallGraphEndToEndTest#interfaceAndParentCallsReachAllImplementations`。
    - 按分の end-to-end の期待値は変えない。変わるなら止まって原因を調べる。
- **FR4 ソースの誤記を直す**（Q3：A、developer-scan.md の E1・E2・E7〜E17）
  - **FR4.1** 設定ファイルの拡張子の誤りの文（`ConfigFileReader.java:125`）を、今の振る舞い（`.yaml`・`.yml`・`.json` を読む）に合わせる。`--config` の説明（`AnalyzeCommand.java:124`・`ReportCommand.java:88`・`SuggestEntrypointsCommand.java:85`）も同じにする。設定ファイルを読む振る舞いは変えない。
  - **FR4.2** `core`・`callgraph` の Javadoc の、今の振る舞いと合わない古い記述を、今の振る舞いに合わせて直す。対象は developer-scan.md の「誤記・古い記述の一覧」の表の E7〜E17 のすべての行（ファイルと行はその表のとおり）で、1 つずつ code-summary に「直した／直さない（理由）」を書く。
    - コメントだけの変更で、振る舞いは変えない。
  - **FR4.3** E18（`CallEdgeContributor` の「本番の構成では 1 つも登録しない」）は誤りではないので直さない。
  - **FR4.4** 作った途中の段階（Unit）の名前 `u1`〜`u7` は、利用者にも読む人にも意味がないので、`src/main` のコメントからすべて取り除くか、今の振る舞いの説明に書き換える（R-06）。経緯だけを書いたもの（「u3 で追加」「u1 の〜を置き換える」、`DiagnosticKind` の「(u4)」「(u5)」など）も同じに扱う。
    - 合否：`grep -rnE '(^|[^A-Za-z0-9_])u[1-7]([^0-9]|$)' src/main/java`（日本語の文字が続く「u1では」にも当たる式） が 0 件。0 件にできないものがあれば、その行と理由を code-summary に書く。
- **FR5 文書を直す**（E3〜E6・E19・E20）
  - **FR5.1** `README.md`・`README.en.md`：
    - 設定ファイルの見出しを「YAML / JSON」にする（E3）。
    - 出力の表の `reconciliation.json` と `intermediate/` に「`--format` によらず必ず書く」を足す（E5）。
    - 日本語だけの文の範囲（`--help`、入力の誤り・引数の誤り・内部エラーの文）を正しく書く（E6）。
  - **FR5.2** `docs/specification.md`・`.en.md` と `docs/report-guide.md`・`.en.md`：①②の今の振る舞いを書いた箇所を、直した後の振る舞いに書き換える（E4・E19）。
    - 対象：式の種類の表、宣言への辺、`dispatchTargetCount`、NO_IMPLEMENTATION、未到達のよくある原因、例、既知の限界、よくある質問
  - **FR5.2a** 仕様書の設定ファイルの拡張子の記述（E4、`docs/specification.md`・`.en.md` の 360 行付近）を、`.yaml`・`.yml`・`.json`（大文字と小文字を区別しない。`.csv` と知らない拡張子は誤り）に直す（R-02）。
    - 合否：エラーの文（FR4.1）・`--config` の説明・README の見出し（E3）・仕様書の日英で、受け付ける拡張子の書き方がそろっていることを grep で確かめる。
  - **FR5.2b** 仕様書の 7.4・7.8（日英）に、次の 2 つを書く（R-03）。
    - 同じ呼び出し箇所が辺と NO_IMPLEMENTATION の未解決の両方に出ること。
    - そのときの `dispatchTargetCount` は宣言だけを数えた 1 であること。
  - **FR5.3** 文書の版の表記を 0.1.4 にする（E20）。過去の事実（性能の記録、版の比べの表）は変えない。
  - **FR5.4** 合否：日本語版と英語版で同じ内容が直っていることを、見出しと表の行の対応で確かめる。文書の中のリンクとアンカーがたどれることも確かめる。
- **FR6 版を 0.1.4 にする**
  - `build.gradle.kts` の `version` を `0.1.4` にし、`printVersion`・JAR の名前・`--version`（`fsa 0.1.4`）で確かめる。
  - README とサンプルの README のコマンドとインストールの例の版を 0.1.4 にする（リリースの手順の「次の版の例」は変えない）。
  - 合否：3 つの README のコマンドとインストールの例に `feature-scale-analyzer-0.1.3.jar` が残らないことを grep で確かめる（過去の版を比べる表は除く）。
- **FR7 サンプルを計測し直す**
  - 0.1.4 の JAR で、サンプル（定義はいまのまま）を計測し直し、前の出力を消して入れ替える。
  - 絶対パスを `<repo>` に置き換え、手元のパス・ユーザー名が残らないことを確かめる。
  - `samples/self-analysis/README.md` の数字と「残る未到達」の説明を直し、0.1.3 との違いを書く。
  - 合否（R-07）：README の表の値が、コミットする出力の `result/features.csv`・`result/buckets.csv` の値（表示の丸め）と一致すること、出力の `reconciliation.json` が整合 OK であることを確かめる。

## 非機能の要件

- **NFR1 直ったことの合否**（R-01・R-04・R-07）。比べは、同じ 0.1.4 のソース（サンプルの定義はいまのまま）を、0.1.3 の JAR と 0.1.4 の JAR で計測して行う（ソースの変更が比べに混ざらないようにするため）。
  - (1) FR3 のテストが通る。
  - (2) 0.1.4 の JAR の `reach.jsonl` に、次が含まれる。
    - ①の 3 メソッド（`TypeResolution#close()`・`CsvReportWriter$Csv#close()`・`IntermediateRecordWriter$JsonLines#close()`）
    - 付録の「②で到達になる 29 メソッド」（developer-scan.md の節「自己計測（`samples/self-analysis/`）への影響の見込み」の一覧と同じ）
  - (3) `cherry.fsa.definition.DocumentNode#column()` は、0.1.4 の JAR の `reach.jsonl` に含まれず、`callsites.jsonl` の呼び出し先としても現れない。
  - (4) UNREACHED の code（`result/buckets.csv` の UNREACHED の行の code の値。分数を足したもの）が、0.1.4 の JAR では 0.1.3 の JAR の値より 63 行以上少ない。63 行は ①の 25 行と②の 38 行のメソッドの中の行の合計。
  - (5) 0.1.3 の JAR で到達していたメソッド（機能とシグネチャの組）は、0.1.4 の JAR でもすべて到達している（到達の集合は増えるだけ）。
  - (6) 0.1.4 の JAR の自己計測で、`reconciliation.json` の差が 0（正確な分数で 0。許容誤差なし）である。
- **NFR2 既存の品質の関門がすべて通る**：`./gradlew check` が 3 OS の CI で通る（Spotless・Error Prone・依存の一覧・checkNotice・全テスト・bootJarTest・行カバレッジ 80%）。基準は下げない。
- **NFR3 通信しない・読み込むものを変えない**：型の解決の部品と、読み込むものは変えない。ArchUnit の規則は変えずに通る。
- **NFR4 性能が大きく悪くならない**：公開 OSS（mall＋apollo）の analyze で、経過時間とヒープの最大（GC の前の値の最大）が、前回（0.1.3 の 10.64 秒・1,013 MB）の 1.5 倍以内（15.96 秒・1,520 MB 以内）。
  - 測り方（R-07）：前の作業（`261129-enum-ctor-cleanup/construction/build-and-test/performance-test-instructions.md`）と同じ機械・条件・入力で測る（Apple M2・16 GB、Temurin 25、`-Xmx4g`、同じコミットの mall・apollo）。analyze を 2 回測り、どちらも基準の内側であることを見る。
  - 基準を超えたら、もう 2 回測ってぶれかどうかを見る。2 回とも超えたら原因を調べ、ご本人に判断を求める（基準は下げない）。
- **NFR5 同じ入力で同じ結果**：同じ入力で 2 回解析し、runId と日時を除いて出力が一致する。

## 制約

- Java 25、JavaParser 3.28.2、Gradle 9.9.2。新しい同梱のライブラリは足さない。
- 中間データと結果のファイルの形（項目）は変えない。変わるのは行の数と値だけ。
- コミットは日本語で `main` へこまめに行う。失敗するテストだけのコミットは `main` に入れない。push は確かめの区切りの後に行う。

## 前提

- 型の解決の部品で、資源の静的な型と、その型の引数のない `close()` を決められる（developer-scan.md の直し方の候補 1）。決められない形があれば、止まってご本人に判断を求める。
- ②の変更で按分の end-to-end のフィクスチャの期待値は変わらない（それらのフィクスチャに、インタフェース・抽象メソッド・try-with-resources がない）。

## 範囲の外

- 未到達のそのほかの要因：static メソッドだけのクラスの private コンストラクタ、テストからだけ使う補助、ラムダの中の型の推論の制約、ライブラリから呼ばれるメソッド（`compareTo` など）。
- `mayBeImplementedAnonymously` の判定の範囲を狭めること（ソースのどこかにラムダがあれば、抽象メソッドが 1 つのインタフェースすべてに当たる）。今回は、宣言への辺を作ることで到達の取りこぼしだけを直す。
- 定数だけの enum のファイルのメソッド外の行の扱い。

## 付録：②で到達になる 29 メソッド（NFR1 (2)）

developer-scan.md の節「自己計測（`samples/self-analysis/`）への影響の見込み」より。いずれも `cherry.fsa` の下：

`allocation.AllocationEngine#allocate`、`callgraph.CallEdgeContributor#contribute`、`callgraph.CallGraphBuilder#build`、`callgraph.FallbackResolver$ArgumentTypes#isAssignable`・`#typeOf`、`callgraph.TypeHierarchy$Matcher#own`、`cli.VerboseLogging#enable`、`definition.DefinitionLoader#loadEntrypoints`・`#loadPlatformRules`、`definition.DocumentNode#line()`、`linecount.LineClassifier#classify`、`reach.ReachabilityAnalyzer#analyze`、`report.ReportWriter#write`、`run.IntermediateRecordReader$RecordFactory#create`、`run.IntermediateRecordWriter$RecordBody#write`、`run.RunStore#createRun`・`#readIntermediate`・`#writeDiagnostics`・`#writeIntermediate`・`#writeIntermediateFrom`、`scan.ProjectScanner#scan`、`structure.StructureAnalyzer#analyze`、`suggest.EntrypointSuggester#suggest`・`#writeTemplate`、`suggest.FileOps#createFile`・`#createLink`・`#delete`・`#newOutputStream`・`#write`。

## 要件の出どころ

| ID | 出どころ |
|---|---|
| FR1・FR1.1〜FR1.4 | 元の依頼（①）、Q2（A）、developer-scan.md ① |
| FR2・FR2.1〜FR2.5 | 元の依頼（②）、Q1（A）、developer-scan.md ② |
| FR3・FR3.1〜FR3.7 | org.md の Testing Posture（bugfix の決まり）、developer-scan.md の影響を受けるテスト |
| FR4・FR4.1〜FR4.4 | 元の依頼（誤記）、Q3（A）、developer-scan.md の E1・E2・E7〜E18 |
| FR5・FR5.1〜FR5.4（FR5.2a・FR5.2b を含む） | 元の依頼（誤記）、developer-scan.md の E3〜E6・E19・E20 |
| FR6 | 元の依頼（0.1.4） |
| FR7 | ①②で自己計測の値が変わるため、前の作業の絶対パスの決まり |
| NFR1 | 元の依頼、developer-scan.md の自己計測の見込み、要件のレビュー R-01・R-04・R-07 |
| NFR2 | team.md の Testing Posture・Code Style |
| NFR3 | project.md の Forbidden |
| NFR4 | 前の作業の性能の要件と測った値（261129-enum-ctor-cleanup の test-results.md） |
| NFR5 | 最初の作業の要件（再現性） |
