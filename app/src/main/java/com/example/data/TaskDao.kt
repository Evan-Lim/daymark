package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY createdAtMillis DESC")
    fun observeAllTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 ORDER BY dueDate ASC, createdAtMillis DESC")
    fun getUncheckedTasksSync(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND dueDate <= :today ORDER BY dueDate ASC, createdAtMillis DESC")
    fun getActiveTasksForWidgetSync(today: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND dueDate < :today ORDER BY dueDate ASC, createdAtMillis DESC")
    fun getOverdueTasksSync(today: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: Long): TaskEntity?

    @Query("SELECT * FROM tasks WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getTaskByCloudId(cloudId: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND reminderTimeMillis IS NOT NULL AND reminderTimeMillis > :nowMillis")
    suspend fun getFutureReminderTasks(nowMillis: Long): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: TaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Update
    suspend fun updateTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Query("DELETE FROM tasks WHERE isCompleted = 1 AND completedDate IS NOT NULL AND completedDate < :today")
    suspend fun clearPastCompletedTasks(today: String)

    @Query("DELETE FROM tasks")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAllTasks(tasks: List<TaskEntity>) {
        clearAll()
        if (tasks.isNotEmpty()) {
            insertAll(tasks)
        }
    }
}
