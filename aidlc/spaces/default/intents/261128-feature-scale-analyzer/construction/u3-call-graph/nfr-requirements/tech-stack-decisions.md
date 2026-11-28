# Tech Stack Decisions — u3-call-graph（到達解析②の完成）

上流の成果物：`construction/u3-call-graph/functional-design/functional-spec.md`・`rules.md`、`functional-design-questions.md`（Q1：A）、`inception/requirements-analysis/requirements.md`（NFR1・NFR5・NFR6）、`inception/contract-design/contract-summary.md`。u1 の技術の決定（Java 25、JavaParser 3.28.2 を Apache-2.0 の側で使う）はそのままです。

## 決定

| 対象 | 決定 | 理由 | 採らなかった案 |
|---|---|---|---|
| 型の解決（BR1.1） | `com.github.javaparser:javaparser-symbol-solver-core` 3.28.2（javaparser-core と同じ版）。`CombinedTypeSolver` に、ソースの型（u2 の構文木から引く）、JDK だけに限った `ReflectionTypeSolver`、指定された JAR ごとの `JarTypeSolver` の順で入れる | Functional Design の Q1 で A。戻り値をつないだ呼び出し・総称型・オーバーロード・依存 JAR の型を解決できる（FR3.11） | 自前の解決を広げる（作る量が多く精度が下がる）、依存 JAR のときだけ使う |
| JAR の読み方（NFR5.3） | `JarTypeSolver`（javassist でクラスファイルを読む）。クラスローダーでは読み込まない | 解析対象のコードを動かさない | `ClassLoaderTypeSolver`・`URLClassLoader`（static の初期化が動く） |
| 結果の貯め方（NFR1.3） | 型の解決の部品の中の貯める仕組みに加え、自前の対応表（型の名前 → 結果、メソッドの宣言 → 子の型の上書きの一覧）を作る | 同じ解決を繰り返さない | 毎回解決する |

## 足す依存とライセンス（NFR6、project.md の Mandated）

配布物に含める依存が増えます。採用の前に、jar の中のライセンスの表記で確かめ、許可した一覧に記録します（Code Generation の最初のステップ）。版は javaparser-parent 3.28.2 の pom が決めるもの（Maven Central の pom で確かめた値）です。

| 依存 | 版 | ライセンス | 選ぶ側 | 通信の機能 |
|---|---|---|---|---|
| `com.github.javaparser:javaparser-symbol-solver-core` | 3.28.2 | LGPL-3.0 または Apache-2.0（二重） | Apache-2.0 | なし |
| `org.javassist:javassist` | 3.31.0-GA | MPL-1.1・LGPL-2.1・Apache-2.0 の三重 | Apache-2.0 | なし |
| `com.google.guava:guava` | 33.6.0-jre | Apache-2.0 | — | なし（ネットワークの API を含むが使わない。ArchUnit で解析対象の部品からの使用を見る） |
| guava の依存（`failureaccess`・`listenablefuture`・`jspecify`・`error_prone_annotations`・`j2objc-annotations`） | guava が決める版 | Apache-2.0 | — | なし |
| `org.checkerframework:checker-qual` | 3.55.1 | MIT | — | なし |

- MIT は Apache-2.0 と互換があり、配布物に含めてよい（NOTICE にライセンスの表記を書く）。
- 実際の版と、guava の依存の一覧は、Code Generation で Gradle の依存の解決の結果とロックファイル（`gradle.lockfile`）で固定し、許可した一覧に実際の値を書く。すでに一覧にある依存（例：`jspecify` 1.0.1）と版が食い違えば、Gradle が選んだ1つの版を一覧に書き、古い行を直す。違うライセンスのものが入れば、採用せずにご本人に相談する。
- guava のネットワークまわり（`com.google.common.net` など）は使わない。u1 の ArchUnit の規則（`java.net` の禁止）に、`com.google.common.net` と `com.google.common.io.Resources`（URL を読む）の禁止を足す。

## 依存の変更

- 足す：上の表のもの（実行時、配布物に含める）。`gradle/libs.versions.toml`・`build.gradle.kts`・`gradle/runtime-dependency-allowlist.csv`・ロックファイルを同じコミットで更新する。
- 消す：なし。
