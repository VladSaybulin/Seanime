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

import androidx.compose.runtime.Immutable

/**
 * Encodes a container kind into two bits inside a [ContainerLevel].
 */
enum class ContainerType(val bits: Int) {
    None(0b00),
    Quote(0b01),
    Spoiler(0b10);

    companion object {
        /**
         * Decodes a [ContainerType] from its 2-bit representation.
         */
        fun fromBits(bits: Int): ContainerType = when (bits) {
            None.bits -> None
            Quote.bits -> Quote
            Spoiler.bits -> Spoiler
            else -> error("Unsupported block type bits=$bits")
        }
    }
}

/**
 * Encodes the visual segment position of a node within a container:
 * top, middle, bottom, or a single-line container.
 */
enum class ContainerPart(val bits: Int) {
    Top(0b01),
    Middle(0b00),
    Bottom(0b10),
    Single(0b11);

    /** return true if is top or single */
    val isTopOrSingle: Boolean get() = (bits and Top.bits) != 0

    /** return true if is bottom or single */
    val isBottomOrSingle: Boolean get() = (bits and Bottom.bits) != 0

    companion object {
        /**
         * Decodes a [ContainerPart] from its 2-bit representation.
         */
        fun fromBits(bits: Int): ContainerPart = when (bits) {
            Top.bits -> Top
            Middle.bits -> Middle
            Bottom.bits -> Bottom
            Single.bits -> Single
            else -> error("Unsupported container part bits=$bits")
        }
    }
}

/**
 * Packed representation of one container level for a node.
 *
 * Layout (4 bits total):
 * - bits 1..2: [ContainerType]
 * - bits 3..4: [ContainerPart]
 */
@Immutable
@JvmInline
value class ContainerLevel internal constructor(val packed: Int) {
    /**
     * Container type extracted from the lower two bits.
     */
    val type: ContainerType
        get() = ContainerType.fromBits(packed and CONTAINER_TYPE_MASK)

    /**
     * Container segment part extracted from the upper two bits.
     */
    val part: ContainerPart
        get() = ContainerPart.fromBits((packed shr CONTAINER_TYPE_BITS) and CONTAINER_PART_MASK)

    /**
     * Returns a copy with updated [ContainerType] and/or [ContainerPart].
     */
    fun copy(
        newType: ContainerType = type,
        newPart: ContainerPart = part
    ): ContainerLevel {
        val newPacked = (newPart.bits shl CONTAINER_TYPE_BITS) or newType.bits
        return ContainerLevel(newPacked)
    }

    override fun toString(): String {
        return "ContainerLevel(type=$type, part=$part)"
    }

    companion object {
        /**
         * Empty level value with no container and middle part.
         */
        val Empty = ContainerLevel(0)

        private const val CONTAINER_TYPE_BITS = 2
        private const val CONTAINER_PART_BITS = 2
        internal const val CONTAINER_LEVEL_BITS = CONTAINER_TYPE_BITS + CONTAINER_PART_BITS

        private const val CONTAINER_TYPE_MASK = (1 shl CONTAINER_TYPE_BITS) - 1 // 0b11
        private const val CONTAINER_PART_MASK = (1 shl CONTAINER_PART_BITS) - 1 // 0b11
    }
}

/**
 * Packed mask attached to each rich-text node to support spacing and nested container rendering.
 *
 * Layout:
 * - bits 1..2: inter-node spacing flags (top/bottom)
 * - bits 3..6: container level at depth 0
 * - bits 7..10: container level at depth 1
 * - ...
 *
 * Maximum supported nesting depth is [MAX_DEPTH] (0-based).
 */
@Immutable
@JvmInline
value class RichTextNodeMask internal constructor(val packed: Int) {

    /**
     * `true` when the node requires additional spacing above it.
     */
    val hasTopSpacing: Boolean
        get() = unpackSpacing() and TOP_SPACE_MASK != 0

    /**
     * `true` when the node requires additional spacing below it.
     */
    val hasBottomSpacing: Boolean
        get() = unpackSpacing() and BOTTOM_SPACE_MASK != 0

    /**
     * Returns container metadata at [depth].
     *
     * @throws IllegalArgumentException if [depth] is outside `0 until MAX_DEPTH`.
     */
    fun levelAt(depth: Int): ContainerLevel {
        require(depth in 0 until MAX_DEPTH)
        return ContainerLevel(unpackLevelBits(depth))
    }

    /**
     * Returns a copy with updated top/bottom spacing flags.
     */
    fun copyWithSpacing(
        newHasTopSpacing: Boolean = hasTopSpacing,
        newHasBottomSpacing: Boolean = hasBottomSpacing
    ): RichTextNodeMask {
        var spacingBits = 0
        if (newHasTopSpacing) spacingBits = spacingBits or TOP_SPACE_MASK
        if (newHasBottomSpacing) spacingBits = spacingBits or BOTTOM_SPACE_MASK

        return RichTextNodeMask(packSpacing(spacingBits))
    }

    /**
     * Returns a copy with an updated container [newLevel] at [depth].
     *
     * @throws IllegalArgumentException if [depth] is outside `0 until MAX_DEPTH`.
     */
    fun copyWithLevel(
        depth: Int,
        newLevel: ContainerLevel = levelAt(depth)
    ): RichTextNodeMask {
        require(depth in 0 until MAX_DEPTH)
        return RichTextNodeMask(packLevel(depth, newLevel.packed))
    }

    private fun unpackLevelBits(depth: Int): Int {
        val shift = depth * CONTAINER_LEVEL_BITS + SPACING_BITS
        return (packed shr shift) and CONTAINER_LEVEL_MASK
    }

    private fun unpackSpacing(): Int {
        return packed and SPACING_MASK
    }

    private fun packLevel(depth: Int, levelBits: Int): Int {
        val shift = depth * CONTAINER_LEVEL_BITS + SPACING_BITS
        val cleared = packed and (CONTAINER_LEVEL_MASK shl shift).inv()
        val finalLevelBit = levelBits and CONTAINER_LEVEL_MASK
        return cleared or (finalLevelBit shl shift)
    }

    private fun packSpacing(spacingBits: Int): Int {
        val cleared = packed and SPACING_MASK.inv()
        return cleared or (spacingBits and SPACING_MASK)
    }

    override fun toString(): String {
        return buildString {
            append("RichTextNodeMask(")
            append("hasTopSpacing=$hasTopSpacing, ")
            append("hasBottomSpacing=$hasBottomSpacing, ")
            append("levels=[")
            var drop = true
            for (d in MAX_DEPTH - 1 downTo 0) {
                val level = levelAt(d)

                if (drop && level.type == ContainerType.None) continue

                if (!drop) append(", ")
                append(level)

                drop = false
            }
            append("])")
        }
    }

    companion object {
        /**
         * Empty mask value with no spacing and no container levels.
         */
        val Empty = RichTextNodeMask(0)

        internal const val MAX_DEPTH = 7

        private const val SPACING_BITS = 2
        private const val CONTAINER_LEVEL_BITS = ContainerLevel.CONTAINER_LEVEL_BITS

        private const val TOP_SPACE_MASK = 0b01
        private const val BOTTOM_SPACE_MASK = 0b10

        private const val CONTAINER_LEVEL_MASK = (1 shl CONTAINER_LEVEL_BITS) - 1 // 0b1111
        private const val SPACING_MASK = (1 shl SPACING_BITS) - 1 // 0b11
    }
}
