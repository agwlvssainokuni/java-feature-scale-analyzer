# 技術の構成

版は intent help-text-deps（0.1.4 の時点、コミット `eeabe9b`）に `gradle/libs.versions.toml` と `gradle.lockfile` で確かめ直しました。

## 言語と実行環境

| 項目 | 版 | 出どころ |
|---|---|---|
| Java | 25（toolchain・`options.release = 25`） | `build.gradle.kts` |
| Kotlin（buildSrc、`kotlin-dsl`） | Gradle に同梱のもの | `buildSrc/build.gradle.kts` |
| Gradle | 9.9.2（Wrapper、Kotlin DSL。intent guava-cve-fix で 9.9.0 から上げ、配布物の SHA-256 を固定） | `gradle/wrapper/gradle-wrapper.properties` |
| CI の JDK | Temurin 25 | `.github/workflows/*.yml` |

## 配布物に含まれるもの（実行時）

直接の依存だけを書きます。推移的なものを含む同梱物の全体と版は `dependencies.md` に一度だけまとめています。

| ライブラリ | 版 | 用途 |
|---|---|---|
| Spring Boot（`spring-boot-starter`、BOM `spring-boot-dependencies`） | 4.2.0 | 起動と DI（Web なし） |
| picocli ／ picocli-spring-boot-starter | 4.7.7 | CLI |
| JavaParser core | 3.28.2 | 構文解析（Java 25） |
| JavaParser symbol-solver-core | 3.28.2 | 型の解決（推移的に guava・javassist 3.31.0-GA・checker-qual 3.55.1。guava は constraints で 33.7.2-jre。intent help-text-deps で 33.8.0-jre にする） |
| Jackson 3 databind ／ dataformat-yaml ／ dataformat-csv（`tools.jackson`） | 3.1.8（BOM） | 定義ファイル・中間データ・出力 |
| Logback ／ SLF4J（starter-logging 経由） | 1.6.6 ／ 2.0.20（BOM） | 標準エラーだけのログ（既定は出さない） |
| Spring Boot loader | 4.2.0 | 実行可能 JAR の起動の部品（JAR の根） |

### JavaParser symbol-solver の使い方と限界（intent symbol-resolver-fix・record-ctor-edges・enum-ctor-cleanup）

- 使い方：`JavaParserFacade.get(CombinedTypeSolver)` を直接呼ぶ。0.1.1 から、グラフ作りのあいだだけ構文木（CompilationUnit）に同じ根の `JavaSymbolSolver` を `Node.SYMBOL_RESOLVER_KEY` の data として付け、終わったら外す（`ParserConfiguration.setSymbolResolver` と `JavaSymbolSolver.inject` は使わない）。
- 0.1.0 までの限界（0.1.1 で対処）：3.28.2 の部品の一部は TypeSolver を受け取らず、構文木の `Node.resolve()`・`Type.resolve()`・`Expression.calculateResolvedType()` を呼びます。これらは CompilationUnit の `SYMBOL_RESOLVER_KEY` を探し、なければ `IllegalStateException: Symbol resolution not configured ...` を投げます。クラスファイルで確かめた経路：record の暗黙の読み出し（`JavaParserRecordDeclaration$ImplicitGetterMethod` の `getReturnType`・`declaringType`）、成分のフィールド（`JavaParserRecordDeclaration$2.getType`）、正準コンストラクタ（`CanonicalRecordConstructor`）、`RecordDeclarationContext`・`ClassOrInterfaceDeclarationContext` の `fieldsExposedToChild`、`MethodCallExprContext` の多相の引数の推論、`TypeExtractor` のラムダ・メソッド参照、`LambdaExprContext.solveSymbolAsValue`、`JavaParserTypeAdapter` の `containerType`・`getDeclaredAnnotations`。つまり record の解決は、構文木に SymbolResolver があることを前提にしています。
- record のコンストラクタの表し方（クラスファイルで確かめた）：`JavaParserRecordDeclaration#getConstructors()` は書かれた `ConstructorDeclaration` だけを集め（compact constructor の `CompactConstructorDeclaration` は含まない）、正準の形のものがなければ `JavaParserRecordDeclaration$CanonicalRecordConstructor` を足す。これは `toAst()` が空で、ソースの compact constructor を指さない。`JavaParserFacade#solve(ExplicitConstructorInvocationStmt)` は `ClassOrInterfaceDeclaration` の祖先を探すので、record の中の `this(...)` は未解決として返る。この 2 つが compact constructor の呼び出しの扱いを分けていた（0.1.2 で対処。`code-quality-assessment.md` の「修正済み・0.1.2」）。
- `this(...)` の解決（`javap -c` で確かめた）：`JavaParserFacade#solve(ExplicitConstructorInvocationStmt, boolean)` は `findAncestor(ClassOrInterfaceDeclaration.class)` で型を探し、なければ未解決、interface なら `IllegalStateException`、クラスならその `getConstructors()` から `ConstructorResolutionLogic.findMostApplicable` で選ぶ。`EnumDeclaration`・`RecordDeclaration` は飛ばされるので、クラスの中の enum・record の `this(...)` は外側のクラスのコンストラクタに解決されうる。ツールは record の中（0.1.2）と enum の中（0.1.3）では部品を使わない。
- try-with-resources（intent implicit-close-abstract）：構文木では `TryStmt#getResources()` が資源の式（`VariableDeclarationExpr`、Java 9 からの `NameExpr`・`FieldAccessExpr`）を持つ。暗黙の `close()` は構文木に呼び出しの式として現れないので、ツールの側で資源ごとに作る必要がある（0.1.3 では作っていなかった）。資源の静的な型は部品の `JavaParserFacade#convertToUsage`（宣言の型）・`getType`（`var`・既にある変数）で求められる。新しい依存は要らない。
- 構文の限界：javaparser-core 3.28.2 はローカルの enum（メソッドの中の `enum` の宣言）を受け付けず、そのファイルは構文の誤りで UNPARSED になる（`LocalClassDeclarationStmt`・`LocalRecordDeclarationStmt` はあるが、enum の宣言の文はない）。`code-quality-assessment.md` の「既知の限界」。

## ビルドの時だけ使うもの（配布物に含まれない）

| 道具 | 版 | 用途 |
|---|---|---|
| Spring Boot Gradle プラグイン | 4.2.0 | `bootJar` |
| commons-lang3（ビルドスクリプトのクラスパス） | 3.21.0（`buildscript` の constraints。Spring Boot の Gradle プラグインが commons-compress 経由で持ち込む。GHSA-j288-q9x7-2f5v の対策。intent help-text-deps で 3.22.0 にする） | — |
| Spotless | 8.12.0 | 整形の確かめとライセンスヘッダー |
| palantir-java-format | 2.103.0 | Java の整形 |
| Error Prone（`error_prone_core`） ／ プラグイン `net.ltgt.errorprone` | 2.53.0 ／ 5.2.0 | コンパイル時の静的解析（違反で失敗） |
| JaCoCo | 0.8.16 | 行カバレッジ 80% の下限 |
| cloc（CI の Linux だけ、SHA-256 で固定） | 2.12 | 行の分類の比較 |

## テストの時だけ使うもの

| ライブラリ | 版 |
|---|---|
| JUnit Jupiter ／ junit-platform-launcher | BOM（Spring Boot 4.2.0、設計書 18.4 では 6.1.3） |
| AssertJ | BOM（設計書 18.4 では 3.27.7） |
| spring-boot-test | BOM |
| ArchUnit | 1.5.1 |

## 版の置き場

- 版は `gradle/libs.versions.toml` にまとめる。Spring Boot の BOM が管理するもの（Jackson・Logback・SLF4J・JUnit・AssertJ など）は版を書かない。
- `buildSrc` も同じ Version Catalog を読む（`buildSrc/settings.gradle.kts`）。
- guava は intent guava-cve-fix から Version Catalog（`guava = "33.7.2-jre"`、9 行。8 行のコメントは「JavaParser 3.28.2 の親 pom が決める 33.6.0-jre を、脆弱性（GHSA-xxph-c9ww-hj94）が直った版へ上げる（同梱）」）にあり、`build.gradle.kts` の `dependencies { constraints { implementation(libs.guava) } }`（51〜56 行）で推移的な版を上げる（JavaParser の宣言は変えない）。それより前は javaparser-parent 3.28.2 の dependencyManagement が 33.6.0-jre に決めていた。
- commons-lang3 も Version Catalog にあり（`commons-lang3 = "3.21.0"`、17 行）、`buildscript { dependencies { constraints { classpath(...) } } }`（`build.gradle.kts:7-15`）でビルドの時だけ使う。16 行のコメントは「脆弱性（GHSA-j288-q9x7-2f5v）が直った版で、Spring Boot の BOM の版にそろえる」。3.22.0 にするとこの「BOM の版にそろえる」は成り立たなくなる（intent help-text-deps の変更 (3)）。
- 設計書 `docs/spec/{ja,en}/18-tech-stack.md` が同じ版を書く（18.3 の表 44 行・66 行、18.4 の表 113 行、18.7 の 196〜198 行）。`docs/spec/{ja,en}/19-development.md:53` も commons-lang3 の 3.21.0 を書く。版を変えるときはこれらも直す。
