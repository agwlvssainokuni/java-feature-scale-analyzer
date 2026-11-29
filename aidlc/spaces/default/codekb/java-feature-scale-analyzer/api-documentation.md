# API の説明

HTTP・gRPC・データベース・メッセージングの API はありません（実行時にネットワークへ接続しない）。外部の API は CLI とファイルの形の 2 つです。

## CLI（picocli、`cherry.fsa.cli`）

最上位のコマンド `fsa`（`--help`・`--version`。サブコマンドなしは入力の誤り）。

### `fsa analyze`

| オプション | 意味 |
|---|---|
| `--project-root <path>` | 解析するプロジェクトのルート（必須。設定ファイルの `projectRoot` でもよい） |
| `--entrypoints <path>` | エントリポイント定義（YAML / JSON。必須。設定ファイルでもよい） |
| `--platform <path>` | 基盤コード定義（YAML / JSON / CSV） |
| `--config <path>` | 設定ファイル。引数が優先。コードは YAML（`.yaml`・`.yml`）と JSON（`.json`）を読む（`ConfigFileReader.java:121-122`）が、オプションの説明・拡張子の誤りの文・README は YAML だけを書く（`code-quality-assessment.md` の誤記 E1〜E4） |
| `--output-dir <path>` | 出力先（既定 `./fsa-out`） |
| `--format <formats>` | `jsonl`・`json`・`csv`・`md` のカンマ区切り（既定 `jsonl,csv,md`） |
| `--allocation <mode>` | `EQUAL_REACH` か `CALL_COUNT`（既定 `EQUAL_REACH`） |
| `--ruleset-version <version>` | ルールのバージョン（既定 1.0） |
| `--lang <lang>` | `ja` か `en`（既定 `ja`） |
| `--include-tests` | テストコードも数える |
| `--module` / `--exclude-module <module>` | 対象 / 外すモジュール（くり返し可） |
| `--exclude <glob>` | 外すパターン（既定の `**/build/**`・`**/target/**` に足す） |
| `--classpath <paths>` | 依存 JAR かそのディレクトリ（OS のパスの区切り） |
| `--verbose` | 詳しいログを標準エラーへ（型の解決の失敗の理由も `type resolution failed at ...`・`argument type unknown: ...` として出る） |

### `fsa report`

`--run-dir <path>`（元の実行のディレクトリ）に加え、`--entrypoints`（解析時と同じ中身であること。digest で確かめる）、`--platform`、`--config`、`--output-dir`、`--format`、`--allocation`、`--ruleset-version`、`--lang`、`--verbose`。既定はすべて元の実行の値。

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

- **入力**：エントリポイント定義（E2、YAML / JSON）、基盤コード定義（E3、YAML / JSON / CSV）、設定ファイル（E4、YAML / JSON。CSV と知らない拡張子は誤り）。`definition.SafeDocuments` が位置つきの木として読み、項目の表に照らして確かめる（多態の型の扱いは ArchUnit で禁止）。
- **出力**：実行のディレクトリ `<出力先>/<実行ID>/`（既存は上書きしない）。`report.md`（6 節）、`result/features.*`・`buckets.*`・`shares.*`、`result/reconciliation.json`（`--format` によらず常に）、`result/result.json`（`json` のとき）、`intermediate/`（JSON Lines、`run.json`・`diagnostics.jsonl`。`--format` によらず常に）。README の出力の表はこの「常に」を書いていない（誤記 E5）。csv は UTF-8（BOM なし）・LF・RFC 4180 で、式として読まれうる値の先頭に `'` を付ける。
- **未解決の呼び出し**：`intermediate/unresolved.jsonl` の 1 行が `callgraph.UnresolvedCall` の 1 件（`callSiteId`・`caller`・`expressionText`・`reason`・`relativePath`・`line`）。`reason` は `NOT_IN_SOURCE`・`NOT_SUPPORTED_YET`・`AMBIGUOUS`・`RECEIVER_UNKNOWN`・`NO_IMPLEMENTATION`・`DYNAMIC`・`RESOLVER_ERROR`（`UnresolvedCall.Reason`）。`RESOLVER_ERROR` は「型の解決の部品そのものが失敗した」ことを表す（`UnsolvedSymbolException` 以外の例外、または部品の中の深い再帰）。0.1.1 から診断のメッセージに原因の例外のクラス名が付く（`RESOLVER_ERROR(IllegalStateException): 式`）。`unresolved.jsonl` に出ない呼び出しは「ソースのメソッドへの辺」か「外部の呼び出し」（件数だけを `CallGraph#externalCallCount` に数える）のどちらかです。0.1.2 から、ソースの型のコンストラクタに解決されたのにソースのシグネチャへ結び付けられない呼び出しは、外部の呼び出しにせず `NOT_IN_SOURCE` の未解決にします（compact constructor を持つ record の `new` が後者に数えられていた不具合の対処）。入れ子の enum の `this(...)` が外側のクラスのコンストラクタへの辺になる不具合は 0.1.3 で直りました。

- **呼び出し箇所**：`intermediate/callsites.jsonl` の 1 行が `callgraph.CallSite` の 1 件（`callSiteId`・`caller`・`callee`・`relativePath`・`line`・`column`・`dispatchTargetCount`）。1 つの式が N 個の実装へ広がると、同じ `callSiteId` の行が N 行出て、どれも `dispatchTargetCount` は N（`SymbolSolverCallGraphBuilder.java:1119-1133`）。0.1.3 では、抽象の宣言そのものへの行はなく、try-with-resources の暗黙の `close()` の行もありません（不具合①②）。実装が見つからず、ラムダで実装されうる型への呼び出しは、`callsites.jsonl` にも `unresolved.jsonl` にも出ません（3 つ目の行き先「何も記録しない」）。直すと、行の数と `dispatchTargetCount` の値、`NO_IMPLEMENTATION` の出方が変わる（形は変えない見込み）。`CallSite` の Javadoc の「u1 では常に 1」は古い（誤記 E13）。
- **理由 `NOT_SUPPORTED_YET`**：形式には残るが、0.1.3 では最終の理由として出ません（自前の解決の途中の値。`reasonOf`、643〜647 行）。`UnresolvedCall.Reason` の Javadoc は古い（誤記 E14）。

## 内部の契約（部品のインターフェース）

`ProjectScanner`・`LineClassifier`・`StructureAnalyzer`・`CallGraphBuilder`（と差し込み口 `CallEdgeContributor`）・`ReachabilityAnalyzer`・`DefinitionLoader`・`AllocationEngine`・`RunStore`・`ReportWriter`・`Messages`・`EntrypointSuggester`。どれが何を受け取り返すかは `component-inventory.md` を参照。

契約の文書（intent 261128-feature-scale-analyzer の `contract-summary.md`）と今のコードの違い（intent enum-ctor-cleanup で確かめ、0.1.3 で片付けた）：`RunStore#writeIntermediate` の 7 引数の default と、結果の record の「u1 の形」の互換のコンストラクタは消え、8 引数の形と正準の形だけが残る。

差し込み口 `CallEdgeContributor` は本番の構成で 1 つも登録しない（`FsaConfiguration.java:90`）。実装は本体になく、テストのラムダだけなので、自己計測では `contributor.contribute(...)`（`SymbolSolverCallGraphBuilder.java:199`）の呼び出しが不具合②の「何も記録しない」に当たり、`CallEdgeContributor.java` がファイルごと未到達に見える。

`StructureAnalyzer` と `CallGraphBuilder` の間は、`StructureResult` が持つ `ParsedSources` で構文木（CompilationUnit）を受け渡します。この構文木は SymbolResolver を持たない構成で作られ、`callgraph.TypeResolution` だけがグラフ作りのあいだ `JavaSymbolSolver` を付けて、終わったら外す、というのが暗黙の契約です（0.1.1。`code-quality-assessment.md` の「修正済み」の節）。また、`ParsedSources` の「宣言 → シグネチャ」には compact constructor の節（`CompactConstructorDeclaration`）も入り、そのシグネチャは正準コンストラクタと同じ `X#<init>(成分の型)` です。`callgraph` は 0.1.2 から、`new` の解決結果（JavaParser の `CanonicalRecordConstructor`、節を持たない）をこの compact constructor のシグネチャへ対応づけます（`code-quality-assessment.md` の「修正済み・0.1.2」）。

## 利用者向けの文書

`docs/specification.md`（と `.en`）が 0.1.3 の振る舞いを章ごとに定め（7 章が呼び出しの解決、7.4 が上書きへの広げと `dispatchTargetCount`、7.8 が未解決の理由、15 章が既知の限界）、`docs/report-guide.md`（と `.en`）が出力の読み方（4 章が枠ごとの読み方、7 章が未解決の理由）を書く。どちらも不具合①②の今の振る舞いを書いているので、直すときは同じ変更で書き換える（行の一覧は `code-quality-assessment.md` の誤記 E19・E20）。

## ビルドの公開タスク（メンテナー向け）

`./gradlew check`（すべての確かめ）、`bootJar`（`build/libs/feature-scale-analyzer-<版>.jar`）、`generateNotice`（`build/generated/notice/NOTICE`）、`checkNotice`、`checkRuntimeDependencyAllowlist`、`bootJarTest`、`printVersion`。関係は `architecture.md` の 3 つ目の図を参照。
