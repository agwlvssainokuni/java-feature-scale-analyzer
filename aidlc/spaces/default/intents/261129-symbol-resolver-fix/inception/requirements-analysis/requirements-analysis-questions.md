# Requirements Analysis の質問 — 型の解決の不具合の修正（bugfix）

元の依頼：このプロジェクト自身を fsa で計測すると、未解決の呼び出し 2,896 件のうち 2,261 件が RESOLVER_ERROR になり、到達解析が切れて約 62% が未到達になる。原因を直し、再発を防ぐテストを足し、v0.1.1 として出す。直した後、このプロジェクト自身の計測の結果をサンプル（`samples/self-analysis/`）としてリポジトリに入れる。

決まっていること：直した版は `0.1.1`（ご本人：「v0.1.1 でok」）。`v0.1.0` のタグと下書きはそのまま残し、公開するかはご本人が決める。

原因（`aidlc/spaces/default/codekb/java-feature-scale-analyzer/code-quality-assessment.md` の「既知の不具合」）：すべての構文木が SymbolResolver なしで作られ（`JavaParserStructureAnalyzer.java` 97〜98 行）、呼び出しグラフの側は `JavaParserFacade` を直接使う設計（`TypeResolution.java`。`JavaSymbolSolver.inject` を ArchUnit で禁止）。symbol solver の一部（record の読み出し・compact constructor の成分・ラムダや stream・入れ子の型）は構文木の SymbolResolver を前提にするため、`Symbol resolution not configured` で失敗する。

### Q1. どう直しますか？

A. 呼び出しグラフを作るとき（`TypeResolution`）に、すべての構文木へ同じ型の解決の部品を使う SymbolResolver を付け、終わったら外す。型の解決の部品（読むもの・通信しないこと）は今と同じ。「inject しない」という設計の判断と ArchUnit の規則は、理由を書いて直す
B. 構文を読む側（structure）の設定に SymbolResolver を付ける（作る順番の都合で、型の解決の部品の作り方も変える）
C. record の読み出しと成分だけを、自前の解決（FallbackResolver）で扱う（ラムダ・stream・入れ子の型の失敗は残る）
X. Other (please specify)

AI の推奨：**A**。理由：失敗の原因そのもの（構文木に SymbolResolver がないこと）を直し、record 以外の失敗（ラムダ・stream・入れ子の型）もまとめて直る。型の解決の部品は変えないので、解析対象を読み込まない・通信しない約束はそのまま。B は作る順番が合わず変更が大きく、C は一部しか直らない。

[Answer]: A

### Q2. 直すと、既存のテストの期待値（未解決の件数・辺の数・end-to-end の結果など）が変わります。どう扱いますか？

調べた範囲では、`SymbolSolverCallGraphBuilderTest` の 209 行のように、この不具合の症状（stream の RESOLVER_ERROR）を期待値にしているテストがある見込みです。

A. 不具合の症状を期待値にしていたものだけを、正しい値に直す。直すテストごとに、何がなぜ変わったかをテストのコメントとコードの要約に書く。それ以外の期待値は変えない（変わったら止まって原因を調べる）
B. 既存のテストの期待値は一切変えない（変わるテストがあれば、直し方を変える）
X. Other (please specify)

AI の推奨：**A**。理由：不具合を期待値にしたテストを残すと直せない。一方で、期待値を広く書き換えると別の後退を見逃すので、症状を固定していたものに限り、理由を残して直す。

[Answer]: A

### Q3. サンプル（`samples/self-analysis/`）に何を入れますか？

いまの出力は 1 回で約 4.9 MB（中間データ `intermediate/` が大部分）です。

A. 定義ファイル（`entrypoints.yaml`・`platform.yaml`）・設定ファイル（`fsa.yaml`）・サンプルの説明（`README.md`）と、出力のうち `report.md` と `result/`（json・jsonl・csv）を入れる。中間データは入れない（`fsa analyze` で作り直せる）
B. 出力をすべて（中間データを含む）入れる
C. 定義ファイル・設定ファイル・説明だけを入れ、出力は入れない
X. Other (please specify)

AI の推奨：**A**。理由：結果を見るのに要るのは `report.md` と `result/` で、リポジトリを大きくしない。中間データは同じ定義と設定から作り直せる。リポジトリの README からサンプルへ案内を足す。

[Answer]: X. Other — B（出力をすべて、中間データを含めて入れる）に、サンプルの説明（README）を足す（ご本人の答え「2 + README」）
