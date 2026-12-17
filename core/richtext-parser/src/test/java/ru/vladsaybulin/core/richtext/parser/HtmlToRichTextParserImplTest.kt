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
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextStyle
import ru.vladsaybulin.model.title.TitleType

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

    @Test
    fun `parse seanime entry links`() {
        val cases = listOf(
            """<a class="bubbled b-link" data-attrs='{"type":"person","id":11}'>P</a>""" to
                RichTextLink.SeanimeEntry(Entry.Type.Person, null, 11),
            """<a class="bubbled b-link" data-attrs='{"type":"character","id":12}'>C</a>""" to
                RichTextLink.SeanimeEntry(Entry.Type.Character, null, 12),
            """<a class="bubbled b-link" data-attrs='{"type":"anime","id":13}'>A</a>""" to
                RichTextLink.SeanimeEntry(Entry.Type.Title, TitleType.Anime, 13),
            """<a class="bubbled b-link" data-attrs='{"type":"manga","id":14}'>M</a>""" to
                RichTextLink.SeanimeEntry(Entry.Type.Title, TitleType.Manga, 14)
        )

        cases.forEach { (html, expected) ->
            val paragraph = parser.parse(html).nodes.single() as RichTextNode.Paragraph
            assertEquals(expected, paragraph.links.single().item)
        }
    }

    @Test
    fun `parse comment and external user links`() {
        val comment = parser.parse(
            """<a class="bubbled b-link" data-attrs='{"type":"comment","comment_id":21,"user_id":22}'>Nickname</a>"""
        ).nodes.single() as RichTextNode.Paragraph
        assertEquals(
            RichTextLink.Comment(commentId = 21, userId = 22, text = "Nickname"),
            comment.links.single().item
        )

        val user = parser.parse(
            """<a class="bubbled b-link" data-attrs='{"type":"user","id":23}'>User</a>"""
        ).nodes.single() as RichTextNode.Paragraph
        assertEquals(RichTextLink.User(23), user.links.single().item)

        val external = parser.parse("<a href=\"//example.com/path?a=1\">External</a>")
            .nodes.single() as RichTextNode.Paragraph
        assertEquals(RichTextLink.Url("https://example.com/path?a=1"), external.links.single().item)
    }

    @Test
    fun `link prefers russian name`() {
        val paragraph = parser.parse(
            """
            <a class="bubbled b-link" data-attrs='{"type":"anime","id":31}'>
              <span class="name-en">English Name</span>
              <span class="name-ru">Русское имя</span>
            </a>
            """.trimIndent()
        ).nodes.single() as RichTextNode.Paragraph

        assertEquals("Русское имя", paragraph.text)
        assertEquals(RichTextLink.SeanimeEntry(Entry.Type.Title, TitleType.Anime, 31), paragraph.links.single().item)
    }

    @Test
    fun `unknown type and broken json fallback to text and report analytics`() {
        val analytics = RecordingAnalytics()
        val parserWithAnalytics = HtmlToRichTextParserImpl(analytics)
        val unknown = parserWithAnalytics.parse(
            """<a class="bubbled b-link" data-attrs='{"type":"unknown","id":1}'>Unknown</a>"""
        ).nodes.single() as RichTextNode.Paragraph
        assertEquals("Unknown", unknown.text)
        assertTrue(unknown.links.isEmpty())

        val broken = parserWithAnalytics.parse(
            """<a class="bubbled b-link" data-attrs='{broken'>Broken</a>"""
        ).nodes.single() as RichTextNode.Paragraph
        assertEquals("Broken", broken.text)
        assertTrue(broken.links.isEmpty())
        assertTrue(analytics.reasons.any { it.startsWith("unknown_data_attrs_type") })
        assertTrue(analytics.reasons.any { it == "invalid_data_attrs_json" })
    }

    @Test
    fun `normalize urls and reject empty or invalid urls`() {
        val analytics = RecordingAnalytics()
        assertEquals("https://host/path", UrlNormalizer.normalize("//host/path", analytics))
        assertEquals(null, UrlNormalizer.normalize("   ", analytics))
        assertEquals(null, UrlNormalizer.normalize("javascript:alert(1)", analytics))
        assertTrue(analytics.reasons.contains("empty_url"))
        assertTrue(analytics.reasons.contains("invalid_url"))

        val external = parser.parse("<a href=\"javascript:alert(1)\">Bad link</a>")
            .nodes.single() as RichTextNode.Paragraph
        assertTrue(external.links.isEmpty())
        assertEquals("Bad link", external.text)
    }

    @Test
    fun `parse basic inline styles`() {
        val paragraph = parser.parse(
            "<b>Bold</b><i>Italic</i><s>Strike</s><u>Underline</u>"
        ).nodes.single() as RichTextNode.Paragraph

        assertTrue(paragraph.styles.any { it.item == RichTextStyle.Bold })
        assertTrue(paragraph.styles.any { it.item == RichTextStyle.Italic })
        assertTrue(paragraph.styles.any { it.item == RichTextStyle.Strikethrough })
        assertTrue(paragraph.styles.any { it.item == RichTextStyle.Underline })
    }

    @Test
    fun `parse headers colors sizes and nested style across double br`() {
        val h = parser.parse("<h6>Heading</h6>").nodes.single() as RichTextNode.Paragraph
        assertTrue(h.styles.any { it.item == RichTextStyle.Header(5) })

        val nested = parser.parse("<b><i>Nested</i></b>")
            .nodes.single() as RichTextNode.Paragraph
        assertTrue(nested.styles.any { it.item == RichTextStyle.Bold })
        assertTrue(nested.styles.any { it.item == RichTextStyle.Italic })

        val colored = parser.parse("<span style=\"color:#FF00AA\">Color</span>")
            .nodes.single() as RichTextNode.Paragraph
        assertEquals(0xFF00AAL, colored.styles.single().item.let { (it as RichTextStyle.Color).rgb })

        val sized = parser.parse("<span style=\"font-size:16px\">Size</span>")
            .nodes.single() as RichTextNode.Paragraph
        assertEquals(16.0f, sized.styles.single().item.let { (it as RichTextStyle.Size).size })

        val split = parser.parse("<b>line 1<br><br>line 2</b>")
        val paragraphs = split.nodes.filterIsInstance<RichTextNode.Paragraph>()
        assertEquals(2, paragraphs.size)
        paragraphs.forEach { paragraph ->
            val range = paragraph.styles.single()
            assertTrue(range.start >= 0)
            assertTrue(range.end <= paragraph.text.length)
            assertEquals(RichTextStyle.Bold, range.item)
        }
    }

    @Test
    fun `parse quote blocks with and without source`() {
        val noSource = parser.parse(
            "<blockquote class=\"b-quote-v2\"><div class=\"quote-content\">Quoted</div></blockquote>"
        )
        assertEquals(2, noSource.nodes.size)
        val quote = noSource.nodes[0] as RichTextNode.QuoteBlock
        assertEquals(0, quote.depth)
        assertEquals(null, quote.source)
        val quoteParagraph = noSource.nodes[1] as RichTextNode.Paragraph
        assertEquals("Quoted", quoteParagraph.text)
        assertEquals(1, quoteParagraph.depth)

        val divQuote = parser.parse(
            """
            <div class="b-quote">
              <div class="quoteable">
                <a data-attrs='{"type":"comment","commentId":41,"userId":42}'>
                  <img src="//example.com/avatar.png">Nickname
                </a>
              </div>
              <div class="quote-content">Div quote</div>
            </div>
            """.trimIndent()
        )
        val source = (divQuote.nodes[0] as RichTextNode.QuoteBlock).source!!
        assertEquals(41L, source.commentId)
        assertEquals(42L, source.userId)
        assertEquals("Nickname", source.text)
        assertEquals("https://example.com/avatar.png", source.userAvatar?.originalUrl)
    }

    @Test
    fun `parse spoiler block titles and null title`() {
        val titled = parser.parse(
            """
            <div class="b-spoiler">
              <label><b>Title</b><span class="marker">M</span></label>
              <div class="b-spoiler_content">Body</div>
            </div>
            """.trimIndent()
        )
        val spoiler = titled.nodes.filterIsInstance<RichTextNode.SpoilerBlock>().single()
        assertEquals(0, spoiler.depth)
        assertEquals("Title", spoiler.title?.text)
        assertTrue(spoiler.title?.styles?.any { it.item == RichTextStyle.Bold } == true)
        assertEquals(1, titled.nodes.filterIsInstance<RichTextNode.Paragraph>().single().depth)

        val titledBlock = parser.parse(
            "<div class=\"b-spoiler_block\"><span tabindex=\"0\">Details</span><p>Content</p></div>"
        )
        val spoilerBlock = titledBlock.nodes.filterIsInstance<RichTextNode.SpoilerBlock>().single()
        assertEquals("Details", spoilerBlock.title?.text)

        val untitled = parser.parse("<div class=\"b-spoiler\"><div>Body only</div></div>")
        val untitledSpoiler = untitled.nodes.filterIsInstance<RichTextNode.SpoilerBlock>().single()
        assertEquals(null, untitledSpoiler.title)
    }

    @Test
    fun `parse inline spoiler range`() {
        val paragraph = parser.parse(
            "Before <span class=\"b-spoiler_inline\">Secret <b>text</b></span> after"
        ).nodes.single() as RichTextNode.Paragraph
        val range = paragraph.inlineSpoilers.single()
        assertEquals("Secret text", paragraph.text.substring(range.start, range.end))
    }

    @Test
    fun `promote inline spoiler with double br and quote`() {
        val doubleBreak = parser.parse(
            "Before<span class=\"b-spoiler_inline\">A<br><br>B</span>After"
        )
        assertTrue(doubleBreak.nodes.any { it is RichTextNode.SpoilerBlock })
        assertEquals(0, doubleBreak.nodes.filterIsInstance<RichTextNode.Paragraph>()
            .firstOrNull { it.text == "Before" }?.depth)

        val nestedQuote = parser.parse(
            "Before<span class=\"b-spoiler_inline\"><blockquote class=\"b-quote-v2\"><div class=\"quote-content\">Quote</div></blockquote></span>After"
        )
        val promoted = nestedQuote.nodes.filterIsInstance<RichTextNode.SpoilerBlock>()
        assertEquals(1, promoted.size)
        assertTrue(nestedQuote.nodes.any {
            it is RichTextNode.QuoteBlock && it.depth == 1
        })
    }

    @Test
    fun `spoiler inside quote preserves flat depths`() {
        val result = parser.parse(
            """
            <div class="b-spoiler">
              <blockquote class="b-quote-v2">
                <div class="quote-content">
                  <div class="b-spoiler_block"><span tabindex="0">Inner</span><p>Deep</p></div>
                </div>
              </blockquote>
              After
            </div>
            """.trimIndent()
        )
        val depths = result.nodes.map { it.depth }
        assertTrue(depths.contains(0))
        assertTrue(depths.contains(1))
        assertTrue(depths.contains(2))

        val quoteIndex = result.nodes.indexOfFirst { it is RichTextNode.QuoteBlock }
        val nestedSpoilerIndex = result.nodes.indexOfFirst { it is RichTextNode.SpoilerBlock && it.depth == 2 }
        assertTrue(quoteIndex >= 0)
        assertTrue(nestedSpoilerIndex > quoteIndex)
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

    private class RecordingAnalytics : RichTextParserAnalytics {
        val reasons = mutableListOf<String>()

        override fun report(tagName: String?, reason: String) {
            reasons += reason
        }
    }
}
