// 本体のビルドで使う NOTICE の組み立ての関数（security-design 1 の「試せる作り」）。
// 依存の版は本体の Version Catalog を読み、版の置き場を1つに保つ。
rootProject.name = "buildSrc"

dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}
