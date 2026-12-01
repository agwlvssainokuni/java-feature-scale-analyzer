# Requirements — JSpecify と NullAway の組み込み（refactor、v0.1.6）

依頼：「jspecify + nullaway を組み込みたい。」。事前の相談で、`cherry.fsa` 以下の全パッケージに `package-info.java` で `@NullMarked` を付け、NullAway を JSpecifyMode で main のコードだけに ERROR として適用する（テストのコードは対象外）、ツールの振る舞いと解析の結果は変えない、と合意した。

読んだもの：
- コードの知識ベース：`aidlc/spaces/default/codekb/java-feature-scale-analyzer/` の business-overview.md、architecture.md、code-structure.md、code-quality-assessment.md（「null 安全性」の節）。
- 今回の読み取り：`inception/reverse-engineering/developer-scan.md`（Handoff Summary と Technical Debt Signals）。
- 質問への回答：`requirements-analysis-questions.md`（Q1 A、Q2 B、Q3 A、Q4 A、Q5 B、Q6 A）。

## 依頼の分析

- **ねらい**：null に関する誤り（null を返すのに受け手が確かめない、null を渡してはいけない所に渡す）を、コンパイルの時に見つけられるようにする。今後の変更で null の誤りが入り込むのを、ビルドで止める。
- **種類**：リファクタリング（型の注釈と静的解析の追加）。ツールの振る舞い・解析の規則・出力は変えない。
- **範囲**：ビルドの設定（Version Catalog、`build.gradle.kts` の Error Prone の設定）、`src/main/java/` の全パッケージ（14 パッケージ、約 150 ファイル）、ArchUnit の規則 1 つ、設計書（日英の 18 章・19 章）、版の上げとリリース。
- **複雑さ**：標準。注釈を付ける作業は機械的だが、違反は 120〜200 件の見込み（コンパイルしていない見込み、`developer-scan.md`）で、`-Werror` のため NullAway の有効化と違反の解消を同じ変更に入れる必要がある。直すときに振る舞いを変えないことが一番の注意点である。

## 機能の要件

### FR1. NullAway をビルドに組み込む

- **FR1.1** NullAway を Error Prone のプラグインとして、ビルドの時だけ使う依存（`errorprone(...)` の構成）に足す。版は Version Catalog（`gradle/libs.versions.toml`）にまとめる。版は、今の Error Prone（2.53.0）と JDK 25 で動くものを選ぶ。
- **FR1.2** NullAway は main のコンパイル（`compileJava`）だけで有効にし、重大度を ERROR にする。既存の `-Werror` と Error Prone の設定は弱めない。
- **FR1.3** NullAway は JSpecify のモードで動かし、`@NullMarked` を付けたコードを検査の対象にする（対象のパッケージをパッケージ名の一覧で指定する方法ではなく、注釈で決める）。
- **FR1.4** テストのコンパイル（`compileTestJava`）では NullAway を明示的に外す。テストは main と同じパッケージ名を使うので、main の `@NullMarked` が見えても検査されないようにする。
- **FR1.5** NullAway は配布物（実行可能 JAR）に入れない。lockfile（runtimeClasspath）・同梱するライブラリの一覧・NOTICE・`bootJarTest` は、この要件のために変わらない。

受け入れの基準：
- Given 組み込み後のビルド、When main のコードに、`@Nullable` の付いていない戻り値で `null` を返すメソッドを一時的に足して `./gradlew compileJava` を実行する、Then NullAway の誤りでコンパイルが失敗する。
- Given 組み込み後のビルド、When テストのコードに同じ書き方を一時的に足して `./gradlew compileTestJava` を実行する、Then NullAway の誤りは出ない。
- Given 組み込み後のビルド、When `./gradlew bootJar` で作った JAR の `BOOT-INF/lib/` を見る、Then NullAway の JAR は入っていない（`bootJarTest` が通る）。
- **FR1.6** NullAway が有効であることを、自動で確かめ続ける。小さな違反のサンプル（`@Nullable` の付いていない戻り値で null を返すコードなど）を main と同じ NullAway の設定でコンパイルし、失敗することを確かめる仕組みを `./gradlew check` に含める。形（テスト、Gradle のタスクなど）は計画で決める。
  - Given 組み込み後のビルド、When NullAway の設定を外す（または ERROR を WARN に下げる）、Then `./gradlew check` が失敗する。

### FR2. JSpecify の注釈で null を許す所を明示する

- **FR2.1** JSpecify（`org.jspecify:jspecify`）を `compileOnly` で宣言する（Q2）。版は、配布物に推移的に入っている版（1.0.1）とそろえ、Version Catalog にまとめる。実行時は今までどおり Spring Boot を通じて入り、配布物の中身は変わらない。
- **FR2.2** `src/main/java/cherry/fsa/` 以下のすべてのパッケージに `package-info.java` を置き、`@NullMarked` を付ける。ファイルにはほかのソースと同じライセンスヘッダーを付ける（Spotless の `licenseHeader`）。
- **FR2.3** null を「値がない」の意味で使っている所（picocli が値を入れるオプションのフィールドで、指定がないと null のもの、null を返す戻り値、null を受け取る引数、null を入れるフィールド）には `@Nullable` を付け、使う側で確かめる（Q3）。今の意味をそのまま型に書き、振る舞いは変えない。
- **FR2.4** `@SuppressWarnings("NullAway")` は原則使わない（Q4）。型の上では null かもしれないが実際には null にならない所は、`Objects.requireNonNull` などで前提を明示する。どうしても抑えが要る所は、計画（Code Generation の計画）に場所と理由を書き、ご本人の承認を受けたものだけを認める。
- **FR2.5** `Objects.requireNonNull` などの確かめを足すのは、今のコードで null にならないことが分かっている所に限る。null になりうる所に足して、今まで続いていた処理を例外で止めるような変更はしない。

受け入れの基準：
- Given 組み込み後のソース、When `src/main/java/cherry/fsa/` 以下のパッケージを数える、Then どのパッケージにも `@NullMarked` を付けた `package-info.java` がある。
- Given 組み込み後のソース、When `@SuppressWarnings("NullAway")` を検索する、Then 計画で認めた所のほかには見つからない。
- Given 組み込み後のビルド、When `./gradlew check` を実行する、Then NullAway の誤りは 0 件で通る。
- Given JSpecify を `compileOnly` で宣言したビルド、When `./gradlew compileJava compileTestJava bootJar` を実行する、Then どれも `-Werror` のまま警告なしで通る（テストのコンパイルで注釈の型が見つからない警告が出ない）（FR2.1）。
- Given 変更前（0.1.5）の既存のテストのうち、オプションを省いた起動・オプションの組み合わせ・入力の誤りや引数の誤りによるエラー終了（終了コードとメッセージ）・空の入力を扱うもの（`cli`・`app` のテストなど）、When 変更後に同じテストを変えずに実行する、Then すべて通る（FR2.3・FR2.5）。計画では、これらの経路を覆うテストを一覧にし、覆っていない経路が見つかれば、変更の前に確かめるテストを足す。

### FR3. ArchUnit の規則を JSpecify の注釈に合わせる

- **FR3.1** `ArchitectureRulesTest#coreAndAllocationArePureJava` が許す依存に `org.jspecify.annotations..` を足す（Q1）。そのほかの依存（Spring、Jackson、JavaParser など）は今までどおり許さない。

受け入れの基準：
- Given 直した規則、When `core`・`allocation` に `@NullMarked` と `@Nullable` を付けて `./gradlew check` を実行する、Then この規則は通る。
- Given 直した規則、When `core` のクラスに一時的に Spring や Jackson の型への依存を足す、Then この規則は失敗する。

### FR4. 設計書（日英）を書き足す

- **FR4.1** `docs/spec/ja/18-tech-stack.md` と `docs/spec/en/18-tech-stack.md` に、JSpecify（コンパイルの時だけ宣言し、実行時は推移的に入ること）と NullAway（ビルドの時だけ使い、配布物に入れないこと）を書き足す（Q6）。
- **FR4.2** `docs/spec/ja/19-development.md` と `docs/spec/en/19-development.md` に、null の約束（全パッケージを `@NullMarked`、null を許す所は `@Nullable`、NullAway を main だけに ERROR でかけ、テストは外すこと、`@SuppressWarnings("NullAway")` を原則使わないこと、ArchUnit の規則が JSpecify の注釈を許すこと）を書き足す。
- **FR4.3** 書き方は今の設計書の約束（版に結び付けない、初めから決まっていた事項として書く）に従う。日本語版と英語版の内容をそろえる。

受け入れの基準：
- Given 書き足した設計書（日英）、When 18 章・19 章を読む、Then ビルドの設定（`build.gradle.kts`・Version Catalog）と食い違わず、日本語版と英語版で同じことが書かれている。

### FR5. 版を 0.1.6 に上げてリリースする

- **FR5.1** `build.gradle.kts` の `version` を 0.1.6 にし、README・README.en・読み方ガイド（日英）に書かれた版を 0.1.6 にそろえる（Q5）。
- **FR5.2** 作業の最後に、3 つの OS の CI が通ったコミットにタグ `v0.1.6` を付け、リリースの手順（設計書 20 章、README の手順）どおりに公開する。リリースノートは日英で書き、利用者にとっての振る舞いの違いがないことを書く。
- **FR5.3** 自己計測のサンプル（`samples/self-analysis/`）を 0.1.6 で計測し直す。

受け入れの基準：
- Given 0.1.6 の JAR、When `java -jar feature-scale-analyzer-0.1.6.jar --version` を実行する、Then `fsa 0.1.6` と出る。
- Given 公開した Releases、When v0.1.6 を見る、Then JAR と `.sha256` があり、SHA-256 が一致する。
- Given 0.1.6 で計測し直した `samples/self-analysis/`、When 結果を見る、Then 計測は成功し、総量の整合（各機能の合計 ＋ 基盤枠 ＋ 未到達／未帰属枠 ＝ 全体総量）が成り立つ。0.1.5 のサンプルとの差は、今回足したファイル（`package-info.java` など）と行（注釈・確かめ）で説明でき、その説明をリリースノートに書く（FR5.3。計測の対象のソースそのものが変わるので、NFR1 の「版と開始時刻だけが違う」はこのサンプルには当てはめない）。

## 非機能の要件

- **NFR1（互換）** 解析の結果・出力の形・コマンドのオプションと説明・終了コードは変えない。次の 2 つで確かめる。
  - 固定した入力（タグ `v0.1.5` のソース）を 0.1.5 の JAR と 0.1.6 の JAR で計測し、ツールの版と開始時刻のほかは、出力（中間データ・結果・report.md）がすべて一致する。
  - 成功の経路のほかの経路（オプションの省略、エラー終了、空の入力）は、FR2 の受け入れの基準のとおり、変更前の既存のテストが変えずに通ることで確かめる。
- **NFR2（品質の関門）** `./gradlew check` の関門（Spotless、Error Prone と NullAway、JaCoCo の行カバレッジ 80%、ArchUnit、許可した一覧、NOTICE、`bootJarTest`）を弱めずに通す。既存のテストはすべて通ったままにする。3 つの OS の CI が通ったコミットだけをリリースに使う。
- **NFR3（ライセンス）** 配布物に入るライブラリは変えない（JSpecify は今と同じ 1.0.1 が推移的に入ったまま、NullAway は入れない）。同梱するライブラリの一覧と NOTICE は変わらない（project.md の必須の事項）。
- **NFR4（手元で完結）** ツールは実行中にネットワークへ接続しない。今回の変更でネットワークの機能を持つ依存は足さない。
- **NFR5（ビルドの時間）** NullAway を足した後の `./gradlew clean check` の時間は、足す前の 1.5 倍以内とする（コンパイルの時の検査が重くなりすぎないこと）。測り方：同じ手元の PC で、Gradle デーモンを 1 回の実行で温めた後に、変更前と変更後でそれぞれ 3 回ずつ実行し、中央値で比べる。ビルドのキャッシュは使わない（`clean` で消し、`--no-build-cache` を付ける）。

## 制約

- トランクベースで `main` へ直接コミットし、squash はしない。コミットは手順の区切りごとに、日本語のメッセージで行う（team.md・project.md）。
- `-Werror` のため、NullAway の有効化と違反の解消は同じコミットの並びの中で、`check` が通る状態にしてから push する。
- ビルドの時だけ使う道具は配布物に入れない（team.md の Code Style）。配布物に入るライブラリは Apache License 2.0 と互換のものだけ（project.md）。
- 配布物の決まりとリリースの手順は、設計書 20 章と README の手順に従う。

## 前提

- `[assumption]` NullAway の新しい版は、Error Prone 2.53.0 と JDK 25 で動き、JSpecify のモードに追加の javac の引数が要らない。版を選ぶとき（計画）に確かめ、違えば計画で設定を足す。
- `[assumption]` JSpecify は compileClasspath にも推移的に載っているが、main のコンパイルでは直接 `compileOnly` で宣言するので、載っているかどうかに頼らない。テストのコンパイルで注釈の型が要るかどうか（`-Werror` で警告にならないか）は FR2 の受け入れの基準で確かめ、要れば計画で `testCompileOnly` を足す。
- `[assumption]` 注釈のない外部ライブラリ（picocli、JavaParser、Jackson、Spring など）の戻り値と引数は、NullAway の既定どおり null でないとみなす。JavaParser など、null を返すと分かっている API は、計画で扱い（呼び出し側の確かめ、NullAway の設定で null を返すものとして登録するなど）を決める。
- `[assumption]` picocli が反射で値を入れるオプションのフィールドは、指定されないと null のままのものに `@Nullable` を付ける（Q3）。既定値を持つフィールドや必ず指定されるフィールドで、初期化されていないことの違反が出る場合の扱い（初期化子を置く、NullAway の除外の指定を使うなど）は、振る舞いを変えない方法を計画で決める。
- `[assumption]` 違反の見込み（120〜200 件）は、主に null を返す戻り値と null を渡す引数を数えたもので、JSpecify のモードで加わる型引数（総称型）の検査の分は含んでいない。実際の件数は最初のコンパイルで分かる。
- `[assumption]` 違反の数が多ければ、計画の手順を分ける（パッケージごとなど）。

## 範囲の外

- テストのコードへの NullAway の適用と、テストのコードへの注釈。
- null をなくすための書き換え（`Optional` への置き換え、既定値の導入など。Q3）。
- ほかの静的解析の道具（Checkstyle、SpotBugs など）の導入（team.md の Code Style）。
- `buildSrc` の Kotlin のコードへの null の検査（Kotlin は言語で null を扱うため）。
- 解析の規則・出力の形の変更、ほかの依存の更新。

## 要件の出どころ

| 要件 | 出どころ |
|---|---|
| FR1.1〜FR1.4 | 依頼と事前の合意（NullAway を JSpecifyMode で main だけ ERROR、テストは対象外）。`developer-scan.md` の Handoff Summary（compileTestJava で外す必要） |
| FR1.6 | レビューの指摘 R-03 への対応（ご本人の Request Changes） |
| FR1.5・NFR3 | `developer-scan.md` の Handoff Summary（ビルドの時だけの道具）、project.md の必須の事項、team.md の Code Style |
| FR2.1 | Q2 の回答 B |
| FR2.2 | 依頼と事前の合意（全パッケージに `@NullMarked`）、project.md の Code Style（ライセンスヘッダー） |
| FR2.3 | Q3 の回答 A |
| FR2.4 | Q4 の回答 A |
| FR2.5・NFR1 | 事前の合意（振る舞いと解析の結果を変えない）、`developer-scan.md` の Risks |
| FR3.1 | Q1 の回答 A。`developer-scan.md` の Risks（ArchUnit の規則） |
| FR4.1〜FR4.3 | Q6 の回答 A。設計書の書き方の約束（設計書の全面改定のときの決定） |
| FR5.1〜FR5.3 | Q5 の回答 B。README の手順 6、設計書 20 章 |
| NFR2 | team.md の Testing Posture・Code Style、org.md の Testing Posture（refactor は既存のテストが通ったまま） |
| NFR4 | project.md の禁止の事項 |
| NFR5 | 依頼の分析（コンパイルの時の検査が増えること）からの追加。測り方と 1.5 倍のしきい値は、レビューの指摘 R-02 への対応としてご本人が示した直し方で決めた |
