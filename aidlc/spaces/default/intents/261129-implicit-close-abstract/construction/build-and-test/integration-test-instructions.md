# Integration Test Instructions — 暗黙の close() と抽象メソッドの宣言の修正

テスト戦略は Minimal です。新しい結合テストは足さず、既存の end-to-end のテストと、実行可能 JAR を実際に動かすことで結合を確かめます。

## 1. 既存の end-to-end のテスト

`./gradlew check` に入っています（`cherry.fsa.app.*EndToEndTest`、`cherry.fsa.cli.*CommandTest`）。この作業では、①②の振る舞いを確かめる既存のテスト 3 か所の期待値だけを直しました（FR3.6）。按分の end-to-end の期待値は変わっていません。新しく、analyze から report までを通す `CloseAbstractEndToEndTest`（FR3.4・FR3.7）を足しました。

## 2. 実行可能 JAR での確かめ

公開 OSS に対して 3 つのコマンドを動かし、①②で増えた呼び出し箇所と、同じ呼び出し箇所が辺と NO_IMPLEMENTATION の両方に出るときでも、report が中間データを読み直せることを確かめます。

```bash
java -jar build/libs/feature-scale-analyzer-0.1.4.jar suggest-entrypoints --project-root build/perf/oss --output build/perf/results/entrypoints.yaml
java -jar build/libs/feature-scale-analyzer-0.1.4.jar analyze  --project-root build/perf/oss --entrypoints build/perf/results/entrypoints.yaml --classpath build/perf/cp --output-dir build/perf/results/out1 --format jsonl,json,csv,md
java -jar build/libs/feature-scale-analyzer-0.1.4.jar report   --run-dir <analyze の実行のディレクトリ> --format jsonl,json,csv,md   # analyze の中間データを読む
```

期待する結果：3 つとも終了コード 0。`report` が中間データを読み、総量の整合が OK。

Code Generation では、フィクスチャ `fixtures/allocation/close-abstract/` で、analyze から report までと総量の整合を確かめています（code-summary.md）。

## 3. 結果

`test-results.md` の 2・3 を参照してください。
