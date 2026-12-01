# API の説明

HTTP・gRPC・データベース・メッセージングの API はありません（実行時にネットワークへ接続しない）。外部の API は CLI とファイルの形の 2 つです。

## CLI（picocli、`cherry.fsa.cli`）

最上位のコマンド `fsa`（`--help`・`--version`。サブコマンドなしは入力の誤り）。`--help` の文は日本語だけです。

オプションの値は picocli がフィールドへ入れ、与えなければ null のまま残ります（`@Option` に `defaultValue` はない。既定は `SettingsResolver` が決める）。null の扱いから見た注意は `code-quality-assessment.md` の「null 安全性」（intent jspecify-nullaway）。

### `fsa analyze`

| オプション | 意味 |
|---|---|
| `--project-root <path>` | 解析するプロジェクトのルート（必須。設定ファイルの `projectRoot` でもよい） |
| `--entrypoints <path>` | エントリポイント定義（YAML / JSON。必須。設定ファイルでもよい） |
| `--platform <path>` | 基盤コード定義（YAML / JSON / CSV） |
| `--config <path>` | 設定ファイル。引数が優先。コードは YAML（`.yaml`・`.yml`）と JSON（`.json`）を読む（`ConfigFileReader.java:121-122`）。0.1.3 の時点ではオプションの説明・拡張子の誤りの文・README が YAML だけを書いていた（`code-quality-assessment.md` の誤記 E1〜E4）。0.1.4 では report の説明（`ReportCommand.java:88`）と README の見出し（`README.md:138`）が「YAML / JSON」になっている。0.1.5 の analyze の説明も「設定ファイル（YAML / JSON）。引数が優先する」（`AnalyzeCommand.java:124`、intent jspecify-nullaway で見た） |
| `--output-dir <path>` | 出力先（既定 `./fsa-out`。`AnalyzeCommand.java:127`、`SettingsResolver.java:52`） |
| `--format <formats>` | `jsonl`・`json`・`csv`・`md` のカンマ区切り（既定 `jsonl,csv,md`） |
| `--allocation <mode>` | `EQUAL_REACH` か `CALL_COUNT`（既定 `EQUAL_REACH`） |
| `--ruleset-version <version>` | ルールのバージョン（既定 1.0） |
| `--lang <lang>` | `ja` か `en`（既定 `ja`） |
| `--include-tests` | テストコードも数える |
| `--module` / `--exclude-module <module>` | 対象 / 外すモジュール（くり返し可） |
| `--exclude <glob>` | 外すパターン（既定の `**/build/**`・`**/target/**` に足す） |
| `--classpath <paths>` | 依存 JAR かそのディレクトリ（OS のパスの区切り） |
| `--verbose` | 詳しいログを標準エラーへ（型の解決の失敗の理由も `type resolution failed at ...`・`argument type unknown: ...` として出る） |

### `fsa report`（intent help-text-deps で 0.1.4 の時点に読み直した）

`ReportCommand.java` の `@Option`（75〜107 行）と、元の実行の値で埋める `merge`（243〜281 行）。

| オプション | `--help` の説明（0.1.4） | 実際の既定（`merge`） |
|---|---|---|
| `--run-dir <path>` | 元の実行のディレクトリ（analyze が作った `<出力先>/<実行ID>`。必須） | —（作業ディレクトリから解決して正規化。空や正しくないパスは入力の誤り、320〜334 行） |
| `--entrypoints <path>` | 渡すときは、解析したときの定義と中身が同じであること | 元の実行の値。渡せば中間データの digest と比べ、違えば analyze のやり直しを求める（終了コード 1） |
| `--platform <path>` | 既定：元の実行で使ったもの | 元の実行の値（渡さなければ中間データの基盤コードの規則） |
| `--config <path>` | 設定ファイル（YAML / JSON）。引数が優先する | — |
| `--output-dir <path>` | **「出力先（既定：元の実行と同じ出力先）」（91 行）** | **`--run-dir` の親のディレクトリ。親がなければ `--run-dir` そのもの（261〜263 行）**。元の実行の `run.json` の `outputDir` は使わない（NFR10.10）。設定ファイルの `outputDir` も効く。与えなければ出どころは `SOURCE_RUN` と記録される（252〜257 行） |
| `--format <formats>` | 既定：元の実行の値 | 元の実行の値 |
| `--allocation <mode>` | 既定：元の実行の値 | 元の実行の値 |
| `--ruleset-version <version>` | 既定：元の実行の値 | 元の実行の値 |
| `--lang <lang>` | 既定：元の実行の値 | 元の実行の値 |
| `--verbose` | 詳しいログを標準エラーに出す | — |

- 解析の範囲の設定（`projectRoot`・`includeTests`・`modules`・`excludeModules`・`exclude`・`classpath`）は、元の実行の値をそのまま写す（258〜260 行）。
- `--output-dir` の説明と実際の既定は、元の実行のディレクトリを別の場所へ動かしたときに食い違う（intent help-text-deps の変更 (1)。0.1.5 で直した。この回は説明の文を読み直していない）。設計書は正しい（`docs/spec/ja/05-cli.md:66`「`--run-dir` の親のディレクトリ（元の実行と同じ出力先）」、英語版も同じ）。`docs/report-guide{,.en}.md:642` は `--output-dir` を「指定しなければ元の実行の値を使います」の中に含めており、同じずれがある。README・README.en には report のオプションの表がない。
- テスト：`ReportCommandTest#helpListsEveryOptionOfReport`（463〜479 行）はオプションの名前だけを確かめ、説明の文は確かめない。既定の振る舞いは `#mergeKeepsTheScopeOfTheSourceRunAndDefaultsTheOutputToItsParent`（482 行〜）が確かめる。

### `fsa suggest-entrypoints`

`--project-root`、`--output <path>`（既定 `./entrypoints.yaml`。既にあれば上書きしない）、`--config`、`--lang`、`--include-tests`、`--module`、`--exclude-module`、`--exclude`。

### 終了コード

| コード | 意味 |
|---|---|
| 0 | 正常 |
| 1 | 入力の誤り（オプション・定義ファイル・設定ファイル・中間データ・出力先の既存など。誤りは最大 20 件を標準エラーへ） |
| 2 | 総量の整合が取れない（結果は出力する） |
| 3 | 予期しない内部エラー（起動の失敗を含む） |

## ファイルの契約

- **入力**：エントリポイント定義（E2、YAML / JSON）、基盤コード定義（E3、YAML / JSON / CSV）、設定ファイル（E4、YAML / JSON。CSV と知らない拡張子は誤り）。`definition.SafeDocuments` が位置つきの木として読み、項目の表に照らして確かめる（多態の型の扱いは ArchUnit で禁止）。Jackson は `JsonParser` のストリームで読み、databind でクラスへ組み立てることはしない（intent jspecify-nullaway で確かめた）。
- **出力**：実行のディレクトリ `<出力先>/<実行ID>/`（既存は上書きしない）。`report.md`（6 節）、`result/features.*`・`buckets.*`・`shares.*`、`result/reconciliation.json`（`--format` によらず常に）、`result/result.json`（`json` のとき）、`intermediate/`（JSON Lines、`run.json`・`diagnostics.jsonl`。`--format` によらず常に）。0.1.4 の README の出力の表にはこの「常に」が書かれている（0.1.3 の時点の誤記 E5 は直っている）。csv は UTF-8（BOM なし）・LF・RFC 4180 で、式として読まれうる値の先頭に `'` を付ける。
- **未解決の呼び出し**（0.1.3 の時点の記録）：`intermediate/unresolved.jsonl` の 1 行が `callgraph.UnresolvedCall` の 1 件（`callSiteId`・`caller`・`expressionText`・`reason`・`relativePath`・`line`）。`reason` は `NOT_IN_SOURCE`・`NOT_SUPPORTED_YET`・`AMBIGUOUS`・`RECEIVER_UNKNOWN`・`NO_IMPLEMENTATION`・`DYNAMIC`・`RESOLVER_ERROR`（`UnresolvedCall.Reason`）。`RESOLVER_ERROR` は「型の解決の部品そのものが失敗した」ことを表す（`UnsolvedSymbolException` 以外の例外、または部品の中の深い再帰）。0.1.1 から診断のメッセージに原因の例外のクラス名が付く（`RESOLVER_ERROR(IllegalStateException): 式`）。`unresolved.jsonl` に出ない呼び出しは「ソースのメソッドへの辺」か「外部の呼び出し」（件数だけを `CallGraph#externalCallCount` に数える）のどちらかです。0.1.2 から、ソースの型のコンストラクタに解決されたのにソースのシグネチャへ結び付けられない呼び出しは、外部の呼び出しにせず `NOT_IN_SOURCE` の未解決にします（compact constructor を持つ record の `new` が後者に数えられていた不具合の対処）。入れ子の enum の `this(...)` が外側のクラスのコンストラクタへの辺になる不具合は 0.1.3 で直りました。

- **呼び出し箇所**（0.1.3 の時点の記録）：`intermediate/callsites.jsonl` の 1 行が `callgraph.CallSite` の 1 件（`callSiteId`・`caller`・`callee`・`relativePath`・`line`・`column`・`dispatchTargetCount`）。1 つの式が N 個の実装へ広がると、同じ `callSiteId` の行が N 行出て、どれも `dispatchTargetCount` は N（`SymbolSolverCallGraphBuilder.java:1119-1133`）。0.1.3 では、抽象の宣言そのものへの行はなく、try-with-resources の暗黙の `close()` の行もありません（不具合①②。`docs/report-guide.md` は 0.1.4 で直ったと書く。この記録では未確認）。実装が見つからず、ラムダで実装されうる型への呼び出しは、`callsites.jsonl` にも `unresolved.jsonl` にも出ません（3 つ目の行き先「何も記録しない」）。`CallSite` の Javadoc の「u1 では常に 1」は古い（誤記 E13）。
- **理由 `NOT_SUPPORTED_YET`**：形式には残るが、最終の理由として出ません（自前の解決の途中の値。`reasonOf`、643〜647 行、0.1.3）。`docs/report-guide.md:425` も 0.1.4 でこの理由を付ける処理はないと書く。`UnresolvedCall.Reason` の Javadoc は古い（誤記 E14）。

## 内部の契約（部品のインターフェース）

`ProjectScanner`・`LineClassifier`・`StructureAnalyzer`・`CallGraphBuilder`（と差し込み口 `CallEdgeContributor`）・`ReachabilityAnalyzer`・`DefinitionLoader`・`AllocationEngine`・`RunStore`・`ReportWriter`・`Messages`・`EntrypointSuggester`。どれが何を受け取り返すかは `component-inventory.md` を参照。

契約の型（record）の成分のうち、Javadoc が「なければ null」などと null を許すもの（`Diagnostic`・`InputProblem`・`AllocationTarget`・`AllocationShare`・`EffectiveSettings`・`TypeUnit`・`FileMeasurement` など）は、今は注釈がなく Javadoc だけが契約です。一覧は `code-quality-assessment.md` の「null 安全性」（intent jspecify-nullaway）。

契約の文書（intent 261128-feature-scale-analyzer の `contract-summary.md`）と今のコードの違い（intent enum-ctor-cleanup で確かめ、0.1.3 で片付けた）：`RunStore#writeIntermediate` の 7 引数の default と、結果の record の「u1 の形」の互換のコンストラクタは消え、8 引数の形と正準の形だけが残る。

差し込み口 `CallEdgeContributor` は本番の構成で 1 つも登録しない（`FsaConfiguration.java:90`）。実装は本体になく、テストのラムダだけなので、0.1.3 の自己計測では `contributor.contribute(...)`（`SymbolSolverCallGraphBuilder.java:199`）の呼び出しが不具合②の「何も記録しない」に当たり、`CallEdgeContributor.java` がファイルごと未到達に見えた。

`StructureAnalyzer` と `CallGraphBuilder` の間は、`StructureResult` が持つ `ParsedSources` で構文木（CompilationUnit）を受け渡します。この構文木は SymbolResolver を持たない構成で作られ、`callgraph.TypeResolution` だけがグラフ作りのあいだ `JavaSymbolSolver` を付けて、終わったら外す、というのが暗黙の契約です（0.1.1。`code-quality-assessment.md` の「修正済み」の節）。また、`ParsedSources` の「宣言 → シグネチャ」には compact constructor の節（`CompactConstructorDeclaration`）も入り、そのシグネチャは正準コンストラクタと同じ `X#<init>(成分の型)` です。`callgraph` は 0.1.2 から、`new` の解決結果（JavaParser の `CanonicalRecordConstructor`、節を持たない）をこの compact constructor のシグネチャへ対応づけます（`code-quality-assessment.md` の「修正済み・0.1.2」）。

## 利用者向けの文書

- 設計書 `docs/spec/ja/`・`docs/spec/en/`（各 21 ファイル）：目的・制約・コマンドライン（5 章）・入力・解析と按分の規則・出力（12 章）・report（13 章）・診断（15 章）・内部の設計（17 章）・技術の選択（18 章）・開発の約束とテスト（19 章）・リリース（20 章）。0.1.4 の後に、古い仕様書 `docs/specification.md`・`.en.md` を置き換えた（コミット `48060f4`。README と読み方ガイドのリンクも付け替えた）。
- 出力の読み方 `docs/report-guide.md`（と `.en`）：0.1.4 の振る舞いを書く（冒頭の 5・7・9 行に版）。
- 前回までの記録の誤記の一覧（`code-quality-assessment.md` の E4・E19）は古い仕様書の行番号を引いており、設計書への置き換えの後は行番号が合わない。

## ビルドの公開タスク（メンテナー向け）

`./gradlew check`（すべての確かめ）、`bootJar`（`build/libs/feature-scale-analyzer-<版>.jar`）、`generateNotice`（`build/generated/notice/NOTICE`）、`checkNotice`、`checkRuntimeDependencyAllowlist`、`bootJarTest`、`printVersion`、`:dependencies --write-locks`（lockfile の作り直し）。関係は `architecture.md` の最後の図を参照。
