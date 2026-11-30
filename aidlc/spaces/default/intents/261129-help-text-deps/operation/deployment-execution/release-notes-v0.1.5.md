`report --help` の説明の誤りを直し、同梱のライブラリを更新した版です。解析の結果は 0.1.4 と変わりません。 / Fixes a wrong help text of `report --help` and updates bundled libraries. Analysis results are the same as 0.1.4. [English below](#english)

## 直した不具合

- **`report --help` の `--output-dir` の説明**
  - 0.1.4 では「既定：元の実行と同じ出力先」と書いていましたが、実際の既定は `--run-dir` の親のディレクトリです（元の実行のディレクトリを動かしたときに食い違っていました）。
  - 説明を「出力先（既定：--run-dir の親のディレクトリ）」に直しました。出力先の決め方そのものは変わっていません。
  - [出力の読み方ガイド](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/docs/report-guide.md)にあった同じ誤りも直しました。

## 依存の更新

- 同梱の guava を 33.8.0-jre に上げました（推移的に error_prone_annotations 2.52.0）。どちらも Apache License 2.0 です。`NOTICE` と同梱のライブラリの一覧も更新しています。
- ビルドの時だけ使う commons-lang3 を 3.22.0 に上げました（配布物には入りません）。

## そのほかの変更

- **設計書**：`docs/specification.md` を、[設計書（docs/spec/ja/）](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/docs/spec/ja/00-README.md)と[英語版（docs/spec/en/）](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/docs/spec/en/00-README.md)に置き換えました。目的・制約・外部の仕様・処理の規則・内部の設計・開発と配布の約束までを、章ごとにまとめています。

## 解析の結果が変わらないことの確かめ

- タグ `v0.1.4` のソースを、0.1.4 の JAR と 0.1.5 の JAR で解析しました。ツールの版と開始時刻のほかは、出力（中間データ・結果・report.md の 19 ファイル）がすべて一致しました。
- [`samples/self-analysis/`](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/tree/v0.1.5/samples/self-analysis) も 0.1.5 で計測し直しました。値は 0.1.4 と同じです（未到達の code 103.87、0.7%）。

## 必要なもの

- Java 25 の実行環境（JRE または JDK）。macOS・Windows・Linux で動きます。

## インストールと確かめ方

1. 下の Assets から `feature-scale-analyzer-0.1.5.jar` と `feature-scale-analyzer-0.1.5.jar.sha256` を、同じディレクトリに落とします。
2. SHA-256 で確かめます。
   - Linux：`sha256sum -c feature-scale-analyzer-0.1.5.jar.sha256`
   - macOS：`shasum -a 256 -c feature-scale-analyzer-0.1.5.jar.sha256`
   - Windows（PowerShell）：`Get-FileHash feature-scale-analyzer-0.1.5.jar -Algorithm SHA256` の値と、`.sha256` の先頭の値を比べます。
   - SHA-256：`a2fe014f7aa1c5f6dd0cec71ffe0d1145b198824add08f9b592deecf63b8f3cf`
3. 起動を確かめます：`java -jar feature-scale-analyzer-0.1.5.jar --version`（`fsa 0.1.5` と出ます）

使い方は [README](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/README.md) を見てください。

## ライセンス

Apache License 2.0

---

## English

### Fixed

- **Help text of `--output-dir` in `report --help`**
  - 0.1.4 said "default: the same output directory as the source run", but the actual default is the parent directory of `--run-dir` (they differed when the source run directory had been moved).
  - The help now reads that the default is the parent directory of `--run-dir`. How the output directory is chosen has not changed.
  - The same mistake in the [report guide](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/docs/report-guide.en.md) was also fixed.

### Dependency updates

- The bundled guava is now 33.8.0-jre (and error_prone_annotations 2.52.0 transitively). Both are Apache License 2.0. `NOTICE` and the list of bundled libraries were updated.
- commons-lang3, used only at build time, is now 3.22.0 (it is not in the distribution).

### Other changes

- **Design document**: `docs/specification.md` was replaced by the [design document (docs/spec/en/)](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/docs/spec/en/00-README.md) and its [Japanese version (docs/spec/ja/)](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/docs/spec/ja/00-README.md), organized by chapter from purpose and constraints to external specification, processing rules, internal design, and development and release practices.

### Checking that results do not change

- The sources at tag `v0.1.4` were analyzed with the 0.1.4 JAR and the 0.1.5 JAR. Apart from the tool version and start time, all outputs (19 files of intermediate data, results and report.md) were identical.
- [`samples/self-analysis/`](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/tree/v0.1.5/samples/self-analysis) was measured again with 0.1.5. The values are the same as 0.1.4 (UNREACHED code 103.87, 0.7%).

### Install and verify

1. Download `feature-scale-analyzer-0.1.5.jar` and `feature-scale-analyzer-0.1.5.jar.sha256`.
2. Verify the JAR with `sha256sum -c`, `shasum -a 256 -c` or `Get-FileHash`.
   - SHA-256: `a2fe014f7aa1c5f6dd0cec71ffe0d1145b198824add08f9b592deecf63b8f3cf`
3. Run `java -jar feature-scale-analyzer-0.1.5.jar --version`. It prints `fsa 0.1.5`.

A Java 25 runtime is required. See the [README](https://github.com/agwlvssainokuni/java-feature-scale-analyzer/blob/v0.1.5/README.en.md).

### License

Apache License 2.0
