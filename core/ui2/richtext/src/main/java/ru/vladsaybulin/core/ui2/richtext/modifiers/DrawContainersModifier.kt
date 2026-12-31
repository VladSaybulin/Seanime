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

package ru.vladsaybulin.core.ui2.richtext.modifiers

import android.util.Log
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import ru.vladsaybulin.core.ui2.richtext.RichTextBlockMask

fun Modifier.drawContainers(
    blockMask: RichTextBlockMask,
    colors: ContainerColors,
    baseHorizontalPadding: Dp,
) = then(ContainersModifierElement(blockMask, colors, baseHorizontalPadding))

data class ContainerColors(
    val spoilerSurface: Color,
    val spoilerBorder: Color,
    val quoteSurface: Color,
    val quoteRail: Color
)

data class ContainersModifierElement(
    private val blockMask: RichTextBlockMask,
    private val colors: ContainerColors,
    private val baseHorizontalPadding: Dp,
) : ModifierNodeElement<ContainersModifierNode>() {
    override fun create() = ContainersModifierNode(
        blockMask = blockMask,
        colors = colors,
        baseHorizontalPadding = baseHorizontalPadding
    )

    override fun update(node: ContainersModifierNode) {
        node.update(
            blockMask = blockMask,
            colors = colors
        )
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "richTextContainers"
        properties["blockMask"] = blockMask
        properties["colors"] = colors
        properties["baseHorizontalPadding"] = baseHorizontalPadding
    }
}

class ContainersModifierNode(
    private var blockMask: RichTextBlockMask,
    private var colors: ContainerColors,
    private var baseHorizontalPadding: Dp
) : Modifier.Node(), DrawModifierNode {

    private var prepared = false
    private val drawers = mutableListOf<ContainerDrawer>()

    override fun ContentDrawScope.draw() {

        if (!prepared) {
            createDrawers()
            prepared = true
        }

        val baseHorizontalPaddingPx = baseHorizontalPadding.toPx()

        var leftInsets = baseHorizontalPaddingPx
        var topInsets = 0f
        var rightInsets = baseHorizontalPaddingPx
        var bottomInsets = 0f

        // Default padding
        this.drawContext.transform.inset(
            left = leftInsets,
            top = topInsets,
            right = rightInsets,
            bottom = bottomInsets
        )

            drawers.fastForEach {
                with(it) {

                    // Prepare drawer to draw
                    prepare()

                    // Accumulate insets
                    leftInsets += innerLeftInset
                    topInsets += innerTopInset
                    rightInsets += innerRightInset
                    bottomInsets += innerBottomInset

                    // Draw container
                    draw(
                        color = colors.quoteRail,
                        backgroundColor = colors.quoteSurface
                    )

                    try {
                        // Apply insets for nested content
                        drawContext.transform.inset(
                            left = it.innerLeftInset,
                            top = it.innerTopInset,
                            right = it.innerRightInset,
                            bottom = it.innerBottomInset
                        )
                    } catch (e: Exception) {
                        Log.e("ContainersModifierNode", "Size $size")
                        Log.e("ContainersModifierNode", "Insets: left=$leftInsets, top=$topInsets, right=$rightInsets, bottom=$bottomInsets")
                        Log.e("ContainersModifierNode", "Error applying insets for nested content: ${e.message}")

                        throw e
                    }
                }
            }

        // Reset all insets
        drawContext.transform.inset(
            left = -leftInsets,
            top = -topInsets,
            right = -rightInsets,
            bottom = -bottomInsets
        )

        drawContent()
    }

    fun update(
        blockMask: RichTextBlockMask,
        colors: ContainerColors
    ) {
        val maskChanged = this.blockMask != blockMask

        if (maskChanged) {
            prepared = false
        }

        this.blockMask = blockMask
        this.colors = colors

        invalidateDraw()
    }

    private fun createDrawers() {
        drawers.clear()
        for (depth in 0 until RichTextBlockMask.MAX_DEPTH) {
            val cell = blockMask.cellAt(depth)
            when (cell.type) {
                RichTextBlockMask.BlockType.None -> Unit
                RichTextBlockMask.BlockType.Quote -> drawers.add(
                    QuoteContainerDrawer(
                        isStart = cell.isFirst,
                        isEnd = cell.isLast
                    )
                )

                RichTextBlockMask.BlockType.Spoiler -> drawers.add(
                    SpoilerContainerDrawer(
                        isStart = cell.isFirst,
                        isEnd = cell.isLast
                    )
                )
            }
        }
    }
}

sealed class ContainerDrawer(
    protected val isStart: Boolean,
    protected val isEnd: Boolean
) {

    abstract val type: RichTextBlockMask.BlockType

    private var prepared: Boolean = false

    var innerLeftInset: Float = 0f
        protected set

    var innerTopInset: Float = 0f
        protected set

    var innerRightInset: Float = 0f
        protected set

    var innerBottomInset: Float = 0f
        protected set

    context(drawScope: DrawScope)
    fun prepare() {
        if (prepared) return

        drawScope.preparePaths()
        drawScope.updateInsets(isStart, isEnd)
        prepared = true
    }

    abstract fun DrawScope.preparePaths()

    abstract fun DrawScope.draw(color: Color, backgroundColor: Color)

    private fun DrawScope.updateInsets(isStart: Boolean, isEnd: Boolean) {
        val indentPx = ContainerIndent.toPx()

        innerLeftInset = indentPx
        innerRightInset = indentPx
        innerTopInset = if (isStart) indentPx else 0f
        innerBottomInset = if (isEnd) indentPx else 0f
    }
}

class QuoteContainerDrawer(
    isStart: Boolean,
    isEnd: Boolean
) : ContainerDrawer(isStart, isEnd) {

    override val type: RichTextBlockMask.BlockType = RichTextBlockMask.BlockType.Quote

    private var clip: Path = Path()

    override fun DrawScope.preparePaths() {
        val cornerRadiusPx = ContainerCornerRadius.toPx()

        val rect = RoundRect(
            left = 0f,
            top = 0f,
            right = size.width,
            bottom = size.height,
            topLeftCornerRadius = if (isStart) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
            topRightCornerRadius = if (isStart) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
            bottomLeftCornerRadius = if (isEnd) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
            bottomRightCornerRadius = if (isEnd) CornerRadius(cornerRadiusPx) else CornerRadius.Zero
        )

        clip.reset()
        clip.addRoundRect(rect)
    }

    override fun DrawScope.draw(color: Color, backgroundColor: Color) {
        clipPath(clip) {
            // Background
            drawRect(
                color = backgroundColor,
                size = size,
                style = Fill
            )

            // Rail
            drawLine(
                color = color,
                start = Offset.Zero,
                end = Offset(0f, size.height),
                strokeWidth = QuoteRailWidthDp.toPx()
            )
        }
    }
}

class SpoilerContainerDrawer(
    isStart: Boolean,
    isEnd: Boolean
) : ContainerDrawer(isStart, isEnd) {
    override val type: RichTextBlockMask.BlockType = RichTextBlockMask.BlockType.Spoiler

    private val borderPath: Path = Path()
    private val surfacePath: Path = Path()

    override fun DrawScope.preparePaths() {
        when {
            isStart && isEnd -> buildFullSpoilerPaths()
            isStart -> buildStartSpoilerPaths()
            isEnd -> buildEndSpoilerPaths()
            else -> buildMiddleSpoilerPaths()
        }
    }

    override fun DrawScope.draw(
        color: Color,
        backgroundColor: Color
    ) {
        drawPath(
            path = surfacePath,
            color = backgroundColor,
            style = Fill
        )

        // Border
        drawPath(
            path = borderPath,
            color = color,
            style = Stroke(width = SpoilerBorderWidth.toPx())
        )
    }

    private fun DrawScope.buildMiddleSpoilerPaths() {
        borderPath.apply {
            reset()

            moveTo(0f, 0f)
            lineTo(0f, size.height)
            moveTo(size.width, size.height)
            lineTo(size.width, 0f)
        }

        surfacePath.apply {
            reset()

            moveTo(0f, 0f)
            lineTo(0f, size.height)
            lineTo(size.width, size.height)
            lineTo(size.width, 0f)
            close()
        }
    }

    fun DrawScope.buildFullSpoilerPaths() {
        val cornerRadius = ContainerCornerRadius.toPx()

        borderPath.reset()
        borderPath.addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                topLeftCornerRadius = CornerRadius(cornerRadius),
                topRightCornerRadius = CornerRadius(cornerRadius),
                bottomRightCornerRadius = CornerRadius(cornerRadius),
                bottomLeftCornerRadius = CornerRadius(cornerRadius)
            )
        )

        surfacePath.reset()
        surfacePath.addPath(borderPath)
    }

    fun DrawScope.buildStartSpoilerPaths() {
        val cornerRadius = ContainerCornerRadius.toPx()

        borderPath.apply {
            reset()

            moveTo(0f, size.height)
            lineTo(0f, cornerRadius)
            arcTo(
                rect = Rect(
                    left = 0f,
                    top = 0f,
                    right = cornerRadius * 2,
                    bottom = cornerRadius * 2
                ),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            lineTo(size.width - cornerRadius, 0f)
            arcTo(
                rect = Rect(
                    left = size.width - cornerRadius * 2,
                    top = 0f,
                    right = size.width,
                    bottom = cornerRadius * 2
                ),
                startAngleDegrees = 270f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false
            )
            lineTo(size.width, size.height)
        }

        surfacePath.apply {
            reset()
            addPath(borderPath)
            close()
        }
    }

    private fun DrawScope.buildEndSpoilerPaths() {
        val cornerRadius = ContainerCornerRadius.toPx()

        borderPath.apply {
            reset()

            moveTo(0f, 0f)
            lineTo(0f, size.height - cornerRadius)
            arcTo(
                rect = Rect(
                    left = 0f,
                    top = size.height - cornerRadius * 2,
                    right = cornerRadius * 2,
                    bottom = size.height
                ),
                startAngleDegrees = 180f,
                sweepAngleDegrees = -90f,
                forceMoveTo = false
            )
            lineTo(size.width - cornerRadius, size.height)
            arcTo(
                rect = Rect(
                    left = size.width - cornerRadius * 2,
                    top = size.height - cornerRadius * 2,
                    right = size.width,
                    bottom = size.height
                ),
                startAngleDegrees = 90f,
                sweepAngleDegrees = -90f,
                forceMoveTo = false
            )
            lineTo(size.width, 0f)
        }

        surfacePath.apply {
            reset()
            addPath(borderPath)
            close()
        }
    }
}

private val ContainerCornerRadius = 8.dp
private val ContainerIndent = 8.dp
private val SpoilerBorderWidth = 1.dp
val QuoteRailWidthDp = 4.dp