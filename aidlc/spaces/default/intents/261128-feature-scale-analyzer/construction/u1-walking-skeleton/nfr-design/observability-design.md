# Observability Design — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-requirements/observability-requirements.md`（NFR5.8〜NFR5.11）・`security-requirements.md`（NFR5.4）・`tech-stack-decisions.md`（Logback）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`（WF1 の進み具合と要約）、`inception/contract-design/contract-summary.md`（C7 の Diagnostic、E1 の stdout / stderr）。回答は `nfr-design-questions.md`（Q2）。

監視・警報・ダッシュボード・SLO・分散トレースは、常駐しない CLI のためありません。利用者が「何が起きたか」を追えるよう、3つの経路を分けて設計します。

## 1. 3つの経路

| 経路 | 出し先 | いつ | 中身 | 作る部品 |
|---|---|---|---|---|
| 進み具合と要約 | 標準出力 | 常に | ①②③を1段階1行、最後に要約（整合の OK / NG、未解決の件数、解析不可の件数、出力先） | Cli（文言は Messages） |
| エラーの説明 | 標準エラー | 失敗したとき | 何が・なぜ・どう直すか（入力の誤り）、原因の1行（内部エラー） | Cli（文言は Messages） |
| 詳しいログ | 標準エラー | `--verbose` のときだけ（Q2） | 各段階の件数、診断の内容、記号リンクを辿らなかった件、内部エラーのスタックトレース | 各部品が SLF4J で書き、Logback が出す |

標準出力は `--verbose` の有無にかかわらず同じ形です。進み具合と要約は **ログの仕組みを通さず** に、Cli が直接書きます。ログの設定を変えても、利用者向けの表示が変わらないようにするためです。

## 2. ログの設定

- 出力先（appender）は標準エラーへの1つだけ。ファイルや遠隔への出力先は作りません（NFR5.4、`security-design.md`）。
- 既定の水準は、すべて「出さない」。`--verbose` のときは、`cherry.fsa` を DEBUG、それ以外を WARN にします。
- 水準の切り替えは、picocli が `--verbose` を読んだ直後に、Spring Boot のログの仕組み（`LoggingSystem`）で行います。起動のログが出る前に既定を「出さない」にしておくため、既定の水準は設定ファイル（`application.properties` 相当）にも書きます。
- 詳しいログの文は英語の内部の説明とします（C7 の Diagnostic の message と同じ考え方）。利用者向けの表示だけを Messages で日本語にします。

## 3. 診断（NFR5.9）

- 各部品は、続けられる問題を Diagnostic として結果に入れて返します（BR11.2）。
- Cli はすべての部品の診断を集め、種類ごとの件数を要約に出します。`--verbose` のときは、1件ずつ詳しいログにも出します。
- 中間データ（`intermediate/diagnostics.jsonl`）への書き出しは u5 です。

## 4. 確かめ方

| 要件 | テスト |
|---|---|
| NFR5.8 | end-to-end のテストで、標準出力が進み具合3行＋要約と一致する |
| NFR5.9 | 未解決の呼び出しを含むフィクスチャで、要約の件数が診断の数と一致する |
| NFR5.10 | `--verbose` の有無で、標準出力が同じで、標準エラーにだけ詳しいログが出る。ファイルができない |
| NFR5.11 | 入力の誤りで説明が標準エラーに出る。内部エラーでスタックトレースは `--verbose` のときだけ出る |
| NFR5.4 | NFR5.10 と同じテスト |
