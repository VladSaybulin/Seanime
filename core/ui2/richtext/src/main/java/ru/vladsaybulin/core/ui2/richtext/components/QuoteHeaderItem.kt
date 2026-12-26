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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme
import ru.vladsaybulin.core.ui2.richtext.RichTextCallback
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget
import ru.vladsaybulin.core.ui2.richtext.rememberRichTextCallback
import ru.vladsaybulin.core.ui2.richtext.rememberRichTextTheme
import ru.vladsaybulin.model.common.Image
import ru.vladsaybulin.model.richtext.RichTextNode

@Composable
internal fun QuoteHeaderItem(
    node: RichTextNode.QuoteBlock,
    textStyle: TextStyle,
    callback: RichTextCallback,
    modifier: Modifier
) {
    val source = node.source ?: return
    Row(
        horizontalArrangement = Arrangement.spacedBy(QuoteSourceSpacing),
        modifier = modifier
            .clickable {
                callback.dispatch(RichTextClickTarget.User(source.userId))
            }
    ) {
        val avatar = source.userAvatar
        if (avatar != null) {
            AsyncImage(
                model = avatar.previewUrl,
                contentDescription = source.text,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
            )
        }

        Text(
            text = source.text,
            style = textStyle,
            color = SeanimeTheme.colorScheme.secondary
        )
    }
}

@Preview
@Composable
fun QuoteSourceItemPreview_WithHeader() {
    QuoteHeaderItem(
        node = RichTextNode.QuoteBlock(
            depth = 0,
            source = RichTextNode.QuoteBlock.Source(
                commentId = 123,
                userId = 456,
                text = "User Name",
                userAvatar = Image("", "")
            )
        ),
        textStyle = rememberRichTextTheme().typography.body,
        callback = rememberRichTextCallback {  },
        modifier = Modifier
    )
}


private val QuoteSourceSpacing = 8.dp