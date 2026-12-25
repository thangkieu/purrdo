package com.thangkieu.tick.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TickDao {
    @Query("SELECT * FROM tasks ORDER BY CASE WHEN dueDate IS NULL THEN 1 ELSE 0 END, dueDate, CASE WHEN dueMinute IS NULL THEN 1 ELSE 0 END, dueMinute, createdAt")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks")
    suspend fun allTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun task(id: Long): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long)

    // Two phones can add a subtask at the same place, so the shared id settles the order the same way on both.
    @Query("SELECT * FROM subtasks ORDER BY taskId, position, uid")
    fun observeSubtasks(): Flow<List<SubtaskEntity>>

    @Query("SELECT * FROM subtasks ORDER BY taskId, position, uid")
    suspend fun allSubtasks(): List<SubtaskEntity>

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY position, uid")
    suspend fun subtasksOf(taskId: Long): List<SubtaskEntity>

    @Query("SELECT * FROM subtasks WHERE id = :id")
    suspend fun subtask(id: Long): SubtaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtasks(subtasks: List<SubtaskEntity>)

    @Update
    suspend fun updateSubtask(subtask: SubtaskEntity)

    @Query("DELETE FROM subtasks WHERE id = :id")
    suspend fun deleteSubtask(id: Long)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubtasksOf(taskId: Long)

    @Query("DELETE FROM subtasks")
    suspend fun deleteAllSubtasks()

    @Query("SELECT * FROM lists ORDER BY position, id")
    fun observeLists(): Flow<List<ListEntity>>

    @Query("SELECT * FROM lists ORDER BY position, id")
    suspend fun allLists(): List<ListEntity>

    @Query("SELECT * FROM lists WHERE id = :id")
    suspend fun list(id: Long): ListEntity?

    @Query("SELECT * FROM gone")
    suspend fun allGone(): List<GoneEntity>

    @Query("SELECT at FROM gone WHERE uid = :uid")
    suspend fun goneAt(uid: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markGone(gone: List<GoneEntity>)

    @Query("DELETE FROM gone WHERE uid IN (:uids)")
    suspend fun forgetGone(uids: List<String>)

    @Query("SELECT COALESCE(MAX(position), 0) FROM lists")
    suspend fun maxListPosition(): Int

    @Insert
    suspend fun insertList(list: ListEntity): Long

    @Update
    suspend fun updateList(list: ListEntity)

    @Query("UPDATE tasks SET listId = NULL WHERE listId = :id")
    suspend fun clearList(id: Long)

    @Query("DELETE FROM lists WHERE id = :id")
    suspend fun deleteListRow(id: Long)

    @Query("DELETE FROM tasks")
    suspend fun deleteAllTasks()

    @Query("DELETE FROM lists")
    suspend fun deleteAllLists()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLists(lists: List<ListEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<TaskEntity>)
}
