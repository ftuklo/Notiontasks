package com.example.notiontasks.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.time.LocalDate
import java.time.LocalTime

@Serializable
data class NotionResponse(
    val results: List<NotionPage>,
    @SerialName("next_cursor") val nextCursor: String? = null,
    @SerialName("has_more") val hasMore: Boolean = false
)

@Serializable
data class NotionPage(
    val id: String,
    val properties: Map<String, Property>
)

@Serializable
data class Property(
    val id: String? = null,
    val type: String,
    @SerialName("title") val title: List<RichText>? = null,
    @SerialName("rich_text") val richText: List<RichText>? = null,
    @SerialName("checkbox") val checkbox: Boolean? = null,
    @SerialName("status") val status: Status? = null,
    @SerialName("date") val date: NotionDate? = null,
    @SerialName("number") val number: Double? = null,
    val select: SelectOption? = null,
    @SerialName("multi_select") val multiSelect: List<SelectOption>? = null,
    val people: List<Person>? = null
)

@Serializable
data class SelectOption(
    val name: String,
    val color: String? = null
)

@Serializable
data class Person(
    val id: String? = null,
    val name: String? = null,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    val type: String? = null
)

@Serializable
data class NotionDate(
    val start: String? = null,
    val end: String? = null,
    val time_zone: String? = null
)

@Serializable
data class RichText(
    @SerialName("plain_text") val plainText: String? = null,
    val text: TextContent? = null
)

@Serializable
data class TextContent(
    val content: String
)

@Serializable
data class Status(
    val name: String
)

@Serializable
data class Task(
    val id: String,
    val title: String,
    val isCompleted: Boolean,
    val databaseId: String = "",
    val allProperties: Map<String, TaskProperty> = emptyMap(),
    val lastSynced: Long = System.currentTimeMillis(),
    val lastRemoteSync: Long = 0L,
    val order: Int = 0
) {
    val needsSync: Boolean get() = lastSynced > lastRemoteSync
}

@Serializable
data class TaskProperty(
    val name: String,
    val type: String,
    val valueJson: JsonElement = JsonNull,
    val isTitle: Boolean = false,
    val isCompletion: Boolean = false,
    val extraDataJson: JsonElement = JsonNull
) {
    val value: Any? get() = when(valueJson) {
        is JsonPrimitive -> {
            if (valueJson.isString) valueJson.content
            else if (valueJson.booleanOrNull != null) valueJson.boolean
            else valueJson.doubleOrNull
        }
        else -> null
    }
    
    val displayValue: String get() = value?.toString() ?: ""

    val extraData: Any? get() = when(extraDataJson) {
        is JsonPrimitive -> {
            if (extraDataJson.isString) extraDataJson.content
            else if (extraDataJson.booleanOrNull != null) extraDataJson.boolean
            else extraDataJson.doubleOrNull
        }
        is JsonArray -> extraDataJson.map { (it as? JsonPrimitive)?.content ?: it.toString() }
        else -> null
    }

    val multiSelect: List<SelectOption> get() = try {
        Json.decodeFromJsonElement<List<SelectOption>>(extraDataJson)
    } catch (e: Exception) {
        emptyList()
    }

    val select: SelectOption? get() = try {
        Json.decodeFromJsonElement<SelectOption>(extraDataJson)
    } catch (e: Exception) {
        null
    }
    
    val date: NotionDate? get() = try {
        Json.decodeFromJsonElement<NotionDate>(extraDataJson)
    } catch (e: Exception) {
        null
    }
}

@Serializable
data class CalendarEvent(
    val id: String,
    val title: String,
    val startDate: String, // Keep as String for serialization, but we'll use localDate for logic
    val endDate: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val location: String? = null,
    val description: String? = null,
    val color: Int,
    val sourceName: String
) {
    val localDate: LocalDate? get() = try { LocalDate.parse(startDate) } catch(e: Exception) { null }
    val localEndDate: LocalDate? get() = try { endDate?.let { LocalDate.parse(it) } } catch(e: Exception) { null }
    val localStartTime: LocalTime? get() = try { startTime?.let { LocalTime.parse(it) } } catch(e: Exception) { null }
    val localEndTime: LocalTime? get() = try { endTime?.let { LocalTime.parse(it) } } catch(e: Exception) { null }
}

fun Any?.toJsonElement(): JsonElement {
    if (this == null) return JsonNull
    if (this is JsonElement) return this
    
    return when (this) {
        is String -> JsonPrimitive(this)
        is Number -> JsonPrimitive(this)
        is Boolean -> JsonPrimitive(this)
        is Iterable<*> -> buildJsonArray {
            forEach { add(it.toJsonElement()) }
        }
        is Map<*, *> -> buildJsonObject {
            forEach { (key, value) -> put(key.toString(), value.toJsonElement()) }
        }
        is NotionDate -> buildJsonObject {
            put("start", this@toJsonElement.start.toJsonElement())
            put("end", this@toJsonElement.end.toJsonElement())
            put("time_zone", this@toJsonElement.time_zone.toJsonElement())
        }
        is SelectOption -> buildJsonObject {
            put("name", this@toJsonElement.name.toJsonElement())
            put("color", this@toJsonElement.color.toJsonElement())
        }
        is Status -> buildJsonObject {
            put("name", this@toJsonElement.name.toJsonElement())
        }
        is Person -> buildJsonObject {
            put("id", this@toJsonElement.id.toJsonElement())
            put("name", this@toJsonElement.name.toJsonElement())
            put("avatar_url", this@toJsonElement.avatarUrl.toJsonElement())
        }
        else -> JsonPrimitive(this.toString())
    }
}
