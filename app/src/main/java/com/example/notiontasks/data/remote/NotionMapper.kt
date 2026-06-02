package com.example.notiontasks.data.remote

import com.example.notiontasks.data.*
import kotlinx.serialization.json.JsonElement
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotionMapper @Inject constructor() {

    fun mapResponseToTasks(response: NotionResponse, databaseId: String = ""): List<Task> {
        val firstResult = response.results.firstOrNull()
        val completionCheckboxName = firstResult?.properties?.keys?.find { 
            firstResult.properties[it]?.type == "checkbox"
        }

        return response.results.map { page ->
            page.toDomainTask(completionCheckboxName, databaseId)
        }
    }

    private fun NotionPage.toDomainTask(completionCheckboxName: String?, databaseId: String = ""): Task {
        val allProps = mutableMapOf<String, TaskProperty>()
        var title = "Sans titre"
        var isCompleted = false
        
        properties.forEach { (name, prop) ->
            val isTitle = prop.type == "title"
            val isCompletion = name == completionCheckboxName

            var extraData: Any? = null
            val value: Any? = when (prop.type) {
                "title" -> {
                    val t = prop.title?.firstOrNull()?.plainText
                    if (t != null) title = t
                    t
                }
                "checkbox" -> {
                    val c = prop.checkbox ?: false
                    if (isCompletion) isCompleted = c
                    c
                }
                "rich_text" -> prop.richText?.firstOrNull()?.plainText
                "date" -> {
                    extraData = prop.date
                    prop.date?.start
                }
                "number" -> prop.number
                "select" -> {
                    extraData = prop.select
                    prop.select?.name
                }
                "multi_select" -> {
                    extraData = prop.multiSelect
                    prop.multiSelect?.joinToString(", ") { it.name }
                }
                "status" -> {
                    extraData = prop.status
                    prop.status?.name
                }
                "people" -> {
                    extraData = prop.people
                    prop.people?.joinToString(", ") { it.name ?: "Utilisateur" }
                }
                else -> null
            }
            
            allProps[name] = TaskProperty(
                name = name,
                type = prop.type,
                valueJson = value.toJsonElement(),
                isTitle = isTitle,
                isCompletion = isCompletion,
                extraDataJson = extraData.toJsonElement()
            )
        }
            
        return Task(
            id = id, 
            title = title, 
            isCompleted = isCompleted,
            databaseId = databaseId,
            allProperties = allProps,
            lastRemoteSync = System.currentTimeMillis()
        )
    }
}
