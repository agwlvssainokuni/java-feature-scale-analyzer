# Build Instructions — enum の this(...) の修正と互換のコードの片づけ

ビルドの仕組みは変えていません（Gradle 9.9.2、Java 25 の toolchain、Version Catalog、依存のロック）。変わったのは版（`0.1.3`）だけです。

## 1. ビルドと全体の確認

```bash
./gradlew clean check        # Spotless・Error Prone・依存の一覧の確認・checkNotice・全テスト・bootJarTest・JaCoCo 80%
./gradlew printVersion       # → 0.1.3
./gradlew bootJar            # → build/libs/feature-scale-analyzer-0.1.3.jar
java -jar build/libs/feature-scale-analyzer-0.1.3.jar --version   # → fsa 0.1.3
```

## 2. 3 つの OS の CI

`main` へ push すると、`.github/workflows/ci.yml` が macOS・Windows・Linux で `./gradlew check` を実行します。3 つすべてが通ることが、この作業の完了の条件です（NFR2）。

## 3. サンプルの計測し直し（FR7）

```bash
mkdir -p build/self-analysis-cp
(cd build/self-analysis-cp && unzip -q -j -o ../libs/feature-scale-analyzer-0.1.3.jar 'BOOT-INF/lib/*.jar')
java -jar build/libs/feature-scale-analyzer-0.1.3.jar analyze --config samples/self-analysis/fsa.yaml
```

出力の `report.md` と `intermediate/run.json` の絶対パスは `<repo>` に置き換えてからコミットします（`samples/self-analysis/README.md` の「パスの置き換え」）。
