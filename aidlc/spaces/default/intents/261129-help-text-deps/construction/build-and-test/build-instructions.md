# Build Instructions — report --help の説明の修正と依存の更新（v0.1.5）

上流：`construction/code-generation/code-generation-plan.md`、`construction/code-generation/unit-test-instructions.md`、`construction/code-generation/code-summary.md`。

## 必要なもの

- JDK 25（Gradle の toolchain が 25 を選ぶ。手元では Temurin 25 で確かめた）。
- Gradle は同梱の Wrapper（`./gradlew`、9.9.2、SHA-256 を固定）を使う。別に入れる必要はない。
- 依存は `gradle.lockfile` で固定されている。初めてのビルドでは Maven Central から取得する（ビルドの時だけネットワークを使う。ツールの実行時は使わない）。

## 環境の設定

- 環境変数・設定ファイル・手元のサービスは要らない。
- 文字コードは UTF-8、改行は LF（`.editorconfig`・`.gitattributes`）。

## ビルドの命令

```bash
# すべての確かめ（コンパイル、Error Prone、Spotless、テスト、JaCoCo の行カバレッジ 80%、
# 許可した一覧、NOTICE、配布する JAR の中身のテスト）
./gradlew check

# 実行可能 JAR（build/libs/feature-scale-analyzer-0.1.5.jar）
./gradlew bootJar
```

## ビルドの確かめ

```bash
java -jar build/libs/feature-scale-analyzer-0.1.5.jar --version
# → fsa 0.1.5

java -jar build/libs/feature-scale-analyzer-0.1.5.jar report --help
# → --output-dir の行が「出力先（既定：--run-dir の親のディレクトリ）」

./gradlew buildEnvironment
# → ビルドスクリプトのクラスパスの commons-lang3 が 3.22.0
```

`./gradlew bootJarTest` が、`BOOT-INF/lib` の中身が許可した一覧と同じこと（guava は `guava-33.8.0-jre.jar` の 1 つだけ、commons-lang3 は入っていない）と、JAR の `META-INF/NOTICE` がリポジトリの `NOTICE` と同じことを確かめる。

## よくある問題

| 症状 | 原因と対処 |
|---|---|
| 依存の解決で「lock state」の誤り | `gradle/libs.versions.toml` の版と `gradle.lockfile` が合っていない。`./gradlew dependencies --write-locks` で作り直す（手で書かない） |
| `generateNotice` が「版が一覧と違います」で止まる | `gradle/runtime-dependency-allowlist.csv` の版が解決した版と違う。ライセンスを確かめてから一覧を直し、`./gradlew generateNotice` の出力を `NOTICE` に写す |
| `checkNotice` が失敗する | `NOTICE` を手で直した、または写し忘れた。`build/generated/notice/NOTICE` をそのまま写す |
| `spotlessCheck` が失敗する | `./gradlew spotlessApply` で整える（ライセンスヘッダーも付く） |
