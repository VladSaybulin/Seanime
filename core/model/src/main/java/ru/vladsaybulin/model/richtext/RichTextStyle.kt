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

/** Inline text styles for [RichTextNode.Paragraph]. */
sealed interface RichTextStyle {
    data object Bold : RichTextStyle
    data object Italic : RichTextStyle
    data object Strikethrough : RichTextStyle
    data object Underline : RichTextStyle

    /** Inline code style */
    data object Code : RichTextStyle

    /** Header level from 1 to 5 */
    data class Header(val level: Int) : RichTextStyle {
        init {
            require(level in 1..5) { "Header level must be between 1 and 5" }
        }
    }

    /**
     * Text size from source data.
     *
     * The original baseline value is `13.0f`; UI should rescale it automatically
     * according to the app theme.
     */
    data class Size(val size: Float) : RichTextStyle

    /** Text color in RGB format (`0xRRGGBB`). */
    data class Color(val rgb: Long) : RichTextStyle
}