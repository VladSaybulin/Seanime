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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import ru.vladsaybulin.core.ui2.richtext.components.CodeBlockItem
import ru.vladsaybulin.core.ui2.richtext.components.EntryCarouselItem
import ru.vladsaybulin.core.ui2.richtext.components.ItemContainer
import ru.vladsaybulin.core.ui2.richtext.components.MediaRowItem
import ru.vladsaybulin.core.ui2.richtext.components.ParagraphItem
import ru.vladsaybulin.core.ui2.richtext.components.PosterItem
import ru.vladsaybulin.core.ui2.richtext.components.QuoteHeaderItem
import ru.vladsaybulin.core.ui2.richtext.components.SpoilerBlockButtonItem
import ru.vladsaybulin.model.richtext.RichTextNode

fun LazyListScope.richTextItems(
    state: RichTextState,
    theme: RichTextTheme,
    callbacks: RichTextCallback
) {
    items(
        items = state.visibleSourceIndices,
        key = { sourceIndex -> sourceIndex },
        contentType = { sourceIndex -> contentType(state.richText.nodes[sourceIndex]) }
    ) { sourceIndex ->
        val node = state.richText.nodes[sourceIndex]
        val blockMask = state.blockMaskFor(sourceIndex)
        val isExpanded = state.isSpoilerExpanded(sourceIndex)

        RichTextItem(
            node = node,
            blockMask = blockMask,
            isSpoilerExpanded = isExpanded,
            theme = theme,
            callbacks = callbacks,
            modifier = Modifier.animateItem(),
            onSpoilerClick = { state.toggleSpoiler(sourceIndex) }
        )
    }
}

@Composable
fun RichTextColumn(
    state: RichTextState,
    callbacks: RichTextCallback,
    modifier: Modifier = Modifier,
    theme: RichTextTheme = rememberRichTextTheme(),
) {
    Column(modifier = modifier.fillMaxWidth()) {
        state.visibleSourceIndices.forEach { sourceIndex ->
            key(sourceIndex) {
                val node = state.richText.nodes[sourceIndex]
                val blockMask = state.blockMaskFor(sourceIndex)
                val isExpanded = state.isSpoilerExpanded(sourceIndex)

                RichTextItem(
                    node = node,
                    blockMask = blockMask,
                    theme = theme,
                    callbacks = callbacks,
                    isSpoilerExpanded = isExpanded,
                    onSpoilerClick = { state.toggleSpoiler(sourceIndex) }
                )
            }
        }
    }
}

@Composable
private fun RichTextItem(
    node: RichTextNode,
    blockMask: RichTextNodeMask,
    isSpoilerExpanded: Boolean,
    theme: RichTextTheme,
    callbacks: RichTextCallback,
    modifier: Modifier = Modifier,
    onSpoilerClick: () -> Unit
) {
    ItemContainer(
        mask = blockMask,
        style = theme.containersStyle,
        modifier = modifier
    ) {
        RichTextNodeContent(
            node = node,
            isSpoilerExpanded = isSpoilerExpanded,
            theme = theme,
            callbacks = callbacks,
            onSpoilerClick = onSpoilerClick
        )
    }
}

@Composable
private fun RichTextNodeContent(
    node: RichTextNode,
    isSpoilerExpanded: Boolean,
    theme: RichTextTheme,
    callbacks: RichTextCallback,
    modifier: Modifier = Modifier,
    onSpoilerClick: () -> Unit
) {
    when (node) {
        is RichTextNode.Paragraph -> ParagraphItem(
            node = node,
            theme = theme,
            callback = callbacks,
            modifier = modifier
        )

        is RichTextNode.Code -> CodeBlockItem(
            node = node,
            theme = theme,
            modifier = modifier
        )

        is RichTextNode.QuoteBlock -> QuoteHeaderItem(
            node = node,
            textStyle = theme.typography.body,
            callback = callbacks,
            modifier = modifier
        )

        is RichTextNode.SpoilerBlock -> SpoilerBlockButtonItem(
            node = node,
            isExpanded = isSpoilerExpanded,
            theme = theme,
            callback = callbacks,
            onClick = onSpoilerClick,
            modifier = modifier
        )

        is RichTextNode.Poster -> PosterItem(
            node = node,
            callback = callbacks,
            modifier = modifier
        )

        is RichTextNode.MediaGroup -> MediaRowItem(
            node = node,
            callback = callbacks,
            modifier = modifier
        )

        is RichTextNode.EntryCarousel -> EntryCarouselItem(
            node = node,
            callback = callbacks,
            modifier = modifier
        )

        is RichTextNode.HorizontalDivider -> HorizontalDivider()
    }
}

private fun contentType(node: RichTextNode): RichTextContentType {
    return when (node) {
        is RichTextNode.Paragraph -> RichTextContentType.Paragraph
        is RichTextNode.Code -> RichTextContentType.CodeBlock
        is RichTextNode.QuoteBlock -> RichTextContentType.QuoteBlock
        is RichTextNode.SpoilerBlock -> RichTextContentType.SpoilerBlock
        is RichTextNode.Poster -> RichTextContentType.Poster
        is RichTextNode.MediaGroup -> RichTextContentType.MediaGroup
        is RichTextNode.EntryCarousel -> RichTextContentType.EntryCarousel
        is RichTextNode.HorizontalDivider -> RichTextContentType.HorizontalDivider
    }
}

enum class RichTextContentType {
    Paragraph,
    CodeBlock,
    QuoteBlock,
    SpoilerBlock,
    Poster,
    MediaGroup,
    EntryCarousel,
    HorizontalDivider
}
