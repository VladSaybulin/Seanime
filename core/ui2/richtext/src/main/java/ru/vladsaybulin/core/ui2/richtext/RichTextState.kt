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
import ru.vladsaybulin.core.ui2.richtext.RichTextNodeMask.Companion.MAX_DEPTH
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextNode

/**
 * Observable state for rendering a [RichText].
 *
 * The state tracks expanded spoiler source indices, visible nodes, and container masks.
 * Source indices always refer to positions in `richText.nodes`, including nodes hidden by
 * collapsed spoilers.
 *
 * @param richText Rich text content displayed by this state.
 * @param initiallyExpandedSpoilers Source indices of spoilers that are expanded initially.
 */
@Stable
class RichTextState(
    val richText: RichText,
    initiallyExpandedSpoilers: Set<Int> = emptySet(),
) {
    private val expandedSpoilers = mutableStateSetOf<Int>().apply {
        addAll(initiallyExpandedSpoilers)
    }
    private val _visibleSourceIndices = mutableStateListOf<Int>()
    private val mutableBlockMasksBySourceIndex = mutableStateMapOf<Int, RichTextNodeMask>()

    /** Source indices of spoilers that are currently expanded. */
    val expandedSpoilerIndices: Set<Int>
        get() = expandedSpoilers

    /** Source indices of nodes that are currently visible. */
    val visibleSourceIndices: List<Int>
        get() = _visibleSourceIndices

    init {
        recalculateState(
            sourceNodes = richText.nodes,
            expandedSpoilers = expandedSpoilers
        )
    }

    /** Returns whether the spoiler at [sourceIndex] is expanded. */
    fun isSpoilerExpanded(sourceIndex: Int): Boolean {
        val node = richText.nodes.getOrNull(sourceIndex) ?: return false
        return node is RichTextNode.SpoilerBlock && sourceIndex in expandedSpoilers
    }

    /**
     * Returns the container and spacing mask for [sourceIndex].
     *
     * Hidden nodes and unknown source indices have [RichTextNodeMask.Empty].
     */
    fun blockMaskFor(sourceIndex: Int): RichTextNodeMask =
        mutableBlockMasksBySourceIndex[sourceIndex] ?: RichTextNodeMask.Empty

    /**
     * Toggles the spoiler at [sourceIndex].
     *
     * Invalid indices and non-spoiler nodes are ignored.
     */
    fun toggleSpoiler(sourceIndex: Int) {
        val node = richText.nodes.getOrNull(sourceIndex) ?: return
        if (node !is RichTextNode.SpoilerBlock) return

        if (sourceIndex in expandedSpoilerIndices) {
            expandedSpoilers.remove(sourceIndex)
        } else {
            expandedSpoilers.add(sourceIndex)
        }

        recalculateState(
            sourceNodes = richText.nodes,
            expandedSpoilers = expandedSpoilers
        )
    }

    /** Collapses every spoiler in [richText]. */
    fun collapseAllSpoilers() {
        expandedSpoilers.clear()

        recalculateState(
            sourceNodes = richText.nodes,
            expandedSpoilers = expandedSpoilers
        )
    }

    private fun recalculateState(
        sourceNodes: List<RichTextNode>,
        expandedSpoilers: Set<Int>
    ) {
        val contexts = ArrayList<RowContext>(sourceNodes.size)

        // Stack of active parent containers. Each array index represents a depth.
        val activeTypes = Array(MAX_DEPTH) { ContainerType.None }
        val activeIds = IntArray(MAX_DEPTH) { -1 }
        var nextContainerId = 1

        // Depth of the collapsed spoiler. Int.MAX_VALUE means no spoiler is collapsed.
        var collapsedAtDepth = Int.MAX_VALUE

        for (i in sourceNodes.indices) {
            val node = sourceNodes[i]
            val d = node.depth
            require(d in 0 until MAX_DEPTH) {
                "Node depth must be in [0, ${MAX_DEPTH - 1}], index=$i, depth=$d"
            }

            // Check whether traversal has left the collapsed spoiler.
            if (d <= collapsedAtDepth) {
                collapsedAtDepth = Int.MAX_VALUE
            } else {
                // This node is still inside a collapsed spoiler, so skip it.
                continue
            }

            // Close containers at or deeper than the current node depth.
            for (depth in d until MAX_DEPTH) {
                activeTypes[depth] = ContainerType.None
                activeIds[depth] = -1
            }

            if (node is RichTextNode.QuoteBlock && node.source == null) {
                // This node will not be displayed, as it contains neither an author nor a link to the original comment;
                // however, it must still indicate that a new container begins with the following node.
                activeTypes[d] = ContainerType.Quote
                activeIds[d] = nextContainerId++

                continue
            }

            val ctx = RowContext(sourceIndex = i, node = node)

            // Copy parent containers from depth 0 until d - 1.
            for (parentDepth in 0 until d) {
                ctx.levels[parentDepth] = activeTypes[parentDepth]
                ctx.containerIds[parentDepth] = activeIds[parentDepth]
            }

            // Process the node at its own depth.
            when (node) {
                is RichTextNode.QuoteBlock -> {
                    ctx.levels[d] = ContainerType.Quote
                    ctx.containerIds[d] = nextContainerId++
                    activeTypes[d] = ContainerType.Quote
                    activeIds[d] = ctx.containerIds[d]
                }

                is RichTextNode.SpoilerBlock -> {
                    if (i in expandedSpoilers) {
                        // If the spoiler is expanded, open a new container for its children at depth d.
                        activeTypes[d] = ContainerType.Spoiler
                        activeIds[d] = nextContainerId++
                    } else {
                        // If the spoiler is collapsed, hide all following nodes with depth > d.
                        collapsedAtDepth = d
                    }
                }

                else -> {
                    // A regular paragraph, including a spoiler title paragraph, does not open
                    // a container at depth d; it remains inside parents from 0 until d.
                }
            }

            contexts.add(ctx)
        }

        // Compute ContainerPart (Top / Middle / Bottom / Single) and spacing from neighbors.
        val newVisibleIndices = ArrayList<Int>(contexts.size)
        val newMasks = HashMap<Int, RichTextNodeMask>(contexts.size)

        for (idx in contexts.indices) {
            val prev = contexts.getOrNull(idx - 1)
            val curr = contexts[idx]
            val next = contexts.getOrNull(idx + 1)

            var mask = RichTextNodeMask(0)

            for (d in 0 until MAX_DEPTH) {
                val type = curr.levels[d]
                if (type == ContainerType.None) continue

                val id = curr.containerIds[d]
                val sameAsPrev = prev != null && prev.containerIds[d] == id
                val sameAsNext = next != null && next.containerIds[d] == id

                val part = when {
                    !sameAsPrev && !sameAsNext -> ContainerPart.Single
                    !sameAsPrev && sameAsNext -> ContainerPart.Top
                    sameAsPrev && sameAsNext -> ContainerPart.Middle
                    else -> ContainerPart.Bottom // sameAsPrev && !sameAsNext
                }

                val level = ContainerLevel(0).copy(newType = type, newPart = part)
                mask = mask.copyWithLevel(depth = d, newLevel = level)
            }

            // Compute outer paddings
            val hasTopSpacing = prev != null && when {

                // SpoilerBlock and QuoteBlock nodes always have top spacing.
                curr.node.needSpacing -> true

                // After an empty SpoilerBlock or QuoteBlock (curr.depth <= prev.depth).
                prev.node.needSpacing -> curr.node.depth <= prev.node.depth

                prev.node.depth == curr.node.depth -> {
                    val prevContainerId = prev.containerIds.lastOrNull { it != -1 }
                    val currentContainerId = curr.containerIds.lastOrNull { it != -1 }
                    prevContainerId != currentContainerId
                }

                // At the start of a block, no top spacing is added.
                prev.node.depth < curr.node.depth -> {
                    val prevSourceNode = sourceNodes.getOrNull(curr.sourceIndex - 1)
                    prev.node !is RichTextNode.SpoilerBlock &&
                            prevSourceNode != null &&
                            prevSourceNode is RichTextNode.QuoteBlock &&
                            prevSourceNode.source == null
                }

                // The previous node closes a block.
                prev.node.depth > curr.node.depth -> true


                else -> false
            }

            mask = mask.copyWithSpacing(newHasTopSpacing = hasTopSpacing)

            newVisibleIndices.add(curr.sourceIndex)
            newMasks[curr.sourceIndex] = mask
        }

        // Apply changes atomically to Compose state.
        _visibleSourceIndices.clear()
        _visibleSourceIndices.addAll(newVisibleIndices)

        // Update only changed masks to avoid unnecessary recompositions.
        val iterator = mutableBlockMasksBySourceIndex.keys.iterator()
        while (iterator.hasNext()) {
            val key = iterator.next()
            if (key !in newMasks) iterator.remove()
        }
        for ((key, value) in newMasks) {
            if (mutableBlockMasksBySourceIndex[key] != value) {
                mutableBlockMasksBySourceIndex[key] = value
            }
        }
    }

    companion object {
        /**
         * Creates a saveable state saver for [richText].
         *
         * Only expanded spoiler source indices are persisted.
         */
        fun saver(richText: RichText): Saver<RichTextState, Any> = listSaver(
            save = { state -> state.expandedSpoilerIndices.toList() },
            restore = { restored -> RichTextState(richText = richText, initiallyExpandedSpoilers = restored.toSet()) }
        )
    }

    // Temporary row data used while recalculating container masks.
    private class RowContext(
        val sourceIndex: Int,
        val node: RichTextNode,
        // Container types at each depth (0 until MAX_DEPTH).
        val levels: Array<ContainerType> = Array(MAX_DEPTH) { ContainerType.None },
        // Container IDs at each depth distinguish adjacent containers of the same type.
        val containerIds: IntArray = IntArray(MAX_DEPTH) { -1 }
    )

}

/**
 * Creates and remembers a saveable [RichTextState].
 *
 * [initiallyExpandedSpoilers] is used only when no saved state is restored.
 */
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

private val RichTextNode.needSpacing
    get() = this is RichTextNode.QuoteBlock || this is RichTextNode.SpoilerBlock || this is RichTextNode.Code