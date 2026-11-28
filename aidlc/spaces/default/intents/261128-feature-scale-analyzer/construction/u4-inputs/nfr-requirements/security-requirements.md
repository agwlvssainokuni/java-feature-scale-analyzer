# Security Requirements — u4-inputs（入力の完成）

上流の成果物：`construction/u4-inputs/functional-design/functional-spec.md`・`rules.md`（BR1〜BR6）、`inception/requirements-analysis/requirements.md`（NFR4・NFR5・NFR6・NFR10）、`inception/contract-design/contract-summary.md`（E1〜E4、C7）。回答は `nfr-requirements-questions.md`（Q1）。

この Unit は、利用者が書くファイル（定義ファイル・設定ファイル）と、解析対象のリポジトリのビルド定義（pom.xml・settings.gradle(.kts)）を読みます。どちらも信頼できない入力として扱います。解析対象は他人のリポジトリのこともあるためです。

## 1. 入力の安全な読み込み（NFR10）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR10.1 | 定義ファイルと設定ファイルは、決まった項目の形にだけ読み込み、任意の型を生成しない。多態の型の指定（Jackson の default typing・@JsonTypeInfo）を使わない | 読み込みの部品の設定のテスト。ArchUnit で `activateDefaultTyping` などの呼び出しを禁じる |
| NFR10.2 | YAML のタグ（`!`・`!!`）、アンカーと別名（`&`・`*`）、同じキーの重複は入力の誤りにする（BR3.5）。別名の展開による膨張（billion laughs）を起こさない | それぞれを含むファイルで終了コード 1 になるテスト |
| NFR10.3 | 定義ファイル・設定ファイル・ビルド定義の大きさは 10 MB まで、入れ子の深さは 64 段までとし、超えれば入力の誤りにする（ビルド定義の深さは XML の要素の入れ子） | 上限を超えるファイルをテストの中で作って確かめる |
| NFR10.4 | pom.xml は DTD・外部の実体・外部のスキーマを読まない設定で読む（XXE を防ぐ）。`<!DOCTYPE>` を含む pom.xml は入力の誤りにする | 外部の実体を参照する pom.xml で、参照先を読まずに終了コード 1 になるテスト |
| NFR10.5 | settings.gradle(.kts) は文字列として読むだけで、Groovy / Kotlin のコードとして実行しない（BR1.3） | ArchUnit で、スクリプトの実行の API（`javax.script` など）を禁じる |
| NFR10.6 | 文字コードは UTF-8 だけ（先頭の BOM は読み飛ばす）。読めないバイトは入力の誤り（定義・設定）。ビルド定義は XML の宣言の文字コードに従い、読めなければ入力の誤り | 壊れたバイト列のテスト |

## 2. ネットワークと外部への送信（NFR5、project.md の Forbidden）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR5.1 | モジュールの検出は Maven も Gradle も実行せず、ファイルを読むだけで行う（BR1.1）。pom.xml の親（`<parent>`）やリポジトリの宣言を取りに行かない | ArchUnit（u1 のネットワークの API の禁止に、`ProcessBuilder`・`Runtime.exec` の禁止を足す） |
| NFR5.2 | 配布物に足す依存は `jackson-dataformat-csv`（Apache-2.0、Q1）だけ。許可した一覧に足し、ライセンスを確かめる | 依存の確認のタスク（u1） |

## 3. パスの扱い（NFR4、BR1・BR2・BR5）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR4.1 | モジュール・ソースのパスは対象ルートからの相対で、区切りは `/`。モジュールの `<module>` や `include` が対象ルートの外を指すとき（`../` など）は辿らない（BR1.2） | 外を指すモジュールのフィクスチャ |
| NFR4.2 | 除外の glob は OS によらず同じ結果にする（区切りは `/`、大文字と小文字を区別する）。JDK の `PathMatcher` は OS で振る舞いが変わるので使わない | 3 OS の CI で同じ結果になるテスト |
| NFR4.3 | 設定ファイルの中のパスは設定ファイルの場所から、引数のパスは作業ディレクトリから解く。依存 JAR のディレクトリは直下だけを読み、記号リンクで対象の外へ辿らない（BR5.2・BR5.5） | パスの解き方のテスト（Windows の `\` と `;` を含む） |

## 4. 誤りの表示（FR1.6、C7）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR10.7 | 入力の誤りの表示に、ファイルの中身（値）をそのまま長く写さない。項目の値は 200 文字で切る。制御文字は見える形（`\u001b` など）にして表示する（ターミナルを壊さない） | 制御文字と長い値を含む定義のテスト |
| NFR10.8 | 入力の誤りで終わるとき、出力ディレクトリにも一時ファイルにも何も書かない（BR6.2） | end-to-end のテスト |
