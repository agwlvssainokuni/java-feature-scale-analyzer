# Security Requirements — u4-inputs（入力の完成）

上流の成果物：`construction/u4-inputs/functional-design/functional-spec.md`・`rules.md`（BR1〜BR6）、`inception/requirements-analysis/requirements.md`（NFR4・NFR5・NFR6・NFR10）、`inception/contract-design/contract-summary.md`（E1〜E4、C7）。回答は `nfr-requirements-questions.md`（Q1）。

この Unit は、利用者が書くファイル（定義ファイル・設定ファイル）と、解析対象のリポジトリのビルド定義（pom.xml・settings.gradle(.kts)）を読みます。どちらも信頼できない入力として扱います。解析対象は他人のリポジトリのこともあるためです。

## 1. 入力の安全な読み込み（NFR10）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR10.1 | 定義ファイルと設定ファイルは、決まった項目の形にだけ読み込み、任意の型を生成しない。多態の型の指定（Jackson の default typing・@JsonTypeInfo）を使わない | 読み込みの部品の設定のテスト。ArchUnit で `activateDefaultTyping` などの呼び出しを禁じる |
| NFR10.2 | YAML のタグ（`!`・`!!`）、アンカーと別名（`&`・`*`）、マージキー（`<<`）、同じキーの重複、文字列でないキー、2つめ以降の文書（`---` の後の文書）は入力の誤りにする（BR3.5）。別名の展開による膨張（billion laughs）を起こさない | それぞれを含むファイルで終了コード 1 になるテスト |
| NFR10.3 | 定義ファイル・設定ファイル・ビルド定義の大きさは 10 MB まで、入れ子の深さは 64 段までとし、超えれば入力の誤りにする（ビルド定義の深さは XML の要素の入れ子）。大きさは `Files.size` だけに頼らず、読みながら数えて 10 MB を超えた時点でやめる（大きさが 0 と返る特殊なファイルや、読む途中で伸びるファイルにも効かせる）。通常のファイルでないもの（ディレクトリ・名前付きパイプ・デバイス）は入力の誤り。YAML の部品の文字数の上限は、10 MB の本文を読めるように設定する | 上限を超えるファイル・特殊なファイルをテストの中で作って確かめる（名前付きパイプは作れる OS だけ） |
| NFR10.4 | pom.xml は DTD・外部の実体・外部のスキーマを読まない設定で読む（XXE を防ぐ）。StAX の `SUPPORT_DTD = false`・`IS_SUPPORTING_EXTERNAL_ENTITIES = false` に加え、`XMLConstants.ACCESS_EXTERNAL_DTD`・`ACCESS_EXTERNAL_SCHEMA` を空にする。`<!DOCTYPE>` は、読み込みで DTD の出来事（`DTD` のイベント）が出たら入力の誤りにする（黙って読み飛ばさない） | 外部の実体を参照する pom.xml と、DOCTYPE だけを持つ pom.xml で、参照先を読まずに終了コード 1 になるテスト |
| NFR10.5 | settings.gradle(.kts) は文字列として読むだけで、Groovy / Kotlin のコードとして実行しない（BR1.3） | ArchUnit で、スクリプトの実行の API（`javax.script` など）を禁じる |
| NFR10.6 | 文字コードは UTF-8 だけ（先頭の BOM は読み飛ばす）。読めないバイトは入力の誤り（定義・設定）。ビルド定義は XML の宣言の文字コードに従い、読めなければ入力の誤り | 壊れたバイト列のテスト |

## 2. ネットワークと外部への送信（NFR5、project.md の Forbidden）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR5.1 | モジュールの検出は Maven も Gradle も実行せず、ファイルを読むだけで行う（BR1.1）。pom.xml の親（`<parent>`）やリポジトリの宣言を取りに行かない | ArchUnit（u1 のネットワークの API の禁止に、`ProcessBuilder`・`Runtime.exec` の禁止を足す） |
| NFR5.2 | 配布物に足す依存は `jackson-dataformat-csv`（Apache-2.0、Q1）だけ。`gradle/runtime-dependency-allowlist.csv` に `tools.jackson.dataformat:jackson-dataformat-csv,<BOM が決めた版>,Apache-2.0,Apache-2.0,no（通信の機能を持たない）,変更しない・NOTICE に書く,<確かめた日>` の行を足し、採用の前にライセンスを確かめる | 依存の確認のタスク（u1） |

## 3. パスの扱い（NFR4、BR1・BR2・BR5）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR4.1 | モジュール・ソースのパスは対象ルートからの相対で、区切りは `/`。モジュールの `<module>` や `include` の値は、文字の並びではなく実際のパス（`toRealPath`）で判定し、対象ルートの実際のパスの外になるもの（`../`、絶対パスの `/etc` や `C:\x`、外を指す記号リンク）は辿らず、MODULE_NOT_FOUND の警告にする（BR1.2） | 外を指す相対パス・絶対パス・記号リンクのモジュールのフィクスチャ（記号リンクは作れる OS だけ） |
| NFR4.2 | 除外の glob は OS によらず同じ結果にする（区切りは `/`、大文字と小文字を区別する）。JDK の `PathMatcher` は OS で振る舞いが変わるので使わない | 3 OS の CI で同じ結果になるテスト |
| NFR4.3 | 設定ファイルの中のパスは設定ファイルの場所から、引数のパスは作業ディレクトリから解く。依存 JAR のディレクトリは、利用者が指したディレクトリの直下だけを読む（対象ルートの外でよい）。直下の記号リンクは、実際のパスが指したディレクトリの外になるなら読まずに CLASSPATH_ENTRY_SKIPPED の警告を残す（診断の種類を C7 に互換のある追加として足す。BR5.2・BR5.5） | パスの解き方のテスト（Windows の `\` と `;` を含む） |

## 4. 誤り・診断の表示（FR1.6、C7）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR10.7 | 信頼できない入力（定義ファイル・設定ファイル・ビルド定義・ソース）から来た値を、入力の誤りの表示だけでなく、診断（MODULE_NOT_FOUND・ENTRYPOINT_NOT_FOUND など）の文にも入れるときは、200 文字で切り、制御文字を見える形（`\u001b` など）にする（ターミナルを壊さない）。この加工は値を診断に入れるところで行う（u4 が作る診断は u4 で）。レポートの出力（csv の式の先頭 `=`・`+`・`-`・`@` の無害化を含む）は、出力の部品の u5 で同じ決まりを守る（u5 へ申し送る） | 制御文字と長い値を含む定義・pom.xml のテスト |
| NFR10.8 | 入力の誤りで終わるとき、出力ディレクトリにも一時ファイルにも何も書かない（BR6.2） | end-to-end のテスト |
