# Observability Requirements — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/requirements-analysis/requirements.md`（FR5.6 ターミナル表示、NFR5、NFR9）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`（WF1 の進み具合と要約）・`rules.md`（BR10.2・BR11.2）、`inception/contract-design/contract-summary.md`（C7 の Diagnostic、E1 の stdout / stderr）。回答は `nfr-requirements-questions.md`（Q5〜Q7）。

このツールは常駐するサービスではないため、監視・警報・ダッシュボード・SLO はありません。「何が起きたかを利用者が追える」ことを、ターミナルの表示・診断・詳しいログで満たします。どれもローカルの外へは出しません（NFR5）。

| ID | 要件 | 確かめ方 | 合否の基準 |
|---|---|---|---|
| NFR5.8 | 進み具合（①②③を1段階1行）と要約（整合の OK / NG、未解決の呼び出しの件数、解析不可のファイルの件数、出力先）を標準出力に出す（BR10.2） | end-to-end のテスト | 決まった4行（＋要約）が日本語で出る |
| NFR5.9 | 続けられる問題（解析不可・未解決・見つからない起点）は診断（Diagnostic）として集め、要約に件数を出す（BR11.2）。中間データへの書き出しは u5 | 未解決の呼び出しを含むフィクスチャのテスト | 要約の件数が診断の数と一致する |
| NFR5.10 | `--verbose` を付けたときだけ、詳しいログ（各段階の処理の件数、診断の内容など）をターミナルに出す。ログはファイルに書かない（Q7） | `--verbose` の有無で出力を比べるテスト | 付けたときだけ詳しいログが出て、ファイルはできない |
| NFR5.11 | エラーは標準エラーに、何が・なぜ・どう直すかを日本語で出す。予期しない内部エラーのときも、原因の1行を出す（BR11.1・BR10.3） | 入力の誤りと内部エラーのテスト | 標準エラーに説明が出て、スタックトレースは `--verbose` のときだけ出る |

`--verbose` は E1 にないオプションです。u1 で `analyze` に足し、E1 への追加（互換のある変更）として u5 がほかのサブコマンドにもそろえます。
