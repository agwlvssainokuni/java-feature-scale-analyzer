<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-11-29T04:45:00Z — 目標の ID は Unit ごとに同じ番号が別の意味で使われている（u1 と u4 の NFR5.1、u2 と u4 の NFR4.1 など）ため、`<Unit>/<ID>`（例 `u1/NFR5.1`）、要件定義の NFR は `REQ/NFR1`、Testing Contract は `TC/…`、team.md の道具は `TEAM/…` を目標の ID にした。
- 2026-11-29T04:46:00Z — u3・u5 の cicd-pipeline.md と delivery-planning の external-dependency-map.md が「約10万行の公開 OSS を取得して Build and Test で1回測る」「見つからなければ規模の近い OSS を組み合わせる」と決めていたため、合成の入力ではなく公開 OSS（macrozheng/mall と apolloconfig/apollo、どちらも Apache-2.0）を `build/perf/oss` に浅く取得し、集約の pom で1つの対象ルートにまとめた（既定の対象のテストを除いた範囲で 142,971 行、うち code 103,064 行。「約10万行」を物理行と code 行のどちらで読んでも満たす）。取得はツールの実行ではなく検証の準備で、ツールの実行は通信を禁じた sandbox の中でも確かめた。
- 2026-11-29T04:47:00Z — NFR2（公開 OSS での cloc との一致）の合否の基準は、u2 の security-design.md が Build and Test の計画に任せていたため、NFR2.1・NFR2.2 と同じ「既知の違いの一覧にない違いが 0 件」を測る前に決めて当てた。
- 2026-11-29T04:47:30Z — u3 NFR1.1 の「グラフ作り 6 分・到達 1 分」は、標準出力の②の行がグラフ作りと到達の両方の終わりに出るため分けて測れない。②の区間（①の終わりから②の終わりまで）6.18 秒が両方の上限の小さい方（1 分）より短いので、どちらも満たすと判断した。
- 2026-11-29T04:50:00Z — NFR6.8・NFR6.10 の確かめ方は「ワークフローの中の確かめ（違えば失敗）」と定義されている。タグの push はしない決まりのため、release.yml の該当のステップの run の本文を取り出して手元で動かし（正しい場合 0・違う場合 1 になること）、ワークフローの実物の初回の実行は既知の限界として残した。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-11-29T04:44:00Z — 計画どおりの `./gradlew clean check` の後、各 Unit のコマンドを順に動かすと build/test-results と JaCoCo の報告が上書きされるため、全体の実行の証跡を先に `build/bt-evidence/full/` に写し、最後にもう一度 `./gradlew check` を動かして報告を全体のものに戻した。
- 2026-11-29T04:45:30Z — `./gradlew bootJarTest` は直前の clean check で実行済みのため UP-TO-DATE になった。実際に動いた証跡を残すため `--rerun` を付けてもう一度動かした（8 件すべて成功）。`checkNotice` も同じく `--rerun` で動かした。
- 2026-11-29T04:52:00Z — cross-unit の traceability の確かめ（`aidlc engine sensor-traceability --stage build-and-test`）が fail：u1 の code-generation/traceability.json の NFR5.5 の target が、u4 で消えた `YamlDefinitionLoader.java` を指したまま。振る舞いは u4 の `DefaultDefinitionLoader`・`SafeDocuments` が持ち、テストも通っている。記録の直しは Code Generation（u1）の成果物の変更で、この段階の直してよい範囲（テストの設定・ビルドの記述・環境・目標の確かめ）の外のため、直さずに承認の場へ申し送る。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-11-29T04:47:00Z — 型の解決の依存 JAR には、解析対象の OSS が実際に使う版ではなく、ツール自身の BOOT-INF/lib の 36 本（Spring 7・Jackson 3 など）を `--classpath` に渡した。Maven を動かして依存を集めると、検証の準備が重くなり通信も増える。JarTypeSolver の読み込みとメモリの使い方は動かせるが、未解決の呼び出しの件数（5,537 件）は実際の依存を渡したときより多い。性能の判断には影響が小さい（10 分に対し 12.3 秒）。
- 2026-11-29T04:49:00Z — 1回の測定で判断した（くり返して分布を取っていない）。目標に対して約 50 倍の余裕があり、2回目の analyze も 12.05 秒だったため、くり返しは足さなかった。測った PC は Apple M2（8 コア・16 GB）で、仮定 A-02 の「一般的な開発用ノート PC（4 コア以上・16 GB 程度）」より速い可能性がある。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-11-29T04:53:00Z — u1 の traceability.json の NFR5.5 の target の直し（`src/main/java/cherry/fsa/definition/SafeDocuments.java` へ）を、記録だけの直しとして行うか、Code Generation（u1）への差し戻しで行うかは、指揮役とご本人の判断に任せる。
