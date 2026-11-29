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

import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/**
 * 依存自身の pom から取り出した、NOTICE に書く情報。
 *
 * 親の pom はたどらない（親の組織の名前が子の著作者として出てしまうため。security-design 1）。
 *
 * @property name `<name>`
 * @property url `<url>`
 * @property scmUrl `<scm><url>`
 * @property organizationName `<organization><name>`
 * @property developerNames `<developers><developer><name>` の並び（pom の順）
 */
data class PomInfo(
    val name: String? = null,
    val url: String? = null,
    val scmUrl: String? = null,
    val organizationName: String? = null,
    val developerNames: List<String> = emptyList(),
) {
    companion object {
        /** pom がないときの空の情報。 */
        val EMPTY: PomInfo = PomInfo()

        /**
         * pom の XML を読む。`<project>` の直下の要素だけを見る（`<parent>` の中などは使わない）。
         *
         * DTD と外部の実体は読まない（ビルドの時に外へ接続しないため）。
         *
         * @throws NoticeException XML として読めないとき
         */
        fun parse(pomXml: String): PomInfo {
            val project = parseDocument(pomXml)
            if (project.tagName != "project") {
                throw NoticeException("pom の根の要素が project ではありません: ${project.tagName}")
            }
            return PomInfo(
                name = childText(project, "name"),
                url = childText(project, "url"),
                scmUrl = child(project, "scm")?.let { childText(it, "url") },
                organizationName = child(project, "organization")?.let { childText(it, "name") },
                developerNames = child(project, "developers")
                    ?.let { developers -> children(developers, "developer").mapNotNull { childText(it, "name") } }
                    .orEmpty(),
            )
        }

        private fun parseDocument(pomXml: String): Element {
            val factory = DocumentBuilderFactory.newInstance()
            try {
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
                factory.isXIncludeAware = false
                factory.isExpandEntityReferences = false
                return factory.newDocumentBuilder().parse(InputSource(StringReader(pomXml))).documentElement
            } catch (e: ParserConfigurationException) {
                throw IllegalStateException("XML の読み込みの設定に失敗しました", e)
            } catch (e: SAXException) {
                throw NoticeException("pom を XML として読めません: ${e.message}")
            }
        }

        private fun children(parent: Element, tagName: String): List<Element> {
            val nodes = parent.childNodes
            return (0 until nodes.length)
                .map { nodes.item(it) }
                .filter { it.nodeType == Node.ELEMENT_NODE }
                .map { it as Element }
                .filter { it.tagName == tagName }
        }

        private fun child(parent: Element, tagName: String): Element? = children(parent, tagName).firstOrNull()

        // 値が空のときと、親の pom をたどらないと決まらない Maven のプロパティ（${...}）を含むときは、ないものとする
        private fun childText(parent: Element, tagName: String): String? =
            child(parent, tagName)
                ?.textContent
                ?.trim()
                ?.replace(Regex("\\s+"), " ")
                ?.takeIf { it.isNotEmpty() && "\${" !in it }
    }
}
