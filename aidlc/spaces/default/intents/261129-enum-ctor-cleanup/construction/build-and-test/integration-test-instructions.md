# Integration Test Instructions — enum の this(...) の修正と互換のコードの片づけ

テスト戦略は Minimal です。新しい結合テストは足さず、既存の end-to-end のテストと、実行可能 JAR を実際に動かすことで結合を確かめます。

## 1. 既存の end-to-end のテスト

`./gradlew check` に入っています（`cherry.fsa.app.*EndToEndTest`、`cherry.fsa.cli.*CommandTest`）。片づけで消したコンストラクタとメソッドを使っていたテストは、作り方だけを書き換え、期待値は変えていません（FR4.2）。

## 2. 実行可能 JAR での確かめ（FR4.4）

Jackson による中間データの読み書き、picocli、Spring の経路で、消したものが使われていないことを確かめます。

```bash
java -jar build/libs/feature-scale-analyzer-0.1.3.jar suggest-entrypoints --project-root build/perf/oss --output build/perf/results/entrypoints.yaml
java -jar build/libs/feature-scale-analyzer-0.1.3.jar analyze  --project-root build/perf/oss --entrypoints build/perf/results/entrypoints.yaml --classpath build/perf/cp --output-dir build/perf/results/out1 --format jsonl,json,csv,md
java -jar build/libs/feature-scale-analyzer-0.1.3.jar report   --run-dir <analyze の実行のディレクトリ> --format jsonl,json,csv,md   # analyze の中間データを読む
```

期待する結果：3 つとも終了コード 0。`report` が中間データを読み、総量の整合が OK。

Code Generation では、テストのフィクスチャ（`allocation-e2e`・`suggest-basic`）でも同じことを確かめています（code-summary.md）。

## 3. 結果

`test-results.md` の 2・3 を参照してください。
