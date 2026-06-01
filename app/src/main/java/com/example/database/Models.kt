package com.example.database

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reply_templates")
data class ReplyTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val promptInstructions: String,
    val isDefault: Boolean = false,
    val description: String = ""
)

@Entity(tableName = "auto_reply_history")
data class AutoReplyHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactName: String,
    val incomingMessage: String,
    val aiReply: String,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String, // "SUCCESS" or "FAILED"
    val errorMessage: String? = null
)

@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val isAutoResponderActive: Boolean = true,
    val selectedTemplateId: Long = 1,
    val schedulingEnabled: Boolean = false,
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val endHour: Int = 18,
    val endMinute: Int = 0,
    val responseDelaySec: Int = 2, // Default response delay
    val customSystemInstruction: String = ""
)

@Dao
interface AutoLinkDao {
    @Query("SELECT * FROM reply_templates ORDER BY id ASC")
    fun getAllTemplatesFlow(): Flow<List<ReplyTemplate>>

    @Query("SELECT * FROM reply_templates ORDER BY id ASC")
    suspend fun getAllTemplates(): List<ReplyTemplate>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: ReplyTemplate): Long

    @Update
    suspend fun updateTemplate(template: ReplyTemplate)

    @Query("DELETE FROM reply_templates WHERE id = :id AND isDefault = 0")
    suspend fun deleteTemplateById(id: Long)

    @Query("SELECT * FROM reply_templates WHERE id = :id LIMIT 1")
    suspend fun getTemplateById(id: Long): ReplyTemplate?

    @Query("SELECT * FROM auto_reply_history ORDER BY timestamp DESC LIMIT 50")
    fun getHistoryFlow(): Flow<List<AutoReplyHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: AutoReplyHistory): Long

    @Query("DELETE FROM auto_reply_history")
    suspend fun clearHistory()

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): AppSettings?

    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    fun getSettingsFlow(): Flow<AppSettings?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: AppSettings)
}

@Database(entities = [ReplyTemplate::class, AutoReplyHistory::class, AppSettings::class], version = 1, exportSchema = false)
abstract class AutoLinkDatabase : RoomDatabase() {
    abstract fun dao(): AutoLinkDao

    companion object {
        @Volatile
        private var INSTANCE: AutoLinkDatabase? = null

        fun getDatabase(context: Context): AutoLinkDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AutoLinkDatabase::class.java,
                    "autolink_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
