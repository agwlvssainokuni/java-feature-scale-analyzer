# Security Requirements — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`construction/u6-entrypoint-suggester/functional-design/functional-spec.md`・`rules.md`（BR1〜BR4）、`inception/requirements-analysis/requirements.md`（NFR1〜NFR10）、`inception/contract-design/contract-summary.md`（C6・E1・E2）。

この Unit は、u2・u4 の部品（列挙・行の分類・構造の解析・設定）をそのまま使い、新しく読む入力はありません。新しく書く出力はひな形の YAML 1つです。この段階では質問はありません（選びようのある技術の点がないため。新しい依存もありません）。

## 1. NFR ごとの当てはめ

| 要件 | この Unit での要件 | 確かめ方 |
|---|---|---|
| NFR1 性能 | 構造の解析までは analyze と同じ部品で、到達解析と按分を動かさない。約10万行で analyze より短い時間で終わる（目安：5 分以内） | Build and Test の性能の確かめで、analyze と同じ OSS に対して測る |
| NFR2 cloc との一致 | 当てはまらない（行の数を出力しない） | — |
| NFR3 再現性 | 同じ入力・設定なら、ひな形は1バイトも違わない（日時を書かない、候補はシグネチャの辞書順、ID の _2 の付け方も決まった順。BR2.3・BR3.1） | 同じ入力で2回出力して、バイト列が同じことを確かめる |
| NFR4 OS の違い | ひな形は UTF-8・LF で、どの OS でも同じバイト列。出力先のパスは OS のパスとして受け取り、表示では `/` にそろえる | 3 OS の CI でひな形の中身を比べるテスト |
| NFR5 ローカルで完結 | ネットワークに接続しない（u1 の ArchUnit の規則のまま）。ひな形はローカルのファイルに書くだけ | ArchUnit |
| NFR6 ライセンス | 新しい依存なし（YAML の書き出しは u1 の Jackson 3 の YAML） | 依存の確認のタスク |
| NFR7 品質 | 行カバレッジ 80% 以上、3 OS の `./gradlew check` | CI |
| NFR8 部品の分離 | EntrypointSuggester は `cherry.fsa.suggest` に置き、`core`・`structure`・`scan`（StructureResult の型が参照する SourceFile のため）だけに依存する。`definition`・`callgraph`・`reach`・`allocation`・`run`・`report`・`messages`・`linecount` と Spring に依存しない（ADR-006）。`suggest` を使ってよいのは `cli` と `app` だけ | ArchUnit の許可表に `"suggest" → {core, structure, scan}` を足す（許可表にない依存は既存の規則で失敗する）。部品の循環がないことも既存の規則で確かめる |
| NFR9 壊れた入力への強さ | 解析できないファイルがあっても続け、その数を表示する（そのファイルの候補は拾えない。BR4.1） | 壊れたファイルを含むフィクスチャのテスト |
| NFR10 入力の安全な読み込み | 設定ファイルは u4 の安全な読み込みのまま。出力するひな形は、u4 の安全な読み込みで読める形にする（YAML のタグ・アンカー・別名を使わない。BR3.1） | 出力したひな形を u4 の DefinitionLoader で読むテスト |

## 2. 出力の安全（この Unit で足す要件）

| ID | 要件 | 確かめ方 |
|---|---|---|
| NFR11.1 | ひな形に書く値（説明のパス・機能 ID・シグネチャ）は、YAML として壊れない・別の項目を作らないように書く。文字列は Jackson の YAML の書き出しで必ず引用の要否を判断させ（自前で文字列をつながない）、改行・制御文字・`#`・`:`・`&`・`*`・`!` を含む値も1つの文字列として読み戻せること。説明の値は DisplayText で加工してから書く（u4） | 改行・制御文字・YAML の記号を含むパスのアノテーションのフィクスチャで、出力を読み戻して同じ値（加工後）になることを確かめる |
| NFR11.2 | 出力先の既存のファイルを上書きしない（BR3.2）。出力先の名前が記号リンク（宛先のない記号リンクを含む）なら、その先も記号リンクも置き換えず、既にある名前として入力の誤りにする。確かめ（`LinkOption.NOFOLLOW_LINKS` で存在を見る）と書き出しの間に別のファイルができても上書きしない（tech-stack-decisions.md のハードリンクか `CREATE_NEW` の書き方） | 既存のファイル、既存のファイルを指す記号リンク、宛先のない記号リンクのテスト（記号リンクを作れない Windows の環境だけ、理由を残して飛ばす。Linux と macOS では飛ばさない） |
| NFR11.3 | 書き込みの途中で止まっても、出力先に壊れたファイルを残さない（一時ファイルに書いてから名前を付ける。BR3.2）。失敗したら一時ファイルを消す | 書き込みの失敗を差し込んだテストで、一時ファイルが残らず、出力先もできないことを確かめる |
| NFR11.4 | 出力のファイルの権限は、ふつうにファイルを作ったときと同じ（umask に従う既定）にする（`Files.createTempFile` の 0600 にしない） | POSIX の OS で、出力のファイルの権限が `Files.createFile` で作ったファイルと同じことを確かめる |
