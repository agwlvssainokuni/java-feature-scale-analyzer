null に関する誤りをビルドで見つける検査（JSpecify と NullAway）を入れた版です。ツールの使い方と解析の結果は 0.1.5 と変わりません。 / Adds build-time null checking (JSpecify and NullAway). Usage and analysis results are the same as 0.1.5. [English below](#english)

## 変わったこと

- **null の検査をビルドに入れました（開発者向け）**
  - ソースのすべてのパッケージに JSpecify の `@NullMarked` を付け、null を許す所には `@Nullable` を付けました。
  - ビルドの時に NullAway で検査し、null の誤りがあればビルドを失敗させます。NullAway はビルドの時だけ使う道具で、配布物には入りません。
  - 同梱のライブラリは変わっていません（JSpecify 1.0.1 は、これまでも Spring Boot を通じて同梱されていました）。`NOTICE` も変わっていません。
- **設計書**：[設計書](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.6/docs/spec/ja/00-README.md)の 18 章（技術の選定）と 19 章（開発の約束とテスト）に、JSpecify と NullAway の使い方を書き足しました（英語版も）。

## 解析の結果が変わらないことの確かめ

- タグ `v0.1.5` のソースを、0.1.5 の JAR と 0.1.6 の JAR で解析しました。ツールの版と開始時刻のほかは、出力（中間データ・結果・report.md）がすべて一致しました。
- `--help`・`--version` と、引数や入力の誤りによる 10 通りの起動で、出力と終了コードが一致しました。

## 自己計測のサンプルの値の変化

[`samples/self-analysis/`](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/tree/v0.1.6/samples/self-analysis) を 0.1.6 で計測し直しました。計測の対象（このリポジトリ自身のソース）が変わったので、値も変わっています。メソッドと到達と未解決の呼び出しの数は 0.1.5 と同じで、違いは今回足したファイルと行だけです。

- ファイル：150 → 164（`package-info.java` の 14 ファイル）
- 全体の code：14,773 → 14,960（+187。`package-info.java` と、`@Nullable`・import・前提を確かめる行）
- 未到達の code：103.87（0.7%）→ 138.13（0.9%）。メソッドを持たない `package-info.java` の行が、基盤の規則に当たらないパッケージでは未到達に入るためです。

## 必要なもの

- Java 25 の実行環境（JRE または JDK）。macOS・Windows・Linux で動きます。

## インストールと確かめ方

1. 下の Assets から `feature-scale-analyzer-0.1.6.jar` と `feature-scale-analyzer-0.1.6.jar.sha256` を、同じディレクトリに落とします。
2. SHA-256 で確かめます。
   - Linux：`sha256sum -c feature-scale-analyzer-0.1.6.jar.sha256`
   - macOS：`shasum -a 256 -c feature-scale-analyzer-0.1.6.jar.sha256`
   - Windows（PowerShell）：`Get-FileHash feature-scale-analyzer-0.1.6.jar -Algorithm SHA256` の値と、`.sha256` の先頭の値を比べます。
   - SHA-256：`6915cda3261f9442c93c6be1371c49f36ed3936bed4dbc45f4f2b69c05e60a3d`
3. 起動を確かめます：`java -jar feature-scale-analyzer-0.1.6.jar --version`（`fsa 0.1.6` と出ます）

使い方は [README](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.6/README.md) を見てください。

## ライセンス

Apache License 2.0

---

## English

### Changes

- **Build-time null checking (for developers)**
  - Every source package is annotated with JSpecify `@NullMarked`, and places that allow null are marked `@Nullable`.
  - NullAway checks the code at build time and fails the build on null errors. NullAway is a build-time tool only and is not in the distribution.
  - The bundled libraries are unchanged (JSpecify 1.0.1 was already bundled through Spring Boot). `NOTICE` is unchanged.
- **Design document**: Chapters 18 (technology stack) and 19 (development practices and tests) of the [design document](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.6/docs/spec/en/00-README.md) now describe how JSpecify and NullAway are used (also in Japanese).

### Checking that results do not change

- The sources at tag `v0.1.5` were analyzed with the 0.1.5 JAR and the 0.1.6 JAR. Apart from the tool version and start time, all outputs (intermediate data, results and report.md) were identical.
- `--help`, `--version` and 10 invocations with wrong arguments or inputs gave the same output and exit codes.

### Self-analysis sample

[`samples/self-analysis/`](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/tree/v0.1.6/samples/self-analysis) was measured again with 0.1.6. The measured sources (this repository) changed, so the values changed. The numbers of methods, reach entries and unresolved calls are the same as 0.1.5; the only differences are the added files and lines.

- Files: 150 → 164 (14 `package-info.java` files)
- Total code: 14,773 → 14,960 (+187: `package-info.java`, plus `@Nullable`, imports and precondition checks)
- UNREACHED code: 103.87 (0.7%) → 138.13 (0.9%), because the lines of `package-info.java`, which has no methods, are UNREACHED in packages that no platform rule covers.

### Install and verify

1. Download `feature-scale-analyzer-0.1.6.jar` and `feature-scale-analyzer-0.1.6.jar.sha256`.
2. Verify the JAR with `sha256sum -c`, `shasum -a 256 -c` or `Get-FileHash`.
   - SHA-256: `6915cda3261f9442c93c6be1371c49f36ed3936bed4dbc45f4f2b69c05e60a3d`
3. Run `java -jar feature-scale-analyzer-0.1.6.jar --version`. It prints `fsa 0.1.6`.

A Java 25 runtime is required. See the [README](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.6/README.en.md).

### License

Apache License 2.0
