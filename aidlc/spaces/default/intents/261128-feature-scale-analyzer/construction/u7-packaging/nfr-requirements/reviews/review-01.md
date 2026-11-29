## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T03:42:02Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.3 | NFR6.3 は jar の中の `META-INF/LICENSE*`・`META-INF/NOTICE*` を写すと書くが、この名前の指定だと大文字小文字の違うファイルを拾えない。Gradle のキャッシュにある `spring-core-7.0.8.jar` の中身は小文字の `META-INF/license.txt` と `META-INF/notice.txt` で、`LICENSE*` には一致しない。Spring Framework は同梱依存の中心（spring-core・beans・context・aop・expression）で、その NOTICE は Apache-2.0 の 4 条 (d) の告知にあたる。要件の目的（NOTICE を落とさない）が、書かれた指定のままでは満たされない。一方、`jakarta.annotation-api` は `LICENSE.md`・`NOTICE.md`、`checker-qual` は `LICENSE.txt`、`jackson-core` は `FastDoubleParser-LICENSE` など、名前の形もばらばらである。 | 拾う名前を大文字小文字を区別しない指定にし、`.txt`・`.md`・拡張子なしと `*-LICENSE` の形も拾うと明記する。さらに、許可した一覧の各依存について、jar に入っているライセンスと NOTICE のファイル名を確かめて写した結果が空でないことを、Apache-2.0 の依存で NOTICE を持つものについて検査する要件を足す（写し漏れで失敗させる）。Windows と macOS は大文字小文字を区別しないファイルシステムなので、書き出し先の名前の衝突の扱いも決める。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.2・NFR6.7 | 実行可能 JAR の根には、`BOOT-INF/lib` の外に `org/springframework/boot/loader/**` のクラスが入っている（手元の `build/libs/feature-scale-analyzer-0.1.0-SNAPSHOT.jar` で `jar`・`launch`・`net`・`nio`・`zip` などの 100 クラス弱を確認）。これは同梱して再配布するコードだが、`gradle/runtime-dependency-allowlist.csv` に行がなく、NFR6.2 の NOTICE の一覧（一覧の行から作る）にも、NFR6.7 の一致の確認（`BOOT-INF/lib` だけを比べる）にも現れない。project.md の Mandated（同梱するライブラリは採用前にライセンスを確認する）と、NFR6.1・NFR6.3 の告知の漏れなしという目的から外れる。 | Spring Boot の loader を同梱物として扱うと決める。許可した一覧に `org.springframework.boot:spring-boot-loader` の行（版・Apache-2.0・確認日）を足すか、一覧とは別の「JAR の根に入る同梱物」の欄を設け、NOTICE の一覧とその jar の LICENSE・NOTICE の写しの対象に含める。NFR6.7 の確認も、`BOOT-INF/lib` だけでなく JAR の根に入るクラスの出どころ（loader だけであること）を含める。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.2・NFR6.8、tech-stack-decisions.md > リリース | 決めていない点が 2 つあり、そのままでは 3 OS で通らないか、取り違えを防げない。(1) NOTICE を「リポジトリの `NOTICE` と食い違えば `./gradlew check` を失敗させる」としているが、生成する NOTICE の改行・文字コード・並び順を決めていない。Windows の CI で OS 既定の改行（CRLF）で書けば、リポジトリの `NOTICE`（`.gitattributes` で LF 固定、制約 C-07）と食い違って check が失敗する。(2) リリースのワークフローが「3 OS で check を通す」ことは決めているが、どの OS のジョブで配布する JAR と SHA-256 を作るかを決めていない。3 つの OS が別々の JAR を作ると、どれを添付するかで中身（NOTICE の改行・順序・日時）が変わりうる。また、タグが `main` 上のコミットを指すことを確かめる要件がなく、team.md の Deployment（`main` 上の、3 OS の CI を通ったコミットにタグを付ける）を満たさない枝のタグでも下書きが作られる。 | (1) NOTICE とライセンス本文の出力を、UTF-8・LF・依存を `group:artifact` の順に並べる、と決めて要件に書き、3 OS で同じ出力になることを確かめる条件にする。(2) JAR と SHA-256 を作るジョブを 1 つの OS（例：Linux）に決め、ほかの OS は check だけにする。JAR の中の日時は固定する（再現できるビルド）か、固定しないなら理由を書く。タグのコミットが `origin/main` の履歴にあることをワークフローで確かめ、違えば失敗させる要件を NFR6.8 に足す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.4 | ライセンス本文の出どころが決まっていない。Apache-2.0 はリポジトリの `LICENSE` があるが、EPL-2.0 と MIT の本文をどこに置いてタスクが読むか（リポジトリの資源か、jar からか）が書かれていない。MIT の jar に LICENSE がない場合（`slf4j-api`・`jul-to-slf4j` など）に使う「pom の著作者」は、pom の `<organization>` か `<developers>` かも決まっておらず、著作権の表示の欄が空になりうる。 | 本文の置き場所（例：`src/main/licenses/` の EPL-2.0・MIT）と、著作権の表示の取り方（pom の `<organization><name>`、なければ `<developers>`、それもなければ検査を失敗させる）を要件に書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.9 | 権限を分ける（下書きを作るジョブだけ `contents: write`）としているが、`contents: write` のジョブで setup-gradle のキャッシュを使うか、そのジョブが何を取得して実行するかを決めていない。書き込み権限のジョブでキャッシュを読むと、キャッシュ汚染の経路になる。CI の `ci.yml` は 3 OS で同じ手順を使うため、リリースでも同じ手順を写すとそうなりやすい。 | 書き込み権限のジョブは、ビルド済みの JAR と SHA-256 を受け取って `gh release create --draft` を実行するだけにし、Gradle・キャッシュ・ソースの実行を持たない、と要件に書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-requirements/security-requirements.md > NFR6.6 | 「3 OS の CI で JAR を作って `--version` と `--help` を動かす」と確かめ方を書くが、現在の `.github/workflows/ci.yml` にはその手順がなく、tech-stack-decisions.md の「決定」にも `ci.yml` の変更が現れない。`--version` の版の出どころ（`ToolVersion` が JAR の `Implementation-Version` を読むのか）も要件にない。`version` が `0.1.0-SNAPSHOT` から `0.1.0` に変わる前提を確かめる条件が宙に浮く。 | `ci.yml`（または check に含めるテスト）に JAR の起動確認を足すことを決定の表に書き、`--version` の値が `build.gradle.kts` の `version` と一致する確かめ方を要件に書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor-traceability --stage nfr-requirements | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | 上流 ID（NFR6）の対応は取れている。ただし traceability.json の upstream_ids は NFR6 だけで、本文が根拠にする NFR5・NFR7 は含まれない（機械の検査は通るため、指摘にはしない）。 |
| jar の中身の確認（`spring-core-7.0.8.jar`、`jakarta.annotation-api-3.0.0.jar` ほか）と、`build/libs` の JAR の根の一覧 | spring-core は `META-INF/license.txt`・`notice.txt`（小文字）、loader の `org/springframework/boot/loader/**` が JAR の根にある | 1 つ目と 2 つ目の Major の根拠。 |

### Summary

ライセンスの選び方（EPL-2.0・MIT・二重ライセンスの Apache-2.0 側）の方針と、タグから下書きまでのリリースの流れは筋が通っている。ただし NOTICE の写しの指定は大文字小文字の違いで Spring の告知を落とし、JAR の根に入る Spring Boot loader が一覧と確認の外にあり、NOTICE の改行・JAR を作る OS・タグの出どころが未決のため、実装者が推測せずに作れる状態ではない。
