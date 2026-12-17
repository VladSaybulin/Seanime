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

package ru.vladsaybulin.model.richtext

import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.common.Image
import ru.vladsaybulin.model.title.TitleType

/**
 * Base node for rich text.
 *
 * All nodes are stored in one flat list and must preserve render order.
 * [depth] defines logical nesting for block structures.
 */
sealed interface RichTextNode {

    /** Nesting level in the flat rich text list. */
    val depth: Int

    /** Text paragraph with inline ranges for styles, links, smiles, and inline spoilers. */
    data class Paragraph(
        override val depth: Int,
        val text: String,
        val align: RichTextAlign,
        val styles: List<Range<RichTextStyle>>,
        val links: List<Range<RichTextLink>>,
        val smiles: List<Range<String>>,
        val inlineSpoilers: List<Range<Unit>>
    ) : RichTextNode {
        /** Range [start, end) inside [Paragraph.text]. */
        data class Range<T>(
            val start: Int,
            val end: Int,
            val item: T
        )
    }

    /**
     * Poster image node.
     *
     * In UI it should expand to the available screen size while preserving aspect ratio.
     *
     * @param image The poster image media content
     * @param align Horizontal alignment of the poster
     */
    data class Poster(
        override val depth: Int,
        val image: RichTextMedia.Image,
        val align: RichTextAlign,
    ) : RichTextNode

    /**
     * Mixed media gallery block supporting images and videos.
     *
     * @param items List of media items (images and/or videos) to display in the gallery
     * @param align Horizontal alignment of the gallery
     */
    data class MediaGroup(
        override val depth: Int,
        val items: List<RichTextMedia>,
        val align: RichTextAlign
    ) : RichTextNode

    /**
     * Expandable spoiler block.
     *
     * This node is only the block head. Content is represented by the following nodes in the same
     * flat list while `this.depth < child.depth`. The block ends when a node with depth less than
     * or equal to this block depth is reached.
     *
     * [title] is the title delegate. If `null`, UI should use a default paragraph as the title.
     */
    data class SpoilerBlock(
        override val depth: Int,
        val title: Paragraph?
    ) : RichTextNode {
        constructor(title: Paragraph) : this(title.depth, title)
        constructor(depth: Int) : this(depth, null)
    }

    /**
     * Quote block.
     *
     * This node is only the block head. Content is represented by the following nodes in the same
     * flat list while `this.depth < child.depth`. The block ends when a node with depth less than
     * or equal to this block depth is reached.
     */
    data class QuoteBlock(
        override val depth: Int,
        val source: Source?
    ) : RichTextNode {
        data class Source(
            val commentId: Long,
            val userId: Long,
            val text: String, // User nickname or original source
            val userAvatar: Image?
        )
    }

    /**
     * Code block
     * @param language optional a language hint.
     */
    data class Code(
        override val depth: Int,
        val language: String?,
        val code: String
    ) : RichTextNode

    /** Carousel of app entries with optional metadata. */
    data class EntryCarousel(
        override val depth: Int,
        val entries: List<EntryWithMisc>
    ) : RichTextNode {
        /**
         * Single carousel item.
         *
         * [firstInfo] and [secondInfo] are optional extra strings
         * (for example year and studio).
         */
        data class EntryWithMisc(
            override val entryType: Entry.Type,
            val titleType: TitleType?,
            override val id: Long,
            val nameEn: String?,
            override val nameRu: String?,
            override val poster: Image?,
            val firstInfo: String?,
            val secondInfo: String?
        ) : Entry {
            override val name: String
                get() = nameEn ?: ""

            init {
                require(entryType != Entry.Type.Title || titleType != null) {
                    "titleType must be provided for Title entry type"
                }
            }
        }
    }

    /**
     * Horizontal divider
     */
    data class HorizontalDivider(override val depth: Int) : RichTextNode
}