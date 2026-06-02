package com.example.notiontasks.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.notiontasks.data.Task
import com.example.notiontasks.data.TaskProperty

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val isCompleted: Boolean,
    val allProperties: Map<String, TaskProperty>,
    val lastSynced: Long,
    val lastRemoteSync: Long,
    val order: Int,
    val databaseId: String,
    val pendingSync: Boolean = false,
    val isDeleted: Boolean = false
)

fun TaskEntity.toDomain(): Task = Task(
    id = id,
    title = title,
    isCompleted = isCompleted,
    databaseId = databaseId,
    allProperties = allProperties,
    lastSynced = lastSynced,
    lastRemoteSync = lastRemoteSync,
    order = order
)

fun Task.toEntity(databaseId: String, pendingSync: Boolean = false, isDeleted: Boolean = false): TaskEntity = TaskEntity(
    id = id,
    title = title,
    isCompleted = isCompleted,
    allProperties = allProperties,
    lastSynced = lastSynced,
    lastRemoteSync = lastRemoteSync,
    order = order,
    databaseId = databaseId,
    pendingSync = pendingSync,
    isDeleted = isDeleted
)
