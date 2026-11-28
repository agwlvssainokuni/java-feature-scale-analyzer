# Code Summary — u4-inputs（入力の完成）

計画：`code-generation-plan.md`（12 ステップ、すべて完了）。コミット：67d7dfb〜22178b9（ステップごとに 1 つ、`main`、push は未実施）。

## 結果

- `./gradlew clean check` が手元（macOS）で成功。テスト 320 件（失敗・飛ばしなし。記号リンクと名前付きパイプのテストも macOS で実際に動いた）、行カバレッジ 94.33%。Spotless（フィクスチャのヘッダーを含む）・Error Prone・依存の確認も成功。品質の目標は緩めていない。

## ステップごとの中身

| Step | 中身 | 主なファイル |
|---|---|---|
| 1 | 入力を読む入口、値の加工、glob、入力の誤りの集まり、診断の種類 6 つ | `core/InputText.java`、`DisplayText.java`、`Glob.java`、`InputProblem.java`、`FsaInputException.java`、`DiagnosticKind.java` |
| 2 | `jackson-dataformat-csv` 3.1.8 を足す（同じコミットで一覧とロック） | `gradle/libs.versions.toml`、`build.gradle.kts`、`gradle/runtime-dependency-allowlist.csv`、`gradle.lockfile` |
| 3 | 位置つきの安全な読み込み（YAML / JSON / CSV） | `definition/SafeDocuments.java`、`DocumentNode.java` |
| 4 | エントリポイント定義（YAML / JSON）、誤りを 20 件まで集める、正規形の直し方 | `EntrypointDefinitionReader.java`、`DefaultDefinitionLoader.java`、`SignatureText.java`、`TreeChecks.java` |
| 5 | 基盤コード定義（YAML / JSON / CSV） | `PlatformRule.java`、`PlatformRuleReader.java`、`DefinitionLoader.java` |
| 6 | pom.xml（StAX）と settings.gradle(.kts)（字句の読み取り） | `scan/MavenModuleReader.java`、`GradleSettingsReader.java` |
| 7 | モジュールの決め方と列挙、フィクスチャ 5 種類 | `scan/ModuleResolver.java`、`DefaultProjectScanner.java`、`Module.java` |
| 8 | 設定ファイルと優先順位、依存 JAR のディレクトリ、E1 の残りのオプション | `cli/ConfigFileReader.java`、`SettingsResolver.java`、`ClasspathExpander.java`、`run/EffectiveSettings.java` |
| 9 | 入力の誤りの表示、確かめの順番、基盤コード定義を AllocationInput へ、既存の診断の値の加工 | `cli/InputErrorPrinter.java`、`AnalyzeCommand.java` |
| 10 | ArchUnit の規則 3 つ | `ArchitectureRulesTest.java` |
| 11 | end-to-end 10 件 | `app/InputsEndToEndTest.java` |
| 12 | 全体の確認 | — |

## 依存のライセンスの確かめ（jackson-dataformat-csv 3.1.8）

- jar の `META-INF/LICENSE`・`META-INF/NOTICE`・`META-INF/maven/.../pom.xml` の `<licenses>` は、いずれも Apache License 2.0。
- 許可した一覧の行：`tools.jackson.dataformat:jackson-dataformat-csv,3.1.8,Apache-2.0,Apache-2.0,no（通信の機能を持たない）,変更しない・NOTICE に書く,2026-11-29`。ロックファイルで増えたのはこの 1 行だけ。

## 設計から外れた点・追加した点

- YAML のアンカーとタグは、設計（`isCurrentAlias()`・`getObjectId()`・`getTypeId()` を字句で確かめる）より強く、`YAMLParser` を小さく継承して snakeyaml-engine の出来事を 1 つずつ確かめる。Jackson 3.1.8 では値に付いたアンカーが `getObjectId()` に、最初のキーのタグが `getTypeId()` に出ないため。重複キーは Jackson の既定の検出を切り、段 2 で自前で集める。
- ArchUnit の「契約の型だけを公開する」規則の例外に、設計で公開とした `InputText`・`DisplayText`・`Glob`・`SafeDocuments` を足した。「InputText を通して読む」規則から、計測の対象の .java を読む `AnalyzeCommand.classify` だけを外した（設計の「ソースは対象外」）。
- `build` という名前のディレクトリのフィクスチャは `.gitignore` の `build/` に当たるので、`_build_` と書いておき、テストの道具 `InputFixtures` が写すときに `build` に変える（`.gitignore` は変えていない）。
- `EffectiveSettings` の値の出どころに `CONFIG`、コマンドに `REPORT`・`SUGGEST_ENTRYPOINTS` を足した。u1 のコンストラクタは残した。
- ルート直下を 1 つのモジュールとして扱ったとき、要約の次の行にその旨を出す（FR1.1 の 2 つめの受け入れ基準）。

## u1 のテストの期待値の変更（理由はテストのコメントに記載）

- `AnalyzeEndToEndTest.standardOutputIsThreeProgressLinesAndSummary`：SINGLE_MODULE の行が足された。
- `DefaultProjectScannerTest`：SINGLE_MODULE と `sub/target` の EXCLUDED_BY_DEFAULT を足した。外した内部エラーのテスト `rejectsU4OptionsInU1` を消した。
- `YamlDefinitionLoaderTest` を `DefaultDefinitionLoaderTest` に引き継いだ。`AnalyzeCommandTest` の偽物を直した。u2 のテストの期待値は変えていない。

## 残っている課題（u5 などへ申し送り）

- `--allocation CALL_COUNT` は今は u1 の AllocationEngine が内部エラー（終了コード 3）を返す。u5 で CALL_COUNT を実装する。
- 形式は記録するが、u1 の ReportWriter には md だけを渡す。言語の `en` も記録するが表示は日本語。u5 で仕上げる。
- `intermediate/run.json` の `sourceOfEachValue` は、書く部品（u5 の RunStore）がまだないので、`AnalyzeCommandTest` で RunStore に渡る値の出どころを確かめた。
- `platformRules` の当てはめ（BR4.6）と、csv の値の先頭の式の無害化は u5。
- `DisplayText.quote` は 200 文字で切るため、誤りの表示の中の 200 文字を超えるパスは切れる。
- Jackson 3 の YAML は空の値（`key:`）を空の文字列として読むので、空の値は「値がない」ではなく形の誤りや空の文字列として扱われる。
- 3 OS の CI は push していないため未確認。
