# Reliability Requirements — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/requirements-analysis/requirements.md`（NFR7 品質、NFR9 壊れた入力への強さ、FR4.6・FR7.2）、`construction/u1-walking-skeleton/functional-design/functional-spec.md`（WF2〜WF4）・`rules.md`（BR8.5・BR10.3・BR11.1・BR11.2）、`inception/contract-design/contract-summary.md`（C7 エラーの契約）。回答は `nfr-requirements-questions.md`。

このツールは常駐しないため、稼働率や復旧の目標はありません。「信頼できる」とは、数字が正しく、失敗したときに正しく伝わることです。u1 が持つ品質の要件（NFR7）を、ここで具体にします。

| ID | 要件 | 確かめ方 | 合否の基準 |
|---|---|---|---|
| NFR7.1 | 按分の規則（BR8.1〜BR8.4）と総量の整合（BR8.5）のテストを、実装より先に書く | テストを書いた時点で失敗することを確かめてから実装する（team.md の Testing Posture）。コミットの順番で追える | 按分の部品の実装のコミットより前に、そのテストのコミットがある |
| NFR7.2 | JaCoCo の行カバレッジが 80% 以上で、下回れば `./gradlew check` が失敗する | ビルドの設定 | 80% 未満で check が失敗する |
| NFR7.3 | GitHub Actions で macOS・Windows・Linux の `./gradlew check` が通る | CI | 3 OS すべてで成功 |
| NFR7.4 | コマンドの引数を Spring の設定値として読ませない | 引数に Spring の設定名と同じ形の値を渡すテスト | ツールの動きが変わらない |
| NFR7.5 | 既定の実行では、標準出力は進み具合3行と要約だけ、標準エラーはエラーの説明だけを出す（Spring Boot のロゴ・起動ログ・スタックトレースを出さない） | end-to-end のテストで標準出力と標準エラーを比べる | 決まった行だけが出る |
| NFR7.6 | 終了コードは、正常 0・入力の誤り 1・総量の不整合 2・予期しない内部エラー 3 のとおりに返る | end-to-end のテストで4つの場合を起こす（2 は按分の結果を細工する。3 は内部の部品に例外を起こさせる） | 4つとも期待どおり |
| NFR7.7 | 1つのファイルが構文解析できなくても、ほかのファイルの解析は続け、その件を診断に記録する（BR4.6・BR11.2） | 構文エラーのファイルを1つ含むテスト（フィクスチャとは別） | 終了コード 0、そのファイルの行は UNPARSED、ほかのファイルの結果は変わらない |
| NFR7.8 | 入力の誤りのときは、実行ディレクトリを作らない（WF2） | 必須の引数を欠いたテスト | 出力先に何もできない |
| NFR7.9 | 同じ入力なら、実行ID以外は同じ report.md になる（並び順は BR8.7） | 同じフィクスチャで2回実行して比べるテスト | 実行ID・日時の行以外が一致する |

NFR7.7 は NFR9（u2 が仕上げる）の、NFR7.9 は NFR3（u5 が仕上げる）の、u1 の範囲での先取りです。
