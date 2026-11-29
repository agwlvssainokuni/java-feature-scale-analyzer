// Gradle（Kotlin DSL）のマルチモジュールのフィクスチャ（入力の読み込みのテスト）。テストの中で読むだけで、Gradle として動かさない
rootProject.name = "gradle-multi"

// include(":commented-out")
val docs = "https://example.com//include(\":not-a-module\")"
include(":core", ":web:api")
