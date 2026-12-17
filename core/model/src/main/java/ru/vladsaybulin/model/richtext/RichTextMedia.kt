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

/**
 * Represents media content that can be rendered in RichText.
 * Supports images and videos.
 */
sealed interface RichTextMedia {
    /**
     * An image to be rendered in RichText.
     *
     * @param url URL of the image
     * @param alternativeText Alternative text for accessibility (may be null)
     * @param aspectRatio Aspect ratio of the image (width/height)
     */
    data class Image(
        val url: String,
        val alternativeText: String?,
        val aspectRatio: Float
    ) : RichTextMedia

    /**
     * A video to be rendered in RichText.
     *
     * @param url URL of the video
     * @param alternativeText Alternative text for accessibility (may be null)
     * @param aspectRatio Aspect ratio of the video (width/height)
     * @param previewUrl URL of the video preview/thumbnail
     */
    data class Video(
        val url: String,
        val alternativeText: String?,
        val aspectRatio: Float,
        val previewUrl: String
    ) : RichTextMedia
}