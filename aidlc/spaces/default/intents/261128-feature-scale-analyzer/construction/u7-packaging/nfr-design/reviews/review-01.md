## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-11-29T03:47:14Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 3 リリースのワークフロー（draft ジョブ。「ソースをチェックアウトせず…`gh release create` を動かすだけ」） | draft ジョブはチェックアウトしないため、作業ディレクトリに git のリポジトリがない。`gh` はリポジトリを git の remote から決めるので、`GH_REPO`（または `--repo`）を渡さなければ `gh release create` は「git のリポジトリではない」で失敗する。設計の環境変数は `GH_TOKEN` だけで、`GH_REPO` がない。実装者は動かして初めて気づく | draft ジョブの `env` に `GH_REPO: ${{ github.repository }}`（または `--repo`）を明記する。`--verify-tag` はこの指定でも使えることを書く | New |
| R-02 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 3 verify の確かめ（`gh release view "$GITHUB_REF_NAME"` が見つかれば失敗） | NFR6.10 は「同じタグの下書きが既にあれば失敗」を求めているが、下書きの Release はタグを作らず、タグ名で引く API（`releases/tags/{tag}`）は公開済みしか返さない。`gh release view <tag>` が下書きを見つける保証がなく、`contents: read` の権限で見えるかも確かめていない。また「見つかれば失敗」だけでは、通信やエラーで `gh` が失敗した場合と「見つからない」を区別できず、確かめが黙って通る。下書きは同じ tag_name で複数作れるため、見逃すと重複した下書きができる | 下書きも数える方法（例：`gh release list --json tagName,isDraft` を最後まで読み、`tagName` が一致するものがあれば失敗）に決める。`gh` 自身のエラー（終了コードが「見つからない」以外）は失敗にする。`GH_TOKEN` の渡し方と、`contents: read` で下書きが見えるかを書く | New |
| R-03 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 2 版（`v=$(./gradlew -q printVersion)`、Windows は `shell: bash`） | Windows のジョブで `printVersion` が標準出力に出す行は、Gradle の出力が OS の改行（CRLF）のため `r` で終わる。bash の `$(...)` は `n` だけを落とすので `$v` が `0.1.0r` になり、`feature-scale-analyzer-$v.jar` が見つからず、`--version` の出力との比較も合わない。3 つの OS で通ることが要件（NFR6.6、制約 C-07）なのに、Windows だけ失敗する設計になっている | `v` を取るときに `r` を除く（`tr -d 'r'`）と書くか、`printVersion` が版を `build/printVersion.txt` に LF で書き、それを読む形にする。同じ取り方を release.yml の verify にも使う | New |
| R-04 | Major | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 `verifyBootJarContents`（テストとして）と要件の「依存の一覧の行を1つ変えたテストで失敗することを確かめる」（nfr-requirements/security-requirements.md NFR6.2・NFR6.5・NFR6.11） | `generateNotice` の失敗条件（一覧にない依存・許可しないライセンス・spring-boot-loader の版の食い違い）は、`build.gradle.kts` に直に書いたタスクでは単体で試せない。設計には、ロジックをどこに置くか（`buildSrc`／TestKit など）、テストが別の一覧を渡す方法（一覧のパスを入力にする）、`verifyBootJarContents` が JUnit のテストとして `bootJar` の出力の場所を受け取る方法（`test` が `bootJar` に依存するか）が書かれていない。`test` が `bootJar`→`generateNotice` に依存すると、一覧がずれたときに全部のテストが動かなくなり、JaCoCo の 80% の下限にも影響する | タスクの実装を試せる場所に置く方針（例：ロジックを `buildSrc` のクラスにして JUnit で直接試す）と、入力の一覧のパスをタスクの入力として外から渡せること、JAR の中身の確認を `test` とは別の `Test` タスク（`check` に含める）にして `bootJar` への依存を持たせることを書く | New |
| R-05 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 3 verify（`git fetch origin main` の後 `merge-base --is-ancestor`） | チェックアウトの深さ（`fetch-depth`）が書かれていない。既定の浅い取得だと、履歴の取り方によって `merge-base` の結果が不安定になりうる | verify のチェックアウトを `fetch-depth: 0` にする、または `git fetch --unshallow origin main` と書く | New |
| R-06 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 `collectThirdPartyLicenses`（「ファイルの名前に `license` か `notice` を…含む項目」） | 比べる対象が「ファイル名」か「パス全体」か、ディレクトリの項目・`.class`・マルチリリースの `META-INF/versions/**` を除くかが決まっていない。パス全体なら `META-INF/licenses/` 配下の中身や `META-INF/versions/…/…License….class` まで写り、名前だけなら `META-INF/licenses/<dir>/foo.txt` が落ちる。実装者によって JAR の中身が変わり、NFR6.7 の確認と食い違いうる | 「ファイル名（最後の要素）が一致し、ディレクトリでなく、`.class` と `META-INF/versions/` を除く」など、一致の規則を1つに決める。`META-INF/licenses/` 配下の扱いも書く | New |
| R-07 | Minor | aidlc/spaces/default/intents/261128-feature-scale-analyzer/construction/u7-packaging/nfr-design/security-design.md > 1 `generateNotice`（pom の `<url>`・`<scm>`・`<organization>`・`<developers>`） | 各依存の pom を自分の pom だけで読むのか、親の pom（`<parent>`）をたどった実効の pom で読むのかが決まっていない。slf4j などは `<organization>`・`<developers>`・`<url>` を親から受けることが多く、読み方で MIT の著作権の表示が変わる。spring-boot-loader の取得の仕方（別の設定で解決するか、版の出どころ）も書かれておらず、`activateDependencyLocking` の対象外になる | pom は親をたどるか否かを決め、MIT の 3 つの依存（checker-qual・jul-to-slf4j・slf4j-api）で期待する出力の例を示す。spring-boot-loader は `libs.versions.toml` の `spring-boot` の版で解決すると書く | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor-traceability --stage nfr-design | `{"pass":true,"gaps":[],"orphans":[],"missing_from_table":[],"missing_from_upstream_ids":[],"invalid_entries":[],"invalid_targets":[],"findings_count":0}` | NFR6.1〜NFR6.11 の対応は揃っている。ただしこの結果は、上の 4 つの実装上の穴（draft ジョブの `GH_REPO`、下書きの重複の確かめ、Windows の改行、タスクの試し方）を見つけるものではない |

### Summary

要件との対応は揃っているが、実装すると動かなくなる所が 4 つある（チェックアウトなしの draft ジョブの `gh`、下書きを見つけられない重複の確かめ、Windows での版の取り方、生成タスクの失敗を試す方法）。いずれも設計に 1〜2 行足せば直る。
