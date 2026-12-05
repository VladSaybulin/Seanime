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

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.Composable
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextNode

@Stable
class RichTextState(
    val richText: RichText,
    initiallyExpandedSpoilers: Set<Int> = emptySet(),
) {
    private val expandedSpoilers = mutableStateSetOf<Int>().apply {
        addAll(initiallyExpandedSpoilers)
    }
    private val mutableVisibleSourceIndices = mutableStateListOf<Int>()
    private val mutableBlockMasksBySourceIndex = mutableStateMapOf<Int, RichTextBlockMask>()

    val expandedSpoilerIndices: Set<Int>
        get() = expandedSpoilers

    val visibleSourceIndices: List<Int>
        get() = mutableVisibleSourceIndices

    init {
        rebuildVisibleStructure()
    }

    fun isSpoilerExpanded(sourceIndex: Int): Boolean = sourceIndex in expandedSpoilers

    fun blockMaskFor(sourceIndex: Int): RichTextBlockMask =
        mutableBlockMasksBySourceIndex[sourceIndex] ?: RichTextBlockMask.Empty

    fun toggleSpoiler(sourceIndex: Int) {
        if (sourceIndex !in richText.nodes.indices) return
        if (richText.nodes[sourceIndex] !is RichTextNode.SpoilerBlock) return
        if (sourceIndex in expandedSpoilers) {
            collapseSpoiler(sourceIndex)
        } else {
            expandSpoiler(sourceIndex)
        }
    }

    private fun expandSpoiler(sourceIndex: Int) {
        if (!expandedSpoilers.add(sourceIndex)) return

        val spoilerVisibleIndex = mutableVisibleSourceIndices.indexOf(sourceIndex)
        if (spoilerVisibleIndex == -1) return

        val descendants = collectVisibleDescendantSourceIndices(sourceIndex)
        if (descendants.isNotEmpty()) {
            val insertionIndex = spoilerVisibleIndex + 1
            descendants.forEachIndexed { offset, childSourceIndex ->
                mutableVisibleSourceIndices.add(insertionIndex + offset, childSourceIndex)
            }
        }
        refreshVisibleMasks()
    }

    private fun collapseSpoiler(sourceIndex: Int) {
        if (!expandedSpoilers.remove(sourceIndex)) return

        val spoilerVisibleIndex = mutableVisibleSourceIndices.indexOf(sourceIndex)
        if (spoilerVisibleIndex == -1) return

        val spoilerDepth = richText.nodes[sourceIndex].depth
        var removeEndExclusive = spoilerVisibleIndex + 1
        while (removeEndExclusive < mutableVisibleSourceIndices.size) {
            val nextSourceIndex = mutableVisibleSourceIndices[removeEndExclusive]
            val nextDepth = richText.nodes[nextSourceIndex].depth
            if (nextDepth <= spoilerDepth) break
            removeEndExclusive++
        }
        if (removeEndExclusive > spoilerVisibleIndex + 1) {
            mutableVisibleSourceIndices.removeRange(spoilerVisibleIndex + 1, removeEndExclusive)
        }
        refreshVisibleMasks()
    }

    fun collapseAllSpoilers() {
        if (expandedSpoilers.isEmpty()) return
        expandedSpoilers.clear()
        rebuildVisibleStructure()
    }

    private fun collectVisibleDescendantSourceIndices(parentSourceIndex: Int): List<Int> {
        val nodes = richText.nodes
        val parentDepth = nodes[parentSourceIndex].depth
        val visibleDescendants = mutableListOf<Int>()
        var hiddenBySpoilerDepth: Int? = null

        for (sourceIndex in (parentSourceIndex + 1) until nodes.size) {
            val node = nodes[sourceIndex]
            if (node.depth <= parentDepth) break

            val hiddenDepth = hiddenBySpoilerDepth
            if (hiddenDepth != null) {
                if (node.depth > hiddenDepth) continue
                hiddenBySpoilerDepth = null
            }

            visibleDescendants += sourceIndex
            if (node is RichTextNode.SpoilerBlock && sourceIndex !in expandedSpoilerIndices) {
                hiddenBySpoilerDepth = node.depth
            }
        }

        return visibleDescendants
    }

    private fun rebuildVisibleStructure() {
        val visibleSourceIndices = buildVisibleSourceIndices(
            nodes = richText.nodes,
            expandedSpoilerIndices = expandedSpoilers
        )
        mutableVisibleSourceIndices.clear()
        mutableVisibleSourceIndices.addAll(visibleSourceIndices)
        refreshVisibleMasks()
    }

    private fun refreshVisibleMasks() {
        val visibleSourceIndices = mutableVisibleSourceIndices.toList()
        val packedMasks = computePackedMasks(
            richText = richText,
            visibleSourceIndices = visibleSourceIndices,
            expandedSpoilerIndices = expandedSpoilerIndices
        )

        val visibleSet = visibleSourceIndices.toSet()
        mutableBlockMasksBySourceIndex.keys
            .filterNot { it in visibleSet }
            .forEach { mutableBlockMasksBySourceIndex.remove(it) }

        visibleSourceIndices.forEachIndexed { visibleIndex, sourceIndex ->
            val packedMask = packedMasks[visibleIndex]
            val newMask = RichTextBlockMask(packedMask)
            val oldMask = mutableBlockMasksBySourceIndex[sourceIndex]
            if (oldMask != newMask) {
                mutableBlockMasksBySourceIndex[sourceIndex] = newMask
            }
        }
    }

    companion object {
        fun saver(richText: RichText): Saver<RichTextState, Any> = listSaver(
            save = { state -> state.expandedSpoilerIndices.toList() },
            restore = { restored -> RichTextState(richText = richText, initiallyExpandedSpoilers = restored.toSet()) }
        )
    }
}

@Composable
fun rememberRichTextState(
    richText: RichText,
    initiallyExpandedSpoilers: Set<Int> = emptySet()
): RichTextState = rememberSaveable(
    richText,
    saver = RichTextState.saver(richText)
) {
    RichTextState(
        richText = richText,
        initiallyExpandedSpoilers = initiallyExpandedSpoilers
    )
}

private fun computePackedMasks(
    richText: RichText,
    visibleSourceIndices: List<Int>,
    expandedSpoilerIndices: Set<Int>
): IntArray {
    richText.nodes.forEachIndexed { index, node ->
        require(node.depth in 0 until RichTextBlockMask.MAX_DEPTH) {
            "Node depth must be in [0, ${RichTextBlockMask.MAX_DEPTH - 1}], index=$index, depth=${node.depth}"
        }
    }
    val packedMasks = IntArray(visibleSourceIndices.size)

    visibleSourceIndices.forEachIndexed { visibleIndex, sourceIndex ->
        when (val node = richText.nodes[sourceIndex]) {
            is RichTextNode.QuoteBlock -> {
                val endVisibleIndex = findBlockEndVisibleIndex(
                    visibleSourceIndices = visibleSourceIndices,
                    startVisibleIndex = visibleIndex,
                    blockDepth = node.depth,
                    nodes = richText.nodes
                )
                applyBlockInterval(
                    packedMasks = packedMasks,
                    fromVisibleIndex = visibleIndex,
                    toVisibleIndex = endVisibleIndex,
                    blockDepth = node.depth,
                    blockType = RichTextBlockMask.BlockType.Quote
                )
            }

            is RichTextNode.SpoilerBlock -> {
                if (sourceIndex !in expandedSpoilerIndices) return@forEachIndexed
                val endVisibleIndex = findBlockEndVisibleIndex(
                    visibleSourceIndices = visibleSourceIndices,
                    startVisibleIndex = visibleIndex,
                    blockDepth = node.depth,
                    nodes = richText.nodes,
                )
                if (visibleIndex <= endVisibleIndex) {
                    applyBlockInterval(
                        packedMasks = packedMasks,
                        fromVisibleIndex = visibleIndex + 1,
                        toVisibleIndex = endVisibleIndex,
                        blockDepth = node.depth,
                        blockType = RichTextBlockMask.BlockType.Spoiler
                    )
                }
            }

            else -> Unit
        }
    }
    return packedMasks
}

private fun buildVisibleSourceIndices(
    nodes: List<RichTextNode>,
    expandedSpoilerIndices: Set<Int>
): List<Int> {
    val visibleSourceIndices = mutableListOf<Int>()
    var hiddenBySpoilerDepth: Int? = null

    nodes.forEachIndexed { sourceIndex, node ->
        val hiddenDepth = hiddenBySpoilerDepth
        if (hiddenDepth != null) {
            if (node.depth > hiddenDepth) return@forEachIndexed
            hiddenBySpoilerDepth = null
        }

        visibleSourceIndices += sourceIndex

        if (node is RichTextNode.SpoilerBlock && sourceIndex !in expandedSpoilerIndices) {
            hiddenBySpoilerDepth = node.depth
        }
    }

    return visibleSourceIndices
}

private fun findBlockEndVisibleIndex(
    visibleSourceIndices: List<Int>,
    startVisibleIndex: Int,
    blockDepth: Int,
    nodes: List<RichTextNode>
): Int {
    var endVisibleIndex = startVisibleIndex
    for (currentVisibleIndex in (startVisibleIndex + 1) until visibleSourceIndices.size) {
        val currentNodeDepth = nodes[visibleSourceIndices[currentVisibleIndex]].depth
        if (currentNodeDepth <= blockDepth) break
        endVisibleIndex = currentVisibleIndex
    }
    return endVisibleIndex
}

private fun applyBlockInterval(
    packedMasks: IntArray,
    fromVisibleIndex: Int,
    toVisibleIndex: Int,
    blockDepth: Int,
    blockType: RichTextBlockMask.BlockType
) {
    for (visibleIndex in fromVisibleIndex..toVisibleIndex) {
        val updatedMask = RichTextBlockMask(packedMasks[visibleIndex]).withCell(
            depth = blockDepth,
            type = blockType,
            isFirst = visibleIndex == fromVisibleIndex,
            isLast = visibleIndex == toVisibleIndex
        )
        packedMasks[visibleIndex] = updatedMask.packed
    }
}
