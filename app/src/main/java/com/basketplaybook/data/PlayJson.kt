package com.basketplaybook.data

import com.basketplaybook.model.PlayData
import kotlinx.serialization.json.Json

object PlayJson {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    fun encode(data: PlayData): String = json.encodeToString(PlayData.serializer(), data)
    fun decode(text: String): PlayData = json.decodeFromString(PlayData.serializer(), text)
}
