
## 2026-11-29 開発者の走査（焦点の走査、深さ Minimal）

- STALE の記録（intent record-ctor-edges）の 9 つを読み、その本文を引き継いで、enum の `this(...)` の不具合と、使われない互換のコードを足す方針にした。
- 0.1.2 の JAR を build/ の下だけで動かした：build/enum-probe2/（入れ子の enum の 7 つの形）と、--include-tests の自己計測（build/self-probe-tests/）。テストからの呼び出し元を、解決できた呼び出し箇所で数えるため。
- 分かったこと：入れ子の enum の `this(...)` は、いちばん近い ClassOrInterfaceDeclaration（クラス）に引数の合うコンストラクタ（合成の既定のものを含む）があると、そのコンストラクタへ誤った辺になる。interface・enum・record の中の enum は正しい（部品が未解決か例外を返し、自前の解決へ進むため）。class の中の record の中の enum も誤る。
- 互換のコードの候補のうち、PlatformMatcher#packageOf・simpleName は本体から使われている（switch の枝のラムダの中で、呼び出しが RESOLVER_ERROR として未解決に入っている）ので消せない。
- ローカルの enum で 1 ファイル全体が UNPARSED になる限界は、README の「既知の限界」にまだ書かれていない。
- 9 つの記録の候補を作業用の場所に書いた。深く読んだ範囲はファイル単位の 22（部品は cherry.fsa.callgraph だけ）で、前回のディレクトリ単位の深い範囲は浅い範囲へ移したため、範囲の比べは NARROWER（STALE の記録の焦点の走査として予定どおり）。
