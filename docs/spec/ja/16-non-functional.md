# 16. 機能以外の要件

[目次](00-README.md)

この章で、安全（通信・解析対象の扱い）、資源の上限、性能の目標と測り方、決定性、信頼できない入力の扱いを定める。

## 16.1 安全の約束

fsa は開発者の PC の上で、解析対象のコードを手元だけで扱う。次の 4 つを約束とする。

| 約束 | 内容 |
|---|---|
| ネットワークへ接続しない | 実行時にネットワークへ接続する機能を持たない。解析対象のコードも解析の結果も外部のサービスへ送らない。更新の確認も利用状況の送信もしない。待ち受けのポートを開かない |
| 解析対象を読み込まない | 解析対象のクラスと依存 JAR のクラスを、クラスローダーで読み込まず、初期化しない。依存 JAR はクラスファイルのバイト列として読むだけとする（static の初期化として解析対象のコードが動くのを防ぐ） |
| 解析対象を動かさない | 外部のプロセスもスクリプトも実行しない。Maven・Gradle を実行せず、`settings.gradle(.kts)` もスクリプトとして実行せずに文字として読む（[走査](07-scan-and-measure.md)） |
| 解析対象のディレクトリへ書かない | 書くのは、`analyze`・`report` の出力先（実行のディレクトリ）と、`suggest-entrypoints` のひな形の出力先だけとする。利用者が出力先を対象ルートの中に指定しない限り、対象ルートの中のファイルを作らず、変えず、消さない |

- 出力（`report.md`・中間データ・結果）には、ファイルのパスや呼び出しの式のソースの断片が入りうる。その置き場所と共有は利用者が管理する（README に書く）。
- 出力はすべてプレーンテキスト（jsonl・json・csv・md・ターミナルの文字）とし、スクリーンリーダーでもそのまま読めるようにする。

## 16.2 安全を守る ArchUnit の規則

16.1 の約束は、ArchUnit のテスト（`cherry.fsa.ArchitectureRulesTest`）で `cherry.fsa` の配下のすべてのクラス（テストを除く）について確かめ、違反があれば `./gradlew check` を失敗させる。部品の依存の向きの規則は[部品の構成](17-architecture.md)で定める。

| 規則 | 内容 |
|---|---|
| `noNetworkApis` | `java.net.Socket`・`ServerSocket`・`DatagramSocket`・`MulticastSocket`・`URL`・`URLConnection`・`HttpURLConnection`・`JarURLConnection`・`InetAddress`・`InetSocketAddress`・`SocketAddress`、`java.nio.channels` の `SocketChannel`・`ServerSocketChannel`・`DatagramChannel`・`AsynchronousSocketChannel`・`AsynchronousServerSocketChannel`、パッケージ `java.net.http`・`java.rmi`・`javax.naming`・`javax.net` のどれにも依存しない |
| `analysedCodeIsNeverLoadedOrRun` | `java.net.URLClassLoader`・JavaParser の `ClassLoaderTypeSolver`・パッケージ `com.google.common.net`・`com.google.common.io.Resources`（URL を読む）に依存しない |
| `callGraphDoesNotLoadClassesByName` | コールグラフの部品（`cherry.fsa.callgraph`）が `Class.forName`・`ClassLoader.loadClass` を呼ばない |
| `noProcessesOrScripts` | `ProcessBuilder` に依存せず、`Runtime.exec` を呼ばず、`javax.script` に依存しない |
| `onlyCallGraphUsesTheSymbolSolver` | 型の解決の部品（`com.github.javaparser.symbolsolver`）に依存するのはコールグラフの部品だけ |
| `onlyTypeResolutionAttachesASymbolResolver` | 構文木に型の解決の部品を付ける（`JavaSymbolSolver`・`SymbolResolver` への依存、`ParserConfiguration.setSymbolResolver`、`Node` の `setData`・`removeData`）のは `cherry.fsa.callgraph.TypeResolution` だけで、その中でも `JavaSymbolSolver.inject` を使わない（付けた構文木を覚えて、終わりに外す） |
| `measurementDoesNotUseThePlatformDefaultCharset` | 計測の部品（`cherry.fsa.linecount`・`cherry.fsa.structure`）が、OS の既定の文字コードを使う API（文字コードを指定しない `String(byte[])`・`String(byte[], int, int)`・`getBytes()`、`FileReader`・`FileWriter`、引数 1 つの `Files.readString(Path)`、`InputStreamReader(InputStream)`）を使わない（3 つの OS で同じ結果にするため） |
| `untrustedInputFilesAreReadOnlyThroughInputText` | `cherry.fsa.definition`・`cherry.fsa.cli`・`cherry.fsa.scan` の中から、`Files.readAllBytes`・`readString`・`newBufferedReader`・`readAllLines`・`lines` を呼ばない。例外は、計測の対象の `.java` を読む `AnalyzeCommand.classify` だけ（16.9） |
| `noPolymorphicTypeHandling` | Jackson の default typing（`activateDefaultTyping`・`enableDefaultTyping`・`activateDefaultTypingAsProperty`）を呼ばず、`@JsonTypeInfo` に依存しない（16.9） |

同梱するライブラリの版を上げるときは、その版のネットワークを使える API を確かめ直し、通信しうる API を使わないことをこの規則で守れるかを見る。必要なら規則に足す。

## 16.3 Spring Boot を Web なしで動かすことと、ログ

同梱するライブラリが持つ通信の機能は、設定で使わない。同梱する依存とその通信の機能の有無は、許可した一覧（`gradle/runtime-dependency-allowlist.csv` の `networkCapable` の列）に記録する（[技術の選択](18-tech-stack.md)）。

| 対象 | 決まり |
|---|---|
| Web の種類 | `SpringApplication.setWebApplicationType(WebApplicationType.NONE)` と `spring.main.web-application-type: none` で「なし」に固定する。Web・Actuator・DevTools・遠隔の設定サーバーのスターターを依存に入れない（`spring-boot-starter` だけ） |
| 自動設定 | 有効にしない（`@SpringBootConfiguration` と、部品を組み立てる設定のクラスの `@Import` だけを使う） |
| 起動の表示 | 起動のロゴと起動時のログを出さない（`banner-mode: "off"`・`log-startup-info: false`、コードでも `Banner.Mode.OFF`・`setLogStartupInfo(false)`）。コマンドの引数を Spring の設定値として読ませない（`setAddCommandLineProperties(false)`） |
| ログの出力先 | 標準エラーの 1 つだけ（`logback-spring.xml` の `ConsoleAppender`、UTF-8）。ファイルや遠隔の出力先は作らない |
| ログの水準 | 既定は出さない（`logback-spring.xml` と `application.yml` の root を `OFF` にし、起動のログが出る前から出さない）。`--verbose` のときだけ、picocli が引数を読んだ直後に Spring Boot の `LoggingSystem` で `cherry.fsa` を DEBUG、ほかを WARN にする |
| ログの形 | `HH:mm:ss.SSS LEVEL logger - message`（`%d{HH:mm:ss.SSS} %-5level %logger{36} - %msg%n`）。文は英語の内部の説明とする |

これらは end-to-end のテストで確かめる：Web の種類が `NONE` であること、Web サーバーのクラス（Tomcat・Jetty・Undertow・Reactor Netty の HTTP サーバー・`org.springframework.boot.web.server.WebServer`）が実行時のクラスパスにないこと、`analyze` の後に Web サーバーらしいスレッド（名前が `http-` で始まる、`server`・`acceptor` を含む）がないこと。

## 16.4 通信を禁じた環境での確かめ

ArchUnit の規則（16.2）に加えて、ツールが実行時に通信しないことを、ネットワークのすべての操作（接続・待ち受け）を禁じた環境で確かめる。性能の測定（16.7）と同じ入力を使い、リリースの前に手で行う。

```bash
P='(version 1)(allow default)(deny network*)'
sandbox-exec -p "$P" curl -s -m 5 https://example.com        # 対照：失敗する
sandbox-exec -p "$P" java -Xmx4g -jar <JAR> analyze --project-root <対象ルート> \
  --entrypoints <ひな形> --classpath <依存 JAR> --output-dir <出力先>          # 終了コード 0
sandbox-exec -p "$P" java -jar <JAR> report --run-dir <実行のディレクトリ> --output-dir <出力先>  # 終了コード 0
sandbox-exec -p "$P" java -jar <JAR> suggest-entrypoints --project-root <対象ルート> --output <ファイル>  # 終了コード 0
```

- 環境は macOS の `sandbox-exec` で、プロファイルは `(deny network*)` とする。対照の `curl` が失敗し、3 つのコマンドがどれも終了コード 0 で終わることを合格とする。
- あわせて、解析した対象ルートの作業ツリーが変わっていないこと（`git status --porcelain` が空）で、解析対象のディレクトリへ書かないことを確かめる。end-to-end のテストでも、`analyze` の後に対象ルートの中身が変わらず、出力先の外にファイルができないことを確かめる。

## 16.5 資源の上限

ソースの `.java` 以外の信頼できない入力には、大きさと深さの上限を設ける。上限を超えた入力は、入力の誤り（終了コード 1）か、続けられる問題（[診断](15-diagnostics.md)）として扱う。

| 対象 | 上限 | 超えたとき |
|---|---|---|
| 定義ファイル・設定ファイル・`pom.xml`・`settings.gradle(.kts)` | 10 MB（10,485,760 バイト。読みながら数える）。YAML・JSON の入れ子 64 段、値の長さ 10 MB。`pom.xml` の要素の入れ子 64 段 | 入力の誤り |
| ソースのファイル（`.java`） | 大きさの上限なし（計測の対象のため）。括弧の入れ子 1,000 段。構文解析は 64 MB のスタックの専用スレッドで行う | そのファイルを解析できないもの（`PARSE_FAILED`）とする |
| 依存 JAR | 1,000 本、合計 4 GB。1 本につき項目 100,000、1 項目の展開 64 MB、展開の合計 1 GB | 本数・合計は入力の誤り。1 本の上限は、その JAR を使わない（`CLASSPATH_ENTRY_SKIPPED`） |
| 中間データ | jsonl の 1 行 1 MB（ファイル全体は上限なし）、`run.json` 10 MB、入れ子 64 段 | 入力の誤り |
| 表示 | 入力の誤りは 20 件、値は 200 コードポイント、`report.md` の未解決の呼び出しの一覧は理由ごとに 50 件 | 残りは件数だけを示す。値は切って `…` を付ける |
| 実行のディレクトリ・一時ファイルの名前 | 名前の重なりの作り直しは 16 回 | 内部エラー（実行のディレクトリ）か入力の誤り（ひな形の一時ファイル） |

- 開いたままのファイルの数は依存 JAR の本数によらず抑える：300 本の JAR で型を解決しても、開いたファイルの記述子の増え方を 20 以内とする（Linux と macOS のテストで確かめる）。
- 入力の読み込み（定義・設定・ビルド定義・中間データ）は主のスレッドで 1 ファイルずつ 1 回だけ行い（並列にしない）、ファイルはどれも try-with-resources で閉じる。1 つのファイルの読み込みに使うメモリは、10 MB と 64 段の上限で数十 MB に収める。

## 16.6 性能の目標

性能の目標は、コールグラフの持ち方と型の解決の方式（[コールグラフ](09-call-graph.md)）、按分と出力の計算量（[按分](11-allocation.md)・[出力](12-outputs.md)）の設計の制約とする。

**前提とする PC**：一般的な開発用のノート PC（4 コア以上・メモリ 16 GB 程度）。JVM の最大ヒープは既定（物理メモリの 1/4。16 GB の PC で約 4 GB）のままとし、利用者に `-Xmx` の指定を求めない。

**約 10 万行の公開 Spring Boot マルチモジュール OSS での目標**

| 対象 | 目標 |
|---|---|
| `analyze` 全体 | 10 分以内 |
| うちグラフ作り（型の解決を含む） | 6 分以内 |
| うち到達 | 1 分以内 |
| うち按分と全形式の出力（③の区間） | 1 分以内 |
| `report` | 1 分以内 |
| `suggest-entrypoints` | `analyze` より短く、5 分以内 |
| メモリ | `analyze`・`report`・`suggest-entrypoints` が `-Xmx4g`（既定の最大ヒープと同じ）で `OutOfMemoryError` にならずに終わる |

**開発の中での目標**

| 対象 | 目標 |
|---|---|
| CI の各 OS の end-to-end のテスト | 1 回 30 秒以内 |
| `./gradlew check` 全体 | 10 分以内 |
| 按分の小さな性能のテスト（`cherry.fsa.allocation.AllocationPerformanceTest`。`./gradlew check` に入れる） | 次のそれぞれが正しい結果で 30 秒以内（共有の CI の機械の差を見込んだ上限）：10,000 メソッド × 50 機能の到達、200 機能で分けるメソッド、`CALL_COUNT` で分母の種類が 10,000 の入力 |
| 資源のテスト（`cherry.fsa.callgraph.ResourceUsageTest`。`./gradlew check` に入れる） | 同じ型の名前・宣言の解決の回数が、型と宣言の数を超えない。300 本の JAR でファイルを開いたままにしない（16.5） |

**目標を満たすための設計の制約**

- 1 つの解決の結果は貯めて二度行わない。解決に失敗した型の名前も「失敗した」として貯め、同じ名前で何度も試さない（[コールグラフ](09-call-graph.md)）。
- 按分の計算量は、メソッドの数 × 到達した機能の数と、明細の行の数に比例させる。
- 明細（`shares`）は全件をメモリに持ち、各形式への書き出しは 1 件ずつ流す。約 10 万行（約 1 万メソッド・平均で数機能に到達）では数万〜数十万件・数十〜百数十 MB と見積もり、4 GB のヒープに収める。明細を流しながら作る作りは、見積もりで収まるため採らない。

## 16.7 性能の測り方

**測る対象**：macrozheng/mall（コミット `dcaa93b3150352e5044708d7211b5bed0af4509f`）と apolloconfig/apollo（コミット `19ae732d53c9f1e577f27cb99f6f0d95e257147a`）を、集約の `pom.xml`（`<packaging>pom</packaging>` と、`<modules>` に 2 つを書いたもの）で 1 つの対象ルートにまとめたもの（テストのコードを除いて約 14 万行、うち code 約 10 万行）。エントリポイント定義は `suggest-entrypoints` が出したひな形をそのまま使う。依存 JAR は、ツール自身の実行可能 JAR の `BOOT-INF/lib` から取り出したものを `--classpath` に渡す（依存 JAR の読み込みとメモリを動かすため）。入力の取得は確かめの準備で、ツールの実行ではない。取得したものは `build/perf/` の下に置き、Git に入れない。

**測る環境**：Apple M2・16 GB、Temurin 25、`java -Xmx4g`。前回と同じ機械・同じ入力（同じコミット）で測る。

**手順**

1. `./gradlew bootJar` で実行可能 JAR を作る。
2. `suggest-entrypoints` → `analyze`（1 回目）→ `report`（1 回目の実行のディレクトリから）→ `analyze`（2 回目）の順に動かす。`analyze` は `--format jsonl,json,csv,md` とする。どれも `/usr/bin/time -l -o <段階>.time` と `-Xlog:gc*:file=<段階>.gc.log` を付け、標準出力の各行に時刻を付けて記録する。

**読み方**

| 値 | 読み方 |
|---|---|
| 経過時間 | `<段階>.time` の `real` |
| ①②③の区間 | 標準出力の時刻つきの行（開始 → ①の行 → ②の行 → ③の行）。②の行はグラフ作りと到達の両方の後に出るため、グラフ作りと到達の目標は②の区間で判断する |
| ヒープの最大 | `<段階>.gc.log` の GC の行の「前の値」（`NNNNM->...`）の最大 |
| 常駐メモリ | `<段階>.time` の `maximum resident set size`（参考） |
| 明細の件数 | 実行のディレクトリの `result/shares.jsonl` の行数（16.6 の見積もりと比べる） |

**後退の基準**：変更の後の `analyze` の経過時間とヒープの最大が、どちらも前回の測定の 1.5 倍以内であること。1 回の測定のぶれ（約 2 割）を含めても、明らかな後退だけを見つける幅とする。前回の値は測るたびに更新する。`suggest-entrypoints` と `report` には後退の基準を置かず、16.6 の目標で見る。

**測り直し**：`analyze` を 2 回測り、どちらも基準の内側であることを見る。基準を超えたら、もう 2 回測ってぶれかどうかを見る。測り直しでも 2 回とも超えれば原因を調べる。基準と目標は下げない。

**測る時期**：約 10 万行での測定は時間と入力の取得がかかるため、`./gradlew check` と CI には入れない。リリースの前と、型の解決・按分・出力の作りを変えたときに行う。小さな性能のテスト（16.6）は `./gradlew check` と 3 つの OS の CI で毎回動かす。

## 16.8 決定性

同じ入力・同じ設定・同じルールのバージョンなら、同じ出力を作る。

- 出力の並びはすべて決まった順とする（ディレクトリの走査は名前の順、ファイルは相対パスの順、メソッドと到達はシグネチャの辞書順、機能は `featureId` の辞書順など。[出力](12-outputs.md)）。コールグラフと到達（呼び出し箇所・未解決・最短経路）も同じになる。
- 2 回実行して違ってよいのは次のものだけとする。
  - 実行 ID（実行のディレクトリの名前、すべてのレコードの `runId`、`report.md` の実行 ID）
  - 開始時刻（`run.json` の `startedAt`、`report.md` の開始時刻）
  - `report` の実行では `sourceRunId`（元の実行による）
  - 出力先を変えたときの、出力先を含む絶対パス（`run.json` の設定のパス、`report.md` の「使った設定」、標準出力の要約の出力先）
- `suggest-entrypoints` のひな形は、同じ入力・同じ設定なら 1 バイトも違わない（[suggest-entrypoints](14-suggest-entrypoints.md)）。
- 確かめ方：end-to-end のテストで、同じフィクスチャを 2 回 `analyze` し、実行 ID と開始時刻の行を除いて標準出力と `report.md` が一致することを見る。性能の測定（16.7）の 2 回の `analyze` でも、`result/` と `intermediate/` の全ファイルが、実行 ID と日時を除いてバイト列で一致することを見る。

**3 つの OS で同じ結果**：macOS・Windows・Linux で同じ結果を作る。出力の中のファイルのパスは、対象ルートからの相対パスで区切りを `/` にそろえる。出力のファイルの改行はどの OS でも LF とする。例外は上に挙げた OS の書き方の絶対パスだけとする（[走査](07-scan-and-measure.md)）。

**計測の正しさ**：ファイルごとの code・comment・blank の行数は、フィクスチャと公開 OSS の両方で cloc の結果と一致することを目標とする。単独の CR を行の終わりとして数える点だけは cloc と違うことを限界として受け入れる（[走査と計測](07-scan-and-measure.md)）。

## 16.9 信頼できない入力の扱い

定義ファイル・設定ファイル・ビルド定義・中間データ・ソース・依存 JAR は、悪意のある、または壊れた入力でありうるものとして扱う。

| 決まり | 内容 |
|---|---|
| 1 つの入口で読む | 定義ファイル・設定ファイル・ビルド定義は、すべて `InputText` を通して読む：通常のファイルであること（記号リンクは辿るが、辿った先がディレクトリ・名前付きパイプ・デバイスなら誤り）、大きさの上限つきのバイト列（10 MB）、UTF-8 の厳密な読み込み。`settings.gradle(.kts)` は読めないバイトを置き換えて読む（拾えない書き方として `MODULE_DETECTION_INCOMPLETE` にする）。計測の対象の `.java` だけは大きさの上限を設けずに読む（16.2 の規則で守る） |
| 任意の型を作らない | YAML・JSON・CSV は決まった項目の形にだけ読み込む。Jackson の default typing と `@JsonTypeInfo` を使わない。YAML のタグ・アンカー・別名・マージキー・2 つめの文書は誤りにする（[入力の形式](06-inputs.md)） |
| XML の外部の実体を読まない | `pom.xml` は JDK の StAX で、DTD・外部の実体・外部のスキーマを読まない設定で読み、DOCTYPE と実体の参照は入力の誤りにする |
| 値を名前に使わない | 中間データの中の名前やパスの値を、ファイルの名前やパスとして使わない |
| 値を加工して表示する | 入力から来た値を表示・診断・ひな形に入れるときは `DisplayText` で加工する（[診断](15-diagnostics.md) 15.7） |
| 壊れた入力で全体を止めない | 不正な文字コード・構文エラー・極端に深い入れ子・読めないファイル・壊れた JAR は、そのファイルや JAR だけを続けられる問題（診断）として扱い、ほかのファイルの解析を続ける |
| 止めるもの | ツールの不具合（不変条件の破れ）は内部エラー（終了コード 3）として止める。実行環境の問題（`OutOfMemoryError` など）は捕まえずに止める |
