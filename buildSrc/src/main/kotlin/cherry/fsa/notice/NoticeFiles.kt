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

import java.util.Locale

/**
 * 依存の jar の中の告知のファイル（ライセンスと NOTICE）を見つけ、写す先を決める（NFR6.3、security-design 1）。
 */
object NoticeFiles {

    /** 写した告知のファイルを置く、実行可能 JAR の中のディレクトリ。 */
    const val LICENSES_DIR: String = "META-INF/licenses"

    /** 1つの告知のファイルの大きさの上限（バイト）。超えればビルドを失敗させる。 */
    const val MAX_NOTICE_FILE_BYTES: Long = 1L * 1024 * 1024

    /**
     * jar の項目が告知のファイルかを決める。
     *
     * ディレクトリでなく、パスが `META-INF/` で始まり、`META-INF/versions/` で始まらず、`.class` で終わらず、
     * 最後のパスの区切りの後のファイル名を小文字にしたものが `license` か `notice` を含むもの。
     *
     * @param entryName jar の項目の名前（区切りは `/`）
     * @param isDirectory ディレクトリの項目か
     */
    fun isNoticeEntry(entryName: String, isDirectory: Boolean): Boolean {
        if (isDirectory || entryName.endsWith("/")) {
            return false
        }
        if (!entryName.startsWith("META-INF/") || entryName.startsWith("META-INF/versions/")) {
            return false
        }
        if (entryName.endsWith(".class")) {
            return false
        }
        val fileName = entryName.substringAfterLast('/').lowercase(Locale.ROOT)
        return "license" in fileName || "notice" in fileName
    }

    /**
     * 告知のファイルを写す先（実行可能 JAR の中のパス）。
     *
     * `META-INF/licenses/<group>/<artifact>/` の下に、元の jar の `META-INF/` からの相対パスのまま置く。
     *
     * @param group 依存の group
     * @param artifact 依存の artifact
     * @param entryName 元の jar の項目の名前（[isNoticeEntry] が真のもの）
     */
    fun bundledPath(group: String, artifact: String, entryName: String): String {
        require(entryName.startsWith("META-INF/")) { "META-INF/ の下の項目ではありません: $entryName" }
        return "$LICENSES_DIR/$group/$artifact/${entryName.removePrefix("META-INF/")}"
    }

    /** 選んだライセンスの本文を置く、実行可能 JAR の中のパス（NFR6.4）。 */
    fun licenseTextPath(license: String): String = "$LICENSES_DIR/$license.txt"

    /**
     * 告知のファイルの大きさを確かめる。
     *
     * @throws NoticeException 上限を超えるとき
     */
    fun checkSize(module: String, entryName: String, size: Long) {
        if (size > MAX_NOTICE_FILE_BYTES) {
            throw NoticeException(
                "告知のファイルが大きすぎます（$size バイト、上限 $MAX_NOTICE_FILE_BYTES バイト）: $module の $entryName"
            )
        }
    }
}
