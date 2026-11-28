## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T19:46:40Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | src/main/java/cherry/fsa/core/InputText.java > readBytes（item を reason・fix に入れる箇所）と src/main/java/cherry/fsa/scan/MavenModuleReader.java > read(pom, relativePath)、表示は src/main/java/cherry/fsa/cli/InputErrorPrinter.java > print | 入力の誤りの「項目」と「直し方」に、解析対象のディレクトリ名から来た相対パスがそのまま入る。設計（security-design.md 6、NFR10.7）は、信頼できない入力から来た値を InputProblem の reason・fix・item に入れるときは必ず DisplayText.quote を通すとしている。再現：pom.xml の `<module>` が、名前に U+202E（右から左への上書き）を含むディレクトリを指し、その中の pom.xml が壊れているプロジェクトに対して `analyze` を実行した。標準エラーは「ファイル：…/a‮EVIL/pom.xml」（ファイルは加工されている）と出す一方、「項目：a<U+202E>EVIL/pom.xml」には制御の文字が生のまま出た。ESC などの制御文字を含むディレクトリ名でも同じ経路を通る（pom.xml の中身には書けないので、実際のディレクトリ名として存在させる必要がある）。解析対象のコードはこのツールにとって信頼できない入力であり、ターミナルの表示を乱せる。テストはこの経路を確かめていない。 | MavenModuleReader と GradleSettingsReader が InputText に渡す item（相対パス）と、InputText が reason・fix に入れる item を DisplayText.quote に通す。あわせて InputErrorPrinter の「項目」の行も、呼び出し側の加工に頼らず quote を通す。制御文字・双方向制御を含むディレクトリ名の pom.xml が壊れているときに、標準エラーに生の制御文字が出ないことを確かめるテストを足す。 | New |
| R-02 | Minor | src/main/java/cherry/fsa/scan/GradleSettingsReader.java > Parser.parseArguments（括弧のない include の終わりを改行だけで判定）と Parser.parse（includeFlat を見ない） | settings.gradle の `include 'app'; include 'lib'`（セミコロンで区切った 1 行の 2 つの呼び出し）は、2 つ目の include まで 1 つの引数の並びとして読まれ、どちらのモジュールも拾われない。再現：この 1 行と app・lib のディレクトリを置いて `--module app` を指定すると「モジュール「app」は検出されていません」になる（指定しなければ、ルート 1 つのまま MODULE_DETECTION_INCOMPLETE の警告だけで続く）。書かれた文字列のとおりに拾えるはずの include を落とす。また `includeFlat` は識別子の照合（`"include"` と完全一致）で読み飛ばされ、拾えない書き方の警告にもならない。ともに警告か入力の誤りで気づけるため重大ではない。 | 括弧のない呼び出しの終わりを、改行に加えて `;` でも判定する。`includeFlat` は拾えない書き方として markIncomplete に回す（または対応する）。`;` 区切りと includeFlat のテストを GradleSettingsReaderTest に足す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage code-generation | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 要件との対応に欠け・孤児・不正な行はない。 |
| ./gradlew check | BUILD SUCCESSFUL（終了コード 0。Spotless・Error Prone・JaCoCo の 80% 行カバレッジの確認・許可した依存の一覧の確認を含む。実行時点では各タスクが UP-TO-DATE で、同じ入力での成功を確認した。code-summary.md は 320 テスト・行カバレッジ 94.33% と記す） | 記録された結果と矛盾しない。品質の目標は緩められていない。 |
| 再現（CLI を bootRun で実行） | 別名の連鎖（アンカー・別名の爆発）、`!!str` のタグ、`<<` のマージキー、`---` の 2 つ目の文書、JSON の重複キーは、いずれも入力の誤りとして集められ、爆発や長い待ちはなかった。出力ディレクトリは作られなかった。 | 安全な読み込み（NFR10.1〜10.3）と「検証の前に何も書かない」（NFR10.8）は、試した範囲で成り立つ。 |
| C4 のインターフェースの形 | `git diff d03e1d4..HEAD` で ProjectScanner・ScanRequest・ScanResult・SourceFile・DefinitionLoader を確認。`loadPlatformRules` が足されただけで、既存の形は保たれている。contract-summary.md の C4 の記述（ScanRequest の 5 項目）と一致する。 | 契約は壊れていない。 |
| 依存 | jackson-dataformat-csv 3.1.8 を Apache-2.0 として許可した一覧とロックに足している（runtime-dependency-allowlist.csv の末尾の 1 行）。ほかの runtime の依存は増えていない。 | 配布物のライセンスの規則に合う。 |

### Summary

入力の安全な読み込み・設定の優先順位・モジュールの検出と選択・誤りの集計は、設計どおりに組まれており、`./gradlew check` も通る。ただし、解析対象のディレクトリ名から来る相対パスが「項目」と「直し方」にそのまま出るので、DisplayText を通すという設計の約束が 1 か所で破れている（Major 1 件。READY の条件の範囲内なので、承認前の修正を勧める）。Gradle の `;` 区切りの include の取りこぼしは Minor。
