# Security Requirements — u7-packaging（配布物の仕上げ）

上流の成果物：`inception/units-generation/unit-of-work.md`（U7 の範囲）、`inception/requirements-analysis/requirements.md`（NFR6、NFR5、NFR7）、team.md の Deployment、project.md の Mandated（Apache-2.0 で配布、同梱するライブラリは Apache-2.0 と互換のものだけ）、`gradle/runtime-dependency-allowlist.csv`。回答は `nfr-requirements-questions.md`（Q1〜Q3、すべて A）。

この Unit は機能の部品を足さず、配布物（実行可能 JAR・ライセンスの表記・使い方の説明）と、リリースの手順（タグからの GitHub Actions）を作ります。

## 1. ライセンス（NFR6、Q1）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR6.1 | 実行可能 JAR と配布のファイルには、ツール自身の `LICENSE`（Apache License 2.0）と `NOTICE` を入れる | JAR の中身を確かめるテスト |
| NFR6.2 | `NOTICE` は、許可した依存の一覧（`gradle/runtime-dependency-allowlist.csv`）から Gradle のタスクで作る。ツール自身の告知（名前・著作者 agwlvssainokuni・Apache-2.0）と、同梱する依存ごとの名前・版・選んだライセンス・ソースの入手先（pom の `<url>` か `<scm>`。なければ Maven Central の座標）を並べる。リポジトリの `NOTICE` と食い違えば `./gradlew check` を失敗させる | check のタスク。依存の一覧の行を1つ変えたテストで失敗することを確かめる |
| NFR6.3 | 同梱する依存の jar の中にある `META-INF/LICENSE*`・`META-INF/NOTICE*` を、JAR の `META-INF/licenses/<group>/<artifact>/` に写して同梱する。Apache-2.0 の依存の NOTICE（Apache-2.0 の 4 条 (d) の告知）を落とさない | JAR の中身を確かめるテスト |
| NFR6.4 | 選んだライセンス（Apache-2.0・EPL-2.0・MIT）ごとに、ライセンスの本文を `META-INF/licenses/` に入れる。EPL-2.0 の依存（Logback・jakarta.annotation-api）は、NOTICE にソースの入手先を書く（EPL-2.0 の 3.2 条）。MIT の依存は、jar の中に著作権の表示つきの LICENSE があればそれを写し、なければ pom の著作者と MIT の本文を書く | JAR の中身を確かめるテスト |
| NFR6.5 | 許可した一覧にないライセンス（GPL など、Apache-2.0 と互換でないもの）を選んだ行があれば、NOTICE のタスクで失敗させる（今の一覧の選んだライセンスは Apache-2.0・EPL-2.0・MIT だけ） | 一覧に GPL の行を足したテストで失敗することを確かめる |

## 2. 配布物の中身（NFR5・NFR7）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR6.6 | 実行可能 JAR は `feature-scale-analyzer-<版>.jar`（E1）で、`java -jar` で3つの OS から起動できる。版は 0.1.0（`-SNAPSHOT` を外す）。`--version` がこの版を出す | 3 OS の CI で JAR を作って `--version` と `--help` を動かす |
| NFR6.7 | JAR に、テストだけの依存・ビルドだけの道具（JUnit・ArchUnit・Error Prone など）を入れない。JAR に入る依存は、許可した一覧と一致する（u1 の依存の確認） | JAR の中の `BOOT-INF/lib` の一覧と、許可した一覧を比べるテスト |

## 3. リリースの手順（Q3）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR6.8 | タグ `v<MAJOR>.<MINOR>.<PATCH>` を push すると、リリースのワークフローが 3 OS の `./gradlew check` を通したうえで、実行可能 JAR と、その SHA-256 のファイル（`<JAR の名前>.sha256`）を作り、GitHub の Releases の下書きに添付する。公開はご本人が手で行う | タグの形と、ビルドの版がタグの版と一致することをワークフローの中で確かめる（違えば失敗） |
| NFR6.9 | リリースのワークフローの権限は、下書きを作るジョブだけ `contents: write`、ほかは `contents: read`。Actions はコミットの SHA で固定（u1 のとおり）。秘密の値は GitHub が渡す `GITHUB_TOKEN` だけを使う | ワークフローのファイルのレビュー |
| NFR6.10 | 公開済みのタグと版は使い回さない（team.md）。同じタグの下書きが既にあれば、上書きせずに失敗させる | ワークフローの中で確かめる |

## 4. 使い方の説明（Q2）

- 日本語の `README.md` と英語の `README.en.md` を置く（同じ内容）。必要なもの（Java 25）、インストール（JAR と SHA-256 の確かめ方）、3つのコマンドと例、定義ファイルと設定ファイルの書き方、出力の読み方、終了コード、既知の限界（u3 の Object の型の受け手、u4 の Gradle の拾えない書き方、入力の誤りの文は日本語だけ、u6 の拾わないもの など、各 Unit から申し送った点）、ライセンス。
- `--help` の文は picocli の説明から出す（日本語。`--lang en` のときも `--help` は日本語。既知の限界に書く）。
