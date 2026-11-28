# Infrastructure Specification — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-design/logical-components.md`（構成要素）・`security-design.md`・`reliability-design.md`・`performance-design.md`・`scalability-design.md`・`observability-design.md`、`inception/domain-design/components.md`、`construction/u1-walking-skeleton/functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`。回答は `infrastructure-design-questions.md`。CI は `cicd-pipeline.md`。

このツールは開発者の PC で手動実行する1つの実行可能 JAR です。クラウドの資源・サーバー・データベースはありません（NFR5）。

## Deployment

| Facet | Choice | Rationale |
|---|---|---|
| 計算の形 | 利用者の PC の上の1つの JVM のプロセス（`java -jar`） | team.md の Deployment。常駐しない CLI |
| ネットワーク | なし（受け付けも、外への接続もしない） | NFR5（project.md の Forbidden）。`security-design.md` 1 |
| 保存 | 利用者の PC のファイルだけ。読む：対象ルート・エントリポイント定義。書く：`<outputDir>/<runId>/` | NFR5.3・NFR5.7 |
| 環境 | 開発：ご本人の PC。確認：GitHub Actions の3 OS のランナー。利用：利用者の PC（Java 25 の実行環境） | team.md の Testing Posture・Deployment |
| IaC | なし。CI の定義（GitHub Actions のワークフロー）と Gradle のビルド定義をリポジトリに置く | 配置する資源がないため |
| 大きさ | JVM の既定のメモリで動かす。u1 のフィクスチャは数ファイル。約10万行の対象でのメモリは u3・u5 で決める | requirements.md の仮定 A-02（4コア・16GB 程度の PC） |
| 配布物 | Spring Boot の Gradle プラグインで作る1つの実行可能 JAR（仕上げは u7） | `tech-stack-decisions.md` |

## Infrastructure Services

| Service | Role | Configuration | Notes |
|---|---|---|---|
| なし | — | — | データベース・キャッシュ・キュー・検索・CDN・DNS・ロードバランサーは使わない |
| GitHub Actions | CI（ビルドとテストだけ） | 3 OS の行列、読み取りだけの権限、秘密の情報なし | 解析対象のコードは扱わない（ツール自身のテストのフィクスチャだけ）。`cicd-pipeline.md` |
| GitHub のリポジトリ | ソースとリリースの置き場所 | ご本人が持つ（delivery-planning Q4） | リリースは手動（u7） |

## 要件との対応

| 要件 | 当てはまるもの |
|---|---|
| NFR5.1〜NFR5.8 | Deployment の「ネットワーク」「保存」と、`cicd-pipeline.md` 3・4 の確認 |
| NFR7.1〜NFR7.11 | GitHub Actions（`cicd-pipeline.md`） |
| NFR8.1〜NFR8.4 | `cicd-pipeline.md` 3 の境界のテスト（資源は要らない） |
