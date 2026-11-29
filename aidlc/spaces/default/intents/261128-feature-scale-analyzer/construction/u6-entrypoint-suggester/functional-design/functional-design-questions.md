# Functional Design の質問 — u6-entrypoint-suggester（エントリポイント候補の抽出）

上流の成果物：`inception/units-generation/unit-of-work.md`（U6 の範囲：FR6.1）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`（FR6.1、仮定 A-04）、`inception/domain-design/components.md`（EntrypointSuggester・EntrypointCandidate、ADR-006）、`inception/contract-design/contract-summary.md`（C6、E1 の suggest-entrypoints、E2）。

要件と契約で決まっていること（拾う対象のアノテーションの種類、ひな形は E2 の YAML、出力先に既にファイルがあれば上書きせず終了コード 1、候補なしは空のひな形と終了コード 0）は聞き直しません。要件だけでは決められない点を聞きます。

## Q1. [開発] 候補の機能 ID（仮の値）の付け方

A. クラスの単純名とメソッド名から作る（例：`OrderController#place` → `ORDER_CONTROLLER_PLACE`。英大文字と `_`、64 文字まで）。同じ ID になるものには `_2`・`_3` を付ける (Recommended：ひな形を見て、どの入口かがすぐ分かり、直すときの手がかりになるため。E2 の featureId の決まり（英数字・_・-、1〜64 文字）にも収まる)
B. 連番（`FEATURE_001`・`FEATURE_002` …）
C. リクエストマッピングのパスがあればそれから作る（`GET /orders/{id}` → `GET_ORDERS_ID`）。なければ A
X. Other (please specify)

[Answer]: A

## Q2. [開発] 候補を機能にまとめる単位

A. 1 つの候補のメソッドを 1 つの機能にする（機能ごとに entrypoints が 1 件） (Recommended：機能の分け方は人が決めることで、まとめるのは行を移すだけで済むが、分けるのは元の対応を調べ直す手間がかかるため)
B. 1 つのクラス（Controller など）を 1 つの機能にし、そのクラスの候補のメソッドを entrypoints に並べる
C. リクエストマッピングのパスの先頭（`/orders/...`）ごとに 1 つの機能にまとめる
X. Other (please specify)

[Answer]: A

## Q3. [開発] 拾うアノテーションの範囲（FR6.1、A-04）

A. Spring の標準のもの（`@RequestMapping`・`@GetMapping`・`@PostMapping`・`@PutMapping`・`@DeleteMapping`・`@PatchMapping`、`@EventListener`・`@TransactionalEventListener`、`@Scheduled`）を import から FQCN に解決して拾う。加えて、解析対象のソースの中で、これらを付けた独自のアノテーション（合成アノテーション）も推移的にたどって拾う。`CommandLineRunner` / `ApplicationRunner` は、それを実装したクラスの `run` (Recommended：Spring Boot のアプリでよくある独自の合成アノテーションを取りこぼさず、u2 の Spring の印の見分け方と同じ作りにできるため)
B. Spring の標準のものだけ（合成アノテーションはたどらない）
C. A に加えて、拾うアノテーションを設定ファイルで足せるようにする
X. Other (please specify)

[Answer]: A
