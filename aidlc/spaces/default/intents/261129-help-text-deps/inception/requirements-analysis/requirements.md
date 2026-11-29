# Requirements — report --help の説明の修正と依存の更新（bugfix、v0.1.5）

依頼：次のパッチ版 0.1.5 で、`report --help` の `--output-dir` の説明の誤りを直し、Dependabot の PR #3（guava）と PR #4（commons-lang3）を `main` で取り込む。取り込んだら PR #3・#4 を閉じる。設計書（`docs/spec/ja`・`docs/spec/en`）も変更に合わせて直す。

読んだもの：
- コードの知識ベース：`aidlc/spaces/default/codekb/java-feature-scale-analyzer/` の business-overview.md、architecture.md（「report の流れと出力先の決め方」の図）、code-structure.md（cli とビルドの道具のファイル）。
- 今回の読み取り：`inception/reverse-engineering/developer-scan.md`。
- 質問への回答：`requirements-analysis-questions.md`（Q1〜Q3、すべて A）。

## 依頼の分析

- **種類**：不具合の修正（説明の文と利用者向けの文書の誤り）と、依存の版の更新（同梱するライブラリ 1 つ、ビルドの時だけ使うライブラリ 1 つ）。解析の規則と出力には影響しない。
- **範囲**：cli の 1 つのオプションの説明、ビルドの設定（Version Catalog、lockfile、許可した一覧、NOTICE）、文書（設計書・README・読み方ガイド）。
- **複雑さ**：単純。ただし配布物（実行可能 JAR）の中身が変わるので、ライセンスの確かめと NOTICE の作り直しを決まりどおりに行う。
- **進め方**：bugfix の決まりどおり、直した不具合には再発を防ぐテストを置く。既存のテストは通ったままにする。

## 機能の要件

### FR1. `report --help` の `--output-dir` の説明を実際の既定に合わせる

今の説明「出力先（既定：元の実行と同じ出力先）」は、実際の既定（`ReportCommand#merge` が決める、`--run-dir` の親のディレクトリ。親がなければ `--run-dir` そのもの）と違う。元の実行のディレクトリを動かした後に report を実行すると、説明の文と実際の出力先が食い違う。

- **FR1.1** `src/main/java/cherry/fsa/cli/ReportCommand.java` の `--output-dir` の説明を、既定が「`--run-dir` の親のディレクトリ」であることが分かる文にする。表現は設計書 5 章（`docs/spec/ja/05-cli.md` の report の表）とそろえる。
- **FR1.2** 出力先の決め方（振る舞い）は変えない。引数・設定ファイルの `outputDir`・既定（`--run-dir` の親）の優先の順と、出どころの記録（`SOURCE_RUN`）はそのままとする。
- **FR1.3** 再発を防ぐテストを足す（Q2）。`report --help` の出力の `--output-dir` の説明が、次の 3 つを満たすことを確かめる：「`--run-dir`」を含む、「親」を含む、「元の実行と同じ出力先」を含まない。置き場は `src/test/java/cherry/fsa/cli/ReportCommandTest.java` とする。

受け入れの基準：
- Given 0.1.5 の JAR、When `java -jar fsa-0.1.5.jar report --help` を実行する、Then `--output-dir` の行は「`--run-dir`」と「親」を含み、「元の実行と同じ出力先」を含まない。
- Given 足したテスト、When 説明の文を元の「既定：元の実行と同じ出力先」に戻す、Then そのテストは失敗する。
- Given 既存の `ReportCommandTest`（出力先の既定が `--run-dir` の親で、出どころが `SOURCE_RUN` であることのテストを含む）、When `./gradlew check` を実行する、Then すべて通る。

### FR2. 読み方ガイドの同じ誤りを直す（Q1）

`docs/report-guide.md` と `docs/report-guide.en.md` は、report で変えられるものに `--output-dir` を挙げたうえで「指定しなければ元の実行の値を使います」と書いている。`--output-dir` の既定は元の実行の値ではなく、`--run-dir` の親である。

- **FR2.1** 日英の読み方ガイドの該当の文を、`--output-dir` の既定が `--run-dir` の親であることが分かる形に直す。ほかのオプション（元の実行の値を引き継ぐもの）の説明は変えない。

受け入れの基準：
- Given 直した読み方ガイド（日英）、When report の節を読む、Then `--output-dir` の既定は `--run-dir` の親と書かれ、設計書 5 章・13 章と `report --help` の説明と食い違わない。

### FR3. 同梱の guava を 33.8.0-jre に上げる（PR #3）

- **FR3.1** `gradle/libs.versions.toml` の `guava` を `33.8.0-jre` にする。当て方（`build.gradle.kts` の `constraints`）は変えない。上げる理由がわかるように、同じ行の上のコメントを今の事情に合わせて直す。
- **FR3.2** `gradle.lockfile` を手で書かず、`./gradlew :dependencies --write-locks` で作り直す。guava 以外に推移的な依存の版が変わったら（`error_prone_annotations` は 2.50.0 → 2.52.0 の見込み）、それも同じ扱いにする。
- **FR3.3** 版が変わった同梱のライブラリについて、採用の前にライセンスを確かめる（jar の `META-INF` と pom の `<licenses>`）。Apache License 2.0 と互換であることを確かめたうえで、`gradle/runtime-dependency-allowlist.csv` の該当の行（版・ライセンス・`networkCapable`・`checkedAt`）を直す。
- **FR3.4** `NOTICE` は手で書かず、`./gradlew generateNotice` が作ったもの（`build/generated/notice/NOTICE`）をそのまま写す。FR3.1〜FR3.4 は同じコミットに入れる。
- **FR3.5** 解析の振る舞いが変わっていないことを、同じ入力で確かめる。入力はタグ `v0.1.4` の時点のこのリポジトリのソースに固定し、自己計測のサンプルと同じ定義ファイルで、0.1.4 の JAR と 0.1.5 の JAR の両方で `analyze` を実行する。`result/` の各ファイルと中間データを比べ、実行 ID・時刻・ツールの版など実行ごとに違ってよい項目（設計書 12.10）のほかは一致することを確かめる。比べるのは少なくとも、全体総量、機能ごとの合計と内訳、4 つの枠、到達、未解決の呼び出しの件数と理由。
- **FR3.6** 今のソース（0.1.5）を対象にした自己計測のサンプル（FR6.3）は、ソースそのものが変わるため、0.1.4 のサンプルと値が違ってよい。その違いは、サンプルの README の前の版との比べに書く。

受け入れの基準：
- Given 更新した設定、When `./gradlew check` を 3 つの OS（macOS・Windows・Linux）の CI で実行する、Then `checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`（`BootJarContentsTest`）を含めてすべて通る。
- Given 作った実行可能 JAR、When `BOOT-INF/lib` を見る、Then guava は `guava-33.8.0-jre.jar` の 1 つだけで、許可した一覧と同じ組み合わせになる。
- Given 一覧の行を 1 つ版違いのまま残す、When `./gradlew check` を実行する、Then 失敗する（既存の確かめで守られていること）。
- Given タグ `v0.1.4` のソースと自己計測の定義ファイル、When 0.1.4 と 0.1.5 の JAR でそれぞれ `analyze` を実行する、Then 実行ごとに違ってよい項目のほかは、`result/` と中間データが一致する。

### FR4. ビルドの時だけ使う commons-lang3 を 3.22.0 に上げる（PR #4）

- **FR4.1** `gradle/libs.versions.toml` の `commons-lang3` を `3.22.0` にする。当て方（`build.gradle.kts` の `buildscript` の `constraints`）は変えない。
- **FR4.2** 「Spring Boot の BOM の版にそろえる」とするコメント（`libs.versions.toml`）を、今の決め方（脆弱性が直った版以上で、より新しい版は Dependabot の知らせで取り込む）に合わせて直す。
- **FR4.3** 配布物（JAR・許可した一覧・NOTICE）は変わらないことを確かめる。

受け入れの基準：
- Given 更新した設定、When `./gradlew buildEnvironment` を見る、Then ビルドスクリプトのクラスパスの commons-lang3 は 3.22.0 になる。
- Given 作った実行可能 JAR、When 中身を見る、Then commons-lang3 は入っていない（`bootJarTest` で守られていること）。

### FR5. 設計書（日英）を変更に合わせて直す

- **FR5.1** `docs/spec/ja/18-tech-stack.md` と `docs/spec/en/18-tech-stack.md` の guava と推移的な依存の版（18.3 の表）、commons-lang3 の版（18.4 の表）、脆弱性への方針（18.7）の文を、FR3・FR4 の結果に合わせる。18.7 は、guava を「脆弱性が直った最初の版を下限とし、より新しい版は Dependabot の知らせで取り込む」こと、`bootJarTest` が確かめるのは下限（33.7.2 以上）であることを書く。commons-lang3 の「BOM と同じ版」の言い切りは直す。
- **FR5.2** `docs/spec/ja/19-development.md` と `docs/spec/en/19-development.md` にある commons-lang3 の版（3.21.0）を直す。
- **FR5.3** 書き方は設計書の約束（初めから決まっていた事項として書き、経緯の言葉や版の履歴は書かない）を守る。
- **FR5.4** 設計書 18.3 の表で checker-qual が入る経路を「guava」としている点を、lockfile を作り直すときに依存の木で確かめ、違っていれば直す。

受け入れの基準：
- Given 直した設計書（日英）、When `gradle/libs.versions.toml`・`gradle.lockfile`・許可した一覧と比べる、Then 版とライセンスが一致する。
- Given 直した設計書、When `docs/spec/` の下（日英）で「2.50.0」「3.21.0」を探す、Then 見つからない。
- Given 直した設計書、When `docs/spec/` の下（日英）で「33.7.2」を探す、Then 見つかるのは次の、脆弱性が直った下限としての記述だけである：18.7 の下限の文、19 章のテストの表（`bundledGuavaIsPatchedAgainstGhsaXxphC9wwHj94` の「33.7.2 以上」と `patchedGuavaCheckRejectsVulnerableVersions` の判定の例）、20 章の「33.7.2-jre 以上」。テストのコード `BootJarContentsTest.java` の下限と判定の例も変えない。

### FR6. 版を 0.1.5 に上げる（Q3）

- **FR6.1** `build.gradle.kts` の `version` を `0.1.5` にする。
- **FR6.2** README・README.en のインストールの例と、読み方ガイド（日英）の冒頭に書かれた版を `0.1.5` にそろえる。
- **FR6.3** 0.1.5 の JAR で計測し直した自己計測のサンプル（`samples/self-analysis/`）と、その README の前の版との比べを、リリースの約束（設計書 20 章）どおりに更新する。

受け入れの基準：
- Given 0.1.5 のビルド、When `java -jar fsa-0.1.5.jar --version` を実行する、Then `fsa 0.1.5` と出る。
- Given リポジトリ、When `0.1.4` で文字列を探す（AI-DLC の記録・自己計測の比べの「前の版」・リリースノートを除く）、Then 利用者向けの文書に古い版の案内が残っていない。

### FR7. Dependabot の PR を閉じる

- **FR7.1** FR3・FR4 を `main` に取り込んで push し、そのコミットで 3 つの OS の CI が通った後に、PR #3 と PR #4 を、`main` で取り込んだコミットを示すコメントを付けて閉じる（マージはしない。`main` へ直接コミットするトランクベースの約束のため）。
- **FR7.2** CI が失敗したときは PR を閉じず、`main` で原因を直して CI が通ってから閉じる。

受け入れの基準：
- Given 取り込みのコミットを push し、3 つの OS の CI が通った後、When PR #3・#4 を見る、Then どちらも閉じていて、取り込んだコミットへのコメントがある。
- Given 取り込みのコミットの CI が失敗している、When PR #3・#4 を見る、Then まだ開いている。

## 非機能の要件

- **NFR1（ライセンス）** 同梱するライブラリは Apache License 2.0 と互換のものだけとし、版を上げるときは採用の前に確かめる（project.md の必須の事項）。許可した一覧と NOTICE と配布物の中身は、ビルドの確かめで一致し続ける。
- **NFR2（手元で完結）** 更新した依存を含めても、ツールは実行中にネットワークへ接続しない。ArchUnit の規則（`ArchitectureRulesTest`）が通ったままで、許可した一覧の `networkCapable` の記録が新しい版でも正しい。
- **NFR3（互換）** 解析の結果・出力の形・コマンドのオプションは変えない。FR3.5 の固定した入力（タグ `v0.1.4` のソース）を 0.1.4 と 0.1.5 の JAR で計測し、結果が一致することで確かめる。0.1.5 のソースを対象にした新しい自己計測のサンプル（FR3.6）は、この確かめに含めない。
- **NFR4（品質の関門）** `./gradlew check` の関門（Spotless、Error Prone、JaCoCo の行カバレッジ 80%、ArchUnit、許可した一覧、NOTICE、`bootJarTest`）を弱めずに通す。3 つの OS の CI が通ったコミットだけをリリースに使う。

## 制約

- トランクベースで `main` へ直接コミットし、squash はしない。コミットは手順の区切りごとに、日本語のメッセージで行う（team.md・project.md）。
- lockfile と NOTICE は道具で作る（手で書かない）。
- 配布物の決まり（1 つの実行可能 JAR、`LICENSE`・`NOTICE` を含む）とリリースの手順（設計書 20 章、README の手順）に従う。

## 前提

- `[assumption]` guava 33.8.0-jre と error_prone_annotations 2.52.0 のライセンスは、今と同じ Apache License 2.0 である。FR3.3 で確かめ、違えば止めて相談する。
- `[assumption]` guava 33.8.0-jre は、解析で使う API（JavaParser の symbol solver が使う分）の振る舞いを変えない。FR3.5 の自己計測で確かめる。
- `[assumption]` guava の更新で変わる推移的な依存は error_prone_annotations だけ（PR #3 の記載）。FR3.2 の lockfile の差分で確かめ、ほかにも変われば FR3.3・FR3.4・FR5.1 に含める。

## 範囲の外

- 出力先の決め方そのものの変更（FR1.2）。
- 解析の規則、出力の形、ほかのオプションの説明の見直し。
- `--help` と誤りの文の英語への対応（設計書の対象外の事項のまま）。
- ほかの依存の更新（今回の 2 つの PR のほかは取り込まない）。
- リリースの公開そのもの（タグ付け、Releases の下書きと公開）は、この後の Deployment の段階で扱う。

## 要件の出どころ

| 要件 | 出どころ |
|---|---|
| FR1.1・FR1.2 | 依頼の (1)。`developer-scan.md` の変更 (1) の読み取り |
| FR1.3 | Q2 の回答 A。bugfix の決まり（org.md の Testing Posture） |
| FR2.1 | Q1 の回答 A。`developer-scan.md` の Technical Debt Signals |
| FR3.1・FR3.3・FR3.4 | 依頼の (2) |
| FR3.2 | `developer-scan.md` の Handoff Summary（依存のロック） |
| FR3.5・FR3.6・NFR3 | 設計書 20 章（自己計測の比べ）、bugfix の決まり（既存の結果が変わらないこと）、ご本人の変更の依頼（同じ入力で比べる） |
| FR4.1・FR4.2 | 依頼の (3) |
| FR4.3 | `developer-scan.md` の変更 (3)（ビルドの時だけ、同梱しない） |
| FR5.1 | 依頼の (3) と「設計書も変更に合わせて直す」 |
| FR5.2・FR5.4 | `developer-scan.md` の Handoff Summary |
| FR5.3 | 設計書の書き方の約束（設計書の全面改定のときの決定） |
| FR6.1〜FR6.3 | Q3 の回答 A。README の手順 6、設計書 20 章 |
| FR7.1・FR7.2 | 依頼の「取り込んだら PR #3・#4 を閉じる」、team.md の Way of Working・Testing Posture（3 つの OS の CI） |
| NFR1 | project.md の必須の事項（ライセンス） |
| NFR2 | project.md の禁止の事項（ネットワーク） |
| NFR4 | team.md の Testing Posture・Code Style、org.md |
