# Functional Specification — u4-inputs（入力の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U4 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR1.1〜FR1.7・NFR10）、`inception/domain-design/components.md`（ProjectScanner・DefinitionLoader・Cli）、`inception/contract-design/contract-summary.md`（C4・C7・E1〜E4）。回答は `functional-design-questions.md`（Q1〜Q6）。規則は `rules.md`、エンティティは `entities.md`。

## 1. この Unit で仕上げるもの

| 部品 | u1 の最小版 | u4 で仕上げる |
|---|---|---|
| ProjectScanner | 対象ルートを1つのモジュール、既定の除外は `build`・`target`・`src/test` だけ | Maven / Gradle のモジュールの検出（BR1.1〜BR1.4）、モジュールの名前と選択（BR1.5・BR1.6）、除外の glob（BR2.1）、テストコードの場所（BR2.2） |
| DefinitionLoader | YAML のエントリポイント定義、最初の誤り1つ | JSON のエントリポイント定義（BR3.1）、知らない項目と重複の検出（BR3.2）、正規形の誤りの直し方（BR3.4）、安全な読み込みの仕上げ（BR3.5）、基盤コード定義の YAML / JSON / CSV（BR4） |
| Cli（設定） | 引数だけ | 設定ファイル（E4）と優先順位（BR5）、入力の誤りのまとめての報告（BR6） |

C4 のインターフェースは変えません。`DefinitionLoader.loadPlatformRules(Path)` は契約にあり、u4 で実装します。

## 2. ワークフロー

### WF1 analyze の入力の確かめ（BR6.2 の順）

1. 引数を読む（picocli）。引数の形の誤り（知らないオプションなど）は入力の誤り。
2. `--config` があれば設定ファイルを読む（BR3.5・BR5.3）。
3. キーごとに値を決め、出どころを記録する（BR5.1・BR5.2）。依存 JAR のディレクトリを展開する（BR5.5）。必須の値を確かめる（BR5.4）。ここまでの誤り（引数と設定）を合わせて最大 20 件を表示して終了コード 1。
4. エントリポイント定義を読む（BR3）。`--platform` があれば基盤コード定義を読む（BR4）。2つのファイルの誤りを合わせて最大 20 件を表示して終了コード 1（BR6.1）。
5. モジュールを検出して選ぶ（BR1）。知らないモジュールの名前は入力の誤り。
6. ここまで通ってから、実行のディレクトリを作る（以降は u1〜u3 の流れ）。

### WF2 モジュールの検出（BR1）

1. 対象ルートを確かめる（ない・ディレクトリでない・読めないは入力の誤り。u1 のとおり）。
2. `pom.xml` があれば `<modules>` を入れ子にたどる。`settings.gradle(.kts)` があれば `include` の文字列を拾う。どちらもなければ "." だけ（SINGLE_MODULE）。
3. 見つけたモジュールを modulePath の辞書順に並べ、"." を必ず含める。
4. `--module` で絞り、`--exclude-module` で外す（入れ子を含む）。

### WF3 ファイルの列挙（BR2）

1. 対象ルートから辿る。除外の glob に当たるディレクトリとファイルは辿らない。
2. 各ファイルについて、含む最も深いモジュールを決める。そのモジュールが除外されていれば列挙しない。
3. そのモジュールのディレクトリからの相対パスで、テストコードかを決める。`--include-tests` がなければテストコードは列挙しない。
4. 実際のパスが同じものは1回だけにし、相対パスの辞書順に並べる。

## 3. 状態の移り変わり

### ST1 Gradle の settings の読み取り（BR1.3）

```mermaid
stateDiagram-v2
    [*] --> Scan
    Scan --> IncludeCall: "include" の語を見つけた
    IncludeCall --> Literal: 引数が文字列（$ を含まない）
    IncludeCall --> Incomplete: 引数が文字列以外
    Literal --> IncludeCall: "," の後に続く引数
    Literal --> Scan: 呼び出しの終わり
    Incomplete --> Scan: 警告を1件残す
    Scan --> Incomplete: projectDir の付け替え・includeBuild を見つけた
    Scan --> [*]: 本文の終わり
```

テキストでの説明：コメントを除いた本文を読み、`include` の呼び出しの引数を1つずつ見ます。文字列の値はモジュールにし、文字列以外の引数、`projectDir` の付け替え、`includeBuild` を見つけたら、MODULE_DETECTION_INCOMPLETE の警告を（ファイルにつき1件）残して読み続けます。

## 4. エンティティの関係（entities.md からの写し）

```mermaid
erDiagram
    Module ||--o{ SourceFile : "modulePath"
    FeatureDefinition }o--o{ MethodUnit : "entrypoints（MethodSelector）"
    PlatformRule }o--o{ MethodUnit : "当てはまる（u5 が当てはめる）"
    EffectiveSettings ||--|| Run : "1回の実行"
```

テキストでの説明：モジュール1つに0個以上のファイルが属します。機能とメソッドは、エントリポイントの指定を通して多対多です。基盤コードの規則は、u5 の AllocationEngine がメソッドやファイルに当てはめます。実際に使った設定は、1回の実行に1つ対応します。

## 5. 規則の要約（rules.md からの写し）

| 群 | 内容 |
|---|---|
| BR1 | ファイルを読むだけでモジュールを検出（Maven は入れ子、Gradle は include の文字列）、名前は相対パス、選択と除外は入れ子を含む |
| BR2 | 除外の glob は既定に足す、テストコードは `src/test`・`src/test*`・`src/*Test`、同じファイルは1回 |
| BR3 | エントリポイント定義は YAML / JSON、知らない項目・重複は誤り、正規形の誤りに直し方、安全な読み込み |
| BR4 | 基盤コード定義は YAML / JSON / CSV、粒度と当て方の組、id は並びの番号、当てはまるのは書いた順で最初の1つ |
| BR5 | 引数 > 設定ファイル > 既定値（並びは置き換え）、パスの解き方、値の確かめ、必須の値 |
| BR6 | 誤りは最大 20 件まとめて、ファイル・行・項目・理由・直し方、出力ディレクトリは作らない |

## 6. テストのフィクスチャ

| フィクスチャ | 中身 | 確かめること |
|---|---|---|
| `maven-multi` | 親の pom.xml、`core`・`web`・`web/api`（入れ子）の pom.xml、各 `src/main/java` と `src/test/java` | 全モジュールの検出、入れ子、最も深いモジュールへの帰属、`--exclude-module web` で `web` と `web/api` が外れる（FR1.1） |
| `gradle-multi` | `settings.gradle.kts`（`include(":core", ":web:api")`）、`settings.gradle`（Groovy の `include 'core'`）の2種類 | 文字列の include の検出、":web:api" → `web` と `web/api`、文字列の中の `//` をコメントにしない、変数を使う include で警告（FR1.1） |
| `build-package` | `src/main/java/com/example/build/Foo.java` | 既定の除外で外れ、EXCLUDED_BY_DEFAULT の INFO が残る（BR2.1） |
| `classpath` | JAR 2つと JAR でないファイル、入れ子のディレクトリの JAR | ディレクトリの直下の JAR だけが辞書順に入る、JAR でないファイルの直接の指定は入力の誤り（BR5.5） |
| `plain` | ビルド定義のないディレクトリ | "." の1つだけ、SINGLE_MODULE（FR1.1） |
| `test-and-generated` | `src/test`・`src/integrationTest`・`src/testFixtures`・`build/generated` にファイル | 既定でどれも入らない、`--include-tests` でテストだけ入り `build/generated` は入らない（FR1.5） |
| 定義ファイル | 同じ内容のエントリポイント定義（YAML / JSON）、基盤コード定義（YAML / JSON / CSV） | 形式によらず同じ結果（FR1.2・FR1.3）、多対多（FR1.2）、ファイル glob・パッケージ・メソッドの混在（FR1.3） |
| 壊れた入力 | featureId の欠落、知らない項目、タグ・別名、21 件以上の誤り、壊れた pom.xml | ファイル・行・項目・直し方、最大 20 件と「ほかに N 件」、終了コード 1、出力ディレクトリを作らない（FR1.6・NFR10） |
| 設定ファイル | 按分方式 EQUAL_REACH の設定ファイルと、引数の CALL_COUNT | 引数が優先し、出どころが argument と記録される（FR1.4） |
| オーバーロード | `save(String)` と `save(String,int)` | `#save` で両方、`#save(java.lang.String)` で1つ（FR1.7） |

フィクスチャの `.java` にはライセンスヘッダーと `package` の行を付け、整形はしません（team.md の Code Style）。

## 7. この Unit で作らないもの

- 基盤コードの規則をメソッドやファイルに当てはめて行を基盤枠に入れること（u5 の AllocationEngine、FR4.1）。u4 は規則の意味（BR4.6）を決めて、読み込んで渡すまで。
- `report` と `suggest-entrypoints` のコマンドへの設定のつなぎ込み（u5・u6）。設定を決める部品は共通で使えるように作る。
- 依存 JAR（`--classpath`）を使った型の解決（u3）。u4 はパスを確かめ、ディレクトリを展開して（BR5.5）EffectiveSettings に入れるまで。
