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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.LinkInteractionListener
import ru.vladsaybulin.model.title.TitleType

/**
 * A typed destination activated from rich-text content.
 */
sealed interface RichTextClickTarget {
    /** A title with the type required by title navigation. */
    data class Title(val type: TitleType, val id: Long) : RichTextClickTarget

    /** A character profile. */
    data class Character(val id: Long) : RichTextClickTarget

    /** A person profile. */
    data class Person(val id: Long) : RichTextClickTarget

    /** An application user profile. */
    data class User(val id: Long) : RichTextClickTarget

    data class Comment(val id: Long) : RichTextClickTarget

    data class Image(val imageUrls: List<String>, val initialIndex: Int) : RichTextClickTarget

    data class Video(val url: String) : RichTextClickTarget
}

/**
 * Dispatches interactions originating from rich-text links and interactive nodes.
 */
data class RichTextCallback(
    val onClick: (RichTextClickTarget) -> Unit
) {
    internal fun dispatch(target: RichTextClickTarget) {
        onClick(target)
    }

    internal fun linkListener(target: RichTextClickTarget) = LinkInteractionListener {
        dispatch(target)
    }
}

/**
 * Remembers a [RichTextCallback] instance for [onClick].
 *
 * The callback object is recreated only when the supplied lambda reference changes.
 */
@Composable
fun rememberRichTextCallback(
    onClick: (RichTextClickTarget) -> Unit
): RichTextCallback = remember(onClick) {
    RichTextCallback(onClick)
}
