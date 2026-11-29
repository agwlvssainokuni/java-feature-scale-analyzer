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
 * MIT の依存の著作権の表示の決め方（NFR6.4）。
 *
 * 1. 写した告知のファイルに著作権の表示があれば、それで足りる。
 * 2. なければ、自身の pom の `<organization><name>`。
 * 3. なければ、自身の pom の `<developers>` の名前（pom の順）。
 * 4. どれもなければ「元の配布物を参照」と書き、警告を出す（失敗にはしない）。
 */
sealed interface MitCopyright {

    /** NOTICE に書く1行。 */
    fun noticeLine(): String

    /** 写した告知のファイルに著作権の表示がある。 */
    data class InBundledFiles(val paths: List<String>) : MitCopyright {
        override fun noticeLine(): String = "see the copied license file(s) listed below"
    }

    /** pom の組織の名前から作る。 */
    data class FromOrganization(val name: String) : MitCopyright {
        override fun noticeLine(): String = "Copyright (c) $name"
    }

    /** pom の開発者の名前から作る。 */
    data class FromDevelopers(val names: List<String>) : MitCopyright {
        override fun noticeLine(): String = "Copyright (c) ${names.joinToString(", ")}"
    }

    /** 著作権の表示を見つけられない。元の配布物を参照させる。 */
    data class SeeOriginal(val source: String) : MitCopyright {
        override fun noticeLine(): String = "see the original distribution: $source"
    }

    companion object {
        /** 著作権の表示の行（`Copyright (c) ...`・`Copyright © ...`・`Copyright 2004-...`）。 */
        private val COPYRIGHT_LINE = Regex("(?im)^\\s*copyright\\s+(\\(c\\)|©|\\d)")

        /**
         * 著作権の表示を決める。
         *
         * @param copiedFiles 依存の jar から写した告知のファイル
         * @param pom 依存自身の pom の情報
         * @param source 入手先（[SeeOriginal] に使う）
         */
        fun decide(copiedFiles: List<CopiedNoticeFile>, pom: PomInfo, source: String): MitCopyright {
            val withCopyright = copiedFiles.filter { hasCopyrightLine(it.text) }.map { it.bundledPath }
            return when {
                withCopyright.isNotEmpty() -> InBundledFiles(withCopyright)
                pom.organizationName != null -> FromOrganization(pom.organizationName)
                pom.developerNames.isNotEmpty() -> FromDevelopers(pom.developerNames)
                else -> SeeOriginal(source)
            }
        }

        /** 文の中に著作権の表示の行があるか（MIT の本文の「copyright notice」などには当たらない）。 */
        fun hasCopyrightLine(text: String): Boolean = COPYRIGHT_LINE.containsMatchIn(text)
    }
}
