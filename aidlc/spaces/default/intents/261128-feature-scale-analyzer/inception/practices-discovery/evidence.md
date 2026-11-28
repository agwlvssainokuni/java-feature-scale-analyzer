# Evidence — Practices Discovery

この段階の担当（pipeline-deploy）が一人でまとめました（今回のスコープでは協力エージェントは使いません）。新規リポジトリのため、既存のコードや CI の設定から読み取れる習慣はなく、下書きの提案をインタビュー（Q1〜Q12）でご本人に確認して確定しました。

## 調べたもの

| 対象 | 分かったこと |
|------|------|
| リポジトリの中身（ルート直下） | `LICENSE`（Apache License 2.0 の本文）、`.gitignore`（AI-DLC の管理ブロックのみ）、`.idea/`（IDE の設定）、`.claude/`、`aidlc/` だけ。ソースコード、`build.gradle.kts`、Gradle Wrapper、CI の設定（`.github/workflows/` など）、フォーマッタ・静的解析の設定、`.editorconfig`、`.gitattributes` はまだない。 |
| git の履歴（`git log`） | ブランチは `main` のみ。コミットはすべて AI-DLC の各段階の成果物を `main` に直接コミットしたもの。メッセージは日本語。タグはない。 |
| `aidlc/spaces/default/memory/org.md` | 5 つの節（Way of Working、Walking Skeleton、Testing Posture、Deployment、Code Style）の既定。提案の下敷きとして使った。 |
| `aidlc/spaces/default/memory/team.md` | 空のテンプレート（表明済みのチームの習慣はない）。 |
| `aidlc/spaces/default/memory/project.md` | 記録済みの作業ルール：こまめに今いるブランチへコミットする、コミットメッセージは日本語、質問では推奨の選択肢と理由を示す。 |
| `aidlc-state.md` | Greenfield、スコープ `mvp`、テスト戦略 `Standard`、深さ `Standard`。計画には `ci-pipeline`（3.7）が含まれる。 |
| `.claude/scopes/aidlc-mvp.md` | `skeleton: on`（最初に端から端まで通る細い一本を作る進め方が既定）。 |
| `ideation/feasibility/constraint-register.md` | Java 25（C-01）、Gradle Kotlin DSL（C-03）、ローカル PC（macOS / Windows / Linux）で手動実行（C-07）、Apache License 2.0 と互換ライブラリのみ（C-10）、外部サービスへ送らない（C-11）。 |
| `ideation/scope-definition/scope-document.md` | 「作る順番の方針」で、小さなフィクスチャで ①→②→③ が通しで動く最小の流れを先に作ると決めている。S-12 でフィクスチャでの end-to-end 確認を初版に含める。 |
| `inception/practices-discovery/practices-discovery-questions.md` | Q1〜Q12 の回答と、まとめの確認（「Looks correct」）。 |

## インタビューで決まったこと

| 質問 | 決定 | 反映先 |
|------|------|------|
| Q1 ブランチの運用 | トランクベース。`main` へ直接コミットし、統合先も `main`。squash は不要。 | Way of Working |
| Q2 最初の細い一本 | 作る。小さなフィクスチャ 1 つで ①→②→③ を通し、md を出力するまで。 | Walking Skeleton |
| Q3 テストの順番 | custom。按分の規則と総量の整合は先にテスト、それ以外は実装の後。 | Testing Posture |
| Q4 テストの道具とカバレッジ | JUnit 5 ＋ AssertJ。JaCoCo で計測し、行カバレッジ 80% 未満でビルドを失敗させる。 | Testing Posture |
| Q5 CI | GitHub Actions で macOS / Windows / Linux の 3 つの OS。 | Testing Posture |
| Q6 フォーマッタ | Spotless ＋ palantir-java-format。 | Code Style |
| Q7 静的解析 | Error Prone のみ。違反でビルドを失敗させる。 | Code Style |
| Q8 ライセンス制約の範囲 | 配布物に含まれるライブラリだけが対象。ビルド時だけの道具は対象外。 | discovered-rules.md（Mandated）、Code Style |
| Q9 配布の形 | 1 つの実行可能 JAR（`java -jar` で起動）。 | Deployment |
| Q10 バージョン | セマンティックバージョニング、リリースごとに `vX.Y.Z` タグ、初版は 0.1.0。 | Deployment |
| Q11 ライセンスヘッダー | 各ソースファイルに Apache License 2.0 のヘッダーを付け、Spotless で自動化。 | Code Style |
| Q12 パッケージ名のルート | `cherry.fsa`（ご本人の指定）。 | Code Style |

## 補足（回答から導いたこと）

- Q1 で squash が不要とされたため、`org.md` の既定（Bolt ごとの squash マージ）は採らず、Construction のワークツリーもコミットを保ったまま `main` へ取り込むと書いた。
- Q5 で 3 つの OS の CI を置くと決まったため、`mvp` の「マージ前に CI で実行」は GitHub Actions で満たす。
- `.editorconfig`・`.gitattributes`（UTF-8・LF）、Gradle Wrapper、Version Catalog、Java 25 の toolchain は、制約 C-01・C-03・C-07 と回答に沿う約束として Code Style に残した。
- 守るべき制約は、ご本人が明言した C-10（Q8 で範囲を確定）と C-11 だけを `discovered-rules.md` に載せた。日本語のコミットメッセージは `project.md` に記録済みのため重複させていない。

## まだ確かでないこと

None.
