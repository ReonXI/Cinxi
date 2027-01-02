package com.cinxi.app.features.messaging.data.local.conversationSettings

import androidx.room.Dao
import androidx.room.MapColumn
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class CoverRow(val threadId:Long,val wallpaper:String,val wallpaperBlurIntensity:Int,val color:Int)

@Dao
interface ConversationSettingsDao {
    @Query("SELECT threadId, wallpaper, wallpaperBlurIntensity, color FROM conversationsettingsentity WHERE wallpaper != '' OR color != -1")
    fun covers(): Flow<List<CoverRow>>


    @Query("UPDATE conversationsettingsentity SET color=:color WHERE threadId=:id")
    suspend fun updateColor(id: Long, color: Int)

    @Query("UPDATE conversationsettingsentity SET wallpaperBlurIntensity=:blur WHERE threadId=:id AND wallpaper=:expected")
    suspend fun updateBlur(id: Long, expected: String, blur: Int)

    @Query("UPDATE conversationsettingsentity SET wallpaper=:replacement WHERE threadId=:id AND wallpaper=:expected")
    suspend fun replaceWallpaper(id: Long, expected: String, replacement: String): Int

    @Query("SELECT COUNT(*) FROM conversationsettingsentity WHERE wallpaper=:path")
    suspend fun wallpaperReferences(path: String): Int

    @Query("INSERT OR IGNORE INTO conversationsettingsentity (threadId, draft, wallpaper, wallpaperBlurIntensity, color) VALUES (:threadId, '', '', 0, -1)")
    suspend fun insertIfMissing(threadId: Long)

    @Query("UPDATE conversationsettingsentity SET draft = :draft WHERE threadId = :threadId AND (draft = :expected OR draft = :draft)")
    suspend fun replaceDraft(threadId: Long, expected: String, draft: String): Int

    @Transaction
    suspend fun saveDraftIfUnchanged(threadId: Long, expected: String, draft: String): Boolean {
        if (threadId <= 0) return false
        insertIfMissing(threadId)
        return replaceDraft(threadId, expected, draft) == 1
    }

    @Query("UPDATE conversationsettingsentity SET draft = '' WHERE threadId = :threadId AND draft = :body")
    suspend fun clearIfUnchanged(threadId: Long, body: String): Int

    @Query("UPDATE conversationsettingsentity SET draft = :body WHERE threadId = :destination AND draft = '' AND EXISTS (SELECT 1 FROM conversationsettingsentity WHERE threadId = :source AND draft = :body)")
    suspend fun claimEmptyDraft(source: Long, destination: Long, body: String): Int

    @Transaction
    suspend fun moveLinkedDraft(source: Long, destination: Long, body: String): Boolean {
        if (source <= 0L || destination <= 0L || source == destination || body.isBlank()) return false
        insertIfMissing(destination)
        if (claimEmptyDraft(source, destination, body) != 1) return false
        check(clearIfUnchanged(source, body) == 1)
        return true
    }

    @Query("UPDATE conversationsettingsentity SET wallpaper=:uri, wallpaperBlurIntensity=:blur, color=:color WHERE threadId=:id AND wallpaper='' AND color=-1")
    suspend fun fillTheme(id: Long, uri: String, blur: Int, color: Int): Int

    @Transaction
    suspend fun restoreTheme(id: Long, uri: String, blur: Int, color: Int): Boolean {
        insertIfMissing(id)
        return fillTheme(id, uri, blur, color) == 1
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