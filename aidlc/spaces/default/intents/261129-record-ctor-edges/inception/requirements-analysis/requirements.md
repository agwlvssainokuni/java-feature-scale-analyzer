# Requirements — record のコンストラクタの辺の修正（bugfix）

元の依頼：このプロジェクト自身の計測（v0.1.1、`samples/self-analysis/`）で、ソースにコンストラクタを書いた record 77 個のうち 68 個のコンストラクタに呼び出しの辺がなく、到達したメソッドの中の `new MethodUnit(...)` なども辺にも未解決にもならず消えている。原因を突き止めて直し、再発を防ぐテストを足し、サンプルを計測し直して v0.1.2 として出す（`project-description`）。
答え：`requirements-analysis-questions.md`（Q1：A、Q2：A）。版は 0.1.2（ご本人）。
コードの資料：`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md`（既知の不具合）、`inception/reverse-engineering/developer-scan.md`。

## 依頼の分析

- **目的**：compact constructor を持つ record のコンストラクタの呼び出しを呼び出しグラフに載せ、到達と機能別の規模を正しくする。同じ種類の取りこぼし（ソースのコンストラクタに結び付けられない呼び出し）を、黙って外部の呼び出しに数えず、見えるようにする。
- **種類**：不具合の修正（bugfix）とサンプルの計測し直し。
- **範囲**：`callgraph/SymbolSolverCallGraphBuilder.java`（`Builder#resolved`）とその周り、関係するテストとフィクスチャ、版（`build.gradle.kts`）、`samples/self-analysis/`、README の版の記述。
- **原因**：JavaParser 3.28.2 の `JavaParserRecordDeclaration#getConstructors()` は compact constructor（`CompactConstructorDeclaration`）をコンストラクタとして集めず、正規のコンストラクタとして `CanonicalRecordConstructor`（`toAst()` が空）を足す。`resolved()`（663〜699 行）はこれをソースのシグネチャに結び付けられず、698 行の `externalCalls++` で黙って外部の呼び出しに数える。record の中の `this(...)` は JavaParser の解決が失敗して自前の解決に回るため、compact constructor への辺ができる。

## 機能の要件

- **FR1 record の暗黙の正規のコンストラクタへの解決を、compact constructor に結び付ける**（Q1：A）
  - **FR1.1** `new R(...)` の解決結果が、ソースの record `R` の、ソースの位置を持たない正規のコンストラクタのとき、`R` の compact constructor（`R#<init>(部品の型)`、構造の解析が記録したシグネチャ）への辺を作る。シグネチャは構造の解析と同じ名前で引く（構造の解析と呼び出しグラフで名前が食い違わない）。部品の型がジェネリクスの型（`List<String>`・型変数）・可変長引数・配列・入れ子の型のときも、構造の解析と同じ規則（型の消去の後の型の FQCN、可変長引数は配列、入れ子の型は `$` でつなぐ）で引き、FR4.6 のテストで確かめる。
  - **FR1.2** 仮想の呼び出しとしては扱わない（コンストラクタの呼び出しなので、下位の型へ広げない）。
  - **FR1.3** compact constructor を持たない record（コンストラクタを書いていない、または正規の形の通常のコンストラクタを書いた record）、`Type::new`、record の中の `this(...)` の、いまの結果は変えない。とくに、コンストラクタを書いていない record への `new` は、いまと同じく合成のコンストラクタ（`SyntheticMethods`）への辺のままで、FR2.1 の未解決にはならない（FR4.7 のテストで確かめる）。
- **FR2 ソースの型のコンストラクタの取りこぼしを見えるようにする**（Q1：A）
  - **FR2.1** 解決結果がソースの型のコンストラクタなのに、ソースのシグネチャ（合成のコンストラクタを含む）に結び付けられなかったときは、外部の呼び出しに数えず、未解決の呼び出しとして記録する。理由の種類は既存の `NOT_IN_SOURCE` にする（新しい種類は足さず、出力の形を変えない）。診断のメッセージは `NOT_IN_SOURCE(unmapped source constructor <型の FQCN>): 式` の形にし、ほかの `NOT_IN_SOURCE` と見分けられるようにする。この形を code-summary と README に書く。
  - **FR2.2** 直した後のこのプロジェクト自身の計測で、FR2.1 の未解決（診断のメッセージが `NOT_IN_SOURCE(unmapped source constructor` で始まるもの）が 0 件になり、サンプルの README の未解決の内訳に「0 件」と書く（今回の不具合以外の取りこぼしがあれば、件数と見本を README に書き、止まってご本人に判断を求める）。
- **FR3 入れ子の record の `this(...)`**（Q2：A）
  - **FR3.1** クラスの中に入れ子になった record の、`this(...)` と `new` の解決先を確かめるテストを足す。外側のクラスのコンストラクタに解決されていたら、その record のコンストラクタに解決されるよう直す。
- **FR4 再発を防ぐテスト**（bugfix の決まり）
  - **FR4.1** compact constructor を持つ record の `new` から compact constructor への辺ができる。
  - **FR4.2** compact constructor と、`this(...)` で委ねる別の形のコンストラクタの両方を持つ record（`MethodUnit` の形）で、2 つの形の `new` がそれぞれ正しいコンストラクタへの辺になる。
  - **FR4.3** 外部の呼び出しの数（`externalCallCount`）を、下限ではなく等号で確かめる（黙って外部に数えられる取りこぼしを見つけられるように）。
  - **FR4.4** end-to-end の到達で、compact constructor の行が機能に入る。
  - **FR4.5** 直す前のコードでは FR4.1〜FR4.4 のテストが失敗することを確かめる。
  - **FR4.6** ジェネリクスの型・可変長引数・配列・入れ子の型を部品に持つ compact constructor の record の `new` で、compact constructor への辺ができる。
  - **FR4.7** コンストラクタを書いていない record の `new` は、合成のコンストラクタへの辺のままで、未解決にならない。
  - **FR4.8** ソースの型のコンストラクタに結び付けられない解決をわざと起こし（テスト用の型の解決の部品で、ソースの位置のないコンストラクタを返す など）、外部の呼び出しに数えられず、FR2.1 の未解決（`NOT_IN_SOURCE`、メッセージの形どおり）が 1 件記録されることを確かめる。
- **FR5 既存のテストの期待値**：不具合の症状（外部の呼び出しの数・欠けた辺・少ない到達）を期待値にしていたものだけを正しい値に直し、テストのコメントと code-summary に理由を書く。それ以外が変わったら止まって原因を調べる（前の作業と同じ決まり）。
- **FR6 版を 0.1.2 にする**（ご本人）。`build.gradle.kts` の `version` を `0.1.2` にし、`printVersion`・JAR の名前・`--version`（`fsa 0.1.2`）で確かめる。README のインストールの例の版も直す。
- **FR7 サンプルを計測し直す**
  - **FR7.1** 0.1.2 の JAR で `samples/self-analysis/fsa.yaml` を計測し直し、前の出力を消して入れ替える。絶対パスを `<repo>` に置き換え、手元のホームディレクトリのパス・ユーザー名が残らないことを確かめる（前の作業の FR5.5 と同じ）。
  - **FR7.2** `samples/self-analysis/README.md` の数字（機能別の規模・未到達・未解決の内訳・版）を直し、0.1.1 と 0.1.2 の違い（record のコンストラクタの辺）を書く。

## 非機能の要件

- **NFR1 不具合が直る**：合否の基準は次の4つ（4 つ目はサンプルの README に「FR2.1 の未解決 0 件」と書かれていること）。(1) このプロジェクト自身の計測で、ソースの record の compact constructor のうち、ソースの中で `new` されているものすべてに辺がある（`new` されていないもの・互換用でどこからも呼ばれないものは除く）。(2) FR2.1 の未解決が 0 件。(3) 未到達（UNREACHED）の code が、0.1.1 のサンプル（1,630.44 行）より 500 行以上減る（見込みは約 930 行）。
- **NFR2 既存の品質の関門がすべて通る**：`./gradlew check`（Spotless・Error Prone・依存の一覧・checkNotice・全テスト・bootJarTest・行カバレッジ 80%）が 3 つの OS の CI で通る。基準は下げない。
- **NFR3 通信しない・読み込まない**：型の解決の部品と読むものは変えない。ArchUnit の規則（`onlyTypeResolutionAttachesASymbolResolver` を含む）は変えずに通る。
- **NFR4 性能が大きく悪くならない**：公開 OSS（mall＋apollo、142,971 行）の analyze で、経過時間とヒープの最大（GC のログの「前の値」の最大）が、どちらも前回（11.89 秒・943 MB、`-Xmx4g`）の 1.5 倍以内（17.84 秒・1,415 MB 以内）。これを満たせば、元の目標の「10 分以内」も満たす。超えたらもう 1 回測り、2 回とも超えれば原因を調べてご本人に判断を求める（基準は下げない）。
- **NFR5 同じ入力で同じ結果**：同じ入力で 2 回解析し、runId と日時を除いて出力が一致する。

## 制約

- Java 25、JavaParser 3.28.2、Gradle 9.9.2。新しい同梱のライブラリは足さない。
- コミットは日本語で `main` へこまめに。失敗するテストだけのコミットは `main` に入れない。push は確かめの区切りの後。

## 前提

- 構造の解析の compact constructor のシグネチャ（`MethodCollector.java` 147〜158 行）は正しく、変えない。
- 直すと、辺・到達・外部の呼び出しの数（減る）・end-to-end の期待値・自己計測の未到達が変わる。

## 範囲の外

- 未到達のそのほかの要因（基盤のパッケージのメソッドの外の行、ライブラリから呼ばれる部品、起動とエラー表示の経路、try-with-resources の暗黙の `close()`）。
- JavaParser の版の更新。

## 未決の点

- 入れ子の record の `this(...)`（FR3.1）が本当に外側に解決されるかは、テストで分かる。

## 要件の出どころ

| ID | 出どころ |
|---|---|
| FR1・FR1.1〜FR1.3 | 元の依頼、Q1（A）、コードの資料の「既知の不具合」 |
| FR2・FR2.1・FR2.2 | Q1（A） |
| FR3・FR3.1 | Q2（A）、Reverse Engineering の推測 |
| FR4・FR4.1〜FR4.8 | 元の依頼（再発を防ぐテスト）、org.md の Testing Posture、Reverse Engineering の「テストで見つからなかった理由」 |
| FR5 | 前の作業の決まり（症状を固定したテストだけを直す） |
| FR6 | ご本人の依頼（0.1.2） |
| FR7・FR7.1・FR7.2 | 元の依頼（サンプルを計測し直す）、前の作業の FR5.5 |
| NFR1 | 元の依頼 |
| NFR2 | team.md の Testing Posture・Code Style |
| NFR3 | project.md の Forbidden、前の作業の設計の規則 |
| NFR4 | 前の作業の性能の要件と測った値 |
| NFR5 | 最初の作業の要件（再現性） |
