# Unit Test Instructions — JSpecify と NullAway の組み込み

計画は `code-generation-plan.md` です。テストは次の決まりに従います。

- **team.md の Testing Posture（custom）：** この作業には按分の規則と総量の整合の変更がないため、実装の後にその層のテストを書く側に当たります。ただし振る舞いを変えないことを守るため、成功の経路のほかの経路（オプションの省略、エラー終了、空の入力）を覆うテストが足りなければ、変更の前に足します（計画の Step 2）。
- **テスト戦略：** Minimal（要件ごとに 1 つの確かめ）。
- **refactor の決まり：** 新しいテストの下限は足さず、既存のテストは変えずに通ったままにします。

## テストの道具と設定

既存のまま使います（JUnit Jupiter・AssertJ・ArchUnit・JaCoCo、Gradle の `test` タスク）。NullAway が効いていることの確かめは、テストのコードではなく Gradle の検証のタスク `nullAwayCanary`（`check` に含める）で行います。新しいテストの道具は入れません。

## この作業のテストの実行のしかた

NullAway と JSpecify の組み込み（FR1・FR2.1。`-Werror` で警告なしにコンパイルできること）：

```bash
./gradlew compileJava compileTestJava bootJar
```

NullAway が効き続けることの確かめ（FR1.6）：

```bash
./gradlew nullAwayCanary
```

ArchUnit の規則（FR3.1）：

```bash
./gradlew test --tests 'cherry.fsa.ArchitectureRulesTest'
```

成功の経路のほかの経路を覆う既存のテスト（FR2.3・FR2.5、NFR1）：

```bash
./gradlew test --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.app.*'
```

配布物の中身が変わらないこと（FR1.5・NFR3）：

```bash
./gradlew checkRuntimeDependencyAllowlist checkNotice bootJarTest
```

全体の確かめ（この作業の完了の確認に使う検証コマンド）：

```bash
./gradlew check
```

## 要件とテストの対応

| 要件 | 確かめ |
|---|---|
| FR1.1〜FR1.4 | `./gradlew compileJava compileTestJava` と `nullAwayCanary`（main は NullAway の誤りで失敗する設定、テストは外れている設定） |
| FR1.5・NFR3 | `checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`（NullAway が JAR に入らず、同梱のライブラリが変わらない） |
| FR1.6 | `nullAwayCanary`。NullAway を外すと `check` が失敗することを手元で一度確かめる（計画の Step 9） |
| FR2.1 | `./gradlew compileJava compileTestJava bootJar` が `-Werror` で通る |
| FR2.2・FR2.4 | ファイルの一覧と文字列の検索（14 パッケージの `package-info.java`、`@SuppressWarnings("NullAway")` がない）。計画の Step 8 |
| FR2.3・FR2.5・NFR1 | `cherry.fsa.cli.*` と `cherry.fsa.app.*` の既存のテスト（変えずに通る）と、計画の Step 12（固定した入力での 0.1.5 と 0.1.6 の出力、`--help`、エラー終了の比べ） |
| FR3.1 | `ArchitectureRulesTest#coreAndAllocationArePureJava` |
| FR4.1〜FR4.3 | テストのコードではなく、設計書を読んで確かめる |
| FR5.1・FR5.3 | `java -jar build/libs/feature-scale-analyzer-0.1.6.jar --version` と、自己計測のサンプルの総量の整合（計画の Step 11・13） |
| NFR2 | `./gradlew check` |
| NFR5 | `./gradlew clean check --no-build-cache` の時間（計画の Step 1・14、各 3 回の中央値） |

## 3 つの OS での確かめ

`nullAwayCanary` は toolchain の `javac` を使い、パスの区切りを Gradle に任せるので、3 つの OS で同じに動くように書きます。手元（macOS）では上の命令で確かめ、Windows と Linux では push の後の GitHub Actions の CI（`./gradlew check`）で確かめます。

## 期待するカバレッジ

行カバレッジ 80% 以上（JaCoCo、`./gradlew check` の `jacocoTestCoverageVerification`）。プロジェクト全体の下限で、全体のテストで Build and Test が確かめます。下げたり外したりしません。`requireNonNull` や null の確かめを足しても、カバレッジがこの下限を下回らないようにします。

## モックとテストのデータ

- モックは使いません。既存のテストの書き方（picocli のコマンドを実際に起動して出力を取り込む、フィクスチャのプロジェクトを使う）に合わせます。
- 違反のサンプル（カナリア）は `src/nullawayCanary/java/` に置き、main・test のソースセットにも配布物にも入れません。
- 固定した入力の比べ（計画の Step 12）は、タグ `v0.1.5` のソースを `build/compare-v015/` の下に取り出して使います。作業ツリーのファイルは変えません。
