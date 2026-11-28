# Infrastructure Design の質問 — u1-walking-skeleton（最初の細い一本）

上流の成果物：`construction/u1-walking-skeleton/nfr-design/` の6文書（特に `reliability-design.md` 5 と `logical-components.md`）とそのレビューの指摘、`inception/domain-design/components.md`、`construction/u1-walking-skeleton/functional-design/functional-spec.md`、`inception/contract-design/contract-summary.md`。

このツールは開発者の PC で動く1つの実行可能 JAR で、サーバー・クラウドの資源・データベースはありません。この段階で決めるのは、CI（GitHub Actions の3 OS の行列。team.md の Testing Posture）と、ビルドの成果物の扱いだけです。CI の細部（Java の入手方法、キャッシュ、動かすきっかけなど）は設計の文書に決めた内容と理由を書きます。ご本人の判断が要るのは次の1点です。

## Q1. [開発] 「テストを先に書く」と「main のコミットは3 OS で通っていること」の両立

NFR Design のレビューで、次の食い違いが指摘されました。

- 按分の規則と総量の整合は、テストを先に書いて失敗を確かめてから実装する（team.md の Testing Posture）
- 作業は `main` へ直接、こまめにコミットし、squash しない。Code Generation ではステップごとにコミットする（team.md・ご本人の指示）
- `main` へ取り込んだコミットは、3つの OS すべてで通っていることを条件にする（team.md の Testing Posture）

失敗するテストだけをコミットすると、その時点の `main` は CI で失敗します。

A. 先に書いたテストは「まだ実装がない」理由を付けて無効にした状態でコミットし、実装のコミットで有効にする。無効にする前に、手元で失敗することを確かめる (Recommended：ステップごとのコミットと「テストが先」の順番が履歴に残り、どのコミットでも `main` の CI が通るため。無効のまま残っていないかは、Unit の完了の確認で確かめる)
B. テストを先に書いて手元で失敗を確かめ、実装と同じ1つのコミットにまとめる（履歴からはテストが先だったことが分からない）
C. テストだけのコミットでは CI が失敗することを認める（その間の `main` は失敗した状態になる）
X. Other (please specify)

[Answer]: C

## Consolidated Summary Confirmation

- Q1：按分の規則と総量の整合のテストを先に書くときは、失敗するテストだけのコミットを `main` に入れ、そのコミットで CI が失敗することを認める。team.md の「`main` のコミットは3 OS すべてで通っていること」の例外として扱い、例外はこの「先に書いたテストだけのコミット」に限る。その次の実装のコミットで CI が通る状態に戻し、Unit の完了の確認では最後のコミットが3 OS で通っていることを確かめる。テストだけのコミットは、メッセージで「テストを先に追加（失敗する）」と分かるようにする

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
