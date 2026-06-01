package com.example.database

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "auto_reply_rules")
data class AutoReplyRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val incomingTrigger: String,
    val replyContent: String,
    val isExactMatch: Boolean = false // false means "Contains" match
)

@Entity(tableName = "auto_reply_history")
data class AutoReplyHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contactName: String,
    val incomingMessage: String,
    val replySent: String,
    val timestamp: Long = System.currentTimeMillis(),
    val status: String, // "SUCCESS" or "FAILED"
    val errorMessage: String? = null,
    val sourceApp: String = "WhatsApp" // WhatsApp, Telegram, WhatsApp Business
)

@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val isAutoResponderActive: Boolean = true,
    val targetAudience: String = "BOTH", // "CONTACTS", "GROUPS", "BOTH"
    val appWhatsApp: Boolean = true,
    val appWhatsAppBusiness: Boolean = true,
    val appTelegram: Boolean = true,
    val appendSignature: Boolean = true,
    val schedulingEnabled: Boolean = false,
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val endHour: Int = 18,
    val endMinute: Int = 0,
    val responseDelaySec: Int = 2
)

@Dao
interface AutoLinkDao {
    @Query("SELECT * FROM auto_reply_rules ORDER BY id DESC")
    fun getAllRulesFlow(): Flow<List<AutoReplyRule>>

    @Query("SELECT * FROM auto_reply_rules ORDER BY id DESC")
    suspend fun getAllRules(): List<AutoReplyRule>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: AutoReplyRule): Long

    @Query("DELETE FROM auto_reply_rules WHERE id = :id")
    suspend fun deleteRuleById(id: Long)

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

@Database(entities = [AutoReplyRule::class, AutoReplyHistory::class, AppSettings::class], version = 2, exportSchema = false)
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
