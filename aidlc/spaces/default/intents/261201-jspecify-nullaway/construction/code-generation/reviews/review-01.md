## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-01T23:49:43Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Minor | build.gradle.kts > `nullAwayOptions`（`NullAway:OnlyNullMarked`）と `src/test/java/cherry/fsa/ArchitectureRulesTest.java` | 検査の対象を `@NullMarked` の付いたパッケージだけにしているが、main の 14 パッケージすべてに `package-info.java` があることを確かめる仕組みがない（`nullAwayCanary` は `compileJava` の設定が生きていることだけを確かめる）。今後 `package-info.java` のない新しいパッケージを足すと、NullAway が何も言わずにそのパッケージを検査しないまま `check` が通る。今回のコミット時点では 14 パッケージすべてに付いていることを確かめた（欠けなし） | ArchUnit のテストなどで「main の各パッケージに `@NullMarked` が付いている」ことを確かめる。または、ここは受け入れる点として設計書 19 章に「新しいパッケージには `package-info.java` を足す」と書く | New |
| R-02 | Minor | aidlc/spaces/default/intents/261201-jspecify-nullaway/construction/code-generation/code-summary.md > 実行していないテストとその理由 | `nullAwayCanary` は toolchain の javac を別のプロセスで起動し、`-J` の引数と `-processorpath`・`-classpath` を 1 行の引数列で渡す。macOS 以外（Windows の `javac.exe`、パス区切り `;`、`-Xplugin:ErrorProne ...` の空白を含む 1 つの引数の引用）では実行されていない。コードを読む限り破綻する点は見当たらない（`asPath`・`executablePath` を使い、出力は UTF-8 で読む）が、実証は push 後の 3 つの OS の CI だけになる | push 後に Windows と Linux の CI で `nullAwayCanary` を含む `check` が通ることを確かめてからリリースのタグを付ける（すでに Deployment の段階で確かめる予定と書いてあるため、その実行を確実に行う） | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| `./gradlew check`（手元の macOS、レビュー時に再実行） | PASS（出力なし、`nullAwayCanary` を含む） | Spotless・Error Prone・NullAway・ArchUnit・JaCoCo・`bootJarTest` を含む関門が通る |
| `build/nullaway-canary/javac-output.txt` | `NullReturningSample.java:29: エラー: [NullAway] returning @Nullable expression ...` | カナリアが NullAway の誤りで失敗している。`compileJava` から NullAway を外す場合と WARN に下げる場合の両方を検出する作りであることをコードで確認した |
| `@SuppressWarnings("NullAway")`・`ExcludedFieldAnnotations` の検索（main と build.gradle.kts） | 0 件 | 残っている `@SuppressWarnings` は `serial`・`unchecked` の既存のものだけ |
| `package-info.java` の有無（main のパッケージ 14 件） | 欠けなし | 全パッケージが検査の対象 |

### Summary

要件の振る舞いを変える分岐は見当たらない：`requireNonNull` 49 か所を diff で全件読み、いずれも元のコードでも null なら同じ NPE になる所か、コンストラクタ・picocli の注入・直前の確かめで null にならないことが決まっている所で、続いていた処理を新たに例外で止める所はなかった。NullAway は `compileJava` だけに ERROR で、`compileTestJava` では明示的に外れている。配布物は変わらない（`gradle.lockfile` の変更なし、NullAway は `errorprone` の構成だけ、JSpecify は `compileOnly` で実行時は今までどおり推移的に入る）。ライセンスの扱いと品質の目標（カバレッジ 92.85%、`check` の関門、ビルド時間 1.19 倍）も守られており、計画からの違い 8 件も妥当。指摘は、受け入れてよい Minor が 2 件だけ。
