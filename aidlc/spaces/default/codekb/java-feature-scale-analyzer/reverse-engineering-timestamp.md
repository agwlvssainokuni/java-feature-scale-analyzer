# Reverse Engineering Timestamp

## Run Record

- Date: 2026-11-29
- Commit: cb0fdd22e3b21515337e6d6fc1e4bd48352f9efa
- 走査：焦点の走査、深さ Minimal、intent symbol-resolver-fix（scope bugfix）。前回の記録（2026-11-29、コミット 459ae7414d16461299a9c5f1c2cf74445f586bc0、intent guava-cve-fix の全体の走査）は STALE だったため、その本文を引き継ぎ、深く読んだ範囲はこの回の分だけを記録した。ビルド・テスト・プログラムは動かしていない（JDK の `javap` で同梱の symbol-solver の JAR のクラスファイルを読んだだけ）。
- 深く読んだもの：`cherry.fsa.structure` と `cherry.fsa.callgraph` の本体とテスト。`reach`・`run`・`scan`・`suggest` は宣言と関係する箇所だけを読んだ。前回の intent が変えた版（Version Catalog・constraints・Wrapper・lockfile・許可した一覧・NOTICE・ワークフロー）は確かめて本文を直した。前回の全体の範囲（`./`）は確かめ直していないので浅い範囲へ移した。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: symbol-resolver-fix
fingerprint: 8d970fc0074bbd24a42fdf3f472b555c6201748c
analyzed:
  paths:
    - src/main/java/cherry/fsa/structure/
    - src/main/java/cherry/fsa/callgraph/
    - src/test/java/cherry/fsa/callgraph/
    - src/test/java/cherry/fsa/structure/
  components:
    - cherry.fsa.structure
    - cherry.fsa.callgraph
shallow:
  paths:
    - ./
    - src/test/resources/fixtures/
    - .idea/
    - src/main/java/cherry/fsa/reach/
    - src/main/java/cherry/fsa/run/
    - src/main/java/cherry/fsa/scan/
    - src/main/java/cherry/fsa/suggest/
```
