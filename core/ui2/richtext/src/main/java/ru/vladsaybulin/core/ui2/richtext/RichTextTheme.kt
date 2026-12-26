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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme

/**
 * Visual configuration used to render rich-text content.
 * Groups [colors], [typography], and [dimensions] into a single immutable theme object and
 * derives a stable [containersStyle] instance for container modifiers. Pass the same instance
 * to every item in a rich-text list so that plain text, code spans, quotes, and spoilers remain
 * visually consistent without redundant allocations.
 * @property colors Color tokens for inline highlights and containers.
 * @property typography Text styles for regular body content and code spans.
 * @property dimensions Spacing, border widths, and corner radii for rich-text blocks.
 * @see rememberRichTextTheme
 */
@Immutable
data class RichTextTheme(
    val colors: RichTextColors,
    val typography: RichTextTypography,
    val dimensions: RichTextDimensions
) {
    /*
     * Derived geometry and color configuration consumed by rich-text container modifiers.
     * Computed once per [RichTextTheme] instance so container modifier elements receive a
     * stable reference across recompositions.
     */
    val containersStyle: RichTextContainersStyle = RichTextContainersStyle(
        spoilerSurface = colors.spoilerSurface,
        spoilerBorder = colors.spoilerBorder,
        spoilerBorderWidth = dimensions.spoilerBorderWidth,
        quoteSurface = colors.quoteSurface,
        quoteRail = colors.quoteRail,
        quoteRailWidth = dimensions.quoteRailWidth,
        cornerRadius = dimensions.cornerRadius,
        indentPerLevel = dimensions.indentPerLevel,
        verticalGapPerBoundary = dimensions.verticalGapPerBoundary,
        blockSpacing = dimensions.blockSpacing,
        baseHorizontalPadding = dimensions.baseHorizontalPadding
    )
}

/**
 * Color tokens used by inline rich-text decorations and block containers.
 * @property codeHighlight Background highlight color for inline code and code blocks.
 * @property inlineSpoilerHighlight Background highlight color revealed behind inline spoilers.
 * @property inlineSpoilerOverlap Mask color drawn over hidden inline spoilers.
 * @property spoilerSurface Fill color for block spoiler containers.
 * @property spoilerBorder Border color for block spoiler containers.
 * @property quoteSurface Fill color for block quote containers.
 * @property quoteRail Accent color of the vertical quote rail.
 * @see rememberRichTextColors
 */
@Immutable
data class RichTextColors(
    val codeHighlight: Color,
    val inlineSpoilerHighlight: Color,
    val inlineSpoilerOverlap: Color,
    val spoilerSurface: Color,
    val spoilerBorder: Color,
    val quoteSurface: Color,
    val quoteRail: Color
)

/**
 * Typography tokens used to style rich-text paragraphs and code spans.
 * @property body Base text style used for regular rich-text content.
 * @property code Text style applied to inline code and code blocks.
 * @see rememberRichTextTypography
 */
@Immutable
data class RichTextTypography(
    val body: TextStyle,
    val code: TextStyle
)

/**
 * Spacing, stroke width, and corner radius tokens used by rich-text layout and containers.
 * @property spoilerBorderWidth Stroke width of block spoiler borders.
 * @property quoteRailWidth Width of the vertical quote rail.
 * @property cornerRadius Radius applied to the closed corners of container segments.
 * @property indentPerLevel Horizontal inset added for each active nesting level.
 * @property verticalGapPerBoundary Vertical inset added at a top or bottom container boundary.
 * @property blockSpacing Vertical spacing added between sibling rich-text blocks.
 * @property baseHorizontalPadding Outer horizontal padding applied to every rich-text block.
 * @see rememberRichTextDimensions
 */
@Immutable
data class RichTextDimensions(
    val spoilerBorderWidth: Dp,
    val quoteRailWidth: Dp,
    val cornerRadius: Dp,
    val indentPerLevel: Dp,
    val verticalGapPerBoundary: Dp,
    val blockSpacing: Dp,
    val baseHorizontalPadding: Dp
)

/**
 * Colors and geometry consumed directly by rich-text container modifiers.
 * Insets are applied once per active nesting level. Boundary gaps are added only at the top or
 * bottom segment of a container, while [blockSpacing] controls spacing between sibling blocks.
 * @property spoilerSurface Fill color for spoiler containers.
 * @property spoilerBorder Border color for spoiler containers.
 * @property spoilerBorderWidth Stroke width of spoiler borders.
 * @property quoteSurface Fill color for quote containers.
 * @property quoteRail Color of the vertical quote rail.
 * @property quoteRailWidth Width of the vertical quote rail.
 * @property cornerRadius Radius used at the closed corners of container segments.
 * @property indentPerLevel Horizontal inset added for each active nesting level.
 * @property verticalGapPerBoundary Vertical inset added at a top or bottom container boundary.
 * @property blockSpacing Vertical spacing added between rich-text blocks.
 * @property baseHorizontalPadding Horizontal padding outside every rich-text block.
 */
@Immutable
data class RichTextContainersStyle(
    val spoilerSurface: Color,
    val spoilerBorder: Color,
    val spoilerBorderWidth: Dp,
    val quoteSurface: Color,
    val quoteRail: Color,
    val quoteRailWidth: Dp,
    val cornerRadius: Dp,
    val indentPerLevel: Dp,
    val verticalGapPerBoundary: Dp,
    val blockSpacing: Dp,
    val baseHorizontalPadding: Dp
)

/**
 * Creates and remembers a [RichTextTheme] backed by the application theme.
 * Pass the returned instance from a common parent to all rich-text items to avoid creating
 * item-specific theme allocations during list scrolling.
 * @param colors Color tokens for inline highlights and block containers.
 * @param typography Text styles for regular body text and code spans.
 * @param dimensions Spacing, border widths, and corner radii for rich-text blocks.
 */
@Composable
fun rememberRichTextTheme(
    colors: RichTextColors = rememberRichTextColors(),
    typography: RichTextTypography = rememberRichTextTypography(),
    dimensions: RichTextDimensions = rememberRichTextDimensions()
): RichTextTheme = remember(colors, typography, dimensions) {
    RichTextTheme(
        colors = colors,
        typography = typography,
        dimensions = dimensions
    )
}

/**
 * Creates and remembers [RichTextColors] using defaults from [SeanimeTheme].
 * @param codeHighlight Background highlight color for inline code and code blocks.
 * @param inlineSpoilerHighlight Background highlight color revealed behind inline spoilers.
 * @param inlineSpoilerOverlap Mask color drawn over hidden inline spoilers.
 * @param spoilerSurface Fill color for block spoiler containers.
 * @param spoilerBorder Border color for block spoiler containers.
 * @param quoteSurface Fill color for block quote containers.
 * @param quoteRail Accent color of the vertical quote rail.
 */
@Composable
fun rememberRichTextColors(
    codeHighlight: Color = SeanimeTheme.colorScheme.surfaceContainerHigh,
    inlineSpoilerHighlight: Color =
        SeanimeTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.08f),
    inlineSpoilerOverlap: Color = SeanimeTheme.colorScheme.onTertiaryContainer,
    spoilerSurface: Color = SeanimeTheme.colorScheme.onSurface.copy(alpha = 0.04f),
    spoilerBorder: Color = SeanimeTheme.colorScheme.outlineVariant,
    quoteSurface: Color = SeanimeTheme.colorScheme.primary.copy(alpha = 0.08f),
    quoteRail: Color = SeanimeTheme.colorScheme.primary
): RichTextColors = remember(
    codeHighlight,
    inlineSpoilerHighlight,
    inlineSpoilerOverlap,
    spoilerSurface,
    spoilerBorder,
    quoteSurface,
    quoteRail
) {
    RichTextColors(
        codeHighlight = codeHighlight,
        inlineSpoilerHighlight = inlineSpoilerHighlight,
        inlineSpoilerOverlap = inlineSpoilerOverlap,
        spoilerSurface = spoilerSurface,
        spoilerBorder = spoilerBorder,
        quoteSurface = quoteSurface,
        quoteRail = quoteRail
    )
}

/**
 * Creates and remembers [RichTextTypography] using defaults from [SeanimeTheme].
 * @param body Base text style used for regular rich-text content.
 * @param code Text style applied to inline code and code blocks.
 */
@Composable
fun rememberRichTextTypography(
    body: TextStyle = SeanimeTheme.typography.bodyLarge,
    code: TextStyle = body.copy(fontFamily = FontFamily.Monospace)
): RichTextTypography = remember(body, code) {
    RichTextTypography(
        body = body,
        code = code
    )
}

/**
 * Creates and remembers [RichTextDimensions] with default rich-text layout metrics.
 * @param spoilerBorderWidth Stroke width of block spoiler borders.
 * @param quoteRailWidth Width of the vertical quote rail.
 * @param cornerRadius Radius applied to the closed corners of container segments.
 * @param indentPerLevel Horizontal inset added for each active nesting level.
 * @param verticalGapPerBoundary Vertical inset added at a top or bottom container boundary.
 * @param blockSpacing Vertical spacing added between sibling rich-text blocks.
 * @param baseHorizontalPadding Outer horizontal padding applied to every rich-text block.
 */
@Composable
fun rememberRichTextDimensions(
    spoilerBorderWidth: Dp = 1.dp,
    quoteRailWidth: Dp = 4.dp,
    cornerRadius: Dp = 8.dp,
    indentPerLevel: Dp = 12.dp,
    verticalGapPerBoundary: Dp = 8.dp,
    blockSpacing: Dp = 8.dp,
    baseHorizontalPadding: Dp = 16.dp
): RichTextDimensions = remember(
    spoilerBorderWidth,
    quoteRailWidth,
    cornerRadius,
    indentPerLevel,
    verticalGapPerBoundary,
    blockSpacing,
    baseHorizontalPadding
) {
    RichTextDimensions(
        spoilerBorderWidth = spoilerBorderWidth,
        quoteRailWidth = quoteRailWidth,
        cornerRadius = cornerRadius,
        indentPerLevel = indentPerLevel,
        verticalGapPerBoundary = verticalGapPerBoundary,
        blockSpacing = blockSpacing,
        baseHorizontalPadding = baseHorizontalPadding
    )
}