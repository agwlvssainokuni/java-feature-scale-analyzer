## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T01:35:08Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-requirements/tech-stack-decisions.md > 決定 の「ファイルの書き出し」行、および security-requirements.md > NFR11.2 | 「`Files.move`（`ATOMIC_MOVE`、`REPLACE_EXISTING` なし）なので既存のファイルを上書きしない」という理由は成り立たない。JDK の `Files.move` は `ATOMIC_MOVE` を指定すると、移動先が既にあるとき置き換えるか失敗するかは実装しだいと定めており、実際に macOS / Linux では `rename(2)`、Windows では `MoveFileEx` の置き換えありで動くため、3 つの OS のどれでも既存のファイルを黙って置き換える。したがって「名前を変える時点で別のファイルができていれば入力の誤り」（rules.md BR3.2）は、この決定だけでは守れない。確認から名前の変更までの間に別のファイルができた場合は上書きされる。また出力先が宛先の存在しない記号リンク（ぶら下がりリンク）のとき、`Files.exists` は既定でリンクをたどって false を返すため、確認をすり抜けてリンクが置き換わる。NFR11.2 の「既にある名前として入力の誤りにする」が満たされない。 | 決定を書き換える。(1) 既存の確認は `Files.exists(out, LinkOption.NOFOLLOW_LINKS)` などリンクをたどらない形にすると明記する。(2) 上書きしない保証は `Files.createLink(出力先, 一時ファイル)`（既にあれば `FileAlreadyExistsException`）で一時ファイルを出力先の名前に結び、その後で一時ファイルを消す方式、または `CREATE_NEW` で直接書く方式のどちらかにする。ハードリンクが使えない場合の代替と、そのときに残る確認から変更までの短い隙間を受け入れるかどうかも書く。(3) 採らなかった案の欄に「`ATOMIC_MOVE` は置き換えるので上書き防止にならない」を足す。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-requirements/security-requirements.md > NFR11.2 の確かめ方 | 「記号リンクは Windows のときだけ、作れなければ飛ばす」は、記号リンクを作りにくいのが Windows である点と逆に読める。どの OS でテストを動かすのか判別できない。 | 「Windows 以外で動かし、Windows など作れない環境では飛ばす」のように、動かす条件と飛ばす条件を明記する。ぶら下がりリンクのケースも足す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-requirements/security-requirements.md > NFR11.3 と tech-stack-decisions.md の「ファイルの書き出し」行 | `Files.createTempFile` は POSIX で所有者だけが読み書きできる権限（0600）でファイルを作り、名前を変えてもその権限が残る。利用者が普通に作る 0644 のファイルと違い、ひな形が他のユーザー・CI のほかのアカウントから読めない。権限について何も書かれていない。 | 出力ファイルの権限をどうするか（0600 のままで構わないと決めるか、`PosixFilePermissions` で通常の権限に直すか）を要件に1行足し、確かめ方に含める。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-requirements/tech-stack-decisions.md > 決定 の「ひな形の YAML の書き出し」行 | 書き出しの設定として切ると書いた `USE_NATIVE_TYPE_ID` と `USE_NATIVE_OBJECT_ID`（Jackson 3.1.8 の `YAMLWriteFeature` に存在することは確認した）は、ポリモーフィックな型や ObjectId を書くときだけ効く。`ObjectNode` を書くこの Unit では効果がなく、NFR10 の「タグ・アンカー・別名を使わない」を守る実質の根拠にならない。一方で、文字列を必ず引用する前提の `MINIMIZE_QUOTES`（既定 false）と `ALWAYS_QUOTE_NUMBERS_AS_STRINGS` を固定する記述がなく、schemaVersion の "1.0" のような値が引用されることを要件が当てにしている。 | `MINIMIZE_QUOTES=false`（引用を減らさない）を明示して固定し、2つのネイティブ ID の設定は念のためと書き換えるか外す。安全の根拠は「`ObjectNode` に文字列とリストしか入れない」と、出力を u4 の安全な読み込みで読み戻すテストだとする。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u6-entrypoint-suggester/nfr-requirements/security-requirements.md > 1 の NFR8 | 「ArchUnit の許可表に `suggest` を足す」とあるが、許可する依存先の集合が書かれていない。実装には `StructureResult`・`ParsedSources`（`structure`）と、`MethodUnit`・`TypeUnit`・`DisplayText`（`core`）が要るので、`ArchitectureRulesTest` の `ALLOWED` に足す値は `Set.of("core", "structure")` となるはずだが、要件に明記がなく、`componentsFollowTheDependencyDirections` が `definition` への依存を禁じる点も確認できない。 | 許可する依存先を `core` と `structure` と明記する。また `definition`・`reach`・`allocation`・`report` への依存を禁じることを確かめ方に書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability（`--stage nfr-requirements`） | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | NFR1〜NFR10 の対応に漏れ・孤立はない。構造は問題なし。 |

### Summary

NFR1〜NFR10 の当てはめは上流の NFR と整合し、新しい依存も入らない。ただし上書き防止の根拠（`ATOMIC_MOVE` で置き換えない）は JDK の挙動と合わず、設計の決定として直す必要がある（Major 1 件）。Critical はなく Major は 2 件以下のため判定は READY とするが、この指摘は Code Generation の前に直すことを勧める。
