package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val cloudId: String = "",
    val title: String,
    val note: String = "",
    val dueDate: String = LocalDay.today(),
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val completedDate: String? = null,
    val reminderTimeMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)
