# Functional Design の質問 — u4-inputs（入力の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U4 の範囲：FR1.1〜FR1.7・NFR10）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（ProjectScanner・DefinitionLoader・Cli）、`inception/contract-design/contract-summary.md`（C4、E1〜E4、C7）。u1 で作った最小版（`ProjectScanner` は対象ルートを1つのモジュールとして列挙、`DefinitionLoader` は YAML のエントリポイント定義だけ）を土台に仕上げます。

要件と契約で決まっていること（定義ファイルと設定ファイルの項目、引数 > 設定ファイル > 既定値、終了コード 1、シグネチャの正規形、既定で外す `build/`・`target/`・`src/test`）は聞き直しません。要件だけでは決められない点を聞きます。

## Q1. [開発] モジュールの検出のしかた（FR1.1）

Maven の `pom.xml` と Gradle の `settings.gradle(.kts)` からサブモジュールを見つける方法です。どちらもツールの実行時にネットワークへ接続しないことが前提です（project.md の Forbidden）。

A. ファイルを読むだけで検出する（Maven も Gradle も実行しない）。Maven は `<modules>` を入れ子までたどる（XML は外部の実体を読まない安全な設定で読む）。Gradle は `include(...)` / `include '...'` に書かれた文字列の値だけを拾い、`projectDir` の付け替えや、変数・ループで作る指定は拾えないので、その旨を警告して、見つかったものだけで続ける (Recommended：Maven や Gradle を動かすと依存の取得で通信が起き、対象のビルドの中のコードも実行されてしまうため。多くのリポジトリは文字列の指定で足りる)
B. Maven と Gradle を実際に動かしてモジュールの一覧を出させる（正確だが、通信とコードの実行が起きる）
C. A に加えて、拾えなかったときのために、モジュールの一覧を設定ファイルで明示するよう求める（明示がなければ入力の誤り）
X. Other (please specify)

[Answer]: A

## Q2. [開発] モジュールの名前（`--module` / `--exclude-module` での指定と、出力での表示）

A. 対象ルートからのモジュールのディレクトリの相対パス（`/` 区切り。例：`services/order`）を名前にする。ルート直下が1つのモジュールのときは `.` (Recommended：Maven と Gradle で同じ形になり、OS の違いもなく、ディレクトリを見ればすぐ分かるため)
B. ビルドの道具の名前（Maven は `artifactId`、Gradle は `:services:order` の形）
C. A と B のどちらで指定してもよい（出力は A）
X. Other (please specify)

[Answer]: A

## Q3. [開発] テストコードとみなす場所（FR1.5）

FR1.5 は「テストコード（`src/test` 配下など）は既定で外す」としています。

A. 各モジュールの `src/test` に加えて、`src/` の直下で名前が `test` で始まるか `Test` で終わるディレクトリ（`src/testFixtures`、`src/integrationTest` など）をテストコードとする (Recommended：Gradle でよく使う統合テストやテスト用の共通部品も既定で外れ、`--include-tests` で一緒に含められるため)
B. 各モジュールの `src/test` だけ
C. B を既定にし、テストコードとみなすディレクトリのパターンを設定ファイルで足せるようにする
X. Other (please specify)

[Answer]: A

## Q4. [開発] 1つのクラス・メソッドに複数の基盤コード定義が当てはまるとき（FR1.3）

FR1.3 の受け入れ基準は「どの指定で当てはまったかがレポートの基盤枠の節に出る」としています。

A. 定義ファイルに書かれた順で最初に当てはまった指定だけを記録する（PLATFORM 枠に入ることは同じ） (Recommended：1つの対象が1つの指定に結びつき、レポートの基盤枠の節の行数の合計が基盤枠の合計と一致して読みやすいため)
B. 当てはまったすべての指定を記録する（レポートでは指定ごとの合計が重なりうる）
C. 粒度の細かいもの（メソッド > クラス > ファイル）を優先して1つだけ記録する
X. Other (please specify)

[Answer]: A

## Q5. [開発] 基盤コード定義のクラスのアノテーションの指定（`class: { annotation: ... }`）

A. クラスに直接付いたアノテーションを FQCN に解決して比べる（import から解決。u2 の型の情報を使う）。メタアノテーション（アノテーションに付いたアノテーション）はたどらない (Recommended：指定したものだけが当てはまり、利用者が結果を予想しやすいため。たどりたいときは、そのアノテーションも並べて書ける)
B. 解析対象のソースの中のメタアノテーションも推移的にたどる（u2 の Spring の印と同じ）
C. アノテーションの単純名（`Configuration`）でも当てはまる
X. Other (please specify)

[Answer]: A

## Q6. [開発] 入力の誤りの報告のしかた（FR1.6）

定義ファイル・設定ファイルに複数の誤りがあるときの扱いです。

A. 1つのファイルの中の誤りは、見つかったものを最大 20 件まとめて表示し（それぞれにファイル・行・項目・理由・直し方）、終了コード 1 で終わる (Recommended：直しては実行し直す回数が減るため。件数に上限を設けて表示があふれないようにする)
B. 最初の誤り1つだけを表示して終わる（u1 と同じ）
C. すべての誤りを件数の上限なしで表示する
X. Other (please specify)

[Answer]: A

## Q7. [開発] 依存 JAR の場所（`--classpath` と設定の `classpath`）にディレクトリを指定できるか

契約の未決事項（contract-summary.md の E1）で、u4 で決めることになっていました。レビューの指摘で追加した質問です。

A. JAR のファイルとディレクトリの両方を指定できる。ディレクトリは、その直下の `*.jar` をすべて読む（下のディレクトリはたどらない。名前の辞書順）。存在しないパス、JAR でないファイルは入力の誤り (Recommended：Maven の `dependency:copy-dependencies` や Gradle のタスクで JAR を1つのディレクトリに集めて渡すのが普通で、何十個もの JAR を並べて書かずに済むため。たどらないので、思わぬ JAR を読む心配もない)
B. JAR のファイルだけを指定できる（ディレクトリは入力の誤り）
C. A に加えて、ディレクトリの下も入れ子にたどる
X. Other (please specify)

[Answer]: A
