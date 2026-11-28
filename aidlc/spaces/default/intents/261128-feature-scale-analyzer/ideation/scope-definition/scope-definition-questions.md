# Scope Definition — 質問

前提とする上流の成果物：`ideation/intent-capture/intent-statement.md`、`ideation/feasibility/feasibility-assessment.md`、`ideation/feasibility/constraint-register.md`。期限がないこと（feasibility Q7）は確認済みのため、ここでは聞きません。

各質問の (Recommended) は AI の推奨と、その理由です。

## Q1. [プロダクトオーナー] 初版で使える状態にする最小の範囲

初版で「使える」と言うには、どこまでそろっている必要がありますか？

A. ①規模計測・②到達解析・③按分と、jsonl / json・csv・md の全出力形式をそろえる (Recommended：成功基準の「総量の整合」「差異の理由を追える」には3段階すべてが要り、出力形式の追加は共通の内部データからの変換で小さいため)
B. ①②③はそろえるが、出力は jsonl と md だけにし、csv は後回しにする
C. まず①（規模計測）だけを先に出し、②③は次の版にする
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q2. [プロダクトオーナー] 初版で用意する按分の方式

仕様書には按分の例として「到達した機能の数で均等に割る（EQUAL_REACH）」と「静的な呼び出し回数の比で割る（CALL_COUNT）」があります。初版ではどれを用意しますか？

A. EQUAL_REACH と CALL_COUNT の2つ (Recommended：仕様書の例の2つで、方式を切り替えられる設計を初版で確かめられるため)
B. EQUAL_REACH だけ（切り替えの仕組みだけ用意する）
C. 上の2つに加えて、別の方式も初版に入れる
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q3. [プロダクトオーナー] 定義ファイルの形式

機能エントリポイント定義と基盤コード定義は、どの形式で書けるようにしますか？

A. どちらも JSON と YAML の両方で書ける。基盤コード定義は CSV でも書ける (Recommended：仕様書に挙がった形式で、同じ読み込みの仕組みで対応でき負担が小さいため)
B. どちらも YAML だけ
C. どちらも JSON だけ
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q4. [プロダクトオーナー] エントリポイントの自動抽出

機能エントリポイントは定義ファイルで指定します（仕様書）。それに加えて、Controller などのアノテーションから候補を自動で拾う機能は要りますか？

A. 初版では要らない。定義ファイルだけを使う (Recommended：機能とエントリポイントの対応は人が決めるもので、初版の範囲を絞れるため)
B. 候補を自動で拾い、定義ファイルのひな形として出力する機能を初版に入れる
C. 定義ファイルがない場合は、自動で拾った候補をそのまま使う
D. Not yet defined
X. Other (please specify)

[Answer]: B

## Q5. [プロダクトオーナー] テストコードの扱い

解析対象のテストコード（`src/test` 配下など）は、規模の集計でどう扱いますか？

A. 既定では集計から外し、オプションで含められるようにする (Recommended：機能の規模を本体のコードで比べるのが一般的で、テスト量の見積りに使いたいときだけ含められるため)
B. 常に含める
C. 本体とは別の枠として集計する
D. Not yet defined
X. Other (please specify)

[Answer]: A

## Q6. [デリバリー] 作る順番の方針

初版の中で、何から作っていきますか？

A. リスクの高いもの（Java 25 の解析、呼び出しの到達解析）から先に作る
B. 小さなサンプルで①→②→③が通しで動く最小の流れを先に作り、そのあと各段階を深める (Recommended：成功基準の「総量の整合」を早い段階から通しで確かめられ、リスクの高い解析も最初の流れの中で触れるため)
C. 部品どうしの依存順（①を完成させてから②、②を完成させてから③）
D. Not yet defined
X. Other (please specify)

[Answer]: B

## Consolidated Summary Confirmation

- 初版の範囲：①規模計測・②到達解析・③按分と、jsonl / json・csv・md の全出力形式をそろえる（Q1）
- 按分方式：EQUAL_REACH と CALL_COUNT の2つ（Q2）
- 定義ファイルの形式：機能エントリポイント定義・基盤コード定義とも JSON と YAML。基盤コード定義は CSV でも書ける（Q3）
- エントリポイントの自動抽出：アノテーションから候補を自動で拾い、定義ファイルのひな形として出力する機能を初版に入れる（Q4）
- テストコード：既定では集計から外し、オプションで含められる（Q5）
- 作る順番：小さなサンプルで①→②→③が通しで動く最小の流れを先に作り、そのあと各段階を深める（Q6）

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
