# Code Summary — u6-entrypoint-suggester（エントリポイント候補の抽出）

計画：`code-generation-plan.md`（10 ステップ、すべて完了）。コミット：b8b9783〜a92dad4（ステップごとに 1 つ、`main`、push は未実施）。

## 結果

- `./gradlew check` が手元（macOS）で成功。テスト 476 件（失敗・飛ばしなし）、行カバレッジ 92.4%（`cherry.fsa.suggest` は 93.9%）。Spotless・Error Prone・依存の確認も成功。品質の目標は緩めていない。新しい依存なし。
- FR6.1 の受け入れ基準：`suggest-basic` のひな形を直さずに `analyze` に渡して終了コード 0。`suggest-none` は「候補なし」・空のひな形（`features: []`）・終了コード 0。

## 作ったもの

| 部品 | 中身 |
|---|---|
| `cherry.fsa.suggest`（新規） | 公開：`EntrypointSuggester`（C6 の形、`create(String toolVersion)`）・`EntrypointCandidate`・`TriggerKind`。非公開：`AnnotationCatalog`・`CandidateFinder`・`FeatureIdNamer`・`MappingDescriber`・`TemplateWriter`・`TemplateFileWriter`・`FileOps`・`DefaultEntrypointSuggester` |
| `cli/SuggestEntrypointsCommand`（新規） | `suggest-entrypoints` の流れと表示。`FsaCommand` のサブコマンドに追加 |
| `app/FsaConfiguration` | `EntrypointSuggester.create(ToolVersion.current())` と、実行ごとに作り直すコマンドの登録 |
| `messages` | `SUGGEST_*` の鍵 5 つと日本語の文言 |
| テスト | 単体 44 件、コマンド 6 件、end-to-end 6 件、ArchUnit の許可表に `suggest → {core, structure, scan}` |
| フィクスチャ | `src/test/resources/fixtures/suggest/` の `suggest-basic`・`suggest-composed`・`suggest-edge`・`suggest-none` |

## 設計の細部で決めたこと

- **説明**：パスを読めたら `<HTTP のメソッド> <パス>`。RequestMapping に method がなければ `@RequestMapping <パス>`、method が並びなら最初。パスの属性がどちらにもなければ `/`。定数などで読めなければ `@<アノテーションの単純名>` だけ。ほかの種類はアノテーションの単純名、Runner は `CommandLineRunner` / `ApplicationRunner`。
- **機能 ID**：`_2` などの番号は、ほかの候補がそのまま持つ ID を先に押さえてから振る。切り詰めの後ろに残る `_` を除くので 63 文字のこともある。英数字が1つもなければ `FEATURE`。
- **候補にする種類**：`MethodUnit.Kind.METHOD` だけ（コンストラクタとアノテーション型の要素を除く）。
- **一時ファイル**：`.fsa-suggest-<16 桁の 16 進>.tmp`、重なれば作り直す（最大 16 回）。消せなかったときの警告はコードに書いた日本語（`suggest` は `messages` に依存できないため）。
- **`--output`**：`EffectiveSettings` に項目を足さず、コマンドの中で作業ディレクトリから解く。出力先の確かめは解析の前と、書くとき（上書きしない書き方）の2回。
- **ソースの読み込み**：`AnalyzeCommand.classify` を package-private の static にして共用（ArchUnit の入口の規則を変えずに済む）。
- **計画とのずれ**：`EntrypointSuggester.create` と `DefaultEntrypointSuggester` は Step 1 でなく Step 7 で足した（仮の実装を置かないため）。

## 前の Unit のテストの変更

- `AnalyzeCommandTest` の picocli の factory に `SuggestEntrypointsCommand` を作る分岐を足した（組み立ての変更だけ。期待値は変えていない）。前の Unit のテストの期待値は1件も変えていない。

## 残っている課題

- 3 OS の CI は push していないため未確認（長いファイル名・ハードリンクの経路のテストも macOS だけで確認）。
- `--lang en` は受け付けるが表示は日本語（英語の文言は u5）。
- 約10万行での性能（analyze より短い時間）は Build and Test で測る。
