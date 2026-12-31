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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextMedia
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.title.TitleType

class HtmlToRichTextFixtureTest {

    @Test
    fun `sample parses posters galleries quotes spoilers and localized links`() {
        val (richText, analytics) = parseFixture("sample.html")

        assertRichTextInvariants(richText)
        assertEquals(11, richText.nodes.filterIsInstance<RichTextNode.QuoteBlock>().size)
        assertTrue(
            richText.nodes.filterIsInstance<RichTextNode.QuoteBlock>()
                .all { it.source == null }
        )

        val spoilers = richText.nodes.filterIsInstance<RichTextNode.SpoilerBlock>()
        assertEquals(9, spoilers.size)
        assertEquals(
            listOf(
                "на протяжении первых серий",
                "на грани",
                "заботливого",
                "хых",
                "тёмную дорожку",
                "здоровенную хреновину",
                "в случае",
                "кастанул",
                "Источники"
            ),
            spoilers.mapNotNull { it.title?.text }
        )

        assertTrue(richText.nodes.first() is RichTextNode.Poster)
        assertEquals(21, richText.nodes.filterIsInstance<RichTextNode.Poster>().size)
        assertEquals(
            56,
            richText.nodes.filterIsInstance<RichTextNode.MediaGroup>()
                .flatMap { it.items }
                .filterIsInstance<RichTextMedia.Image>()
                .size
        )

        val links = richText.links()
        assertTrue(links.any { it is RichTextLink.Url })
        assertTrue(
            links.filterIsInstance<RichTextLink.SeanimeEntry>()
                .any { it.entryType == Entry.Type.Person }
        )
        assertTrue(
            links.filterIsInstance<RichTextLink.SeanimeEntry>()
                .any { it.entryType == Entry.Type.Character }
        )
        assertTrue(
            links.filterIsInstance<RichTextLink.SeanimeEntry>()
                .any { it.titleType == TitleType.Anime }
        )
        assertNoUnexpectedFixtureEvents(analytics)
        printSummary("sample.html", richText, analytics)
    }

    @Test
    fun `sample2 parses source comments code carousel and videos`() {
        val (richText, analytics) = parseFixture("sample2.html")

        assertRichTextInvariants(richText)
        val quote = richText.nodes.filterIsInstance<RichTextNode.QuoteBlock>().single()
        assertEquals(10070450L, quote.source?.commentId)
        assertEquals(1328071L, quote.source?.userId)
        assertEquals("rizellen", quote.source?.text)
        assertNotNull(quote.source?.userAvatar)

        val comment = richText.links().filterIsInstance<RichTextLink.Comment>().single()
        assertEquals(14211864L, comment.commentId)
        assertEquals(1747314L, comment.userId)
        assertEquals("@Чмонkun", comment.text)

        val codeBlocks = richText.nodes.filterIsInstance<RichTextNode.Code>()
        assertEquals(2, codeBlocks.size)
        assertEquals(null, codeBlocks[0].language)
        assertEquals("css", codeBlocks[1].language)
        assertTrue(codeBlocks[0].code.contains("[b]multiline code[/b]"))
        assertTrue(codeBlocks[1].code.contains("display: none;"))

        val carousel = richText.nodes.filterIsInstance<RichTextNode.EntryCarousel>().single()
        assertEquals(listOf(1535L, 11757L), carousel.entries.map { it.id })
        assertEquals("Тетрадь смерти", carousel.entries[0].nameRu)
        assertEquals("Мастера Меча Онлайн", carousel.entries[1].nameRu)
        assertEquals("TV Сериал", carousel.entries[0].firstInfo)
        assertEquals("2006", carousel.entries[0].secondInfo)

        val videos = richText.nodes.filterIsInstance<RichTextNode.MediaGroup>()
            .flatMap { it.items }
            .filterIsInstance<RichTextMedia.Video>()
        assertEquals(6, videos.size)
        assertTrue(videos.any { it.url.startsWith("https://vkvideo.ru/video_ext.php?oid=") })
        assertTrue(videos.any { it.url.contains("&id=") && !it.url.contains("&amp;") })

        assertTrue(
            richText.nodes.filterIsInstance<RichTextNode.Paragraph>()
                .flatMap { it.styles }
                .any { it.item is ru.vladsaybulin.model.richtext.RichTextStyle.Code }
        )
        assertNoUnexpectedFixtureEvents(analytics)
        printSummary("sample2.html", richText, analytics)
    }

    @Test
    fun `sample3 preserves inline and block spoilers`() {
        val (richText, analytics) = parseFixture("sample3.html")

        assertRichTextInvariants(richText)
        val inlineSpoilers = richText.nodes
            .filterIsInstance<RichTextNode.Paragraph>()
            .flatMap { it.inlineSpoilers }
        assertEquals(1, inlineSpoilers.size)

        val spoilers = richText.nodes.filterIsInstance<RichTextNode.SpoilerBlock>()
        assertEquals(2, spoilers.size)
        assertEquals(
            listOf("спойлер с названием", "спойлер"),
            spoilers.map { it.title?.text }
        )
        assertTrue(richText.nodes.any {
            it is RichTextNode.Paragraph && it.text == "текст спойлера" && it.depth == 1
        })
        assertTrue(richText.nodes.any {
            it is RichTextNode.Paragraph && it.text == "Второй спойлер" && it.depth == 1
        })
        assertNoUnexpectedFixtureEvents(analytics)
        printSummary("sample3.html", richText, analytics)
    }

    private fun parseFixture(
        name: String
    ): Pair<RichText, FakeRichTextParserAnalytics> {
        val html = requireNotNull(javaClass.classLoader.getResource(name)) {
            "Missing fixture: $name"
        }.readText(Charsets.UTF_8)
        val analytics = FakeRichTextParserAnalytics()
        return HtmlToRichTextParserImpl(analytics).parse(html) to analytics
    }

    private fun assertNoUnexpectedFixtureEvents(analytics: FakeRichTextParserAnalytics) {
        val unexpected = setOf(
            "unknown_tag",
            "invalid_data_attrs_json",
            "invalid_quote_source_data_attrs",
            "invalid_quote_source_ids",
            "parser_fallback",
            "max_html_depth"
        )
        assertTrue(
            "Unexpected analytics: ${analytics.events}",
            analytics.events.none { event ->
                event.reason in unexpected || event.reason.startsWith("unknown_data_attrs_type")
            }
        )
    }

    private fun printSummary(
        name: String,
        richText: RichText,
        analytics: FakeRichTextParserAnalytics
    ) {
        val counts = richText.nodes.groupingBy { node ->
            node::class.simpleName.orEmpty()
        }.eachCount().entries.sortedBy { it.key }
        println("$name nodes=${richText.nodes.size} types=$counts analytics=${analytics.events}")
    }

    private fun RichText.links(): List<RichTextLink> {
        return nodes.filterIsInstance<RichTextNode.Paragraph>()
            .flatMap { paragraph -> paragraph.links.map { it.item } }
    }

    companion object {
        fun assertRichTextInvariants(richText: RichText) {
            assertTrue("RichText must not be empty", richText.nodes.isNotEmpty())
            assertEquals("Minimum depth must start at zero", 0, richText.nodes.minOf { it.depth })
            assertEquals("First node must be at root depth", 0, richText.nodes.first().depth)

            val activeBlocks = mutableListOf<Int>()
            richText.nodes.forEachIndexed { index, node ->
                assertTrue("Negative depth at node $index: $node", node.depth >= 0)
                while (activeBlocks.isNotEmpty() && activeBlocks.last() >= node.depth) {
                    activeBlocks.removeLast()
                }
                val expectedDepth = activeBlocks.lastOrNull()?.plus(1) ?: 0
                assertEquals(
                    "Depth at node $index does not return to its parent correctly",
                    expectedDepth,
                    node.depth
                )
                if (node is RichTextNode.QuoteBlock || node is RichTextNode.SpoilerBlock) {
                    val nextDepth = richText.nodes.getOrNull(index + 1)?.depth
                    if (nextDepth != null && nextDepth > node.depth) {
                        assertTrue(
                            "Block depth jump after node $index is greater than one",
                            nextDepth <= node.depth + 1
                        )
                    }
                    activeBlocks += node.depth
                }

                when (node) {
                    is RichTextNode.Paragraph -> assertParagraphInvariants(node)
                    is RichTextNode.Poster -> assertNormalizedUrl(node.image.url)
                    is RichTextNode.MediaGroup -> {
                        assertTrue("MediaGroup must not be empty", node.items.isNotEmpty())
                        node.items.forEach { media ->
                            when (media) {
                                is RichTextMedia.Image -> assertNormalizedUrl(media.url)
                                is RichTextMedia.Video -> {
                                    assertNormalizedUrl(media.url)
                                    if (media.previewUrl.isNotEmpty()) {
                                        assertNormalizedUrl(media.previewUrl)
                                    }
                                }
                            }
                        }
                    }
                    is RichTextNode.QuoteBlock -> {
                        node.source?.userAvatar?.let { avatar ->
                            assertNormalizedUrl(avatar.originalUrl)
                            assertNormalizedUrl(avatar.previewUrl)
                        }
                    }
                    is RichTextNode.EntryCarousel -> {
                        assertTrue("EntryCarousel must not be empty", node.entries.isNotEmpty())
                        node.entries.forEach { entry ->
                            entry.poster?.let { poster ->
                                assertNormalizedUrl(poster.originalUrl)
                                assertNormalizedUrl(poster.previewUrl)
                            }
                        }
                    }
                    is RichTextNode.SpoilerBlock -> node.title?.let(::assertParagraphInvariants)
                    is RichTextNode.Code,
                    is RichTextNode.HorizontalDivider -> Unit
                }
            }
        }

        private fun assertParagraphInvariants(paragraph: RichTextNode.Paragraph) {
            assertFalse(
                "Paragraph text must contain visible content",
                paragraph.text.isBlank()
            )
            assertRanges(paragraph.text, paragraph.styles, "style")
            assertRanges(paragraph.text, paragraph.links, "link")
            assertRanges(paragraph.text, paragraph.inlineSpoilers, "inline spoiler")
            assertRanges(paragraph.text, paragraph.smiles, "smile")
            paragraph.links.forEach { range ->
                if (range.item is RichTextLink.Url) {
                    assertNormalizedUrl((range.item as RichTextLink.Url).url)
                }
            }
        }

        private fun <T> assertRanges(
            text: String,
            ranges: List<RichTextNode.Paragraph.Range<T>>,
            label: String
        ) {
            ranges.forEach { range ->
                assertTrue(
                    "$label range out of bounds: $range for '${text.take(80)}'",
                    range.start >= 0 && range.start < range.end && range.end <= text.length
                )
            }
        }

        private fun assertNormalizedUrl(url: String) {
            assertFalse("Protocol-relative URL: $url", url.startsWith("//"))
            assertFalse("Undecoded HTML entity in URL: $url", url.contains("&amp;"))
        }
    }
}
