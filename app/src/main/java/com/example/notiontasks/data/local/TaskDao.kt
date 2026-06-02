package com.example.notiontasks.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
abstract class TaskDao {
    @Query("SELECT * FROM tasks WHERE databaseId = :databaseId AND isDeleted = 0 ORDER BY `order` ASC")
    abstract fun getTasksForDatabase(databaseId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isDeleted = 0 ORDER BY `order` ASC")
    abstract fun getAllTasks(): Flow<List<TaskEntity>>

    @Query("""
        SELECT * FROM tasks 
        WHERE isDeleted = 0 
        AND (
            allProperties LIKE '%' || :today || '%' 
            OR allProperties LIKE '%' || :tomorrow || '%'
        )
    """)
    abstract fun getPlanningTasksFlow(today: String, tomorrow: String): Flow<List<TaskEntity>>

    @Query("""
        SELECT * FROM tasks 
        WHERE isDeleted = 0 
        AND (
            allProperties LIKE '%' || :today || '%' 
            OR allProperties LIKE '%' || :tomorrow || '%'
        )
    """)
    abstract suspend fun getPlanningTasksSync(today: String, tomorrow: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isDeleted = 1 ORDER BY lastSynced DESC")
    abstract fun getDeletedTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId LIMIT 1")
    abstract suspend fun getTaskById(taskId: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE pendingSync = 1")
    abstract suspend fun getPendingTasks(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertTasks(tasks: List<TaskEntity>): List<Long>

    @Query("UPDATE tasks SET isDeleted = 1, pendingSync = 1 WHERE id = :taskId")
    abstract suspend fun markForDeletion(taskId: String): Int

    @Query("UPDATE tasks SET isDeleted = 0, pendingSync = 1 WHERE id = :taskId")
    abstract suspend fun restoreTask(taskId: String): Int

    @Query("DELETE FROM tasks WHERE id = :taskId")
    abstract suspend fun deleteTaskPermanently(taskId: String): Int

    @Query("DELETE FROM tasks WHERE databaseId = :databaseId")
    abstract suspend fun clearDatabase(databaseId: String): Int
}
