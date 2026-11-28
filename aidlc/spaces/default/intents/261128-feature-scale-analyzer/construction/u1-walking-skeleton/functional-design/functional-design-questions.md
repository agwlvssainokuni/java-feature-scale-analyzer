# Functional Design の質問 — u1-walking-skeleton（最初の細い一本）

上流の成果物：`inception/units-generation/unit-of-work.md`（U1 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`、`inception/contract-design/contract-summary.md`（C1〜C7・E1・E5）、`inception/delivery-planning/bolt-plan.md`（B1 の完了の条件）。

要件・部品・契約で決まっていることは聞き直しません。ここでは、u1 が「最小で通す」ために、要件を仕上げる後の Unit（u2〜u5）との境目で決まっていない点だけを聞きます。AST 解析ライブラリの選定は技術の選定なので、次の NFR Requirements で扱います。

## Q1. [開発] u1 で扱わない呼び出しの扱い

u1 の CallGraphBuilder は「同じモジュール内の直接の呼び出し」だけを解決します。フィクスチャにも `System.out.println` のような外部ライブラリの呼び出しや、ラムダの中の呼び出しが入りえます。u1 で解決できない呼び出しをどう扱うかを決めます（黙って捨てると、後で到達の漏れに気づけません）。

A. 未解決として記録する（理由「u1 では対応していない呼び出し」つきで CALL_UNRESOLVED の診断に入れる。到達には使わない）(Recommended：FR3.6 の「捨てずに記録する」と同じ形を最初から通せ、u3 で解決できるものを増やしたときに件数の減り方で確かめられるため)
B. 無視して何も記録しない（u3 で記録を始める）
C. 解決できない呼び出しがあれば解析を止める
X. Other (please specify)

[Answer]: A

## Q2. [開発] コメント行・空行の帰属を u1 でどこまで作るか

コメント・空行の帰属の規則（FR2.4：直後のコードに属する。後ろにコードがなければ未帰属）は u2 が仕上げる範囲です。一方、u1 の按分には UNATTRIBUTED 枠（未帰属）があり、その元になる行が必要です。

A. u1 で基本の規則を作る（メソッドの前のコメント・空行はそのメソッド、フィールドなどメソッド外のコードの前ならメソッド外、後ろにコードがなければ未帰属。境界ケースは u2）(Recommended：規則自体は単純で、u1 の時点で UNATTRIBUTED 枠まで実際の値で通せ、u2 で数え方が大きく変わらずに済むため)
B. u1 ではメソッドの範囲の外のコメント・空行をすべてメソッド外とし、ファイル末尾の行だけ未帰属にする（FR2.4 は u2 で作る）
C. u1 ではコメント・空行もすべて位置どおり（範囲の内か外か）に振り分け、未帰属は作らない
X. Other (please specify)

[Answer]: A

## Q3. [開発] u1 での入力の誤りと内部エラー

u1 の範囲では終了コードは 0（正常）と 2（総量の不整合）です。ただ、必須の引数がない、エントリポイント定義が読めないといったときにも、何かを返す必要があります。エラーの契約（C7）は u1 が持ち主です。

A. C7 の例外の種類を u1 で作り、入力の誤りは終了コード 1（何が・なぜ・どう直すかの最小の表示）、予期しないエラーは終了コード 3 にする。行番号つきの詳しい表示は u4 で仕上げる (Recommended：C7 の持ち主は u1 で、後の Unit が同じ例外の型を使えるため。0 / 2 しか返さないと、誤りのときに 0 で終わる危険がある)
B. u1 では 0 / 2 だけにし、それ以外の失敗は Java の例外のまま終わらせる（1 / 3 は u4・u5 で作る）
X. Other (please specify)

[Answer]: A

## Q4. [テスト] フィクスチャの中身

B1 の完了の条件は「1モジュール、Controller → Service の直接の呼び出し、Java 25 の構文を少し含む」フィクスチャで、EQUAL_REACH で按分して総量の整合が OK になることです。どこまでの枠を、このフィクスチャで実際に通すかを決めます。

A. 機能1つ・直接の呼び出しだけ（按分は割り切れる値だけ）
B. 機能2つが同じ Service のメソッドを共有する（分数の按分が出る）＋ どこからも呼ばれないメソッド（UNREACHED）＋ ファイル末尾のコメント（UNATTRIBUTED）。Java 25 の構文として record と `var`、switch のパターンを少し含める (Recommended：u1 で扱う枠（機能・UNREACHED・UNATTRIBUTED）と分数の按分をすべて実際の値で通せ、総量の整合のテストが意味を持つため。PLATFORM と UNPARSED は u5・u2 の範囲)
C. B に加えて、構文エラーのファイル（UNPARSED）と基盤のクラス（PLATFORM）も含める
X. Other (please specify)

[Answer]: B

## Consolidated Summary Confirmation

- Q1：u1 で解決できない呼び出し（外部ライブラリ・ラムダの中など）は、理由「u1 では対応していない呼び出し」つきで未解決（CALL_UNRESOLVED の診断）として記録し、到達には使わない
- Q2：コメント行・空行の帰属は、u1 で基本の規則（直後のコードに属する。後ろにコードがなければ未帰属）を作り、境界ケースは u2 で仕上げる
- Q3：エラーの契約（C7）の例外の種類を u1 で作り、入力の誤りは終了コード 1（最小の表示）、予期しないエラーは 3 にする。行番号つきの詳しい表示は u4
- Q4：フィクスチャは、2つの機能が同じ Service のメソッドを共有（分数の按分）＋どこからも呼ばれないメソッド（UNREACHED）＋ファイル末尾のコメント（UNATTRIBUTED）。Java 25 の構文として record・`var`・switch のパターンを含める。PLATFORM と UNPARSED は含めない

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
