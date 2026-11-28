# External Dependency Map — 機能別コード規模計測ツール（Feature Scale Analyzer）

上流の成果物：`inception/units-generation/unit-of-work.md`、`inception/contract-design/contract-summary.md`、`inception/requirements-analysis/requirements.md`。Bolt の順番は `bolt-plan.md`。

**Bolt** は、作業の一部を1回作り切り、動くものができるまでの区切りです。

このツールはローカルで完結し、実行時に外部のサービスへ接続しません（NFR5）。そのため外部への依存は少なく、作るときに必要なものだけです。

| 依存するもの | 持ち主 | かかる時間 | 止める Bolt | 遅れたときの手当て |
|---|---|---|---|---|
| AST 解析ライブラリの選定（Java 25 の構文への対応とライセンスの確認） | AI の開発者（選定）とご本人（承認） | 短い（B1 の設計の中で行う） | B1 | 第一候補（JavaParser）が Java 25 を読めなければ、代替（Spoon など）を試す。どちらも難しければ、読めない構文のファイルを解析不可として扱う方針（FR2.6）で先に進む |
| GitHub のリポジトリと GitHub Actions | ご本人（リポジトリはすでにある。Q4） | なし | B1（CI） | CI が使えない間は、ローカルの `./gradlew check` で確かめ、CI が使えるようになったら 3 OS で確かめ直す |
| Java 25 の開発環境と Gradle | ご本人の PC、GitHub Actions のランナー | 短い | B1 | Gradle の toolchain で Java 25 を取得する |
| cloc（比較のため。テスト時だけ使う） | 外部の公開ツール | 短い | B2 | cloc が入っていない環境では、cloc の結果を事前に保存したファイルと比べる |
| 検証用の公開 Spring Boot マルチモジュール OSS（約10万行） | 外部の公開リポジトリ | 中くらい（選定） | Build and Test | 見つからなければ、規模の近い OSS を組み合わせて約10万行にする |
| 同梱するライブラリ（JSON / YAML / CSV の読み書き、CLI 引数の処理など） | 各ライブラリの公開元 | 短い | B1〜B7 | 採用前に Apache License 2.0 との互換を確かめる（project.md の Mandated）。合わなければ別のライブラリにする |

外部のチームへの引き渡しや、承認を待つ期間はありません。
