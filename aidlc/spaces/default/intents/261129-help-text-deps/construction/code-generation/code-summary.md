# Code Summary — report --help の説明の修正と依存の更新（bugfix、v0.1.5）

承認した計画 `code-generation-plan.md` の Step 1〜11 を順に実行した。`main` へ手順ごとに 11 件コミットした（push はしていない）。

## 作った・変えたファイル

| 区分 | ファイル | 変更 |
|---|---|---|
| コード | `src/main/java/cherry/fsa/cli/ReportCommand.java` | `--output-dir` の説明を「出力先（既定：--run-dir の親のディレクトリ）」にした。出力先の決め方（`merge`）は変えていない |
| テスト | `src/test/java/cherry/fsa/cli/ReportCommandTest.java` | 回帰のテスト `helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir` を足した |
| ビルド | `gradle/libs.versions.toml` | guava を 33.8.0-jre、commons-lang3 を 3.22.0 にし、両方のコメントを今の決め方に直した |
| ビルド | `gradle.lockfile` | `./gradlew dependencies --write-locks` で作り直した（guava 33.8.0-jre、error_prone_annotations 2.52.0）。`settings-gradle.lockfile` は変わらなかった |
| ビルド | `gradle/runtime-dependency-allowlist.csv` | guava と error_prone_annotations の版と `checkedAt`（2026-11-30） |
| ビルド | `NOTICE` | `./gradlew generateNotice` の出力をそのまま写した（版の 3 行だけが変わった） |
| ビルド | `build.gradle.kts` | `version = "0.1.5"` |
| 文書 | `docs/spec/ja/18-tech-stack.md`・`docs/spec/en/18-tech-stack.md` | 18.3 の表（guava・error_prone_annotations の版、checker-qual が入る経路を symbol solver に）、18.4 の表（commons-lang3 3.22.0）、18.7（脆弱性が直った最初の版を下限とし、新しい版は Dependabot の知らせで取り込む） |
| 文書 | `docs/spec/ja/19-development.md`・`docs/spec/en/19-development.md` | commons-lang3 の版 |
| 文書 | `docs/report-guide.md`・`docs/report-guide.en.md` | 8.7 節の `--output-dir` の既定を `--run-dir` の親と書き分けた。今の版を示す行を 0.1.5 にした |
| 文書 | `README.md`・`README.en.md` | インストールの例の版を 0.1.5 にした |
| サンプル | `samples/self-analysis/README.md`・`samples/self-analysis/output/` | 0.1.5 の JAR で計測し直した（実行 `20261130T130149Z-f318c259`。前の実行 `20261129T134614Z-7ed5aec3` は削除） |

## 主な判断

- **回帰のテストの読み方**：`report --help` の `--output-dir` の行と、それより深く字下げされた折り返しの行をつないで比べる。折り返しの行が `--run-dir` で始まっても次のオプションと取り違えないため。
- **説明の文**：設計書 5 章の「`--run-dir` の親のディレクトリ」に合わせた。「元の実行と同じ出力先」は、テストの条件どおり入れない。
- **checker-qual の経路**：`dependencyInsight` で確かめると、guava ではなく `javaparser-symbol-solver-core` から入っていた。設計書 18.3 の表（日英）を直した。
- **読み方ガイドの版**：今の版として書いている行（5・7・425 行）を 0.1.5 にした。「0.1.4 の JAR で確かめた」（9・415 行）は実際に確かめたときの記録、「0.1.4 から」（306・702 行）は変わった版を示す記述なので残した。
- **自己計測のサンプル**：0.1.5 の値は 0.1.4 とすべて同じだった。ソースの変更は説明の文 1 行で行の数が変わらず、テストは計測の対象外のため。違いは実行 ID・開始時刻・ツールの版・`run.json` の依存 JAR の名前（guava・error_prone_annotations）だけで、サンプルの README にその理由を書いた。計画は値が変わる場合を見込んでいたが、変わらなかったことを記録する。

## ライセンスの確かめ（FR3.3・NFR1）

- 版が変わった同梱のライブラリは guava（33.7.2-jre → 33.8.0-jre）と error_prone_annotations（2.50.0 → 2.52.0）の 2 つだけ。
- guava 33.8.0-jre：親の pom `guava-parent` の `<licenses>` が Apache License, Version 2.0、jar の `META-INF/LICENSE` も Apache License 2.0。
- error_prone_annotations 2.52.0：pom の `<licenses>` が Apache 2.0。jar の `META-INF` に告知のファイルはない。
- guava 33.8.0-jre にもネットワークの API（`com.google.common.io.Resources`・`com.google.common.net`）が残るため、許可した一覧の `networkCapable` の記録は今のまま。ArchUnit の規則がこれらを使わないことを守っている。
- 配布する JAR の `BOOT-INF/lib` の guava は `guava-33.8.0-jre.jar` の 1 つだけで、commons-lang3 は入っていない。commons-lang3 は `buildEnvironment` で 3.22.0 になったことを確かめた。

## 固定した入力での比べ（FR3.5・NFR3）

- 入力：`git archive --prefix=build/compare-v014/src/ v0.1.4` で取り出したタグ `v0.1.4` のソース（作業ツリーは変えていない）。
- 0.1.4 の JAR：取り出したソースで `./gradlew bootJar` を実行して作った。0.1.5 の JAR：`build/libs/feature-scale-analyzer-0.1.5.jar`。
- クラスパス：0.1.4 の JAR の `BOOT-INF/lib`（36 個）を `build/compare-v014/src/build/self-analysis-cp/` に取り出し、両方の実行で使った。
- 実行：取り出したソースの `samples/self-analysis/fsa.yaml` で、出力先を `build/compare-v014/out-0.1.4`・`build/compare-v014/out-0.1.5` に分けて `analyze`。
- 比べ方：実行 ID と出力先のディレクトリ名を同じ文字に置き換え、19 ファイル（intermediate 10、result 8、`report.md`）を 1 つずつ diff で比べた。
- 結果：違いは `run.json` の `toolVersion`・`startedAt` と、`report.md` の「ツールの版」「開始時刻」の行だけ（どれも設計書 12.10 で実行ごとに違ってよい項目）。ほかの 17 ファイルは一致した。どちらも全体総量の code 14,773、総量の整合 OK、未解決の呼び出し 91 件、到達 1,402 行。

## テストの結果

| 時点 | 命令 | 結果 |
|---|---|---|
| 変更の前（Step 1） | `./gradlew check` | 通過。test 630 件、bootJarTest 10 件、失敗 0。行カバレッジ 7668/8257（92.87%） |
| 直す前（Step 2） | `./gradlew test --tests 'cherry.fsa.cli.ReportCommandTest'` | 13 件中 1 件が失敗（足したテスト）。`"--output-dir=<path>    出力先（既定：元の実行と同じ出力先）"` に `--run-dir`・`親` がない |
| 直した後（Step 3） | 同上 | 13 件すべて通過 |
| 依存の更新の後（Step 5・6） | `./gradlew checkRuntimeDependencyAllowlist checkNotice bootJarTest` | 通過 |
| 変更の後（Step 11） | `./gradlew check` | 通過。test 631 件（1 件増）、bootJarTest 10 件、失敗 0。行カバレッジ 7668/8257（92.87%）で変わらず |

`java -jar build/libs/feature-scale-analyzer-0.1.5.jar --version` は `fsa 0.1.5` を出した。

## この段階で実行していないテスト

- 3 つの OS（macOS・Windows・Linux）の CI：push の後に GitHub Actions で実行する。この段階は macOS の手元だけで確かめた。push と CI の確かめ、PR #3・#4 を閉じること（FR7）は Deployment の段階で扱う。

## 変更の依頼への対応（Step 12）

確認の指摘 R-01（読み方ガイドのサンプルへのリンクが、削除した古い実行を指していた）を、ご本人の依頼で直した（コミット `12cbfc1`）。

- `docs/report-guide.md`・`docs/report-guide.en.md` の 8 行目：サンプルの実行 ID とリンク先を `20261130T130149Z-f318c259` にした。
- ガイドが引くサンプルの値を新しい出力と照らした。ほとんどは一致したが、次の 2 つは今のサンプルとも 0.1.4 のサンプルとも合わない古い値だったので直した。
  - 3.6 節の丸めの注記：サンプルでは表示上の合計が全体総量と一致し、注記は出ない（`displayRoundingNotes` は空）。そう書いたうえで、注記の形を数字の例（code 1000.01／1000 など）で示す形にした。注記の文は `JapaneseMessages`・`EnglishMessages` の決まった文と同じ。
  - 8.5 節の分母が大きい分数の例：サンプルの ANALYZE の code の値に直した。
- 「0.1.4 の JAR で確かめた」（9 行目・415 行目、英語版も）は、確かめたときの記録として残した（R-02 はそのまま）。

## Windows の CI の失敗への対応（Step 13）

push の後の CI（run 46435331893）で、Windows だけ `ReportCommandTest#helpDescribesTheDefaultOutputDirAsTheParentOfTheRunDir` が失敗した（`--output-dir` の行が見つからない）。ご本人の判断で Code Generation に戻って直した（コミット `340e469`、計画の印は `c90ac75`）。

- **原因**：`FsaCommandLine` は ANSI の設定をしていないため、picocli は既定の `Ansi.AUTO` で動く。色付けが有効になると、オプションの行は字下げの後が ESC で始まり（`<ESC>[33m--output-dir<ESC>[39m…`）、テストの `startsWith("--output-dir")` で見つからない。手元で `picocli.ansi=true` を一時的に設定して再現した（この一時的なテストはコミットしていない）。Windows の CI が色付けありと判断されたと考えられる。
- **直し方**：テストの `optionDescription` だけを直した。ヘルプの出力から ANSI のエスケープ（`ESC [` … 英字）を取り除いてから行を分け、字下げを除いた後に（短い名前 `-x, ` が前に付いてもよい）オプション名で始まる行を探す。見つからないときは失敗の文にヘルプの出力を入れる。テストの 3 つの条件とツール本体は変えていない。
- **確かめ**：ANSI の有無と表示幅（55・80・120）の組み合わせで、説明が正しく読めることを手元で確かめた。`./gradlew test --tests 'cherry.fsa.cli.ReportCommandTest'`（13 件）と `./gradlew check`（test 631 件・bootJarTest 10 件、失敗 0、行カバレッジ 92.87%）が通った。説明を元の文に戻すと直したテストが失敗することも一度確かめ、元に戻した。
- **まだ確かめていないこと**：Windows で通ること。push の後の CI で確かめる（Deployment Execution。計画の Step 13 の 3 つ目の項目）。

## 計画からのずれ

- `unit-test-instructions.md` の Step 12 の確かめは「`git grep -n 20261129T134614Z-7ed5aec3 -- ':!aidlc'` が何も見つけない」としていたが、`samples/self-analysis/README.md` の 2 か所（102 行目・113 行目、前の版のサンプルとの比べ）に古い実行 ID が残る。どちらもリンクではなく、前の版の実行を名指しする記録なので、直すと誤りになるため残した。利用者が踏むリンクは 0 件になった。

- 計画の Step 10 は自己計測の値の違いをソースの変更で説明する見込みだったが、値は変わらなかった（上の「主な判断」）。手順そのもののずれはない。
- 作業用のファイル `build/compare-v014/` が残っている（git の対象外）。

## 手順ごとのコミット

| コミット | 手順 |
|---|---|
| b1c814e | Step 1：変更の前の基準を確かめる |
| 4a4a4f3 | Step 2：回帰のテストを先に足す |
| e143f4c | Step 3：`--output-dir` の説明を直す |
| a7fccc1 | Step 4：読み方ガイド（日英）を直す |
| 7d80485 | Step 5：guava 33.8.0-jre（toml・lockfile・許可した一覧・NOTICE） |
| 860b085 | Step 6：commons-lang3 3.22.0 |
| 34031f5 | Step 7：設計書（日英）18・19 章 |
| d7ac15b | Step 8：版 0.1.5、README・読み方ガイドの版 |
| 1ee0798 | Step 9：固定した入力での比べ |
| 1073a75 | Step 10：自己計測のサンプル |
| 320a47e | Step 11：変更の後の `./gradlew check` |
