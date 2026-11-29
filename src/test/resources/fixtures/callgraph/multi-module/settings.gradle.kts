// 到達解析の end-to-end のフィクスチャ（FR3.1：モジュールをまたぐ呼び出し）。テストの中で読むだけで、Gradle として動かさない
rootProject.name = "multi-module"

include("web", "core")
