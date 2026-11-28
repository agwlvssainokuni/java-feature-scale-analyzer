# Code Summary — u2-size-measurement（規模計測①の完成）

計画：`code-generation-plan.md`（12 ステップ、すべて完了）。コミット：7e13f3d〜f783d15（ステップごとに 1 つ、`main`、push は未実施）。

## 結果

- `./gradlew check --rerun-tasks` が手元（macOS）で成功。テスト 175 件（失敗・飛ばしなし）、行カバレッジ 約 92%（2173/2351）。Spotless（フィクスチャのヘッダーを含む）・Error Prone・依存の確認も成功。品質の目標は緩めていない。
- u1 のテストの期待値は変わらなかった（Step 12）。

## ステップごとの中身

| Step | 中身 | 主なファイル |
|---|---|---|
| 1 | バイト列のフィクスチャを作る道具、境界の場合のフィクスチャ 16 件 | `testing/ByteFixtures.java`、`fixtures/measurement/**` |
| 2 | 5 状態の行の分類、LF・CRLF・CR、BOM、不正な UTF-8（U+FFFD と ENCODING_INVALID）、`hasBom`・`lineTerminators`・`decodedText` | `StateMachineLineClassifier.java`、`FileLineProfile.java` |
| 3 | 読めないファイルを行のない FileLineProfile にして続け、UNPARSED と PARSE_FAILED | `AnalyzeCommand.java`、`FileLineProfile.unreadable(...)` |
| 4 | 構文解析と走査を 64 MB の専用スレッドで行う、入れ子の上限 1000 | `ParserThread.java`、`NestingDepth.java`、`ParsedSources.onParserThread(...)` |
| 5〜6 | 全種類のメソッドの範囲・重なり・6 区分、持ち主の行による帰属 | `MethodCollector.java`、`MethodUnit.java` |
| 7 | 型の名前の解決（BR6.2）、型の情報、シグネチャの一意化と DUPLICATE_SIGNATURE | `TypeCollector.java`、`TypeNameResolver.java`、`TypeUnit.java`、`DiagnosticKind.java` |
| 8 | INJECT_CONSTRUCTOR・GETTER_SETTER、Spring の印（独自の印を推移的に） | `ImplicitRoles.java` |
| 9 | 既定の文字コードの API を禁じる ArchUnit の規則 | `ArchitectureRulesTest.java` |
| 10 | cloc 2.12 との比較、保存した結果と既知の違い（CR だけ・混在の 2 件） | `cloc/ClocComparisonTest.java`、`cloc/expected.csv`、`cloc/known-differences.csv` |
| 11 | Linux の CI に cloc 2.12 を SHA-256 で照らして入れる。Linux は `FSA_REQUIRE_CLOC=true`、macOS・Windows は `FSA_CLOC_LIVE=false` | `.github/workflows/ci.yml` |
| 12 | 全体の確認 | — |

## 設計から外れた点・追加した点

- `FileLineProfile.readFailureReason`（読めなかったときだけ値を持つ）を足した。entities.md にない項目で、BR5.2 と Step 3 の「理由つき」を名前の付いた要素にしたもの。
- `ParsedSources.signatureOf` の引数を `BodyDeclaration<?>` に広げた（ソースの互換あり。コンパクトコンストラクタとアノテーション型の要素のため）。`FileLineProfile` と `MethodUnit` には u1 の形のコンストラクタを残した。C2 のインターフェースは変えていない。
- FQCN が重なったとき、型とそのメソッドの両方に型の開始行の `@<path>:<line>` を付ける。パスの空白は `%20` にする。
- BR6.2 (7) の「オンデマンドの import が 1 つだけならそのパッケージ」は大文字で始まる名前にだけ当てはめる。オンデマンドの import に対する JDK の検索はやめた（BR6.2 のとおり）。
- BR6.3 の Spring の印は Step 7 で実装した（`TypeUnit.isSpringComponent` が必要なため）。

## 残っている課題

- 入れ子の上限 1000 は計画の Assumptions に従う。`nfr-design/security-design.md` 1 の「上限は設けない」「10,000 段で確かめる」と食い違う。
- オンデマンドの import が 2 つ以上あり型がソースにない場合、JDK の型でも名前は書かれたまま残る（BR6.2 のとおり。精度は u3 で仕上げる）。
- u1 の `SourceOnlyCallGraphBuilder` はまだメインのスレッドで構文木を辿る。u3 で `ParsedSources.onParserThread` に移す。
- 3 OS の CI は push していないため未確認。
