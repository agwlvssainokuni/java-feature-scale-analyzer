# Requirements Analysis の質問（0.1.5：report --help の説明の修正と依存の更新）

依頼の 3 つの変更（`report --help` の `--output-dir` の説明、PR #3 guava 33.8.0-jre、PR #4 commons-lang3 3.22.0）を進めるうえで、コードを読んで分かったことのうち、決めておきたい点だけを聞きます。lockfile を `--write-locks` で作り直すこと、NOTICE を `generateNotice` の出力から写すことは、決まりどおりに行うので質問にしていません。

## Q1. [開発者] 読み方ガイドにある同じ誤りも直すか

`docs/report-guide.md` と `docs/report-guide.en.md` の 642 行あたりは、report で変えられるものに `--output-dir` を挙げたうえで「指定しなければ元の実行の値を使います」と書いています。実際の既定は `--run-dir` の親なので、`report --help` と同じ誤りです。

A. 今回一緒に直す（おすすめ。利用者が読む文書どうしで説明がそろい、`--help` だけ直すと食い違いが残るため）
B. 直さない（`--help` の説明だけを直す）
X. Other (please specify)

[Answer]: A

## Q2. [開発者] `--help` の説明の文を確かめる回帰テストを足すか

今の `ReportCommandTest#helpListsEveryOptionOfReport` は、オプションの名前だけを確かめていて、説明の文は見ていません。

A. 足す。`report --help` の `--output-dir` の説明が「`--run-dir` の親」を示すことを確かめる（おすすめ。bugfix の決まりで、直した不具合ごとに再発を防ぐテストを置くため）
B. 足さない（説明の文の変更だけにする）
X. Other (please specify)

[Answer]: A

## Q3. [リリース担当] 版を 0.1.5 に上げる作業も今回に含めるか

`build.gradle.kts` の `version` は 0.1.4 のままです。README と README.en のインストールの例、読み方ガイドの冒頭も 0.1.4 と書いています。README の手順 6 は「次の変更を始めるときに、その変更を出す版へ直接上げる」と定めています。

A. 含める。`version` を 0.1.5 にし、README・README.en・読み方ガイドに書かれた版を 0.1.5 にそろえる（おすすめ。手順 6 の約束どおりで、0.1.5 として出すため）
B. 含めない（版の上げはリリースの段階で別に行う）
X. Other (please specify)

[Answer]: A
