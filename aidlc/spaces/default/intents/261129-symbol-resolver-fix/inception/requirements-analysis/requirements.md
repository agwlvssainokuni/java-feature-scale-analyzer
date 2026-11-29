# Requirements — 型の解決の不具合の修正（bugfix）

元の依頼：このプロジェクト自身を fsa で計測すると、未解決の呼び出し 2,896 件のうち 2,261 件が RESOLVER_ERROR になり、到達解析が切れて約 62% が未到達になる。原因を直し、再発を防ぐテストを足し、v0.1.1 として出す。直した後、このプロジェクト自身の計測の結果をサンプル（`samples/self-analysis/`）としてリポジトリに入れる（`project-description`）。
答え：`requirements-analysis-questions.md`（Q1：A、Q2：A、Q3：出力をすべて＋README）。版は 0.1.1（ご本人）。
コードの資料：`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md`（既知の不具合）・`architecture.md`・`code-structure.md`。

## 依頼の分析

- **目的**：呼び出しグラフの型の解決が、record・ラムダ・stream・入れ子の型を含むふつうの Java のコードで失敗しないようにし、機能別の規模を正しく出す。直した版を 0.1.1 として出し、このツール自身の計測をサンプルとして見せる。
- **種類**：不具合の修正（bugfix）とサンプルの追加。
- **範囲**：`callgraph`（`TypeResolution`・`SymbolSolverCallGraphBuilder`）、ArchUnit の規則（`ArchitectureRulesTest`）、関係するテスト、版（`build.gradle.kts`）、README、`samples/self-analysis/`。
- **原因**：すべての構文木が SymbolResolver なしで作られ（`structure/JavaParserStructureAnalyzer.java` 97〜98 行）、symbol solver の一部（record の暗黙の読み出し・正準コンストラクタ・`RecordDeclarationContext`・`MethodCallExprContext` のラムダの型の推論・`TypeExtractor`・`JavaParserTypeAdapter.containerType()`）が構文木の SymbolResolver を前提にして `IllegalStateException: Symbol resolution not configured` で失敗する。`SymbolSolverCallGraphBuilder` はそれを RESOLVER_ERROR にし、呼び出しの辺が欠ける。

## 機能の要件

- **FR1 構文木に型の解決の仕組みを付ける**（Q1：A）
  - **FR1.1** 呼び出しグラフを作るとき（`TypeResolution` の生成から `close()` まで）、解析するすべての構文木に、同じ型の解決の部品（いまの `CombinedTypeSolver`）を使う SymbolResolver を付け、終わったら外す。2 回続けて解析しても前の解析の仕組みが残らない。
  - **FR1.2** 型の解決の部品（読むもの：ソース・指定した依存 JAR・JDK の型。通信しない）は変えない。
  - **FR1.3** 「`JavaSymbolSolver.inject` はしない」という設計の判断（`TypeResolution` の Javadoc）と、それを守る ArchUnit の規則を、直した理由（どの解決が構文木の SymbolResolver を要るか）とともに書き直す。規則の文字だけを逃れる書き方（別の API で同じことをして規則を残す）はしない。
  - **FR1.4** 型の解決が失敗したときに内部エラー（終了コード 3）にならない。いまは try の外にある `declaringType()` の呼び出し（`SymbolSolverCallGraphBuilder` 665 行付近）も、失敗を未解決の呼び出し（理由 `RESOLVER_ERROR`）として扱う。そのことを確かめるテスト（解決の途中で例外を投げる場合に、終了コード 3 にならず未解決の `RESOLVER_ERROR` が 1 件記録される）を足す。
- **FR2 再発を防ぐテスト**（bugfix の決まり）
  - **FR2.1** 次の形の呼び出しが解決され、ソースのメソッドへの辺ができる（または JDK などの外部の呼び出しとして数えられる）ことを確かめるテストを足す：record の読み出し、compact constructor の中の成分の参照、record の読み出しを引数にするソースのメソッドの呼び出し、入れ子の型の中の呼び出し、ラムダや stream を引数にする JDK の呼び出し。
  - **FR2.2** 直す前のコードでは FR2.1 のテストが失敗することを確かめる（テストが不具合を本当に捉えていること）。
  - **FR2.3** 2 回続けて解析しても結果が同じで混ざらないことを確かめる。
- **FR3 既存のテストの期待値**（Q2：A）
  - **FR3.1** 不具合の症状（未解決の RESOLVER_ERROR、欠けた辺、少ない到達）を期待値にしていたテストだけを、正しい値に直す。直すテストごとに、何がなぜ変わったかをテストのコメントと code-summary に書く。
  - **FR3.2** それ以外の期待値が変わったら、止まって原因を調べる（期待値を広く書き換えない）。
- **FR4 版を 0.1.1 にする**（ご本人）。`build.gradle.kts` の `version` を `0.1.1` にする。確かめ方：`./gradlew -q printVersion` が `0.1.1`、`build/libs/feature-scale-analyzer-0.1.1.jar` ができ、`java -jar … --version` が `fsa 0.1.1` を出す（既存の BootJarContentsTest と CI の起動の確かめでも見る）。`v0.1.0` のタグと下書きは変えない。
- **FR5 サンプル `samples/self-analysis/`**（Q3：出力をすべて＋README）
  - **FR5.1** 直した版で、このプロジェクト自身を `samples/self-analysis/fsa.yaml`（定義 `entrypoints.yaml`・`platform.yaml`）で計測し、出力（`report.md`・`result/`・`intermediate/`）をすべて入れる。前の版で作った出力は消して入れ替える（同じディレクトリに 1 回分だけ置く）。
  - **FR5.2** `samples/self-analysis/README.md`（日本語）にサンプルの説明を書く：何を計測したか、3 つの機能と基盤の決め方、計測のし直し方（`./gradlew bootJar`、同梱の依存 JAR を `build/self-analysis-cp/` に取り出す手順、`fsa analyze --config samples/self-analysis/fsa.yaml`）、結果の要点（機能別の規模・基盤・未到達、未解決の呼び出しの内訳と、残る未解決の理由）。
  - **FR5.3** リポジトリの `README.md`・`README.en.md` からサンプルへの案内を足す。
  - **FR5.5** 公開のリポジトリに手元の PC の情報を入れない（承認の場でのご本人の判断：「<repo> に置き換える」）。サンプルに入れる前に、出力の中のリポジトリのルートの絶対パス（`report.md` の設定の表、`intermediate/run.json` の `settings`）を `<repo>` に置き換える。置き換えた後、`samples/self-analysis/` の中に手元のホームディレクトリのパス（`/Users/`・`/home/`・`C:\Users\` で始まるもの）が残らないことを確かめる。置き換えたこと（どのファイルのどの値か）をサンプルの README に書く。runId と開始の日時はそのまま残す（実行の記録として意味がある）。ツールの出力の形は変えない。
  - **FR5.4** サンプルの出力は、ツールの品質の関門（Spotless のフィクスチャのヘッダーの確かめ・解析の対象）に入れない（`samples/**` は解析の対象から外す設定がすでにある。Spotless の対象にも入らないことを確かめる）。

## 非機能の要件

- **NFR1 不具合が直る**：合否の基準は次の3つ。(1) このプロジェクト自身の計測で、`Symbol resolution not configured` による RESOLVER_ERROR が 0 件（`--verbose` のログにこの例外が出ない）。(2) ANALYZE の code の規模が REPORT の code の規模より大きい（ANALYZE は解析の全体（①〜③）を通り、REPORT は③だけなので、正しく到達すればそうなる）。(3) 未到達（UNREACHED）の code の割合が、直す前の 62% より下がる。直す前と後の数字を README に並べ、残る未解決の呼び出しは理由（NOT_IN_SOURCE・AMBIGUOUS・RECEIVER_UNKNOWN など）ごとに数と見本を書く。
- **NFR2 既存の品質の関門がすべて通る**：`./gradlew check`（Spotless・Error Prone・依存の一覧・checkNotice・全テスト・bootJarTest・行カバレッジ 80%）が 3 つの OS の CI で通る。基準は下げない。
- **NFR3 通信しない・読み込まない**：型の解決の部品と読むものは変わらない。ArchUnit の通信の禁止（`com.google.common.net` など）は変えない。
- **NFR4 性能が大きく悪くならない**：公開 OSS（mall＋apollo、142,971 行）の analyze が 10 分以内で、前回（12.23 秒・ヒープの最大 1,499 MB、`-Xmx4g`）の 1.5 倍以内。型の解決が増えるため時間が延びる見込みがあり、その値を記録する。
- **NFR5 結果が同じ入力で同じ**：同じ入力で 2 回解析し、runId と日時を除いて出力が一致する（既存の再現性の要件）。

## 制約

- Java 25、JavaParser 3.28.2（symbol solver）、Gradle 9.9.2、Spring Boot 4.2.0。新しい同梱のライブラリは足さない。
- コミットは日本語で `main` へこまめに。push は確かめの区切りの後。
- 既存のテストの期待値は FR3 の範囲でだけ変える。

## 前提

- JavaParser の symbol solver は、構文木に SymbolResolver が付いていれば record・ラムダ・入れ子の型を解決できる（同じ版で、`inject` を前提にした通常の使い方）。Code Generation で確かめる。
- 解決が増えると、外部の呼び出しの数・辺の数・到達したメソッドの数が増える。

## 範囲の外

- JavaParser の版の更新。
- 型の解決の部品（読むもの）の変更。
- `v0.1.0` の公開や消去（ご本人が決める）。

## 未決の点

- 直した後にも残る未解決の呼び出しの内訳（Code Generation と Build and Test の計測で分かる）。

## 要件の出どころ

| ID | 出どころ |
|---|---|
| FR1・FR1.1〜FR1.4 | 元の依頼、Q1（A）、コードの資料の「既知の不具合」 |
| FR2・FR2.1〜FR2.3 | 元の依頼（再発を防ぐテスト）、org.md の Testing Posture（bugfix の狙いを絞った回帰） |
| FR3・FR3.1・FR3.2 | Q2（A） |
| FR4 | ご本人の答え（v0.1.1） |
| FR5・FR5.1〜FR5.4 | 元の依頼（サンプル）、Q3（出力をすべて＋README） |
| FR5.5 | 承認の場でのご本人の判断（絶対パスを `<repo>` に置き換える）、要件のレビューの指摘 |
| NFR1 | 元の依頼 |
| NFR2 | team.md の Testing Posture・Code Style |
| NFR3 | project.md の Forbidden |
| NFR4 | 前の作業の性能の要件（NFR1）と測り方 |
| NFR5 | 前の作業の要件（NFR3 の再現性） |
