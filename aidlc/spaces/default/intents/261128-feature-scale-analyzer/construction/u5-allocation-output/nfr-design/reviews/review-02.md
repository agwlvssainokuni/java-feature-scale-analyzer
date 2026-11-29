## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T02:28:16Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Critical | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/logical-components.md > 「依存の向き（変更なし）」の説明文、要素表の `FileSystemRunStore`・`EntrypointDigest` | 「`run` は `core` だけ。許可表は変えない」と書いているが、C5 の `RunStore.writeIntermediate(Run, ScanResult, StructureResult, CallGraph, ReachResult, List<FeatureDefinition>, List<Diagnostic>)`（contract-summary.md の C5）は `scan`・`structure`・`callgraph`・`reach`・`definition` の型を引数に取る。`ArchitectureRulesTest.ALLOWED` では `map.put("run", Set.of("core"))` なので、この署名を `cherry.fsa.run` に置くと `componentsFollowTheDependencyDirections` が落ちる。rules.md は C5 の署名を変えないと書いている。`EntrypointDigest` も `FeatureDefinition`（`definition` パッケージ）から作るなら同じ。さらに `EntrypointDigest` は `public` の通常クラスで、`componentsExposeOnlyContractTypes` が許す `PUBLIC_NON_CONTRACT_CLASSES` に入っていない。この設計のままでは、開発者は契約を破るか、ArchUnit を落とすかのどちらかになる。 | 次のどれかを選んで書く。(a) `ALLOWED` の `run` に必要な部品を足す（循環が出ないかも確かめる）。(b) 中間データの書き出しを別の部品（例：`cli` か新しい部品）へ移し、`run` は `core` の型だけを受け取る。(c) 契約の署名を、互換のある形で `core` の型に変える。あわせて `EntrypointDigest` の入力の型（`core.MethodSelector` などの `core` の型か）を決める。`public` のままなら `PUBLIC_NON_CONTRACT_CLASSES` に足すと明記する。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/security-design.md > 6 メモリ（「明細（shares）は…全件をメモリに持たない」） | 現在の `AllocationResult`（src/main/java/cherry/fsa/allocation/AllocationResult.java）は `shares` を `List.copyOf(shares)` で全件持ち、契約（C5）も `allocate(AllocationInput) -> AllocationResult{shares: [...]}`、`ReportWriter.write(ReportModel, ...)` は `ReportModel` が `AllocationResult` を持つ。つまり契約の形では明細は全件メモリに載る。設計は「按分しながら jsonl・csv に流す」と書くが、`allocate` が結果を返す前に、誰がどのシンクへ書くのか（`AllocationEngine` が書き出し先を知らない、`allocation` は `report` に依存できない）が決まっていない。「按分はメソッドごとに1回だけ計算し、明細と合計の両方に使う」という書き方と、「明細を保持しない」が両立する仕組みが書かれていない。NFR1.6（`-Xmx4g`）の根拠が、このため成立するか確かめられない。 | 次のどちらかを書く。(a) `AllocationResult.shares` を遅延の並び（`Iterable`・`Stream` など）やコールバックのシンクにする設計（契約の互換のある変更として書く）と、`ReportModel`・各 Writer がそれを1回だけ流す前提。(b) 明細を全件持つ前提に戻し、10万行で想定する明細の件数と1件のメモリで、`-Xmx4g` に収まる見積もりを書く。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/security-design.md > 3 実行のディレクトリと書き出し（「書く順」「CREATE_NEW」） | (1) 書く順を「intermediate/ の run.json 以外 → result/ → report.md → 最後に run.json」としているが、上流の NFR5.6 は run.json を「中間データのほかのファイルをすべて書いた後」とするだけで、result/ と report.md の後とは言っていない。この順だと、③（按分・出力）で失敗した実行は、10 分かけた①②の中間データが揃っているのに run.json がなく、`report` が「途中で止まった実行」として断る。`report`（①②を使い回して③だけやり直す）の目的と食い違う。(2) WF1 は「中間データを書く（BR7.2）→ 按分」の順だが、diagnostics.jsonl には ③ の段階の診断（EQUAL_SPLIT_FALLBACK など）が入り、C5 の `writeDiagnostics` は「追記する」。固定の名前を「`CREATE_NEW` で作る」とする設計と、追記は両立しない。また、diagnostics.jsonl を result/ より先に書く順は、按分中にしか分からない診断を持てない。(3) C5 の `writeIntermediate` は1回の呼び出しで run.json まで書く形のはずで、「run.json だけを最後に書く」ための呼び出しが設計にない。 | run.json の意味を決める（推奨：「中間データが揃った」しるしとして、①②の中間データを書いた直後に書く。③の失敗では実行のディレクトリを残し、report で再実行できる）。そのうえで、diagnostics.jsonl の ③ の診断の書き方（追記なら `CREATE_NEW` の例外にする、または ③ の診断を別ファイルにして最後に1回で書く）と、`RunStore` に足す呼び出しを書く。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/security-design.md > 4 中間データの読み込み（run.json の段落）、logical-components.md > 「依存の向き（変更なし）」の説明文 | run.json の読み方が2つの成果物で食い違う。security-design は「`InputText.readUtf8` で読み、`SafeDocuments` の確かめを通してから項目を取り出す」と書くが、logical-components は「`SafeDocuments` は `definition` にあるため、`run` では使わず、`run` の中の決まった項目の読み込みで読む」と書く。`SafeDocuments` を `run` で使うと `ALLOWED` の `run` → `core` だけに反して ArchUnit が落ちる。後者の「決まった項目の読み込み」で、入れ子の深さ・文字列の長さ・重複キー・知らない項目の扱いなど、`SafeDocuments` が担う確かめをどう再現するかは書かれていない。 | run.json の読み方を1つに決める。`run` で使う確かめ（`StreamReadConstraints` の maxNestingDepth・maxStringLength、重複キーの検出、`schemaVersion` の取り出し）を、`core` の型だけで書く。security-design 4 から `SafeDocuments` の記述を消す。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/security-design.md > 2 決まった順と同じバイト列（JSON のキーの順） | 「Jackson のキーの順をクラスの宣言の順で固定し（`@JsonPropertyOrder` を使わず、木を明示の順に組み立てる）」は、(a) record の宣言の順に頼る、(b) 木を組み立てる、のどちらなのか読み取れない。tech-stack-decisions は `JsonGenerator` で1件ずつ流すと書き、BR6.2 の digest は `SORT_PROPERTIES_ALPHABETICALLY`（キーを辞書順）を使う。(a) は Jackson のバージョンと record の扱いに依存し、E5・E6 の order（NFR3.2 のバイト列の同一）の根拠として弱い。 | キーの順を決める方法を1つにする（推奨：`JsonGenerator` で項目を明示の順に書く）。digest の辞書順は別の目的であることを書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/security-design.md > 1 按分の計算の持ち方（分母の種類の見積もりとテスト） | 「分母の種類はメソッドの数より少なく収まる」は EQUAL_REACH（分母は到達した機能の数）にしか根拠がない。CALL_COUNT の分母は、メソッドごとの重みの合計 W（に inMethod を掛けて約分したもの。`Fraction` は常に約分する）で、W は呼び出し回数の和なので、種類は大きく増えうる。最後に足し合わせるときの最小公倍数は種類が増えるほど大きくなる。試験の入力（10,000 メソッド × 50 機能、200 機能に分かれるメソッド）は、EQUAL_REACH の分母だけで済む入力とも読め、CALL_COUNT の最悪の入力が試験に入っているか不明。 | 試験に、CALL_COUNT で重みの合計がメソッドごとにばらばら（分母の種類が数千）の入力を足し、NFR1.4 の時間に収まることを確かめると書く。収まらなければ、最後の合計の取り方（まとめて通分する、など）を決める。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/security-design.md > 4 中間データの読み込み（行ごとの `JsonParser`） | 行ごとの `JsonParser` で決まった項目を読む設計だが、(1) 1行に複数の JSON（`{...}{...}`）や、閉じた後の余分な文字を誤りにするか、(2) `byte[]` から作るパーサーは UTF-8 のほかに UTF-16・UTF-32 を自動で判別するため、UTF-8 だけを受け付けるか、(3) 重複キー（`StreamReadFeature.STRICT_DUPLICATE_DETECTION`、jackson-core 3.1.8 にある）を誤りにするか、が決まっていない。手で直された信頼できない入力として、行の解釈が曖昧になる。 | 1行は1つの JSON オブジェクトだけを許し、閉じた後にトークンが残れば誤りにする。文字コードは UTF-8 だけにする（UTF-8 のデコーダを通した `Reader` からパーサーを作る）。重複キーの扱いを決めて書く。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u5-allocation-output/nfr-design/security-design.md > 4 中間データの読み込み（run.json の段落） | run.json の読み方が「上と同じ字句の読み方」としか書かれていない。行ごとのパーサーは maxDocumentLength 1 MB の1行向けで、run.json（10 MB まで読める `InputText.readUtf8`）を整形して複数行で書く場合は行ごとの読み方が使えない。書き方（1行か整形か）と上限の対応が決まっていない。 | run.json は1行の JSON で書く（または1文書として読む）と決め、`maxDocumentLength` を `readUtf8` の上限と食い違わせない。実装時に決めてよい。 | New |

> R-01 Reviewer note: logical-components.md が `ALLOWED` の `run` を `{core, scan, structure, callgraph, reach, definition}` に広げると明記した。現行の src/test/java/cherry/fsa/ArchitectureRulesTest.java:73 は `run` → `{core}` のままなので、実装時にこの行を直す必要がある。ただし、循環は起きない（ALLOWED の 66〜72 行で、scan・structure・callgraph・reach・definition は `run` に依存しない）。`AllocationInput` と `Diagnostic` は `core` にある（src/main/java/cherry/fsa/core/）ので、`allocation` への依存は要らない。`EntrypointDigest` は公開クラスで、`PUBLIC_NON_CONTRACT_CLASSES`（同ファイル 94 行）に足すと書いてある。

> R-02 Reviewer note: security-design 6 が、契約 C5 のとおり明細を `AllocationResult.shares` に全件持つと決め、件数の見積もり（メソッド数 × 機能数 ＋ ファイル数 × 行き先数）、1件あたりのバイト数、ヒープの目安を書いた。Build and Test で件数と最大ヒープを記録し、超えたら契約の変更を検討する手順もある。

> R-03 Reviewer note: 書く順を 3 段に分けた（`writeIntermediate` の最後に run.json、`writeDiagnostics` は `APPEND`、`ReportWriter.write` が result/ と report.md を `CREATE_NEW` で書く）。③で失敗しても run.json が残り、report で再実行できる。契約 C5 の `writeDiagnostics`（「追記する」）とも整合する。

> R-04 Reviewer note: run.json は `core.InputText.readUtf8` と `run` の中の読み込み（`IntermediateRecordReader`）で読み、`SafeDocuments` は使わないと、security-design 4 と logical-components の両方で揃った。

> R-05 Reviewer note: キーの順は `JsonGenerator` で1項目ずつ明示して書く方式に一本化した（security-design 2）。

> R-06 Reviewer note: CALL_COUNT の分母がメソッドごとに違う入力（種類が 10,000）を試験に加え、最後に一度の最小公倍数でまとめる計算に固めた（security-design 1）。

> R-07 Reviewer note: UTF-8 を厳密に文字列にしてから `createParser(String)` に渡す、`STRICT_DUPLICATE_DETECTION` を有効にする、閉じた後に字句が残れば誤り、とした（security-design 4）。jackson-core 3.1.7 に `createParser(String)` と `StreamReadFeature.STRICT_DUPLICATE_DETECTION` があることを javap で確かめた。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability | pass: true, gaps・orphans・invalid ともに空 | 対応づけに欠けも孤立もない |
| javap（jackson-core 3.1.7） | `JsonFactory.createParser(String)`、`StreamReadFeature.STRICT_DUPLICATE_DETECTION` あり | R-07 で書いた API は存在する |

### Summary

前回の Critical 1件・Major 3件・Minor 3件はすべて直っている。許可表の拡張は循環を作らず、契約 C5 の署名と矛盾しない。残りは実装時に決められる Minor 1件だけなので、READY とする。
