# Requirements Analysis の質問（JSpecify と NullAway の組み込み）

依頼（「jspecify + nullaway を組み込みたい。」）と、事前に合意した方針（`cherry.fsa` 以下の全パッケージに `package-info.java` で `@NullMarked`、NullAway は JSpecifyMode で main のコードだけに ERROR、テストのコードは対象外、ツールの振る舞いと解析の結果は変えない）を進めるうえで、コードを読んで分かったことのうち、決めておきたい点だけを聞きます。違反の直し方の細部（どこに `@Nullable` を付けるか）は計画の段階で決めます。

## Q1. [開発者] ArchUnit の規則と JSpecify の注釈がぶつかる点をどうするか

`ArchitectureRulesTest#coreAndAllocationArePureJava` は、`core` と `allocation` のパッケージが `java..` と自分たちだけに依存することを求めています。`package-info.java` の `@NullMarked` や、メソッドの `@Nullable`（`org.jspecify.annotations`）を置くと、この規則で `./gradlew check` が失敗します。

A. 規則が許す依存に `org.jspecify.annotations..` を足す（おすすめ。注釈は振る舞いを持たず、規則の目的「フレームワークに依存しない純粋な計算」は保たれるため。全パッケージを同じ扱いにできる）
B. `core` と `allocation` には `@NullMarked` を付けない（規則はそのまま。ただし 2 つのパッケージは null の検査の外に残る）
X. Other (please specify)

[Answer]: A

## Q2. [開発者] JSpecify の依存をどう宣言するか

JSpecify 1.0.1 は Spring Boot を通じて推移的に配布物へ入っています（許可した一覧と NOTICE にも載っています）。コードが直接使うようになるので、宣言の仕方を決めます。

A. `implementation` で直接宣言し、版を 1.0.1 にそろえる（おすすめ。直接使うものは直接宣言するほうが、Spring Boot の版を上げたときに黙って消えたり変わったりしない。配布物の中身は変わらない）
B. `compileOnly` で宣言する（コンパイルの時だけ。実行時は今までどおり推移的に入る）
C. 宣言しない（推移的な依存のまま使う）
X. Other (please specify)

[Answer]: B

## Q3. [開発者] null を入れてもよい値をどう扱うか（picocli のオプションなど）

picocli が値を入れるフィールドが 33 あり、指定されないと null のままのものがあります。ほかにも、null を「値がない」の意味で使っている戻り値や引数があります。

A. null を許す所には `@Nullable` を付け、使う側で確かめる。振る舞いは変えない（おすすめ。今の意味をそのまま型に書くだけなので、出力が変わらない）
B. 既定値を入れたり `Optional` に置き換えたりして、null をできるだけなくす（コードの形が大きく変わり、振る舞いが変わる危険がある）
X. Other (please specify)

[Answer]: A

## Q4. [開発者] NullAway の警告を抑える書き方を許すか

型の上では null かもしれないが、実際には null にならない所（初期化の順番で保証される所など）があります。

A. `@SuppressWarnings("NullAway")` は使わない。そうした所は `Objects.requireNonNull` などで前提を明示する。どうしても要る所は、計画で理由を書いて個別に認める（おすすめ。抑えた所が増えると検査の意味が薄れるため）
B. 理由をコメントに書けば `@SuppressWarnings("NullAway")` を使ってよい
X. Other (please specify)

[Answer]: A

## Q5. [リリース担当] 版を上げてリリースするか

ツールの振る舞いは変わらないので、利用者にとっての違いはありません。

A. 版は 0.1.5 のまま、今回はリリースしない。次に利用者に見える変更を出すときに一緒に出す（おすすめ。振る舞いの変わらない内部の変更だけで版を出す理由がないため）
B. 版を 0.1.6 に上げ、作業の最後にリリースする
X. Other (please specify)

[Answer]: B

## Q6. [開発者] 設計書に書き足すか

設計書の 18 章（技術の選定）と 19 章（開発の約束とテスト）は、ビルドの時だけ使う道具と静的解析（Error Prone）を定めています。

A. 日本語版と英語版の 18 章・19 章に、JSpecify と NullAway（範囲・設定・ERROR の扱い・テストを外すこと）を書き足す（おすすめ。設計書は開発の約束までを書く文書なので、書かないと実際と食い違う）
B. 設計書は変えない
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- 範囲（事前の合意）：`cherry.fsa` 以下の全パッケージに `package-info.java` で `@NullMarked`。NullAway は JSpecifyMode で main のコードだけに ERROR。テストのコードは対象外。ツールの振る舞いと解析の結果は変えない
- ArchUnit：`coreAndAllocationArePureJava` の許す依存に `org.jspecify.annotations..` を足す（Q1）
- JSpecify の依存：`compileOnly` で宣言する。実行時は今までどおり Spring Boot 経由で入る（Q2）
- null を許す値：`@Nullable` を付けて使う側で確かめ、振る舞いは変えない（Q3）
- 警告の抑え：`@SuppressWarnings("NullAway")` は原則使わず、`Objects.requireNonNull` などで前提を明示する。どうしても要る所は計画で理由を書いて個別に認める（Q4）
- リリース：版を 0.1.6 に上げ、作業の最後にリリースする（Q5）
- 設計書：日本語版と英語版の 18 章・19 章に JSpecify と NullAway を書き足す（Q6）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
