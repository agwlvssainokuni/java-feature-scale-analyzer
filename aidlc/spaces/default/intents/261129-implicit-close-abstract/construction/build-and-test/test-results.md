# Test Results — 暗黙の close() と抽象メソッドの宣言の修正（v0.1.4）

- **対象**：`main` の `ed7d0bc`（push 済み）
- **測った機械**：Apple M2・16 GB、Temurin 25

## 1. ビルドと全体の確認（NFR2）

- **`./gradlew check`**：BUILD SUCCESSFUL（終了コード 0）。レビュー R-01・R-02 を直した後に実行した。
- **テスト**：652 件（`test` 630 件のうち新しく足したのは 22 件。ほかに `bootJarTest` 10 件と ArchUnit を含む）。失敗 0・エラー 0。
- **行カバレッジ**：7,668 / 8,257 行 ＝ **92.9%**（下限は 80%）。
- **そのほかの検査**：Spotless（フィクスチャのヘッダーを含む）・Error Prone・`checkRuntimeDependencyAllowlist`・`checkNotice`・`bootJarTest`・ArchUnit（規則は変えていない）が、すべて通った。
- **版**：`printVersion` は `0.1.4`、JAR は `build/libs/feature-scale-analyzer-0.1.4.jar`、`--version` は `fsa 0.1.4`（FR6）。

## 2. 再発を防ぐテストと総量の整合（FR1〜FR3）

- **新しく足したテスト**：次の 22 件が、すべて通った。
  - `ImplicitCloseEdgesTest`（11 件）
  - `AbstractDeclarationEdgesTest`（8 件）
  - `CloseAbstractEndToEndTest`（3 件。analyze から report まで、EQUAL_REACH と CALL_COUNT での総量の整合）
- **直す前の失敗（FR3.5）**：code-summary.md に記録している。
  - ①を直す前：11 件すべてが失敗した。
  - ②を直す前：11 件が失敗した。
- **既存のテストの期待値**：変えたのは計画で決めた 3 か所だけ（FR3.6）。按分の end-to-end の期待値は変わっていない。
- **実行可能 JAR**：mall＋apollo に対して、`suggest-entrypoints`・`analyze`・`report`（analyze の中間データを読む）が、すべて終了コード 0 で終わった。

## 3. 性能（NFR4）

`performance-test-instructions.md` のとおりに測った。

| 実行 | 経過時間 | ヒープの最大（GC の前） | 終了コード |
|---|---:|---:|---|
| suggest | 7.75 秒 | 606 MB | 0 |
| analyze1 | 10.91 秒 | 1,249 MB | 0 |
| report | 2.40 秒 | 347 MB | 0 |
| analyze2 | 10.94 秒 | 1,221 MB | 0 |

- **経過時間**：どちらの analyze も 15.96 秒以内（NFR4-a、Met）。0.1.3 の 10.27〜10.64 秒に比べて、少し延びた。
- **ヒープの最大**：どちらの analyze も 1,520 MB 以内（NFR4-b、Met）。
- **未解決の呼び出し**（analyze1）：合計 5,073 件で、0.1.3 と同じ（NOT_IN_SOURCE 3,498・RECEIVER_UNKNOWN 893・NO_IMPLEMENTATION 501・RESOLVER_ERROR 118・AMBIGUOUS 59・DYNAMIC 4）。
- **呼び出し箇所と明細**：呼び出し箇所の行は 18,397 から 19,665 に、明細 `result/shares.jsonl` は 42,942 から 45,598 に増えた。①の暗黙の `close()` と②の宣言への辺が増えた分。総量の整合は OK。

## 4. セキュリティと公開物（NFR3・FR7）

- **ArchUnit**：規則は変えずに通った（`check` に含まれる）。
- **通信を禁じた sandbox**：
  - 対照に動かした curl は、終了コード 6（名前を解決できない）で失敗した。
  - analyze（`samples/self-analysis/fsa.yaml`）は、終了コード 0 で終わった。
  - 標準エラーは空。総量の整合は OK、未解決の呼び出しは 91 件、解析不可のファイルは 0 件だった。
- **`samples/` の grep**：次がすべて 0 件だった。
  - `/Users/`・`/home/`・`C:\Users`・`C:\\Users`・`C:/Users`
  - `/private/`・`/var/folders`
  - OS のユーザー名
- **Dependabot**：開いている警告は 0 件。

## 5. 同じ入力で同じ結果（NFR5）と自己計測（NFR1）

- **OSS**：analyze1 と analyze2 の出力 19 ファイルは、実行ID・日時・出力先のフォルダー名を除いて、すべて一致した。
- **自己計測**：sandbox の中で計測し直した `result/` の 8 ファイルは、コミット済みのサンプル（`20261129T134614Z-7ed5aec3`）と実行ID を除いて一致した。
- **NFR1**：同じ 0.1.4 のソースを、0.1.3 の JAR と 0.1.4 の JAR で計測して比べた（code-summary.md）。
  - (2) ①の 3 メソッドと、付録の 29 メソッドが到達した。
  - (3) `DocumentNode#column()` は、到達にも呼び出し先にも出ない。
  - (4) UNREACHED の code が 112.32 行減った（基準は 63 行以上）。
  - (5) 到達は 1,352 組から 1,402 組に増え、消えたものは 0。
  - (6) 整合の差は 0（正確な分数）。
  - サンプルの UNREACHED は 216.20 行から 103.87 行（0.7%）になった。

## 6. 3 つの OS の CI（NFR2）

- 実行 `46275942723`（`ed7d0bc`）の次の 4 つが、すべて success だった：`check (ubuntu-24.04)`・`check (macos-15)`・`check (windows-2025)`・`dependency-submission`。

## 7. 目標ごとの判定

| ID | 出どころ | 基準 | 値 | 証拠 | 段階 | 判定 |
|---|---|---|---|---|---|---|
| FR1 | requirements.md FR1 | 資源ごとに暗黙の `close()` を記録し、書かれた `close()` と同じ規則で扱う | `ImplicitCloseEdgesTest` の 11 件が通過 | 2 | build-and-test | Met |
| FR2 | requirements.md FR2 | 抽象メソッドの宣言への辺を作り、`dispatchTargetCount` は宣言を含む。NO_IMPLEMENTATION と併存する | `AbstractDeclarationEdgesTest` の 8 件が通過 | 2 | build-and-test | Met |
| FR3 | requirements.md FR3 | 再発を防ぐテストと総量の整合のテストがあり、直す前は失敗する | 22 件が通過。直す前の失敗の記録あり | 2・code-summary.md | build-and-test | Met |
| FR4 | requirements.md FR4 | E1・E2・E7〜E17 を直す。`src/main` と `src/test` の u1〜u7 は 0 件 | 直した。grep は 0 件 | code-summary.md | code-generation | Met |
| FR5 | requirements.md FR5 | README・仕様書・読み方ガイドを日英とも直す | 直した。日英の見出しの数とアンカーを確かめた | Code Generation のレビュー | code-generation | Met |
| FR6 | requirements.md FR6 | 0.1.4、`fsa 0.1.4`、README に 0.1.3 の JAR の名前がない | すべて満たす | 1・Code Generation のレビュー | build-and-test | Met |
| FR7 | requirements.md FR7 | 0.1.4 で計測し直したサンプル。手元のパスやユーザー名が 0 件。README の数字が出力と一致する | サンプルが再計測と一致。grep はすべて 0 件 | 4・5 | build-and-test | Met |
| NFR1 | requirements.md NFR1 | (1)〜(6) | 5 のとおり | 5・code-summary.md | build-and-test | Met |
| NFR2 | requirements.md NFR2 | `./gradlew check` が 3 つの OS の CI で通る | 手元と CI `46275942723` の 3 つの OS で success | 1・6 | build-and-test | Met |
| NFR3 | requirements.md NFR3 | 通信しない。ArchUnit の規則が変わらずに通る | sandbox の中で終了コード 0。ArchUnit が通過 | 4 | build-and-test | Met |
| NFR4-a | requirements.md NFR4 | analyze ≤ 15.96 秒 | 10.91・10.94 秒 | 3 | build-and-test | Met |
| NFR4-b | requirements.md NFR4 | ヒープの最大 ≤ 1,520 MB | 1,249・1,221 MB | 3 | build-and-test | Met |
| NFR5 | requirements.md NFR5 | 同じ入力で、実行ID と日時を除いて出力が一致する | OSS の 19 ファイル、自己計測の 8 ファイルが一致 | 5 | build-and-test | Met |
| SEC-DEPENDABOT | security-test-instructions.md 4 | Dependabot の開いている警告が 0 件 | 0 件 | 4 | build-and-test | Met |
