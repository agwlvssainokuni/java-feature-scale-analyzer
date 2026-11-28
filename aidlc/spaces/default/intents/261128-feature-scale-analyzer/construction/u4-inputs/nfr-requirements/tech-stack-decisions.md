# Tech Stack Decisions — u4-inputs（入力の完成）

上流の成果物：`construction/u4-inputs/functional-design/functional-spec.md`・`rules.md`、`inception/requirements-analysis/requirements.md`（NFR4・NFR6・NFR10）、`inception/contract-design/contract-summary.md`。u1 の技術の決定（Java 25、Spring Boot 4.2.0、picocli 4.7.7、Jackson 3 の YAML）はそのままです。回答は `nfr-requirements-questions.md`（Q1）。

## 決定

| 対象 | 決定 | 理由 | 採らなかった案 |
|---|---|---|---|
| CSV の読み込み（BR4.5） | `tools.jackson.dataformat:jackson-dataformat-csv`。版は Spring Boot の BOM が決める（Jackson 3 の他の部品と同じ） | Q1 で A。RFC 4180 の引用・値の中の改行・行番号を扱える。ライセンスは Apache-2.0 で、配布物に含めてよい（NFR6、project.md の Mandated） | 自前の読み込み（コードとテストが増える）、CSV をやめる（要件の変更が要る） |
| JSON の読み込み（BR3.1・BR4.1） | `jackson-databind`（u1 で導入済み）の JSON | YAML と同じ木（ノード）と位置の情報で確かめられる | — |
| 位置つきの読み込み（BR3.5・BR6.1） | Jackson の字句の読み込み（`JsonParser`）で、タグ・アンカー・別名・重複キー・深さを確かめた後、位置を覚えた木を作って項目ごとに確かめる | 複数の誤りを集め、項目の行を示すため（record へ一度に読み込むと最初の誤りで止まる） | `readValue` で record へ読み込む（u1 のやり方） |
| pom.xml の読み込み（BR1.2） | JDK の StAX（`javax.xml.stream.XMLInputFactory`）。`SUPPORT_DTD = false`、`IS_SUPPORTING_EXTERNAL_ENTITIES = false` | 依存を増やさない。DTD と外部の実体を読まない（NFR10.4） | DOM（全体をメモリに持つ）、Maven のモデルのライブラリ（依存が大きく、親の pom を取りに行く作りがある） |
| settings.gradle(.kts) の読み取り（BR1.3） | 自前の字句の読み取り（コメントと文字列を見分け、`include` の文字列だけを拾う） | Gradle のツールの API を使うと Gradle を動かすことになる（NFR5.1） | Gradle Tooling API（Gradle を起動し、通信が起きうる） |
| glob（BR2.1・BR4.4） | 自前の変換（glob を正規表現にする）。区切りは `/`、大文字と小文字を区別する | JDK の `FileSystem.getPathMatcher` は OS で区切りと大文字小文字の扱いが変わる（NFR4.2） | `PathMatcher`、glob のライブラリ（依存が増える） |
| 設定ファイル（BR5） | Jackson 3 の YAML（u1 で導入済み）を、定義ファイルと同じ確かめ方で読む | 同じ読み方で安全の決まり（NFR10）をそろえる | — |

## 依存の変更

- 足す：`jackson-dataformat-csv`（実行時、配布物に含める）。`gradle/libs.versions.toml` と `gradle/runtime-dependency-allowlist.csv` に足し、ロックファイルを更新する。
- 消す：なし。
