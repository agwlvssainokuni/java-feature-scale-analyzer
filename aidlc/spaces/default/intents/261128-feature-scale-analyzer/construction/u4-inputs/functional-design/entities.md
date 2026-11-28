# Entities — u4-inputs（入力の完成）

上流の成果物：`inception/units-generation/unit-of-work.md`（U4 の範囲）、`inception/units-generation/unit-of-work-story-map.md`、`inception/requirements-analysis/requirements.md`、`inception/domain-design/components.md`（Module・SourceFile・FeatureDefinition・PlatformRule・EffectiveSettings の持ち主）、`inception/contract-design/contract-summary.md`（C1・C4・C7・E1〜E5）。規則は `rules.md`。

u1 で作ったエンティティに、要件で必要な項目を互換のある追加として足します。項目を消したり意味を変えたりはしません。

## Entity Model

```yaml
# source-of-truth: u4-inputs で足す・仕上げるエンティティ
entities:
  - name: Module                     # 持ち主：ProjectScanner
    identifier: modulePath
    changes: 項目と値を追加
    attributes:
      - { name: modulePath, type: string, required: true, constraints: "対象ルートからの相対パス（/ 区切り）。ルートは \".\"（BR1.5）" }
      - { name: buildSystem, type: "enum[MAVEN, GRADLE, NONE]", required: true, note: "値 MAVEN・GRADLE を追加。u1 との互換のため残す。buildSystems の最初の1つ（MAVEN を先）、空なら NONE" }
      - { name: buildSystems, type: "set<enum[MAVEN, GRADLE]>", required: true, default: [], note: "追加。Maven と Gradle の両方で見つかったモジュールは両方を持つ（BR1.1）。ビルド定義がないときは空" }
      - { name: excluded, type: boolean, required: true, default: false, note: "追加（BR1.6）" }
  - name: SourceFile                 # 持ち主：ProjectScanner
    identifier: relativePath
    changes: 変更なし（modulePath と isTestCode に正しい値を入れる）
    attributes:
      - { name: relativePath, type: string, required: true }
      - { name: modulePath, type: string, required: true, constraints: "そのファイルを含む最も深いモジュール（BR1.4）" }
      - { name: isTestCode, type: boolean, required: true, note: "BR2.2" }
      - { name: absolutePath, type: Path, required: true }
  - name: ScanResult                 # 持ち主：ProjectScanner
    changes: 変更なし（diagnostics に MODULE_NOT_FOUND・MODULE_DETECTION_INCOMPLETE・SINGLE_MODULE が入る）
    attributes:
      - { name: modules, type: "list<Module>", required: true, constraints: "modulePath の辞書順。除外したモジュールも excluded = true で含める" }
      - { name: sourceFiles, type: "list<SourceFile>", required: true }
      - { name: diagnostics, type: "list<Diagnostic>", required: true }
  - name: FeatureDefinition          # 持ち主：DefinitionLoader
    identifier: featureId
    changes: 変更なし
    attributes:
      - { name: featureId, type: string, required: true }
      - { name: description, type: string, required: false }
      - { name: entrypoints, type: "list<MethodSelector>", required: true, constraints: "1件以上。同じ機能の中で重複しない（BR3.2）" }
  - name: PlatformRule               # 持ち主：DefinitionLoader（新しく作る）
    identifier: ruleId
    changes: 新規
    attributes:
      - { name: ruleId, type: string, required: true, constraints: "ファイルの中で一意。省略時 rule-<並びの番号>（BR4.3）" }
      - { name: granularity, type: "enum[FILE, CLASS, METHOD]", required: true }
      - { name: matchBy, type: "enum[GLOB, FQCN, PACKAGE, SUFFIX, ANNOTATION, SIGNATURE]", required: true, constraints: "BR4.2 の組み合わせだけ" }
      - { name: pattern, type: string, required: true, constraints: "BR4.4" }
      - { name: sourceFile, type: Path, required: true, note: "読んだ定義ファイル" }
      - { name: sourceLine, type: int, required: true, note: "規則が始まる行（1 から）" }
  - name: EffectiveSettings          # 持ち主：Cli
    identifier: runId（実行を作るときに結びつける）
    changes: u1 の項目を E1・E4 のすべてのキーに広げる
    attributes:
      - { name: command, type: "enum[analyze, report, suggest-entrypoints]", required: true }
      - { name: projectRoot, type: Path, required: false, note: "analyze と suggest-entrypoints では必須" }
      - { name: entrypoints, type: Path, required: false, note: "analyze では必須" }
      - { name: platform, type: Path, required: false }
      - { name: config, type: Path, required: false }
      - { name: outputDir, type: Path, required: true, default: "./fsa-out" }
      - { name: formats, type: "set<enum[jsonl, json, csv, md]>", required: true, default: "[jsonl, csv, md]" }
      - { name: allocationMode, type: AllocationMode, required: true, default: EQUAL_REACH }
      - { name: rulesetVersion, type: string, required: true, default: "1.0" }
      - { name: lang, type: "enum[ja, en]", required: true, default: ja }
      - { name: includeTests, type: boolean, required: true, default: false }
      - { name: modules, type: "list<string>", required: true, default: [] }
      - { name: excludeModules, type: "list<string>", required: true, default: [] }
      - { name: exclude, type: "list<string>", required: true, default: [], note: "指定したものだけ。既定の **/build/**・**/target/** は ProjectScanner が足す" }
      - { name: classpath, type: "list<Path>", required: true, default: [], note: "ディレクトリを展開した後の JAR の並び（BR5.5）" }
      - { name: sourceOfEachValue, type: "map<string, enum[argument, config, default]>", required: true, note: "BR5.1" }
  - name: InputProblem               # 持ち主：CoreModel（C7 への互換のある追加）
    changes: 新規
    attributes:
      - { name: file, type: Path, required: false }
      - { name: line, type: int, required: false }
      - { name: item, type: string, required: false, note: "項目の位置（例：features[2].featureId）か、オプションの名前" }
      - { name: reason, type: string, required: true }
      - { name: fix, type: string, required: true }
  - name: FsaInputException          # 持ち主：CoreModel
    changes: problems を追加
    attributes:
      - { name: "file, line, item, reason, fix", type: "u1 のとおり", required: true, note: "1件目の問題の値（u1 との互換）" }
      - { name: problems, type: "list<InputProblem>", required: true, constraints: "確かめの段階ごとに 1〜20 件（BR6.1）" }
      - { name: omittedCount, type: int, required: true, default: 0, note: "20 件を超えた分の数" }
```

## 関係

- Module 1 — 0..* SourceFile（SourceFile.modulePath）。除外したモジュールのファイルは列挙しない。
- FeatureDefinition *—* メソッド（entrypoints の MethodSelector で、多対多）。
- PlatformRule は AllocationInput.platformRules（C1）に、ruleId・granularity・pattern・matchBy として渡る。sourceFile と sourceLine はレポートの基盤枠の節と誤りの表示に使う。
- EffectiveSettings は Run（RunStore、u5）に1つ結びつき、E5 の intermediate/run.json の settings に書かれる。
