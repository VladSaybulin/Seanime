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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import coil.compose.AsyncImage
import ru.vladsaybulin.core.designsystem.icons.SeanimeIcons
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme
import ru.vladsaybulin.core.ui2.richtext.RichTextCallback
import ru.vladsaybulin.core.ui2.richtext.RichTextClickTarget
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextMedia
import ru.vladsaybulin.model.richtext.RichTextNode

@Composable
internal fun MediaRowItem(
    modifier: Modifier,
    node: RichTextNode.MediaGroup,
    callback: RichTextCallback
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(
            space = MediaSpacing,
            alignment = node.align.asHorizontalAlignment()
        )
    ) {
        items(node.items.size) { idx ->
            val media = node.items[idx]
            MediaItem(
                modifier = Modifier,
                media = media,
                onClick = {
                    val target = when (media) {
                        is RichTextMedia.Image -> node.imageTarget(idx)
                        is RichTextMedia.Video -> RichTextClickTarget.Video(media.url)
                    }
                    callback.dispatch(target)
                }
            )
        }
    }
}

@Composable
internal fun PosterItem(
    modifier: Modifier,
    node: RichTextNode.Poster,
    callback: RichTextCallback
) {
    ImageItem(
        url = node.image.url,
        contentDescription = node.image.alternativeText,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(node.image.safeAspectRatio)
            .clickable {
                val target = RichTextClickTarget.Image(listOf(node.image.url), 0)
                callback.dispatch(target)
            }
    )
}

@Composable
internal fun MediaItem(
    media: RichTextMedia,
    onClick: () -> Unit,
    modifier: Modifier
) {
    when (media) {
        is RichTextMedia.Image -> ImageItem(
            modifier = modifier
                .height(MediaHeight)
                .aspectRatio(media.safeAspectRatio)
                .clickable(onClick = onClick),
            url = media.url,
            contentDescription = media.alternativeText,
        )

        is RichTextMedia.Video -> VideoItem(
            modifier = modifier
                .height(MediaHeight)
                .aspectRatio(VideoAspectRatio)
                .clickable(onClick = onClick),
            previewUrl = media.previewUrl,
            contentDescription = media.alternativeText
        )
    }
}

private val RichTextMedia.Image.safeAspectRatio
    get() = aspectRatio.coerceIn(MinImageAspectRatio, MaxImageAspectRatio)

@Composable
internal fun VideoItem(
    modifier: Modifier,
    previewUrl: String,
    contentDescription: String?
) {
    Box(modifier) {
        ImageItem(
            modifier = Modifier.fillMaxSize(),
            url = previewUrl,
            contentDescription = contentDescription,
        )

        PlayIcon(modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
internal fun ImageItem(
    modifier: Modifier,
    url: String,
    contentDescription: String?,
) {
    AsyncImage(
        model = url,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        alignment = Alignment.Center
    )
}

@Composable
private fun PlayIcon(modifier: Modifier) {
    Icon(
        imageVector = SeanimeIcons.PlayArrow,
        contentDescription = null,
        tint = SeanimeTheme.colorScheme.onSurface,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(SeanimeTheme.colorScheme.surface.copy(alpha = .5f))
            .padding(12.dp)
    )
}

internal fun RichTextNode.MediaGroup.imageTarget(sourceInitialIndex: Int): RichTextClickTarget.Image {
    val result = mutableListOf<String>()
    var finalIndex = -1
    items.fastForEachIndexed { idx, media ->
        if (media is RichTextMedia.Image) {
            result.add(media.url)

            if (idx == sourceInitialIndex) {
                finalIndex = result.lastIndex
            }
        }
    }

    if (finalIndex == -1) {
        throw IllegalArgumentException("MediaGroup source index $sourceInitialIndex is not an image")
    }

    return RichTextClickTarget.Image(imageUrls = result, initialIndex = finalIndex)
}

@Preview
@Composable
fun MediaItemPreview_Video() {
    MediaItem(
        media = RichTextMedia.Video(url = "", alternativeText = null, previewUrl = ""),
        onClick = {},
        modifier = Modifier
    )
}

@Preview
@Composable
fun MediaItemPreview_Image() {
    MediaItem(
        media = RichTextMedia.Image(url = "", alternativeText = null, aspectRatio = 3 / 4f),
        onClick = {},
        modifier = Modifier
    )
}

@Preview
@Composable
fun MediaRowPreview() {
    val media = listOf(
        RichTextMedia.Video(url = "", alternativeText = null, previewUrl = ""),
        RichTextMedia.Image(url = "", alternativeText = null, aspectRatio = 3 / 4f),
        RichTextMedia.Image(url = "", alternativeText = null, aspectRatio = 16 / 9f)
    )

    MediaRowItem(
        modifier = Modifier.fillMaxWidth(),
        node = RichTextNode.MediaGroup(depth = 0, items = media, align = RichTextAlign.Start),
        callback = RichTextCallback { }
    )
}

private val MediaSpacing = 4.dp
private val MediaHeight = 96.dp
private const val VideoAspectRatio = 16 / 9f
private const val MinImageAspectRatio = 0.5f
private const val MaxImageAspectRatio = 2f