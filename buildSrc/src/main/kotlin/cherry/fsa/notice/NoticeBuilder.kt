/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cherry.fsa.notice

/**
 * 依存の jar から写した告知のファイル。
 *
 * @property bundledPath 実行可能 JAR の中で置くパス（[NoticeFiles.bundledPath]）
 * @property text ファイルの中身（UTF-8 として読んだもの。著作権の表示を探すのに使う）
 */
data class CopiedNoticeFile(val bundledPath: String, val text: String)

/**
 * 実行可能 JAR に同梱する、解決した依存の1つ。
 *
 * @property group group
 * @property artifact artifact
 * @property version 解決した版
 * @property pom 依存自身の pom の情報（pom がなければ [PomInfo.EMPTY]）
 * @property copiedFiles jar から写す告知のファイル
 */
data class BundledDependency(
    val group: String,
    val artifact: String,
    val version: String,
    val pom: PomInfo,
    val copiedFiles: List<CopiedNoticeFile>,
) {
    /** 座標（`group:artifact`）。 */
    val module: String
        get() = "$group:$artifact"
}

/**
 * ツール自身の告知。
 *
 * @property name ツールの名前
 * @property copyright 著作権の表示（例：`Copyright 2026 agwlvssainokuni`）
 */
data class ToolNotice(val name: String, val copyright: String)

/**
 * NOTICE の組み立ての入力。
 *
 * @property tool ツール自身の告知
 * @property rows 許可した依存の一覧の行
 * @property dependencies 同梱する、解決した依存（並びは問わない）
 * @property requiredVersions 版を別の値に合わせる依存（座標 → 版。例：spring-boot-loader → Spring Boot の版）
 */
data class NoticeInput(
    val tool: ToolNotice,
    val rows: List<AllowlistRow>,
    val dependencies: List<BundledDependency>,
    val requiredVersions: Map<String, String> = emptyMap(),
)

/**
 * NOTICE の組み立ての結果。
 *
 * @property text NOTICE の中身（改行は LF）
 * @property warnings 失敗にはしない注意（著作権の表示を見つけられない MIT の依存など）
 */
data class NoticeResult(val text: String, val warnings: List<String>)

/** 許可した一覧と解決した依存から NOTICE を組み立てる（NFR6.2〜NFR6.5・NFR6.11）。 */
object NoticeBuilder {

    private const val RULE = "------------------------------------------------------------------------"

    /**
     * NOTICE を組み立てる。依存は座標（`group:artifact`）の辞書順に並べる。
     *
     * @throws NoticeException 一覧にない依存、一覧にあって解決されない依存、版の食い違い、
     *     許可していないライセンスがあるとき（見つけた問題をまとめて示す）
     */
    fun build(input: NoticeInput): NoticeResult {
        checkConsistency(input)
        val rowsByModule = input.rows.associateBy { it.module }
        val warnings = mutableListOf<String>()
        val lines = mutableListOf<String>()
        lines += header(input.tool)
        for (dependency in input.dependencies.sortedBy { it.module }) {
            val row = rowsByModule.getValue(dependency.module)
            lines += ""
            lines += RULE
            lines += entry(dependency, row, warnings)
        }
        return NoticeResult(lines.joinToString(separator = "\n", postfix = "\n"), warnings)
    }

    /**
     * 依存の入手先：自身の pom の `<url>`、なければ `<scm><url>`、なければ Maven Central の座標。
     */
    fun sourceOf(dependency: BundledDependency): String =
        dependency.pom.url
            ?: dependency.pom.scmUrl
            ?: "Maven Central, ${dependency.module}:${dependency.version}"

    private fun checkConsistency(input: NoticeInput) {
        val problems = mutableListOf<String>()
        problems += Allowlist.licenseProblems(input.rows)
        val rowsByModule = input.rows.associateBy { it.module }
        val resolvedModules = input.dependencies.map { it.module }.toSet()
        for (dependency in input.dependencies.sortedBy { it.module }) {
            val row = rowsByModule[dependency.module]
            when {
                row == null -> problems += "一覧にない依存です: ${dependency.module}:${dependency.version}"
                row.version != dependency.version ->
                    problems +=
                        "版が一覧と違います: ${dependency.module}（一覧: ${row.version}、実際: ${dependency.version}）"
            }
        }
        for (row in input.rows.sortedBy { it.module }) {
            if (row.module !in resolvedModules) {
                problems += "一覧にあるのに解決されない依存です: ${row.module}:${row.version}"
            }
        }
        for ((module, required) in input.requiredVersions.toSortedMap()) {
            val row = rowsByModule[module]
            if (row != null && row.version != required) {
                problems += "版が合っていません: $module（一覧: ${row.version}、合わせる版: $required）"
            }
        }
        if (problems.isNotEmpty()) {
            throw NoticeException(problems)
        }
    }

    private fun header(tool: ToolNotice): List<String> = listOf(
        tool.name,
        tool.copyright,
        "",
        "This product is licensed under the Apache License, Version 2.0.",
        "The license text is META-INF/LICENSE in the executable JAR",
        "(LICENSE in the source repository).",
        "",
        "This product bundles the third-party components listed below, sorted by",
        "their Maven coordinates (group:artifact). The text of each chosen license",
        "is in ${NoticeFiles.LICENSES_DIR}/<license>.txt in the executable JAR, and the license",
        "and notice files found in each component's original JAR are copied to",
        "${NoticeFiles.LICENSES_DIR}/<group>/<artifact>/ in the executable JAR.",
    )

    private fun entry(dependency: BundledDependency, row: AllowlistRow, warnings: MutableList<String>): List<String> {
        val source = sourceOf(dependency)
        val lines = mutableListOf<String>()
        lines += "${dependency.module}:${dependency.version}"
        lines += "  Name: ${dependency.pom.name ?: dependency.artifact}"
        lines +=
            if (row.license == row.chosenLicense) {
                "  License: ${row.chosenLicense}"
            } else {
                "  License: ${row.chosenLicense} (chosen from: ${row.license})"
            }
        lines += "  License text: ${NoticeFiles.licenseTextPath(row.chosenLicense)}"
        lines += "  Source: $source"
        if (row.chosenLicense == "EPL-2.0") {
            lines += "  The source code of this component is available under the EPL-2.0"
            lines += "  from the source location above."
        }
        if (row.chosenLicense == "MIT") {
            val copyright = MitCopyright.decide(dependency.copiedFiles, dependency.pom, source)
            if (copyright is MitCopyright.SeeOriginal) {
                warnings += "MIT の依存の著作権の表示を見つけられません（元の配布物を参照と書きます）: ${dependency.module}"
            }
            lines += "  Copyright: ${copyright.noticeLine()}"
        }
        if (dependency.copiedFiles.isEmpty()) {
            lines += "  Copied files: none (the original JAR contains no license or notice file)"
        } else {
            lines += "  Copied files:"
            dependency.copiedFiles.map { it.bundledPath }.sorted().forEach { lines += "    $it" }
        }
        return lines
    }
}
