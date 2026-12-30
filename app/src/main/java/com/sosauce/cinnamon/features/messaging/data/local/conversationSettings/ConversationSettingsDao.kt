package com.sosauce.cinnamon.features.messaging.data.local.conversationSettings

import androidx.room.Dao
import androidx.room.MapColumn
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class CoverRow(val threadId:Long,val wallpaper:String,val wallpaperBlurIntensity:Int,val color:Int)

@Dao
interface ConversationSettingsDao {
    @Query("SELECT threadId, wallpaper, wallpaperBlurIntensity, color FROM conversationsettingsentity WHERE wallpaper != '' OR color != -1")
    fun covers(): Flow<List<CoverRow>>


    @Upsert
    suspend fun upsertConversation(conversationSettingsEntity: ConversationSettingsEntity)

    @Query("INSERT OR IGNORE INTO conversationsettingsentity (threadId, draft, wallpaper, wallpaperBlurIntensity, color) VALUES (:threadId, '', '', 0, -1)")
    suspend fun insertIfMissing(threadId: Long)

    @Query("UPDATE conversationsettingsentity SET draft = :draft WHERE threadId = :threadId")
    suspend fun setDraft(threadId: Long, draft: String)

    @Query("UPDATE conversationsettingsentity SET draft = '' WHERE threadId = :threadId AND draft = :body")
    suspend fun clearIfUnchanged(threadId: Long, body: String)

    @Transaction
    suspend fun upsertDraft(threadId: Long, draft: String) {
        insertIfMissing(threadId)
        setDraft(threadId, draft)
    }

    @Query("SELECT * FROM conversationsettingsentity WHERE threadId = :threadId LIMIT 1")
    fun getConversationSettings(threadId: Long): Flow<ConversationSettingsEntity?>

    @Query("SELECT threadId, draft FROM conversationsettingsentity")
    fun getAllDrafts(): Flow<Map<@MapColumn(columnName = "threadId") Long, @MapColumn(columnName = "draft") String>>

    @Query("SELECT draft FROM conversationsettingsentity WHERE :threadId = threadId LIMIT 1")
    fun getDraftForThread(threadId: Long): Flow<String?>

    @Query("SELECT draft FROM conversationsettingsentity WHERE :threadId = threadId")
    fun getDraftForThreadOneShot(threadId: Long): String?

}