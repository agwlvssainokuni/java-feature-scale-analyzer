# Tech Stack Decisions — u2-size-measurement（規模計測①の完成）

上流の成果物：`construction/u2-size-measurement/functional-design/functional-spec.md`・`rules.md`、`inception/requirements-analysis/requirements.md`、`inception/contract-design/contract-summary.md`。ツール全体の技術の選定は `construction/u1-walking-skeleton/nfr-requirements/tech-stack-decisions.md` で決めたとおりです。

この Unit で新しく同梱するライブラリはありません。

| 用途 | 使うもの | 理由 |
|---|---|---|
| 構文解析（Java 25） | JavaParser（u1 で採用済み。言語の水準 JAVA_25） | BR2・BR6 のメソッドの範囲と型の情報。u1 の Step 3 で Java 25 の構文を読めることを確かめ済み |
| 型の名前の解決 | 自分で書く（BR6.2 の順） | 依存 JAR なしで決まる範囲だけを解決する。JavaParser の symbol solver は u3 で採否を決める（同梱するライブラリが増えるため、そのときにライセンスと許可した一覧を確かめる） |
| 文字コード | Java の標準ライブラリの UTF-8 のデコーダ（不正なバイトを置き換える設定） | BR1.6。追加の依存が要らない |
| cloc の比較 | cloc（テストのときだけ、手元にあれば。配布物に含めない） | NFR2.2。保存した結果との比較は追加の道具なしで行う |

## 決めごと

| ID | 決めごと | 理由 |
|---|---|---|
| NFR4.3 | 計測の部品は、ファイルの中身をバイト列で受け取り（C2 の classify）、OS の既定の文字コードを使わない | 3 OS で同じ結果にするため（NFR4.2） |
| NFR9.5 | 構文解析は1ファイルずつ行い、そのファイルで起きた例外とエラー（スタックの溢れを含む）は、そのファイルの UNPARSED として扱う。内部の不変条件の破れ（BR1.5・BR2.5）は内部エラー（終了コード 3）のまま | 壊れた入力は続けられる問題、ツールの不具合は止める問題として分ける（C7） |
