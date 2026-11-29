# NFR Requirements の質問 — u7-packaging（配布物の仕上げ）

上流の成果物：`inception/units-generation/unit-of-work.md`（U7 の範囲：実行可能 JAR、LICENSE と NOTICE、`--help` と使い方の説明、バージョン 0.1.0、リリースの手順）、`inception/requirements-analysis/requirements.md`（NFR6）、team.md の Deployment（1つの実行可能 JAR、セマンティックバージョニング、`vX.Y.Z` のタグ、ご本人が手動でリリース、LICENSE と NOTICE を含める）、`gradle/runtime-dependency-allowlist.csv`（同梱する依存の一覧）。

team.md で決まっていること（実行可能 JAR・0.1.0・タグ・手動のリリース・戻し方）は聞き直しません。選びようのある点を聞きます。

## Q1. [配布] 同梱するライブラリのライセンスの表記の作り方（NFR6）

配布物には、Apache-2.0 のほか、EPL-2.0（Logback・jakarta.annotation-api）、MIT（checker-qual）などのライブラリが入ります。EPL-2.0 は、配布物にライセンスの本文と、ソースの入手先を示すことを求めます。

A. 許可した依存の一覧（`gradle/runtime-dependency-allowlist.csv`）から、Gradle のタスクで `NOTICE`（ツール自身の告知と、同梱するライブラリの名前・版・選んだライセンス・入手先の一覧）を作り、各ライセンスの本文を `META-INF/licenses/` に入れて JAR に同梱する。同じ内容をリポジトリの `NOTICE` にも置き、一覧とずれたら `./gradlew check` を失敗させる (Recommended：一覧が1か所（許可した一覧）にまとまり、依存を足したときに表記を直し忘れない。EPL-2.0 の本文と入手先も確実に入る)
B. `NOTICE` を手で書いて維持する（依存を足すたびに手で直す）
C. ライセンスを集める Gradle のプラグイン（外部のもの）を使う
X. Other (please specify)

[Answer]: A

## Q2. [配布] 使い方の説明（README）

A. リポジトリのルートに日本語の `README.md`（概要・必要なもの（Java 25）・インストール・3つのコマンドの使い方と例・定義ファイルと設定ファイルの書き方・出力の読み方・終了コード・既知の限界・ライセンス）と、同じ内容の英語の `README.en.md` を置く。`--help` の文は picocli の説明から出す（日本語。`--lang en` のときも `--help` は日本語） (Recommended：利用者の多くは日本語で読むが、レポートを英語でも出せるツールなので、英語の説明もあると公開の OSS として使いやすいため)
B. 日本語の `README.md` だけ
C. 英語の `README.md` と、日本語の `README.ja.md`
X. Other (please specify)

[Answer]: A

## Q3. [配布] リリースの成果物の公開のしかた

A. ご本人がタグ `vX.Y.Z` を付けて push すると、GitHub Actions のリリースのワークフローが 3 OS の `./gradlew check` を通したうえで実行可能 JAR と SHA-256 のファイルを作り、GitHub の Releases の下書きに添付する。公開（下書きから公開に切り替える）はご本人が手で行う (Recommended：手で作るときの取り違え（版・ビルドの環境）を防ぎつつ、公開の判断はご本人に残せるため。SHA-256 で利用者が JAR を確かめられる)
B. すべて手で行う（手元で JAR を作り、Releases に手で添付する。手順を README に書く）
C. タグを push したら、Releases に自動で公開まで行う
X. Other (please specify)

[Answer]: A
