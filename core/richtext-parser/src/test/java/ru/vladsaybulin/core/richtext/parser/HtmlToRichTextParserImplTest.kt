/*
 * Copyright 2026 Vlad Saybulin
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.vladsaybulin.core.richtext.parser

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextNode

class HtmlToRichTextParserImplTest {

    private val parser = HtmlToRichTextParserImpl(analytics = NoOpRichTextParserAnalytics)

    @Test
    fun `parse plain text`() {
        val result = parser.parse("Hello world")

        assertEquals(
            listOf(paragraph("Hello world")),
            result.nodes
        )
    }

    @Test
    fun `parse html entities`() {
        val result = parser.parse("A &amp; B &lt; C &quot;D&quot;")

        assertEquals(
            listOf(paragraph("A & B < C \"D\"")),
            result.nodes
        )
    }

    @Test
    fun `parse single br as newline`() {
        val result = parser.parse("first<br>second")

        assertEquals(
            listOf(paragraph("first\nsecond")),
            result.nodes
        )
    }

    @Test
    fun `parse double br into paragraph split`() {
        val result = parser.parse("first<br>\n   <br>second")

        assertEquals(
            listOf(
                paragraph("first\n"),
                paragraph("second")
            ),
            result.nodes
        )
    }

    @Test
    fun `parse hr into horizontal divider`() {
        val result = parser.parse("before<hr>after")

        assertEquals(
            listOf(
                paragraph("before"),
                RichTextNode.HorizontalDivider(depth = 0),
                paragraph("after")
            ),
            result.nodes
        )
    }

    @Test
    fun `parse alignment tags and right-text class`() {
        val result = parser.parse(
            """
            |<center>centered</center>
            |<div class="right-text">aligned-right</div>
            |<div class="right">ignored-class</div>
            """.trimMargin()
        )

        assertEquals(
            listOf(
                paragraph("centered", align = RichTextAlign.Center),
                paragraph("aligned-right", align = RichTextAlign.End),
                paragraph("ignored-class", align = RichTextAlign.Start)
            ),
            result.nodes
        )
    }

    private fun paragraph(
        text: String,
        align: RichTextAlign = RichTextAlign.Start
    ) = RichTextNode.Paragraph(
        depth = 0,
        text = text,
        align = align,
        styles = emptyList(),
        links = emptyList(),
        smiles = emptyList(),
        inlineSpoilers = emptyList()
    )
}
