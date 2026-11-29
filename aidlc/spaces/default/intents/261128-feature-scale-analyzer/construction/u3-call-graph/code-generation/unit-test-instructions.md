# Unit Test Instructions — u3-call-graph（到達解析②の完成）

計画：`code-generation-plan.md`。テストの決まり：team.md の Testing Posture（custom。この Unit には按分の規則の変更がないため、すべて実装の後にテストを書く）、テスト戦略 Standard（部品ごとに5〜8件、境界の結合テスト）。

## テストの道具と設定

- JUnit 5（Jupiter）・AssertJ・ArchUnit・JaCoCo（u1 で設定済み）。テストのための追加の依存はない。
- テストで使う JAR（正常・壊れた・重なり型・偽装・上限を超える・Class-Path つき・static の初期化でファイルを作る・300 本の小さな JAR）は、テストの中で `java.util.jar.JarOutputStream` と JDK の `javax.tools.ToolProvider.getSystemJavaCompiler()` で作り、JUnit の一時ディレクトリに置く（リポジトリに入れない）。
- 到達の規則（BR7・BR8）は、CallGraph と StructureResult を直接組み立てた小さなグラフでもテストする（ADR-002）。

## この Unit のテストの実行のしかた

この Unit のテストのクラスに絞って実行するコマンド：

```bash
./gradlew test --tests 'cherry.fsa.callgraph.*' --tests 'cherry.fsa.reach.*' --tests 'cherry.fsa.ArchitectureRulesTest'
```

end-to-end のテスト（`cherry.fsa.app` の `*EndToEndTest`）と、Step 10 の直しのテストも含めて確かめるとき：

```bash
./gradlew test --tests 'cherry.fsa.app.*' --tests 'cherry.fsa.cli.*' --tests 'cherry.fsa.scan.*' --tests 'cherry.fsa.cloc.*'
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

- 行カバレッジ 80% 以上（プロジェクト全体の下限）。全体のテストで Build and Test が確かめる。下限の設定は下げない。

## 偽物と差し替え

- 型の解決の回数の確かめ（NFR1.3）は、内側の解決の部品を数える包みでテストの中から差し替える。
- 差し込み口（FR3.5）は、呼び出し元→呼び出し先の組を1つ足すだけのテスト用の CallEdgeContributor を `CallGraphBuilder.create(List.of(...))` で渡す。
- 開いたファイルの数は `com.sun.management.UnixOperatingSystemMXBean` で数える。Windows ではこのテストの数の確かめだけを飛ばす（解決が通ることは確かめる）。

## テストのデータ

- ソースのフィクスチャ：`src/test/resources/fixtures/callgraph/`（`multi-module`・`cycle`・`call-sites`・`lambda-ref-init`・`dispatch`・`constructors`・`unresolved`・`implicit`・`paths`・`classpath`）。`.java` はライセンスヘッダーと `package` の行を持ち、整形しない。
- 30,000 項の連結式と、回数の確かめの数千行のソースは、テストの中で文字列から作る。
