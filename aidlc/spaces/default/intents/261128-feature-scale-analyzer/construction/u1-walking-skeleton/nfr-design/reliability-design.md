# Reliability Design — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-requirements/reliability-requirements.md`（NFR7.1〜NFR7.9）・`tech-stack-decisions.md`、`construction/u1-walking-skeleton/functional-design/functional-spec.md`（WF2〜WF4）、`inception/contract-design/contract-summary.md`（C7 エラーの契約、E1 の終了コード）。回答は `nfr-design-questions.md`。

常駐しないツールなので、再試行・遮断器・待機系の切り替えはありません。外部の呼び出しがないためです。ここでは、失敗を正しく伝えることと、数字の正しさをテストで守ることを設計します。

## 1. 終了コードの流れ（NFR7.6）

```text
main → SpringApplication.run
  ApplicationRunner.run(args)
    exitCode = picocli.execute(args)      // 0 / 1 / 2 / 3 を返す。例外を外へ出さない
    ExitCodeHolder に exitCode を入れる
main ← System.exit(SpringApplication.exit(context))   // ExitCodeGenerator が ExitCodeHolder を返す
```

- picocli の例外の扱いを差し替え、FsaInputException は 1、それ以外の例外は FsaInternalException として 3 にします。総量の不整合は、出力を書いた後にコマンドが 2 を返します。
- `ApplicationRunner` から例外を外へ出しません。外へ出すと、Spring Boot が起動の失敗としてスタックトレースを表示し、終了コードも変わるためです（NFR7.5）。
- Spring Boot の起動そのものが失敗した場合（設定の誤りなど、ツールの不具合）は、終了コード 3 になるよう `main` で捕まえます。

## 2. 引数と Spring の設定を分ける（NFR7.4）

- `SpringApplication` に、コマンドの引数を設定値として読ませない指定をします。引数は `ApplicationRunner` が受け取った生の並びを、そのまま picocli に渡します。
- 確かめ方：`--spring.main.banner-mode=console` のような引数を渡したとき、Spring の動きが変わらず、picocli が知らないオプションとして入力の誤り（1）にすることをテストします。

## 3. 表示を汚さない（NFR7.5）

- 起動のロゴを出さない。起動時のログ（Spring Boot の起動の情報）を出さない。ログの既定の水準は「出さない」で、`--verbose` のときだけ標準エラーに出します（`observability-design.md`）。
- end-to-end のテストで、標準出力が「進み具合3行＋要約の行」だけであることを、行ごとに比べて確かめます。レビューで指摘された行数の書き方の食い違い（NFR5.4 の「3行＋要約」と NFR5.8 の「4行（＋要約）」）は、**進み具合3行（①②③）＋要約** が正しい形とします。

## 4. 壊れた入力への強さ（NFR7.7・NFR7.8）

- 1つのファイルの構文解析の失敗は、そのファイルを UNPARSED にして続けます（BR4.6）。JavaParser の解析の失敗は、例外でも結果の問題の一覧でも、同じ扱いにします。
- 入力の検証（引数・定義・対象ルート）をすべて終えてから実行ディレクトリを作ります（WF1 の手順 4）。誤りで終わったときに、何も残しません。

## 5. 数字の正しさをテストで守る（NFR7.1・NFR7.2・NFR7.3・NFR7.9）

| 何を | どう |
|---|---|
| 按分と総量の整合のテストを先に書く（NFR7.1） | Code Generation の計画で、按分の部品のテストのステップを実装のステップの前に置き、別々にコミットする（テストが失敗することを確かめてからコミット） |
| カバレッジ（NFR7.2） | JaCoCo の確認を `check` に入れ、行 80% 未満で失敗させる |
| 3 OS（NFR7.3） | GitHub Actions の行列（macOS・Windows・Linux）で `./gradlew check` を実行する |
| 再現性（NFR7.9） | 出力を書く部品は、時刻と乱数（runId）を外から渡す作りにし、テストでは固定の値を渡す。同じフィクスチャで2回実行して、実行ID の行以外が一致することを確かめる（レビューで指摘された runId のテストの差し替えへの手当て） |

## 要件との対応

| 要件 | 設計 |
|---|---|
| NFR7.1 | 5 |
| NFR7.2 | 5 |
| NFR7.3 | 5 |
| NFR7.4 | 2 |
| NFR7.5 | 3 |
| NFR7.6 | 1 |
| NFR7.7 | 4 |
| NFR7.8 | 4 |
| NFR7.9 | 5 |
