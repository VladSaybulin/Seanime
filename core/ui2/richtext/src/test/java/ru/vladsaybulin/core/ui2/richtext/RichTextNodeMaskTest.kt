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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.vladsaybulin.core.ui2.richtext.RichTextNodeMask.Companion.MAX_DEPTH

class RichTextNodeMaskTest {

    @Test
    fun `empty mask has no spacing and no containers`() {
        val mask = RichTextNodeMask.Empty

        assertFalse(mask.hasTopSpacing)
        assertFalse(mask.hasBottomSpacing)

        for (depth in 0 until MAX_DEPTH) {
            assertEquals(ContainerType.None, mask.levelAt(depth).type)
            assertEquals(ContainerPart.Middle, mask.levelAt(depth).part)
        }
    }

    @Test
    fun `container level copy updates only requested fields`() {
        val level = ContainerLevel.Empty.copy(
            newType = ContainerType.Quote,
            newPart = ContainerPart.Top
        )

        assertEquals(ContainerType.Quote, level.type)
        assertEquals(ContainerPart.Top, level.part)
        assertEquals(ContainerType.Quote, level.copy(newPart = ContainerPart.Bottom).type)
        assertEquals(ContainerPart.Bottom, level.copy(newPart = ContainerPart.Bottom).part)
        assertEquals(ContainerPart.Top, level.copy(newType = ContainerType.Spoiler).part)
    }

    @Test
    fun `container part exposes top and bottom edge flags`() {
        assertTrue(ContainerPart.Top.isTopOrSingle)
        assertFalse(ContainerPart.Top.isBottomOrSingle)

        assertTrue(ContainerPart.Bottom.isBottomOrSingle)
        assertFalse(ContainerPart.Bottom.isTopOrSingle)

        assertTrue(ContainerPart.Single.isTopOrSingle)
        assertTrue(ContainerPart.Single.isBottomOrSingle)

        assertFalse(ContainerPart.Middle.isTopOrSingle)
        assertFalse(ContainerPart.Middle.isBottomOrSingle)
    }

    @Test
    fun `spacing flags can be updated independently`() {
        var mask = RichTextNodeMask.Empty

        mask = mask.copyWithSpacing(newHasTopSpacing = true)
        assertTrue(mask.hasTopSpacing)
        assertFalse(mask.hasBottomSpacing)

        mask = mask.copyWithSpacing(newHasBottomSpacing = true)
        assertTrue(mask.hasTopSpacing)
        assertTrue(mask.hasBottomSpacing)

        mask = mask.copyWithSpacing(newHasTopSpacing = false)
        assertFalse(mask.hasTopSpacing)
        assertTrue(mask.hasBottomSpacing)
    }

    @Test
    fun `copy with level preserves spacing and other depths`() {
        val original = RichTextNodeMask.Empty
            .copyWithSpacing(newHasTopSpacing = true, newHasBottomSpacing = true)
            .copyWithLevel(
                depth = 2,
                newLevel = ContainerLevel.Empty.copy(
                    newType = ContainerType.Spoiler,
                    newPart = ContainerPart.Middle
                )
            )

        val updated = original.copyWithLevel(
            depth = 5,
            newLevel = ContainerLevel.Empty.copy(
                newType = ContainerType.Quote,
                newPart = ContainerPart.Single
            )
        )

        assertTrue(updated.hasTopSpacing)
        assertTrue(updated.hasBottomSpacing)
        assertEquals(ContainerType.Spoiler, updated.levelAt(2).type)
        assertEquals(ContainerType.Quote, updated.levelAt(5).type)
        assertEquals(ContainerPart.Single, updated.levelAt(5).part)
        assertEquals(ContainerType.None, updated.levelAt(0).type)
    }

    @Test
    fun `top supported depth can be packed and unpacked`() {
        val level = ContainerLevel.Empty.copy(
            newType = ContainerType.Spoiler,
            newPart = ContainerPart.Bottom
        )
        val mask = RichTextNodeMask.Empty.copyWithLevel(depth = MAX_DEPTH - 1, newLevel = level)

        assertEquals(ContainerType.Spoiler, mask.levelAt(MAX_DEPTH - 1).type)
        assertEquals(ContainerPart.Bottom, mask.levelAt(MAX_DEPTH - 1).part)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative depth is rejected`() {
        RichTextNodeMask.Empty.levelAt(-1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `depth equal to max depth is rejected`() {
        RichTextNodeMask.Empty.copyWithLevel(
            depth = MAX_DEPTH,
            newLevel = ContainerLevel.Empty
        )
    }

    @Test
    fun `enum values decode from their bits`() {
        for (type in ContainerType.entries) {
            assertEquals(type, ContainerType.fromBits(type.bits))
        }
        for (part in ContainerPart.entries) {
            assertEquals(part, ContainerPart.fromBits(part.bits))
        }
    }

    @Test
    fun `pack and unpack all depths without bit collision`() {
        var mask = RichTextNodeMask(0)

        // Fill every depth with different combinations.
        for (depth in 0 until MAX_DEPTH) {
            val type = if (depth % 2 == 0) ContainerType.Spoiler else ContainerType.Quote
            val part = ContainerPart.entries[depth % ContainerPart.entries.size]

            val level = ContainerLevel(0).copy(newType = type, newPart = part)
            mask = mask.copyWithLevel(depth = depth, newLevel = level)
        }

        mask = mask.copyWithSpacing(newHasTopSpacing = true, newHasBottomSpacing = false)

        // Check spacing.
        assertTrue(mask.hasTopSpacing)
        assertFalse(mask.hasBottomSpacing)

        // Check that no level overwrites a neighboring level.
        for (depth in 0 until MAX_DEPTH) {
            val expectedType = if (depth % 2 == 0) ContainerType.Spoiler else ContainerType.Quote
            val expectedPart = ContainerPart.entries[depth % ContainerPart.entries.size]

            val actual = mask.levelAt(depth)
            assertEquals("Type mismatch at depth=$depth", expectedType, actual.type)
            assertEquals("Part mismatch at depth=$depth", expectedPart, actual.part)
        }
    }

    @Test
    fun `updating spacing does not corrupt levels and vice versa`() {
        val level0 = ContainerLevel(0).copy(newType = ContainerType.Spoiler, newPart = ContainerPart.Single)
        var mask = RichTextNodeMask(0)
            .copyWithLevel(depth = 0, newLevel = level0)
            .copyWithSpacing(newHasTopSpacing = true, newHasBottomSpacing = true)

        // Reset spacing.
        mask = mask.copyWithSpacing(newHasTopSpacing = false, newHasBottomSpacing = false)

        assertFalse(mask.hasTopSpacing)
        assertFalse(mask.hasBottomSpacing)
        assertEquals(ContainerType.Spoiler, mask.levelAt(0).type)
        assertEquals(ContainerPart.Single, mask.levelAt(0).part)
    }
}