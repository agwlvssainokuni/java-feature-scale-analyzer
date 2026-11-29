## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T01:38:09Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-design/security-design.md > 2 上書きしない書き出し > 手順 4 | 手順 4 の「`FileSystemException` で理由がリンクを作れないことのとき」は、実装者が判定できない。JDK は `link(2)` の EPERM・ENOTSUP・EXDEV・EMLINK などを、理由が OS とロケールの文言（`strerror`）の素の `FileSystemException` にして返す。`EEXIST` だけが `FileAlreadyExistsException`、`EACCES` だけが `AccessDeniedException` になる。文言で見分けると、OS やロケールによって取りこぼし、ハードリンクを作れないファイルシステムで、書き出しが入力の誤りまたは内部エラーで止まる。最悪の場合は、フォールバックに入るべきときに入らない。 | フォールバックに入る条件を、文言に頼らない形で決めて書く。たとえば「`FileAlreadyExistsException` は入力の誤り。それ以外の `IOException`（`UnsupportedOperationException` を含む）はすべて `CREATE_NEW` + `NOFOLLOW_LINKS` の直接書きに回す」とする。直接書きも上書きしないので、広く受けても安全である。あわせて、`AccessDeniedException` と、フォールバックでも失敗したときの終了コードの扱いも書く。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/functional-design/rules.md > BR3.2 logic（security-design.md 2 の根拠） | 機能設計の BR3.2 は、書き方を `Files.createTempFile(dir, "." + 出力のファイル名 + ".", ".tmp")` と `Files.move`（`ATOMIC_MOVE`）と書いている。NFR 設計（security-design.md 2 と tech-stack-decisions.md）は、`Files.createFile` と `Files.createLink` に変え、`createTempFile` の 0600 と `move` の置き換えを明示的に退けている。security-design.md は NFR11.2〜NFR11.4 の根拠として BR3.2 を挙げるが、BR3.2 の現行の文言を置き換えたことをどこにも書いていない。実装者が rules.md を読むと、NFR11.2（既存のファイルと記号リンクを置き換えない）と NFR11.4（権限）に反する書き方をしてしまう。 | security-design.md 2 に「BR3.2 の書き方（`createTempFile` と `move`）はこの設計で置き換える。BR3.2 の意図（既存を上書きしない、一時ファイルに書く、失敗時に消す）は維持する」と書く。または rules.md の BR3.2 の logic を更新する。どちらを正とするかを 1 つに決める。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-design/security-design.md > 2 > 手順 1・2 | 一時ファイルは「同じディレクトリ」に作るとあるが、親のディレクトリの出し方が書かれていない。`--output suggest.yaml` のような親のない相対パスでは `Path.getParent()` が null になる（JDK で `Path.of("o.yaml").getParent()` を確かめて null）。`.<出力のファイル名>.<16 桁>.tmp` は、出力のファイル名が約 230 バイトを超えると `File name too long` になる（JDK で確かめた）。`createFile`・書き込み・`force` の `IOException` を終了コード 1（入力の誤り）にするか内部エラーにするかも書かれていない。 | 出力を `toAbsolutePath().normalize()` にしてから親を取ると書く。ファイル名が長すぎるときの扱い（入力の誤りにする、または一時ファイルの名前を短くする）を決める。書き込みの `IOException` の終了コードと表示も決める。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-design/security-design.md > 1 > 先頭のコメントの版 | 版の文字列は `fsa-version.properties` から読むとあるが、既存の読み込み部品 `ToolVersion` は `cherry.fsa.cli` にある。`suggest → {core, structure, scan}` の許可表では、`suggest` から `cli` への依存は ArchUnit で失敗する（`componentsFollowTheDependencyDirections` が `cli`・`app` を禁止に足している）。C6 の `writeTemplate(List<EntrypointCandidate>, Path)` には版の引数もない。さらに `ToolVersion.current()` は版が未設定なら例外を投げるが、設計は「版を書かない」としていて、動作が食い違う。 | `TemplateWriter` が `suggest` の中で `/fsa-version.properties` を自前で読む（`ToolVersion` を使わない）と書く。または版を `DefaultEntrypointSuggester.create(String version)` のように `app` から渡すと決める。版が読めないときの動作（書かない）を、その 1 つの方法に合わせてそろえる。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-design/security-design.md > 1 > YAMLMapper の設定 | 固定する書き出しの機能に `MINIMIZE_QUOTES` と `WRITE_DOC_START_MARKER` しか挙げていない。`YAMLWriteFeature.SPLIT_LINES` は既定で有効（Jackson 3.1.8 のソースで確かめた）。再現で、150 文字の説明が `...xxx` と `     yes null...` の折り返しに分かれて出た。値は読み戻せるが、利用者が手で直すひな形としては読みにくい。「改行を LF に固定」も具体的な設定が書かれていない（snakeyaml-engine の既定は LF で、再現でも CR は出なかった）。 | `SPLIT_LINES` を無効にすると決めるか、有効のままにする理由を書く。LF は「既定のまま。テストで CR を含まないことを確かめる」と書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-design/security-design.md > 2 > 手順 4 と NFR11.3 の対応表 | NFR11.3 は「書き込みの途中で止まっても出力先に壊れたファイルを残さない」だが、フォールバック（`CREATE_NEW` で出力先へ直接書く）では、プロセスの強制終了や電源断で、途中までのファイルが出力先に残る。設計が消すのは「書き込みに失敗したとき」、つまり例外が起きたときだけである。 | フォールバックでは NFR11.3 を例外のときだけ守り、強制終了のときの欠落は残ると明記する（残余リスクとして受ける）。または `Runtime` の終了フックで消す案の採否を決める。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage nfr-design --output-path .../u6-entrypoint-suggester/nfr-design/traceability.json` | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | NFR11.1〜NFR11.4 と部品の対応に欠けも孤児もない。 |
| JDK 25.0.5 での再現（削除済み） | 宛先のない記号リンクに対して、`Files.exists(NOFOLLOW_LINKS)` は true、`Files.createLink` と `CREATE_NEW` + `NOFOLLOW_LINKS` の `newOutputStream` はどちらも `FileAlreadyExistsException` で、記号リンクの先は作られない。`createFile` の権限は 0644（umask に従う）。ハードリンクは同じ権限で、一時ファイルを消しても残る。ディレクトリへの `createLink` も `FileAlreadyExistsException`。 | 上書きしない書き出しの中心の主張（NFR11.2・NFR11.4）は成り立つ。残る穴は、フォールバックの条件・パス・名前の長さである。 |
| Jackson 3.1.8 の YAML での再現（削除済み） | `MINIMIZE_QUOTES` 無効・`WRITE_DOC_START_MARKER` 無効で、文字列の値はすべて二重引用符で出る。`#`・`:`・`&`・`*`・`!`・`yes`・`null`・`~` を含む値も 1 つの文字列で出る。`---` は出ず、CR も出ない。長い値は `SPLIT_LINES` で折り返される。 | NFR11.1 の方針（木から書く、引用させる）は妥当。折り返しは Minor の指摘のとおり。 |
| 既存コードとの照合 | `DisplayText.quote` は `core`、`ParsedSources` は `structure`、`SafeDocuments`・`DefinitionLoader` は `definition` にある。`suggest → {core, structure, scan}` の許可表で足りる。ArchUnit は `DO_NOT_INCLUDE_TESTS` なので、読み戻しのテストが `definition` を使っても規則に当たらない。 | 部品の境界（NFR8）の設計は妥当。`ToolVersion` が `cli` にある点だけが Minor の指摘のとおり。 |

### Summary

ひな形の組み立て（木から書く、引用させる、加工する）と、上書きしない書き出しの中心（`NOFOLLOW_LINKS` の確かめ、ハードリンク、`CREATE_NEW`）は、JDK と Jackson 3.1.8 で確かめて成り立つ。部品の境界も既存の許可表と合う。主な懸念は 2 つある。1 つは、ハードリンクを作れないときのフォールバックの入り方が、`FileSystemException` の文言に頼っていて決められないこと。もう 1 つは、機能設計の BR3.2 が古い書き方（`createTempFile` と `move`）のままで、NFR 設計と食い違うこと。Major が 2 件（READY の上限）なので READY とするが、実装の前に直すことを勧める。
