# Security Design — u4-inputs（入力の完成）

上流の成果物：`construction/u4-inputs/nfr-requirements/security-requirements.md`（NFR10.1〜NFR10.8・NFR5.1・NFR5.2・NFR4.1〜NFR4.3）・`tech-stack-decisions.md`、`construction/u4-inputs/functional-design/functional-spec.md`（WF1〜WF3）、`inception/contract-design/contract-summary.md`（C1・C4・C7・E1〜E4）。部品の置き場所は `logical-components.md`。

## 1. ファイルを読む入口を1つにする（NFR10.3・NFR10.6）

信頼できない入力のファイルは、すべて `cherry.fsa.core.InputText` を通して読みます。

- `InputText.readBytes(Path, String item) -> byte[]`：大きさの上限つきでバイト列を読む（pom.xml に使う）。
- `InputText.readUtf8(Path, String item) -> String`：`readBytes` の後、UTF-8 として厳密に読む（定義ファイル・設定ファイル）。
- `InputText.readUtf8Lenient(Path, String item) -> Decoded`：`Decoded(String text, boolean replaced)`。読めないバイトを置き換え、置き換えたかを返す（settings.gradle(.kts)。`replaced` が true なら、呼び出した側が MODULE_DETECTION_INCOMPLETE の警告を作る）。

手順：

1. 記号リンクは辿ってよい（利用者が指した定義ファイルが記号リンクのことがあるため）。辿った先の属性（`Files.readAttributes(path, BasicFileAttributes.class)`）で「通常のファイル」かを確かめ、ディレクトリ・名前付きパイプ・デバイスは入力の誤り。
2. `InputStream` から 64 KB ずつ読み、合計を数える。10 MB（10,485,760 バイト）を超えた時点で読むのをやめて入力の誤り（`Files.size` には頼らない）。
3. DEFINITION と CONFIG は、先頭の UTF-8 の BOM を除き、`CodingErrorAction.REPORT` で UTF-8 として読む。読めないバイトは、最初の位置（行）を示して入力の誤り。
4. BUILD_FILE（pom.xml）はバイト列のまま StAX に渡し、XML の宣言の文字コードに任せる（読めなければ入力の誤り）。settings.gradle(.kts) は UTF-8 として読み、読めないバイトは置き換えて MODULE_DETECTION_INCOMPLETE の警告にする（ビルド定義の誤りで解析全体を止めないため。pom.xml と違い、構造を持たない字句の読み取りのため）。

ArchUnit で、`cherry.fsa.definition`・`cherry.fsa.cli`・`cherry.fsa.scan` の中から `Files.readAllBytes`・`Files.readString`・`Files.newBufferedReader` を呼ぶことを禁じ、この入口を使わせます（`scan` のソースの列挙と、`linecount` の .java の読み込みは対象外：ソースは計測の対象で、大きさの上限を設けないため）。

## 2. YAML と JSON の読み方（NFR10.1・NFR10.2・NFR10.3、BR3.5）

`cherry.fsa.definition.SafeDocuments` が、定義ファイルと設定ファイルの両方を同じ手順で読みます。

| 段 | やること | 誤りにするもの |
|---|---|---|
| 1. 字句 | Jackson の `JsonParser`（YAML は `YAMLFactory`、JSON は `JsonFactory`）で字句を最後まで読む。どちらも `StreamReadConstraints` で入れ子の深さ 64、文字列の長さを本文 10 MB が入る大きさに設定する。YAML は加えて、snakeyaml-engine の `LoadSettings` を `setCodePointLimit(10 * 1024 * 1024)` で作って `YAMLFactoryBuilder.loadSettings` に渡す（既定の 3,145,728 文字では 3 MB を超える YAML が入力の誤りでない例外で止まるため）。Jackson 3 の `YAMLParser` は別名を解決する Composer を使わず、文書の区切りも読み飛ばすので、別名と文書の数は `LoadSettings` に頼らず字句で確かめる | タグ（`getTypeId()` が null でない）、アンカー（`getObjectId()` が null でない）、別名（`YAMLParser.isCurrentAlias()` が true）、2つめ以降の文書（最初の値（ルート）を閉じた後に、さらに字句が出る）、深さ 65 段以上 |
| 2. 木 | 位置（行・列）を覚えた木（`ObjectNode`・`ArrayNode`・値）を、字句から自前で組み立てる（Jackson の `readTree` は位置を残さないため） | 同じキーの重複、文字列でないキー、マージキー `<<` |
| 3. 項目 | 木を、決まった項目の表（エントリポイント定義・基盤コード定義・設定ファイルの各キーと型）に照らして1項目ずつ確かめ、誤りを集める | 知らない項目、型の違い、BR3・BR4・BR5 の値の誤り |

多態の型（Jackson の default typing、`@JsonTypeInfo`）は使いません。木から record を作るのは自前のコードで、任意のクラスを作る道はありません。ArchUnit で `activateDefaultTyping`・`enableDefaultTyping` と `@JsonTypeInfo` の使用を禁じます。

段1で字句として読めない（構文の誤り）ときは、そこまでに見つけた誤りとその構文の誤り（行つき）を表示して終わります（BR3.5）。

CSV（基盤コード定義）は `jackson-dataformat-csv` の字句の読み込みで読み、段3と同じ項目の確かめを行います。行番号は字句の位置から取ります。

## 3. pom.xml の読み方（NFR10.4）

```java
XMLInputFactory f = XMLInputFactory.newFactory();
f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
f.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, false);
f.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
f.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
```

- 読む途中で `XMLStreamConstants.DTD` の出来事が出たら入力の誤り（DOCTYPE を黙って読み飛ばさない）。実体の参照（`ENTITY_REFERENCE`）も入力の誤り。
- 要素の入れ子が 64 段を超えたら入力の誤り。
- 読むのは `/project/modules/module` の文字だけです。`<parent>`・`<repositories>` などは読まず、親の pom を取りに行きません（NFR5.1）。

## 4. 外へ出ない・実行しない（NFR5.1・NFR10.5）

- settings.gradle(.kts) は `GradleSettingsReader` の自前の字句の読み取りで扱い、スクリプトとして実行しません。
- ArchUnit の規則を足します：全体で `java.lang.ProcessBuilder`・`Runtime.exec`・`javax.script` を使わない（u1 のネットワークの API の禁止に足す）。

## 5. パスの判定（NFR4.1〜NFR4.3）

- モジュールの値（`<module>`・`include`）は `root.resolve(value).normalize()` の後、存在すれば `toRealPath()` にし、対象ルートの実際のパスで始まるかで判定します。絶対パス・`../`・外を指す記号リンクはどれも同じ判定で外れ、MODULE_NOT_FOUND の警告になります。
- 除外の glob は `cherry.fsa.core.Glob` が正規表現に変換します（区切り `/`、大文字と小文字を区別、`**`・`*`・`?` だけ。`[...]`・`{...}` は使えず、書けば入力の誤り）。当てるのは `/` 区切りの相対パスだけです。
- 依存 JAR のディレクトリは、利用者が指したディレクトリの直下だけを `Files.newDirectoryStream` で読みます。直下の記号リンクは、実際のパスが指したディレクトリの外なら読まずに CLASSPATH_ENTRY_SKIPPED の警告にします。

## 6. 診断と誤りの文の値の加工（NFR10.7）

- `cherry.fsa.core.DisplayText.quote(String)`：コードポイントで数えて 200 文字で切って「…」を付けます。値の中のすべての制御文字（U+0000〜U+001F・U+007F〜U+009F。改行とタブも含む）、行と段落の区切り（U+2028・U+2029）、双方向の文字の制御（U+061C・U+200E・U+200F・U+202A〜U+202E・U+2066〜U+2069）を `\uXXXX` の形にします。表示の改行は、値の外で表示の部品が入れるもので、値の中には残しません。
- 信頼できない入力から来た値を `Diagnostic.message` と `InputProblem` の reason・fix・item に入れるときは、必ずこれを通します。u4 が作る診断（MODULE_NOT_FOUND・MODULE_DETECTION_INCOMPLETE・EXCLUDED_BY_DEFAULT・CLASSPATH_*）と入力の誤りが対象です。u1〜u3 の診断（ENTRYPOINT_NOT_FOUND など）も、この Unit で `DisplayText.quote` を通すよう直します。
- レポートの csv の式の無害化（先頭が `=`・`+`・`-`・`@` の値）は u5 の ReportWriter の責任です（u5 へ申し送ります）。

## 7. 入力の誤りで何も書かない（NFR10.8、BR6.2）

`AnalyzeCommand` は、設定・定義ファイル・モジュールの確かめが通るまで、`RunStore.createRun` も、一時ファイルの作成も呼びません。end-to-end のテストで、入力の誤りのとき出力ディレクトリが作られないこと（存在しなかったなら存在しないまま）を確かめます。

## 要件との対応

| 要件 | 設計 |
|---|---|
| NFR10.1 | 2（自前で木から record を作る、ArchUnit） |
| NFR10.2 | 2 の段1・段2 |
| NFR10.3 | 1（読みながら数える）、2 の段1、3 の入れ子 |
| NFR10.4 | 3 |
| NFR10.5 | 4 |
| NFR10.6 | 1 の 3・4 |
| NFR10.7 | 6 |
| NFR10.8 | 7 |
| NFR5.1 | 3（親の pom を取りに行かない）、4 |
| NFR5.2 | `logical-components.md` の依存 |
| NFR4.1 | 5（実際のパスでの判定） |
| NFR4.2 | 5（Glob） |
| NFR4.3 | 5（依存 JAR のディレクトリ） |
