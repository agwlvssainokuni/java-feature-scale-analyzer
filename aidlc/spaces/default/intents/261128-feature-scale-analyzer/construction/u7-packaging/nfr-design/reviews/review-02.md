## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T03:50:30Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 3 リリースのワークフロー（draft ジョブ。「ソースをチェックアウトせず…`gh release create` を動かすだけ」） | draft ジョブはチェックアウトしないため、作業ディレクトリに git のリポジトリがない。`gh` はリポジトリを git の remote から決めるので、`GH_REPO`（または `--repo`）を渡さなければ `gh release create` は「git のリポジトリではない」で失敗する。設計の環境変数は `GH_TOKEN` だけで、`GH_REPO` がない。実装者は動かして初めて気づく | draft ジョブの `env` に `GH_REPO: ${{ github.repository }}`（または `--repo`）を明記する。`--verify-tag` はこの指定でも使えることを書く | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 3 verify の確かめ（`gh release view "$GITHUB_REF_NAME"` が見つかれば失敗） | NFR6.10 は「同じタグの下書きが既にあれば失敗」を求めているが、下書きの Release はタグを作らず、タグ名で引く API（`releases/tags/{tag}`）は公開済みしか返さない。`gh release view <tag>` が下書きを見つける保証がなく、`contents: read` の権限で見えるかも確かめていない。また「見つかれば失敗」だけでは、通信やエラーで `gh` が失敗した場合と「見つからない」を区別できず、確かめが黙って通る。下書きは同じ tag_name で複数作れるため、見逃すと重複した下書きができる | 下書きも数える方法（例：`gh release list --json tagName,isDraft` を最後まで読み、`tagName` が一致するものがあれば失敗）に決める。`gh` 自身のエラー（終了コードが「見つからない」以外）は失敗にする。`GH_TOKEN` の渡し方と、`contents: read` で下書きが見えるかを書く | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 2 版（`v=$(./gradlew -q printVersion)`、Windows は `shell: bash`） | Windows のジョブで `printVersion` が標準出力に出す行は、Gradle の出力が OS の改行（CRLF）のため `r` で終わる。bash の `$(...)` は `n` だけを落とすので `$v` が `0.1.0r` になり、`feature-scale-analyzer-$v.jar` が見つからず、`--version` の出力との比較も合わない。3 つの OS で通ることが要件（NFR6.6、制約 C-07）なのに、Windows だけ失敗する設計になっている | `v` を取るときに `r` を除く（`tr -d 'r'`）と書くか、`printVersion` が版を `build/printVersion.txt` に LF で書き、それを読む形にする。同じ取り方を release.yml の verify にも使う | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 `verifyBootJarContents`（テストとして）と要件の「依存の一覧の行を1つ変えたテストで失敗することを確かめる」（nfr-requirements/security-requirements.md NFR6.2・NFR6.5・NFR6.11） | `generateNotice` の失敗条件（一覧にない依存・許可しないライセンス・spring-boot-loader の版の食い違い）は、`build.gradle.kts` に直に書いたタスクでは単体で試せない。設計には、ロジックをどこに置くか（`buildSrc`／TestKit など）、テストが別の一覧を渡す方法（一覧のパスを入力にする）、`verifyBootJarContents` が JUnit のテストとして `bootJar` の出力の場所を受け取る方法（`test` が `bootJar` に依存するか）が書かれていない。`test` が `bootJar`→`generateNotice` に依存すると、一覧がずれたときに全部のテストが動かなくなり、JaCoCo の 80% の下限にも影響する | タスクの実装を試せる場所に置く方針（例：ロジックを `buildSrc` のクラスにして JUnit で直接試す）と、入力の一覧のパスをタスクの入力として外から渡せること、JAR の中身の確認を `test` とは別の `Test` タスク（`check` に含める）にして `bootJar` への依存を持たせることを書く | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 3 verify（`git fetch origin main` の後 `merge-base --is-ancestor`） | チェックアウトの深さ（`fetch-depth`）が書かれていない。既定の浅い取得だと、履歴の取り方によって `merge-base` の結果が不安定になりうる | verify のチェックアウトを `fetch-depth: 0` にする、または `git fetch --unshallow origin main` と書く | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 `collectThirdPartyLicenses`（「ファイルの名前に `license` か `notice` を…含む項目」） | 比べる対象が「ファイル名」か「パス全体」か、ディレクトリの項目・`.class`・マルチリリースの `META-INF/versions/**` を除くかが決まっていない。パス全体なら `META-INF/licenses/` 配下の中身や `META-INF/versions/…/…License….class` まで写り、名前だけなら `META-INF/licenses/<dir>/foo.txt` が落ちる。実装者によって JAR の中身が変わり、NFR6.7 の確認と食い違いうる | 「ファイル名（最後の要素）が一致し、ディレクトリでなく、`.class` と `META-INF/versions/` を除く」など、一致の規則を1つに決める。`META-INF/licenses/` 配下の扱いも書く | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 `generateNotice`（pom の `<url>`・`<scm>`・`<organization>`・`<developers>`） | 各依存の pom を自分の pom だけで読むのか、親の pom（`<parent>`）をたどった実効の pom で読むのかが決まっていない。slf4j などは `<organization>`・`<developers>`・`<url>` を親から受けることが多く、読み方で MIT の著作権の表示が変わる。spring-boot-loader の取得の仕方（別の設定で解決するか、版の出どころ）も書かれておらず、`activateDependencyLocking` の対象外になる | pom は親をたどるか否かを決め、MIT の 3 つの依存（checker-qual・jul-to-slf4j・slf4j-api）で期待する出力の例を示す。spring-boot-loader は `libs.versions.toml` の `spring-boot` の版で解決すると書く | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 `verifyBootJarContents`（`BOOT-INF/lib` が一覧と一致）と `generateNotice`（許可した一覧） | NFR6.11 は spring-boot-loader の行を許可した一覧に足すと決めている。しかしそのコードは JAR の根（`org/springframework/boot/loader/**`）に入り、`BOOT-INF/lib` には入らない。現在の `gradle/runtime-dependency-allowlist.csv` にはこの行がまだない。設計は「`BOOT-INF/lib` が一覧と一致」とだけ書くので、行を足した後は一覧にあって `BOOT-INF/lib` にない行（loader）で一致の確認が失敗する。実装者が迷う。 | 一致の確認を「一覧から spring-boot-loader の行を除いたものと `BOOT-INF/lib` が一致し、loader は JAR の根の `org/springframework/boot/loader/` の存在で確かめる」と書く。あわせて、一覧に loader の行を足すことを実装の作業として明記する。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 の試せる作り（`test` に `dependsOn(tasks.bootJar)`） | `test` 全体が `bootJar`、さらに `generateNotice` に依存するので、一覧と解決結果がずれると JUnit の全テストが動かなくなる（失敗の原因が NOTICE だと分かりにくい）。また日々の `./gradlew test` が毎回 JAR を作るため遅くなる。`BootJarContentsTest` だけが JAR を必要とする。 | `BootJarContentsTest` だけを専用の `Test` タスク（`check` に含める。`bootJar` に依存し `systemProperty` を渡す）に分け、通常の `test` からは外すか、現在の作りを選ぶ理由と JaCoCo の 80% の計測への影響を一行で書く。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 の試せる作り（`buildSrc/src/main/kotlin/`・`buildSrc/src/test/kotlin/`） | `buildSrc` は新しい構成で、Kotlin のプラグインと JUnit の版の取り方が書かれていない。ルートの依存のロック（`activateDependencyLocking`）・Version Catalog・Spotless の `licenseHeader` が `buildSrc` にも及ぶのか決まっていない。team.md の Code Style（Version Catalog にまとめる、すべてのソースにライセンスヘッダー）と食い違いうる。 | `buildSrc` の依存の版の置き場（Version Catalog を `buildSrc/settings.gradle.kts` から読む、または固定の版を直書きし理由を書く）と、Spotless のヘッダーの対象に `buildSrc` の `.kt` を含めるかを一行で決める。 | New |

> R-01 Reviewer note: 3 の draft ジョブに `GH_REPO: ${{ github.repository }}` が明記された（security-design.md 49 行）。チェックアウトなしでも `gh release create --verify-tag` が動く。

> R-02 Reviewer note: `gh release view` をやめ、`gh api --paginate "repos/$GH_REPO/releases" --jq '.[].tag_name'` で下書きを含む一覧を取り、完全一致で失敗する設計になった（50 行）。`contents: write` のトークンで下書きが見えること、`-e` と `pipefail` で `gh` の失敗が黙って通らないことも書かれている。

> R-03 Reviewer note: 2 の版の取得と 3 の verify の両方に `tr -d 'r'` が入った（31 行・48 行）。

> R-04 Reviewer note: 「試せる作り」の節が加わった。ロジックを `buildSrc` の純粋な Kotlin 関数に置き、`buildSrc/src/test` の JUnit で試す。`BootJarContentsTest` は `systemProperty("fsa.bootJar", ...)` で JAR のパスを受け取り、`test` が `bootJar` に依存する。実装者が推測せずに作れる。残る小さな懸念は New findings に書いた。

> R-05 Reviewer note: verify のチェックアウトが `fetch-depth: 0` になった（48 行）。

> R-06 Reviewer note: 告知のファイルの一致の規則が 1 つに決まった（18 行：ディレクトリ除外、`META-INF/` 始まり、`META-INF/versions/` と `.class` を除く、最後の要素の小文字に `license` か `notice` を含む）。

> R-07 Reviewer note: pom は自身の pom だけを読み、親はたどらないと決まった（17 行）。spring-boot-loader は専用の設定 `bootLoader` で、Spring Boot と同じ版で解決する（16 行）。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability (nfr-design, u7-packaging) | PASS：gaps・orphans・missing_from_table・invalid_entries・invalid_targets すべて空、findings_count 0 | 要件 NFR6.1〜NFR6.11 と設計の対応に抜けも余りもない。 |

### Summary

前回の Major 4 件と Minor 3 件はすべて設計に反映され、実装者が推測せずに作れる水準になった。残るのは spring-boot-loader の行と `BOOT-INF/lib` の一致の確認のずれ、`test` と `bootJar` の結びつき、`buildSrc` の依存の置き場という Minor 3 件で、READY を妨げない。
