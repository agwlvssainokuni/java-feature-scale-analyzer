import net.ltgt.gradle.errorprone.errorprone

plugins {
    java
    jacoco
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
    alias(libs.plugins.errorprone)
}

group = "cherry.fsa"
version = "0.1.0"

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

    // ビルド時だけ使う道具（配布物に含めない）
    errorprone(libs.errorprone.core)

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
    useJUnitPlatform()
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
        val stale = allowed.keys - resolvedModules.map { it.first }.toSet()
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

tasks.processResources {
    val toolVersion = project.version.toString()
    inputs.property("toolVersion", toolVersion)
    filesMatching("fsa-version.properties") {
        expand("version" to toolVersion)
    }
}

spotless {
    java {
        target("src/main/java/**/*.java", "src/test/java/**/*.java")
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
