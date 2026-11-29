# Security Design — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`construction/u6-entrypoint-suggester/nfr-requirements/security-requirements.md`（NFR11.1〜NFR11.4 と NFR1〜NFR10 の当てはめ）・`tech-stack-decisions.md`、`construction/u6-entrypoint-suggester/functional-design/functional-spec.md`（WF1・WF2）、`inception/contract-design/contract-summary.md`（C6・E1・E2）。部品の置き場所は `logical-components.md`。

## 1. ひな形の値の書き方（NFR11.1）

- `TemplateWriter` が、候補の並びから Jackson の `ObjectNode` の木（`schemaVersion`・`features[]`・各機能の `featureId`・`description`・`entrypoints[].method`）を組み立てる。文字列をつないで YAML を作らない。
- `YAMLMapper` は `YAMLWriteFeature.MINIMIZE_QUOTES` を無効（既定のまま、設定で明示）、`WRITE_DOC_START_MARKER` を無効にして作る。改行は LF（`YAMLFactory` の行の区切りを `\n` に固定）。
- `description` に入れる値（アノテーションから読んだパス）は、`DisplayText.quote` で加工してから入れる（200 文字・制御文字を `\uXXXX`）。機能 ID は BR2.2 で英数字と `_` だけになる。シグネチャは u2 の正規形。
- 先頭のコメント（ツールの版と注意の2行）は、固定の文字列を Jackson の出力の前に書く。版の文字列は `fsa-version.properties` の値（英数字・`.`・`-` だけであることを確かめ、それ以外なら版を書かない）。
- 出力したひな形を、テストで u4 の `DefinitionLoader.loadEntrypoints` で読み戻し、値が同じになることを確かめる（YAML の記号・改行・制御文字を含むパスのフィクスチャで）。

## 2. 上書きしない書き出し（NFR11.2〜NFR11.4、BR3.2）

`TemplateFileWriter.writeNew(Path output, byte[] content)` が次の順で書く。

1. `Files.exists(output, LinkOption.NOFOLLOW_LINKS)` が true（ファイル・ディレクトリ・宛先のない記号リンクを含む）なら入力の誤り（直し方：別の `--output` を指定するか、既存のものを消す）。親のディレクトリがない・ディレクトリでないときも入力の誤り。
2. 同じディレクトリに `.<出力のファイル名>.<16 桁の乱数>.tmp` を `Files.createFile` で作り（umask に従う既定の権限。NFR11.4）、内容を書いて `force` する。
3. `Files.createLink(output, temp)` で出力先の名前を付ける。`FileAlreadyExistsException` なら入力の誤り（1 の後に別のファイルができた）。
4. ハードリンクを作れないとき（`UnsupportedOperationException`、または `FileSystemException` で理由がリンクを作れないことのとき）は、`Files.newOutputStream(output, CREATE_NEW, WRITE, LinkOption.NOFOLLOW_LINKS)` で直接書く。`CREATE_NEW` は既にある名前（記号リンクを含む）では必ず失敗する。書き込みに失敗したら、作った出力先を消す。
5. どの場合も finally で一時ファイルを消す。消せなければ、消せなかった一時ファイルのパスを警告として標準エラー出力に出す。

ひな形は数十 KB なので、全体をメモリで作ってから書く（途中までの YAML を出力先に書くことがない）。

## 3. 解析の部分（NFR1・NFR9）

- 列挙・行の分類・構造の解析は analyze と同じ部品を同じ順で使う（u2・u4）。構文木を読む処理（説明のパス）は `ParsedSources.onParserThread` の上で、再帰を使わずに行う（アノテーションの属性を読むだけで深い走査はない）。
- 解析できないファイルは数えて表示し、続ける（u2 のまま）。

## 4. 部品の境界（NFR5・NFR8）

- `cherry.fsa.suggest` は `core`・`structure`・`scan` だけに依存する（ArchitectureRulesTest の許可表に足す）。Spring は使わない。ネットワークの API の禁止は u1 の規則のまま。

## 要件との対応

| 要件 | 設計 |
|---|---|
| NFR11.1 | 1（木から書く、引用、加工、読み戻しのテスト） |
| NFR11.2 | 2 の 1・3・4（NOFOLLOW_LINKS、ハードリンク、CREATE_NEW） |
| NFR11.3 | 2 の 2・4・5（一時ファイル、失敗時に消す） |
| NFR11.4 | 2 の 2（`Files.createFile` の既定の権限） |
