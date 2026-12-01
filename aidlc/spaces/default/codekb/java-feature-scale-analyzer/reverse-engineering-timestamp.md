# Reverse Engineering Timestamp

## Run Record

- Date: 2026-12-02
- Commit: aebd39e6b5b7a1d6a75e38c1e0bc352b493db1b6
- 走査：焦点の走査、深さ Minimal、intent jspecify-nullaway（scope refactor）。前回の記録（2026-11-30、コミット eeabe9b65e35220d86aa58852ff692cdbe271eeb、intent help-text-deps の焦点の走査）は STALE だったため、その本文を引き継ぎ、深く読んだ範囲はこの回の分だけを記録した。前回の深い範囲は浅い範囲へ移した。
- ビルド・テスト・プログラムは動かしていない（コンパイルもしていない）。根拠はビルドの定義と `src/main/java/` のソースを読んだこと。
- 深く読んだもの：Error Prone の設定と依存の構成（`build.gradle.kts`、Version Catalog、`buildSrc` の 2 つのビルドの定義）と、`src/main/java/` の全体を null の扱いの観点で（全ファイルを対象に null の書き方を検索し、`cli`・`callgraph`・`definition`・`core` の該当箇所を通読した）。`gradle.lockfile`・許可した一覧・`ArchitectureRulesTest` はスナップショットの範囲の外なので、該当の行だけを読み、浅い範囲に記録した。
- 開発者の走査の結果：`aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/reverse-engineering/developer-scan.md`。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: jspecify-nullaway
fingerprint: fa949b226ea636b87c47749bef47832df6135288
analyzed:
  paths:
    - build.gradle.kts
    - gradle/libs.versions.toml
    - buildSrc/build.gradle.kts
    - buildSrc/settings.gradle.kts
    - src/main/java/
  components:
    - cherry.fsa.app
    - cherry.fsa.cli
    - cherry.fsa.core
    - cherry.fsa.scan
    - cherry.fsa.linecount
    - cherry.fsa.structure
    - cherry.fsa.callgraph
    - cherry.fsa.reach
    - cherry.fsa.definition
    - cherry.fsa.allocation
    - cherry.fsa.run
    - cherry.fsa.report
    - cherry.fsa.messages
    - cherry.fsa.suggest
    - build-config
shallow:
  paths:
    - ./
    - buildSrc/src/
    - buildSrc/src/main/kotlin/cherry/fsa/notice/NoticeBuilder.kt
    - buildSrc/src/main/kotlin/cherry/fsa/notice/Allowlist.kt
    - buildSrc/src/test/kotlin/cherry/fsa/notice/
    - gradle.lockfile
    - gradle/runtime-dependency-allowlist.csv
    - settings.gradle.kts
    - src/main/resources/
    - NOTICE
    - README.md
    - README.en.md
    - docs/
    - docs/spec/
    - docs/spec/ja/18-tech-stack.md
    - docs/spec/en/18-tech-stack.md
    - docs/report-guide.md
    - docs/report-guide.en.md
    - src/test/java/cherry/fsa/
    - src/test/java/cherry/fsa/ArchitectureRulesTest.java
    - src/test/java/cherry/fsa/packaging/BootJarContentsTest.java
    - src/test/java/cherry/fsa/cli/ReportCommandTest.java
    - src/test/java/cherry/fsa/callgraph/
    - src/test/java/cherry/fsa/app/CallGraphEndToEndTest.java
    - src/test/java/cherry/fsa/reach/
    - src/test/java/cherry/fsa/structure/
    - src/test/resources/fixtures/
    - samples/self-analysis/
    - .idea/
```
