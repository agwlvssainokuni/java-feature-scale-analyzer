# AI-DLC State Tracking

## Project Information
- **Project**: # 機能別コード規模計測ツール（Feature Scale Analyzer）仕様書 ## 1. 目的と概要 Java 25（LTS）・Spring Boot 4.2 の Maven / Gradle マルチモジュール構成を対象に、**機能ごとの実際のコード規模**を算出するCLIツールをJavaで実装する。 単純なファイル単位の `cloc` 集計では、1ファイルに複数機能の処理が混在するケースや、共通・基盤コードの扱いを正確に反映できない。そのため、以下の **3段階パイプライン** で計測・解析・集計を行う。 - **第1段階（①）：** メソッド／ファイル単位の規模計測（`code` / `comment` / `blank` と、メソッド内・メソッド外・直前コメント／空行の帰属分類） - **第2段階（②）：** 機能エントリポイントからのコールグラフ抽出・到達集計（機能ごとの利用メソッド・呼び出し回数・到達種別） - **第3段階（③）：** ①・②の中間データと「基盤コードINPUT」に基づく機能別規模の按分・合算、および複数フォーマット出力 --- ## 2. 技術スタック・前提条件 - **言語・ランタイム：** Java 25（LTS） - **ビルドツール：** Maven / Gradle マルチモジュール対応（解析対象リポジトリが Maven / Gradle いずれでも指定できるようにする） - **対象フレームワーク：** Spring Boot 4.2（DI、Controller / Listener / Batch 等のエントリポイント） - **AST解析：** JavaParser（または Spoon 等、Java 25 構文・テキストブロック・ラムダ・無名クラスに対応したもの）を推奨。必要に応じバイトコード補助も検討可能な設計にする。 --- ## 3. 入力仕様（INPUT） ### 3.1 必須・基本入力 1. **対象リポジトリ／モジュールパス：** 解析対象のルートディレクトリ、および対象モジュール一覧（または全サブモジュール自動検出＋除外指定）。 2. **機能エントリポイント定義（JSON / YAML 等）：** - 機能ID（`featureId`）と、その機能の起点となるクラス・メソッド（例：Controller、Batch Job、Event Listener 等）のマッピング。 - 1つの機能に複数のエントリポイントが紐づくケース、1つの起点に複数機能が関連するケースに対応できる構造とする。 ### 3.2 任意（推奨）入力：基盤コード定義（Platform / Shared Base） - 機能規模には按分せず、**「基盤・共通枠」として独立集計**する対象を明示指定するファイル（JSON / YAML / CSV 等）。 - **指定粒度（混在可）：** - ファイル単位（パス・globパターン） - クラス単位（FQCN・パッケージ／サフィックス／アノテーション等のパターン） - メソッド単位（クラス＋メソッドシグネチャ等） ### 3.3 実行オプション（CLI引数・設定ファイル） - 出力ディレクトリ（`--output-dir`） - 出力フォーマット指定（`--format jsonl,csv,md` 等、複数選択可能） - 計測ルールバージョン（`--ruleset-version`） - 按分モード指定（例：到達機能数での均等割り `EQUAL_REACH`、静的呼び出し回数比 `CALL_COUNT` 等） - 除外パターン（自動生成コード、`build/`、`target/`、テストコードの扱い等） --- ## 4. 第1段階（①）：規模計測仕様 ### 4.1 `cloc` 互換の行分類（`CODE` / `COMMENT` / `BLANK`） 各 `.java` ファイルについて、文字列リテラル（`"..."`、`"""..."""` テキストブロック、エスケープ `\"`）やコメント（`//`、`/* ... */`）を考慮した状態機械（ステートマシン）で行を分類する。 - `BLANK`：空白文字（スペース・タブ・改行）のみの行 - `COMMENT`：コメント記号・コメント文のみの行（`cloc` 準拠） - `CODE`：上記以外の実コード行（1行内に `CODE` と `COMMENT` が混在する場合は `CODE` として扱う等、基準を明文化し一貫させる） ### 4.2 メソッド内・メソッド外の6バケット分類と整合性 1つの `.java` ファイルの全行を、漏れ・重複なく以下の6バケットに分類し、**ファイル全体の `code` / `comment` / `blank` 合計と完全一致させる**。 - **メソッド内：** 1. メソッドのコード行 2. メソッドの空行 3. メソッドのコメント行 - **メソッド外（メソッドに紐づかない行）：** 4. メソッド外のコード行（`package`、`import`、クラス宣言、フィールド宣言、コンストラクタ・初期化ブロック等 ※扱いは設定・仕様で明示） 5. メソッド外の空行 6. メソッド外のコメント行 ### 4.3 コメント・空行の「直後コード帰属」ルール - **基本原則：** コメント行および空行は、**原則として直後のコード（メソッド・処理ブロック等）に属する**として扱う。 - **メソッド直前のコメント・空行：** メソッド宣言（またはアノテーション）の直前に置かれたコメント・空行は、そのメソッドに紐づく行として計数できること（直前メソッドとの境界・連続空行の扱い・ファイル末尾など後ろにコードがない行の扱い「所属先なし／未帰属枠」を明確に定義すること）。 - **整合性：** どのバケットに振り分けても、ファイル単位の総行数（`code`、`comment`、`blank`）と矛盾しないようにする。 ### 4.4 フレームワーク暗黙利用要素の識別 静的コールグラフ上で呼び出し元が直接見えにくい要素にフラグ（`implicitRole` 等）を付与できるようにする。 - `GETTER_SETTER` - `INJECT_CONSTRUCTOR`（Spring DI コンストラクタ等） - `ENTRY_POINT` - `NORMAL` --- ## 5. 第2段階（②）：機能ごとの利用メソッド・呼び出し関係解析 ### 5.1 コールグラフと到達集計 - 機能エントリポイントから開始し、メソッド呼び出し（直接・推移的）を辿り、**機能ごとに到達可能なメソッド一覧**と**静的呼び出し回数**を集計する。 - マルチモジュール間の参照も解決・追跡できるようにする。 ### 5.2 ラムダ式・無名クラスの扱い - **基本ルール：** ラムダ式（`LambdaExpr`）や無名クラス（`ObjectCreationExpr` 等）の内部で行われるメソッド呼び出しは、**原則としてそれを囲っているメソッド（エンクロージングメソッド）からの呼び出し**として扱い、到達が途切れないようにする。 - 頻出する関数型インターフェースやラッパー処理（`Stream`、`Optional`、`CompletableFuture`、Spring のテンプレート・リスナー等）についても、必要に応じて呼び出しエッジを補完できる拡張ポイントを設ける。 ### 5.3 DI・getter/setter・未到達／未解決の扱い - **getter/setter・インジェクションコンストラクタ：** 呼び出し元（in-degree）が0でもデッドコードと即断せず、`IMPLICIT_CLASS_FALLBACK` 等として**そのクラス（ファイル）に関わる機能へ紐づける**（または共用枠へ回す）ルールを適用する。 - **未到達・未解決メソッド：** どの機能エントリポイントからも到達しないメソッドや、動的呼び出し等で解決できなかったエッジは黙って破棄せず、フラグ付きで記録し、集計の透明性を保つ。 --- ## 6. 第3段階（③）：按分・合算と出力仕様 ### 6.1 基盤コードの除外・別枠集計 - **基盤コードINPUT** に該当するファイル・クラス・メソッドは、機能ごとの規模には按分せず、**`PLATFORM`（基盤・共通枠）** として独立集計する。 ### 6.2 機能別規模の算出（按分） - 基盤コード以外の対象について、①の規模データと②の利用状況・呼び出し回数をもとに機能ごとの規模を算出する。 - 按分方式（到達機能数での均等割り、呼び出し回数比等）を切り替えられる設計とし、**「各機能の合計 ＋ 基盤・共通枠 ＋ 未到達／未帰属枠」が全体総量と整合する**ようにする。 ### 6.3 中間成果物（①・②）と最終結果（③）の保存・複数フォーマット対応 - **①・②の中間データ：** 後からの再計算・検証・ルール変更ができるよう、構造化された **JSON Lines（`.jsonl`）** または **JSON** で保存する（`runId`、`rulesetVersion`、行番号・シグネチャ・到達経路・フラグ等を含める）。 - **複数出力フォーマット選択：** 共通の内部データモデルから、以下のフォーマットを CLI オプション等で選択・複数出力できるようにする。 - `jsonl` / `json`（解析・再計算・詳細確認用） - `csv`（表計算・BI・スクリプト連携用） - `md`（Markdownサマリレポート：機能別規模一覧、基盤枠、未到達・要確認サマリ等） --- ## 7. 実装・テスト方針の要望 - **パッケージ構成：** 計測（①）、コールグラフ・到達解析（②）、按分・集計（③）、フォーマッタ（`jsonl` / `csv` / `md`）、CLIエントリポイントを疎結合に分離すること。 - **単体・結合テスト：** - 文字列・テキストブロック・コメント・空行の境界テスト、および「内訳合計＝ファイル総量」の整合性テスト。 - ラムダ式・無名クラス・DI／getter・setter の到達テスト。 - 基盤コードINPUT指定時に機能規模へ按分されず別枠集計されるテスト。 - まずは小規模なサンプル（マルチモジュール構成のテストフィクスチャ）で end-to-end 動作を確認できるようにして納品してほしい。
- **Project Description Source**: project-description.json
- **Project Type**: Greenfield
- **Project Type Source**: workspace scan
- **Scope**: mvp
- **Start Date**: 2026-11-28T10:08:31Z
- **Question Id**: 550f0611
- **State Version**: 8
- **Active Agent**: aidlc-architect-agent
- **Worktree Path**:
- **Bolt Refs**:
- **Practices Affirmed Timestamp**: 2026-11-28T11:49:14Z

## Scope Configuration
- **Stages to Execute**: 0.1 (workspace-scaffold), 0.2 (workspace-detection), 0.3 (state-init), 1.1 (intent-capture), 1.3 (feasibility), 1.4 (scope-definition), 1.6 (rough-mockups), 2.2 (practices-discovery), 2.3 (requirements-analysis), 2.4 (user-stories), 2.5 (refined-mockups), 2.6 (domain-design), 2.7 (units-generation), 2.8 (contract-design), 2.9 (delivery-planning), 3.1 (functional-design), 3.2 (nfr-requirements), 3.3 (nfr-design), 3.4 (infrastructure-design), 3.5 (code-generation), 3.6 (build-and-test), 3.7 (ci-pipeline)
- **Stages to Skip**: 1.2 (market-research), 1.5 (team-formation), 1.7 (approval-handoff), 4.1 (deployment-pipeline), 4.2 (environment-provisioning), 4.3 (deployment-execution), 4.4 (observability-setup), 4.5 (incident-response), 4.6 (performance-validation), 4.7 (feedback-optimization), 2.1 (reverse-engineering — greenfield)
- **Depth**: Standard
- **Test Strategy**: Standard
- **Review Override**: 
- **Guard Policy**: off (from scope mvp)
- **Sensors**: on (from scope mvp)
- **Learnings**: on (from scope mvp)
- **Summary Confirmation**: on (from scope mvp)
- **Plan Approval**: on (from scope mvp)
- **Collaborators**: off (from scope mvp)

## Workspace State
- **Project Root**: .
- **Languages**: Unknown
- **Frameworks**: Unknown
- **Build System**: Unknown

## Execution Plan Summary
- **Total Stages**: 22
- **Completed**: 13
- **In Progress**: functional-design

## Runtime State
- **Revision Count**: 3
- **Construction Checkpoints**: enabled
- **Construction Iteration**: unit-major
- **Construction Execution**: serial

- **Construction Verification Command**: ./gradlew check




- **Unit Ownership**: solo

- **Skeleton Stance**: on
















































































































- **Active Unit**: u7-packaging

- **Unit Stage**: infrastructure-design

- **Unit State**: in-progress

## Phase Progress
<!-- Status values: Pending, Active, Verified, Skipped -->

- **Initialization**: Verified
- **Ideation**: Verified
- **Inception**: Verified
- **Construction**: Active
- **Operation**: Skipped

## Stage Progress
<!-- Checkbox states: [ ] not started, [-] in progress, [?] awaiting approval (gate open), [R] revising (user rejected gate), [x] completed, [S] skipped via --stage/--phase jump -->

### INITIALIZATION PHASE
- [x] workspace-scaffold — EXECUTE
- [x] workspace-detection — EXECUTE
- [x] state-init — EXECUTE

### IDEATION PHASE
- [x] intent-capture — EXECUTE
- [ ] market-research — SKIP
- [x] feasibility — EXECUTE
- [x] scope-definition — EXECUTE
- [ ] team-formation — SKIP
- [x] rough-mockups — EXECUTE
- [ ] approval-handoff — SKIP

### INCEPTION PHASE
- [ ] reverse-engineering — SKIP
- [x] practices-discovery — EXECUTE
- [x] requirements-analysis — EXECUTE
- [S] user-stories — EXECUTE
- [S] refined-mockups — EXECUTE
- [x] domain-design — EXECUTE
- [x] units-generation — EXECUTE
- [x] contract-design — EXECUTE
- [x] delivery-planning — EXECUTE

### CONSTRUCTION PHASE
- [-] functional-design — EXECUTE
- [ ] nfr-requirements — EXECUTE
- [ ] nfr-design — EXECUTE
- [ ] infrastructure-design — EXECUTE
- [ ] code-generation — EXECUTE
- [ ] build-and-test — EXECUTE
- [ ] ci-pipeline — EXECUTE

### OPERATION PHASE
- [ ] deployment-pipeline — SKIP
- [ ] environment-provisioning — SKIP
- [ ] deployment-execution — SKIP
- [ ] observability-setup — SKIP
- [ ] incident-response — SKIP
- [ ] performance-validation — SKIP
- [ ] feedback-optimization — SKIP

## Current Status
- **Lifecycle Phase**: CONSTRUCTION
- **Current Stage**: functional-design
- **Next Stage**: nfr-requirements
- **Status**: Running
- **Last Updated**: 2026-11-29T03:52:04Z

- **Construction Autonomy Mode**: autonomous

## Session Resume Point
- **Last Completed Stage**: delivery-planning
- **Next Action**: Execute Functional Design
- **Pending Artifacts**: none
