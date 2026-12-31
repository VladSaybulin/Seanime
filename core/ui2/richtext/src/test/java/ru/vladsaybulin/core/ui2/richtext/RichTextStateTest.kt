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

package ru.vladsaybulin.core.ui2.richtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.vladsaybulin.core.ui2.richtext.RichTextNodeMask.Companion.MAX_DEPTH
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextNode.Paragraph.Range
import ru.vladsaybulin.model.richtext.RichTextStyle

class RichTextStateTest {

    @Test
    fun `collapsed spoilers hide only descendants`() {
        val nodes = listOf(
            paragraph(depth = 0, text = "Before"),
            spoiler(depth = 0),
            paragraph(depth = 1, text = "Hidden"),
            spoiler(depth = 1),
            paragraph(depth = 2, text = "Nested and hidden"),
            paragraph(depth = 0, text = "After")
        )
        val state = RichTextState(
            richText = RichText(nodes),
            initiallyExpandedSpoilers = emptySet()
        )

        assertEquals(listOf(0, 1, 5), state.visibleSourceIndices)
        assertFalse(state.isSpoilerExpanded(1))
    }

    @Test
    fun `expanding spoiler reveals descendants until next sibling`() {
        val nodes = listOf(
            spoiler(depth = 0),
            paragraph(depth = 1, text = "Visible"),
            paragraph(depth = 0, text = "Sibling")
        )
        val state = RichTextState(
            richText = RichText(nodes),
            initiallyExpandedSpoilers = emptySet()
        )

        state.toggleSpoiler(0)

        assertTrue(state.isSpoilerExpanded(0))
        assertEquals(setOf(0), state.expandedSpoilerIndices)
        assertEquals(listOf(0, 1, 2), state.visibleSourceIndices)
        assertEquals(ContainerType.Spoiler, state.blockMaskFor(1).levelAt(0).type)
        assertEquals(ContainerPart.Single, state.blockMaskFor(1).levelAt(0).part)

        state.toggleSpoiler(0)

        assertFalse(state.isSpoilerExpanded(0))
        assertEquals(listOf(0, 2), state.visibleSourceIndices)
    }

    @Test
    fun `nested expanded spoiler creates separate container levels`() {
        val nodes = listOf(
            spoiler(depth = 0),
            spoiler(depth = 1),
            paragraph(depth = 2, text = "Nested content"),
            paragraph(depth = 0, text = "Outside")
        )
        val state = RichTextState(
            richText = RichText(nodes),
            initiallyExpandedSpoilers = setOf(0, 1)
        )

        assertEquals(listOf(0, 1, 2, 3), state.visibleSourceIndices)
        assertEquals(ContainerType.Spoiler, state.blockMaskFor(1).levelAt(0).type)
        assertEquals(ContainerType.None, state.blockMaskFor(1).levelAt(1).type)
        assertEquals(ContainerType.Spoiler, state.blockMaskFor(2).levelAt(1).type)
        assertEquals(ContainerPart.Single, state.blockMaskFor(2).levelAt(1).part)
        assertEquals(ContainerType.None, state.blockMaskFor(3).levelAt(0).type)
    }

    @Test
    fun `collapsed nested spoiler hides deeper descendants but keeps following siblings`() {
        val nodes = listOf(
            spoiler(depth = 0),
            spoiler(depth = 1),
            paragraph(depth = 2, text = "Hidden"),
            paragraph(depth = 1, text = "Following sibling"),
            paragraph(depth = 2, text = "Visible sibling"),
            paragraph(depth = 0, text = "Outside")
        )
        val state = RichTextState(
            richText = RichText(nodes),
            initiallyExpandedSpoilers = setOf(0)
        )

        assertEquals(listOf(0, 1, 3, 4, 5), state.visibleSourceIndices)
    }

    @Test
    fun `collapse all spoilers hides every descendant`() {
        val nodes = listOf(
            spoiler(depth = 0),
            paragraph(depth = 1, text = "Hidden A"),
            spoiler(depth = 0),
            paragraph(depth = 1, text = "Hidden B")
        )
        val state = RichTextState(
            richText = RichText(nodes),
            initiallyExpandedSpoilers = setOf(0, 2)
        )

        state.collapseAllSpoilers()

        assertTrue(state.expandedSpoilerIndices.isEmpty())
        assertEquals(listOf(0, 2), state.visibleSourceIndices)
    }

    @Test
    fun `toggle ignores paragraphs and invalid indices`() {
        val nodes = listOf(
            paragraph(depth = 0, text = "Paragraph"),
            spoiler(depth = 0)
        )
        val state = RichTextState(RichText(nodes))

        state.toggleSpoiler(-1)
        state.toggleSpoiler(2)
        state.toggleSpoiler(0)

        assertTrue(state.expandedSpoilerIndices.isEmpty())
        assertEquals(listOf(0, 1), state.visibleSourceIndices)
    }

    @Test
    fun `two consecutive containers of same type do not merge`() {
        val nodes = listOf(
            spoiler(depth = 0),
            paragraph(depth = 1, text = "A"),
            spoiler(depth = 0),
            paragraph(depth = 1, text = "B")
        )

        val state = RichTextState(
            richText = RichText(nodes),
            initiallyExpandedSpoilers = setOf(0, 2)
        )

        assertEquals(ContainerPart.Single, state.blockMaskFor(1).levelAt(0).part)
        assertEquals(ContainerPart.Single, state.blockMaskFor(3).levelAt(0).part)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `node depth outside supported range is rejected`() {
        val nodes = listOf(paragraph(depth = MAX_DEPTH, text = "Too deep"))

        RichTextState(RichText(nodes))
    }
}

fun paragraph(
    depth: Int,
    text: String,
    align: RichTextAlign = RichTextAlign.Start,
    styles: List<Range<RichTextStyle>> = emptyList(),
    links: List<Range<RichTextLink>> = emptyList(),
    smiles: List<Range<String>> = emptyList(),
    inlineSpoilers: List<Range<Unit>> = emptyList()
) = RichTextNode.Paragraph(depth, text, align, styles, links, smiles, inlineSpoilers)

fun spoiler(depth: Int) = RichTextNode.SpoilerBlock(depth)

fun quote(depth: Int) = RichTextNode.QuoteBlock(depth, source = null)
