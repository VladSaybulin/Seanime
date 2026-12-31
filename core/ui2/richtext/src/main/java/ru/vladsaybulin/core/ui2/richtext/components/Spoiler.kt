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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ru.vladsaybulin.core.designsystem.icons.SeanimeIcons
import ru.vladsaybulin.core.ui2.richtext.R
import ru.vladsaybulin.core.ui2.richtext.RichTextCallback
import ru.vladsaybulin.core.ui2.richtext.RichTextContainersStyle
import ru.vladsaybulin.core.ui2.richtext.RichTextTheme
import ru.vladsaybulin.model.richtext.RichTextNode

@Composable
internal fun SpoilerBlockButtonItem(
    node: RichTextNode.SpoilerBlock,
    isExpanded: Boolean,
    theme: RichTextTheme,
    onClick: () -> Unit,
    callback: RichTextCallback,
    modifier: Modifier,
) {
    Row(
        modifier = modifier
            .spoilerButtonContainer(
                isExpanded = isExpanded,
                style = theme.containersStyle
            )
            .clickable(onClick = onClick)
            .padding(SpoilerButtonPadding)
    ) {
        val arrowRotation = animateFloatAsState(targetValue = if (isExpanded) -180f else 0f)
        val title = node.title

        Icon(
            imageVector = SeanimeIcons.ArrowDropDown,
            contentDescription = null,
            modifier = Modifier.graphicsLayer {
                rotationZ = arrowRotation.value
            }
        )

        Spacer(modifier = Modifier.width(SpoilerButtonIconSpacing))

        if (title != null) {
            ParagraphItem(
                node = title,
                theme = theme,
                modifier = Modifier,
                callback = callback
            )
        } else {
            Text(
                text = stringResource(id = R.string.core_ui2_richtext_spoiler_block_default_title),
                style = theme.typography.body
            )
        }
    }
}

private fun Modifier.spoilerButtonContainer(
    isExpanded: Boolean,
    style: RichTextContainersStyle
) = this then SpoilerButtonContainerModifierElement(isExpanded, style)

private data class SpoilerButtonContainerModifierElement(
    private var isExpanded: Boolean,
    private var style: RichTextContainersStyle
) : ModifierNodeElement<SpoilerButtonContainerNode>() {
    override fun create(): SpoilerButtonContainerNode {
        return SpoilerButtonContainerNode(style, isExpanded)
    }

    override fun update(node: SpoilerButtonContainerNode) {
        node.update(style, isExpanded)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "spoilerButtonContainer"
        properties["style"] = style
        properties["isExpanded"] = isExpanded
    }
}

private class SpoilerButtonContainerNode(
    private var style: RichTextContainersStyle,
    private var isVisible: Boolean
) : Modifier.Node(), DrawModifierNode, LayoutModifierNode {

    private var isMaxWidth: Boolean = false

    private val animatedProgress = Animatable(if (isVisible) 1f else 0f)
    private var animationJob: Job? = null

    override fun ContentDrawScope.draw() {
        val path = createMorphingTabPath(
            size = size,
            borderWidthPx = style.spoilerBorderWidth.toPx(),
            cornerRadiusPx = style.cornerRadius.toPx(),
            isMaxWidth = isMaxWidth,
            progress = animatedProgress.value,
        )

        drawPath(
            path = path,
            color = style.spoilerSurface,
            style = Fill
        )

        drawPath(
            path = path,
            color = style.spoilerBorder,
            style = Stroke(width = style.spoilerBorderWidth.toPx())
        )

        drawContent()
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val looseConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeable = measurable.measure(looseConstraints)

        isMaxWidth = looseConstraints.hasBoundedWidth &&
                constraints.maxWidth - placeable.width < style.cornerRadius.toPx()

        val width = if (isMaxWidth) constraints.maxWidth else placeable.width

        return layout(width, placeable.height) {
            placeable.place(0, 0)
        }
    }

    fun update(
        style: RichTextContainersStyle,
        isExpanded: Boolean
    ) {
        if (this.style != style) {
            val oldCornerRadius = this.style.cornerRadius

            this.style = style

            if (oldCornerRadius != style.cornerRadius) {
                invalidateMeasurement()
            }
            invalidateDraw()
        }

        if (this.isVisible != isExpanded) {
            this.isVisible = isExpanded

            animationJob?.cancel()
            animationJob = coroutineScope.launch {
                animatedProgress.animateTo(if (isExpanded) 1f else 0f)
            }
        }
    }

    private fun createMorphingTabPath(
        size: Size,
        borderWidthPx: Float,
        cornerRadiusPx: Float,
        isMaxWidth: Boolean,
        progress: Float
    ): Path {
        val halfStroke = borderWidthPx / 2f
        val left = halfStroke
        val top = halfStroke
        val right = size.width - halfStroke
        // Intentional overflow creates a seamless join with the following RichText node.
        val bottom = size.height + halfStroke

        val r = cornerRadiusPx
        val c = r * 0.5522848f

        return Path().apply {
            moveTo(left, bottom - r)
            lineTo(left, top + r)

            cubicTo(
                x1 = left, y1 = top + r - c,
                x2 = left + r - c, y2 = top,
                x3 = left + r, y3 = top
            )

            lineTo(right - r, top)

            cubicTo(
                x1 = right - r + c, y1 = top,
                x2 = right, y2 = top + r - c,
                x3 = right, y3 = top + r
            )

            lineTo(right, bottom - r)

            if (isMaxWidth) {
                cubicTo(
                    x1 = right,
                    y1 = lerp(bottom - r + c, bottom + r, progress),
                    x2 = lerp(right - r + c, right, progress),
                    y2 = lerp(bottom, bottom + r, progress),
                    x3 = lerp(right - r, right, progress),
                    y3 = lerp(bottom, bottom + r, progress)
                )

                cubicTo(
                    x1 = lerp(right - r, right, progress),
                    y1 = lerp(bottom, bottom + r - c, progress),
                    x2 = lerp(right - r, right - r + c, progress),
                    y2 = bottom,
                    x3 = right - r,
                    y3 = bottom
                )
            } else {
                cubicTo(
                    x1 = right,
                    y1 = bottom - r + c,
                    x2 = lerp(right - r + c, right + r - c, progress),
                    y2 = bottom,
                    x3 = lerp(right - r, right + r, progress),
                    y3 = bottom
                )

                val endX = lerp(right - r, right + r, progress)
                cubicTo(
                    x1 = endX, y1 = bottom,
                    x2 = endX, y2 = bottom,
                    x3 = endX, y3 = bottom
                )
            }

            lineTo(left + r, bottom)

            cubicTo(
                x1 = lerp(left + r, left + r - c, progress),
                y1 = bottom,
                x2 = lerp(left + r, left, progress),
                y2 = lerp(bottom, bottom + r - c, progress),
                x3 = lerp(left + r, left, progress),
                y3 = lerp(bottom, bottom + r, progress)
            )

            cubicTo(
                x1 = lerp(left + r - c, left, progress),
                y1 = lerp(bottom, bottom + r, progress),
                x2 = left,
                y2 = lerp(bottom - r + c, bottom + r, progress),
                x3 = left,
                y3 = lerp(bottom - r, bottom + r, progress)
            )

            close()
        }
    }
}

private val SpoilerButtonPadding = PaddingValues(
    start = 4.dp,
    top = 4.dp,
    end = 8.dp,
    bottom = 4.dp
)

private val SpoilerButtonIconSpacing = 4.dp