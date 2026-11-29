# Reverse Engineering Timestamp

## Run Record

- Date: 2026-11-29
- Commit: d6497674397422da349b6dc04c2321f1853fabd4
- 走査：焦点の走査、深さ Minimal、intent record-ctor-edges（scope bugfix）。前回の記録（2026-11-29、コミット cb0fdd22e3b21515337e6d6fc1e4bd48352f9efa、intent symbol-resolver-fix の焦点の走査）は STALE だったため、その本文を引き継ぎ、深く読んだ範囲はこの回の分だけを記録した。前回の深い範囲はこの回の深い範囲と同じ 4 つで、0.1.1 の時点のソースで読み直して確かめたため、浅い範囲へは移していない（同じパスを両方に書かない）。
- ビルド・テスト・プログラムは動かしていない。根拠は、ソース、既存のサンプルの出力（`samples/self-analysis/output/20261129T081210Z-9ba47b4e/`）の集計、キャッシュ済みの JavaParser 3.28.2 の JAR に対する `javap` だけ。
- 深く読んだもの：`cherry.fsa.structure` と `cherry.fsa.callgraph` の本体とテスト。ほかのパッケージは record と compact constructor の宣言と、いくつかのコンストラクタの呼び出し元を grep で確かめただけ。

## Scope of Analysis

```yaml
scope_version: 1
kind: partial
intent: record-ctor-edges
fingerprint: c35852e22f84f992dc914ba4fbdbfcf0d6eb07e3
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
    - samples/self-analysis/
```
