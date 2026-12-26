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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme
import ru.vladsaybulin.core.ui2.entry.EntryCarousel
import ru.vladsaybulin.core.ui2.entry.EntryCarouselItem
import ru.vladsaybulin.core.ui2.richtext.RichTextCallback
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.richtext.RichTextNode

@Composable
internal fun EntryCarouselItem(
    node: RichTextNode.EntryCarousel,
    callback: RichTextCallback,
    modifier: Modifier
) {
    EntryCarousel(modifier = modifier) {
        items(items = node.entries) { entry ->
            EntryItem(
                entry = entry,
                callback = callback
            )
        }
    }
}

@Composable
internal fun EntryItem(
    entry: RichTextNode.EntryCarousel.EntryWithMisc,
    callback: RichTextCallback,
) {
    EntryCarouselItem(
        entry = entry,
        modifier = Modifier.width(EntryWidth),
        onClick = {
            val target = when (entry.entryType) {
                Entry.Type.Title -> RichTextClickTarget.Title(requireNotNull(entry.titleType), entry.id)
                Entry.Type.Person -> RichTextClickTarget.Person(entry.id)
                Entry.Type.Character -> RichTextClickTarget.Character(entry.id)
            }
            callback.dispatch(target)
        },
        additionalContent = {
            ProvideTextStyle(SeanimeTheme.typography.bodySmall) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    entry.firstInfo?.let { firstInfo ->
                        Text(firstInfo)
                    }

                    entry.secondInfo?.let { secondInfo ->
                        Text(secondInfo)
                    }
                }
            }
        }
    )
}

private val EntryWidth = 96.dp