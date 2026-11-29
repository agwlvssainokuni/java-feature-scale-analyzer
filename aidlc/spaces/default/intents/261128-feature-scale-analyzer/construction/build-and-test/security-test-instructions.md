# Security Test Instructions — Feature Scale Analyzer（fsa）

対象の目標：REQ/NFR5（ローカルで完結）・NFR6（ライセンス）・NFR9（壊れた入力への強さ）・NFR10（入力の安全な読み込み）と、それを具体にした各 Unit の security-requirements.md の行（u1/NFR5.x、u2/NFR9.x、u3/NFR5.3〜5.5・NFR9.6〜9.8、u4/NFR5.x・NFR10.x、u5/NFR5.6・5.7・NFR10.9〜10.12、u6/NFR11.x、u7/NFR6.x）。
このツールは利用者の PC で動く CLI で、認証・認可・Web の画面を持たないため、DAST（動いているサーバーへの攻撃）は当てはまらない。確かめるのは、信頼できない入力（解析対象のソース・定義ファイル・設定ファイル・ビルド定義・依存 JAR・中間データ）の扱いと、通信をしないこと、配布物のライセンスである。

## 1. 静的な規則（ArchUnit、`./gradlew check` に入っている）

`cherry.fsa.ArchitectureRulesTest`（13 件）：

| 規則 | 目標 |
|---|---|
| `noNetworkApis`（ソケット・URL の接続・HTTP のクライアント・RMI・JNDI を使わない） | u1/NFR5.1、u3/NFR5.5、u6/NFR5 |
| `noProcessesOrScripts`（`ProcessBuilder`・`Runtime.exec`・`javax.script` を使わない） | u4/NFR5.1・NFR10.5 |
| `analysedCodeIsNeverLoadedOrRun`・`callGraphDoesNotLoadClassesByName`（`URLClassLoader`・`ClassLoaderTypeSolver`・`Class.forName` を使わない） | u3/NFR5.3 |
| `noPolymorphicTypeHandling`（Jackson の default typing・`@JsonTypeInfo` を使わない） | u4/NFR10.1 |
| `untrustedInputFilesAreReadOnlyThroughInputText`（上限つきの読み込みだけ） | u4/NFR10.3 |
| `measurementDoesNotUseThePlatformDefaultCharset` | u2/NFR4.2・NFR4.3 |

コンパイル時の Error Prone（`-Werror`）も `./gradlew check` で動く。

## 2. 悪意のある入力・壊れた入力のテスト（`./gradlew check` に入っている）

| 入力 | テスト | 目標 |
|---|---|---|
| YAML のタグ・アンカーと別名・マージキー・重複キー・2つめの文書・billion laughs | `SafeDocumentsTest`・`DefaultDefinitionLoaderTest`・`AnalyzeEndToEndTest.yamlWithTagsExitsOne` | u1/NFR5.5、u4/NFR10.2 |
| 10 MB を超えるファイル・64 段を超える入れ子・名前付きパイプ・壊れたバイト列 | `InputTextTest`・`SafeDocumentsTest` | u4/NFR10.3・NFR10.6 |
| 外部の実体・DOCTYPE を持つ pom.xml（XXE） | `MavenModuleReaderTest`・`InputsEndToEndTest.pomWithExternalEntityExitsOneWithoutReadingItAndCreatesNothing` | u4/NFR10.4 |
| 対象ルートの外を指すモジュール・記号リンク・循環する記号リンク | `DefaultProjectScannerTest`（`doesNotFollowSymlinkOutsideRoot`・`stopsOnSymlinkCycle`・`modulesOutsideTheRootAreSkippedWithWarnings`・`gradleIncludePointingOutsideOrMissingIsSkipped`） | u1/NFR5.6、u4/NFR4.1 |
| 出力先に `..` を含む値・既にある実行 ID・先に置いた同じ名前のファイル | `FileSystemRunStoreTest`・`IntermediateWriteTest` | u1/NFR5.7、u5/NFR5.6・NFR5.7 |
| 改行のない 2 MB の行・深い入れ子・型の指定・知らない enum・壊れた値の中間データ | `IntermediateReadTest` | u5/NFR10.9〜NFR10.11 |
| 制御文字・長い値・`|`・`=` で始まる値（ターミナルと表・csv の式） | `DisplayTextTest`・`InputErrorPrinterTest`・`MarkdownSectionsTest`・`ReportFormatsTest` | u3/u4/NFR10.7、u5/NFR10.12 |
| 壊れた JAR・壊れたクラスファイル・zip bomb（偽装した中央ディレクトリ）・static 初期化でファイルを作る JAR | `JarInspectorTest`・`TypeResolutionTest` | u3/NFR5.3・NFR9.6・NFR9.7 |
| 数千段の入れ子・30,000 項の連結式・構文エラー・読めないファイル・Shift_JIS のバイト列 | `JavaParserStructureAnalyzerTest`・`ParserThreadTest`・`CallSiteCollectorTest`・`StateMachineLineClassifierTest`・`AnalyzeEndToEndTest` | u2/NFR9.1〜NFR9.5、u3/NFR9.8 |
| ひな形の出力先の既存のファイル・記号リンク・宛先のない記号リンク・書き込みの失敗・権限 | `TemplateFileWriterTest`・`TemplateWriterTest` | u6/NFR11.1〜NFR11.4 |

```bash
./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest' --tests 'cherry.fsa.definition.*' \
  --tests 'cherry.fsa.core.*' --tests 'cherry.fsa.scan.*' --tests 'cherry.fsa.run.*' \
  --tests 'cherry.fsa.callgraph.*' --tests 'cherry.fsa.suggest.*' --tests 'cherry.fsa.app.*'
```

## 3. 実行時に通信しないことの確かめ（この段階で手で動かす）

macOS の `sandbox-exec` で、ネットワークのすべての操作（接続・待ち受け）を禁じてツールを動かす。ツールが通信しようとすれば失敗する。

```bash
P='(version 1)(allow default)(deny network*)'
sandbox-exec -p "$P" curl -s -m 5 https://example.com     # 対照：失敗する（終了コード 6）
J=build/libs/feature-scale-analyzer-0.1.0.jar
R=build/perf/results
sandbox-exec -p "$P" java -Xmx4g -jar $J analyze --project-root build/perf/oss \
  --entrypoints $R/entrypoints.yaml --classpath build/perf/cp --output-dir $R/sandbox/out   # 終了コード 0
sandbox-exec -p "$P" java -jar $J report --run-dir "$(ls -d $R/sandbox/out/*/)" --output-dir $R/sandbox/report  # 0
sandbox-exec -p "$P" java -jar $J suggest-entrypoints --project-root build/perf/oss --output $R/sandbox/ep.yaml  # 0
```

あわせて、解析した OSS の作業ツリーが変わっていないこと（`git -C build/perf/oss/<repo> status --porcelain` が空）で、対象ルートに書かないことを確かめる。

## 4. 配布物とライセンス（`./gradlew check` に入っている ＋ 手で見る）

| 確かめ | コマンド | 目標 |
|---|---|---|
| 同梱する依存が許可した一覧と一致し、選んだライセンスが Apache-2.0・EPL-2.0・MIT だけ | `./gradlew checkRuntimeDependencyAllowlist`、`cut -d, -f4 gradle/runtime-dependency-allowlist.csv \| sort \| uniq -c` | REQ/NFR6、u4/NFR5.2、u6/NFR6、u7/NFR6.5 |
| NOTICE が一覧から作ったものとバイト列で一致 | `./gradlew checkNotice --rerun` | u7/NFR6.2 |
| JAR の中身（LICENSE・NOTICE・ライセンスの本文・依存の告知のファイル・テストの依存がない・5 つの場所の外に項目がない） | `./gradlew bootJarTest --rerun` | u7/NFR6.1・6.3・6.4・6.7・6.11 |
| Web・Actuator・DevTools・HTTP クライアントが JAR にない | `unzip -l $J \| grep -i -c -E 'tomcat\|jetty\|netty\|undertow\|actuator\|devtools\|spring-web\|httpclient\|okhttp'`（0 件） | u1/NFR5.2 |
| NOTICE の組み立ての規則（GPL の行・版の違い・一覧にない依存で失敗） | `./gradlew -p buildSrc test` | u7/NFR6.2・NFR6.5 |

依存の既知の脆弱性の照合（CVE のデータベースとの照合）は、どの Unit の目標にもなく、データベースの取得に通信が要るため、この段階では行わない（CI Pipeline で Dependabot などを検討する余地として残す）。

## 5. リリースのワークフローの確かめ（タグを push せずに手で動かす）

`release.yml` はタグ `v*.*.*` の push でだけ動くため、この段階ではタグを作らない。ワークフローの守りのステップの本文を取り出して手元で動かし、正しい場合に 0、違う場合に 1 になることを確かめる（u7/NFR6.8・NFR6.10）。権限と Actions の固定はファイルを読んで確かめる（NFR6.9）。

```bash
S=build/bt-evidence/release-sim; mkdir -p $S
ruby -ryaml -e 'y=YAML.load_file(".github/workflows/release.yml");
  y["jobs"]["verify"]["steps"].each_with_index{|s,i| File.write("'$S'/verify-#{i}.sh", s["run"]) if s["run"]};
  File.write("'$S'/draft-dup.sh", y["jobs"]["draft"]["steps"][1]["run"])'
GITHUB_SHA=$(git rev-parse HEAD) GITHUB_REF_NAME=v0.1.0 bash $S/verify-3.sh        # 0（main の履歴の上）
GITHUB_SHA=$(git commit-tree -m sim HEAD^{tree}) GITHUB_REF_NAME=v0.1.0 bash $S/verify-3.sh  # 1（main の外）
GITHUB_REF_NAME=v0.1.0 bash $S/verify-4.sh                                          # 0（版が一致）
GITHUB_REF_NAME=v0.1.1 bash $S/verify-4.sh                                          # 1（版が違う）
# draft-dup.sh は gh を、タグの一覧を返す偽物に差し替えて動かす：既にあるタグなら 1、なければ 0
```

ワークフローの実物の初回の実行は、最初のタグ `v0.1.0` の push のときになる（既知の限界）。

## 6. この段階での結果

`test-results.md` の 6・7 を参照。
