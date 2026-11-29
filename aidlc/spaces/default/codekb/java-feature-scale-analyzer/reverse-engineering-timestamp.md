# Reverse Engineering Timestamp

## Run Record

- Date: 2026-11-29
- Commit: 459ae7414d16461299a9c5f1c2cf74445f586bc0
- 走査：全体（初回）、深さ Minimal、intent guava-cve-fix（scope security-patch）。ビルド・テスト・プログラムは動かしていない。
- 深く読んだもの：ビルドの設定と依存の解決（`build.gradle.kts`・`gradle/`・`gradle.lockfile`・`buildSrc/`・`NOTICE`）、CI（`.github/`）、本体の入口とコマンド（`app`・`cli`）、設計の規則と JAR の中身のテスト。ほかの本体のパッケージ・テスト・フィクスチャは宣言と構成を読んだ。

## Scope of Analysis

```yaml
scope_version: 1
kind: full
intent: guava-cve-fix
fingerprint: d4eeda6796967f050321a1312ca446e833cdd01e
analyzed:
  paths:
    - ./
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
    - buildSrc cherry.fsa.notice
    - build-config
    - ci-workflows
    - test-suite
shallow:
  paths:
    - src/test/resources/fixtures/
    - .idea/
```
