# Code Summary — u1-walking-skeleton（最初の細い一本）

計画：`code-generation-plan.md`（Step 1〜21、すべて完了）。テストの手順：`unit-test-instructions.md`。各ステップは日本語のメッセージで `main` にコミット済みです（3cf2b60〜27de2ae。push はまだ）。

## 作った・変えたファイル

| 区分 | ファイル |
|---|---|
| ビルド | `settings.gradle.kts`、`build.gradle.kts`（toolchain 25、Error Prone の `-Werror`、Spotless、JaCoCo の行 80% の確認、`checkRuntimeDependencyAllowlist`）、Wrapper 9.9.0（`gradlew`・`gradlew.bat`・`gradle/wrapper/`）、`gradle/libs.versions.toml`、`gradle/license-header.txt`（`Copyright $YEAR agwlvssainokuni`） |
| 依存の固定 | `gradle.lockfile`、`settings-gradle.lockfile`、`gradle/runtime-dependency-allowlist.csv`（29 件、推移的な依存を含む） |
| 文字コードと改行 | `.editorconfig`、`.gitattributes` |
| 設定 | `src/main/resources/application.properties`、`logback-spring.xml`（出力先は標準エラーだけ）、`fsa-version.properties` |
| 本体 | `src/main/java/cherry/fsa/` の 13 パッケージ（core・allocation・scan・linecount・structure・callgraph・reach・definition・run・messages・report・cli・app） |
| テスト | `src/test/java/cherry/fsa/**` の 19 クラス・128 件（部品の単体、ArchUnit 6 件、end-to-end 9 件） |
| フィクスチャ | `src/test/resources/fixtures/walking-skeleton/`（OrderController・OrderService・OrderLine・entrypoints.yaml） |
| CI | `.github/workflows/ci.yml` |
| 契約の文書（Step 5） | `inception/contract-design/contract-summary.md` の C2 の1行を `Set<MethodSelector>` に直した |
| そのほか | `.gitignore` に Gradle・Java・IDE・OS の生成物の除外を追加（ご本人の指示「.gitignore よしなに」） |

## Unit の確認での変更の依頼への対応（Step 22〜25）

ご本人の依頼「フィクスチャにヘッダー, FsaApplicationをtry-with-resourcesへ。application.ymlへ。」と「.ideaもコミットね」への対応です。

| Step | コミット | 中身 |
|---|---|---|
| 22 | 8f82282 | フィクスチャの `.java` 3ファイルに Apache License 2.0 のヘッダー（Copyright 2026 agwlvssainokuni）を付けた。Spotless にフィクスチャだけを対象にした `format("fixtureJava")`（`licenseHeaderFile` だけ、整形なし）を足した。ヘッダーの 45 行はメソッド外のコメント（BR4.3）で、end-to-end のテストの期待値を直した（comment の全体 51、ORDER_CANCEL 12.23、ORDER_PLACE 14.86、UNREACHED 22.91。code と blank は変わらず、総量の整合は OK） |
| 23 | 44aae89 | `FsaApplication.run` で `ConfigurableApplicationContext` を try-with-resources で受け取る。起動の失敗を終了コード 3 にする扱いは同じ |
| 24 | d91852a | 設定を `application.yml` に移し、`application.properties` を消した。値は同じ。YAML 1.1 で `off` が真偽値に読まれないよう `"off"`・`"OFF"` を引用符で囲んだ |
| 25 | 973f5be | 手元で `./gradlew clean check` が通る（128 件のテスト、失敗 0・飛ばし 0、行カバレッジ 91.0%） |

`.idea/misc.xml` の変更は f429b61 でコミットした。

## 主な判断

- **同梱するライブラリと版**（Maven Central で確認）：Spring Boot 4.2.0（starter だけ、Web なし）、picocli と picocli-spring-boot-starter 4.7.7、JavaParser 3.28.2（`LanguageLevel.JAVA_25`。LGPL-3.0 と Apache-2.0 の二重ライセンスで Apache-2.0 の側）、Jackson 3.1.8（Spring Boot の管理）、snakeyaml-engine 3.0.1、Logback 1.6.6、SLF4J 2.0.20 ほか。全件のライセンスと選んだ側は許可した一覧に書いた。
- **ビルドだけの道具**：Error Prone 2.53.0、Spotless 8.12.0、palantir-java-format 2.103.0、ArchUnit 1.5.1、JaCoCo 0.8.16、JUnit Jupiter 6.1.3 と AssertJ 3.27.7（Spring Boot の BOM の版）。
- **部品の作り方**：実装は package-private、インターフェースの `static create()` で作り、Spring への登録は `cherry.fsa.app.FsaConfiguration` だけ。picocli と Spring は `PicocliSpringFactory` でつなぐ。
- **終了コード**：`FsaCommandLine` が決め、`FsaRunner`（ApplicationRunner）→ `ExitCodeHolder` → `SpringApplication.exit` で返す。`--spring.*` の引数は picocli が知らない引数として 1。
- **起点の展開**：契約 C2 を直し、StructureAnalyzer が `MethodSelector` と照らして ENTRY_POINT を付ける（Functional Design のレビューの指摘への手当て）。

## テストの状況

- 手元（macOS）で `./gradlew check` が通る：Spotless・Error Prone・依存の確認・128 件のテスト（飛ばしたもの 0 件）・行カバレッジ 91.0%（下限 80%）。
- 先に書いたテスト（Step 7、f469f91）：`./gradlew test --tests 'cherry.fsa.allocation.*'` の結果は次のとおりで、13 件すべてが `UnsupportedOperationException` で失敗した。Step 8（21a015f）で 13 件すべてが通った。

```text
> Task :test FAILED
DefaultAllocationEngineTest > unreachedMethodGoesToUnreached() FAILED
    java.lang.UnsupportedOperationException at DefaultAllocationEngineTest.java:161
DefaultAllocationEngineTest > tenLinesSharedByThreeFeaturesAreTenThirdsEachAndSumToTen() FAILED
    java.lang.UnsupportedOperationException at DefaultAllocationEngineTest.java:109
...（13 件すべて UnsupportedOperationException）
13 tests completed, 13 failed
BUILD FAILED in 3s
```

## 書いたが、この段階では実行していないテスト

- **3 OS の CI**：725b45a（Step 1〜21 と要約）までが GitHub にあり、その CI（`.github/workflows/ci.yml`）は macOS・Windows・Linux で成功した（実行 46158128626）。Step 22〜25 のコミットはまだ push しておらず、その CI は動いていない。
- **起動そのものの失敗で終了コード 3**（`FsaApplication.run` の catch の分岐）：直接確かめるテストはない。終了コード 3 はコマンドの水準（`AnalyzeCommandTest`）で確かめている。
- **記号リンクのテスト**（`DefaultProjectScannerTest`）：macOS では実行して通った。記号リンクを作れない Windows の環境では、理由を残して飛ばす作りで、CI で確かめる。

## 計画からの違い・追加

- **ライセンスの側**：計画と `tech-stack-decisions.md` は Logback を「EPL-1.0 の側」としていたが、Logback 1.6.6 の選択肢は EPL-2.0 と LGPL-2.1 で EPL-1.0 はない。EPL-2.0 の側を選んで一覧に書いた。jakarta.annotation-api 3.0.0 も EPL-2.0 の側。どちらも「変更せずに同梱し、NOTICE に書く」条件は同じ。
- **JUnit の版**：team.md は「JUnit 5（JUnit Jupiter）」。Spring Boot 4.2 の BOM の版は JUnit Jupiter 6.1.3（同じ Jupiter の API）で、spring-boot-test に合わせてこの版を使った。
- **計画が名前を挙げていなかった項目と値**：`SourceFile.absolutePath`（StructureAnalyzer がファイルを読むため）、`DiagnosticKind.SYMLINK_SKIPPED`（Step 10 の INFO の診断の種類）、`AllocationInput` の `PlatformRuleInput`・`TypeAnnotationInput`（C1 の項目どおり。u1 では常に空）、`AllocationResult.equalSplitFallbacks`（C5 の項目。u1 では常に空）、要素に付く enum（`AllocationTarget.Kind`・`Reconciliation.Status`・`Module.BuildSystem`・`UnresolvedCall.Reason`・`EffectiveSettings.Command`・`ValueSource`）。`EffectiveSettings` は RunStore の入力のため `cherry.fsa.run` に置いた。
- **依存の向き**：ArchUnit では、components.md の向きに加え、契約 C2〜C5 の引数と結果の型が要る向き（linecount→scan、structure→scan、reach→structure・definition、report→allocation）を認めた。理由はテストのコメントに書いた。
- **計画にない設定ファイル**：`logback-spring.xml`（ログを標準エラーへ）と `fsa-version.properties`（`--version` と toolVersion）。フィクスチャの `.java` は、行数を変えないため Spotless の対象から外した。
- **テストの細部**：再現性のテストは実行IDの行と開始時刻の行を比べる対象から外した。丸めの注記の差は符号つき（例：「表示上の差 -0.01」）。待ち受けのポートは直接は確かめず、Web の種類が NONE であること、Web サーバーのクラスがクラスパスにないこと、それらしいスレッドがないことを確かめた。フィールドの初期化の中の呼び出しは記録しない（u3）。
- **作業の決まりから外れた点**：Step 6 で core の enum 9 ファイルを shell の `printf` で書き、`MethodSelector` を `sed -i` で直した（ファイルの書き込みは shell を使わない決まりに反する）。中身は意図どおりで、Spotless・Error Prone・テストは通っている。
