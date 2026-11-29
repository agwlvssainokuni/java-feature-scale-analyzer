# Quality Gates — Feature Scale Analyzer（fsa）

上流の成果物：`construction/build-and-test/build-and-test-summary.md`（Target Verification Matrix）・`test-results.md`、各 Unit の `code-generation/code-summary.md`、team.md の Code Style・Testing Posture・Deployment、project.md の Forbidden・Mandated、`ci-config.md`。

品質の関門は、すべて `./gradlew check` の中にあり、手元と CI で同じものが動く。関門の値は下げない（Build and Test で確かめた値のまま）。

## 1. main へのコミットの関門（`ci.yml` の `check`、3 OS）

| 関門 | 道具・タスク | 失敗する条件 | 出どころ |
|---|---|---|---|
| 整形とライセンスヘッダー | Spotless（palantir-java-format、`licenseHeader`）、buildSrc の Spotless（Kotlin のヘッダー）、フィクスチャのヘッダー | 整形の違い、ヘッダーの抜け | team.md Code Style |
| 静的解析 | Error Prone（コンパイル時） | 違反が1つでもある | team.md Code Style |
| 配布物の依存 | `checkRuntimeDependencyAllowlist` | 一覧にない依存、Apache-2.0 と互換でないライセンス | project.md Mandated、u1 |
| NOTICE | `checkNotice`（一覧から作った NOTICE とリポジトリの `NOTICE` の比べ） | 1文字でも違う | u7 NFR6.2 |
| テスト | `test`（579 件：単体・ArchUnit・結合・end-to-end・cloc との比較・小さな性能）、buildSrc の `test`（37 件） | 失敗が1つでもある | team.md Testing Posture、Build and Test |
| JAR の中身 | `bootJarTest`（8 件） | 一覧にない JAR、5つの場所以外の項目、ライセンスの本文の欠け | u7 NFR6.3・NFR6.7・NFR6.11 |
| 行カバレッジ | `jacocoTestCoverageVerification` | 80% 未満（いまは 93.02%） | team.md Testing Posture、Testing Contract |
| cloc の実物との一致 | `ClocComparisonTest`（Linux で cloc 2.12 を必ず使う） | 一致しない、Linux で cloc がない | u2 NFR2.2 |
| OS の違い | 3 OS の行列（`fail-fast: false`） | どれか1つの OS で失敗 | team.md Testing Posture |
| JAR の起動 | `java -jar … --version`・`--help` | 版が出ない、終了コードが 0 でない | u7 NFR6.6 |

- 守り方：直接 push するので、GitHub の必須の確かめにはできない。push のたびにご本人が 3 OS の結果を確かめ、失敗すれば次の作業の前に直す（team.md、memory の push の決まり）。Ruleset は強制 push と削除だけを禁じる（`ci-config.md` 2）。

## 2. リリースの関門（`release.yml`）

| 関門 | 失敗する条件 |
|---|---|
| verify | タグのコミットが `origin/main` の履歴の上にない、タグの版と `printVersion` が違う |
| check | 3 OS のどれかで `./gradlew check` か JAR の起動が失敗（1 の関門と同じ） |
| build | bootJar か `sha256sum` の失敗 |
| draft | 同じタグの Release（下書きを含む）がすでにある、`gh` の失敗 |

- `needs` でつなぐので、前の関門が通らなければ下書きは作られない。公開はご本人が下書きの JAR を確かめてから行う。

## 3. 依存の脆弱性（この段階で追加。関門ではなく知らせ）

- Dependabot alerts：`dependency-submission` のジョブが送る依存の一覧から、既知の脆弱性があれば GitHub の画面とメールで届く。ビルドは止めない（直接 push の進め方で、外の情報で main のビルドが急に止まるのを避けるため）。
- Dependabot の版の更新の pull request：週1回。取り込むときは 1 の関門がすべて通ることを条件にする。配布物に入るライブラリは、ライセンスを確かめて一覧と NOTICE を直す。
- 気づいたときにすること：重大な脆弱性の警告が配布物に入るライブラリに出たら、版を上げてパッチの版を出す（team.md の Deployment。公開済みの版は使い回さない）。

## 4. 関門の外のもの（手で行う確かめ）

- 公開 OSS での性能（10 万行で 10 分以内）・cloc の一致・通信しないこと：`construction/build-and-test/performance-test-instructions.md`・`security-test-instructions.md` の手順で、解析の中心を変えたときやリリースの前にご本人の PC で測り直す。
