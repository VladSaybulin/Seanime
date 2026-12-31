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
import ru.vladsaybulin.model.richtext.RichTextMedia
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextStyle
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.common.Image
import ru.vladsaybulin.model.title.TitleType

class HtmlToRichTextParserImpl(
    private val analytics: RichTextParserAnalytics = NoOpRichTextParserAnalytics
) : HtmlToRichTextParser {

    override fun parse(html: String): RichText {
        return runCatching { parseHtml(html) }.getOrElse {
            analytics.report(tagName = null, reason = "parser_fallback")
            RichText(
                listOfNotNull(
                    fallbackText(html)?.let { text ->
                        RichTextNode.Paragraph(
                            depth = 0,
                            text = text,
                            align = RichTextAlign.Start,
                            styles = emptyList(),
                            links = emptyList(),
                            smiles = emptyList(),
                            inlineSpoilers = emptyList()
                        )
                    }
                )
            )
        }
    }

    private fun parseHtml(html: String): RichText {
        val body = Jsoup.parseBodyFragment(html).body()
        val result = mutableListOf<RichTextNode>()
        val paragraphBuilder = ParagraphBuilder()
        traverseChildren(
            nodes = body.childNodes(),
            context = ParseContext(depth = 0, htmlDepth = 0, align = RichTextAlign.Start),
            result = result,
            paragraphBuilder = paragraphBuilder
        )
        emitParagraphIfNotEmpty(
            result = result,
            paragraphBuilder = paragraphBuilder,
            context = ParseContext(depth = 0, htmlDepth = 0, align = RichTextAlign.Start)
        )
        return RichText(result)
    }

    private fun traverseChildren(
        nodes: List<Node>,
        context: ParseContext,
        result: MutableList<RichTextNode>,
        paragraphBuilder: ParagraphBuilder
    ) {
        val mediaGroupItems = mutableListOf<RichTextMedia>()
        var index = 0
        while (index < nodes.size) {
            when (val node = nodes[index]) {
                is TextNode -> {
                    if (mediaGroupItems.isNotEmpty() && node.wholeText.isHtmlWhitespaceOnly()) {
                        index++
                    } else {
                        if (mediaGroupItems.isNotEmpty() && !node.wholeText.isHtmlWhitespaceOnly()) {
                            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
                        }
                        paragraphBuilder.appendText(node.wholeText)
                        index++
                    }
                }

                is Element -> {
                    val nextIndex = processElement(
                        nodes = nodes,
                        index = index,
                        element = node,
                        context = context,
                        result = result,
                        paragraphBuilder = paragraphBuilder,
                        mediaGroupItems = mediaGroupItems
                    )
                    index = nextIndex
                }

                else -> index++
            }
        }
        emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
    }

    private fun processElement(
        nodes: List<Node>,
        index: Int,
        element: Element,
        context: ParseContext,
        result: MutableList<RichTextNode>,
        paragraphBuilder: ParagraphBuilder,
        mediaGroupItems: MutableList<RichTextMedia>
    ): Int {
        if (context.htmlDepth >= MAX_HTML_DEPTH) {
            analytics.report(tagName = element.normalName(), reason = "max_html_depth")
            paragraphBuilder.appendText(element.wholeText())
            return index + 1
        }

        if (isCatalogEntryArticle(element)) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
            return emitAdjacentEntryCarousel(
                nodes = nodes,
                fromIndex = index,
                context = context,
                result = result
            )
        }
        if (isEntryCarouselContainer(element)) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
            emitEntryCarouselFromContainer(element, context, result)
            return index + 1
        }
        if (isPosterElement(element)) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
            val image = resolveImageMedia(element)
            if (image != null) {
                result += RichTextNode.Poster(
                    depth = context.depth,
                    image = image,
                    align = context.align
                )
            } else {
                paragraphBuilder.appendText(element.text())
            }
            return index + 1
        }
        if (isImageElement(element)) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
            val image = resolveImageMedia(element)
            if (image != null) {
                mediaGroupItems += image
            } else {
                paragraphBuilder.appendText(element.text())
            }
            return index + 1
        }
        if (isVideoElement(element)) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
            val video = resolveVideoMedia(element)
            if (video != null) {
                mediaGroupItems += video
            } else {
                paragraphBuilder.appendText(element.text())
            }
            return index + 1
        }
        if (isExternalVideoLinkElement(element)) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
            resolveExternalVideoLinkMedia(element)?.let { mediaGroupItems += it }
            return index + 1
        }
        if (isCodeBlockElement(element)) {
            emitParagraphIfNotEmpty(result, paragraphBuilder, context)
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
            result += RichTextNode.Code(
                depth = context.depth,
                language = resolveCodeLanguage(element),
                code = resolveCodeBlockText(element)
            )
            return index + 1
        }

        if (isSpoilerBlock(element)) {
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
            processSpoilerBlock(element, context, result, paragraphBuilder)
            return index + 1
        }
        if (isQuoteBlock(element)) {
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
            processQuoteBlock(element, context, result, paragraphBuilder)
            return index + 1
        }
        if (element.normalName() == "span" && element.hasClass("b-spoiler_inline")) {
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
            if (shouldPromoteInlineSpoiler(element)) {
                emitParagraphIfNotEmpty(result, paragraphBuilder, context)
                result += RichTextNode.SpoilerBlock(depth = context.depth, title = null)

                val childBuilder = ParagraphBuilder()
                traverseChildren(
                    nodes = element.childNodes(),
                    context = context.copy(
                        depth = context.depth + 1,
                        htmlDepth = context.htmlDepth + 1,
                        align = RichTextAlign.Start
                    ),
                    result = result,
                    paragraphBuilder = childBuilder
                )
                emitParagraphIfNotEmpty(
                    result = result,
                    paragraphBuilder = childBuilder,
                    context = context.copy(
                        depth = context.depth + 1,
                        htmlDepth = context.htmlDepth + 1,
                        align = RichTextAlign.Start
                    )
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
                emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
                if (isDoubleBreak(nodes, index + 1)) {
                    paragraphBuilder.appendLineBreak()
                    emitParagraphIfNotEmpty(result, paragraphBuilder, context)
                    return skipWhitespaceAndSecondBreak(nodes, index + 1)
                }
                paragraphBuilder.appendLineBreak()
                return index + 1
            }

            "hr" -> {
                emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
                emitParagraphIfNotEmpty(result, paragraphBuilder, context)
                result += RichTextNode.HorizontalDivider(depth = context.depth)
                return index + 1
            }
        }

        emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
        val childAlign = resolveAlign(element, context.align)
        val childContext = context.copy(
            htmlDepth = context.htmlDepth + 1,
            align = childAlign
        )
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
            emitMediaGroupIfNotEmpty(result, mediaGroupItems, context)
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

        val childContext = context.copy(
            depth = context.depth + 1,
            htmlDepth = context.htmlDepth + 1,
            align = RichTextAlign.Start
        )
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
                context = context.copy(
                    htmlDepth = context.htmlDepth + 1,
                    align = RichTextAlign.Start
                ),
                result = mutableListOf(),
                paragraphBuilder = titleBuilder
            )
            titleBuilder.buildOrNull(context.depth, RichTextAlign.Start)
        }

        result += RichTextNode.SpoilerBlock(depth = context.depth, title = title)

        val childContext = context.copy(
            depth = context.depth + 1,
            htmlDepth = context.htmlDepth + 1,
            align = RichTextAlign.Start
        )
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

    private fun isImageElement(element: Element): Boolean {
        return element.hasClass("b-image") && element.normalName() in setOf("div", "span", "a")
    }

    private fun isPosterElement(element: Element): Boolean {
        return isImageElement(element) && element.hasClass("b-poster")
    }

    private fun isVideoElement(element: Element): Boolean {
        return element.normalName() == "div" && element.hasClass("b-video")
    }

    private fun isCodeBlockElement(element: Element): Boolean {
        return element.normalName() == "pre"
    }

    private fun isExternalVideoLinkElement(element: Element): Boolean {
        if (element.normalName() != "a" || !element.hasClass("b-link")) return false
        if (element.hasClass("b-image")) return false
        if (element.attr("data-attrs").trim().isNotEmpty()) return false
        val normalized = UrlNormalizer.normalize(element.attr("href"), NoOpRichTextParserAnalytics) ?: return false
        return isVideoHost(normalized)
    }

    private fun resolveImageMedia(element: Element): RichTextMedia.Image? {
        val imageElement = element.selectFirst("img")
        val sourceCandidates = element.select("source")
        val webpSrcSet = sourceCandidates.firstOrNull {
            it.attr("type").trim().equals("image/webp", ignoreCase = true)
        }?.attr("srcset").orEmpty().ifBlank {
            sourceCandidates.firstOrNull { it.attr("srcset").contains(".webp", ignoreCase = true) }
                ?.attr("srcset")
                .orEmpty()
        }

        val sourceUrl = parseSrcSetCandidate(webpSrcSet)
        val fallbackUrl = imageElement?.attr("src")
        val normalizedUrl = UrlNormalizer.normalize(sourceUrl ?: fallbackUrl, analytics) ?: return null

        val alternativeText = imageElement?.attr("alt")?.trim()?.takeIf { it.isNotEmpty() }
        val aspectRatio = resolveAspectRatio(element)
        return RichTextMedia.Image(
            url = normalizedUrl,
            alternativeText = alternativeText,
            aspectRatio = aspectRatio
        )
    }

    private fun resolveVideoMedia(element: Element): RichTextMedia.Video? {
        val link = element.selectFirst("a[data-href], a[href]")
        val rawUrl = link?.attr("data-href").takeIf { !it.isNullOrBlank() } ?: link?.attr("href")
        val normalizedUrl = UrlNormalizer.normalize(rawUrl, analytics)
        if (normalizedUrl == null) {
            analytics.report(tagName = element.normalName(), reason = "invalid_video_url")
            return null
        }

        val imageElement = element.selectFirst("img")
        val previewUrl = UrlNormalizer.normalize(imageElement?.attr("src"), analytics).orEmpty().also {
            if (it.isEmpty()) analytics.report(tagName = element.normalName(), reason = "missing_video_preview")
        }
        val alternativeText = imageElement?.attr("alt")?.trim()?.takeIf { it.isNotEmpty() }
            ?: element.selectFirst(".marker")?.text()?.trim()?.takeIf { it.isNotEmpty() }

        return RichTextMedia.Video(
            url = normalizedUrl,
            alternativeText = alternativeText,
            previewUrl = previewUrl
        )
    }

    private fun resolveExternalVideoLinkMedia(element: Element): RichTextMedia.Video? {
        val normalizedUrl = UrlNormalizer.normalize(element.attr("href"), analytics)
        if (normalizedUrl == null || !isVideoHost(normalizedUrl)) return null
        return RichTextMedia.Video(
            url = normalizedUrl,
            alternativeText = element.text().trim().takeIf { it.isNotEmpty() },
            previewUrl = ""
        )
    }

    private fun resolveAspectRatio(element: Element): Float {
        val sources = buildList {
            add(element)
            element.selectFirst("img")?.let(::add)
            element.selectFirst("picture")?.let(::add)
            element.selectFirst("source")?.let(::add)
        }
        for (source in sources) {
            val width = source.attr("data-width").trim().toFloatOrNull()
            val height = source.attr("data-height").trim().toFloatOrNull()
            if (width != null && height != null && width > 0f && height > 0f) {
                return width / height
            }
        }
        analytics.report(tagName = element.normalName(), reason = "invalid_image_aspect_ratio")
        return 1f
    }

    private fun parseSrcSetCandidate(srcSet: String?): String? {
        val raw = srcSet?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val entries = raw.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { entry ->
                val parts = entry.split(Regex("\\s+"), limit = 2)
                parts[0] to parts.getOrNull(1)?.trim()
            }

        entries.firstOrNull { it.second.equals("1x", ignoreCase = true) }?.first?.let { return it }
        entries.firstOrNull { it.second.isNullOrEmpty() }?.first?.let { return it }
        return entries.firstOrNull()?.first
    }

    private fun isVideoHost(url: String): Boolean {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        val host = uri.host.orEmpty().lowercase()
        if (host.isEmpty()) return false
        val path = uri.path.orEmpty()
        return when {
            host == "youtube.com" || host.endsWith(".youtube.com") -> {
                path.startsWith("/watch") ||
                    path.startsWith("/embed/") ||
                    path.startsWith("/shorts/") ||
                    path.startsWith("/live/")
            }
            host == "vk.com" || host.endsWith(".vk.com") -> {
                path.startsWith("/video") ||
                    path.startsWith("/clip") ||
                    path.startsWith("/video_ext.php")
            }
            VIDEO_HOSTS_REQUIRING_NON_EMPTY_PATH.any { host == it || host.endsWith(".$it") } -> {
                path.isNotBlank() && path != "/"
            }
            else -> false
        }
    }

    private fun resolveCodeLanguage(pre: Element): String? {
        pre.attr("data-language").trim().takeIf { it.isNotEmpty() }?.let { return it }
        pre.selectFirst("code")?.attr("data-language")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        val classNames = (pre.classNames() + (pre.selectFirst("code")?.classNames() ?: emptySet()))
        classNames.forEach { className ->
            CODE_LANGUAGE_CLASS_REGEX.matchEntire(className)?.groupValues?.getOrNull(1)
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        return null
    }

    private fun resolveCodeBlockText(pre: Element): String {
        val clone = pre.clone()
        clone.select("br").forEach { br ->
            br.replaceWith(TextNode("\n"))
        }
        return clone.wholeText()
    }

    private fun isCatalogEntryArticle(element: Element): Boolean {
        return element.normalName() == "article" && element.hasClass("b-catalog_entry")
    }

    private fun isEntryCarouselContainer(element: Element): Boolean {
        if (element.normalName() != "div" && element.normalName() != "section") return false
        if (element.hasClass("cc-entries")) return true
        val meaningfulNodes = element.childNodes().filterNot {
            it is TextNode && it.wholeText.isHtmlWhitespaceOnly()
        }
        return meaningfulNodes.isNotEmpty() && meaningfulNodes.all {
            it is Element && isCatalogEntryArticle(it)
        }
    }

    private fun emitAdjacentEntryCarousel(
        nodes: List<Node>,
        fromIndex: Int,
        context: ParseContext,
        result: MutableList<RichTextNode>
    ): Int {
        val entries = mutableListOf<RichTextNode.EntryCarousel.EntryWithMisc>()
        var cursor = fromIndex
        loop@ while (cursor < nodes.size) {
            when (val node = nodes[cursor]) {
                is TextNode -> {
                    if (!node.wholeText.isHtmlWhitespaceOnly()) break@loop
                    cursor++
                }
                is Element -> {
                    if (!isCatalogEntryArticle(node)) break@loop
                    parseEntryWithMisc(node)?.let { entries += it }
                    cursor++
                }
                else -> break@loop
            }
        }
        if (entries.isNotEmpty()) {
            result += RichTextNode.EntryCarousel(depth = context.depth, entries = entries)
        }
        return cursor
    }

    private fun emitEntryCarouselFromContainer(
        element: Element,
        context: ParseContext,
        result: MutableList<RichTextNode>
    ) {
        val entries = element.childNodes()
            .mapNotNull { it as? Element }
            .filter(::isCatalogEntryArticle)
            .mapNotNull(::parseEntryWithMisc)
        if (entries.isNotEmpty()) {
            result += RichTextNode.EntryCarousel(depth = context.depth, entries = entries)
        }
    }

    private fun parseEntryWithMisc(element: Element): RichTextNode.EntryCarousel.EntryWithMisc? {
        val (entryType, titleType) = when {
            element.hasClass("c-anime") -> Entry.Type.Title to TitleType.Anime
            element.hasClass("c-manga") -> Entry.Type.Title to TitleType.Manga
            element.hasClass("c-character") -> Entry.Type.Character to null
            element.hasClass("c-person") -> Entry.Type.Person to null
            else -> {
                analytics.report(tagName = "article", reason = "unknown_catalog_entry_type")
                return null
            }
        }

        val entryId = parseEntryId(element.attr("id")) ?: parseEntryId(element.attr("data-id"))
        if (entryId == null) {
            analytics.report(tagName = "article", reason = "invalid_catalog_entry_id")
            return null
        }

        val nameRu = element.selectFirst(".name-ru")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val nameEn = element.selectFirst(".name-en")?.text()?.trim()?.takeIf { it.isNotEmpty() }

        val poster = resolveEntryPoster(element)
        val (firstInfo, secondInfo) = resolveEntryMisc(element)

        return RichTextNode.EntryCarousel.EntryWithMisc(
            entryType = entryType,
            titleType = titleType,
            id = entryId,
            nameEn = nameEn,
            nameRu = nameRu,
            poster = poster,
            firstInfo = firstInfo,
            secondInfo = secondInfo
        )
    }

    private fun resolveEntryPoster(element: Element): Image? {
        val pictureHolder = element.selectFirst("picture, a.cover, span.cover, div.cover") ?: element
        val imageElement = pictureHolder.selectFirst("img")
        val sourceCandidates = pictureHolder.select("source")
        val webpSrcSet = sourceCandidates.firstOrNull {
            it.attr("type").trim().equals("image/webp", ignoreCase = true)
        }?.attr("srcset").orEmpty().ifBlank {
            sourceCandidates.firstOrNull { it.attr("srcset").contains(".webp", ignoreCase = true) }
                ?.attr("srcset")
                .orEmpty()
        }

        val originalRaw = parseSrcSetCandidate(webpSrcSet) ?: imageElement?.attr("src")
        val originalUrl = UrlNormalizer.normalize(originalRaw, analytics) ?: return null
        val previewUrl = UrlNormalizer.normalize(imageElement?.attr("src"), analytics) ?: originalUrl
        return Image(originalUrl = originalUrl, previewUrl = previewUrl)
    }

    private fun resolveEntryMisc(element: Element): Pair<String?, String?> {
        val misc = element.selectFirst(".misc") ?: return null to null
        val values = misc.children()
            .filter { it.normalName() == "span" }
            .mapNotNull { it.text().trim().takeIf { text -> text.isNotEmpty() } }
            .ifEmpty {
                listOfNotNull(misc.text().trim().takeIf { it.isNotEmpty() })
            }
        return values.getOrNull(0) to values.getOrNull(1)
    }

    private fun parseEntryId(raw: String?): Long? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        value.toLongOrNull()?.takeIf { it > 0 }?.let { return it }
        return Regex("""(\d+)""").find(value)?.value?.toLongOrNull()?.takeIf { it > 0 }
    }

    private fun emitMediaGroupIfNotEmpty(
        result: MutableList<RichTextNode>,
        mediaGroupItems: MutableList<RichTextMedia>,
        context: ParseContext
    ) {
        if (mediaGroupItems.isEmpty()) return
        result += RichTextNode.MediaGroup(
            depth = context.depth,
            items = mediaGroupItems.toList(),
            align = context.align
        )
        mediaGroupItems.clear()
    }

    private fun shouldPromoteInlineSpoiler(element: Element): Boolean {
        if (hasDoubleBreak(element.childNodes())) return true
        if (element.selectFirst(
            "hr, blockquote, div.b-quote, div.b-spoiler, div.b-spoiler_block, pre, table, ul, ol, article.b-catalog_entry, .b-image, .b-video"
        ) != null) {
            return true
        }
        return element.select("a.b-link").any(::isExternalVideoLinkElement)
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

        if (isBubbleLink || rawDataAttrs.isNotEmpty()) {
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
            "code" -> if (element.parent()?.normalName() != "pre") {
                styles += RichTextStyle.Code
            }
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
        val htmlDepth: Int,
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
        private const val MAX_HTML_DEPTH = 256

        private val DATA_ATTRS_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        private val KNOWN_PASS_THROUGH_TAGS = setOf(
            "a",
            "abbr",
            "address",
            "article",
            "aside",
            "b",
            "blockquote",
            "body",
            "code",
            "center",
            "cite",
            "dd",
            "del",
            "div",
            "dl",
            "dt",
            "em",
            "figcaption",
            "figure",
            "footer",
            "h1",
            "h2",
            "h3",
            "h4",
            "h5",
            "h6",
            "header",
            "i",
            "iframe",
            "li",
            "left",
            "main",
            "mark",
            "meta",
            "nobr",
            "ol",
            "p",
            "picture",
            "pre",
            "right",
            "section",
            "s",
            "small",
            "source",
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
            "ul",
            "video",
            "wbr",
            "img"
        )

        private val VIDEO_HOSTS_REQUIRING_NON_EMPTY_PATH = setOf(
            "youtu.be",
            "rutube.ru",
            "sibnet.ru",
            "vimeo.com",
            "coub.com"
        )

        private val CODE_LANGUAGE_CLASS_REGEX = Regex("""(?:language|lang)-(.+)""", RegexOption.IGNORE_CASE)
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

private fun fallbackText(html: String): String? {
    return org.jsoup.parser.Parser.unescapeEntities(
        html.replace(Regex("""<[^>]*>"""), " "),
        true
    ).replace(Regex("""\s+"""), " ").trim().takeIf { it.isNotEmpty() }
}
