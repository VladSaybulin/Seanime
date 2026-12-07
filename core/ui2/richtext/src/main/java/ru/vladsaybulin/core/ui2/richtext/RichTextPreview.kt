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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import ru.vladsaybulin.core.designsystem.theme.SeanimeTheme
import ru.vladsaybulin.model.Entry
import ru.vladsaybulin.model.richtext.RichText
import ru.vladsaybulin.model.richtext.RichTextAlign
import ru.vladsaybulin.model.richtext.RichTextLink
import ru.vladsaybulin.model.richtext.RichTextNode
import ru.vladsaybulin.model.richtext.RichTextNode.Paragraph.Range
import ru.vladsaybulin.model.richtext.RichTextStyle
import ru.vladsaybulin.model.title.TitleType

val styleText = paragraph(
    depth = 0,
    text = "Стиль текста: жирный, наклонный, подчёркнутый, зачёркнутый",
    styles = listOf(
        Range(start = 14, end = 20, item = RichTextStyle.Bold),
        Range(start = 22, end = 31, item = RichTextStyle.Italic),
        Range(start = 33, end = 45, item = RichTextStyle.Underline),
        Range(start = 47, end = 58, item = RichTextStyle.Strikethrough)
    )
)

val textColor = paragraph(
    depth = 0,
    text = "Цвет текста: красный, зелёный, синий",
    styles = listOf(
        Range(start = 13, end = 21, item = RichTextStyle.Color(rgb = 0xFF0000)),
        Range(start = 22, end = 29, item = RichTextStyle.Color(rgb = 0x00FF00)),
        Range(start = 31, end = 36, item = RichTextStyle.Color(rgb = 0x0000FF))
    )
)

val textAlign = listOf(
    paragraph(
        depth = 0,
        text = "Выравнивание текста\nНачало",
        align = RichTextAlign.Start
    ),
    paragraph(
        depth = 0,
        text = "Центр",
        align = RichTextAlign.Center
    ),
    paragraph(
        depth = 0,
        text = "Конец",
        align = RichTextAlign.End
    )
)

val textSize = listOf(
    paragraph(
        depth = 0,
        text = "Заголовок 1",
        styles = listOf(Range(0, 11, RichTextStyle.Header(1)))
    ),
    paragraph(
        depth = 0,
        text = "Заголовок 2",
        styles = listOf(Range(0, 11, RichTextStyle.Header(2)))
    ),
    paragraph(
        depth = 0,
        text = "Заголовок 3",
        styles = listOf(Range(0, 11, RichTextStyle.Header(3)))
    ),
    paragraph(
        depth = 0,
        text = "Заголовок 4",
        styles = listOf(Range(0, 11, RichTextStyle.Header(4)))
    ),
    paragraph(
        depth = 0,
        text = "Заголовок 5. Относительно маленький, обычный и большой размер текста",
        styles = listOf(
            Range(0, 11, RichTextStyle.Header(5)),
            Range(26, 35, RichTextStyle.Size(8f)),
            Range(37, 44, RichTextStyle.Size(13f)),
            Range(47, 54, RichTextStyle.Size(18f))
        )
    )
)

val code = listOf(
    paragraph(
        depth = 0,
        text = "Пример кода: http://inline.code.block",
        styles = listOf(Range(13, 37, RichTextStyle.Code))
    ),
    RichTextNode.Code(
        depth = 0,
        language = "BBCode",
        code = """
            [b]multiline code[/b]
            [i]block[/i]
        """.trimIndent()
    ),
    RichTextNode.Code(
        depth = 0,
        language = null,
        code = """
            fun main() {
                println("Hello, World!")
            }
        """.trimIndent()
    )
)

val quote = listOf(
    RichTextNode.QuoteBlock(
        depth = 0,
        userId = null
    ),
    paragraph(
        depth = 1,
        text = "Цитата без автора"
    ),
    RichTextNode.QuoteBlock(
        depth = 0,
        userId = 123456789L,
    ),
    paragraph(
        depth = 1,
        text = "Цитата с автором"
    ),
    RichTextNode.QuoteBlock(
        depth = 0,
        userId = 123456789L,
        // commentId = 123456789L
    ),
    paragraph(
        depth = 1,
        text = "Цитата комментария"
    )
)

val links = paragraph(
    depth = 0,
    text = "Ссылка на мангу, его автора, главного персонажа и сайт",
    links = listOf(
        Range(10, 15, RichTextLink.SeanimeEntry(entryType = Entry.Type.Title, titleType = TitleType.Manga, 1)),
        Range(21, 27, RichTextLink.SeanimeEntry(entryType = Entry.Type.Person, titleType = null, 1)),
        Range(29, 47, RichTextLink.SeanimeEntry(entryType = Entry.Type.Character, titleType = null, 1)),
        Range(50, 54, RichTextLink.Url("https://example.com"))
    )
)

val entryCarousel = RichTextNode.EntryCarousel(
    depth = 0,
    entries = listOf(
        RichTextNode.EntryCarousel.EntryWithMisc(
            entryType = Entry.Type.Title,
            titleType = TitleType.Anime,
            id = 1,
            name = "Anime 1",
            nameRu = "Аниме 1",
            poster = null,
            firstInfo = "2024",
            secondInfo = "Studio"
        ),
        RichTextNode.EntryCarousel.EntryWithMisc(
            entryType = Entry.Type.Title,
            titleType = TitleType.Manga,
            id = 2,
            name = "Manga 1",
            nameRu = "Манга 1",
            poster = null,
            firstInfo = "2023",
            secondInfo = "Publisher"
        ),
        RichTextNode.EntryCarousel.EntryWithMisc(
            entryType = Entry.Type.Title,
            titleType = TitleType.Anime,
            id = 1,
            name = "Anime 2",
            nameRu = "Аниме 2",
            poster = null,
            firstInfo = "2024",
            secondInfo = "Studio"
        ),
        RichTextNode.EntryCarousel.EntryWithMisc(
            entryType = Entry.Type.Title,
            titleType = TitleType.Manga,
            id = 2,
            name = "Manga 2",
            nameRu = "Манга 2",
            poster = null,
            firstInfo = "2023",
            secondInfo = "Publisher"
        ),
        RichTextNode.EntryCarousel.EntryWithMisc(
            entryType = Entry.Type.Title,
            titleType = TitleType.Anime,
            id = 1,
            name = "Anime 3",
            nameRu = "Аниме 3",
            poster = null,
            firstInfo = "2024",
            secondInfo = "Studio"
        ),
        RichTextNode.EntryCarousel.EntryWithMisc(
            entryType = Entry.Type.Title,
            titleType = TitleType.Manga,
            id = 2,
            name = "Manga 3",
            nameRu = "Манга 3",
            poster = null,
            firstInfo = "2023",
            secondInfo = "Publisher"
        )
    )
)

val spoilers = listOf(
    paragraph(
        depth = 0,
        text = "Тут скрыта секретная информация",
        inlineSpoilers = listOf(Range(11, 20, Unit))
    ),
    RichTextNode.SpoilerBlock(depth = 0),
    paragraph(
        depth = 1,
        text = "Спойлер ниже \"прилип\" ко мне",
        inlineSpoilers = listOf(Range(11, 20, Unit))
    ),
    RichTextNode.SpoilerBlock(depth = 0),
    RichTextNode.SpoilerBlock(depth = 1),
    RichTextNode.SpoilerBlock(depth = 2),
    RichTextNode.QuoteBlock(
        depth = 3,
        userId = null
    ),
    paragraph(
        depth = 4,
        text = "Очень секретный спойлер"
    ),
    paragraph(
        depth = 0,
        text = "Текст, который не вложен ни в один спойлер"
    )
)

val images = RichTextNode.Images(
    depth = 0,
    urls = List(3) { "" },
    align = RichTextAlign.Center
)

val poster = RichTextNode.Poster(
    depth = 0,
    url = "",
)

private fun paragraph(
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
    //add(styleText)
    //add(textColor)
    //addAll(textAlign)
    //addAll(textSize)
    //addAll(code)
    //addAll(quote)
    //add(links)
    //add(entryCarousel)
    addAll(spoilers)
    //add(images)
    //add(poster)
}.let { RichText(nodes = it) }

@Composable
@Preview
fun RichText_ComplexPreview() {
    SeanimeTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            val state = rememberRichTextState(complex)

            val onTitleClick = remember { { _: TitleType, _: Long -> } }
            val onPersonClick = remember { { _: Long -> } }
            val onCharacterClick = remember { { _: Long -> } }

            LazyColumn {
                richTextItems(
                    state = state,
                    onTitleClick = onTitleClick,
                    onPersonClick = onPersonClick,
                    onCharacterClick = onCharacterClick
                )
            }
        }
    }
}