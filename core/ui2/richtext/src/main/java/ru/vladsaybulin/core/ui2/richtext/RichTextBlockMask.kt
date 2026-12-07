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

@Immutable
@JvmInline
value class RichTextBlockMask(internal val packed: Int) {

    init {
        for (depth in 0 until MAX_DEPTH) {
            val typeBits = (packed shr (depth * CELL_BITS)) and TYPE_MASK
            require(typeBits != RESERVED_TYPE_BITS) {
                "Block type 0b11 is reserved at depth=$depth"
            }
        }
    }

    fun cellAt(depth: Int): BlockCell {
        require(depth in 0 until MAX_DEPTH) { "Depth must be in [0, ${MAX_DEPTH - 1}]" }
        val cell = (packed shr (depth * CELL_BITS)) and CELL_MASK
        val typeBits = cell and TYPE_MASK
        val type = BlockType.fromBits(typeBits)
        return BlockCell(
            type = type,
            isFirst = (cell and FIRST_FLAG_MASK) != 0,
            isLast = (cell and LAST_FLAG_MASK) != 0
        )
    }

    fun withCell(
        depth: Int,
        type: BlockType,
        isFirst: Boolean = false,
        isLast: Boolean = false
    ): RichTextBlockMask {
        require(depth in 0 until MAX_DEPTH) { "Depth must be in [0, ${MAX_DEPTH - 1}]" }
        val shift = depth * CELL_BITS
        val cleared = packed and (CELL_MASK shl shift).inv()
        var cell = type.bits
        if (isFirst) cell = cell or FIRST_FLAG_MASK
        if (isLast) cell = cell or LAST_FLAG_MASK
        return RichTextBlockMask(cleared or (cell shl shift))
    }

    val activeLevelCount: Int
        get() {
            var result = 0
            for (depth in 0 until MAX_DEPTH) {
                if (cellAt(depth).type != BlockType.None) result++
            }
            return result
        }

    val countFirst: Int
        get() {
            var count = 0
            for (depth in 0 until MAX_DEPTH) {
                if (cellAt(depth).isFirst) {
                    count++
                }
            }
            return count
        }

    val countLast: Int
        get() {
            var count = 0
            for (depth in 0 until MAX_DEPTH) {
                if (cellAt(depth).isLast) {
                    count++
                }
            }
            return count
        }

    val hasAnyFirst: Boolean
        get() {
            for (depth in 0 until MAX_DEPTH) {
                if (cellAt(depth).isFirst) return true
            }
            return false
        }

    val hasAnyLast: Boolean
        get() {
            for (depth in 0 until MAX_DEPTH) {
                if (cellAt(depth).isLast) return true
            }
            return false
        }

    enum class BlockType(val bits: Int) {
        None(0b00),
        Quote(0b01),
        Spoiler(0b10);

        companion object {
            fun fromBits(bits: Int): BlockType = when (bits) {
                None.bits -> None
                Quote.bits -> Quote
                Spoiler.bits -> Spoiler
                else -> error("Unsupported block type bits=$bits")
            }
        }
    }

    data class BlockCell(
        val type: BlockType,
        val isFirst: Boolean,
        val isLast: Boolean
    )

    companion object {
        const val MAX_DEPTH: Int = 8
        val Empty: RichTextBlockMask = RichTextBlockMask(0)

        private const val CELL_BITS = 4
        private const val CELL_MASK = 0b1111
        private const val TYPE_MASK = 0b0011
        private const val RESERVED_TYPE_BITS = 0b0011
        private const val FIRST_FLAG_MASK = 0b0100
        private const val LAST_FLAG_MASK = 0b1000
    }
}
