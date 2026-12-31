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

package ru.vladsaybulin.core.richtext.parser

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class DataAttrsDto(
    val type: String? = null,
    val id: JsonElement? = null,
    @SerialName("comment_id") val commentIdSnake: JsonElement? = null,
    @SerialName("commentId") val commentIdCamel: JsonElement? = null,
    @SerialName("user_id") val userIdSnake: JsonElement? = null,
    @SerialName("userId") val userIdCamel: JsonElement? = null
)
