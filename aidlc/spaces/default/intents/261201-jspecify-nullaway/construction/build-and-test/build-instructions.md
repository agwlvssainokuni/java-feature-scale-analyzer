# Build Instructions — JSpecify と NullAway の組み込み（v0.1.6）

上流：`construction/code-generation/code-generation-plan.md`、`construction/code-generation/unit-test-instructions.md`、`construction/code-generation/code-summary.md`。

## 必要なもの

- Java 25 の JDK（Gradle の toolchain で 25 に固定。手元にない場合は toolchain の設定に従って用意する）。
- Gradle は同梱の Gradle Wrapper（`./gradlew`、Windows は `gradlew.bat`）を使う。別に入れる必要はない。
- 依存は Version Catalog（`gradle/libs.versions.toml`）と lockfile（`gradle.lockfile`）のとおりに取り込まれる。今回足した NullAway 0.14.4 は `errorprone` の構成（ビルドの時だけ）、JSpecify 1.0.1 は `compileOnly` で、どちらも配布物の lockfile（runtimeClasspath）を変えない。
- 環境変数・設定ファイル・手元のサービスは要らない。

## ビルドの命令

```bash
./gradlew compileJava compileTestJava bootJar
```

- main のコンパイルでは Error Prone と NullAway（`@NullMarked` のパッケージだけ、ERROR）がかかり、`-Werror` で警告があれば失敗する。テストのコンパイルでは NullAway は外れている。
- 実行可能 JAR は `build/libs/feature-scale-analyzer-0.1.6.jar`。

## ビルドの確かめ

```bash
./gradlew check
```

`check` に含まれるもの：Spotless（`src/nullawayCanary/` を含むライセンスヘッダー）、`test`（ArchUnit の規則を含む）、JaCoCo の行カバレッジ 80%、`nullAwayCanary`（NullAway が効き続けることの確かめ）、許可した一覧（`checkRuntimeDependencyAllowlist`）、NOTICE（`checkNotice`）、`bootJarTest`（JAR の中身）。

版の確かめ：

```bash
java -jar build/libs/feature-scale-analyzer-0.1.6.jar --version
```

`fsa 0.1.6` と出る。

## うまくいかないとき

- **NullAway の誤りでコンパイルが失敗する**：`@NullMarked` のパッケージで null を返す・渡す所がある。null を許す所は `@Nullable` を付け、null にならない前提の所は `Objects.requireNonNull` で示す。`@SuppressWarnings("NullAway")` は使わない（設計書 19 章）。
- **`everyMainPackageIsNullMarked` が失敗する**：新しいパッケージに `@NullMarked` の `package-info.java` がない。ほかのパッケージと同じ形で足す。
- **`nullAwayCanary` が失敗する**：NullAway の設定（`build.gradle.kts` の NullAway の重大度と `-XepOpt`）が外れたか、ERROR より弱くなっている。出力は `build/` の下の `javac-output.txt` にある。
- **zsh でテストを絞る命令が `no matches found` になる**：`--tests 'cherry.fsa.cli.*'` のように、パターンを引用符で囲む。
