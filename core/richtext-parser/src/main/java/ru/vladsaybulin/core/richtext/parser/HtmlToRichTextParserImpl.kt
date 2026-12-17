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

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextStyle

class HtmlToRichTextParserImpl(
    private val analytics: RichTextParserAnalytics = NoOpRichTextParserAnalytics
) : HtmlToRichTextParser {

    override fun parse(html: String): RichText {
        val body = Jsoup.parseBodyFragment(html).body()
        val result = mutableListOf<RichTextNode>()
        val paragraphBuilder = ParagraphBuilder()
        traverseChildren(
            nodes = body.childNodes(),
            context = ParseContext(depth = 0, align = RichTextAlign.Start),
            result = result,
            paragraphBuilder = paragraphBuilder
        )
        emitParagraphIfNotEmpty(
            result = result,
            paragraphBuilder = paragraphBuilder,
            context = ParseContext(depth = 0, align = RichTextAlign.Start)
        )
        return RichText(result)
    }

    private fun traverseChildren(
        nodes: List<Node>,
        context: ParseContext,
        result: MutableList<RichTextNode>,
        paragraphBuilder: ParagraphBuilder
    ) {
        var index = 0
        while (index < nodes.size) {
            when (val node = nodes[index]) {
                is TextNode -> {
                    paragraphBuilder.appendText(node.wholeText)
                    index++
                }

                is Element -> {
                    val nextIndex = processElement(
                        nodes = nodes,
                        index = index,
                        element = node,
                        context = context,
                        result = result,
                        paragraphBuilder = paragraphBuilder
                    )
                    index = nextIndex
                }

                else -> index++
            }
        }
    }

    private fun processElement(
        nodes: List<Node>,
        index: Int,
        element: Element,
        context: ParseContext,
        result: MutableList<RichTextNode>,
        paragraphBuilder: ParagraphBuilder
    ): Int {
        when (element.normalName()) {
            "br" -> {
                if (isDoubleBreak(nodes, index + 1)) {
                    paragraphBuilder.appendLineBreak()
                    emitParagraphIfNotEmpty(result, paragraphBuilder, context)
                    return skipWhitespaceAndSecondBreak(nodes, index + 1)
                }
                paragraphBuilder.appendLineBreak()
                return index + 1
            }

            "hr" -> {
                emitParagraphIfNotEmpty(result, paragraphBuilder, context)
                result += RichTextNode.HorizontalDivider(depth = context.depth)
                return index + 1
            }
        }

        val childAlign = resolveAlign(element, context.align)
        val childContext = context.copy(align = childAlign)
        val changedAlignment = childAlign != context.align
        if (changedAlignment) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
        }

        if (!isKnownPassThroughTag(element)) {
            analytics.report(
                tagName = element.normalName(),
                reason = "unknown_tag"
            )
        }

        traverseChildren(
            nodes = element.childNodes(),
            context = childContext,
            result = result,
            paragraphBuilder = paragraphBuilder
        )

        if (changedAlignment) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, childContext)
        }
        return index + 1
    }

    private fun resolveAlign(element: Element, current: RichTextAlign): RichTextAlign {
        return when (element.normalName()) {
            "center" -> RichTextAlign.Center
            "left" -> RichTextAlign.Start
            "right" -> RichTextAlign.End
            "div", "span" -> if (element.hasClass("right-text")) RichTextAlign.End else current
            else -> current
        }
    }

    private fun isKnownPassThroughTag(element: Element): Boolean {
        return element.normalName() in KNOWN_PASS_THROUGH_TAGS
    }

    private fun isDoubleBreak(nodes: List<Node>, fromIndex: Int): Boolean {
        var cursor = fromIndex
        while (cursor < nodes.size) {
            val node = nodes[cursor]
            when {
                node is TextNode && node.wholeText.isHtmlWhitespaceOnly() -> cursor++
                node is Element && node.normalName() == "br" -> return true
                else -> return false
            }
        }
        return false
    }

    private fun skipWhitespaceAndSecondBreak(nodes: List<Node>, fromIndex: Int): Int {
        var cursor = fromIndex
        while (cursor < nodes.size) {
            val node = nodes[cursor]
            when {
                node is TextNode && node.wholeText.isHtmlWhitespaceOnly() -> cursor++
                node is Element && node.normalName() == "br" -> return cursor + 1
                else -> return cursor
            }
        }
        return cursor
    }

    private fun emitParagraphIfNotEmpty(
        result: MutableList<RichTextNode>,
        paragraphBuilder: ParagraphBuilder,
        context: ParseContext
    ) {
        val paragraph = paragraphBuilder.buildOrNull(depth = context.depth, align = context.align) ?: return
        result += paragraph
        paragraphBuilder.clear()
    }

    private data class ParseContext(
        val depth: Int,
        val align: RichTextAlign
    )

    private class ParagraphBuilder {
        private val text = StringBuilder()
        private var pendingSpace = false

        private val styles = mutableListOf<RichTextNode.Paragraph.Range<RichTextStyle>>()
        private val links = mutableListOf<RichTextNode.Paragraph.Range<RichTextLink>>()
        private val inlineSpoilers = mutableListOf<RichTextNode.Paragraph.Range<Unit>>()
        private val smiles = mutableListOf<RichTextNode.Paragraph.Range<String>>()

        fun appendText(raw: String) {
            raw.forEach { char ->
                if (char.isHtmlWhitespace()) {
                    if (text.isNotEmpty()) {
                        pendingSpace = true
                    }
                    return@forEach
                }
                flushPendingSpace()
                text.append(char)
            }
        }

        fun appendLineBreak() {
            pendingSpace = false
            trimTrailingSpace()
            text.append('\n')
        }

        fun buildOrNull(depth: Int, align: RichTextAlign): RichTextNode.Paragraph? {
            if (!text.hasVisibleContent()) return null
            return RichTextNode.Paragraph(
                depth = depth,
                text = text.toString(),
                align = align,
                styles = styles.toList(),
                links = links.toList(),
                smiles = smiles.toList(),
                inlineSpoilers = inlineSpoilers.toList()
            )
        }

        fun clear() {
            text.clear()
            pendingSpace = false
            styles.clear()
            links.clear()
            inlineSpoilers.clear()
            smiles.clear()
        }

        private fun flushPendingSpace() {
            if (!pendingSpace || text.isEmpty()) return
            val last = text.last()
            if (last != ' ' && last != '\n') {
                text.append(' ')
            }
            pendingSpace = false
        }

        private fun trimTrailingSpace() {
            while (text.isNotEmpty() && text.last() == ' ') {
                text.setLength(text.length - 1)
            }
        }

        private fun StringBuilder.hasVisibleContent(): Boolean {
            return this.any { !it.isWhitespace() }
        }
    }

    private companion object {
        private val KNOWN_PASS_THROUGH_TAGS = setOf(
            "a",
            "article",
            "aside",
            "b",
            "blockquote",
            "body",
            "code",
            "center",
            "dd",
            "del",
            "div",
            "dl",
            "dt",
            "em",
            "footer",
            "h1",
            "h2",
            "h3",
            "h4",
            "h5",
            "h6",
            "header",
            "i",
            "li",
            "left",
            "main",
            "ol",
            "p",
            "pre",
            "right",
            "section",
            "small",
            "span",
            "strong",
            "sub",
            "sup",
            "table",
            "tbody",
            "td",
            "th",
            "thead",
            "tr",
            "u",
            "ul"
        )
    }
}

private fun Char.isHtmlWhitespace(): Boolean = this.isWhitespace()

private fun String.isHtmlWhitespaceOnly(): Boolean = this.all { it.isHtmlWhitespace() }
