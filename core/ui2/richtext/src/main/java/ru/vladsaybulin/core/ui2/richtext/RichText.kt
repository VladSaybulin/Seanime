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

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle.Companion.Italic
import androidx.compose.ui.text.font.FontWeight.Companion.Bold
import androidx.compose.ui.text.font.FontWeight.Companion.SemiBold
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration.Companion.LineThrough
import androidx.compose.ui.text.style.TextDecoration.Companion.Underline
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil.compose.AsyncImage
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme
import ru.vladsaybulin.core.ui2.entry.EntryCarousel
import ru.vladsaybulin.core.ui2.entry.EntryCarouselItem
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextStyle
import ru.vladsaybulin.model.title.TitleType

fun LazyListScope.richTextItems(
    state: RichTextState,
    onTitleClick: (TitleType, Long) -> Unit,
    onPersonClick: (Long) -> Unit,
    onCharacterClick: (Long) -> Unit
) {
    items(
        items = state.visibleSourceIndices,
        key = { sourceIndex -> sourceIndex }
    ) { sourceIndex ->
        val node = state.richText.nodes[sourceIndex]
        val blockMask = state.blockMaskFor(sourceIndex)
        val isExpanded = node is RichTextNode.SpoilerBlock &&
                state.isSpoilerExpanded(sourceIndex)

        RichTextItem(
            node = node,
            blockMask = blockMask,
            isSpoilerExpanded = isExpanded,
            modifier = Modifier.animateItem(),
            onToggleSpoiler = { state.toggleSpoiler(sourceIndex) },
            onTitleClick = onTitleClick,
            onPersonClick = onPersonClick,
            onCharacterClick = onCharacterClick
        )
    }
}

@Composable
fun RichTextColumn(
    state: RichTextState,
    modifier: Modifier = Modifier,
    onTitleClick: (TitleType, Long) -> Unit,
    onPersonClick: (Long) -> Unit,
    onCharacterClick: (Long) -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        state.visibleSourceIndices.forEach { sourceIndex ->
            key(sourceIndex) {
                val node = state.richText.nodes[sourceIndex]
                val blockMask = state.blockMaskFor(sourceIndex)
                val isExpanded = node is RichTextNode.SpoilerBlock &&
                        state.isSpoilerExpanded(sourceIndex)

                RichTextItem(
                    node = node,
                    blockMask = blockMask,
                    isSpoilerExpanded = isExpanded,
                    onToggleSpoiler = { state.toggleSpoiler(sourceIndex) },
                    onTitleClick = onTitleClick,
                    onPersonClick = onPersonClick,
                    onCharacterClick = onCharacterClick
                )
            }
        }
    }
}

@Composable
private fun RichTextItem(
    node: RichTextNode,
    blockMask: RichTextBlockMask,
    isSpoilerExpanded: Boolean,
    modifier: Modifier = Modifier,
    onToggleSpoiler: () -> Unit,
    onTitleClick: (TitleType, Long) -> Unit,
    onPersonClick: (Long) -> Unit,
    onCharacterClick: (Long) -> Unit
) {
    RichTextItemContainer(
        blockMask = blockMask,
        modifier = modifier
    ) {
        RichTextNodeContent(
            node = node,
            isSpoilerExpanded = isSpoilerExpanded,
            onToggleSpoiler = onToggleSpoiler,
            onTitleClick = onTitleClick,
            onPersonClick = onPersonClick,
            onCharacterClick = onCharacterClick
        )
    }
}

@Composable
private fun RichTextItemContainer(
    blockMask: RichTextBlockMask,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val padding = blockMask.itemPaddings()
    val containerColors = RichTextDefaults.blockContainerColors()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawRichTextBlockContainers(
                blockMask = blockMask,
                colors = containerColors
            )
            .padding(padding),
        content = content
    )
}

@Composable
private fun RichTextNodeContent(
    node: RichTextNode,
    isSpoilerExpanded: Boolean,
    modifier: Modifier = Modifier,
    onToggleSpoiler: () -> Unit,
    onTitleClick: (TitleType, Long) -> Unit,
    onPersonClick: (Long) -> Unit,
    onCharacterClick: (Long) -> Unit
) {
    val onEntryClick = { entryType: Entry.Type, titleType: TitleType?, entryId: Long ->
        when (entryType) {
            Entry.Type.Title -> onTitleClick(checkNotNull(titleType), entryId)
            Entry.Type.Person -> onPersonClick(entryId)
            Entry.Type.Character -> onCharacterClick(entryId)
        }
    }

    when (node) {
        is RichTextNode.Paragraph -> ParagraphContent(
            node = node,
            modifier = modifier,
            onEntryClick = onEntryClick,
        )

        is RichTextNode.Code -> CodeContent(
            node = node,
            modifier = modifier,
        )

        is RichTextNode.QuoteBlock -> QuoteHeaderContent(
            node = node,
            modifier = modifier,
        )

        is RichTextNode.SpoilerBlock -> SpoilerButtonContent(
            isExpanded = isSpoilerExpanded,
            node = node,
            modifier = modifier,
            onClick = onToggleSpoiler
        )

        is RichTextNode.Poster -> PosterContent(
            node = node,
            modifier = modifier,
        )

        is RichTextNode.Images -> ImagesContent(
            node = node,
            modifier = modifier,
        )

        is RichTextNode.EntryCarousel -> EntryCarouselContent(
            node = node,
            modifier = modifier,
            onEntryClick = onEntryClick,
        )
    }
}

@Composable
private fun ParagraphContent(
    node: RichTextNode.Paragraph,
    modifier: Modifier,
    onEntryClick: (entryType: Entry.Type, titleType: TitleType?, entryId: Long) -> Unit
) {
    Text(
        text = node.buildAnnotatedString(
            onEntryClick = onEntryClick,
            externalUriHandler = LocalUriHandler.current
        ),
        style = SeanimeTheme.typography.bodyMedium,
        textAlign = node.align.asTextAlign(),
        modifier = modifier
    )
}

@Composable
private fun CodeContent(
    node: RichTextNode.Code,
    modifier: Modifier
) {
    Text(
        text = node.code,
        style = SeanimeTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        modifier = modifier
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(RichTextDefaults.ContainerCornerRadius))
            .background(SeanimeTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    )
}

@Composable
private fun QuoteHeaderContent(
    node: RichTextNode.QuoteBlock,
    modifier: Modifier
) {
    Text(
        text = if (node.userId != null) "Quote • user ${node.userId}" else "Quote",
        style = SeanimeTheme.typography.labelLarge,
        color = SeanimeTheme.colorScheme.secondary,
        modifier = modifier
    )
}

@Composable
private fun SpoilerButtonContent(
    isExpanded: Boolean,
    node: RichTextNode.SpoilerBlock,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val title = node.title?.text?.takeIf { it.isNotBlank() } ?: "Spoiler"
    Row(
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = if (isExpanded) "▼ $title" else "▶ $title",
            style = SeanimeTheme.typography.labelLarge
        )
    }
}

@Composable
private fun PosterContent(
    node: RichTextNode.Poster,
    modifier: Modifier
) {
    AsyncImage(
        model = node.url,
        contentDescription = null,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    )
}

@Composable
private fun ImagesContent(
    node: RichTextNode.Images,
    modifier: Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(node.urls) {
            AsyncImage(
                model = it,
                contentDescription = null,
                modifier = Modifier.size(200.dp)
            )
        }
    }
}

@Composable
private fun EntryCarouselContent(
    node: RichTextNode.EntryCarousel,
    modifier: Modifier,
    onEntryClick: (entryType: Entry.Type, titleType: TitleType?, entryId: Long) -> Unit
) {
    EntryCarousel(modifier = modifier) {
        items(node.entries) {
            EntryCarouselItem(
                entry = it,
                modifier = Modifier
                    .width(96.dp)
                    .padding(vertical = 4.dp),
                onClick = {
                    onEntryClick(it.entryType, it.titleType, it.id)
                },
                additionalContent = {
                    Row(horizontalArrangement = Arrangement.SpaceBetween) {
                        it.firstInfo?.let { firstInfo ->
                            Text(firstInfo)
                        }

                        it.secondInfo?.let { secondInfo ->
                            Text(secondInfo)
                        }
                    }
                }
            )
        }
    }
}

private fun RichTextAlign.asTextAlign(): TextAlign = when (this) {
    RichTextAlign.Start -> TextAlign.Start
    RichTextAlign.End -> TextAlign.End
    RichTextAlign.Center -> TextAlign.Center
}

private fun RichTextBlockMask.itemPaddings(): PaddingValues = PaddingValues(
    start = RichTextDefaults.BaseHorizontalPadding + (RichTextDefaults.DepthIndent * activeLevelCount),
    top = if (hasAnyFirst) RichTextDefaults.VerticalBoundaryPadding else 0.dp,
    end = RichTextDefaults.BaseHorizontalPadding,
    bottom = if (hasAnyLast) RichTextDefaults.VerticalBoundaryPadding else 0.dp
)

private fun RichTextNode.Paragraph.buildAnnotatedString(
    onEntryClick: (entryType: Entry.Type, titleType: TitleType?, entryId: Long) -> Unit,
    externalUriHandler: UriHandler
): AnnotatedString {
    val builder = AnnotatedString.Builder(text = text)

    for ((start, end, style) in styles) {
        val spanStyle: SpanStyle = when (style) {
            RichTextStyle.Bold -> SpanStyle(fontWeight = Bold)
            RichTextStyle.Code -> SpanStyle(fontFamily = FontFamily.Monospace)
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

    for ((start, end, link) in links) {
        when (link) {
            is RichTextLink.SeanimeEntry -> builder.addLink(
                start = start,
                end = end,
                clickable = LinkAnnotation.Clickable(
                    tag = link.toString(),
                    linkInteractionListener = entryInteractionListener(link, onEntryClick)
                )
            )

            is RichTextLink.Url -> builder.addLink(
                start = start,
                end = end,
                url = LinkAnnotation.Url(
                    url = link.url,
                    linkInteractionListener = LinkInteractionListener { externalUriHandler.openUri(link.url) }
                )
            )

            is RichTextLink.User -> Unit
        }
    }

    return builder.toAnnotatedString()
}

private fun headerSpanStyle(level: Int) = when (level) {
    1 -> SpanStyle(fontSize = 2.em, fontWeight = SemiBold)
    2 -> SpanStyle(fontSize = 1.5.em, fontWeight = SemiBold)
    3 -> SpanStyle(fontSize = 1.25.em, fontWeight = SemiBold)
    4 -> SpanStyle(fontSize = 1.125.em, fontWeight = SemiBold)
    else -> SpanStyle(fontSize = 1.em, fontWeight = Bold)
}

private fun entryInteractionListener(
    linkSource: RichTextLink.SeanimeEntry,
    onEntryClick: (Entry.Type, TitleType?, Long) -> Unit
) = LinkInteractionListener { onEntryClick(linkSource.entryType, linkSource.titleType, linkSource.id) }

private fun Modifier.drawRichTextBlockContainers(
    blockMask: RichTextBlockMask,
    colors: RichTextBlockContainerColors
): Modifier = drawBehind {

    for (depth in 0 until RichTextBlockMask.MAX_DEPTH) {
        val cell = blockMask.cellAt(depth)
        if (cell.type == RichTextBlockMask.BlockType.None) continue

        val baseHorizontalPaddingPx = RichTextDefaults.BaseHorizontalPadding.toPx()
        val depthIndentPx = RichTextDefaults.DepthIndent.toPx()
        val cornerRadiusPx = RichTextDefaults.ContainerCornerRadius.toPx()

        val horizontalPaddingPx = baseHorizontalPaddingPx + (depth * depthIndentPx)

        when (cell.type) {
            RichTextBlockMask.BlockType.Quote -> drawQuoteContainer(
                isFirst = cell.isFirst,
                isLast = cell.isLast,
                border = colors.quote,
                background = colors.quoteContainer,
                horizontalPaddingPx = horizontalPaddingPx,
                cornerRadiusPx = cornerRadiusPx
            )

            RichTextBlockMask.BlockType.Spoiler -> drawSpoilerContainer(
                isFirst = cell.isFirst,
                isLast = cell.isLast,
                border = colors.spoiler,
                background = colors.spoilerContainer,
                horizontalPaddingPx = horizontalPaddingPx,
                cornerRadiusPx = cornerRadiusPx
            )

            RichTextBlockMask.BlockType.None -> Unit
        }
    }
}

private fun DrawScope.drawQuoteContainer(
    isFirst: Boolean,
    isLast: Boolean,
    border: Color,
    background: Color,
    horizontalPaddingPx: Float,
    cornerRadiusPx: Float,
) {
    val paddedSize = size.copy(width = size.width - horizontalPaddingPx * 2)
    val strokeWidthPx = RichTextDefaults.QuoteContainerStrokeWidth.toPx()

    translate(left = horizontalPaddingPx, top = 0f) {
        clipPath(
            path = quoteContainerPath(
                size = paddedSize,
                cornerRadiusPx = cornerRadiusPx,
                isFirst = isFirst,
                isLast = isLast
            )
        ) {
            drawRect(
                color = background,
                topLeft = Offset.Zero,
                size = paddedSize
            )

            drawRect(
                color = border,
                topLeft = Offset.Zero,
                size = paddedSize.copy(width = strokeWidthPx)
            )
        }
    }
}

private fun DrawScope.drawSpoilerContainer(
    isFirst: Boolean,
    isLast: Boolean,
    border: Color,
    background: Color,
    horizontalPaddingPx: Float,
    cornerRadiusPx: Float,
) {
    val paddedSize = size.copy(width = size.width - horizontalPaddingPx * 2)
    val strokeWidthPx = RichTextDefaults.SpoilerContainerStrokeWidth.toPx()

    translate(left = horizontalPaddingPx, top = 0f) {
        drawPath(
            path = spoilerBorderPath(
                size = paddedSize,
                cornerRadiusPx = cornerRadiusPx,
                isFirst = isFirst,
                isLast = isLast
            ),
            color = border,
            style = Stroke(width = strokeWidthPx)
        )

        drawRoundRect(
            color = background,
            topLeft = Offset.Zero,
            size = paddedSize,
            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
        )
    }
}

private fun quoteContainerPath(
    size: Size,
    cornerRadiusPx: Float,
    isFirst: Boolean,
    isLast: Boolean
): Path {
    val rect = RoundRect(
        left = 0f,
        top = 0f,
        right = size.width,
        bottom = size.height,
        topLeftCornerRadius = if (isFirst) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
        topRightCornerRadius = if (isFirst) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
        bottomRightCornerRadius = if (isLast) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
        bottomLeftCornerRadius = if (isLast) CornerRadius(cornerRadiusPx) else CornerRadius.Zero
    )

    return Path().also { it.addRoundRect(rect) }
}

private fun spoilerBorderPath(
    size: Size,
    cornerRadiusPx: Float,
    isFirst: Boolean,
    isLast: Boolean
): Path = Path().apply {

    if (!isFirst && !isLast) {
        moveTo(0f, 0f)
        lineTo(0f, size.height)
        moveTo(size.width, 0f)
        lineTo(size.width, size.height)
    } else if (isFirst && isLast) {
        addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                topLeftCornerRadius = CornerRadius(cornerRadiusPx),
                topRightCornerRadius = CornerRadius(cornerRadiusPx),
                bottomRightCornerRadius = CornerRadius(cornerRadiusPx),
                bottomLeftCornerRadius = CornerRadius(cornerRadiusPx)
            )
        )
    } else if (isFirst) {
        moveTo(0f, size.height)
        lineTo(0f, cornerRadiusPx)
        arcTo(
            rect = Rect(
                left = 0f,
                top = 0f,
                right = cornerRadiusPx * 2f,
                bottom = cornerRadiusPx * 2f
            ),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(size.width - cornerRadiusPx, 0f)
        arcTo(
            rect = Rect(
                left = size.width - cornerRadiusPx * 2f,
                top = 0f,
                right = size.width,
                bottom = cornerRadiusPx * 2f
            ),
            startAngleDegrees = 270f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(size.width, size.height)
    } else {
        moveTo(0f, 0f)
        lineTo(0f, size.height - cornerRadiusPx)
        arcTo(
            rect = Rect(
                left = 0f,
                top = size.height - cornerRadiusPx * 2f,
                right = cornerRadiusPx * 2f,
                bottom = size.height
            ),
            startAngleDegrees = 180f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false
        )
        lineTo(size.width - cornerRadiusPx, size.height)
        arcTo(
            rect = Rect(
                left = size.width - cornerRadiusPx * 2f,
                top = size.height - cornerRadiusPx * 2f,
                right = size.width,
                bottom = size.height
            ),
            startAngleDegrees = 90f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false
        )
        lineTo(size.width, 0f)
    }
}

@Immutable
data class RichTextBlockContainerColors(
    val quote: Color,
    val quoteContainer: Color,
    val quoteContent: Color,
    val spoiler: Color,
    val spoilerContainer: Color,
    val spoilerContent: Color
)

object RichTextDefaults {
    val BaseHorizontalPadding: Dp = 16.dp
    val DepthIndent: Dp = 8.dp
    val VerticalBoundaryPadding: Dp = 8.dp

    val QuoteContainerStrokeWidth = 2.dp
    val SpoilerContainerStrokeWidth = 1.dp

    val ContainerCornerRadius: Dp = 4.dp
    val ContainerBackgroundHorizontalInset: Dp = 2.dp
    val ContainerBackgroundVerticalInset: Dp = 4.dp

    @Composable
    @ReadOnlyComposable
    fun blockContainerColors(): RichTextBlockContainerColors = RichTextBlockContainerColors(
        quote = SeanimeTheme.colorScheme.secondary,
        quoteContainer = SeanimeTheme.colorScheme.secondary.copy(alpha = 0.1f),
        quoteContent = SeanimeTheme.colorScheme.onSecondary,
        spoiler = SeanimeTheme.colorScheme.tertiary,
        spoilerContainer = SeanimeTheme.colorScheme.tertiary.copy(alpha = 0.1f),
        spoilerContent = SeanimeTheme.colorScheme.onTertiary
    )
}
