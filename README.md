# Feature Scale Analyzer（fsa）

[English](README.en.md)

Java のプロジェクトのソースコードを読み、**機能ごとのコードの規模**（code・comment・blank の行数）を計測するコマンドラインのツールです。
機能の起点（エントリポイント）から呼び出しをたどって、各メソッドの行を機能へ按分し、
「各機能の合計 ＋ 基盤・共通枠 ＋ 未到達・未帰属・解析不可の枠 ＝ 全体総量」が成り立つことを確かめて出力します。

- 解析は手元の PC だけで完結します。実行時にネットワークへ接続せず、解析対象のコードや結果を外部へ送りません。
- 解析対象のビルド（Maven・Gradle）は実行しません。ソースと、指定した依存 JAR を読むだけです。
- Java 25 までの構文に対応します。

> 初版は 0.1.0 です。1.0.0 までは、コマンドのオプション・定義ファイル・出力の形に互換のない変更が入ることがあります。

## 必要なもの

- Java 25 の実行環境（JRE または JDK）。配布物には Java を含みません。
- macOS・Windows・Linux で動きます（3 つの OS の CI で `java -jar` の起動を確かめています）。
- メモリ：約 10 万行のプロジェクトを、JVM の既定の最大ヒープ（16 GB の PC で約 4 GB）のまま解析できます。

## インストール

1. GitHub の Releases から、`feature-scale-analyzer-<版>.jar` と `feature-scale-analyzer-<版>.jar.sha256` を同じディレクトリに落とします。
2. SHA-256 で JAR を確かめます。

   ```bash
   # Linux
   sha256sum -c feature-scale-analyzer-0.1.5.jar.sha256
   # macOS
   shasum -a 256 -c feature-scale-analyzer-0.1.5.jar.sha256
   ```

   ```powershell
   # Windows（PowerShell）：表示された値が .sha256 の先頭の値と同じことを確かめる
   Get-FileHash feature-scale-analyzer-0.1.5.jar -Algorithm SHA256
   Get-Content feature-scale-analyzer-0.1.5.jar.sha256
   ```

3. 起動を確かめます。

   ```bash
   java -jar feature-scale-analyzer-0.1.5.jar --version
   ```

以下では `java -jar feature-scale-analyzer-<版>.jar` を `fsa` と書きます。

ソースから作るときは、リポジトリで `./gradlew bootJar` を実行すると `build/libs/feature-scale-analyzer-<版>.jar` ができます（Windows は `gradlew.bat bootJar`）。

## 3つのコマンド

| コマンド | すること |
|---|---|
| `fsa analyze` | プロジェクトを解析し、機能別のコード規模を出力する |
| `fsa report` | 保存済みの中間データから、按分と出力だけをやり直す（ソースは読み直さない） |
| `fsa suggest-entrypoints` | アノテーションからエントリポイントの候補を拾い、エントリポイント定義のひな形（YAML）を出力する |

すべてのオプションは `fsa --help`・`fsa <コマンド> --help` で見られます。値は「引数 ＞ 設定ファイル ＞ 既定値」の順に決まります。

### 例

```bash
# 1. エントリポイント定義のひな形を作る（既にあるファイルは上書きしない）
fsa suggest-entrypoints --project-root ../target-repo --output entrypoints.yaml

# 2. ひな形を直してから解析する
fsa analyze --project-root ../target-repo --entrypoints entrypoints.yaml --platform platform.yaml

# 3. 按分の方式や出力の形式・言語を変えて、出力だけをやり直す
fsa report --run-dir fsa-out/20261128T100000Z-1a2b3c4d --allocation CALL_COUNT --format json,md --lang en
```

### analyze の主なオプション

| オプション | 意味 | 既定 |
|---|---|---|
| `--project-root` | 解析するプロジェクトのルート（必須） | — |
| `--entrypoints` | エントリポイント定義（必須） | — |
| `--platform` | 基盤コード定義 | なし |
| `--config` | 設定ファイル | なし |
| `--output-dir` | 出力先 | `./fsa-out` |
| `--format` | `jsonl`・`json`・`csv`・`md` のカンマ区切り | `jsonl,csv,md` |
| `--allocation` | 按分の方式 `EQUAL_REACH` か `CALL_COUNT` | `EQUAL_REACH` |
| `--ruleset-version` | ルールのバージョン（出力に記録する） | `1.0` |
| `--lang` | レポートとターミナル表示の言語 `ja` か `en` | `ja` |
| `--include-tests` | テストコード（`src/test` など）も数える | 数えない |
| `--module` / `--exclude-module` | 対象にする・外すモジュール（くり返し指定できる） | すべて |
| `--exclude` | 外すパターン（glob。既定の `**/build/**`・`**/target/**` に足す） | — |
| `--classpath` | 型の解決に使う依存 JAR か、そのディレクトリ（直下の `*.jar`）。OS のパスの区切りで並べる | なし |
| `--verbose` | 詳しいログを標準エラーに出す | 出さない |

按分の方式：

- `EQUAL_REACH`：複数の機能が到達したメソッドの行を、到達した機能の数で等しく分けます。
- `CALL_COUNT`：その機能からの呼び出しの回数の比で分けます（起点のメソッドとクラス単位で紐づけたメソッドは、回数に 1 を足します）。

## 定義ファイルと設定ファイル

### エントリポイント定義（YAML / JSON）

```yaml
schemaVersion: "1.0"
features:
  - featureId: ORDER_PLACE          # 英数字・_・-（1〜64 文字）。ファイルの中で一意
    description: 受注登録            # 任意
    entrypoints:
      - method: cherry.app.order.OrderController#place(cherry.app.order.OrderForm)
      - method: cherry.app.order.OrderBatch#run    # 引数を省くと、同じ名前のすべてのオーバーロード
  - featureId: ORDER_CANCEL
    entrypoints:
      - method: cherry.app.order.OrderController#cancel
```

メソッドは `<型の FQCN>#<名前>(<引数の型の FQCN をカンマ区切り>)` で書きます。同じメソッドを複数の機能に書いてもかまいません。
`suggest-entrypoints` が出すひな形は、直さずにそのまま `analyze` に渡せます。

### 基盤コード定義（YAML / JSON / CSV）

機能へ按分せず「基盤・共通枠（PLATFORM）」に入れるコードを決めます。1 つの行は、書いた順で最初に当てはまった規則に数えます（ファイル単位の規則を先に見ます）。

```yaml
schemaVersion: "1.0"
rules:
  - id: common-util                       # 任意。省略すると rule-<番号>
    file: "**/common/**/*.java"           # ファイル単位（glob、区切りは "/"）
  - class: { package: cherry.app.common } # クラス単位：package・fqcn・suffix・annotation のどれか1つ
  - class: { suffix: Util }
  - class: { annotation: org.springframework.context.annotation.Configuration }
  - method: cherry.app.order.OrderService#audit(java.lang.String)   # メソッド単位
```

```csv
id,granularity,matchBy,pattern
common-util,FILE,GLOB,**/common/**/*.java
,CLASS,SUFFIX,Util
,METHOD,SIGNATURE,"cherry.app.order.OrderService#audit(java.lang.String)"
```

### 設定ファイル（YAML / JSON）

キーはオプションの名前から `--` を除いて lowerCamelCase にしたものです。パスは設定ファイルのある場所からの相対で解釈します。知らないキーは入力の誤りになります（書き間違いに気づけるように）。

```yaml
schemaVersion: "1.0"
projectRoot: ../target-repo
entrypoints: ./entrypoints.yaml
platform: ./platform.yaml
outputDir: ./fsa-out
format: [jsonl, csv, md]
allocation: EQUAL_REACH
rulesetVersion: "1.0"
lang: ja
includeTests: false
modules: []
excludeModules: []
exclude: ["**/generated/**"]
classpath: []
```

## 出力の読み方

`analyze` と `report` は、実行のたびに出力先の下へ新しい **実行のディレクトリ** `<出力先>/<実行ID>/`（例：`fsa-out/20261128T100000Z-1a2b3c4d/`）を作ります。既にあるディレクトリは上書きしません。

規模の算出方法・按分の方法・各枠と未解決の呼び出しの理由などの詳しい読み方は、[`docs/report-guide.md`](docs/report-guide.md) にあります。
コマンド・入力の形式・解析と按分の規則・出力の全項目を含む設計書（目的・制約・内部の設計・開発と配布の約束まで）は、[`docs/spec/ja/`](docs/spec/ja/00-README.md) にあります。

| ファイル | 中身 |
|---|---|
| `report.md` | 要約のレポート（`--format` に `md` があるとき） |
| `result/features.*` | 機能ごとの規模（`jsonl`・`csv`） |
| `result/buckets.*` | 枠ごとの規模（PLATFORM・UNREACHED・UNATTRIBUTED・UNPARSED） |
| `result/shares.*` | 按分の明細（メソッド・ファイルごとに、どの機能・枠へどれだけ入ったか） |
| `result/reconciliation.json` | 総量の整合の結果（OK / NG と差）（`--format` によらず必ず書く） |
| `result/result.json` | 上の内容を 1 つにまとめた JSON（`--format` に `json` があるとき） |
| `intermediate/` | 中間データ（JSON Lines）（`--format` によらず必ず書く）。`report` が読み直す。`run.json` に使った設定と各値の出どころ、`diagnostics.jsonl` に診断 |

`report.md` は次の 6 つの節からなります：総量の整合、機能別の規模、基盤・共通枠、未到達・未帰属・解析不可の枠、要確認（未解決の呼び出し・解析できなかったファイルなど）、算出方法（使った設定・ルールのバージョン・ツールの版）。

- 値は分数の正確な値で計算し、整合も正確な値で確かめます。表示は小数第 2 位で四捨五入するため、表示上の合計が全体総量と少し違うことがあり、その差はレポートに注記します。
- csv は UTF-8（BOM なし）・LF・RFC 4180 の引用です。表計算ソフトで式として読まれうる値の先頭には `'` を付けます。
- 標準出力には進み具合（1 段階 1 行）と要約、標準エラーには誤り（何が・どこで・なぜ・どう直すか）を出します。

> 出力と中間データには、ファイルのパスや、呼び出しの式のソースの断片が入ります。置き場所と共有の範囲は利用者が管理してください。

### 終了コード

| コード | 意味 |
|---|---|
| 0 | 正常に終わった |
| 1 | 入力の誤り（オプション・定義ファイル・設定ファイル・中間データの誤り、出力先が既にあるなど） |
| 2 | 総量の整合が取れなかった（結果は出力したうえで終わる） |
| 3 | 予期しない内部エラー |

### サンプル（このツール自身の計測）

[`samples/self-analysis/`](samples/self-analysis/) に、このツール自身のソースを 3 つのコマンドを機能として計測した設定・定義ファイルと出力（`report.md`・`result/`・`intermediate/`）があります。計測のし直し方と結果の読み方は [`samples/self-analysis/README.md`](samples/self-analysis/README.md)（日本語）にあります。

## 既知の限界

- **呼び出しの解決**
  - 受け手の型が `Object`（範囲のない型変数を含む）の呼び出しは、ソースの上書き（`toString`・`equals`・`hashCode` など）へ広げません。そのため、`Object` の型でしか呼ばれない上書きは未到達になります（未解決や診断には出ません）。
  - JDK の型は、実行中の JDK 25 の API で解決します。解析対象が古い Java の版でも、JDK 25 にあるメソッドとして扱います。
  - 自前の解決は、基本の型を広げる変換（`int` → `long` など）を扱わず、あいまい（AMBIGUOUS）にします。`Type::new` は可変長の引数のコンストラクタを選びません。
  - enum 定数の本体の型から enum の static 初期化への呼び出しはつなぎません。
- **ローカルの enum**：メソッドの中で宣言した enum（ローカルの enum。Java 16 から書けます）は、解析器（JavaParser 3.28.2）が構文を受け付けません。そのファイルは解析できず、すべての行が解析不可（UNPARSED）の枠に入ります（`intermediate/files.jsonl` の `parseFailureReason` と、レポートの要確認の節に理由が出ます）。ローカルのクラスと record は解析できます。
- **モジュールの検出**：Maven も Gradle も実行せず、ファイルを読むだけで検出します。Gradle は `include(...)` / `include '...'` に書かれた文字列の値だけを拾います。`projectDir` の付け替え、変数やループで作る指定、`includeFlat` は拾えないので、その旨を警告して見つかったものだけで続けます。必要なら `--module` を使ってください。
- **エントリポイントの候補（suggest-entrypoints）**：拾うのは、Controller のリクエストマッピング付きのメソッド、`@EventListener`・`@TransactionalEventListener`・`@Scheduled`・`@Schedules` のメソッド、`CommandLineRunner`・`ApplicationRunner` を実装したクラスの `run` です（ソースの中の合成アノテーションもたどります）。インターフェースのメソッドに付いたリクエストマッピング、`@Bean` のメソッドがラムダで返す Runner、解析できなかったファイルのメソッドは拾いません。ほかの入口（メッセージのリスナーなど）は定義ファイルに手で書いてください。
- **ひな形の書き出し**：ハードリンクを作れないファイルシステムでは、出力先へ直接書きます（既にあるファイルは上書きしません）。その書き込みの途中でプロセスが強制終了されたときだけ、途中までのファイルが残ることがあります。
- **言語**：`--lang en` はレポートとターミナル表示を英語にしますが、`--help` の文と、入力の誤り・引数の誤り・内部エラーの文は日本語だけです。
- **cloc との違い**：単独の CR（`\r`）を、Java の言語仕様のとおり行の終わりとして数えます。cloc は単独の CR を行の終わりとみなさないため、CR だけで改行したファイルや、CR が混ざったファイルでは行数が違います。
- **値の表示**：誤りの表示の中の値（パスなど）は 200 文字で切ります。長いパスを含む理由は末尾が欠けることがあります。
- **YAML の空の値**：`key:` のような空の値は「値がない」ではなく空の文字列として読みます（形の誤りになることがあります）。

## リリースの手順（メンテナー向け）

1. `main` の CI が 3 つの OS で通っていることを確かめる。
2. `build.gradle.kts` の `version` をリリースの版にしたコミットを `main` に入れる。
3. `git tag v<版>` と `git push origin v<版>` を実行する。タグは `main` の履歴の上のコミットに付ける。
4. リリースのワークフロー（`.github/workflows/release.yml`）が、タグと版の確かめ、3 つの OS の `./gradlew check`、JAR と SHA-256 の作成を通し、Releases の下書きに添付する。
5. 下書きを開き、添付の JAR を落として `sha256sum -c` と `java -jar ... --version` を確かめ、本文（変更点・必要な Java の版・SHA-256 の確かめ方）を書いて公開する。
6. リリースの後は `version` をリリースした版のまま置き、次の変更を始めるときに、その変更を出す版（例：パッチの版を上げた `0.1.5`）へ直接上げる。`-SNAPSHOT` の接尾辞は使わない。

- 公開済みのタグと版は使い回しません。問題があれば新しいパッチの版で直します。利用者は一つ前の版の JAR を使えば戻せます。
- ワークフローの `draft` のジョブが途中で失敗し、添付の欠けた下書きが残ったときは、その下書き（公開していないもの）を GitHub の画面か `gh release delete <タグ> --yes` で消してから、ジョブを再実行してください。

## ライセンス

[Apache License 2.0](LICENSE) で公開しています。Copyright 2026 agwlvssainokuni.

実行可能 JAR に同梱するライブラリ（Apache-2.0・EPL-2.0・MIT）の名前・版・選んだライセンス・入手先は [NOTICE](NOTICE) にあります。
JAR の中では、`META-INF/LICENSE`・`META-INF/NOTICE`、ライセンスの本文 `META-INF/licenses/<ライセンス>.txt`、各ライブラリの jar にあった告知のファイル `META-INF/licenses/<group>/<artifact>/` に入っています。
