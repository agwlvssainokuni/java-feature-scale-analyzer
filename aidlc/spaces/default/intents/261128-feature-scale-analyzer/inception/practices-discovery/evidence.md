# Evidence — Practices Discovery（下書き・インタビュー前）

この段階の担当（pipeline-deploy）が一人で下書きしました（今回のスコープでは協力エージェントは使いません）。新規リポジトリのため、既存のコードや CI の設定から読み取れる習慣はありません。以下は、調べたものと、そこから推し量ったこと、インタビューで決める必要のある点です。

## 調べたもの

| 対象 | 分かったこと |
|------|------|
| リポジトリの中身（ルート直下） | `LICENSE`（Apache License 2.0 の本文）、`.gitignore`（AI-DLC の管理ブロックのみ）、`.idea/`（IDE の設定）、`.claude/`、`aidlc/` だけ。ソースコード、`build.gradle.kts`、Gradle Wrapper、CI の設定（`.github/workflows/` など）、フォーマッタ・静的解析の設定、`.editorconfig`、`.gitattributes` はまだない。 |
| git の履歴（`git log`） | ブランチは `main` のみ。コミットは 13 件で、すべて AI-DLC の各段階の成果物を `main` に直接コミットしたもの。メッセージは日本語。タグはない。 |
| `aidlc/spaces/default/memory/org.md` | 5 つの節（Way of Working、Walking Skeleton、Testing Posture、Deployment、Code Style）の既定。新規プロジェクトのため、確定した事実ではなく提案の下敷きとして使った。 |
| `aidlc/spaces/default/memory/team.md` | 空のテンプレート（表明済みのチームの習慣はない）。 |
| `aidlc/spaces/default/memory/project.md` | 記録済みの作業ルール：こまめに今いるブランチへコミットする、コミットメッセージは日本語、質問では推奨の選択肢と理由を示す。 |
| `aidlc-state.md` | Greenfield、スコープ `mvp`、テスト戦略 `Standard`、深さ `Standard`。計画には `ci-pipeline`（3.7）が含まれる。 |
| `.claude/scopes/aidlc-mvp.md` | `skeleton: on`（最初に端から端まで通る細い一本を作る進め方が既定）。 |
| `ideation/feasibility/constraint-register.md` | Java 25（C-01）、Gradle Kotlin DSL（C-03）、ローカル PC（macOS / Windows / Linux）で手動実行（C-07）、Apache License 2.0 と互換ライブラリのみ（C-10）、外部サービスへ送らない（C-11）。 |
| `ideation/scope-definition/scope-document.md` | 「作る順番の方針」で、小さなフィクスチャで ①→②→③ が通しで動く最小の流れを先に作ると決めている。S-12 でフィクスチャでの end-to-end 確認を初版に含める。O-03 で「ツールを CI 上で自動実行する仕組み」を初版から外している（これは解析対象側の話で、ツール自身の CI の有無とは別）。 |

## 推し量ったこと（下書きの根拠）

- **Way of Working**：履歴は `main` への直接コミットのみで、開発者はご本人お一人と見られるため、`org.md` の既定であるトランクベース開発（統合先 `main`、Bolt ごとの squash マージ）がそのまま合うと判断した。統合先は `main`。
- **Walking Skeleton**：スコープ `mvp` の既定（`skeleton: on`）と、スコープ定義の「作る順番の方針」が一致しているため、「最初に細い一本を作る」を提案した。
- **Testing Posture**：方法論が表明されていないため `org.md` の既定（test-after）を提案。`mvp` の下限（行カバレッジ 80%、マージ前の CI 実行）は、CI が未定のため「CI があれば CI、なければローカルの `./gradlew check`」と読み替えた。Java では JUnit 5 と JaCoCo が一般的な選択肢。
- **Deployment**：ローカルで手動実行する CLI なので、ステージング・本番への配置はない。`org.md` の Deployment を「リリース（配布）の方法」として読み替え、Gradle `application` プラグインの zip / tar と、`vX.Y.Z` タグによる手動リリースを提案した。
- **Code Style**：`org.md` の例（Prettier、Black など）は Java には当てはまらない。Java と Gradle で一般的な Spotless ＋ palantir-java-format / google-java-format、Error Prone、Checkstyle、SpotBugs を候補にした。ビルド時だけ使う道具は配布物に含まれないため、C-10（組み込むライブラリのライセンス）の対象外と考えた（LGPL の Checkstyle・SpotBugs も使える）。この解釈もインタビューで確認する。
- **守るべき制約**：ご本人が明言した C-10（ライセンス）と C-11（外部へ送らない）を `discovered-rules.md` に載せた。日本語のコミットメッセージは `project.md` に記録済みのため重複させていない。

## インタビューで決める必要のある点

1. **ブランチの運用**：トランクベース（`main` へ直接、または Bolt ごとに squash して `main` へ）でよいか。プルリクエストによるレビューを挟むか（GitHub Flow）。統合先は `main` でよいか。
2. **最初に細い一本を作るか**（walking skeleton の有無）：作る場合、最初の一本に含める範囲（どのフィクスチャ、どの出力形式）と、確認に使うコマンド。
3. **テストの方法論**：test-after（既定）、TDD、またはその組み合わせ（custom。例：按分の計算規則や総量の整合は先にテスト、それ以外は後から）。
4. **カバレッジの下限と道具**：行カバレッジ 80%（`mvp` の既定）でよいか。計測は JaCoCo でよいか。下限を下回ったらビルドを失敗させるか。
5. **テストの道具**：JUnit 5 ＋ AssertJ でよいか。
6. **CI を置くか**：ツール自身のビルドとテストを CI（例：GitHub Actions で macOS / Windows / Linux の 3 OS）で回すか、ローカルの `./gradlew check` だけにするか。リポジトリの公開先（GitHub など）。
7. **フォーマッタ**：Spotless ＋ palantir-java-format / google-java-format / Eclipse の設定 / 使わない、のどれにするか。
8. **静的解析**：Error Prone、Checkstyle、SpotBugs、PMD のどれを入れるか（入れないも可）。違反でビルドを失敗させるか。
9. **ビルド時だけ使う道具のライセンス**：配布物に含まれない道具（例：LGPL の Checkstyle）は C-10 の対象外と考えてよいか。
10. **リリース・配布の形**：zip / tar（`application` プラグイン）、単一の実行可能 JAR、Java 実行環境を同梱した形（`jlink` / `jpackage`）のどれにするか。公開先（GitHub Releases、社内共有など）。
11. **バージョンの付け方**：セマンティックバージョニングと `vX.Y.Z` タグでよいか。最初のバージョン番号（例：`0.1.0`）。
12. **ソースファイルのライセンスヘッダー**：各ソースファイルの先頭に Apache License 2.0 のヘッダーを付けるか。
13. **パッケージ名のルート**：Java のパッケージ名をどうするか（例：ドメインに基づく名前）。

## まだ確かでないこと

- ご本人以外に開発に加わる人がいるかどうかは記録がない。お一人の想定で下書きしている（stakeholder-map.md ではご本人が最終決定者）。
- リポジトリを公開する予定（GitHub など）は記録がない。CI・リリースの提案はこれに左右される。
