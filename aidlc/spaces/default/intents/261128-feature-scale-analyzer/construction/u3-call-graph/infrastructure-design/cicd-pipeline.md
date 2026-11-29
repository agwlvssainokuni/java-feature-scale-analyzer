# CI/CD Pipeline — u3-call-graph（到達解析②の完成）

上流の成果物：`construction/u3-call-graph/nfr-design/security-design.md`（1〜6）・`logical-components.md`、`inception/domain-design/components.md`、`construction/u3-call-graph/functional-design/functional-spec.md`（6章のフィクスチャ）、`inception/contract-design/contract-summary.md`。CI の全体（3 OS の行列、`./gradlew check`、権限、Actions の固定、テストを先に書くコミットの例外、u2 で足した Linux の cloc）は `construction/u1-walking-skeleton/infrastructure-design/cicd-pipeline.md` のとおりで、変えません。

この Unit は、配置する資源を持たない部品（library）です。`.github/workflows/ci.yml` の手順は変えません。変えるのは `./gradlew check` が確かめる中身と、依存の一覧だけです。

## 1. `./gradlew check` の中身（追加の分）

| 段階 | 中身 | 止める条件 | 要件 |
|---|---|---|---|
| 単体のテスト | 型の解決（ソース・JDK・JAR、入れ子の JDK の型、ツール自身のクラスパスの型を混ぜない）、上書きへの広げ（総称型・受け継いだ実装）、ラムダ・メソッド参照・初期化・暗黙の super()、未解決の理由、差し込み口、到達・暗黙の紐づけ・最短経路（手で作ったグラフでも）、結果の貯め方の回数 | 失敗 | NFR5.3・NFR5.4・NFR1.3・NFR3.1 |
| 壊れた・悪意のある JAR のテスト | 壊れた zip、壊れたクラスファイル（後ろに正常な JAR）、重なり型の zip、中央ディレクトリを偽装した zip、上限を超える JAR、Class-Path を持つ JAR、static の初期化でファイルを作る JAR（解析してもファイルができない）。JAR はテストの中で JUnit の一時ディレクトリに作り、リポジトリに入れない | 失敗 | NFR5.3・NFR5.5・NFR9.6・NFR9.7 |
| 深い式のテスト | 30,000 項の連結式を含むファイルで、実行全体が終了コード 0 で終わる（u2 のコードのレビューの指摘） | 失敗 | NFR9.8 |
| 値の加工のテスト | 制御文字と長い式を含むソースの未解決の expressionText | 失敗 | NFR10.7 |
| end-to-end のテスト | `multi-module`・`dispatch`・`implicit`・`paths` などのフィクスチャで analyze を動かし、到達と未到達を確かめる。同じ入力を2回解析して結果が同じ | 失敗 | NFR3.1 |
| 境界のテスト（ArchUnit） | `URLClassLoader`・`ClassLoaderTypeSolver`・`JavaSymbolSolver.inject`・`com.google.common.net`・`com.google.common.io.Resources` を使わない。`callgraph` の中で `Class.forName`・`ClassLoader.loadClass` を使わない。symbol solver を使うのは `callgraph` だけ。u1 のネットワークの API の禁止はそのまま | 違反 | NFR5.1・NFR5.3 |
| 依存の確認 | 許可した一覧に javaparser-symbol-solver-core・javassist・guava とその依存・checker-qual の行を、すべての列を埋めて足す。`gradle/libs.versions.toml`・`build.gradle.kts`・`gradle.lockfile` の更新と同じコミットで行う。既にある行（jspecify など）と版が食い違えば、Gradle が選んだ版に直す | 一覧との食い違い | NFR5.1 |

## 2. 性能の確かめ（NFR1.1・NFR1.2）

- 約10万行の公開 OSS での性能の確かめ（グラフ作り 6 分・到達 1 分・全体 10 分、`-Xmx4g`）は、時間がかかり、外の OSS を取得するので、`./gradlew check` にも CI にも入れない。Build and Test の段階で、ご本人の PC で1回測り、結果を記録する。
- `./gradlew check` には、時間でなく回数で見る小さな確かめだけを入れる：数千行の生成したソースで、内側の型の解決の部品が同じ型の名前で呼ばれる回数と、上書きの一覧を求める回数が、型とメソッドの宣言の数を超えないこと（NFR1.3）。共有ランナーの速さに左右されない。時間の上限はテストに入れない。
- 追加するテスト全体の所要時間は、CI の各 OS で 3 分以内を目安にする（`ci.yml` の `timeout-minutes: 20` の中に収める）。テストの JVM のヒープは Gradle の既定（`maxHeapSize` を指定していなければ 512 MB）で足りるように、大きな JAR やソースはテストの中で必要な分だけ作る。足りなければ `build.gradle.kts` の `test` の `maxHeapSize` を 1 GB にする（Code Generation で実測して決め、記録する）。

## 3. OS ごとの扱い

- 3 OS の行列（u1）で、依存 JAR の並び（Windows の `;`）と、JAR のパスの扱いが同じ結果になることを確かめる。
- 開いたままのファイルが増えないこと（`ClassPool.cacheOpenedJarFile = false` の効果。NFR1.2・security-design 1 の 4）は、OS の上限に頼らずに確かめる：300 本の小さな JAR で型を解決した後、Linux と macOS では `com.sun.management.UnixOperatingSystemMXBean.getOpenFileDescriptorCount()` の増え方が 300 本分よりずっと少ない（解決の前と比べて 20 以内）ことを確かめる。Windows ではこの数を取れないので、解決が通ることだけを確かめる。

## 4. 変えないもの

- 動くきっかけ、行列、権限、Actions の固定、成果物の保存、リリースの手順、Linux の cloc の手順は u1・u2 のとおり。
- テストを先に書くコミットの例外は u1 のとおり（この Unit には按分の規則の変更はないため、使わない見込み）。

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR5.1 | 1 の ArchUnit と依存の確認 |
| NFR5.3 | 1 の単体のテスト・JAR のテスト（static の初期化が動かない）・ArchUnit |
| NFR5.4 | 1 の単体のテスト（JDK の型の絞り込み） |
| NFR5.5 | 1 の JAR のテスト（Class-Path） |
| NFR9.6 | 1 の JAR のテスト（壊れた zip・壊れたクラスファイル） |
| NFR9.7 | 1 の JAR のテスト（重なり型・偽装・上限） |
| NFR9.8 | 1 の深い式のテスト |
| NFR10.7 | 1 の値の加工のテスト |
| NFR1.1 | 2（Build and Test での測定、check の小さな確かめ） |
| NFR1.2 | 2（`-Xmx4g`）、3（300 本の JAR） |
| NFR1.3 | 1 の単体のテスト（結果の貯め方の回数） |
| NFR3.1 | 1 の end-to-end のテスト（2回解析して同じ） |
