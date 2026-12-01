## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-01T15:58:11Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > NFR1、FR2.3、FR2.5 | 「振る舞いを変えない」を確かめる方法が、固定した 1 つの入力（v0.1.5 のソース）を計測した出力の比較だけになっている。今回の変更で一番壊れやすいのは、picocli のオプションが指定されなかったとき（null のまま）や、エラー・空の入力のときの経路である。これらは自己計測の成功の経路では通らないおそれがある。FR2.3 と FR2.5 には、それ自体の受け入れの基準がない。 | NFR1 に、オプションを省いた起動、オプションの組み合わせ、エラー終了（終了コード、メッセージ）の比較を足す。または、既存のテストがこれらの経路を覆っていることを確かめる条件（変更前後で同じテストが通ること）を FR2.3・FR2.5 の受け入れの基準として書く。 | New |
| R-02 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > NFR5 | 「手元で足す前の 1.5 倍以内」の測り方が決まっていない（初回かキャッシュ有りか、Gradle デーモンの有無、何回の平均か）。しきい値の 1.5 倍も、ご本人の確認前の新しい数字（出どころ欄にも承認の場で確認と書いてある）。 | 測り方（例：キャッシュなしの `./gradlew check` を同じ条件で 3 回の中央値）を書き、1.5 倍で良いかを承認の場で確認する。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > FR1 の受け入れの基準、前提の 2 つ目 | NullAway が効いていることの確認が、違反を一時的に足す手作業だけである。後で設定が外れても気づけない。また JSpecify を `compileOnly` にすると `compileTestJava`（`-Werror`）の classpath に注釈の型が載るかが、「推移的に載っているかに頼らない」という前提と食い違いうる。 | 実際に NullAway が有効なことを保つ確かめ（ビルドの検査、または自動で回す小さな違反のサンプル）を入れるかを決める。`compileTestJava` と `bootJar` が `-Werror` で通ることを FR2.1 の受け入れの基準に足す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/inception/requirements-analysis/requirements.md > 範囲、FR2.3 | 注釈のない外部ライブラリ（picocli、JavaParser、Jackson など）の戻り値の扱いと、JSpecify のモードで追加される型引数の検査による違反が、件数の見込み（120〜200 件）にどう入っているか書かれていない。picocli のフィールドは反射で入るため、初期化されていないフィールドの違反の扱い（`@Nullable` か、除外の指定か）も未定。 | 前提に、これらの違反の扱いの方針（注釈のない戻り値は非 null とみなすこと、picocli のフィールドの扱い）を一行ずつ足し、計画で決めると書く。 | New |

### Summary

方針（ArchUnit の許可、`compileOnly`、`@SuppressWarnings` の原則禁止、日英の設計書、0.1.6 のリリース）は質問の回答と一致し、要件の出どころも追える。リリースを止める欠落はない。承認の前に考えたいのは、振る舞いを変えないことの確かめ方が成功の経路 1 本に偏っている点である。
