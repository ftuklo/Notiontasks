package com.example.notiontasks.domain

import com.example.notiontasks.data.TaskProperty
import com.example.notiontasks.data.toJsonElement
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Represent a request to create or update a Notion task with domain-specific validation.
 */
data class TaskDraft(
    val title: String,
    val properties: Map<String, TaskPropertyUpdate> = emptyMap()
)

sealed class TaskPropertyUpdate {
    abstract val name: String
    abstract fun toTaskProperty(): TaskProperty

    data class Title(override val name: String, val value: String) : TaskPropertyUpdate() {
        override fun toTaskProperty() = TaskProperty(name, "title", value.toJsonElement(), isTitle = true)
    }

    data class Status(override val name: String, val value: String) : TaskPropertyUpdate() {
        override fun toTaskProperty() = TaskProperty(name, "status", value.toJsonElement())
    }

    data class Date(override val name: String, val start: String, val end: String? = null) : TaskPropertyUpdate() {
        override fun toTaskProperty() = TaskProperty(
            name = name,
            type = "date",
            valueJson = start.toJsonElement(),
            extraDataJson = buildJsonObject {
                put("start", start)
                if (end != null) put("end", end)
            }
        )
    }

    data class Checkbox(override val name: String, val checked: Boolean) : TaskPropertyUpdate() {
        override fun toTaskProperty() = TaskProperty(name, "checkbox", checked.toJsonElement())
    }
}
