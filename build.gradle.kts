import net.ltgt.gradle.errorprone.errorprone

plugins {
    java
    jacoco
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spotless)
    alias(libs.plugins.errorprone)
}

group = "cherry.fsa"
version = "0.1.0-SNAPSHOT"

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
    implementation(libs.jackson.databind)
    implementation(libs.jackson.dataformat.yaml)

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

springBoot {
    mainClass = "cherry.fsa.app.FsaApplication"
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
}
