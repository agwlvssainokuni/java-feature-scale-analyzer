# NFR Requirements の質問 — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/functional-design/functional-spec.md`・`rules.md`、`inception/requirements-analysis/requirements.md`（NFR1〜NFR10）、`inception/contract-design/contract-summary.md`、`inception/delivery-planning/bolt-plan.md`（B1 の前提：AST 解析ライブラリの選定）。

決まっていること（聞き直しません）：Java 25・Gradle（Kotlin DSL）、JUnit 5・AssertJ・JaCoCo 80%・Spotless（palantir-java-format）・Error Prone、境界のテストに ArchUnit、3 OS の GitHub Actions、配布物は1つの実行可能 JAR、同梱するライブラリは Apache License 2.0 と互換のものだけ（team.md・project.md・contract-design Q1）。u1 が持つ非機能要件は NFR5（ローカルで完結）・NFR7（品質）・NFR8（部品の分離）です。性能（NFR1）は u3・u5 の範囲です。

## Q1. [開発] Java ソースの構文解析に使うもの

B1 の前提です。Java 25 の構文を読めること、ライセンスが Apache License 2.0 と互換であることが条件です（raid-log.md R-01）。後の u3 では、型の解決（どのメソッドを呼んでいるか）にも使います。

A. JavaParser（Apache License 2.0 と LGPL の二重ライセンス。型の解決の仕組みを持つ。Java 25 の新しい構文への対応状況は、採用前に確かめる必要がある）
B. JDK に入っている javac の構文木の API（`jdk.compiler` の公開 API。ライブラリを同梱しないのでライセンスの問題がなく、Java 25 の構文は必ず読める。型の解決も javac の仕組みで行える。ただし、利用者の PC に JRE ではなく JDK 25 が必要になる）(Recommended：Java 25 の構文に確実に対応し、同梱するライブラリのライセンス確認も要らないため。利用者は開発者で、JDK を持っている前提にできる)
C. Eclipse JDT Core（EPL-2.0。Apache License 2.0 の配布物に同梱するには注意が要る）
X. Other (please specify)

[Answer]: A（ご本人より「java 25をサポートしているそうです。」）

## Q2. [開発] コマンドの引数の解釈に使うもの

E1 のサブコマンド・オプション・`--help` の一覧を扱います。

A. picocli（Apache License 2.0。サブコマンド・ヘルプの自動作成・型の変換を持つ）(Recommended：E1 の形（サブコマンド・繰り返せるオプション・`--help`・`--version`）にそのまま合い、ライセンスも互換のため)
B. JCommander（Apache License 2.0）
C. ライブラリを使わず自分で書く
X. Other (please specify)

[Answer]: A

## Q3. [開発] YAML・JSON・CSV の読み書きに使うもの

u1 ではエントリポイント定義（YAML）を読むだけですが、後の Unit で JSON・CSV・JSON Lines も扱います（E2〜E6）。定義ファイルは任意の型を作らない安全な読み方にします（NFR10）。

A. Jackson（Apache License 2.0。JSON に加え、YAML と CSV の拡張を持つ。決まった型にだけ読み込む使い方で安全に読める）(Recommended：E2〜E6 のすべての形式を同じ仕組みで扱え、ライセンスも互換のため)
B. YAML は SnakeYAML Engine、JSON は別のライブラリと、形式ごとに選ぶ
X. Other (please specify)

[Answer]: A

## Q4. [品質] 「ネットワークに接続しない」（NFR5）をどう確かめるか

A. ArchUnit のテストで、ツールのコードがネットワークの API（`java.net` の接続・HTTP クライアントなど）を使っていないことを確かめ、違反があれば `./gradlew check` を失敗させる (Recommended：ArchUnit は部品の境界のテストですでに使うことが決まっており、人の確認に頼らず毎回確かめられるため)
B. コードレビューで確かめる（自動のテストは作らない）
X. Other (please specify)

[Answer]: A

## Q5. [運用] 実行中の記録（ログ）

このツールは開発者が手で実行する CLI です。実行中に何を出すかを決めます。

A. ログのライブラリは使わない。進み具合と要約は標準出力、エラーは標準エラーに出し、続けられる問題は診断（Diagnostic）として記録する（u5 で中間データに書く）(Recommended：必要な情報は診断と要約で足り、同梱する依存とライセンスの確認を増やさずに済むため)
B. ログのライブラリ（SLF4J など）を入れ、詳しい記録をファイルに出す
X. Other (please specify)

[Answer]: B（ご本人より「このツール自体をSpring Bootで作りたい。実行可能JARにもしやすいだろう。ApplicationRunnerをツールのエントリポイントとする。」）

## Q6. [開発] ログの出力に使うもの（Q5 の追加の質問）

Spring Boot の既定のログは Logback です。Logback のライセンスは EPL-1.0 と LGPL-2.1 の二重ライセンスで、Apache License 2.0 の配布物に同梱するには EPL-1.0 の側を選び、そのことを NOTICE に書く必要があります（project.md の Mandated）。Spring Boot では、ログの仕組みを Log4j2 に差し替えることもできます。

A. Log4j2 に差し替える（Apache License 2.0。Spring Boot が差し替え用の部品を用意している）(Recommended：同梱するもののライセンスがすべて Apache License 2.0 にそろい、互換の確認と NOTICE の書き方が簡単になるため)
B. Spring Boot の既定の Logback を使い、EPL-1.0 の側を選んで NOTICE に書く
X. Other (please specify)

[Answer]: B

## Q7. [運用] ログの出し先（Q5 の追加の質問）

ターミナルには、①②③の進み具合と要約だけを出す決まりです（FR5.6）。Spring Boot は既定で起動のロゴやログもターミナルに出すため、出し先を決めます。ログにはファイルのパスや解析の途中の情報が入ります。

A. 詳しいログは実行ディレクトリ（`<outputDir>/<runId>/fsa.log`）にだけ書く。ターミナルには進み具合・要約・エラーだけを出し、Spring Boot の起動のロゴと起動時のログは出さない (Recommended：ターミナル表示の決まり（FR5.6）を守れ、ログが実行の出力と一緒に残って後から追えるため。実行ディレクトリができる前の誤りはターミナルのエラー表示だけになる)
B. 決まった場所（作業ディレクトリの `fsa.log`）に書く
C. ファイルには書かず、`--verbose` を付けたときだけターミナルに詳しく出す
X. Other (please specify)

[Answer]: C

## Consolidated Summary Confirmation

- Q1：Java ソースの構文解析には JavaParser を使う（Java 25 に対応しているとのこと。Apache License 2.0 の側を選ぶ。Code Generation の最初に、Java 25 の構文を読めることをフィクスチャで確かめる）
- Q2：引数の解釈は picocli。Spring Boot の `ApplicationRunner` から引数を picocli に渡し、引数を Spring の設定値としては読ませない
- Q3：YAML・JSON・CSV の読み書きは Jackson（決まった型にだけ読み込む）
- Q4：ネットワークに接続しないことは、ArchUnit のテストで毎回確かめる
- Q5：ツール自体を Spring Boot（Web サーバーを起動しない形）で作り、`ApplicationRunner` をツールの入口にする
- Q6：ログは Spring Boot の既定の Logback を使い、EPL-1.0 の側を選んで NOTICE に書く
- Q7：ログはファイルに書かず、`--verbose` を付けたときだけターミナルに詳しく出す。ふだんは進み具合・要約・エラーだけを出し、Spring Boot の起動のロゴと起動時のログは出さない

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
