// Gradle（Kotlin DSL）のマルチモジュールのフィクスチャ（u4）。テストの中で読むだけで、Gradle として動かさない
rootProject.name = "gradle-multi"

// include(":commented-out")
val docs = "https://example.com//include(\":not-a-module\")"
include(":core", ":web:api")
