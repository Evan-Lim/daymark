package com.example.data

import kotlinx.coroutines.flow.Flow

class TaskRepository(private val taskDao: TaskDao) {
    val allTasks: Flow<List<TaskEntity>> = taskDao.observeAllTasks()

    suspend fun createTaskForToday(
        title: String,
        note: String = "",
        reminderTimeMillis: Long? = null,
        todayIso: String = LocalDay.today()
    ): TaskEntity {
        val trimmedTitle = title.trim()
        val trimmedNote = note.trim()
        val entity = TaskEntity(
            title = trimmedTitle,
            note = trimmedNote,
            dueDate = todayIso,
            isCompleted = false,
            completedAtMillis = null,
            completedDate = null,
            reminderTimeMillis = reminderTimeMillis,
            createdAtMillis = System.currentTimeMillis()
        )
        val insertedId = taskDao.insertTask(entity)
        return entity.copy(id = insertedId)
    }

    suspend fun updateTaskDetails(
        task: TaskEntity,
        newTitle: String,
        newNote: String,
        newReminderTimeMillis: Long?
    ): TaskEntity {
        val updated = task.copy(
            title = newTitle.trim(),
            note = newNote.trim(),
            reminderTimeMillis = newReminderTimeMillis
        )
        taskDao.updateTask(updated)
        return updated
    }

    suspend fun toggleCompletion(
        taskId: Long,
        nowMillis: Long = System.currentTimeMillis(),
        todayIso: String = LocalDay.fromMillis(nowMillis)
    ): TaskEntity? {
        val existing = taskDao.getTaskById(taskId) ?: return null
        val newCompleted = !existing.isCompleted
        val updated = existing.copy(
            isCompleted = newCompleted,
            completedAtMillis = if (newCompleted) nowMillis else null,
            completedDate = if (newCompleted) todayIso else null
        )
        taskDao.updateTask(updated)
        return updated
    }

    suspend fun markTaskCompleted(
        taskId: Long,
        nowMillis: Long = System.currentTimeMillis(),
        todayIso: String = LocalDay.fromMillis(nowMillis)
    ): TaskEntity? {
        val existing = taskDao.getTaskById(taskId) ?: return null
        if (existing.isCompleted) return existing
        val updated = existing.copy(
            isCompleted = true,
            completedAtMillis = nowMillis,
            completedDate = todayIso
        )
        taskDao.updateTask(updated)
        return updated
    }

    suspend fun moveToToday(task: TaskEntity, todayIso: String = LocalDay.today()): TaskEntity {
        val updated = task.copy(dueDate = todayIso)
        taskDao.updateTask(updated)
        return updated
    }

    suspend fun moveAllOverdueToToday(todayIso: String = LocalDay.today()) {
        val overdue = taskDao.getOverdueTasksSync(todayIso)
        overdue.forEach { task ->
            taskDao.updateTask(task.copy(dueDate = todayIso))
        }
    }

    suspend fun deleteTask(taskId: Long) {
        taskDao.deleteTaskById(taskId)
    }

    suspend fun restoreTask(task: TaskEntity): TaskEntity {
        val id = taskDao.insertTask(task)
        return task.copy(id = id)
    }

    suspend fun clearPastHistory(todayIso: String = LocalDay.today()) {
        taskDao.clearPastCompletedTasks(todayIso)
    }

    suspend fun getFutureReminderTasks(nowMillis: Long = System.currentTimeMillis()): List<TaskEntity> {
        return taskDao.getFutureReminderTasks(nowMillis)
    }

    suspend fun getTaskById(taskId: Long): TaskEntity? = taskDao.getTaskById(taskId)

    fun getActiveTasksForWidgetSync(todayIso: String = LocalDay.today()): List<TaskEntity> {
        return taskDao.getActiveTasksForWidgetSync(todayIso)
    }

    fun getOverdueTasksSync(todayIso: String = LocalDay.today()): List<TaskEntity> {
        return taskDao.getOverdueTasksSync(todayIso)
    }
}
