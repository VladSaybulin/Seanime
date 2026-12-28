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

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextNode.Paragraph.Range
import ru.vladsaybulin.model.richtext.RichTextStyle

internal fun paragraph(
    depth: Int,
    text: String,
    align: RichTextAlign = RichTextAlign.Start,
    styles: List<Range<RichTextStyle>> = emptyList(),
    links: List<Range<RichTextLink>> = emptyList(),
    smiles: List<Range<String>> = emptyList(),
    inlineSpoilers: List<Range<Unit>> = emptyList()
) = RichTextNode.Paragraph(
    depth = depth,
    text = text,
    align = align,
    styles = styles,
    links = links,
    smiles = smiles,
    inlineSpoilers = inlineSpoilers
)

private val complex = buildList {
    add(
        paragraph(
            depth = 0,
            text = "Кратко: Если вас воротит от бессчётных безликих сёнэнов и исекаев, здесь вы с большой вероятностью найдёте для себя жемчужину в этой куче. Каждым кадром, жестом, звуком эта история заставляет трепетать от восторга.",
        )
    )

    add(RichTextNode.QuoteBlock(depth = 0, source = null))
    add(
        paragraph(
            depth = 1,
            text = "Мы специально всё устроили так, чтобы с самого начала возникала реакция: «Что это вообще такое?!»",
            inlineSpoilers = listOf(Range(0, 71, Unit))
        )
    )

    add(RichTextNode.QuoteBlock(depth = 0, source = null))
    add(
        paragraph(
            depth = 1,
            text = "Ты — смотрящий, всмотрись в меня хорошенько"
        )
    )

    add(
        RichTextNode.QuoteBlock(
            depth = 0,
            source = RichTextNode.QuoteBlock.Source(commentId = 123L, userId = 1, text = "Vlad", userAvatar = null)
        )
    )
    add(
        paragraph(
            depth = 1,
            text = "Оставим эти вопросы любителям искать скрытые смыслы и глубокий символизм. «Цветы зла» сопротивляются попытке интерпретировать их в стиле «А означает Б»"
        )
    )

    add(
        paragraph(
            depth = 0,
            text = "В норме аниме ориентировано на подростков. Поэтому, даже демонстрируя самые тяжёлые стороны жизни, чувства зрителя всё же щадят, не забывая ему подмигивать — только подступают к краю, но редко осмеливаются идти на глубину по-настоящему, уступая эту сомнительную привилегию авторскому кино.",
        )
    )

    add(RichTextNode.SpoilerBlock(title = paragraph(depth = 0, text = "Программа для дальнейшего просмотра")))
    add(
        paragraph(
            depth = 1,
            text = """«Четыреста ударов» Франсуа Трюффо (1959)
                    |«Не избави нас от лукавого» Жоэля Сериа (1971)
                    |«Бойцовский клуб» Дэвида Финчера (1999)""".trimMargin(),
            links = listOf(
                Range(0, 18, item = RichTextLink.Url("")),
                Range(42, 68, item = RichTextLink.Url("")),
                Range(88, 105, item = RichTextLink.Url(""))
            )
        )
    )

    add(RichTextNode.SpoilerBlock(title = paragraph(depth = 0, text = "Источники")))
}.let { RichText(nodes = it) }

@Composable
@Preview
fun RichText_ComplexPreview() {
    SeanimeTheme {
        Surface(modifier = Modifier
            .fillMaxSize()
            .height(2000.dp)
        ) {
            val state = rememberRichTextState(complex, initiallyExpandedSpoilers = setOf(8))
            val callbacks = rememberRichTextCallback(onClick = { })
            val theme = rememberRichTextTheme()

            LazyColumn {
                richTextItems(
                    state = state,
                    theme = theme,
                    callbacks = callbacks
                )
            }
        }
    }
}