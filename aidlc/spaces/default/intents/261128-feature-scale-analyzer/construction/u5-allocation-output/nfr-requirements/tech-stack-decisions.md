# Tech Stack Decisions — u5-allocation-output（按分と出力③の完成）

上流の成果物：`construction/u5-allocation-output/functional-design/functional-spec.md`・`rules.md`、`inception/requirements-analysis/requirements.md`（NFR1・NFR3・NFR6）、`inception/contract-design/contract-summary.md`（C5・E5・E6）。u1〜u4 の技術の決定はそのままです。

## 決定

| 対象 | 決定 | 理由 | 採らなかった案 |
|---|---|---|---|
| 分数（BR4.1、NFR1.5） | u1 の `cherry.fsa.core.Fraction`（BigInteger）。合計は分母ごとにまとめてから足す | 正確な値が要る（FR4.6）。分母ごとのまとめで計算量を抑える | double（誤差で整合が崩れる） |
| csv（BR8.2） | `jackson-dataformat-csv`（u4 で導入済み）の書き出し。引用は RFC 4180、改行は LF | 引用を部品に任せる | 文字列をつなぐ |
| json・jsonl（BR7.2・BR8.1） | Jackson 3 の `JsonGenerator` で1行ずつ流して書く（大きな明細でもメモリに全体を持たない）。読むときも `JsonParser` で1行ずつ（NFR10.9） | 大きな中間データでも扱える | 全体を木にしてから書く・読む |
| md（BR8.3） | 自前の書き出し（StringBuilder）。値は逃がしと DisplayText | 形が単純で、依存を増やさない | Markdown のライブラリ（依存が増える） |
| digest（BR6.2） | JDK の `MessageDigest`（SHA-256）と Jackson の並べ替えの設定 | 依存を増やさない | — |

## 依存の変更

- なし（配布物に含める依存は増えない）。
