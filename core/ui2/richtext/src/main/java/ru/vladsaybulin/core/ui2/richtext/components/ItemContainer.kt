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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import androidx.compose.ui.util.fastForEach
import ru.vladsaybulin.core.ui2.richtext.ContainerLevel
import ru.vladsaybulin.core.ui2.richtext.ContainerPart
import ru.vladsaybulin.core.ui2.richtext.ContainerType
import ru.vladsaybulin.core.ui2.richtext.RichTextContainersStyle
import ru.vladsaybulin.core.ui2.richtext.RichTextNodeMask
import ru.vladsaybulin.core.ui2.richtext.RichTextNodeMask.Companion.MAX_DEPTH
import kotlin.math.roundToInt

@Composable
internal fun ItemContainer(
    mask: RichTextNodeMask,
    style: RichTextContainersStyle,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .nestedContainers(mask = mask, style = style),
        content = content
    )
}

private fun Modifier.nestedContainers(
    mask: RichTextNodeMask,
    style: RichTextContainersStyle
) = then(NestedContainerModifierElement(mask, style))

private data class NestedContainerModifierElement(
    private val mask: RichTextNodeMask,
    private val style: RichTextContainersStyle
) : ModifierNodeElement<NestedContainersModifierNode>() {
    override fun create(): NestedContainersModifierNode {
        return NestedContainersModifierNode(mask, style)
    }

    override fun update(node: NestedContainersModifierNode) {
        node.update(mask, style)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "nestedContainers"
        properties["mask"] = mask
        properties["style"] = style
    }
}

private class NestedContainersModifierNode(
    private var mask: RichTextNodeMask,
    private var style: RichTextContainersStyle
) : LayoutModifierNode, DrawModifierNode, Modifier.Node() {

    private var containersPrepared = false
    private val containers = mutableListOf<NestedContainer>()

    private fun ensureContainers() {
        if (containersPrepared) return
        containers.clear()

        for (depth in 0 until MAX_DEPTH) {
            val level = mask.levelAt(depth)
            when (level.type) {
                ContainerType.None -> Unit
                ContainerType.Quote -> containers.add(QuoteContainer(level, mask.hasTopSpacing))
                ContainerType.Spoiler -> containers.add(SpoilerContainer(level))
            }
        }
        containersPrepared = true
    }

    // 1. Outer block insets: horizontal padding and inter-block vertical spacing.
    private fun Density.calculateOuterHorizontalInsets(): InsetsPx {
        val horizontalPx = style.baseHorizontalPadding.toPx()

        return InsetsPx(
            left = horizontalPx,
            top = 0f,
            right = horizontalPx,
            bottom = 0f
        )
    }

    private fun Density.calculateOuterVerticalInsets(): InsetsPx {
        val spacingPx = style.blockSpacing.toPx()
        return InsetsPx(
            left = 0f,
            top = if (mask.hasTopSpacing) spacingPx else 0f,
            right = 0f,
            bottom = if (mask.hasBottomSpacing) spacingPx else 0f
        )
    }

    // 2. Total insets: outer insets plus every nested container.
    private fun Density.calculateTotalInsets(): InsetsPx {
        ensureContainers()

        var total = calculateOuterHorizontalInsets() + calculateOuterVerticalInsets()
        containers.fastForEach { container ->
            with(container) {
                total += calculateInsets(style)
            }
        }
        return total
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val totalInsets = calculateTotalInsets()

        val left = totalInsets.left.roundToInt()
        val top = totalInsets.top.roundToInt()
        val right = totalInsets.right.roundToInt()
        val bottom = totalInsets.bottom.roundToInt()

        val horizontalSpace = left + right
        val verticalSpace = top + bottom

        val placeable = measurable.measure(
            constraints.offset(
                horizontal = -horizontalSpace,
                vertical = -verticalSpace
            )
        )

        val width = constraints.constrainWidth(placeable.width + horizontalSpace)
        val height = constraints.constrainHeight(placeable.height + verticalSpace)

        return layout(width, height) {
            placeable.place(x = left, y = top)
        }
    }

    // 4. Drawing phase: render containers from the outer level inward, then draw content.
    override fun ContentDrawScope.draw() {
        ensureContainers()

        // Remove the inset that was added to the placeable.
        val totalInsets = calculateTotalInsets()
        drawContext.transform.inset(-totalInsets)

        val outerHorizontal = calculateOuterHorizontalInsets()
        var accumulated = -totalInsets + outerHorizontal

        // Shift the canvas by the outer insets so containers do not overlap spacing.
        drawContext.transform.inset(outerHorizontal)

        containers.fastForEach { container ->
            with(container) {
                // Draw the current nesting level.
                drawContainer(style)

                // Shift the canvas inward for the next nested level.
                val step = calculateInsets(style)
                accumulated += step

                drawContext.transform.inset(step)
            }
        }

        // Restore the coordinate system before drawing content.
        drawContext.transform.inset(-accumulated)

        drawContent()
    }

    fun update(newMask: RichTextNodeMask, newStyle: RichTextContainersStyle) {
        val prevMask = this.mask
        val prevStyle = this.style

        if (prevMask == newMask && prevStyle == newStyle) return

        val maskChanged = prevMask != newMask
        if (maskChanged) {
            containersPrepared = false
        }

        val layoutChanged = maskChanged || prevStyle.hasGeometryDiff(newStyle)

        this.mask = newMask
        this.style = newStyle

        if (layoutChanged) {
            invalidateMeasurement()
        }
        invalidateDraw()
    }
}

private data class InsetsPx(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f
) {
    operator fun plus(other: InsetsPx) = InsetsPx(
        left = left + other.left,
        top = top + other.top,
        right = right + other.right,
        bottom = bottom + other.bottom
    )

    operator fun unaryMinus() = InsetsPx(
        left = -left,
        top = -top,
        right = -right,
        bottom = -bottom
    )
}

private abstract class NestedContainer(protected val mask: ContainerLevel) {

    fun Density.calculateInsets(style: RichTextContainersStyle): InsetsPx {

        val hasTop = mask.part.isTopOrSingle
        val hasBottom = mask.part.isBottomOrSingle

        val indentPerLevelPx = style.indentPerLevel.toPx()
        val verticalGapPerBoundaryPx = style.verticalGapPerBoundary.toPx()

        return InsetsPx(
            left = indentPerLevelPx,
            top = if (hasTop) verticalGapPerBoundaryPx else 0f,
            right = indentPerLevelPx,
            bottom = if (hasBottom) verticalGapPerBoundaryPx else 0f
        )
    }

    abstract fun DrawScope.drawContainer(style: RichTextContainersStyle)
}

private class QuoteContainer(mask: ContainerLevel, private val addTopSpace: Boolean) : NestedContainer(mask) {
    private var prevSize = Size.Unspecified
    private var prevCornerRadius = Dp.Unspecified
    private var prevBlockSpacing = Dp.Unspecified

    private val clip = Path()

    override fun DrawScope.drawContainer(style: RichTextContainersStyle) {
        ensureClipPath(style.cornerRadius, style.blockSpacing)

        clipPath(clip) {
            // Background
            drawRect(
                color = style.quoteSurface,
                size = size,
                style = Fill
            )

            // Rail
            drawRect(
                color = style.quoteRail,
                topLeft = Offset.Zero,
                size = Size(width = style.quoteRailWidth.toPx(), height = size.height)
            )
        }
    }

    private fun DrawScope.ensureClipPath(cornerRadius: Dp, blockSpacing: Dp) {
        val sizeUnchanged = size == prevSize
        val cornerRadiusUnchanged = prevCornerRadius == cornerRadius
        val blockSpacingUnchanged = prevBlockSpacing == blockSpacing

        if (sizeUnchanged && cornerRadiusUnchanged && blockSpacingUnchanged) return

        val cornerRadiusPx = cornerRadius.toPx()

        val part = mask.part
        val isTop = part == ContainerPart.Top || part == ContainerPart.Single
        val isBottom = part == ContainerPart.Bottom || part == ContainerPart.Single

        val top = if (isTop && addTopSpace) blockSpacing.toPx() else 0f

        val rect = RoundRect(
            left = 0f,
            top = top,
            right = size.width,
            bottom = size.height,
            topLeftCornerRadius = if (isTop) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
            topRightCornerRadius = if (isTop) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
            bottomLeftCornerRadius = if (isBottom) CornerRadius(cornerRadiusPx) else CornerRadius.Zero,
            bottomRightCornerRadius = if (isBottom) CornerRadius(cornerRadiusPx) else CornerRadius.Zero
        )

        clip.reset()
        clip.addRoundRect(rect)

        prevSize = size
        prevCornerRadius = cornerRadius
        prevBlockSpacing = blockSpacing
    }
}

private class SpoilerContainer(mask: ContainerLevel) : NestedContainer(mask) {

    private var prevSize = Size.Unspecified
    private var prevCornerRadius = Dp.Unspecified
    private var prevBorderWidth = Dp.Unspecified

    private val surfaceClipPath = Path()
    private val borderPath = Path()

    override fun DrawScope.drawContainer(style: RichTextContainersStyle) {
        val strokeWidthPx = style.spoilerBorderWidth.toPx()
        ensurePaths(
            cornerRadius = style.cornerRadius,
            borderWidth = style.spoilerBorderWidth,
            strokeWidthPx = strokeWidthPx
        )

        // 1. Draw the background through clipPath with a small vertical bleed at open seams
        // to prevent subpixel gaps between LazyColumn items while scrolling.
        clipPath(surfaceClipPath) {
            val topBleed = if (mask.part.isTopOrSingle) 0f else 1f
            val bottomBleed = if (mask.part.isBottomOrSingle) 0f else 1f

            drawRect(
                color = style.spoilerSurface,
                topLeft = Offset(0f, -topBleed),
                size = Size(
                    width = size.width,
                    height = size.height + topBleed + bottomBleed
                )
            )
        }

        // 2. Draw the border as an open path strictly inside the container bounds.
        if (strokeWidthPx > 0f && style.spoilerBorder.alpha > 0f) {
            drawPath(
                path = borderPath,
                color = style.spoilerBorder,
                style = Stroke(
                    width = strokeWidthPx,
                    cap = StrokeCap.Butt // Prevent the stroke ends from extending outside the item bounds.
                )
            )
        }
    }

    private fun DrawScope.ensurePaths(
        cornerRadius: Dp,
        borderWidth: Dp,
        strokeWidthPx: Float
    ) {
        if (size == prevSize && prevCornerRadius == cornerRadius && prevBorderWidth == borderWidth) {
            return
        }

        val radiusPx = cornerRadius.toPx()
        val halfStroke = strokeWidthPx / 2f

        val isTop = mask.part.isTopOrSingle
        val isBottom = mask.part.isBottomOrSingle

        // --- 1. Background clipping path (surfaceClipPath) ---
        surfaceClipPath.reset()
        surfaceClipPath.addRoundRect(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                topLeftCornerRadius = if (isTop) CornerRadius(radiusPx) else CornerRadius.Zero,
                topRightCornerRadius = if (isTop) CornerRadius(radiusPx) else CornerRadius.Zero,
                bottomLeftCornerRadius = if (isBottom) CornerRadius(radiusPx) else CornerRadius.Zero,
                bottomRightCornerRadius = if (isBottom) CornerRadius(radiusPx) else CornerRadius.Zero
            )
        )

        // --- 2. Border path (borderPath) ---
        borderPath.reset()

        val left = halfStroke
        val right = (size.width - halfStroke).coerceAtLeast(left)
        val top = if (isTop) halfStroke else -1f
        val bottom = if (isBottom) (size.height - halfStroke).coerceAtLeast(top) else size.height + 1f

        // Limit the corner radius so arcs remain valid on narrow or short blocks.
        val maxRadiusX = (right - left) / 2f
        val maxRadiusY = if (isTop && isBottom) (bottom - top) / 2f else (bottom - top)
        val r = radiusPx.coerceAtMost(minOf(maxRadiusX, maxRadiusY)).coerceAtLeast(0f)

        when (mask.part) {
            ContainerPart.Single -> {
                // Closed rectangle with all four corners rounded.
                borderPath.addRoundRect(
                    RoundRect(
                        left = left,
                        top = top,
                        right = right,
                        bottom = bottom,
                        cornerRadius = CornerRadius(r)
                    )
                )
            }

            ContainerPart.Top -> {
                // P-shaped arc: bottom-left -> up -> top-left -> top -> top-right -> bottom-right.
                borderPath.moveTo(left, bottom)
                borderPath.lineTo(left, top + r)
                if (r > 0f) {
                    borderPath.arcTo(
                        rect = Rect(left, top, left + 2 * r, top + 2 * r),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                borderPath.lineTo(right - r, top)
                if (r > 0f) {
                    borderPath.arcTo(
                        rect = Rect(right - 2 * r, top, right, top + 2 * r),
                        startAngleDegrees = 270f,
                        sweepAngleDegrees = 90f,
                        forceMoveTo = false
                    )
                }
                borderPath.lineTo(right, bottom)
            }

            ContainerPart.Middle -> {
                // Two independent vertical lines on the left and right.
                borderPath.moveTo(left, top)
                borderPath.lineTo(left, bottom)
                borderPath.moveTo(right, top)
                borderPath.lineTo(right, bottom)
            }

            ContainerPart.Bottom -> {
                // U-shaped arc: top-left -> down -> bottom-left -> bottom -> bottom-right -> top-right.
                borderPath.moveTo(left, top)
                borderPath.lineTo(left, bottom - r)
                if (r > 0f) {
                    borderPath.arcTo(
                        rect = Rect(left, bottom - 2 * r, left + 2 * r, bottom),
                        startAngleDegrees = 180f,
                        sweepAngleDegrees = -90f,
                        forceMoveTo = false
                    )
                }
                borderPath.lineTo(right - r, bottom)
                if (r > 0f) {
                    borderPath.arcTo(
                        rect = Rect(right - 2 * r, bottom - 2 * r, right, bottom),
                        startAngleDegrees = 90f,
                        sweepAngleDegrees = -90f,
                        forceMoveTo = false
                    )
                }
                borderPath.lineTo(right, top)
            }
        }

        prevSize = size
        prevCornerRadius = cornerRadius
        prevBorderWidth = borderWidth
    }
}

@Suppress("NOTHING_TO_INLINE")
private inline fun DrawTransform.inset(insetsPx: InsetsPx) =
    inset(insetsPx.left, insetsPx.top, insetsPx.right, insetsPx.bottom)

private fun RichTextContainersStyle.hasGeometryDiff(other: RichTextContainersStyle): Boolean {
    return indentPerLevel != other.indentPerLevel ||
            verticalGapPerBoundary != other.verticalGapPerBoundary ||
            blockSpacing != other.blockSpacing ||
            baseHorizontalPadding != other.baseHorizontalPadding
}