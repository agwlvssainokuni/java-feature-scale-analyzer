## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-01T16:00:35Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > NFR1、FR2.3、FR2.5 | 「振る舞いを変えない」を確かめる方法が、固定した 1 つの入力（v0.1.5 のソース）を計測した出力の比較だけになっている。今回の変更で一番壊れやすいのは、picocli のオプションが指定されなかったとき（null のまま）や、エラー・空の入力のときの経路である。これらは自己計測の成功の経路では通らないおそれがある。FR2.3 と FR2.5 には、それ自体の受け入れの基準がない。 | NFR1 に、オプションを省いた起動、オプションの組み合わせ、エラー終了（終了コード、メッセージ）の比較を足す。または、既存のテストがこれらの経路を覆っていることを確かめる条件（変更前後で同じテストが通ること）を FR2.3・FR2.5 の受け入れの基準として書く。 | Resolved (reviewer) |
| R-02 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > NFR5 | 「手元で足す前の 1.5 倍以内」の測り方が決まっていない（初回かキャッシュ有りか、Gradle デーモンの有無、何回の平均か）。しきい値の 1.5 倍も、ご本人の確認前の新しい数字（出どころ欄にも承認の場で確認と書いてある）。 | 測り方（例：キャッシュなしの `./gradlew check` を同じ条件で 3 回の中央値）を書き、1.5 倍で良いかを承認の場で確認する。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > FR1 の受け入れの基準、前提の 2 つ目 | NullAway が効いていることの確認が、違反を一時的に足す手作業だけである。後で設定が外れても気づけない。また JSpecify を `compileOnly` にすると `compileTestJava`（`-Werror`）の classpath に注釈の型が載るかが、「推移的に載っているかに頼らない」という前提と食い違いうる。 | 実際に NullAway が有効なことを保つ確かめ（ビルドの検査、または自動で回す小さな違反のサンプル）を入れるかを決める。`compileTestJava` と `bootJar` が `-Werror` で通ることを FR2.1 の受け入れの基準に足す。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > 範囲、FR2.3 | 注釈のない外部ライブラリ（picocli、JavaParser、Jackson など）の戻り値の扱いと、JSpecify のモードで追加される型引数の検査による違反が、件数の見込み（120〜200 件）にどう入っているか書かれていない。picocli のフィールドは反射で入るため、初期化されていないフィールドの違反の扱い（`@Nullable` か、除外の指定か）も未定。 | 前提に、これらの違反の扱いの方針（注釈のない戻り値は非 null とみなすこと、picocli のフィールドの扱い）を一行ずつ足し、計画で決めると書く。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > FR1.2 | 「重さを ERROR にする」は「重大度を ERROR にする」の誤記と読める。ほかの要件は誤読の余地がないので、ここだけ曖昧である。 | 「重大度を ERROR にする」に直す。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > FR5.3 | 自己計測のサンプルを 0.1.6 で計測し直すことに、通ったかどうかを確かめる基準がない。 | 受け入れの基準を一行足す（例：NFR1 の一致の確認と同じ入力で、`samples/self-analysis/` の差分が版と開始時刻だけであること）。 | New |

> R-01 Reviewer note: FR2 の受け入れの基準に、オプション省略・組み合わせ・エラー終了・空の入力を扱う既存のテストが変更後も変えずに通ることが入った。計画で覆う経路を一覧にし、足りなければ変更の前にテストを足すことも書かれた。NFR1 にも同じ内容が反映されている。

> R-02 Reviewer note: NFR5 に測り方（デーモンを温める、各 3 回、中央値、キャッシュなし）が入った。しきい値 1.5 倍の出どころも記録されている。

> R-03 Reviewer note: FR1.6 で NullAway が有効であることを `./gradlew check` で保つ確かめが要件になった。`compileTestJava`・`bootJar` が `-Werror` で通ることも FR2 の受け入れの基準に入った。

> R-04 Reviewer note: 注釈のない外部ライブラリの扱い、picocli のフィールドの扱い、型引数の検査の分が件数の見込みに含まれていないことが、前提として書かれ、計画で決めるとされた。

### Summary

前回の 4 件の指摘はすべて要件に反映されており、受け入れの基準も検査できる形になっている。新しい指摘は軽微な表現と基準の抜けだけで、エンジニアリングは質問に戻らずに計画へ進める。
