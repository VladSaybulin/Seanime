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
import ru.vladsaybulin.model.richtext.RichTextMedia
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
        val analytics = FakeRichTextParserAnalytics()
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
        val analytics = FakeRichTextParserAnalytics()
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

    @Test
    fun `poster is separate node and splits adjacent media groups`() {
        val result = parser.parse(
            """
            <span class="b-image"><img src="//img.test/one.jpg" data-width="4" data-height="2"></span>
            <div class="b-image b-poster"><img src="//img.test/poster.jpg" data-width="6" data-height="3"></div>
            <a class="b-image" href="https://ignored/link">ignored text<img src="//img.test/two.jpg" data-width="8" data-height="4"></a>
            """.trimIndent()
        )

        assertEquals(3, result.nodes.size)
        assertTrue(result.nodes[0] is RichTextNode.MediaGroup)
        assertTrue(result.nodes[1] is RichTextNode.Poster)
        assertTrue(result.nodes[2] is RichTextNode.MediaGroup)
    }

    @Test
    fun `groups adjacent media across whitespace text nodes and breaks by text br and hr`() {
        val grouped = parser.parse(
            """
            <span class="b-image"><img src="//img.test/one.jpg" data-width="4" data-height="2"></span>
            
            <div class="b-video"><a data-href="https://youtu.be/abcd"><img src="//img.test/pv.jpg" alt="pv"></a></div>
            
            <span class="b-image"><img src="//img.test/two.jpg" data-width="6" data-height="3"></span>
            Break
            <span class="b-image"><img src="//img.test/three.jpg" data-width="8" data-height="4"></span>
            """.trimIndent()
        )
        val firstGroup = grouped.nodes[0] as RichTextNode.MediaGroup
        assertEquals(3, firstGroup.items.size)
        assertEquals("Break", (grouped.nodes[1] as RichTextNode.Paragraph).text)
        assertEquals(1, (grouped.nodes[2] as RichTextNode.MediaGroup).items.size)

        val brokenByBr = parser.parse(
            """
            <span class="b-image"><img src="//img.test/a.jpg" data-width="2" data-height="1"></span><br>
            <span class="b-image"><img src="//img.test/b.jpg" data-width="2" data-height="1"></span>
            """.trimIndent()
        )
        assertEquals(2, brokenByBr.nodes.filterIsInstance<RichTextNode.MediaGroup>().size)

        val brokenByHr = parser.parse(
            """
            <span class="b-image"><img src="//img.test/a.jpg" data-width="2" data-height="1"></span>
            <hr>
            <span class="b-image"><img src="//img.test/b.jpg" data-width="2" data-height="1"></span>
            """.trimIndent()
        )
        assertEquals(2, brokenByHr.nodes.filterIsInstance<RichTextNode.MediaGroup>().size)
        assertTrue(brokenByHr.nodes.any { it is RichTextNode.HorizontalDivider })
    }

    @Test
    fun `image chooses webp 1x fallbacks to img and uses aspect ratio fallback`() {
        val analytics = FakeRichTextParserAnalytics()
        val parserWithAnalytics = HtmlToRichTextParserImpl(analytics)
        val result = parserWithAnalytics.parse(
            """
            <span class="b-image" data-width="400" data-height="200">
              <picture>
                <source type="image/webp" srcset="//img.test/w2.webp 2x, //img.test/w1.webp 1x">
                <img src="//img.test/fallback.jpg" alt="Poster">
              </picture>
            </span>
            <span class="b-image"><img src="//img.test/plain.jpg" data-width="0" data-height="100"></span>
            """.trimIndent()
        )
        val group = result.nodes.single() as RichTextNode.MediaGroup
        val first = group.items[0] as RichTextMedia.Image
        assertEquals("https://img.test/w1.webp", first.url)
        assertEquals("Poster", first.alternativeText)
        assertEquals(2f, first.aspectRatio)

        val second = group.items[1] as RichTextMedia.Image
        assertEquals("https://img.test/plain.jpg", second.url)
        assertEquals(1f, second.aspectRatio)
        assertTrue(analytics.reasons.contains("invalid_image_aspect_ratio"))
    }

    @Test
    fun `a b-image ignores href and inner text`() {
        val result = parser.parse(
            """
            <a class="b-image" href="https://example.com/ignored">
              should be ignored
              <img src="//img.test/item.jpg" data-width="2" data-height="1">
            </a>
            """.trimIndent()
        )

        assertEquals(1, result.nodes.size)
        val mediaGroup = result.nodes.single() as RichTextNode.MediaGroup
        val image = mediaGroup.items.single() as RichTextMedia.Image
        assertEquals("https://img.test/item.jpg", image.url)
    }

    @Test
    fun `video from b-video prefers data-href and external video links map to video media`() {
        val analytics = FakeRichTextParserAnalytics()
        val parserWithAnalytics = HtmlToRichTextParserImpl(analytics)
        val result = parserWithAnalytics.parse(
            """
            <div class="b-video youtube">
              <a data-href="//youtube.com/watch?v=abc" href="//youtube.com/watch?v=ignored">
                <img src="//img.test/preview.jpg" alt="Trailer">
              </a>
            </div>
            <div class="b-video">
              <a href="//rutube.ru/video/xyz">no preview</a>
            </div>
            <a class="b-link" href="//rutube.ru/video/1">Rutube</a>
            <a class="b-link" href="//sibnet.ru/video123">Sibnet</a>
            <a class="b-link" href="//youtu.be/qwerty">Youtube</a>
            """.trimIndent()
        )

        val mediaGroup = result.nodes.single() as RichTextNode.MediaGroup
        val first = mediaGroup.items[0] as RichTextMedia.Video
        assertEquals("https://youtube.com/watch?v=abc", first.url)
        assertEquals("https://img.test/preview.jpg", first.previewUrl)
        assertEquals("Trailer", first.alternativeText)

        val second = mediaGroup.items[1] as RichTextMedia.Video
        assertEquals("https://rutube.ru/video/xyz", second.url)
        assertEquals("", second.previewUrl)

        val externalHosts = mediaGroup.items.drop(2).map { (it as RichTextMedia.Video).url }
        assertEquals(
            listOf(
                "https://rutube.ru/video/1",
                "https://sibnet.ru/video123",
                "https://youtu.be/qwerty"
            ),
            externalHosts
        )
        assertTrue(analytics.reasons.contains("missing_video_preview"))
    }

    @Test
    fun `poster and media group inherit center alignment`() {
        val result = parser.parse(
            """
            <center>
              <span class="b-image"><img src="//img.test/a.jpg" data-width="2" data-height="1"></span>
              <div class="b-video"><a href="//youtube.com/watch?v=1"><img src="//img.test/p.jpg"></a></div>
              <div class="b-image b-poster"><img src="//img.test/poster.jpg" data-width="2" data-height="1"></div>
            </center>
            """.trimIndent()
        )

        val mediaGroup = result.nodes[0] as RichTextNode.MediaGroup
        val poster = result.nodes[1] as RichTextNode.Poster
        assertEquals(RichTextAlign.Center, mediaGroup.align)
        assertEquals(RichTextAlign.Center, poster.align)
    }

    @Test
    fun `pre code blocks preserve formatting and inline code applies style`() {
        val result = parser.parse(
            """
            <pre class="b-code" data-language="kotlin">fun test() {<br>  println(&lt;Tag&gt;)<span class="hljs-comment"> // comment</span><br>}</pre>
            <pre class="b-code-v2"><code class="language-javascript">const x = 1;</code></pre>
            before <code class="b-code_inline">inline</code> after
            """.trimIndent()
        )

        val firstCode = result.nodes[0] as RichTextNode.Code
        assertEquals("kotlin", firstCode.language)
        assertTrue(firstCode.code.contains("println(<Tag>)"))
        assertTrue(firstCode.code.contains("\n"))

        val secondCode = result.nodes[1] as RichTextNode.Code
        assertEquals("javascript", secondCode.language)
        assertEquals("const x = 1;", secondCode.code)

        val paragraph = result.nodes[2] as RichTextNode.Paragraph
        val codeRange = paragraph.styles.single { it.item == RichTextStyle.Code }
        assertEquals("inline", paragraph.text.substring(codeRange.start, codeRange.end))
    }

    @Test
    fun `entry carousel parses supported card types and wall posters and skips invalid cards`() {
        val analytics = FakeRichTextParserAnalytics()
        val parserWithAnalytics = HtmlToRichTextParserImpl(analytics)
        val result = parserWithAnalytics.parse(
            """
            <div class="cc-entries">
              <article class="b-catalog_entry c-anime" id="anime_101">
                <a class="cover" title="Cover fallback">
                  <picture>
                    <source type="image/webp" srcset="//img.test/a.webp 2x, //img.test/a1.webp 1x">
                    <img src="//img.test/a.jpg">
                  </picture>
                </a>
                <span class="name-ru">Аниме</span><span class="name-en">Anime</span>
                <div class="misc"><span>TV</span><span>2026</span></div>
              </article>
              <article class="b-catalog_entry c-manga" data-id="202">
                <span class="name-en">Manga</span>
                <div class="misc">Publishing</div>
              </article>
              <article class="b-catalog_entry c-character" id="303"><span class="name-ru">Персонаж</span></article>
              <article class="b-catalog_entry c-person" id="404"><span class="name-en">Person</span></article>
              <article class="b-catalog_entry c-anime" id="0"></article>
              <article class="b-catalog_entry" id="505"></article>
            </div>
            <article class="b-catalog_entry c-anime" id="606"><a class="cover" title="Wall Item"><img src="//img.test/wall.jpg"></a></article>
            """.trimIndent()
        )

        val firstCarousel = result.nodes[0] as RichTextNode.EntryCarousel
        assertEquals(4, firstCarousel.entries.size)

        val anime = firstCarousel.entries[0]
        assertEquals(Entry.Type.Title, anime.entryType)
        assertEquals(TitleType.Anime, anime.titleType)
        assertEquals(101L, anime.id)
        assertEquals("Аниме", anime.nameRu)
        assertEquals("Anime", anime.nameEn)
        assertEquals("https://img.test/a1.webp", anime.poster?.originalUrl)
        assertEquals("https://img.test/a.jpg", anime.poster?.previewUrl)
        assertEquals("TV", anime.firstInfo)
        assertEquals("2026", anime.secondInfo)

        val manga = firstCarousel.entries[1]
        assertEquals(Entry.Type.Title, manga.entryType)
        assertEquals(TitleType.Manga, manga.titleType)
        assertEquals("Publishing", manga.firstInfo)
        assertEquals(null, manga.secondInfo)

        val secondCarousel = result.nodes[1] as RichTextNode.EntryCarousel
        val wallEntry = secondCarousel.entries.single()
        assertEquals(606L, wallEntry.id)
        assertEquals(null, wallEntry.nameRu)
        assertEquals(null, wallEntry.nameEn)

        assertTrue(analytics.reasons.contains("invalid_catalog_entry_id"))
        assertTrue(analytics.reasons.contains("unknown_catalog_entry_type"))
    }

    @Test
    fun `inline spoiler promotes to spoiler block when containing image or pre`() {
        val imageSpoiler = parser.parse(
            """Before <span class="b-spoiler_inline"><span class="b-image"><img src="//img.test/i.jpg" data-width="2" data-height="1"></span></span> After"""
        )
        assertTrue(imageSpoiler.nodes.any { it is RichTextNode.SpoilerBlock })
        assertTrue(imageSpoiler.nodes.any { it is RichTextNode.MediaGroup && it.depth == 1 })

        val codeSpoiler = parser.parse(
            """Before <span class="b-spoiler_inline"><pre class="b-code">line</pre></span> After"""
        )
        assertTrue(codeSpoiler.nodes.any { it is RichTextNode.SpoilerBlock })
        assertTrue(codeSpoiler.nodes.any { it is RichTextNode.Code && it.depth == 1 })

        val externalVideoSpoiler = parser.parse(
            """Before <span class="b-spoiler_inline"><a class="b-link" href="//youtube.com/watch?v=abc">Watch</a></span> After"""
        )
        assertTrue(externalVideoSpoiler.nodes.any { it is RichTextNode.SpoilerBlock })
        assertTrue(externalVideoSpoiler.nodes.any {
            it is RichTextNode.MediaGroup &&
                it.depth == 1 &&
                it.items.singleOrNull() is RichTextMedia.Video
        })
    }

    @Test
    fun `external video links require supported paths`() {
        val result = parser.parse(
            """
            <a class="b-link" href="//youtube.com/channel/abc">YT channel</a>
            <a class="b-link" href="//youtube.com/watch?v=abc">YT watch</a>
            <a class="b-link" href="//vk.com/id1">VK profile</a>
            <a class="b-link" href="//vk.com/video123_456">VK video</a>
            <a class="b-link" href="//rutube.ru/">Rutube root</a>
            <a class="b-link" href="//rutube.ru/video/123">Rutube video</a>
            <a class="b-link" href="//vimeo.com/">Vimeo root</a>
            <a class="b-link" href="//vimeo.com/123">Vimeo video</a>
            """.trimIndent()
        )

        val videos = result.nodes
            .filterIsInstance<RichTextNode.MediaGroup>()
            .flatMap { group -> group.items }
            .filterIsInstance<RichTextMedia.Video>()
            .map { it.url }
        assertEquals(
            listOf(
                "https://youtube.com/watch?v=abc",
                "https://vk.com/video123_456",
                "https://rutube.ru/video/123",
                "https://vimeo.com/123"
            ),
            videos
        )

        val paragraphText = result.nodes
            .filterIsInstance<RichTextNode.Paragraph>()
            .joinToString(" ") { it.text }
        assertTrue(paragraphText.contains("YT channel"))
        assertTrue(paragraphText.contains("VK profile"))
        assertTrue(paragraphText.contains("Rutube root"))
        assertTrue(paragraphText.contains("Vimeo root"))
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

    private class FakeRichTextParserAnalytics : RichTextParserAnalytics {
        val reasons = mutableListOf<String>()

        override fun report(tagName: String?, reason: String) {
            reasons += reason
        }
    }
}
