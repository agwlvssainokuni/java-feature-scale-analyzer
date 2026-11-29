# Security Requirements — u7-packaging（配布物の仕上げ）

上流の成果物：`inception/units-generation/unit-of-work.md`（U7 の範囲）、`inception/requirements-analysis/requirements.md`（NFR6、NFR5、NFR7）、team.md の Deployment、project.md の Mandated（Apache-2.0 で配布、同梱するライブラリは Apache-2.0 と互換のものだけ）、`gradle/runtime-dependency-allowlist.csv`。回答は `nfr-requirements-questions.md`（Q1〜Q3、すべて A）。

この Unit は機能の部品を足さず、配布物（実行可能 JAR・ライセンスの表記・使い方の説明）と、リリースの手順（タグからの GitHub Actions）を作ります。

## 1. ライセンス（NFR6、Q1）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR6.1 | 実行可能 JAR と配布のファイルには、ツール自身の `LICENSE`（Apache License 2.0）と `NOTICE` を入れる | JAR の中身を確かめるテスト |
| NFR6.2 | `NOTICE` は、許可した依存の一覧（`gradle/runtime-dependency-allowlist.csv`）から Gradle のタスクで作る。ツール自身の告知（名前・著作者 agwlvssainokuni・Apache-2.0）と、同梱する依存ごとの名前・版・選んだライセンス・ソースの入手先（pom の `<url>` か `<scm>`。なければ Maven Central の座標）を、依存の座標（group:artifact）の辞書順に並べる。文字コードは UTF-8（BOM なし）、改行は OS によらず LF（`System.lineSeparator` を使わない）。リポジトリの `NOTICE` は `.gitattributes` で `eol=lf` に固定し、生成したものとバイト列で比べ、食い違えば `./gradlew check` を失敗させる（3 OS で同じ結果。制約 C-07） | check のタスク。依存の一覧の行を1つ変えたテストで失敗することを確かめる。3 OS の CI で通る |
| NFR6.3 | 同梱する依存の jar の中の、`META-INF/` の下（深さは問わない）で、ファイルの名前に `license` か `notice` を大文字小文字を区別せずに含むもの（`LICENSE`・`license.txt`・`NOTICE.md`・`FastDoubleParser-LICENSE` など）をすべて、JAR の `META-INF/licenses/<group>/<artifact>/` に元の相対パスのまま写して同梱する。Apache-2.0 の依存の NOTICE（Apache-2.0 の 4 条 (d) の告知。例：spring-core の `META-INF/notice.txt`）を落とさない。どれも見つからない依存は NOTICE にその旨を書く | JAR の中身を確かめるテスト（spring-core の `notice.txt` が入っていることを含む） |
| NFR6.4 | 選んだライセンス（Apache-2.0・EPL-2.0・MIT）ごとに、ライセンスの本文（リポジトリの `gradle/licenses/Apache-2.0.txt`・`EPL-2.0.txt`・`MIT.txt` に置く公式の本文）を JAR の `META-INF/licenses/Apache-2.0.txt`・`EPL-2.0.txt`・`MIT.txt` に入れる。EPL-2.0 の依存（Logback・jakarta.annotation-api）は、NOTICE にソースの入手先を書く（EPL-2.0 の 3.2 条）。MIT の依存は、NFR6.3 で写した jar の中の LICENSE に著作権の表示があればそれで足りる。なければ、pom の `<organization><name>` を先に、なければ `<developers>` の名前（並びの順）から「Copyright (c) <名前>」を NOTICE に書き、MIT の本文を指す。どれもなければ「著作権の表示は元の配布物を参照：<入手先>」と書き、check の警告（失敗にはしない）を出す | JAR の中身を確かめるテスト |
| NFR6.11 | 実行可能 JAR の根に入る Spring Boot の起動の部品（`org/springframework/boot/loader/**`。`org.springframework.boot:spring-boot-loader`、Apache-2.0）も同梱するコードとして、許可した依存の一覧に行を足し（bootJar が JAR に写すもの）、NOTICE に載せる。取得元は Spring Boot の Gradle プラグインが使う `org.springframework.boot:spring-boot-loader`（版は Spring Boot と同じ。Gradle の依存の解決で取る）。一覧の行の版が Spring Boot の版と一致しなければ check を失敗させる。NFR6.3 の告知のファイルの写しも、この jar に対して行う | JAR の中身を確かめるテスト |
| NFR6.5 | 許可した一覧にないライセンス（GPL など、Apache-2.0 と互換でないもの）を選んだ行があれば、NOTICE のタスクで失敗させる（今の一覧の選んだライセンスは Apache-2.0・EPL-2.0・MIT だけ） | 一覧に GPL の行を足したテストで失敗することを確かめる |

## 2. 配布物の中身（NFR5・NFR7）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR6.6 | 実行可能 JAR は `feature-scale-analyzer-<版>.jar`（E1）で、`java -jar` で3つの OS から起動できる。版は 0.1.0（`-SNAPSHOT` を外す）。`--version` が `build.gradle.kts` の `version` と同じ値を出す（`fsa-version.properties` は u1 のとおりビルドの版から作る） | `ci.yml` の各 OS のジョブに、`./gradlew bootJar` の後で `java -jar build/libs/feature-scale-analyzer-<版>.jar --version` と `--help` を動かし、出力の版が `./gradlew -q printVersion`（足すタスク）と一致することを確かめる手順を足す |
| NFR6.7 | JAR に、テストだけの依存・ビルドだけの道具（JUnit・ArchUnit・Error Prone など）を入れない。JAR に入るのは、`BOOT-INF/classes`（ツール自身）、`BOOT-INF/lib`（許可した一覧と一致）、`BOOT-INF/classpath.idx`・`BOOT-INF/layers.idx`（bootJar が作る目録）、`org/springframework/boot/loader/**`（NFR6.11）、`META-INF/` だけ | JAR の全項目を見て、この4つの外の項目がないこと、`BOOT-INF/lib` が許可した一覧と一致することを確かめるテスト |

## 3. リリースの手順（Q3）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR6.8 | タグ `v<MAJOR>.<MINOR>.<PATCH>` を push すると、リリースのワークフローが (1) タグのコミットが `origin/main` の履歴の上にあること（`git merge-base --is-ancestor <タグのコミット> origin/main`。team.md の「main 上のコミットへタグを付ける」）と、タグの版がビルドの版と一致することを確かめ、(2) 3 OS の `./gradlew check` を通し、(3) `ubuntu-24.04` のジョブだけで実行可能 JAR と、その SHA-256 のファイル（`<JAR の名前>.sha256`）を作って成果物として渡し、(4) 下書きを作るジョブがそれを GitHub の Releases の下書きに添付する。公開はご本人が手で行う。どれかが通らなければ下書きを作らない | ワークフローの中の確かめ（違えば失敗） |
| NFR6.9 | リリースのワークフローの権限は、下書きを作るジョブだけ `contents: write`、ほかは `contents: read`。下書きを作るジョブは、前のジョブの成果物を受け取って `gh release create --draft` を動かすだけで、ソースのチェックアウトの後のビルド・Gradle・キャッシュを使わない（書き込みの権限を持つジョブで第三者のコードを動かさない）。Actions はコミットの SHA で固定（u1 のとおり）。秘密の値は GitHub が渡す `GITHUB_TOKEN` だけを使う | ワークフローのファイルのレビュー |
| NFR6.10 | 公開済みのタグと版は使い回さない（team.md）。同じタグの下書きが既にあれば、上書きせずに失敗させる | ワークフローの中で確かめる |

## 4. 使い方の説明（Q2）

- 日本語の `README.md` と英語の `README.en.md` を置く（同じ内容）。必要なもの（Java 25）、インストール（JAR と SHA-256 の確かめ方）、3つのコマンドと例、定義ファイルと設定ファイルの書き方、出力の読み方、終了コード、既知の限界（u3 の Object の型の受け手、u4 の Gradle の拾えない書き方、入力の誤りの文は日本語だけ、u6 の拾わないもの など、各 Unit から申し送った点）、ライセンス。
- `--help` の文は picocli の説明から出す（日本語。`--lang en` のときも `--help` は日本語。既知の限界に書く）。
