## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T18:35:46Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/functional-design/rules.md > BR5（設定）と entities.md > EffectiveSettings.classpath | contract-summary.md の未決事項の表に「E1：設定ファイルの `classpath` と `--classpath` でディレクトリ（`*.jar` をすべて読む）を指定できるようにするか」が、`Blocks: u4` として残っている。u4 の成果物にはこれを決めた記述がない（`classpath` を含む行は entities.md の `list<Path>` と functional-spec.md §7 の「値を受け取って入れるまで」だけ）。BR5.2 のパスの解き方、BR5.3 の値の確かめ（ディレクトリか JAR か、存在の確認）、E4 の `classpath` の意味が決まらないまま実装に入ることになる。 | ディレクトリの指定を認めるかを決め、BR5.3 に値の確かめ（存在しないパス・JAR でないファイルの扱い）と、ディレクトリのときの展開の規則を書く。認めないなら、その理由とともに未決事項を閉じる。決めたことを contract-summary.md の表に反映する。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/functional-design/rules.md > BR6.1 と functional-spec.md > WF1 手順 4 と entities.md > FsaInputException.problems | 件数の数え方が3か所で食い違う。BR6.1 は「1つのファイルの中の誤りは最大 20 件」、WF1 は「ファイルごとに最大 20 件」、FsaInputException は `problems` を「1〜20 件」とする。エントリポイント定義と基盤コード定義の両方に誤りがあるとき、最大 40 件になるのか、20 件で打ち切るのかが決まらない。また、構文の誤りのように読み続けられない誤りは1件しか集められない点も書かれていない。 | 20 件の上限を「1回の実行の合計」か「ファイルごと」のどちらかに決め、3か所をそろえる。構文の誤りで読み続けられないときは1件だけ示すことと、`omittedCount` はその場合 0 であることを書く。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/functional-design/rules.md > BR1.3 と functional-spec.md > ST1 | Gradle の `include(":web:api")` は、実際には中間のプロジェクト `:web`（ディレクトリ `web`）も作る。BR1.3 は `web/api` だけをモジュールにするため、`web` 直下のファイルは "." に属し、`--exclude-module web` は「知らないモジュール」の入力の誤りになる。Maven の fixture では入れ子の親も検出されるのと食い違う。また、コメントの除去が文字列の中の `//`（URL など）を考慮するかが書かれていない。 | 中間のディレクトリもモジュールにするか、しないならその理由と名前の指定の結果を BR1.3 に書く。コメント除去の際に文字列リテラルを飛ばすことを規則に足す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/functional-design/rules.md > BR1.4 | SINGLE_MODULE の INFO を出す条件が「pom.xml も settings.gradle(.kts) もなければ」だけ。`pom.xml` があって `<modules>` がない（ふつうの単一モジュールの Maven）場合や、`settings.gradle` があって `include` がない場合に、モジュールが "." の1つだけになっても SINGLE_MODULE を出すのかが決まらない。 | 「検出の結果が "." だけのとき」に出すのか、「ビルド定義が1つもないとき」だけかを決めて書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/functional-design/rules.md > BR3.5 と BR6.1 | 既存の `YamlDefinitionLoader` は Jackson（`tools.jackson`）で読み、最初の誤りで止まる作りになっている。「項目が始まる行」つきで複数の誤りを集め、YAML のタグ・アンカー・別名・同じキーの重複を誤りとして検出し、JSON でも行を出すには、`readValue` でそのまま読む作りでは足りない（木に読み直す JsonNode には位置がない）。この変更の大きさと、行を決められないときの扱いが書かれていない。 | 行つきで複数の誤りを集める読み方（位置を保つ読み方に替える旨）を、実装に渡す前提として BR3.5 か functional-spec に1行書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/functional-design/rules.md > BR2.1 | 既定の除外 `**/build/**` はパッケージ名が `build` のディレクトリ（例：`src/main/java/com/example/build/`）のソースも外す。上流 E1 の既定値どおりだが、外れたことの診断がない。 | 既定の除外に当たったソースがあるとき、除外した件数を要約か診断に残す。または既定のパターンを `src/main` の外に限る案を検討する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `aidlc engine sensor-traceability --stage functional-design --output-path .../u4-inputs/functional-design/traceability.json` | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | FR1.1〜FR1.7 と NFR10 の対応に欠けや余りはない。 |

### Summary

FR1.1〜FR1.7・NFR10 は規則 BR1〜BR6 で一通り覆われ、既存の C4 のインターフェース、`MethodSelector`、`DiagnosticKind` と互換のある追加にとどまっていて、実装できる状態である。ただし、`Blocks: u4` の未決事項（classpath のディレクトリ指定）が決められていないため、これを閉じることを Major として求める。残りは数え方・条件の曖昧さに関する Minor である。
