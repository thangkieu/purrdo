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
