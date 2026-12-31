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

import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.title.TitleType

/** Inline links for [RichTextNode.Paragraph]. */
sealed interface RichTextLink {
    /** External URL. */
    data class Url(val url: String) : RichTextLink

    /** Link to a user profile by user id. */
    data class User(val id: Long) : RichTextLink

    /** Internal link to a Seanime entry. */
    data class SeanimeEntry(
        val entryType: Entry.Type,
        val titleType: TitleType?,
        val id: Long
    ) : RichTextLink {
        init {
            require(entryType != Entry.Type.Title || titleType != null) {
                "titleType must be provided for Title entry type"
            }
        }
    }

    /** Link to comment */
    data class Comment(
        val commentId: Long,
        val userId: Long,
        val text: String // usually user nickname
    ) : RichTextLink
}