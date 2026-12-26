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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import ru.vladsaybulin.core.ui2.richtext.RichTextTheme
import ru.vladsaybulin.core.ui2.richtext.rememberRichTextTheme
import ru.vladsaybulin.model.richtext.RichTextNode

@Composable
internal fun CodeBlockItem(
    node: RichTextNode.Code,
    theme: RichTextTheme,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(theme.dimensions.cornerRadius))
    ) {
        node.language?.let { language ->
            Text(
                text = language,
                style = theme.typography.code,
                modifier = modifier
                    .fillMaxWidth()
                    .background(theme.colors.codeHighlight.copy(alpha = 0.9f))
                    .padding(LanguagePadding)
            )
        }

        Text(
            text = node.code,
            style = theme.typography.code,
            modifier = modifier
                .fillMaxWidth()
                .background(theme.colors.codeHighlight)
                .padding(CodePadding)
        )
    }
}

@Preview
@Composable
fun CodeCodeBlockItemPreview_WithLanguage() {
    CodeBlockItem(
        modifier = Modifier,
        node = RichTextNode.Code(
            depth = 0,
            language = "kotlin",
            code = "fun main() {\n    println(\"Hello, World!\")\n}"
        ),
        theme = rememberRichTextTheme()
    )
}

@Preview
@Composable
fun CodeBlockItemPreview_WithoutLanguage() {
    CodeBlockItem(
        modifier = Modifier,
        node = RichTextNode.Code(
            depth = 0,
            language = null,
            code = "fun main() {\n    println(\"Hello, World!\")\n}"
        ),
        theme = rememberRichTextTheme()
    )
}

private val CodePadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
private val LanguagePadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)