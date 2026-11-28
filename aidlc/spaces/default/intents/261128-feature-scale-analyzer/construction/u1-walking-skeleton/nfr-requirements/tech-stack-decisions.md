# Tech Stack Decisions — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/requirements-analysis/requirements.md`（制約：Java 25・Gradle Kotlin DSL・実行可能 JAR・`cherry.fsa`、NFR6・NFR7・NFR8）、`inception/contract-design/contract-summary.md`（C1〜C7、E1〜E6）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`・`rules.md`。回答は `nfr-requirements-questions.md`（Q1〜Q7）。チームの決まりは team.md（Code Style・Testing Posture・Deployment）、project.md（Mandated：Apache License 2.0 と互換のライブラリだけを同梱）。

ここで決める技術は、u1 だけでなくツール全体で使います。正確なバージョンは Code Generation で、その時点の安定版から選び、`gradle/libs.versions.toml` にまとめます。

## 実行時に使い、配布物に同梱するもの

| 用途 | 選んだもの | ライセンス | 選んだ理由 | 回答 |
|---|---|---|---|---|
| アプリケーションの土台 | Spring Boot 4 系（Web サーバーなし） | Apache-2.0 | ご本人の希望。実行可能 JAR を作りやすい。部品をつなぐ仕組み（DI）を使える | Q5 |
| 入口 | Spring Boot の `ApplicationRunner` | Apache-2.0 | ご本人の指定 | Q5 |
| 引数の解釈 | picocli と、その Spring Boot 連携 | Apache-2.0 | サブコマンド・繰り返せるオプション・`--help`・`--version` が E1 の形に合う | Q2 |
| Java ソースの構文解析 | JavaParser（u3 で型の解決に symbol solver も使う） | Apache-2.0 と LGPL-2.1 以降の二重ライセンス。Apache-2.0 の側を選ぶ | Java 25 に対応しているとのこと（ご本人の確認）。型の解決の仕組みを持つ | Q1 |
| YAML・JSON・CSV | Jackson（databind、YAML と CSV の拡張） | Apache-2.0（YAML の拡張が使う SnakeYAML も Apache-2.0） | E2〜E6 のすべての形式を同じ仕組みで扱え、決まった型にだけ読み込める | Q3 |
| ログ | Logback（Spring Boot の既定）と SLF4J | Logback：EPL-1.0 と LGPL-2.1 の二重ライセンス。EPL-1.0 の側を選ぶ。SLF4J：MIT | ご本人の選択。差し替えの手間がない | Q6 |
| 分数 | Java の標準ライブラリの任意の桁の整数 | （JDK） | 追加の依存が要らない（BR1.2） | — |

### 同梱するときの約束

- 二重ライセンスのもの（JavaParser・Logback）は、選んだ側のライセンスを NOTICE に書きます。EPL-1.0 は弱いコピーレフトで、変更せずにバイナリで同梱する使い方は Apache License 2.0 の配布物と両立します。ソースを変更して同梱しないこととします。
- 新しいライブラリを足すとき、また推移的な依存が増えたときは、採用の前にライセンスを確かめます。u3 で JavaParser の symbol solver を入れるときは、それが使うライブラリ（Javassist・Guava）のライセンスも確かめます。
- 依存のライセンスの一覧は u7 で NOTICE にまとめ、ビルドで一覧を作って確かめられるようにします（NFR6）。

### 動かす環境

- 利用者の PC には Java 25 の実行環境（JRE で足りる）が必要です。JavaParser を選んだため、JDK は要りません。

## ビルドとテストだけに使うもの（配布物に含めない）

| 用途 | 選んだもの | 決めたところ |
|---|---|---|
| ビルド | Gradle（Kotlin DSL）・Wrapper・Version Catalog・toolchain で Java 25 | team.md の Code Style |
| 実行可能 JAR | Spring Boot の Gradle プラグイン | Q5（仕上げは u7） |
| フォーマット・ライセンスヘッダー | Spotless・palantir-java-format | team.md の Code Style |
| 静的解析 | Error Prone | team.md の Code Style |
| テスト | JUnit 5・AssertJ | team.md の Testing Posture |
| 部品の境界とネットワーク API の禁止 | ArchUnit | contract-design Q1、本ステージ Q4 |
| カバレッジ | JaCoCo（行 80%） | team.md の Testing Posture |
| CI | GitHub Actions（macOS・Windows・Linux） | team.md の Testing Posture |

## Spring Boot を使ううえでの決めごと

| ID | 決めごと | 理由 |
|---|---|---|
| NFR8.1 | 部品ごとにパッケージ `cherry.fsa.<部品名>` を分け、外に見せるのは契約のインターフェースと C1 の型と結果の型だけにする。境界は ArchUnit で確かめる | 部品の分離（NFR8）。Spring の DI を使っても、部品どうしは契約のインターフェースでだけつながる |
| NFR8.2 | CoreModel と AllocationEngine は Spring に依存しない純粋な Java にする（Spring のアノテーションや型を使わない）。ほかの部品も、処理の本体は Spring に依存させず、Spring への登録は設定のクラスで行う | 按分と総量の整合のテストを Spring なしで速く先に書けるようにし、report コマンドからも同じ部品を使うため。ArchUnit で確かめる |
| NFR8.3 | 部品をつなぐ順番（WF1）は Cli の部品だけが持つ。`ApplicationRunner` は picocli に引数を渡すだけにする | 解析の流れの持ち主を1か所にする（components.md の Cli） |
| NFR5.2 | Web サーバーを起動しない。Web 系のスターターを入れない | `security-requirements.md` |
| NFR7.4 | コマンドの引数を Spring の設定値として読ませない | ツールのオプションと Spring の設定が混ざらないようにする |
| NFR7.5 | Spring Boot の起動のロゴと起動時のログは出さない。`--verbose` のときだけ詳しいログを出す | FR5.6 のターミナル表示の決まりと Q7 |
| NFR7.6 | 終了コード（0 / 1 / 2 / 3）は picocli が決め、Spring Boot の終了の仕組みを通して `java -jar` の終了コードとして返す。`ApplicationRunner` から例外を外へ出さない | Spring Boot が例外のスタックトレースを表示して、終了コードが 1 に変わるのを防ぐ（BR10.3） |

## 検討して採らなかったもの

- javac の構文木の API：Java 25 の構文に確実に対応するが、利用者に JDK が必要になり、API も低レベルなため、JavaParser を選んだ（Q1）。
- Log4j2 への差し替え：ライセンスはそろうが、ご本人は既定の Logback を選んだ（Q6）。
- Spring Boot の `ApplicationArguments` だけで引数を扱う：サブコマンド・`--help`・検証がないため、picocli を組み合わせる（Q2 の補足）。
- ログのライブラリを使わない案：ご本人は Spring Boot を使うと決めたため、その既定のログを使う（Q5）。

## 未確認の点

| 内容 | いつ確かめるか |
|---|---|
| JavaParser が、フィクスチャに含める Java 25 の構文（record・`var`・switch のパターン）を読めること | Code Generation の最初のステップ（B1 の前提） |
| Spring Boot 4 系・picocli の Spring Boot 連携・JavaParser・Jackson の、Java 25 で動く版の組み合わせ | Code Generation で Version Catalog を作るとき |
