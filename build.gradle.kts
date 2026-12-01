import java.io.ByteArrayOutputStream
import java.util.jar.JarFile
import java.util.zip.ZipFile
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone

// ビルドスクリプトのクラスパス（plugins の Spring Boot の Gradle プラグインが commons-compress 経由で commons-lang3 を持ち込む）。
// ビルドの時だけ使い、配布物には入らない。脆弱性の直った版へ上げる
buildscript {
    dependencies {
        constraints {
            classpath(libs.commons.lang3) {
                because("GHSA-j288-q9x7-2f5v の対策（ビルドの時だけ）")
            }
        }
    }
}

plugins {
    java
    jacoco
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
    alias(libs.plugins.errorprone)
}

group = "cherry.fsa"
version = "0.1.6"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // 実行時に同梱する依存（Apache License 2.0 と互換のものだけ。gradle/runtime-dependency-allowlist.csv で確かめる）
    implementation(platform(libs.spring.boot.dependencies))
    implementation(libs.spring.boot.starter)
    implementation(libs.picocli)
    implementation(libs.picocli.spring.boot.starter)
    implementation(libs.javaparser.core)
    // 呼び出しの型の解決（u3、Functional Design の Q1。LGPL-3.0 と Apache-2.0 の二重で Apache-2.0 の側を選ぶ）
    implementation(libs.javaparser.symbol.solver.core)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.dataformat.yaml)
    // 基盤コード定義の CSV の読み込み（u4、tech-stack-decisions.md。Apache-2.0）
    implementation(libs.jackson.dataformat.csv)
    constraints {
        // JavaParser の推移的な依存の guava を、脆弱性が直った版へ上げる（JavaParser の宣言は変えない）
        implementation(libs.guava) {
            because("GHSA-xxph-c9ww-hj94 の対策（同梱）")
        }
    }

    // ビルド時だけ使う道具（配布物に含めない）
    errorprone(libs.errorprone.core)
    errorprone(libs.nullaway)

    // コンパイルの時だけ使う注釈（@NullMarked・@Nullable）。実行時は Spring を通じて同じ版が推移的に入る（配布物の中身は変わらない）
    compileOnly(libs.jspecify)

    // テスト時だけ使う依存（配布物に含めない。版は Spring Boot の BOM に従う）
    testImplementation(platform(libs.spring.boot.dependencies))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testImplementation(libs.archunit)
    testImplementation(libs.spring.boot.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

tasks.test {
    // 実行可能 JAR の中身のテスト（タグ bootJar）は bootJarTest で動かし、ふだんの test からは外す（security-design 1）
    useJUnitPlatform {
        excludeTags("bootJar")
    }
    // 標準出力・標準エラーの日本語を、どの OS でも同じに読めるようにする（Windows の CI のため）
    systemProperty("stdout.encoding", "UTF-8")
    systemProperty("stderr.encoding", "UTF-8")
    systemProperty("file.encoding", "UTF-8")
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
}

// 行カバレッジ 80% 未満で失敗させる（team.md の Testing Posture。この下限は下げない）
tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

// 実行時に同梱する依存（推移的な依存を含む）と版をロックで固定する（NFR5.2、security-design.md 1）
configurations.runtimeClasspath {
    resolutionStrategy.activateDependencyLocking()
}

// 実行可能 JAR の根に入る Spring Boot の起動の部品（org/springframework/boot/loader/**）。
// bootJar が JAR に写すものと同じ座標と版を解決し、NOTICE とライセンスの表記に載せる（NFR6.11、security-design 1）
val bootLoader = configurations.create("bootLoader") {
    description = "実行可能 JAR の根に入る Spring Boot の起動の部品（NOTICE とライセンスの表記のためだけに解決する）。"
    isCanBeConsumed = false
    isCanBeResolved = true
    resolutionStrategy.activateDependencyLocking()
}

dependencies {
    bootLoader("${cherry.fsa.notice.Allowlist.BOOT_LOADER_MODULE}:${libs.versions.spring.boot.get()}")
}

// 同梱する依存が、許可した一覧（gradle/runtime-dependency-allowlist.csv）と一致することを確かめる（cicd-pipeline.md 4）
val checkRuntimeDependencyAllowlist = tasks.register("checkRuntimeDependencyAllowlist") {
    group = "verification"
    description = "runtimeClasspath の依存が許可した一覧にあり、版が一致し、選んだライセンスが書かれていることを確かめる。"
    val allowlistFile = layout.projectDirectory.file("gradle/runtime-dependency-allowlist.csv")
    val resolvedArtifacts = configurations.runtimeClasspath.flatMap { it.incoming.artifacts.resolvedArtifacts }
    inputs.file(allowlistFile)
    doLast {
        val lines = allowlistFile.asFile.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        val header = lines.first().split(",")
        val expectedHeader = listOf("module", "version", "license", "chosenLicense", "networkCapable", "conditions", "checkedAt")
        if (header != expectedHeader) {
            throw GradleException("許可した一覧の見出しが違います: $header（期待: $expectedHeader）")
        }
        val allowed = lines.drop(1).associate { line ->
            val cells = line.split(",")
            if (cells.size != expectedHeader.size) {
                throw GradleException("許可した一覧の列の数が違います: $line")
            }
            cells[0] to cells
        }
        val problems = mutableListOf<String>()
        val resolvedModules = resolvedArtifacts.get()
            .map { it.id.componentIdentifier }
            .filterIsInstance<org.gradle.api.artifacts.component.ModuleComponentIdentifier>()
            .map { "${it.group}:${it.module}" to it.version }
            .toSet()
        for ((module, version) in resolvedModules.sortedBy { it.first }) {
            val row = allowed[module]
            when {
                row == null -> problems += "一覧にない依存です: $module:$version"
                row[1] != version -> problems += "版が一覧と違います: $module（一覧: ${row[1]}、実際: $version）"
                row[3].isBlank() -> problems += "選んだライセンス（chosenLicense）が空です: $module"
            }
        }
        // 起動の部品（spring-boot-loader）は runtimeClasspath に入らず、bootLoader の設定で確かめる（NFR6.11）
        val stale = allowed.keys - resolvedModules.map { it.first }.toSet() - cherry.fsa.notice.Allowlist.BOOT_LOADER_MODULE
        if (stale.isNotEmpty()) {
            logger.warn("一覧にあるが使っていない依存: ${stale.sorted()}")
        }
        if (problems.isNotEmpty()) {
            throw GradleException("同梱する依存の確認に失敗しました:\n" + problems.joinToString("\n"))
        }
    }
}

tasks.check {
    dependsOn(checkRuntimeDependencyAllowlist)
}

// ---------------------------------------------------------------------------------------------
// NOTICE とライセンスの表記（NFR6.1〜NFR6.5・NFR6.11、security-design 1）。
// 組み立ての規則は buildSrc の cherry.fsa.notice の関数に置き、ここでは Gradle から情報を集めて呼ぶだけにする。
// ---------------------------------------------------------------------------------------------

/** 依存の jar から写す告知のファイル（実行可能 JAR の中のパスと中身）。 */
data class NoticeFileCopy(val bundledPath: String, val bytes: ByteArray)

/** 同梱する依存の1つ：NOTICE の組み立ての入力と、写す告知のファイル。 */
data class BundledJar(val dependency: cherry.fsa.notice.BundledDependency, val copies: List<NoticeFileCopy>)

/** jar の中の告知のファイルを、項目の名前の辞書順に読む（1つ 1 MB まで）。 */
fun readNoticeFiles(module: String, group: String, artifact: String, jar: File): List<NoticeFileCopy> =
    ZipFile(jar).use { zip ->
        zip.entries().asSequence()
            .filter { cherry.fsa.notice.NoticeFiles.isNoticeEntry(it.name, it.isDirectory) }
            .sortedBy { it.name }
            .map { entry ->
                cherry.fsa.notice.NoticeFiles.checkSize(module, entry.name, entry.size)
                val bytes = zip.getInputStream(entry).use {
                    it.readNBytes(cherry.fsa.notice.NoticeFiles.MAX_NOTICE_FILE_BYTES.toInt() + 1)
                }
                cherry.fsa.notice.NoticeFiles.checkSize(module, entry.name, bytes.size.toLong())
                NoticeFileCopy(cherry.fsa.notice.NoticeFiles.bundledPath(group, artifact, entry.name), bytes)
            }
            .toList()
    }

/**
 * 解決した依存（runtimeClasspath と bootLoader）ごとに、自身の pom と jar の中の告知のファイルを集める。
 * jar のファイルは座標の辞書順に処理する（結果が並びに左右されない）。
 */
fun collectBundledJars(
    artifacts: Collection<org.gradle.api.artifacts.result.ResolvedArtifactResult>,
    dependencyHandler: DependencyHandler,
): List<BundledJar> {
    val modules = artifacts
        .mapNotNull { artifact ->
            (artifact.id.componentIdentifier as? org.gradle.api.artifacts.component.ModuleComponentIdentifier)
                ?.let { it to artifact.file }
        }
        .sortedBy { (id, _) -> "${id.group}:${id.module}" }
    val pomQuery = dependencyHandler.createArtifactResolutionQuery()
        .forComponents(modules.map { it.first })
        .withArtifacts(
            org.gradle.maven.MavenModule::class.java,
            org.gradle.maven.MavenPomArtifact::class.java,
        )
        .execute()
    val pomFiles = pomQuery.resolvedComponents.associate { component ->
        val pom = component.getArtifacts(org.gradle.maven.MavenPomArtifact::class.java)
            .filterIsInstance<org.gradle.api.artifacts.result.ResolvedArtifactResult>()
            .firstOrNull()
        component.id to pom?.file
    }
    return modules.map { (id, jar) ->
        val module = "${id.group}:${id.module}"
        val pomFile = pomFiles[id]
            ?: throw GradleException("依存の pom を解決できません: $module:${id.version}")
        val pom = cherry.fsa.notice.PomInfo.parse(pomFile.readText(Charsets.UTF_8))
        val copies = readNoticeFiles(module, id.group, id.module, jar)
        val copied = copies.map { cherry.fsa.notice.CopiedNoticeFile(it.bundledPath, String(it.bytes, Charsets.UTF_8)) }
        BundledJar(cherry.fsa.notice.BundledDependency(id.group, id.module, id.version, pom, copied), copies)
    }
}

val allowlistFile = layout.projectDirectory.file("gradle/runtime-dependency-allowlist.csv")
val licenseTextsDir = layout.projectDirectory.dir("gradle/licenses")
val generatedNoticeFile = layout.buildDirectory.file("generated/notice/NOTICE")
val generatedLicensesDir = layout.buildDirectory.dir("generated/licenses")

// NOTICE を許可した一覧と解決した依存から作る（NFR6.2・NFR6.4・NFR6.5・NFR6.11）
val generateNotice = tasks.register("generateNotice") {
    group = "build"
    description = "許可した一覧と解決した依存（runtimeClasspath と spring-boot-loader）から NOTICE を作る。"
    val runtimeArtifacts = configurations.runtimeClasspath.flatMap { it.incoming.artifacts.resolvedArtifacts }
    val loaderArtifacts = bootLoader.incoming.artifacts.resolvedArtifacts
    val dependencyHandler = project.dependencies
    val springBootVersion = libs.versions.spring.boot.get()
    inputs.file(allowlistFile)
    inputs.files(configurations.runtimeClasspath, bootLoader)
    outputs.file(generatedNoticeFile)
    doLast {
        val bundled = collectBundledJars(runtimeArtifacts.get() + loaderArtifacts.get(), dependencyHandler)
        val input = cherry.fsa.notice.NoticeInput(
            tool = cherry.fsa.notice.ToolNotice("Feature Scale Analyzer", "Copyright 2026 agwlvssainokuni"),
            rows = cherry.fsa.notice.Allowlist.parse(allowlistFile.asFile.readLines(Charsets.UTF_8)),
            dependencies = bundled.map { it.dependency },
            requiredVersions = mapOf(cherry.fsa.notice.Allowlist.BOOT_LOADER_MODULE to springBootVersion),
        )
        val result = try {
            cherry.fsa.notice.NoticeBuilder.build(input)
        } catch (e: cherry.fsa.notice.NoticeException) {
            throw GradleException(e.message ?: "NOTICE を組み立てられません", e)
        }
        result.warnings.forEach { logger.warn("警告: $it") }
        val output = generatedNoticeFile.get().asFile
        output.parentFile.mkdirs()
        // UTF-8（BOM なし）・LF。OS の改行に左右されないよう、組み立てた文字列をそのまま書く
        output.writeBytes(result.text.toByteArray(Charsets.UTF_8))
    }
}

// 依存の jar の告知のファイルと、選んだライセンスの本文を、JAR の META-INF/licenses/ に入れる形で集める（NFR6.3・NFR6.4）
val collectThirdPartyLicenses = tasks.register("collectThirdPartyLicenses") {
    group = "build"
    description = "同梱する依存の jar の告知のファイルとライセンスの本文を build/generated/licenses/META-INF/licenses/ に集める。"
    val runtimeArtifacts = configurations.runtimeClasspath.flatMap { it.incoming.artifacts.resolvedArtifacts }
    val loaderArtifacts = bootLoader.incoming.artifacts.resolvedArtifacts
    val dependencyHandler = project.dependencies
    inputs.files(configurations.runtimeClasspath, bootLoader)
    inputs.dir(licenseTextsDir)
    outputs.dir(generatedLicensesDir)
    doLast {
        val outputRoot = generatedLicensesDir.get().asFile
        outputRoot.deleteRecursively()
        val bundled = collectBundledJars(runtimeArtifacts.get() + loaderArtifacts.get(), dependencyHandler)
        for (copy in bundled.flatMap { it.copies }) {
            val target = outputRoot.resolve(copy.bundledPath)
            target.parentFile.mkdirs()
            target.writeBytes(copy.bytes)
        }
        for (license in cherry.fsa.notice.Allowlist.ALLOWED_LICENSES) {
            val text = licenseTextsDir.file("$license.txt").asFile
            if (!text.isFile) {
                throw GradleException("ライセンスの本文がありません: ${text.path}")
            }
            val target = outputRoot.resolve(cherry.fsa.notice.NoticeFiles.licenseTextPath(license))
            target.parentFile.mkdirs()
            text.copyTo(target, overwrite = true)
        }
    }
}

// リポジトリの NOTICE が、生成した NOTICE とバイト列で一致することを確かめる（NFR6.2）
val checkNotice = tasks.register("checkNotice") {
    group = "verification"
    description = "リポジトリの NOTICE と、generateNotice で作った NOTICE をバイト列で比べる。"
    val repositoryNotice = layout.projectDirectory.file("NOTICE")
    dependsOn(generateNotice)
    inputs.file(generatedNoticeFile)
    inputs.files(repositoryNotice)
    doLast {
        val expected = generatedNoticeFile.get().asFile.readBytes()
        val actualFile = repositoryNotice.asFile
        if (!actualFile.isFile || !actualFile.readBytes().contentEquals(expected)) {
            throw GradleException(
                "リポジトリの NOTICE が、許可した一覧から作った NOTICE と違います。" +
                    "./gradlew generateNotice の結果（build/generated/notice/NOTICE）を NOTICE に写してください。"
            )
        }
    }
}

tasks.check {
    dependsOn(checkNotice)
}

// 実行可能 JAR：feature-scale-analyzer-<版>.jar。ツール自身の LICENSE と NOTICE を META-INF/ に、
// 依存の告知のファイルとライセンスの本文を META-INF/licenses/ に入れる（NFR6.1・NFR6.3・NFR6.4・NFR6.6、E1）
tasks.bootJar {
    archiveFileName = "feature-scale-analyzer-${project.version}.jar"
    // Spring Boot の jarmode の道具（spring-boot-jarmode-tools）は入れない。BOOT-INF/lib を許可した一覧と一致させるため（NFR6.7）
    includeTools = false
    metaInf {
        from(layout.projectDirectory.file("LICENSE"))
        from(generateNotice)
    }
    from(collectThirdPartyLicenses)
}

// 依存を同梱しない素の JAR は作らない（配布物は実行可能 JAR の1つだけ。team.md の Deployment）
tasks.jar {
    enabled = false
}

// 実行可能 JAR の中身のテスト（BootJarContentsTest、タグ bootJar）。bootJar を作ってから、その JAR を読んで確かめる（NFR6.7）。
// 一覧がずれて generateNotice が失敗しても、ふだんの test は動く
val bootJarTest = tasks.register<Test>("bootJarTest") {
    group = "verification"
    description = "実行可能 JAR の中身（項目の場所・BOOT-INF/lib・LICENSE と NOTICE・--version）を確かめる。"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("bootJar")
    }
    dependsOn(tasks.bootJar)
    shouldRunAfter(tasks.test)
    val bootJarFile = tasks.bootJar.flatMap { it.archiveFile }
    inputs.file(bootJarFile)
    inputs.file(allowlistFile)
    inputs.file(layout.projectDirectory.file("LICENSE"))
    inputs.file(layout.projectDirectory.file("NOTICE"))
    inputs.dir(licenseTextsDir)
    val projectDirectory = layout.projectDirectory.asFile.absolutePath
    val toolVersion = project.version.toString()
    systemProperty("fsa.projectDir", projectDirectory)
    systemProperty("fsa.version", toolVersion)
    systemProperty("stdout.encoding", "UTF-8")
    systemProperty("stderr.encoding", "UTF-8")
    // Spring Boot のスターター（中身のない jar。マニフェストの Spring-Boot-Jar-Type が dependencies-starter）は、
    // bootJar が BOOT-INF/lib に入れない。テストが一覧と比べるときに除けるよう、その座標を渡す
    val runtimeArtifacts = configurations.runtimeClasspath.flatMap { it.incoming.artifacts.resolvedArtifacts }
    doFirst {
        val starterModules = runtimeArtifacts.get()
            .mapNotNull { artifact ->
                val id = artifact.id.componentIdentifier as? org.gradle.api.artifacts.component.ModuleComponentIdentifier
                val jarType = JarFile(artifact.file).use { it.manifest?.mainAttributes?.getValue("Spring-Boot-Jar-Type") }
                if (id != null && jarType == "dependencies-starter") "${id.group}:${id.module}" else null
            }
            .sorted()
        systemProperty("fsa.bootJar", bootJarFile.get().asFile.absolutePath)
        systemProperty("fsa.starterModules", starterModules.joinToString(","))
    }
}

tasks.check {
    dependsOn(bootJarTest)
}

springBoot {
    mainClass = "cherry.fsa.app.FsaApplication"
}

// 版だけを1行で出す（CI とリリースのワークフローが、JAR の名前とタグの版を比べるために使う。security-design 2）
tasks.register("printVersion") {
    group = "help"
    description = "ビルドの版（project.version）だけを1行で出す。"
    val toolVersion = project.version.toString()
    doLast {
        println(toolVersion)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 25
    // Error Prone の警告も含め、違反があればビルドを失敗させる（team.md の Code Style）
    options.compilerArgs.addAll(listOf("-Werror", "-Xlint:all,-processing,-serial"))
    options.errorprone {
        disableWarningsInGeneratedCode = true
    }
}

// NullAway の設定（チェックの名前と -XepOpt の組）。main のコンパイルと、効き続けることの確かめ（nullAwayCanary）で同じ値を使う
val nullAwayCheckName = "NullAway"
val nullAwayOptions = mapOf(
    // @NullMarked を付けたコードだけを検査する（対象をパッケージ名の一覧ではなく注釈で決める）
    "NullAway:OnlyNullMarked" to "true",
    "NullAway:JSpecifyMode" to "true",
)

// NullAway は main のコンパイルだけに ERROR でかける（-Werror と Error Prone の設定はそのまま）
tasks.compileJava {
    options.errorprone {
        check(nullAwayCheckName, CheckSeverity.ERROR)
        nullAwayOptions.forEach { (name, value) -> option(name, value) }
    }
}

// テストのコードは main と同じパッケージ名で @NullMarked が見えるため、NullAway をはっきり外す
tasks.compileTestJava {
    options.errorprone {
        disable(nullAwayCheckName)
    }
}

/**
 * NullAway が効き続けていることを確かめる（FR1.6）。わざと違反するサンプル（src/nullawayCanary/java）を、
 * compileJava に設定した NullAway の重さと -XepOpt のまま、toolchain の javac を別のプロセスで起動してコンパイルし、
 * 失敗して出力に [NullAway] が出ることを確かめる。ほかの Error Prone のチェックは止める。出力は build/ の下だけに書く。
 */
abstract class NullAwayCanary : DefaultTask() {

    @get:Inject
    abstract val execOperations: ExecOperations

    /** toolchain の javac（main のコンパイルと同じ Java 25）。 */
    @get:Nested
    abstract val javaCompiler: Property<JavaCompiler>

    /** Error Prone と NullAway（errorprone の構成）。 */
    @get:Classpath
    abstract val errorProneClasspath: ConfigurableFileCollection

    /** サンプルのコンパイルに使うクラスパス（JSpecify の注釈を含む）。 */
    @get:Classpath
    abstract val compileClasspath: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val checkName: Property<String>

    /** compileJava に設定した NullAway の重さ（設定がなければ値なし）。 */
    @get:Input
    @get:Optional
    abstract val checkSeverity: Property<String>

    /** compileJava に設定した NullAway の -XepOpt。 */
    @get:Input
    abstract val checkOptions: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun verify() {
        val name = checkName.get()
        val severity = checkSeverity.orNull
            ?: throw GradleException("compileJava の Error Prone の設定に $name がありません。NullAway を main のコンパイルにかけてください。")
        val classes = outputDirectory.dir("classes").get().asFile
        classes.deleteRecursively()
        classes.mkdirs()
        val plugin = buildList {
            add("-Xplugin:ErrorProne")
            add("-XepDisableAllChecks")
            add("-Xep:$name:$severity")
            checkOptions.get().toSortedMap().forEach { (option, value) -> add("-XepOpt:$option=$value") }
        }.joinToString(" ")
        val arguments = buildList {
            // Error Prone を javac の中で動かすための JVM の引数（net.ltgt.errorprone のプラグインが渡すものと同じ）
            listOf("api", "file", "main", "model", "parser", "processing", "tree", "util").forEach {
                add("-J--add-exports=jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED")
            }
            listOf("code", "comp").forEach { add("-J--add-opens=jdk.compiler/com.sun.tools.javac.$it=ALL-UNNAMED") }
            add("-J-Dstdout.encoding=UTF-8")
            add("-J-Dstderr.encoding=UTF-8")
            addAll(listOf("-encoding", "UTF-8", "--release", "25"))
            addAll(listOf("-XDcompilePolicy=simple", "--should-stop=ifError=FLOW", "-XDaddTypeAnnotationsToSymbol=true"))
            addAll(listOf("-processorpath", errorProneClasspath.asPath))
            addAll(listOf("-classpath", compileClasspath.asPath))
            addAll(listOf("-d", classes.absolutePath))
            add(plugin)
            sources.files.sortedBy { it.path }.forEach { add(it.absolutePath) }
        }
        val output = ByteArrayOutputStream()
        val result = execOperations.exec {
            executable = javaCompiler.get().executablePath.asFile.absolutePath
            args(arguments)
            standardOutput = output
            errorOutput = output
            isIgnoreExitValue = true
        }
        val text = output.toString(Charsets.UTF_8)
        outputDirectory.file("javac-output.txt").get().asFile.writeText(text, Charsets.UTF_8)
        if (result.exitValue == 0 || !text.contains("[$name]")) {
            throw GradleException(
                "わざと違反するサンプルが $name の誤りにならずにコンパイルされました（終了コード ${result.exitValue}）。" +
                    "NullAway が main のコンパイルに ERROR でかかっているかを確かめてください。javac の出力：\n$text"
            )
        }
        logger.info("$name が効いていることを確かめました（終了コード ${result.exitValue}）")
    }
}

val nullAwayCanary = tasks.register<NullAwayCanary>("nullAwayCanary") {
    group = "verification"
    description = "わざと違反するサンプルを main と同じ NullAway の設定でコンパイルし、失敗することを確かめる（FR1.6）。"
    javaCompiler = javaToolchains.compilerFor(java.toolchain)
    // errorprone の構成は宣言だけの構成なので、それを受け継ぐ main の annotationProcessor（compileJava の -processorpath と同じ）から取る
    errorProneClasspath.from(configurations.annotationProcessor)
    compileClasspath.from(configurations.compileClasspath)
    sources.from(layout.projectDirectory.dir("src/nullawayCanary/java").asFileTree.matching { include("**/*.java") })
    checkName = nullAwayCheckName
    checkSeverity = tasks.compileJava.flatMap { task ->
        task.options.errorprone.checks.getting(nullAwayCheckName).map { it.name }
    }
    checkOptions = tasks.compileJava.flatMap { task ->
        task.options.errorprone.checkOptions.map { options ->
            options.filterKeys { it.startsWith("$nullAwayCheckName:") }
        }
    }
    outputDirectory = layout.buildDirectory.dir("nullaway-canary")
}

tasks.check {
    dependsOn(nullAwayCanary)
}

tasks.processResources {
    val toolVersion = project.version.toString()
    inputs.property("toolVersion", toolVersion)
    filesMatching("fsa-version.properties") {
        expand("version" to toolVersion)
    }
}

spotless {
    java {
        target("src/main/java/**/*.java", "src/test/java/**/*.java", "src/nullawayCanary/java/**/*.java")
        palantirJavaFormat(libs.versions.palantir.java.format.get())
        licenseHeaderFile(rootProject.file("gradle/license-header.txt"))
        endWithNewline()
        trimTrailingWhitespace()
    }
    // end-to-end のフィクスチャの .java（解析の入力）。ヘッダーの抜けだけを確かめ、コードの形と行の構成は変えない（整形は当てない）
    format("fixtureJava") {
        target("src/test/resources/fixtures/**/*.java")
        licenseHeaderFile(rootProject.file("gradle/license-header.txt"), "package ")
    }
}
