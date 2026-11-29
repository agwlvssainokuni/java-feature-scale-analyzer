## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T03:44:42Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.3 | NFR6.3 は jar の中の `META-INF/LICENSE*`・`META-INF/NOTICE*` を写すと書くが、この名前の指定だと大文字小文字の違うファイルを拾えない。Gradle のキャッシュにある `spring-core-7.0.8.jar` の中身は小文字の `META-INF/license.txt` と `META-INF/notice.txt` で、`LICENSE*` には一致しない。Spring Framework は同梱依存の中心（spring-core・beans・context・aop・expression）で、その NOTICE は Apache-2.0 の 4 条 (d) の告知にあたる。要件の目的（NOTICE を落とさない）が、書かれた指定のままでは満たされない。一方、`jakarta.annotation-api` は `LICENSE.md`・`NOTICE.md`、`checker-qual` は `LICENSE.txt`、`jackson-core` は `FastDoubleParser-LICENSE` など、名前の形もばらばらである。 | 拾う名前を大文字小文字を区別しない指定にし、`.txt`・`.md`・拡張子なしと `*-LICENSE` の形も拾うと明記する。さらに、許可した一覧の各依存について、jar に入っているライセンスと NOTICE のファイル名を確かめて写した結果が空でないことを、Apache-2.0 の依存で NOTICE を持つものについて検査する要件を足す（写し漏れで失敗させる）。Windows と macOS は大文字小文字を区別しないファイルシステムなので、書き出し先の名前の衝突の扱いも決める。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.2・NFR6.7 | 実行可能 JAR の根には、`BOOT-INF/lib` の外に `org/springframework/boot/loader/**` のクラスが入っている（手元の `build/libs/feature-scale-analyzer-0.1.0-SNAPSHOT.jar` で `jar`・`launch`・`net`・`nio`・`zip` などの 100 クラス弱を確認）。これは同梱して再配布するコードだが、`gradle/runtime-dependency-allowlist.csv` に行がなく、NFR6.2 の NOTICE の一覧（一覧の行から作る）にも、NFR6.7 の一致の確認（`BOOT-INF/lib` だけを比べる）にも現れない。project.md の Mandated（同梱するライブラリは採用前にライセンスを確認する）と、NFR6.1・NFR6.3 の告知の漏れなしという目的から外れる。 | Spring Boot の loader を同梱物として扱うと決める。許可した一覧に `org.springframework.boot:spring-boot-loader` の行（版・Apache-2.0・確認日）を足すか、一覧とは別の「JAR の根に入る同梱物」の欄を設け、NOTICE の一覧とその jar の LICENSE・NOTICE の写しの対象に含める。NFR6.7 の確認も、`BOOT-INF/lib` だけでなく JAR の根に入るクラスの出どころ（loader だけであること）を含める。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.2・NFR6.8、tech-stack-decisions.md > リリース | 決めていない点が 2 つあり、そのままでは 3 OS で通らないか、取り違えを防げない。(1) NOTICE を「リポジトリの `NOTICE` と食い違えば `./gradlew check` を失敗させる」としているが、生成する NOTICE の改行・文字コード・並び順を決めていない。Windows の CI で OS 既定の改行（CRLF）で書けば、リポジトリの `NOTICE`（`.gitattributes` で LF 固定、制約 C-07）と食い違って check が失敗する。(2) リリースのワークフローが「3 OS で check を通す」ことは決めているが、どの OS のジョブで配布する JAR と SHA-256 を作るかを決めていない。3 つの OS が別々の JAR を作ると、どれを添付するかで中身（NOTICE の改行・順序・日時）が変わりうる。また、タグが `main` 上のコミットを指すことを確かめる要件がなく、team.md の Deployment（`main` 上の、3 OS の CI を通ったコミットにタグを付ける）を満たさない枝のタグでも下書きが作られる。 | (1) NOTICE とライセンス本文の出力を、UTF-8・LF・依存を `group:artifact` の順に並べる、と決めて要件に書き、3 OS で同じ出力になることを確かめる条件にする。(2) JAR と SHA-256 を作るジョブを 1 つの OS（例：Linux）に決め、ほかの OS は check だけにする。JAR の中の日時は固定する（再現できるビルド）か、固定しないなら理由を書く。タグのコミットが `origin/main` の履歴にあることをワークフローで確かめ、違えば失敗させる要件を NFR6.8 に足す。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.4 | ライセンス本文の出どころが決まっていない。Apache-2.0 はリポジトリの `LICENSE` があるが、EPL-2.0 と MIT の本文をどこに置いてタスクが読むか（リポジトリの資源か、jar からか）が書かれていない。MIT の jar に LICENSE がない場合（`slf4j-api`・`jul-to-slf4j` など）に使う「pom の著作者」は、pom の `<organization>` か `<developers>` かも決まっておらず、著作権の表示の欄が空になりうる。 | 本文の置き場所（例：`src/main/licenses/` の EPL-2.0・MIT）と、著作権の表示の取り方（pom の `<organization><name>`、なければ `<developers>`、それもなければ検査を失敗させる）を要件に書く。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.9 | 権限を分ける（下書きを作るジョブだけ `contents: write`）としているが、`contents: write` のジョブで setup-gradle のキャッシュを使うか、そのジョブが何を取得して実行するかを決めていない。書き込み権限のジョブでキャッシュを読むと、キャッシュ汚染の経路になる。CI の `ci.yml` は 3 OS で同じ手順を使うため、リリースでも同じ手順を写すとそうなりやすい。 | 書き込み権限のジョブは、ビルド済みの JAR と SHA-256 を受け取って `gh release create --draft` を実行するだけにし、Gradle・キャッシュ・ソースの実行を持たない、と要件に書く。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.6 | 「3 OS の CI で JAR を作って `--version` と `--help` を動かす」と確かめ方を書くが、現在の `.github/workflows/ci.yml` にはその手順がなく、tech-stack-decisions.md の「決定」にも `ci.yml` の変更が現れない。`--version` の版の出どころ（`ToolVersion` が JAR の `Implementation-Version` を読むのか）も要件にない。`version` が `0.1.0-SNAPSHOT` から `0.1.0` に変わる前提を確かめる条件が宙に浮く。 | `ci.yml`（または check に含めるテスト）に JAR の起動確認を足すことを決定の表に書き、`--version` の値が `build.gradle.kts` の `version` と一致する確かめ方を要件に書く。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.7 | JAR に入ってよい項目を `BOOT-INF/classes`・`BOOT-INF/lib`・`org/springframework/boot/loader/**`・`META-INF/` の 4 つに限っているが、手元の `build/libs/feature-scale-analyzer-0.1.0-SNAPSHOT.jar` には `BOOT-INF/classpath.idx` と `BOOT-INF/layers.idx` もある。書かれたとおりに「4 つの外の項目がないこと」を確かめるテストを作ると、正しい JAR で失敗する。 | 許可する項目に `BOOT-INF/classpath.idx` と `BOOT-INF/layers.idx` を足す（またはこの 2 つを例外として明記する）。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.11・NFR6.3 | `spring-boot-loader` は `runtimeClasspath` に解決されない（bootJar が別の設定から写す）。一覧に行を足すだけでは、その jar を NOTICE の作成と NFR6.3 の写しの対象としてどう取得するかが決まっていない。一覧の確認（`checkRuntimeDependencyAllowlist`）は一覧にあって使っていない行を警告にとどめるため、行の版が実際の loader と食い違っても検知されない。 | loader の jar の取得元（例：`bootLoader` の設定の解決結果）と、一覧の行の版が bootJar に入る loader と一致することの確認を要件に書く。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.4 | MIT の依存で、jar に LICENSE がなく、pom にも `<developers>`・`<organization>` の名前がない場合の扱いが書かれていない（著作権の表示が空になりうる）。2 つのうちどちらを先に使うかも決まっていない。 | 先に見る順序を決め、どちらにも名前がなければ NOTICE のタスクを失敗させる、と書く。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/tech-stack-decisions.md > 決定 | 決定の表に、NFR6.6 が求める `ci.yml` の起動確認の手順、`printVersion` のタスク、NFR6.11 の loader の行が現れず、security-requirements.md と食い違って読める。 | 該当の行（`ci.yml` の変更、`printVersion`、loader の一覧への追加）を決定の表に足す。 | New |

> R-01 Reviewer note: NFR6.3 は `META-INF/` の下で、名前に `license` か `notice` を大文字小文字を区別せず含むものをすべて写す指定になった。`license.txt`・`notice.md`・`FastDoubleParser-LICENSE` の形も拾える。確かめ方に spring-core の `notice.txt` が入っていることがある（`gradle/runtime-dependency-allowlist.csv` では spring-core は 7.1.0 で、行がある）。どれも見つからない依存は NOTICE に書く規則もある。

> R-02 Reviewer note: NFR6.11 が `org/springframework/boot/loader/**` を同梱物と決め、許可した一覧に行を足して NOTICE に載せる。NFR6.7 の確認の対象にも入った。手元の JAR では loader が 117 項目あり、指摘は事実だった。なお実装の細かい点は下の新しい指摘（Minor）にまとめた。

> R-03 Reviewer note: NFR6.2 が UTF-8（BOM なし）・LF・`group:artifact` の辞書順を決め、リポジトリの `NOTICE`（`eol=lf`）とバイト列で比べる。NFR6.8 が JAR と SHA-256 を作る OS を `ubuntu-24.04` の 1 ジョブに決め、タグのコミットが `origin/main` の履歴にあることを `git merge-base --is-ancestor` で確かめる。

> R-04 Reviewer note: NFR6.4 が本文の置き場所（`gradle/licenses/`）を決め、MIT の著作権の表示の取り方（jar の LICENSE、なければ pom の `<developers>` か `<organization>`）を書いた。pom にも名前がなかった場合の扱いだけが残る（下の新しい指摘）。

> R-05 Reviewer note: NFR6.9 が、書き込み権限のジョブは前のジョブの成果物を受け取って `gh release create --draft` を動かすだけで、ビルド・Gradle・キャッシュを使わないと明記した。

> R-06 Reviewer note: NFR6.6 が `ci.yml` の各 OS のジョブに `--version`・`--help` の起動確認を足すこと、`./gradlew -q printVersion` との一致を確かめることを決めた。現在の `ci.yml` にはまだ手順がないが、これは Code Generation で作るものとして要件に書かれている。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 追跡の漏れ・孤立なし。 |

### Summary

前回の 3 件の Major（ライセンスと NOTICE の拾い方、loader の同梱、NOTICE の出力形式とリリースの OS・タグの確認）はすべて要件に反映され、解消した。残るのは、JAR の許可項目の一覧の抜け（`classpath.idx`・`layers.idx`）や loader の jar の取得元などの Minor だけで、実装を妨げる Critical・Major はないため READY とする。
