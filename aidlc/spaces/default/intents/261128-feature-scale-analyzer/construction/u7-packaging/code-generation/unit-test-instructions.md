# Unit Test Instructions — u7-packaging（配布物の仕上げ）

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。この Unit には按分の規則の変更がないため、すべて実装の後にテストを書く）、テスト戦略 Standard。

## テストの道具と設定

- 本体：JUnit 5（Jupiter）・AssertJ・JaCoCo（u1 で設定済み）。
- buildSrc：JUnit 5 と AssertJ（本体の `gradle/libs.versions.toml` の版を versionCatalogs で読む）。buildSrc のテストは、本体のビルドの前に Gradle が自動で動かす。

## この Unit のテストの実行のしかた

buildSrc のテスト（NOTICE の組み立て・ライセンスの確かめ・告知のファイルの一致の規則）：

```bash
./gradlew -p buildSrc test
```

JAR の中身のテスト（bootJar を作ってから動く）：

```bash
./gradlew bootJarTest
```

NOTICE の食い違いの確かめ：

```bash
./gradlew checkNotice
```

u5 の申し送りの直しのテスト：

```bash
./gradlew test --tests 'cherry.fsa.run.*'
```

行カバレッジの確認は別に実行する：

```bash
./gradlew jacocoTestCoverageVerification
```

この Unit の完了の確認に使う検証コマンド：

```bash
./gradlew check
```

## 期待するカバレッジ

- 行カバレッジ 80% 以上（プロジェクト全体の下限。buildSrc は対象外）。下限の設定は下げない。

## 偽物と差し替え

- buildSrc の関数は Gradle の型に依存しないので、一覧の行・pom の内容・jar の項目の名前を文字列で渡してテストする。
- JAR の中身のテストは、`fsa.bootJar` のシステムプロパティで渡された本物の JAR を読む。

## テストのデータ

- buildSrc のテストのデータは、テストの中の文字列。
- release.yml と ci.yml は、YAML として読めることだけを手元で確かめる（ワークフローそのものは GitHub の上で動く）。
