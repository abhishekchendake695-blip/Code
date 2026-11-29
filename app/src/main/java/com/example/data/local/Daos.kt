package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CodingProjectDao {
    @Query("SELECT * FROM coding_projects ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CodingProjectEntity>>

    @Query("SELECT COUNT(*) FROM coding_projects")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: CodingProjectEntity): Long

    @Update
    suspend fun update(project: CodingProjectEntity)

    @Query("DELETE FROM coding_projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChatSessionDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ChatSessionEntity>>

    @Query("SELECT COUNT(*) FROM chat_sessions")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET providerId = :providerId, modelId = :modelId, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateModel(sessionId: Long, providerId: String, modelId: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :sessionId")
    suspend fun updateTitle(sessionId: Long, title: String, updatedAt: Long)

    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAt ASC, id ASC")
    fun observeForSession(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId")
    suspend fun clearSession(sessionId: Long)
}

@Dao
interface ServerEnvironmentDao {
    @Query("SELECT * FROM server_environments ORDER BY id ASC")
    fun observeAll(): Flow<List<ServerEnvironmentEntity>>

    @Query("SELECT COUNT(*) FROM server_environments")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(env: ServerEnvironmentEntity): Long

    @Update
    suspend fun update(env: ServerEnvironmentEntity)

    @Query("DELETE FROM server_environments WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MilestoneDao {
    @Query("SELECT * FROM project_milestones WHERE projectId = :projectId ORDER BY sortOrder ASC, id ASC")
    fun observeForProject(projectId: Long): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM project_milestones ORDER BY projectId ASC, sortOrder ASC")
    fun observeAll(): Flow<List<MilestoneEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(milestones: List<MilestoneEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(milestone: MilestoneEntity): Long

    @Update
    suspend fun update(milestone: MilestoneEntity)
}

@Dao
interface PipelineRunDao {
    @Query("SELECT * FROM pipeline_runs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<PipelineRunEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(run: PipelineRunEntity): Long
}

@Dao
interface PromptSnippetDao {
    @Query("SELECT * FROM prompt_snippets ORDER BY isBuiltIn DESC, createdAt DESC")
    fun observeAll(): Flow<List<PromptSnippetEntity>>

    @Query("SELECT COUNT(*) FROM prompt_snippets")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(snippets: List<PromptSnippetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snippet: PromptSnippetEntity): Long

    @Query("DELETE FROM prompt_snippets WHERE id = :id")
    suspend fun deleteById(id: Long)
}
