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

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.vladsaybulin.core.ui2.richtext.components.imageTarget
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextMedia
import ru.vladsaybulin.model.richtext.RichTextNode

class MediaRowTest {

    @Test
    fun `when media group has mixed items and image is clicked, returns only image urls`() {
        val node = mixedNode()

        assertEquals(listOf("img1", "img2", "img3"), node.imageTarget(0).imageUrls)
    }

    @Test
    fun `when media group has mixed items and image is clicked, returns mapped index`() {
        val node = mixedNode()

        assertEquals(0, node.imageTarget(0).initialIndex)
        assertEquals(1, node.imageTarget(2).initialIndex)
        assertEquals(2, node.imageTarget(3).initialIndex)
    }

    @Test
    fun `when media group contains only images, returns original index unchanged`() {
        val node = createNode(
            image("img1"),
            image("img2"),
            image("img3")
        )

        assertEquals(0, node.imageTarget(0).initialIndex)
        assertEquals(1, node.imageTarget(1).initialIndex)
        assertEquals(2, node.imageTarget(2).initialIndex)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `when source index points to video, throws IllegalArgumentException`() {
        val node = mixedNode()

        node.imageTarget(1).initialIndex
    }

    @Test(expected = IllegalArgumentException::class)
    fun `when source index is out of bounds, throws IllegalArgumentException`() {
        val node = mixedNode()

        node.imageTarget(10).initialIndex
    }

    @Test(expected = IllegalArgumentException::class)
    fun `when media group is empty, throws IllegalArgumentException`() {
        val node = createNode()

        node.imageTarget(0).initialIndex
    }

    private fun mixedNode() = createNode(
        image("img1"),
        video("vid1"),
        image("img2"),
        image("img3"),
        video("vid2"),
        video("vid3")
    )

    private fun createNode(vararg items: RichTextMedia): RichTextNode.MediaGroup = RichTextNode.MediaGroup(
        depth = 0,
        items = items.toList(),
        align = RichTextAlign.Start
    )

    private fun image(url: String): RichTextMedia.Image = RichTextMedia.Image(
        url = url,
        alternativeText = null,
        aspectRatio = 1f
    )

    private fun video(url: String): RichTextMedia.Video = RichTextMedia.Video(
        url = url,
        alternativeText = null,
        previewUrl = ""
    )
}