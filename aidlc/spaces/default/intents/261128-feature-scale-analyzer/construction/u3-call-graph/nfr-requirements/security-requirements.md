# Security Requirements — u3-call-graph（到達解析②の完成）

上流の成果物：`construction/u3-call-graph/functional-design/functional-spec.md`・`rules.md`（BR1〜BR10）、`inception/requirements-analysis/requirements.md`（NFR1・NFR3・NFR5・NFR6・NFR10）、`inception/contract-design/contract-summary.md`（C3・C7・E5）。

この Unit は、解析対象のソース（u2 が構文解析したもの）と、利用者が指定した依存 JAR を読みます。どちらも信頼できない入力として扱います。この段階では質問はありません（Functional Design の Q1 で型の解決の部品が決まり、ほかに選びようのある点がないため）。

## 1. 解析対象のコードを動かさない（NFR5.1、project.md の Forbidden）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR5.3 | 依存 JAR の型は、クラスファイルを読むだけで解決する（javassist でバイト列を読む `JarTypeSolver`）。依存 JAR のクラスをクラスローダーで読み込まない・初期化しない（`ClassLoaderTypeSolver` と、利用者の JAR を指す `URLClassLoader` を使わない）。クラスを読み込むと、static の初期化として解析対象のコードが動くため | ArchUnit で `URLClassLoader`・`ClassLoaderTypeSolver` の使用を禁じる。static の初期化でファイルを作る JAR をテストの中で作り、解析してもファイルができないことを確かめる |
| NFR5.4 | JDK の型の解決は、実行中の JDK の標準のクラス（`java.*`・`javax.*` など）だけにする（`ReflectionTypeSolver` を JDK だけに限る設定）。ツール自身のクラスパスにあるライブラリ（Spring・Jackson など）の型を、解析対象の型の解決に混ぜない | ツール自身のクラスと同じ名前の型を参照するソースが、外部の呼び出しでなく NOT_IN_SOURCE になるテスト |
| NFR5.5 | 型の解決の部品は、ネットワークに接続しない（ソース・JDK・指定された JAR だけを読む）。JAR の中のマニフェストの Class-Path を辿らない | ArchUnit（u1 のネットワークの API の禁止）、Class-Path を持つ JAR のテスト |

## 2. 壊れた・悪意のある依存 JAR と式（NFR9、NFR10 の考え方を広げる）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR9.6 | 読めない JAR（壊れた zip・JAR でないファイル・読み取りの権限がない）は、その JAR を使わずに続け、CLASSPATH_ENTRY_SKIPPED の警告を残す（実行全体を止めない）。壊れたクラスファイルを含む JAR は、そのクラスを解決できないものとして扱う | 壊れた JAR・壊れたクラスファイルのテスト |
| NFR9.7 | JAR の中の1つの項目の展開後の大きさが 64 MB を超えるもの、項目の数が 100,000 を超える JAR は、使わずに CLASSPATH_ENTRY_SKIPPED の警告にする（zip bomb を防ぐ） | 上限を超える JAR をテストの中で作る |
| NFR9.8 | 型の解決の部品の例外と、部品の中の StackOverflowError は、式ごとに未解決（RESOLVER_ERROR）にして続ける（BR6.1）。グラフ作りと構文木の走査は、u2 の構文解析の専用スレッド（スタック 64 MB）の上で行う（u2 のコードのレビューの指摘：括弧のない長い連結式で、u1 の走査がメインのスレッドで StackOverflowError になり実行全体が止まった） | 30,000 項の連結式を含むファイルで、実行全体が終了コード 0 で終わり、そのファイルの呼び出しの解決が続くか未解決になるテスト |
| NFR10.7 | 未解決の expressionText と診断の文に入れるソースの断片は、DisplayText で加工する（u4 のとおり、200 文字・制御文字） | 制御文字と長い式を含むソースのテスト |

## 3. 性能（NFR1）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR1.1 | 約10万行の Spring Boot のマルチモジュールで、グラフ作り（型の解決を含む）を 6 分以内、到達を 1 分以内にする（BR10.1。開発者の PC：4コア以上・メモリ 16GB 程度、仮定 A-02） | Build and Test の性能の確かめで、公開 OSS に対して測る |
| NFR1.2 | 型の解決の部品の結果を貯める表は、型の数とメソッドの宣言の数に比例する大きさにとどめる。約10万行でツール全体の Java のヒープが 2 GB に収まるようにする（`java -Xmx2g` で動く） | Build and Test で `-Xmx2g` を付けて測る |
| NFR1.3 | 1つの式の解決にかかる処理は、解決の結果を貯めて二度行わない。解決に失敗した型の名前も「失敗した」として貯め、同じ名前で何度も試さない | 単体のテストで、同じ型の名前の解決の回数を数える |

## 4. 再現性（NFR3）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR3.1 | 同じ入力・設定・ルールのバージョンなら、グラフと到達（呼び出し箇所・未解決・最短経路）は同じになる（BR9.1）。型の解決の部品の内部の順や、依存 JAR の並びの中の同じ名前のクラス（最初の JAR を使う）で結果が変わらないようにする | 同じフィクスチャを2回解析して結果を比べるテスト。JAR の並びを入れ替えたときは、最初の JAR のクラスが使われることを確かめる |
