# Test Results — enum の this(...) の修正と互換のコードの片づけ（v0.1.3）

対象：`main` の `3fb055f`（push 済み）。測った機械：Apple M2・16 GB、Temurin 25。

## 1. ビルドと全体の確認（NFR2）

- `./gradlew check`（R-01 の直しの後）：BUILD SUCCESSFUL（終了コード 0）。
- テスト 608 件（0.1.2 の 601 件に、再発を防ぐテスト 7 件を足した数）、失敗 0・エラー 0・スキップ 0。
- 行カバレッジ：7,615 / 8,191 行 = **92.97%**（下限 80%、0.1.2 は 92.91%）。
- Spotless（フィクスチャのヘッダーを含む）・Error Prone・`checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`・ArchUnit がすべて通りました。
- 版：`printVersion` は `0.1.3`、JAR は `build/libs/feature-scale-analyzer-0.1.3.jar`、`--version` は `fsa 0.1.3`（FR6）。

## 2. 再発を防ぐテストと片づけ（FR1・FR2・FR4）

- `EnumConstructorEdgesTest` の 7 件がすべて通りました。直す前のコードでは 5 件が失敗しました（code-summary.md に、テストの名前と誤った辺を記録）。
- 片づけの 16 件は `src/main` にありません。既存のテストは、作り方だけを書き換えて期待値を変えずに通りました（19 ファイル・50 か所。R-01 で 4 ファイルの `java.util.Set` を import に直した）。
- 実行可能 JAR：mall＋apollo に対して `suggest-entrypoints`・`analyze`・`report`（analyze の中間データを読む）が、すべて終了コード 0 で終わりました（FR4.4）。

## 3. 性能（NFR4）

`performance-test-instructions.md` のとおりに測りました。

| 実行 | 経過時間 | ヒープの最大（GC の前） | 終了コード |
|---|---:|---:|---|
| suggest | 7.18 秒 | 619 MB | 0 |
| analyze1 | 10.52 秒 | **1,581 MB** | 0 |
| report | 2.30 秒 | 309 MB | 0 |
| analyze2 | 10.37 秒 | 913 MB | 0 |
| analyze3（測り直し） | 10.27 秒 | 1,013 MB | 0 |
| analyze4（測り直し） | 10.64 秒 | 991 MB | 0 |

- 経過時間：どの analyze も 16.22 秒以内（NFR4-a、Met）。
- ヒープの最大：analyze1 だけが 1,581 MB で、基準の 1,547 MB を超えました。手順のとおりに測り直した 2 回（analyze3・analyze4）は 1,013 MB・991 MB で、基準の内側でした。「2 回とも超えたら原因を調べる」に当たらないため、ぶれと判断しました（NFR4-b、Met）。
  - analyze1 では G1 がヒープを 1,962 MB まで広げ、若い世代が 1,580 MB 前後まで溜まってから回収していました。GC の後に残る量は、どの回も 430〜480 MB で、0.1.2 と同じくらいです。片づけと修正で、使うメモリは増えていません。
- 未解決の呼び出し（analyze1）：合計 5,073 件で、0.1.2 と同じです（NOT_IN_SOURCE 3,498・RECEIVER_UNKNOWN 893・NO_IMPLEMENTATION 501・RESOLVER_ERROR 118・AMBIGUOUS 59・DYNAMIC 4）。`unmapped source constructor` の診断は 0 件です。呼び出し箇所は 18,397、明細 `result/shares.jsonl` は 42,942 件で、どちらも 0.1.2 と同じです。

## 4. セキュリティと公開物（NFR3・FR7）

- ArchUnit の規則は、C5 の注釈のほかは変えずに通りました（`check` に含まれる）。
- 通信を禁じた sandbox：対照の curl は終了コード 6（名前の解決ができない）で失敗しました。analyze（`samples/self-analysis/fsa.yaml`）は終了コード 0 で終わり、標準エラーは空で、総量の整合は OK、未解決の呼び出しは 91 件、解析不可のファイルは 0 件でした。
- `samples/` の grep（`/Users/`・`/home/`・`C:\Users`・`C:\\Users`・`C:/Users`・`/private/`・`/var/folders`・OS のユーザー名）：すべて 0 件でした。
- Dependabot の開いている警告：0 件。

## 5. 同じ入力で同じ結果（NFR5）と自己計測（NFR1）

- OSS：analyze1 と analyze2 の出力 19 ファイルは、実行ID・日時・出力先のフォルダー名を除いて、すべて一致しました。
- 自己計測：sandbox の中で計測し直した `result/` の 8 ファイルは、コミット済みのサンプル（`20261129T104629Z-c28cc609`）と実行ID を除いて一致しました。
- NFR1 の結果は次のとおりです。
  - (1) 3 つの形を含む enum の辺は、テストで確かめました。
  - (2) 消した 16 件は `methods.jsonl` にありません。UNREACHED は 216.20 行で、452.46 行より減りました。
  - (3) 到達の集合は 1,348 組で、0.1.2 と同じです。基準 (3) は、ご本人の判断（案 A、message bebc4719）で読み替えたうえで満たしています。メソッドの外の行は、比の変化で +93.26 行が機能へ移りました。
  - 詳しくは code-summary.md とサンプルの README にあります。

## 6. 3 つの OS の CI（NFR2）

- 実行 `46255543483`（`3fb055f`）：`check (ubuntu-24.04)`・`check (macos-15)`・`check (windows-2025)`・`dependency-submission` が、すべて success でした。

## 7. 目標ごとの判定

| ID | 出どころ | 基準 | 値 | 証拠 | 段階 | 判定 |
|---|---|---|---|---|---|---|
| FR1・FR2 | requirements.md FR1・FR2 | 入れ子の enum の `this(...)` がその enum のコンストラクタへの辺になり、直す前は失敗する | 7 件が通過、直す前は 5 件が失敗 | 2・code-summary.md | build-and-test | Met |
| FR3 | requirements.md FR3 | README・README.en の既知の限界にローカルの enum | 記載あり | Code Generation のレビュー | code-generation | Met |
| FR4 | requirements.md FR4 | 16 件を消し、期待値を変えずにテストが通り、JAR が動く | 608 件が通過、JAR の 3 つのコマンドが終了コード 0 | 1・2 | build-and-test | Met |
| FR5 | requirements.md FR5 | C5 の注釈と記録 | 直した注釈で ArchUnit が通過、code-summary に記録 | 1・code-summary.md | build-and-test | Met |
| FR6 | requirements.md FR6 | 0.1.3、`fsa 0.1.3`、README に 0.1.2 の JAR の名前がない | すべて満たす | 1・Code Generation のレビュー | build-and-test | Met |
| FR7 | requirements.md FR7 | 0.1.3 で計測し直したサンプル、手元のパスやユーザー名が 0 件 | サンプルが再計測と一致、grep はすべて 0 件 | 4・5 | build-and-test | Met |
| NFR1 | requirements.md NFR1 | (1)(2)(3)（(3) はご本人の判断で読み替え） | 5 のとおり | 5・code-summary.md | build-and-test | Met |
| NFR2 | requirements.md NFR2 | `./gradlew check` が 3 つの OS の CI で通る | 手元と CI `46255543483` の 3 つの OS で success | 1・6 | build-and-test | Met |
| NFR3 | requirements.md NFR3 | 通信しない、ArchUnit の規則が変わらずに通る | sandbox の中で終了コード 0、ArchUnit が通過 | 4 | build-and-test | Met |
| NFR4-a | requirements.md NFR4 | analyze ≤ 16.22 秒 | 10.27〜10.64 秒 | 3 | build-and-test | Met |
| NFR4-b | requirements.md NFR4 | ヒープの最大 ≤ 1,547 MB | 913・1,013・991 MB（analyze1 の 1,581 MB は測り直しでぶれと判断） | 3 | build-and-test | Met |
| NFR5 | requirements.md NFR5 | 同じ入力で、実行ID と日時を除いて出力が一致する | OSS の 19 ファイル、自己計測の 8 ファイルが一致 | 5 | build-and-test | Met |
| SEC-DEPENDABOT | security-test-instructions.md 4 | Dependabot の開いている警告が 0 件 | 0 件 | 4 | build-and-test | Met |
