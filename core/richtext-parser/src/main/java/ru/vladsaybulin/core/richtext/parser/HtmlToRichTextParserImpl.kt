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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextStyle
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.common.Image
import ru.vladsaybulin.model.title.TitleType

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
        if (isSpoilerBlock(element)) {
            processSpoilerBlock(element, context, result, paragraphBuilder)
            return index + 1
        }
        if (isQuoteBlock(element)) {
            processQuoteBlock(element, context, result, paragraphBuilder)
            return index + 1
        }
        if (element.normalName() == "span" && element.hasClass("b-spoiler_inline")) {
            if (shouldPromoteInlineSpoiler(element)) {
                emitParagraphIfNotEmpty(result, paragraphBuilder, context)
                result += RichTextNode.SpoilerBlock(depth = context.depth, title = null)

                val childBuilder = ParagraphBuilder()
                traverseChildren(
                    nodes = element.childNodes(),
                    context = context.copy(depth = context.depth + 1, align = RichTextAlign.Start),
                    result = result,
                    paragraphBuilder = childBuilder
                )
                emitParagraphIfNotEmpty(
                    result = result,
                    paragraphBuilder = childBuilder,
                    context = context.copy(depth = context.depth + 1, align = RichTextAlign.Start)
                )
            } else {
                paragraphBuilder.openInlineSpoiler()
                traverseChildren(
                    nodes = element.childNodes(),
                    context = context,
                    result = result,
                    paragraphBuilder = paragraphBuilder
                )
                paragraphBuilder.closeInlineSpoiler()
            }
            return index + 1
        }
        if (isServiceElement(element)) {
            return index + 1
        }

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

        if (element.normalName() == "a") {
            val link = resolveAnchorLink(element)
            if (link != null) paragraphBuilder.openLink(link)
            appendLocalizedLinkText(
                element = element,
                paragraphBuilder = paragraphBuilder,
                context = childContext,
                result = result
            )
            if (link != null) paragraphBuilder.closeLink()
            return index + 1
        }

        val inlineStyles = resolveInlineStyles(element)
        inlineStyles.forEach(paragraphBuilder::openStyle)

        traverseChildren(
            nodes = element.childNodes(),
            context = childContext,
            result = result,
            paragraphBuilder = paragraphBuilder
        )

        inlineStyles.forEach { paragraphBuilder.closeStyle(it) }

        if (changedAlignment) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, childContext)
        }
        return index + 1
    }

    private fun isQuoteBlock(element: Element): Boolean {
        return (element.normalName() == "blockquote" && element.hasClass("b-quote-v2")) ||
            (element.normalName() == "div" && element.hasClass("b-quote"))
    }

    private fun isSpoilerBlock(element: Element): Boolean {
        return element.normalName() == "div" &&
            (element.hasClass("b-spoiler") || element.hasClass("b-spoiler_block"))
    }

    private fun isServiceElement(element: Element): Boolean {
        return element.hasClass("before") ||
            element.hasClass("after") ||
            element.hasClass("marker")
    }

    private fun processQuoteBlock(
        element: Element,
        context: ParseContext,
        result: MutableList<RichTextNode>,
        paragraphBuilder: ParagraphBuilder
    ) {
        emitParagraphIfNotEmpty(result, paragraphBuilder, context)
        val source = resolveQuoteSource(element)
        result += RichTextNode.QuoteBlock(depth = context.depth, source = source)

        val childContext = context.copy(depth = context.depth + 1, align = RichTextAlign.Start)
        val childBuilder = ParagraphBuilder()
        val quoteContent = element.children().firstOrNull { it.hasClass("quote-content") }
        val nodes = if (quoteContent != null) {
            quoteContent.childNodes()
        } else {
            element.childNodes().filter { node ->
                node !is Element || !node.hasClass("quoteable")
            }
        }
        traverseChildren(nodes, childContext, result, childBuilder)
        emitParagraphIfNotEmpty(result, childBuilder, childContext)
    }

    private fun resolveQuoteSource(element: Element): RichTextNode.QuoteBlock.Source? {
        val quoteable = element.children().firstOrNull { it.hasClass("quoteable") } ?: return null
        val link = quoteable.selectFirst("a[data-attrs]")
        if (link == null) {
            analytics.report(tagName = "div", reason = "missing_quote_source_link")
            return null
        }

        val rawDataAttrs = link.attr("data-attrs").trim()
        val dto = decodeDataAttrs(rawDataAttrs, "a") ?: run {
            analytics.report(tagName = "a", reason = "invalid_quote_source_data_attrs")
            return null
        }
        if (dto.type?.trim()?.lowercase() != "comment") return null

        val commentId = dto.commentIdSnake?.positiveLong()
            ?: dto.commentIdCamel?.positiveLong()
            ?: dto.id?.positiveLong()
        val userId = dto.userIdSnake?.positiveLong() ?: dto.userIdCamel?.positiveLong()
        if (commentId == null || userId == null) {
            analytics.report(tagName = "a", reason = "invalid_quote_source_ids")
            return null
        }

        val textElement = link.clone()
        textElement.select("img").remove()
        val text = textElement.text().trim()
        val avatarElement = link.selectFirst("img")
        val avatar = avatarElement?.let {
            val normalizedUrl = UrlNormalizer.normalize(it.attr("src"), analytics)
            if (normalizedUrl != null) {
                Image(originalUrl = normalizedUrl, previewUrl = normalizedUrl)
            } else null
        }
        return RichTextNode.QuoteBlock.Source(
            commentId = commentId,
            userId = userId,
            text = text,
            userAvatar = avatar
        )
    }

    private fun processSpoilerBlock(
        element: Element,
        context: ParseContext,
        result: MutableList<RichTextNode>,
        paragraphBuilder: ParagraphBuilder
    ) {
        emitParagraphIfNotEmpty(result, paragraphBuilder, context)

        val titleElement = element.selectFirst("label")
            ?: element.selectFirst("span[tabindex=0]")
        val title = titleElement?.let { title ->
            val titleClone = title.clone()
            titleClone.select(".before, .after, .marker").remove()
            val titleBuilder = ParagraphBuilder()
            traverseChildren(
                nodes = titleClone.childNodes(),
                context = context.copy(align = RichTextAlign.Start),
                result = mutableListOf(),
                paragraphBuilder = titleBuilder
            )
            titleBuilder.buildOrNull(context.depth, RichTextAlign.Start)
        }

        result += RichTextNode.SpoilerBlock(depth = context.depth, title = title)

        val childContext = context.copy(depth = context.depth + 1, align = RichTextAlign.Start)
        val childBuilder = ParagraphBuilder()
        val nodes = element.childNodes().filter { node ->
            if (node is Element) {
                node !== titleElement &&
                    !isServiceElement(node) &&
                    !node.hasClass("before") &&
                    !node.hasClass("after") &&
                    !node.hasClass("marker")
            } else {
                true
            }
        }
        traverseChildren(nodes, childContext, result, childBuilder)
        emitParagraphIfNotEmpty(result, childBuilder, childContext)
    }

    private fun shouldPromoteInlineSpoiler(element: Element): Boolean {
        if (hasDoubleBreak(element.childNodes())) return true
        return element.selectFirst(
            "hr, blockquote, div.b-quote, div.b-spoiler, div.b-spoiler_block, pre, table, ul, ol, article"
        ) != null
    }

    private fun hasDoubleBreak(nodes: List<Node>): Boolean {
        var brCount = 0
        for (node in nodes) {
            when (node) {
                is TextNode -> if (!node.wholeText.isHtmlWhitespaceOnly()) brCount = 0
                is Element -> {
                    if (node.normalName() == "br") {
                        brCount++
                        if (brCount >= 2) return true
                    } else {
                        brCount = 0
                        if (hasDoubleBreak(node.childNodes())) return true
                    }
                }
            }
        }
        return false
    }

    private fun decodeDataAttrs(raw: String, tagName: String): DataAttrsDto? {
        if (raw.isEmpty()) {
            analytics.report(tagName = tagName, reason = "missing_data_attrs")
            return null
        }
        return runCatching {
            DATA_ATTRS_JSON.decodeFromString<DataAttrsDto>(raw)
        }.getOrElse {
            analytics.report(tagName = tagName, reason = "invalid_data_attrs_json")
            null
        }
    }

    private fun resolveAnchorLink(element: Element): RichTextLink? {
        val isBubbleLink = element.hasClass("bubbled") && element.hasClass("b-link")
        val rawDataAttrs = element.attr("data-attrs").trim()

        if (isBubbleLink) {
            if (rawDataAttrs.isEmpty()) {
                analytics.report(tagName = "a", reason = "missing_data_attrs")
                return null
            }

            val dto = decodeDataAttrs(rawDataAttrs, "a") ?: return null

            val type = dto.type?.trim()?.lowercase()
            val link = when (type) {
                "person" -> dto.id?.positiveLong()?.let {
                    RichTextLink.SeanimeEntry(Entry.Type.Person, null, it)
                }
                "character" -> dto.id?.positiveLong()?.let {
                    RichTextLink.SeanimeEntry(Entry.Type.Character, null, it)
                }
                "anime" -> dto.id?.positiveLong()?.let {
                    RichTextLink.SeanimeEntry(Entry.Type.Title, TitleType.Anime, it)
                }
                "manga" -> dto.id?.positiveLong()?.let {
                    RichTextLink.SeanimeEntry(Entry.Type.Title, TitleType.Manga, it)
                }
                "user" -> dto.id?.positiveLong()?.let { RichTextLink.User(it) }
                "comment" -> {
                    val commentId = dto.commentIdSnake?.positiveLong()
                        ?: dto.commentIdCamel?.positiveLong()
                        ?: dto.id?.positiveLong()
                    val userId = dto.userIdSnake?.positiveLong()
                        ?: dto.userIdCamel?.positiveLong()
                    if (commentId != null && userId != null) {
                        RichTextLink.Comment(
                            commentId = commentId,
                            userId = userId,
                            text = resolveLinkVisibleText(element)
                        )
                    } else null
                }
                null -> null
                else -> {
                    analytics.report(tagName = "a", reason = "unknown_data_attrs_type:$type")
                    null
                }
            }
            if (link == null && type in setOf("person", "character", "anime", "manga", "user", "comment")) {
                analytics.report(tagName = "a", reason = "invalid_data_attrs_id")
            }
            return link
        }

        val href = element.attr("href")
        return UrlNormalizer.normalize(href, analytics)?.let(RichTextLink::Url)
    }

    private fun appendLocalizedLinkText(
        element: Element,
        paragraphBuilder: ParagraphBuilder,
        context: ParseContext,
        result: MutableList<RichTextNode>
    ) {
        val ru = element.selectFirst(".name-ru")
        val en = element.selectFirst(".name-en")
        if (ru != null) {
            paragraphBuilder.appendText(ru.text())
        } else if (en != null) {
            paragraphBuilder.appendText(en.text())
        } else {
            traverseChildren(
                nodes = element.childNodes(),
                context = context,
                result = result,
                paragraphBuilder = paragraphBuilder
            )
        }
    }

    private fun resolveLinkVisibleText(element: Element): String {
        return element.selectFirst(".name-ru")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: element.selectFirst(".name-en")?.text()?.trim()
                ?.takeIf { it.isNotEmpty() }
            ?: element.text().trim().ifEmpty { "" }
    }

    private fun resolveInlineStyles(element: Element): List<RichTextStyle> {
        val styles = mutableListOf<RichTextStyle>()
        when (element.normalName()) {
            "b", "strong" -> styles += RichTextStyle.Bold
            "i", "em" -> styles += RichTextStyle.Italic
            "s", "del" -> styles += RichTextStyle.Strikethrough
            "u" -> styles += RichTextStyle.Underline
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                val level = element.normalName().removePrefix("h").toIntOrNull()?.coerceIn(1, 5) ?: 5
                styles += RichTextStyle.Header(level)
            }
        }

        val declarations = element.attr("style")
            .split(';')
            .mapNotNull {
                val parts = it.split(':', limit = 2)
                if (parts.size == 2) parts[0].trim().lowercase() to parts[1].trim() else null
            }

        declarations.forEach { (property, value) ->
            when (property) {
                "color" -> parseColor(value)?.let { styles += RichTextStyle.Color(it) }
                    ?: analytics.report(tagName = element.normalName(), reason = "invalid_color:$value")
                "font-size" -> parseFontSize(value)?.let { styles += RichTextStyle.Size(it) }
                    ?: analytics.report(tagName = element.normalName(), reason = "invalid_font_size:$value")
            }
        }
        return styles
    }

    private fun parseColor(value: String): Long? {
        val hex = value.trim().removePrefix("#")
        val expanded = when (hex.length) {
            3 -> hex.map { "$it$it" }.joinToString("")
            6 -> hex
            else -> return null
        }
        if (!expanded.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return runCatching { expanded.toLong(16) }.getOrNull()
    }

    private fun parseFontSize(value: String): Float? {
        val match = Regex("""^(\d+(?:\.\d+)?)px$""", RegexOption.IGNORE_CASE).matchEntire(value.trim())
            ?: return null
        return match.groupValues[1].toFloatOrNull()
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
        private val activeStyles = mutableListOf<ActiveRange<RichTextStyle>>()
        private val activeLinks = mutableListOf<ActiveRange<RichTextLink>>()
        private val activeInlineSpoilers = mutableListOf<ActiveRange<Unit>>()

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

        fun openStyle(style: RichTextStyle) {
            flushPendingSpace()
            activeStyles += ActiveRange(style, text.length)
        }

        fun closeStyle(style: RichTextStyle) {
            val index = activeStyles.indexOfLast { it.item == style }
            if (index >= 0) {
                val active = activeStyles.removeAt(index)
                addStyleRange(active.start, text.length, active.item)
            }
        }

        fun openLink(link: RichTextLink) {
            flushPendingSpace()
            activeLinks += ActiveRange(link, text.length)
        }

        fun closeLink() {
            val index = activeLinks.lastIndex
            if (index >= 0) {
                val active = activeLinks.removeAt(index)
                addLinkRange(active.start, text.length, active.item)
            }
        }

        fun openInlineSpoiler() {
            flushPendingSpace()
            activeInlineSpoilers += ActiveRange(Unit, text.length)
        }

        fun closeInlineSpoiler() {
            val index = activeInlineSpoilers.lastIndex
            if (index >= 0) {
                val active = activeInlineSpoilers.removeAt(index)
                addInlineSpoilerRange(active.start, text.length)
            }
        }

        fun buildOrNull(depth: Int, align: RichTextAlign): RichTextNode.Paragraph? {
            if (!text.hasVisibleContent()) return null
            activeStyles.forEach { active ->
                addStyleRange(active.start, text.length, active.item)
            }
            activeLinks.forEach { active ->
                addLinkRange(active.start, text.length, active.item)
            }
            activeInlineSpoilers.forEach { active ->
                addInlineSpoilerRange(active.start, text.length)
            }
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
            activeStyles.forEach { it.start = 0 }
            activeLinks.forEach { it.start = 0 }
            activeInlineSpoilers.forEach { it.start = 0 }
        }

        private fun addStyleRange(start: Int, end: Int, item: RichTextStyle) {
            val clampedStart = start.coerceIn(0, text.length)
            val clampedEnd = end.coerceIn(clampedStart, text.length)
            if (clampedStart < clampedEnd) {
                styles += RichTextNode.Paragraph.Range(clampedStart, clampedEnd, item)
            }
        }

        private fun addLinkRange(start: Int, end: Int, item: RichTextLink) {
            val clampedStart = start.coerceIn(0, text.length)
            val clampedEnd = end.coerceIn(clampedStart, text.length)
            if (clampedStart < clampedEnd) {
                links += RichTextNode.Paragraph.Range(clampedStart, clampedEnd, item)
            }
        }

        private fun addInlineSpoilerRange(start: Int, end: Int) {
            val clampedStart = start.coerceIn(0, text.length)
            val clampedEnd = end.coerceIn(clampedStart, text.length)
            if (clampedStart < clampedEnd) {
                inlineSpoilers += RichTextNode.Paragraph.Range(clampedStart, clampedEnd, Unit)
            }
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
        private val DATA_ATTRS_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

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
            "s",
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

private data class ActiveRange<T>(
    val item: T,
    var start: Int
)

private fun JsonElement.positiveLong(): Long? {
    if (this !is JsonPrimitive) return null
    return content.toLongOrNull()?.takeIf { it > 0 }
}
