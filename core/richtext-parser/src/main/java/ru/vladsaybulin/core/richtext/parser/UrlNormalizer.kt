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

import java.net.URI

object UrlNormalizer {
    fun normalize(
        rawUrl: String?,
        analytics: RichTextParserAnalytics = NoOpRichTextParserAnalytics
    ): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            analytics.report(tagName = "a", reason = "empty_url")
            return null
        }

        val candidate = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
        val normalized = runCatching {
            val uri = URI(candidate)
            if (uri.scheme?.lowercase() !in setOf("http", "https")) null
            else if (uri.host.isNullOrBlank()) null
            else uri.toString()
        }.getOrNull()

        if (normalized == null) {
            analytics.report(tagName = "a", reason = "invalid_url")
        }
        return normalized
    }
}
