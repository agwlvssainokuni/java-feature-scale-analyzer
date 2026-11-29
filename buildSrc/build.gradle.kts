// NOTICE とライセンスの表記を組み立てる純粋な関数（Gradle の型に依存しない）と、そのテスト。
// ビルドの時だけ使い、配布物には含めない。
plugins {
    `kotlin-dsl`
    alias(libs.plugins.spotless)
}

repositories {
    mavenCentral()
    gradlePluginPortal()
}

dependencies {
    // テスト時だけ使う依存（版は本体と同じく Spring Boot の BOM に従う）
    testImplementation(platform(libs.spring.boot.dependencies))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

// 本体のビルドが buildSrc の jar を作るたびに、テストとライセンスヘッダーの確かめ（check）を続けて動かし、
// 失敗すれば本体のビルドも止める。buildSrc の check は本体の ./gradlew check から直接は呼べず、
// テストのコンパイルが jar を使うため dependsOn にはできないので、finalizedBy でつなぐ（security-design 1：ビルドのたびに動く）。
tasks.jar {
    finalizedBy(tasks.check)
}

spotless {
    // ライセンスヘッダーの抜けだけを確かめる（整形の道具は使わない）
    kotlin {
        target("src/**/*.kt")
        licenseHeaderFile(file("../gradle/license-header.txt"))
    }
}
