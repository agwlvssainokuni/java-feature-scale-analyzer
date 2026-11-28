import net.ltgt.gradle.errorprone.errorprone

plugins {
    java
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
