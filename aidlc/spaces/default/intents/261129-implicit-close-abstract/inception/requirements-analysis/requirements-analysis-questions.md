# Requirements Analysis の質問 — 暗黙の close() と抽象メソッドの宣言の修正（bugfix、v0.1.4）

元の依頼：「①と②を bugfix で直して。あと誤記あったら修正。 0.1.4 に。」
①：try-with-resources が暗黙に呼ぶ `close()` への辺がない。②：インタフェースの抽象メソッドの宣言が、呼ばれていても到達にならない（実装がラムダのときは、呼び出しが何も記録されない）。

調べ（`inception/reverse-engineering/developer-scan.md`）で分かったこと：
- ①は `CallSiteCollector#walk`（`CallSiteCollector.java:291-312`）が資源を拾っていないのが原因。
- ②は `SymbolSolverCallGraphBuilder.Builder#sourceCallee`（`SymbolSolverCallGraphBuilder.java:1045-1066`）が、本体のある実装（`TypeHierarchy#dispatchTargets`）にだけ辺を作るのが原因。実装がないときは NO_IMPLEMENTATION にするが、抽象メソッドが 1 つのインタフェースで、ソースのどこかにラムダかメソッド参照があると、何も記録せずに捨てている（`TypeHierarchy#mayBeImplementedAnonymously`）。
- 誤記は E1〜E20（developer-scan.md の表）。

### Q1. ②で、抽象メソッドの宣言への辺を作るとき、呼び出し先の数（`dispatchTargetCount`）と、実装がソースにないときの扱いをどうしますか？

A. 静的な呼び出し先が本体のないソースのメソッド（インタフェースの抽象メソッド、抽象クラスの抽象メソッド）なら、その宣言も呼び出し先に足す。`dispatchTargetCount` は宣言を含む数にする。実装がソースに 1 つもないときは、宣言への辺を作ったうえで NO_IMPLEMENTATION の未解決も残す（同じ呼び出し箇所が辺と未解決の両方に出る）。ラムダかメソッド参照で実装されうるときは、今と同じく未解決にしない（宣言への辺だけ作る）
B. A と同じく宣言への辺を作るが、実装がソースにないときも NO_IMPLEMENTATION にしない（宣言への辺だけ。NO_IMPLEMENTATION は出なくなる）
C. 宣言への辺は作るが、`dispatchTargetCount` には宣言を数えない（実装の数のまま）。未解決の扱いは A と同じ
X. Other (please specify)

AI の推奨：**A**。理由：宣言の行は呼ばれているので到達にするのが正しく、`dispatchTargetCount` は「その式の辺の数」とそろう。実装がソースにない（依存 JAR にしかない、まだない）ことは、使う人が知っておきたい情報なので NO_IMPLEMENTATION として残す。ラムダで実装されうる場合を未解決にしないのは今の決まりのままで、件数が急に増えない。

[Answer]: A

### Q2. ①で、try-with-resources の資源の型が分からず `close()` を決められないとき、どうしますか？

A. 書かれた呼び出しと同じ規則で扱う：ソースの型なら `close()` への辺、JDK・依存 JAR の型なら外部の呼び出しとして数え、型が分からないときは NOT_IN_SOURCE などの未解決として記録する（呼び出し箇所は、資源を書いた位置）
B. ソースの型のときだけ辺を作り、それ以外（外部・型が分からない）は何も記録しない
X. Other (please specify)

AI の推奨：**A**。理由：明示の `r.close()` と結果がそろい、「たどれなかった呼び出し」が見えるままになる。外部の呼び出しと未解決の件数は少し増えるが、0.1.2 で決めた「黙って捨てない」方針と同じ。

[Answer]: A

### Q3. 設定ファイルの拡張子の誤記（E1〜E4：コードは `.json` も読むのに、エラーの文・`--config` の説明・README・仕様書は YAML だけ）を、どちらにそろえますか？

A. 今のコードの振る舞い（`.yaml`・`.yml`・`.json` を読む）に、エラーの文・説明・README・仕様書をそろえる
B. `.json` を読まないようにコードを直し、YAML だけにする
X. Other (please specify)

AI の推奨：**A**。理由：エントリポイント定義と基盤コード定義も YAML と JSON の両方を読むので、そろっている。`.json` の設定ファイルをもう使っている人がいても困らない。直すのは文と文書だけで済む。

[Answer]: A
