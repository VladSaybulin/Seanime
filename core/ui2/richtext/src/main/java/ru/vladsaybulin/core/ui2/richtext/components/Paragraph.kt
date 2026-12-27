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

package ru.vladsaybulin.core.ui2.richtext.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation.Clickable
import androidx.compose.ui.text.LinkAnnotation.Url
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle.Companion.Italic
import androidx.compose.ui.text.font.FontWeight.Companion.Bold
import androidx.compose.ui.text.font.FontWeight.Companion.SemiBold
import androidx.compose.ui.text.style.TextDecoration.Companion.LineThrough
import androidx.compose.ui.text.style.TextDecoration.Companion.Underline
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastFilter
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.util.fastMapIndexed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme
import ru.vladsaybulin.core.ui2.richtext.RichTextCallback
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget.Character
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget.Comment
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget.Person
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget.Title
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget.User
import ru.vladsaybulin.core.ui2.richtext.RichTextTheme
import ru.vladsaybulin.core.ui2.richtext.paragraph
import ru.vladsaybulin.core.ui2.richtext.rememberRichTextCallback
import ru.vladsaybulin.core.ui2.richtext.rememberRichTextTheme
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextNode.Paragraph.Range
import ru.vladsaybulin.model.richtext.RichTextStyle

@Composable
internal fun ParagraphItem(
    node: RichTextNode.Paragraph,
    theme: RichTextTheme,
    callback: RichTextCallback,
    modifier: Modifier,
) {
    val textLayoutHolder = remember {
        TextLayoutHolder()
    }

    var visibleSpoilersIndexes by remember {
        mutableStateOf<Set<Int>>(setOf())
    }

    val annotatedString = remember(node) {
        node.buildAnnotatedString(
            codeStyle = theme.typography.code,
            callback = callback,
            onInlineSpoilerClick = { index ->
                visibleSpoilersIndexes = if (index in visibleSpoilersIndexes) {
                    visibleSpoilersIndexes - index
                } else {
                    visibleSpoilersIndexes + index
                }
            }
        )
    }

    val codeRanges = remember(node.styles) {
        node.styles.fastFilter { it.item is RichTextStyle.Code }
    }

    Text(
        text = annotatedString,
        textAlign = node.align.asTextAlign(),
        style = theme.typography.body,
        modifier = modifier
            .let {
                if (node.align != RichTextAlign.Start) {
                    it.fillMaxWidth()
                } else it
            }
            .drawCodeHighlights(
                highlightColor = theme.colors.codeHighlight,
                ranges = codeRanges,
                textLayoutHolder = textLayoutHolder
            )
            .drawInlineSpoilers(
                highlightColor = theme.colors.inlineSpoilerHighlight,
                overlapColor = theme.colors.inlineSpoilerOverlap,
                ranges = node.inlineSpoilers,
                visibleSpoilersIndexes = visibleSpoilersIndexes,
                textLayoutHolder = textLayoutHolder
            ),
        onTextLayout = { textLayoutHolder.layoutResult = it }
    )
}

private fun RichTextNode.Paragraph.buildAnnotatedString(
    codeStyle: TextStyle,
    callback: RichTextCallback,
    onInlineSpoilerClick: (index: Int) -> Unit,
): AnnotatedString {
    val builder = AnnotatedString.Builder(text = text)
    addStyles(builder, codeStyle)
    addLinks(builder, callback)
    addInlineSpoilers(builder, onInlineSpoilerClick)

    return builder.toAnnotatedString()
}

private fun RichTextNode.Paragraph.addStyles(
    builder: AnnotatedString.Builder,
    codeStyle: TextStyle
) {
    styles.forEachWithSafeRange(text.length) { start, end, style ->
        val spanStyle: SpanStyle = when (style) {
            RichTextStyle.Bold -> SpanStyle(fontWeight = Bold)
            RichTextStyle.Code -> codeStyle.toSpanStyle()
            is RichTextStyle.Color -> SpanStyle(color = Color(style.rgb or 0xFF000000))
            is RichTextStyle.Header -> headerSpanStyle(style.level)
            RichTextStyle.Italic -> SpanStyle(fontStyle = Italic)
            is RichTextStyle.Size -> SpanStyle(fontSize = (style.size / 13f).em)
            RichTextStyle.Strikethrough -> SpanStyle(textDecoration = LineThrough)
            RichTextStyle.Underline -> SpanStyle(textDecoration = Underline)
        }

        builder.addStyle(
            style = spanStyle,
            start = start,
            end = end
        )
    }
}

private fun RichTextNode.Paragraph.addLinks(
    builder: AnnotatedString.Builder,
    callback: RichTextCallback
) {
    links.forEachWithSafeRange(text.length) { start, end, link ->
        when (link) {
            is RichTextLink.SeanimeEntry -> {
                val target = when (link.entryType) {
                    Entry.Type.Title -> Title(requireNotNull(link.titleType), link.id)
                    Entry.Type.Person -> Person(link.id)
                    Entry.Type.Character -> Character(link.id)
                }
                builder.addLink(
                    start = start,
                    end = end,
                    clickable = Clickable(
                        tag = target.toString(),
                        linkInteractionListener = callback.linkListener(target)
                    )
                )
            }

            is RichTextLink.Url -> builder.addLink(
                start = start,
                end = end,
                url = Url(link.url)
            )

            is RichTextLink.User -> builder.addLink(
                start = start,
                end = end,
                clickable = Clickable(
                    tag = User(link.id).toString(),
                    linkInteractionListener = callback.linkListener(User(link.id))
                )
            )

            is RichTextLink.Comment -> builder.addLink(
                start = start,
                end = end,
                clickable = Clickable(
                    tag = Comment(link.commentId).toString(),
                    linkInteractionListener = callback.linkListener(Comment(link.commentId))
                )
            )
        }
    }
}

private fun RichTextNode.Paragraph.addInlineSpoilers(
    builder: AnnotatedString.Builder,
    onInlineSpoilerClick: (index: Int) -> Unit
) {
    inlineSpoilers.forEachWithSafeRangeIndexed(text.length) { index, safeStart, safeEnd, _ ->
        builder.addLink(
            start = safeStart,
            end = safeEnd,
            clickable = Clickable(
                tag = "inlineSpoiler",
                styles = TextLinkStyles(
                    style = SpanStyle(),
                    focusedStyle = SpanStyle(),
                    hoveredStyle = SpanStyle(),
                    pressedStyle = SpanStyle()
                ),
                linkInteractionListener = { onInlineSpoilerClick(index) }
            )
        )
    }
}

private fun headerSpanStyle(level: Int) = when (level) {
    1 -> SpanStyle(fontSize = 2.em, fontWeight = SemiBold)
    2 -> SpanStyle(fontSize = 1.5.em, fontWeight = SemiBold)
    3 -> SpanStyle(fontSize = 1.25.em, fontWeight = SemiBold)
    4 -> SpanStyle(fontSize = 1.125.em, fontWeight = SemiBold)
    else -> SpanStyle(fontSize = 1.em, fontWeight = Bold)
}

class TextLayoutHolder {
    var layoutResult: TextLayoutResult? = null
        set(value) {
            if (field !== value) {
                field = value
                onLayoutChanged.fastForEach { it() }
            }
        }

    private val onLayoutChanged = mutableListOf<() -> Unit>()

    fun addOnLayoutChangedListener(listener: () -> Unit) {
        onLayoutChanged.add(listener)
    }

    fun removeOnLayoutChangedListener(listener: () -> Unit) {
        onLayoutChanged.remove(listener)
    }
}

private fun Modifier.drawCodeHighlights(
    highlightColor: Color,
    ranges: List<Range<*>>,
    textLayoutHolder: TextLayoutHolder
) = then(
    DrawCodeHighlightsModifierNodeElement(
        highlightColor,
        ranges,
        textLayoutHolder
    )
)

private fun Modifier.drawInlineSpoilers(
    highlightColor: Color,
    overlapColor: Color,
    ranges: List<Range<*>>,
    visibleSpoilersIndexes: Set<Int>,
    textLayoutHolder: TextLayoutHolder
) = then(
    DrawInlineSpoilersModifierNodeElement(
        highlightColor,
        overlapColor,
        ranges,
        visibleSpoilersIndexes,
        textLayoutHolder
    )
)

private data class DrawCodeHighlightsModifierNodeElement(
    private val highlightColor: Color,
    private val ranges: List<Range<*>>,
    private val textLayoutHolder: TextLayoutHolder
) : ModifierNodeElement<DrawCodeHighlightsModifierNode>() {
    override fun create(): DrawCodeHighlightsModifierNode = DrawCodeHighlightsModifierNode(
        highlightColor = highlightColor,
        ranges = ranges,
        textLayoutHolder = textLayoutHolder
    )

    override fun update(node: DrawCodeHighlightsModifierNode) {
        node.update(
            highlightColor = highlightColor,
            ranges = ranges,
            textLayoutHolder = textLayoutHolder
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "drawCodeHighlights"
        properties["highlightColor"] = highlightColor
        properties["ranges"] = ranges
        properties["textLayoutHolder"] = textLayoutHolder
    }

}

class DrawCodeHighlightsModifierNode(
    private var highlightColor: Color,
    private var ranges: List<Range<*>>,
    private var textLayoutHolder: TextLayoutHolder
) : Modifier.Node(), DrawModifierNode {

    private var dirtyTextLayout: Boolean = true
    private var dirtyRanges: Boolean = true

    private var highlights = mutableListOf<TextHighlight>()

    private val onLayoutUpdate = {
        dirtyTextLayout = true
        invalidateDraw()
    }

    private var lastDensity = 0f
    private var lastLayoutResult: TextLayoutResult? = null

    private val paint = Paint().apply {
        isAntiAlias = true
        color = highlightColor
    }

    override fun ContentDrawScope.draw() {
        ensureHighlights()
        preparePaint()


        drawIntoCanvas { canvas ->
            highlights.fastForEach {
                it.drawIntoCanvas(canvas, paint)
            }
        }

        drawContent()
    }

    fun update(
        highlightColor: Color,
        ranges: List<Range<*>>,
        textLayoutHolder: TextLayoutHolder
    ) {
        val holderChanged = this.textLayoutHolder !== textLayoutHolder

        if (holderChanged) {
            this.textLayoutHolder.removeOnLayoutChangedListener(onLayoutUpdate)

            if (isAttached) {
                textLayoutHolder.addOnLayoutChangedListener(onLayoutUpdate)
            }
            dirtyTextLayout = true

            this.textLayoutHolder = textLayoutHolder
        }

        val rangesChanged = this.ranges != ranges
        val colorChanged = this.highlightColor != highlightColor

        if (rangesChanged) {
            this.ranges = ranges
            dirtyRanges = true
            dirtyTextLayout = true
        }

        if (colorChanged) {
            this.highlightColor = highlightColor
            paint.color = highlightColor
        }

        if (holderChanged || rangesChanged || colorChanged) {
            invalidateDraw()
        }
    }

    override fun onAttach() {
        super.onAttach()
        textLayoutHolder.addOnLayoutChangedListener(onLayoutUpdate)
    }

    override fun onDetach() {
        super.onDetach()
        textLayoutHolder.removeOnLayoutChangedListener(onLayoutUpdate)
    }

    private fun Density.ensureHighlights() {
        if (dirtyRanges) {
            highlights.clear()
            highlights.addAll(ranges.fastMap { TextHighlight(it.start, it.end) })
            dirtyRanges = false
        }

        val currentLayout = textLayoutHolder.layoutResult
        if (lastLayoutResult !== currentLayout) {
            lastLayoutResult = currentLayout
            dirtyTextLayout = true
        }

        if (dirtyTextLayout && currentLayout != null) {
            highlights.fastForEach {
                it.run { updateLayout(currentLayout) }
            }
            dirtyTextLayout = false
        }
    }

    private fun Density.preparePaint() {
        if (lastDensity != density) {
            lastDensity = density
            paint.pathEffect = PathEffect.cornerPathEffect(HighlightCornerRadius.toPx())
        }
    }
}

data class DrawInlineSpoilersModifierNodeElement(
    private val highlightColor: Color,
    private val overlapColor: Color,
    private val ranges: List<Range<*>>,
    private val visibleSpoilersIndexes: Set<Int>,
    private val textLayoutHolder: TextLayoutHolder
) : ModifierNodeElement<DrawInlineSpoilersModifierNode>() {
    override fun create(): DrawInlineSpoilersModifierNode = DrawInlineSpoilersModifierNode(
        highlightColor = highlightColor,
        overlapColor = overlapColor,
        ranges = ranges,
        visibleSpoilersIndexes = visibleSpoilersIndexes,
        textLayoutHolder = textLayoutHolder
    )

    override fun update(node: DrawInlineSpoilersModifierNode) {
        node.update(
            highlightColor = highlightColor,
            overlapColor = overlapColor,
            ranges = ranges,
            visibleSpoilersIndexes = visibleSpoilersIndexes,
            textLayoutHolder = textLayoutHolder
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "drawInlineSpoilers"
        properties["highlightColor"] = highlightColor
        properties["overlapColor"] = overlapColor
        properties["ranges"] = ranges
        properties["visibleSpoilersIndexes"] = visibleSpoilersIndexes
        properties["textLayoutHolder"] = textLayoutHolder
    }
}

class DrawInlineSpoilersModifierNode(
    private var highlightColor: Color,
    private var overlapColor: Color,
    private var ranges: List<Range<*>>,
    private var visibleSpoilersIndexes: Set<Int>,
    private var textLayoutHolder: TextLayoutHolder
) : Modifier.Node(), DrawModifierNode {

    private var dirtyRanges: Boolean = true
    private var dirtyTextLayout: Boolean = true
    private var dirtyVisible: Boolean = true

    private val onLayoutUpdate = {
        dirtyTextLayout = true
        invalidateDraw()
    }

    private val inlineSpoilers = mutableListOf<InlineSpoiler>()

    private var lastLayoutResult: TextLayoutResult? = null
    private var lastDensity = 0f

    private val paint = Paint().apply {
        isAntiAlias = true
    }

    override fun ContentDrawScope.draw() {
        ensureInlineSpoilers()
        preparePaint()


        paint.color = highlightColor
        drawIntoCanvas { canvas ->
            inlineSpoilers.fastForEach {
                it.drawHighlightIntoCanvas(canvas, paint)
            }
        }

        drawContent()

        paint.color = overlapColor
        drawIntoCanvas { canvas ->
            inlineSpoilers.fastForEach {
                it.drawOverlapIntoCanvas(canvas, paint)
            }
        }
    }

    fun update(
        highlightColor: Color,
        overlapColor: Color,
        ranges: List<Range<*>>,
        visibleSpoilersIndexes: Set<Int>,
        textLayoutHolder: TextLayoutHolder
    ) {
        val holderChanged = this.textLayoutHolder !== textLayoutHolder

        if (holderChanged) {
            if (isAttached) {
                this.textLayoutHolder.removeOnLayoutChangedListener(onLayoutUpdate)
                textLayoutHolder.addOnLayoutChangedListener(onLayoutUpdate)
            }

            this.textLayoutHolder = textLayoutHolder
            dirtyTextLayout = true
        }


        val rangesChanged = this.ranges != ranges
        val visibleChanged = this.visibleSpoilersIndexes != visibleSpoilersIndexes
        val colorsChanged = this.highlightColor != highlightColor ||
                this.overlapColor != overlapColor

        if (rangesChanged) {
            this.ranges = ranges
            dirtyRanges = true
            dirtyTextLayout = true
            // Don't update visibility when creating new instances of InlineSpoiler
            dirtyVisible = false
        }

        if (visibleChanged) {
            this.visibleSpoilersIndexes = visibleSpoilersIndexes
            // Don't update visibility when creating new instances of InlineSpoiler
            dirtyVisible = !dirtyRanges
        }

        if (rangesChanged || holderChanged || visibleChanged || colorsChanged) {
            this.overlapColor = overlapColor
            this.highlightColor = highlightColor

            invalidateDraw()
        }
    }

    private fun Density.ensureInlineSpoilers() {
        if (dirtyRanges) {
            inlineSpoilers.clear()

            ranges.fastMapIndexed { index, range ->
                InlineSpoiler(range.start, range.end, index in visibleSpoilersIndexes)
            }.also { inlineSpoilers.addAll(it) }

            dirtyRanges = false
        }

        val currentLayout = textLayoutHolder.layoutResult
        if (lastLayoutResult !== currentLayout) {
            lastLayoutResult = currentLayout
            dirtyTextLayout = true
        }

        if (dirtyTextLayout && currentLayout != null) {
            inlineSpoilers.fastForEach {
                it.run { updateLayout(currentLayout) }
            }
            dirtyTextLayout = false
        }

        if (dirtyVisible) {
            inlineSpoilers.fastForEachIndexed { index, inlineSpoiler ->
                inlineSpoiler.launchVisibilityAnimation(
                    scope = coroutineScope,
                    visible = index in visibleSpoilersIndexes
                )
            }
            dirtyVisible = false
        }
    }

    private fun Density.preparePaint() {
        if (lastDensity != density) {
            paint.pathEffect = PathEffect.cornerPathEffect(HighlightCornerRadius.toPx())
            lastDensity = density
        }
    }
}

private class InlineSpoiler(
    start: Int,
    end: Int,
    initialVisible: Boolean
) {
    private val textHighlight = TextHighlight(start, end)
    private var visible: Boolean = initialVisible
    private val overlapAlpha = Animatable(if (initialVisible) 0f else 1f)

    fun launchVisibilityAnimation(scope: CoroutineScope, visible: Boolean) {
        if (this.visible == visible) return

        this.visible = visible
        scope.launch {
            overlapAlpha.animateTo(if (visible) 0f else 1f)
        }
    }

    fun Density.updateLayout(layoutResult: TextLayoutResult) {
        textHighlight.run { updateLayout(layoutResult) }
    }

    fun drawHighlightIntoCanvas(
        canvas: Canvas,
        paint: Paint
    ) {
        if (overlapAlpha.value == 1f) return
        textHighlight.drawIntoCanvas(canvas, paint)
    }

    fun drawOverlapIntoCanvas(
        canvas: Canvas,
        paint: Paint
    ) {
        if (overlapAlpha.value == 0f) return
        paint.alpha = overlapAlpha.value
        textHighlight.drawIntoCanvas(canvas, paint)
    }
}

private class TextHighlight(val start: Int, val end: Int) {
    var path = Path()

    fun Density.updateLayout(layoutResult: TextLayoutResult) {
        createTextHighlightPath(layoutResult, start, end).also { path = it }
    }

    fun drawIntoCanvas(canvas: Canvas, paint: Paint) {
        canvas.drawPath(path, paint)
    }
}

private fun Density.createTextHighlightPath(
    layoutResult: TextLayoutResult,
    start: Int,
    end: Int
): Path {
    val path = Path()

    if (start >= end || layoutResult.layoutInput.text.isEmpty()) return path

    val safeStart = start.coerceIn(0, layoutResult.layoutInput.text.length - 1)
    val safeEnd = end.coerceIn(safeStart + 1, layoutResult.layoutInput.text.length)

    val startLine = layoutResult.getLineForOffset(safeStart)
    val endLine = layoutResult.getLineForOffset(safeEnd - 1)

    val horizontalPaddingPx = OverlapHorizontalPadding.toPx()
    val verticalPaddingPx = OverlapVerticalPadding.toPx()

    // 1. Собираем расширенные прямоугольники для каждой строки
    val rects = ArrayList<Rect>(endLine - startLine + 1)
    for (line in startLine..endLine) {
        val lineStart = if (line == startLine) safeStart else layoutResult.getLineStart(line)
        val lineEnd = if (line == endLine) safeEnd else layoutResult.getLineEnd(line, visibleEnd = true)
        if (lineStart >= lineEnd) continue

        val left = layoutResult.getHorizontalPosition(lineStart, usePrimaryDirection = true)
        val right = layoutResult.getHorizontalPosition(lineEnd, usePrimaryDirection = true)
        val minX = minOf(left, right) - horizontalPaddingPx
        val maxX = maxOf(left, right) + horizontalPaddingPx

        val top = layoutResult.getLineTop(line) - verticalPaddingPx
        val bottom = layoutResult.getLineBottom(line) + verticalPaddingPx

        rects.add(Rect(minX, top, maxX, bottom))
    }

    if (rects.isEmpty()) return path

    // Хелпер для добавления одного связанного кластера строк в общий Path
    fun addClusterToPath(fromIndex: Int, toIndex: Int) {
        val first = rects[fromIndex]
        path.moveTo(first.left, first.top)
        path.lineTo(first.right, first.top)

        // Идём вниз по правым границам
        for (i in fromIndex until toIndex) {
            val curr = rects[i]
            val next = rects[i + 1]
            val midY = (curr.bottom + next.top) / 2f
            path.lineTo(curr.right, midY)
            path.lineTo(next.right, midY)
        }

        // Нижний правый и нижний левый углы последней строки в группе
        val last = rects[toIndex]
        path.lineTo(last.right, last.bottom)
        path.lineTo(last.left, last.bottom)

        // Идём вверх по левым границам
        for (i in toIndex downTo fromIndex + 1) {
            val curr = rects[i]
            val prev = rects[i - 1]
            val midY = (curr.top + prev.bottom) / 2f
            path.lineTo(curr.left, midY)
            path.lineTo(prev.left, midY)
        }

        path.close()
    }

    // 2. Разбиваем на группы, если соседние строки не пересекаются по X
    var clusterStart = 0
    for (i in 0 until rects.size - 1) {
        val curr = rects[i]
        val next = rects[i + 1]

        // Можно добавить небольшой запас (например, + cornerRadiusPx),
        // чтобы слишком узкий перешеек тоже разрывался на два отдельных блока
        val isDisconnected = curr.right <= next.left || curr.left >= next.right

        if (isDisconnected) {
            addClusterToPath(clusterStart, i)
            clusterStart = i + 1
        }
    }
    // Добавляем последний оставшийся кластер
    addClusterToPath(clusterStart, rects.lastIndex)

    return path
}

private inline fun <T> List<Range<T>>.forEachWithSafeRange(
    textLength: Int,
    block: (start: Int, end: Int, item: T) -> Unit
) {
    for (i in this.indices) {
        val (start, end, item) = this[i]
        if (start > end) continue
        val safeStart = start.coerceIn(0, textLength)
        val safeEnd = end.coerceIn(0, textLength)
        block(safeStart, safeEnd, item)
    }
}

private inline fun <T> List<Range<T>>.forEachWithSafeRangeIndexed(
    textLength: Int,
    block: (index: Int, start: Int, end: Int, item: T) -> Unit
) {
    for (i in this.indices) {
        val (start, end, item) = this[i]
        if (start > end) continue
        val safeStart = start.coerceIn(0, textLength)
        val safeEnd = end.coerceIn(0, textLength)
        block(i, safeStart, safeEnd, item)
    }
}

@Preview
@Composable
fun RichTextParagraphItemPreview_RegularStyles() {
    ParagraphItem(
        node = paragraph(
            depth = 0,
            text = "жирный, наклонный, подчёркнутый, зачёркнутый, всё вместе",
            styles = listOf(
                Range(start = 0, end = 6, item = RichTextStyle.Bold),
                Range(start = 8, end = 17, item = RichTextStyle.Italic),
                Range(start = 19, end = 31, item = RichTextStyle.Underline),
                Range(start = 33, end = 44, item = RichTextStyle.Strikethrough),
                Range(start = 46, end = 56, item = RichTextStyle.Bold),
                Range(start = 46, end = 56, item = RichTextStyle.Italic),
                Range(start = 46, end = 56, item = RichTextStyle.Underline)
            )
        ),
        theme = rememberRichTextTheme(),
        modifier = Modifier,
        callback = rememberRichTextCallback(onClick = {})
    )
}

@Preview
@Composable
fun RichTextParagraphItemPreview_HeaderStylesPreview() {
    ParagraphItem(
        node = paragraph(
            depth = 0,
            text = "Заголовок h1\nЗаголовок h2\nЗаголовок h3\nЗаголовок h4\nЗаголовок h5",
            styles = listOf(
                Range(start = 0, end = 12, item = RichTextStyle.Header(1)),
                Range(start = 13, end = 25, item = RichTextStyle.Header(2)),
                Range(start = 26, end = 38, item = RichTextStyle.Header(3)),
                Range(start = 39, end = 51, item = RichTextStyle.Header(4)),
                Range(start = 52, end = 64, item = RichTextStyle.Header(5)),
            )
        ),
        theme = rememberRichTextTheme(),
        modifier = Modifier,
        callback = rememberRichTextCallback(onClick = {})
    )
}

@Preview
@Composable
fun RichTextParagraphItemPreview_ColorStylesPreview() {
    ParagraphItem(
        node = paragraph(
            depth = 0,
            text = "Красный, зелёный, лиловый, чёрный",
            styles = listOf(
                Range(start = 0, end = 7, item = RichTextStyle.Color(0xFF0000)),
                Range(start = 9, end = 16, item = RichTextStyle.Color(0x00FF00)),
                Range(start = 18, end = 25, item = RichTextStyle.Color(0x800080)),
                Range(start = 27, end = 33, item = RichTextStyle.Color(0x000000))
            )
        ),
        theme = rememberRichTextTheme(),
        modifier = Modifier,
        callback = rememberRichTextCallback(onClick = {})
    )
}

@Preview
@Composable
fun RichTextParagraphItemPreview_SizeStylesPreview() {
    ParagraphItem(
        node = paragraph(
            depth = 0,
            text = "Размер шрифта: маленький, обычный, большой",
            styles = listOf(
                Range(start = 15, end = 24, item = RichTextStyle.Size(10f)),
                Range(start = 26, end = 33, item = RichTextStyle.Size(13f)),
                Range(start = 35, end = 42, item = RichTextStyle.Size(20f))
            )
        ),
        theme = rememberRichTextTheme(),
        modifier = Modifier,
        callback = rememberRichTextCallback(onClick = {})
    )
}

@Preview
@Composable
fun RichTextParagraphItemPreview_CodeStylesPreview() {
    Column {
        ParagraphItem(
            node = paragraph(
                depth = 0,
                text = "simple code",
                styles = listOf(Range(start = 0, end = 11, item = RichTextStyle.Code))
            ),
            theme = rememberRichTextTheme(),
            modifier = Modifier,
            callback = rememberRichTextCallback(onClick = {})
        )

        ParagraphItem(
            node = paragraph(
                depth = 0,
                text = "multiline\ncode",
                styles = listOf(Range(start = 0, end = 17, item = RichTextStyle.Code))
            ),
            theme = rememberRichTextTheme(),
            modifier = Modifier,
            callback = rememberRichTextCallback(onClick = {})
        )

        ParagraphItem(
            node = paragraph(
                depth = 0,
                text = "Некоторый отступ: multiline\ncode",
                styles = listOf(Range(start = 18, end = 32, item = RichTextStyle.Code))
            ),
            theme = rememberRichTextTheme(),
            modifier = Modifier,
            callback = rememberRichTextCallback(onClick = {})
        )
    }
}

@Preview
@Composable
fun RichTextParagraphItemPreview_InlineSpoilerPreview() {
    Column {
        ParagraphItem(
            node = paragraph(
                depth = 0,
                text = "simple code",
                inlineSpoilers = listOf(Range(start = 0, end = 11, item = Unit))
            ),
            theme = rememberRichTextTheme(),
            modifier = Modifier,
            callback = rememberRichTextCallback(onClick = {})
        )

        ParagraphItem(
            node = paragraph(
                depth = 0,
                text = "multiline\ncode",
                inlineSpoilers = listOf(Range(start = 0, end = 17, item = Unit))
            ),
            theme = rememberRichTextTheme(),
            modifier = Modifier,
            callback = rememberRichTextCallback(onClick = {})
        )

        ParagraphItem(
            node = paragraph(
                depth = 0,
                text = "Некоторый отступ: multiline\ncode",
                inlineSpoilers = listOf(Range(start = 18, end = 32, item = Unit))
            ),
            theme = rememberRichTextTheme(),
            modifier = Modifier,
            callback = rememberRichTextCallback(onClick = {})
        )
    }
}

private val HighlightCornerRadius = 4.dp
private val OverlapVerticalPadding = 0.sp
private val OverlapHorizontalPadding = 2.sp