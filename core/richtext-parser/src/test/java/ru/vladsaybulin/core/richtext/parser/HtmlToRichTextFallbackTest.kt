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
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.vladsaybulin.model.richtext.RichTextNode

class HtmlToRichTextFallbackTest {

    @Test
    fun `empty and malformed html never throws and only keeps visible text`() {
        val parser = parser()

        assertTrue(parser.parse("").nodes.isEmpty())
        assertTrue(parser.parse(" \n\t\r ").nodes.isEmpty())

        val unclosed = parser.parse("<div><b>first <i>second<br><br>third")
        assertEquals(
            listOf("first second\n", "third"),
            unclosed.nodes.filterIsInstance<RichTextNode.Paragraph>().map { it.text }
        )
    }

    @Test
    fun `broken attrs ids and missing urls degrade to text`() {
        val analytics = FakeRichTextParserAnalytics()
        val parser = HtmlToRichTextParserImpl(analytics)
        val html = """
            <a class="bubbled b-link" data-attrs="{broken">broken json</a>
            <a class="bubbled b-link" data-attrs='{"type":"anime","id":0}'>zero id</a>
            <a class="bubbled b-link" data-attrs='{"type":"person","id":-1}'>negative id</a>
            <a>missing href</a>
            <span class="b-image">missing image src</span>
            <div class="b-video"><span>missing video href</span></div>
            <article class="b-catalog_entry c-anime" id="0"></article>
        """.trimIndent()

        val richText = parser.parse(html)
        val text = richText.nodes.filterIsInstance<RichTextNode.Paragraph>()
            .joinToString(" ") { it.text }

        listOf(
            "broken json",
            "zero id",
            "negative id",
            "missing href",
            "missing image src",
            "missing video href"
        ).forEach { expected -> assertTrue("$expected was dropped: $text", expected in text) }
        assertTrue(analytics.reasons.contains("invalid_data_attrs_json"))
        assertTrue(analytics.reasons.contains("invalid_data_attrs_id"))
        assertTrue(analytics.reasons.contains("empty_url"))
        assertTrue(analytics.reasons.contains("invalid_catalog_entry_id"))
    }

    @Test
    fun `deep html nesting is capped and retained as text`() {
        val analytics = FakeRichTextParserAnalytics()
        val parser = HtmlToRichTextParserImpl(analytics)
        val deepHtml = buildString {
            repeat(1200) { append("<div>") }
            append("deep content")
            repeat(1200) { append("</div>") }
        }

        val richText = parser.parse(deepHtml)
        val text = richText.nodes.filterIsInstance<RichTextNode.Paragraph>()
            .joinToString(" ") { it.text }

        assertTrue(text.contains("deep content"))
        assertTrue(
            analytics.reasons.contains("max_html_depth") ||
                analytics.reasons.contains("parser_fallback")
        )
    }

    @Test
    fun `untrusted media urls and unsupported tags stay non-fatal`() {
        val richText = parser().parse(
            """
            <a href="javascript:alert(1)">unsafe</a>
            <span class="b-image"><img src="javascript:alert(2)" alt="broken image"></span>
            <iframe src="https://example.com/embed"><p>frame fallback</p></iframe>
            <abbr title="abbreviation">abbr</abbr><cite>cite</cite><wbr><mark>mark</mark>
            """.trimIndent()
        )
        val text = richText.nodes.filterIsInstance<RichTextNode.Paragraph>()
            .joinToString(" ") { it.text }

        assertTrue(text.contains("unsafe"))
        assertTrue(text.contains("frame fallback"))
        assertTrue(text.contains("abbr"))
        assertTrue(text.contains("cite"))
        assertTrue(text.contains("mark"))
    }

    private fun parser() = HtmlToRichTextParserImpl(NoOpRichTextParserAnalytics)
}
