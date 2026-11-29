# コードの構成

## ディレクトリの構成

| パス | 分類 | 内容 |
|---|---|---|
| `build.gradle.kts`・`settings.gradle.kts` | Configuration | ビルドの定義（プロジェクト名 `feature-scale-analyzer`、版 0.1.0） |
| `gradle/libs.versions.toml` | Configuration | Version Catalog（版の置き場） |
| `gradle.lockfile`・`settings-gradle.lockfile` | Configuration | 依存のロック（runtimeClasspath と bootLoader） |
| `gradle/runtime-dependency-allowlist.csv` | Configuration | 同梱を許可した依存の一覧 |
| `gradle/licenses/` | Static/Asset | 選んだライセンスの本文（Apache-2.0・EPL-2.0・MIT） |
| `gradle/license-header.txt` | Configuration | Spotless のライセンスヘッダー |
| `gradle/wrapper/` | Configuration | Gradle Wrapper（9.9.0） |
| `buildSrc/` | Utility（ビルドの道具） | `cherry.fsa.notice`：NOTICE の組み立ての関数とテスト（Kotlin） |
| `src/main/java/cherry/fsa/` | 本体 | 14 パッケージ、約 150 ファイル、約 22,500 行 |
| `src/main/resources/` | Configuration | `application.yml`、`logback-spring.xml`、`fsa-version.properties` |
| `src/test/java/cherry/fsa/` | Test | 単体・end-to-end・設計の規則・JAR の中身のテスト（約 15,800 行） |
| `src/test/resources/fixtures/` | Test（フィクスチャ） | 解析の入力にする小さな Java のプロジェクトと定義ファイル（allocation・callgraph・inputs・measurement・suggest・walking-skeleton） |
| `src/test/resources/cloc/` | Test | cloc 2.12 の期待値と既知の差 |
| `.github/` | Configuration | CI・リリースのワークフロー、Dependabot |
| `NOTICE`・`LICENSE`・`README.md`・`README.en.md` | Static/Asset | 告知・ライセンス・説明 |
| `.editorconfig`・`.gitattributes`・`.gitignore` | Configuration | UTF-8・LF の固定（NOTICE も LF）、除外 |
| `.idea/` | Configuration（IDE） | IntelliJ IDEA の共有の設定（コミットする約束） |

## 本体のパッケージ

部品ごとの責務と依存は `component-inventory.md` に一度だけまとめています。ここではファイルの分類の傾向だけを書きます。

| パッケージ | 行数 | 主な分類 |
|---|---|---|
| `app` | 373 | Configuration（起動・Bean の登録） |
| `cli` | 2,673 | Controller/Handler（コマンド）、Service（設定の解決） |
| `core` | 1,916 | Model/Entity（record・enum）、例外、Utility |
| `scan` | 1,255 | Service、Model |
| `linecount` | 438 | Service（状態機械） |
| `structure` | 1,950 | Service、Model |
| `callgraph` | 3,839 | Service（型の解決）、Model |
| `reach` | 591 | Service、Model |
| `definition` | 1,677 | Service（安全な読み込み）、Model |
| `allocation` | 1,177 | Service、Model |
| `run` | 2,903 | Repository/DAO（ファイルシステムの実行のディレクトリと中間データ） |
| `report` | 1,535 | Service（書き出し） |
| `messages` | 638 | Static（文言） |
| `suggest` | 1,511 | Service、Utility（ファイル操作） |

## コードの型

- **契約と実装の分離**：各部品は `public interface`（例：`CallGraphBuilder`）と `public record`（結果の型）だけを公開し、実装は package-private の `final class`（例：`SymbolSolverCallGraphBuilder`）。ArchUnit の `componentsExposeOnlyContractTypes` が強制する。
- **不変のデータ**：結果やモデルは `record` で表す。
- **Spring を部品に入れない**：アノテーションと登録は `app.FsaConfiguration` だけ。
- **例外の分類**：`FsaInputException`（終了コード 1）、`FsaSchemaMismatchException`（1）、`FsaInternalException`（3）。続けられる問題は `Diagnostic` として記録する。
- **Javadoc**：日本語で、要件・業務規則の ID（`BR*`・`NFR*`・`FR*`）を引く。
- **ライセンスヘッダー**：すべての `.java`・`.kt`（フィクスチャを含む）の先頭に Apache License 2.0（Copyright 2026 agwlvssainokuni）。
