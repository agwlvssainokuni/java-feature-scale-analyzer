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
 * 許可した依存の一覧（`gradle/runtime-dependency-allowlist.csv`）の1行。
 *
 * @property module 依存の座標（`group:artifact`）
 * @property version 版
 * @property license 依存が示すライセンス（SPDX の式。例：`EPL-2.0 OR LGPL-2.1-only`）
 * @property chosenLicense 選んだライセンス（[Allowlist.ALLOWED_LICENSES] のどれか）
 * @property networkCapable 通信の機能を持つかの記録（NOTICE には使わない）
 * @property conditions 使うときの条件の記録（NOTICE には使わない）
 * @property checkedAt ライセンスを確かめた日
 */
data class AllowlistRow(
    val module: String,
    val version: String,
    val license: String,
    val chosenLicense: String,
    val networkCapable: String,
    val conditions: String,
    val checkedAt: String,
) {
    /** 座標の `group` の部分。 */
    val group: String
        get() = module.substringBefore(':')

    /** 座標の `artifact` の部分。 */
    val artifact: String
        get() = module.substringAfter(':')
}

/** 許可した依存の一覧の読み込みと、選んだライセンスの確かめ。 */
object Allowlist {

    /** 一覧の見出し（列の並び）。 */
    val HEADER: List<String> =
        listOf("module", "version", "license", "chosenLicense", "networkCapable", "conditions", "checkedAt")

    /**
     * 選んでよいライセンス（Apache-2.0 と互換のものだけ。project.md の Mandated、NFR6.5）。
     * それぞれの本文を `gradle/licenses/<ライセンス>.txt` に置く。
     */
    val ALLOWED_LICENSES: List<String> = listOf("Apache-2.0", "EPL-2.0", "MIT")

    /** Spring Boot の起動の部品の座標（JAR の根に入り、`BOOT-INF/lib` には入らない。NFR6.11）。 */
    const val BOOT_LOADER_MODULE: String = "org.springframework.boot:spring-boot-loader"

    /**
     * 一覧の行を読む。空の行は飛ばす。
     *
     * @param lines ファイルの行（1行目は見出し）
     * @return 一覧の行（ファイルの並びのまま）
     * @throws NoticeException 見出し・列の数・座標の形・同じ座標の重複に誤りがあるとき
     */
    fun parse(lines: List<String>): List<AllowlistRow> {
        val nonBlank = lines.filter { it.isNotBlank() }
        if (nonBlank.isEmpty()) {
            throw NoticeException("許可した一覧が空です（見出しの行もありません）")
        }
        val header = nonBlank.first().split(",")
        if (header != HEADER) {
            throw NoticeException("許可した一覧の見出しが違います: $header（期待: $HEADER）")
        }
        val problems = mutableListOf<String>()
        val rows = mutableListOf<AllowlistRow>()
        for (line in nonBlank.drop(1)) {
            val cells = line.split(",")
            if (cells.size != HEADER.size) {
                problems += "許可した一覧の列の数が違います（${cells.size} 列、期待 ${HEADER.size} 列）: $line"
                continue
            }
            val row = AllowlistRow(cells[0], cells[1], cells[2], cells[3], cells[4], cells[5], cells[6])
            if (row.module.count { it == ':' } != 1 || row.group.isEmpty() || row.artifact.isEmpty()) {
                problems += "座標は group:artifact の形で書いてください: ${row.module}"
                continue
            }
            rows += row
        }
        val duplicates = rows.groupBy { it.module }.filterValues { it.size > 1 }.keys.sorted()
        duplicates.forEach { problems += "同じ座標の行が2つ以上あります: $it" }
        if (problems.isNotEmpty()) {
            throw NoticeException(problems)
        }
        return rows
    }

    /**
     * 選んだライセンスが許可したものかを確かめる（NFR6.5）。
     *
     * @return 許可していないライセンスを選んだ行ごとの問題の文（なければ空）
     */
    fun licenseProblems(rows: List<AllowlistRow>): List<String> =
        rows.sortedBy { it.module }.mapNotNull { row ->
            when {
                row.chosenLicense.isBlank() -> "選んだライセンス（chosenLicense）が空です: ${row.module}"
                row.chosenLicense !in ALLOWED_LICENSES ->
                    "許可していないライセンスを選んでいます: ${row.module}（${row.chosenLicense}。" +
                        "選べるのは ${ALLOWED_LICENSES.joinToString("・")}）"
                else -> null
            }
        }
}
