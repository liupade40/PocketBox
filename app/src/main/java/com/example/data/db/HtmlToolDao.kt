package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.HtmlToolEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HtmlToolDao {
    @Query("SELECT * FROM html_tools ORDER BY isPinned DESC, lastOpenedAt DESC, createdAt DESC")
    fun observeAllTools(): Flow<List<HtmlToolEntity>>

    @Query("SELECT * FROM html_tools WHERE id = :toolId LIMIT 1")
    fun observeToolById(toolId: String): Flow<HtmlToolEntity?>

    @Query("SELECT * FROM html_tools WHERE id = :toolId LIMIT 1")
    suspend fun getToolById(toolId: String): HtmlToolEntity?

    @Query("SELECT COUNT(*) FROM html_tools")
    suspend fun getToolCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTool(tool: HtmlToolEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTools(tools: List<HtmlToolEntity>)

    @Update
    suspend fun updateTool(tool: HtmlToolEntity)

    @Query("UPDATE html_tools SET isPinned = :pinned WHERE id = :toolId")
    suspend fun setPinned(toolId: String, pinned: Boolean)

    @Query("UPDATE html_tools SET offlineOnly = :offlineOnly WHERE id = :toolId")
    suspend fun setOfflineOnly(toolId: String, offlineOnly: Boolean)

    @Query("UPDATE html_tools SET allowCorsProxy = :allowCorsProxy, offlineOnly = CASE WHEN :allowCorsProxy = 1 THEN 0 ELSE offlineOnly END WHERE id = :toolId")
    suspend fun setAllowCorsProxy(toolId: String, allowCorsProxy: Boolean)

    @Query("UPDATE html_tools SET lastOpenedAt = :openedAt, openCount = openCount + 1 WHERE id = :toolId")
    suspend fun recordToolOpen(toolId: String, openedAt: Long)

    @Query("UPDATE html_tools SET fileSizeBytes = :sizeBytes, fileCount = :fileCount WHERE id = :toolId")
    suspend fun updateStorageStats(toolId: String, sizeBytes: Long, fileCount: Int)

    @Query("DELETE FROM html_tools WHERE id = :toolId")
    suspend fun deleteToolById(toolId: String)
}
