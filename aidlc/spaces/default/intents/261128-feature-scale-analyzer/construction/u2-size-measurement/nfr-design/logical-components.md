# Logical Components — u2-size-measurement（規模計測①の完成）

上流の成果物：`construction/u2-size-measurement/nfr-requirements/security-requirements.md`・`tech-stack-decisions.md`、`construction/u2-size-measurement/functional-design/functional-spec.md`（WF1・WF2）、`inception/contract-design/contract-summary.md`（C2）。この Unit の NFR の設計は `security-design.md`。

この Unit は、u1 で作った2つの部品の中身を仕上げます。部品の境界・パッケージ・依存の向き（u1 の `scalability-design.md`、NFR8.1・NFR8.3）は変えません。

| 構成要素 | 中身 | 失敗したときの範囲 | NFR の設計が効くところ |
|---|---|---|---|
| `cherry.fsa.linecount`（LineClassifier） | 状態機械、改行と BOM、UTF-8 の置き換え | 1つのファイル（ENCODING_INVALID を残して続ける）、不変条件の破れは実行全体（終了コード 3） | `security-design.md` 1・2 |
| `cherry.fsa.structure`（StructureAnalyzer） | 2段の処理（型の一覧と印 → ファイルごとの計測）、構文解析の専用スレッド、シグネチャの一意化 | 1つのファイル（UNPARSED）、不変条件の破れは実行全体 | `security-design.md` 1・2 |
| 構文解析の専用スレッド | スタック 64 MB の1本のスレッド。StructureAnalyzer の中だけで使い、外に見せない | 1つのファイル（StackOverflowError で UNPARSED） | `security-design.md` 1 |
| テストの資源 `src/test/resources/cloc/` | 保存した cloc の結果と既知の違い | テストの失敗 | `security-design.md` 3 |
| CI（Linux のジョブ） | cloc を入れて実物と比べる | テストの失敗 | `security-design.md` 3（CI の変更は u2 の Code Generation で行う） |

## 共有するもの

- LineClassifier が作る本文（BOM を除き、置き換えた文字列）を StructureAnalyzer がそのまま使う（`entities.md` の FileLineProfile.decodedText）。行番号のずれを防ぐため、構文解析のためにファイルを読み直さない。
- 構文木（ParsedSources）は CallGraphBuilder（u3）にも渡す（C2）。
