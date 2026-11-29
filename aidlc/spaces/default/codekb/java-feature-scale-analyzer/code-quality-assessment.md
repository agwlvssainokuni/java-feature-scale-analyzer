# コードの品質の評価

## テスト

- 本体：`src/test/java/cherry/fsa/` に約 70 のテストのクラス（約 15,800 行）。buildSrc：`buildSrc/src/test/kotlin/cherry/fsa/notice/` に 5 クラス。`@Test` は合わせて約 556。
- 種類：パッケージごとの単体テスト、フィクスチャに対して CLI を実行する end-to-end テスト（`app/AnalyzeEndToEndTest`・`AllocationEndToEndTest`・`CallGraphEndToEndTest`・`InputsEndToEndTest`・`SuggestEndToEndTest`）、性能（`AllocationPerformanceTest`）、資源の使い方（`callgraph/ResourceUsageTest`）、Java 25 の構文の確かめ（`structure/JavaParserJava25ProbeTest`）、cloc との比較（`cloc/ClocComparisonTest`。CI の Linux では `FSA_REQUIRE_CLOC=true`）、JAR の中身（`packaging/BootJarContentsTest`、`bootJarTest` だけで動く）。
- カバレッジ：JaCoCo 0.8.16、行カバレッジ 80% を下回ると `./gradlew check` が失敗。
- 文字コード：テストの JVM に `stdout.encoding`・`stderr.encoding`・`file.encoding` を UTF-8 で渡す（Windows の CI のため）。

## 静的な確かめと設計の規則

- Error Prone 2.53.0、`-Werror -Xlint:all,-processing,-serial`（違反でビルドが失敗）。
- Spotless：palantir-java-format、ライセンスヘッダー（フィクスチャの `.java` と buildSrc の `.kt` はヘッダーだけ）、行末の空白、末尾の改行。
- `ArchitectureRulesTest`（ArchUnit 1.5.1）：契約の型だけを公開、Spring と picocli は `cli`・`app` だけ、`core`・`allocation` は純粋な Java、依存の向き、循環なし、ネットワークの API なし、解析対象を読み込まない・動かさない（Guava のネットワークまわりを含む）、`callgraph` で名前からクラスを読み込まない、symbol-solver は `callgraph` だけ、既定の文字コードを使わない、信頼できない入力は `InputText` だけ、多態の型の扱いなし、プロセスやスクリプトを起動しない。

## CI/CD

- `.github/workflows/ci.yml`：push と pull request（main）で、ubuntu-24.04・macos-15・windows-2025 の `./gradlew check`、`bootJar`、`java -jar ... --version`・`--help`。テストの結果と JaCoCo の報告を保存。main への push では `dependency-submission`（依存の一覧を依存グラフへ送る。書き込みの権限はこのジョブだけ）。
- `.github/workflows/release.yml`：タグ `v*.*.*` で、タグが main の上にあることと版の一致 → 3 OS の check → JAR と SHA-256 → Releases の下書き（公開は手動）。
- Actions はコミットの識別子で固定し、`persist-credentials: false`、既定の権限は読み取りだけ。
- Dependabot：gradle と github-actions を週 1 回。

## 文書

- `README.md`（日本語）・`README.en.md`：使い方、定義ファイル、出力、終了コード、既知の限界、リリースの手順、ライセンス。
- 本体のクラスは日本語の Javadoc で、要件の ID を引く。

## 評価（3 段階）

| 観点 | 評価 | 根拠 |
|---|---|---|
| 命名の明快さ | good | 部品・役割が名前に表れる（`SafeJarTypeSolver`・`BoundedLineReader` など） |
| 関数の大きさ | fair | ほとんどは小さいが、`SymbolSolverCallGraphBuilder`（1079 行）・`TypeHierarchy`（638 行）が大きい |
| 誤りの扱い | good | 入力の誤り・整合の NG・内部エラーを終了コードで分け、続けられる問題は診断に残す |
| テストの存在 | good | 全部品に単体テスト、end-to-end、設計の規則、JAR の中身 |
| 重複 | good | jsonl・json・csv が同じ行（`ReportRows`）から書く |
| 使われないコード | good | TODO / FIXME / HACK は 0 件 |

## 技術的な負債と注意

- `@SuppressWarnings` が本体に 5 件（`unchecked` 3、`serial` 2）。
- **推移的に同梱される guava の版をプロジェクトが管理していない**（javaparser-parent の版に任せている）。脆弱性の対策で上げるには、Version Catalog と `build.gradle.kts` で版を明示する必要がある（`dependencies.md`）。
- 依存のロックは runtimeClasspath と bootLoader だけで、ビルドの道具・テスト・buildSrc の版は解決のたびに決まる。
- `gradle/runtime-dependency-allowlist.csv` は `split(",")` で読むため、セルにカンマを書けない。
- 「一覧にあるが使っていない依存」は `checkRuntimeDependencyAllowlist` では警告、`NoticeBuilder`（`checkNotice`）では失敗になり、扱いが揃っていない（結果として `check` は失敗する）。
