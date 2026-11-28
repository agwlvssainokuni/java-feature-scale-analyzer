## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-28T18:41:42Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-requirements/security-requirements.md > NFR4.1 | 「対象ルートの外を指すとき（`../` など）は辿らない」は、パスの文字の並びだけで見る書き方に読める。対象ルートの中にある記号リンクが外のディレクトリを指す場合や、`<module>` / `include` に絶対パス（`/etc`、`C:x`）を書いた場合を、どう防ぐかが決まっていない。解析対象は他人のリポジトリで、pom.xml は信頼できない入力なので、対象外のディレクトリの pom.xml や settings.gradle を読んで、モジュールとして扱ってしまうおそれがある。 | 外へ出ないことの判定を、実パス（記号リンクを解決した後のパス）が対象ルートの下にあるかで行うと定める。絶対パスと Windows のドライブ指定も入力の外として扱う。記号リンクで外を指すモジュールと絶対パスのモジュールのフィクスチャを、確かめ方に足す。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-requirements/security-requirements.md > 4. 誤りの表示 NFR10.7 | 制御文字の見える化と 200 文字での切り詰めが、「入力の誤りの表示」だけに限られている。BR1.2 の MODULE_NOT_FOUND や BR3.3 の ENTRYPOINT_NOT_FOUND といった警告も、信頼できない pom.xml・定義の値やディレクトリ名を、標準エラー出力と各形式のレポート（md・csv・json）へそのまま入れる。ターミナルのエスケープシーケンスの混入や、csv の先頭が `=` の値による式の実行を、警告の経路では防げない。 | NFR10.7 の対象を、入力の誤りに加えて、信頼できない入力から取った値を含むすべての診断（警告と INFO）と、レポートに出る値へ広げる。出力の形式ごとのエスケープ（csv の式の先頭の無害化を含む）を要件にして、警告の値に制御文字を含むフィクスチャのテストを足す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-requirements/security-requirements.md > NFR10.3、tech-stack-decisions.md > 位置つきの読み込み | 10 MB の上限をどこで効かせるかが書かれていない。ファイルの大きさの情報だけで見ると、特殊ファイル（`/dev/zero` や名前つきパイプ）は 0 と返り、上限をすり抜ける。また YAML の読み込みの部品は、既定で入力の文字数の上限を持つことがあり（3 MB など）、10 MB 以内のファイルが入力の誤りでない別の誤りで落ちるおそれがある。いずれも、使う版の Jackson 3 の YAML で確かめた記録がない。 | 読み込みの途中で打ち切る（上限を超えたら止める）やり方を要件にする。10 MB ちょうどに近い正常なファイルが読めるテストを足し、使う部品の既定の上限を確かめて、必要なら設定で 10 MB に合わせる。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-requirements/security-requirements.md > NFR10.4 | `SUPPORT_DTD = false` にしても、実装によっては `<!DOCTYPE>` が黙って読み飛ばされる。そのとき「`<!DOCTYPE>` を含む pom.xml は入力の誤り」を満たすには、DTD の事象を自分で見つける処理が要るが、その作り方が決まっていない。また `ACCESS_EXTERNAL_DTD` などの JDK の制限の指定と、実体の展開の上限が防御の二重化として書かれていない。 | DOCTYPE の検出の方法（DTD の事象を見て誤りにする）を要件に書く。JDK の外部アクセスの制限（ACCESS_EXTERNAL_DTD・ACCESS_EXTERNAL_SCHEMA）も併せて指定し、確かめ方のテストで、外部の実体と DOCTYPE の両方で参照先が読まれないことを確かめる。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-requirements/security-requirements.md > NFR10.2 | YAML の複数の文書（`---` で区切られた 2 つめ以降）、マージキー（`<<`）、文字列でないキーが、入力の誤りか許すかを決めていない。字句の読み込みで先頭の文書だけを読むと、後ろの文書が黙って無視され、書いた定義が効いていないことに利用者が気づけない。 | 2 つめ以降の文書・マージキー・文字列でないキーを入力の誤りにする（または許す範囲を明記する）。それぞれを含むファイルのテストを確かめ方に足す。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-requirements/security-requirements.md > NFR4.3 | 「依存 JAR のディレクトリは…記号リンクで対象の外へ辿らない」の「対象」が定まっていない。依存 JAR のディレクトリは利用者が指定する場所で、解析対象のリポジトリの外にあるのがふつうなので、この文は文字どおりには実行できない。JAR のファイルそのものが記号リンクの場合の扱いも不明。 | 守る境界を「指定されたディレクトリの外」などと言い換え、記号リンクの JAR とディレクトリを辿るか辿らないかを決めて、確かめ方に書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u4-inputs/nfr-requirements/security-requirements.md > NFR5.2、tech-stack-decisions.md > 依存の変更 | 追加する `jackson-dataformat-csv` の許可の一覧への書き方（`networkCapable` は `no`、`checkedAt`）と、その推移的な依存が既存の一覧（jackson-core・jackson-databind）に収まることが、要件として書かれていない。現行の `gradle/runtime-dependency-allowlist.csv` にはまだこの行がなく、`checkRuntimeDependencyAllowlist` は足し忘れで失敗する。 | 一覧に足す行の内容（`tools.jackson.dataformat:jackson-dataformat-csv`、Apache-2.0、`no`）と、推移的な依存が増えないことの確認を、依存の変更の節に書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-requirements | PASS（gaps・orphans・invalid すべて 0） | NFR4 と NFR10 は NFRx.y に展開され、対応が取れている。NFR5・NFR6 は要件の ID として使われているが traceability の対象外で、検査では問題にならない。 |

### Summary

入力を信頼できないものとして扱う方針と、XXE・任意の型の生成・コードの実行・ネットワークへの接続の防ぎ方は、確かめ方つきで実装できる水準にそろっている。残る穴は、記号リンクと絶対パスによる対象外の読み取り、および警告の経路での制御文字の混入の 2 点（Major）で、Major は 2 件のため READY とするが、実装前に NFR4.1 と NFR10.7 を直すことを勧める。
