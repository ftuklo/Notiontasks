package com.example.notiontasks.data.local

import androidx.room.TypeConverter
import com.example.notiontasks.data.TaskProperty
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter
    fun fromPropertiesMap(value: Map<String, TaskProperty>): String {
        return Json.encodeToString(value)
    }

    @TypeConverter
    fun toPropertiesMap(value: String): Map<String, TaskProperty> {
        return Json.decodeFromString(value)
    }
}
