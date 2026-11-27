package ru.vladsaybulin.model.richtext

/**
 * Rich text container in flat-list form.
 *
 * [nodes] must be ordered exactly as they should be rendered.
 * Structural nesting is represented only via [RichTextNode.depth].
 */
data class RichText(val nodes: List<RichTextNode>)