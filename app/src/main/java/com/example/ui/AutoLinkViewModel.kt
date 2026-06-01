package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.database.AutoLinkDatabase
import com.example.database.AppSettings
import com.example.database.AutoReplyHistory
import com.example.database.AutoReplyRule
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class AutoLinkViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AutoLinkDatabase.getDatabase(application)
    private val dao = db.dao()

    // Exposed Flows
    val rulesFlow: Flow<List<AutoReplyRule>> = dao.getAllRulesFlow()
    val historyFlow: Flow<List<AutoReplyHistory>> = dao.getHistoryFlow()
    val settingsFlow: Flow<AppSettings?> = dao.getSettingsFlow()

    private val _isSettingsLoading = MutableStateFlow(true)
    val isSettingsLoading = _isSettingsLoading.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                preseedDatabase()
            } finally {
                _isSettingsLoading.value = false
            }
        }
    }

    private suspend fun preseedDatabase() {
        // Preseed initial rules
        val existingRules = dao.getAllRules()
        if (existingRules.isEmpty()) {
            val defaults = listOf(
                AutoReplyRule(
                    incomingTrigger = "Hi",
                    replyContent = "Hello! 👋 I am currently busy, but I'll get back to you as soon as possible.",
                    isExactMatch = false
                ),
                AutoReplyRule(
                    incomingTrigger = "status",
                    replyContent = "Update: Currently in a meeting until 5:00 PM.",
                    isExactMatch = false
                ),
                AutoReplyRule(
                    incomingTrigger = "help",
                    replyContent = "Commands available:\n- status\n- info\n- Hi",
                    isExactMatch = true
                )
            )
            for (rule in defaults) {
                dao.insertRule(rule)
            }
        }

        val settings = dao.getSettings()
        if (settings == null) {
            dao.saveSettings(AppSettings())
        }
    }

    fun toggleAutoResponder(active: Boolean) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(isAutoResponderActive = active))
        }
    }

    fun updateTargetAudience(audience: String) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(targetAudience = audience))
        }
    }

    fun toggleAppWhatsApp(enabled: Boolean) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(appWhatsApp = enabled))
        }
    }

    fun toggleAppWhatsAppBusiness(enabled: Boolean) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(appWhatsAppBusiness = enabled))
        }
    }

    fun toggleAppTelegram(enabled: Boolean) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(appTelegram = enabled))
        }
    }

    fun toggleAppendSignature(enabled: Boolean) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(appendSignature = enabled))
        }
    }

    fun toggleScheduling(enabled: Boolean) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(schedulingEnabled = enabled))
        }
    }

    fun updateScheduleTimes(startH: Int, startM: Int, endH: Int, endM: Int) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(
                current.copy(
                    startHour = startH,
                    startMinute = startM,
                    endHour = endH,
                    endMinute = endM
                )
            )
        }
    }

    fun updateDelaySeconds(seconds: Int) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(responseDelaySec = seconds))
        }
    }

    fun addNewRule(trigger: String, reply: String, isExact: Boolean) {
        viewModelScope.launch {
            dao.insertRule(
                AutoReplyRule(
                    incomingTrigger = trigger,
                    replyContent = reply,
                    isExactMatch = isExact
                )
            )
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch {
            dao.deleteRuleById(id)
        }
    }

    fun clearLogHistory() {
        viewModelScope.launch {
            dao.clearHistory()
        }
    }

    fun simulateTestIncomingMessage(context: Context, contact: String, message: String, isGroup: Boolean, sourceApp: String) {
        viewModelScope.launch {
            try {
                val currentSettings = dao.getSettings() ?: AppSettings()
                
                // Validate app activation
                val appAllowed = when (sourceApp) {
                    "WhatsApp" -> currentSettings.appWhatsApp
                    "WhatsApp Business" -> currentSettings.appWhatsAppBusiness
                    "Telegram" -> currentSettings.appTelegram
                    else -> false
                }
                if (!appAllowed) {
                    dao.insertHistory(
                        AutoReplyHistory(
                            contactName = contact,
                            incomingMessage = message,
                            replySent = "Skipped: $sourceApp is disabled in settings.",
                            status = "FAILED",
                            errorMessage = "$sourceApp is disabled",
                            sourceApp = sourceApp
                        )
                    )
                    return@launch
                }

                // Validate target audience
                val target = currentSettings.targetAudience
                val audienceAllowed = when (target) {
                    "CONTACTS" -> !isGroup
                    "GROUPS" -> isGroup
                    "BOTH" -> true
                    else -> true
                }
                if (!audienceAllowed) {
                    dao.insertHistory(
                        AutoReplyHistory(
                            contactName = contact,
                            incomingMessage = message,
                            replySent = "Skipped: Filter is set to '$target' (Message is ${if (isGroup) "Group" else "Direct Code"}).",
                            status = "FAILED",
                            errorMessage = "Audience filter mismatch",
                            sourceApp = sourceApp
                        )
                    )
                    return@launch
                }

                // Look up matching rule
                val rules = dao.getAllRules()
                val matchedRule = rules.firstOrNull { rule ->
                    val trigger = rule.incomingTrigger.trim()
                    val incoming = message.trim()
                    if (rule.isExactMatch) {
                        incoming.equals(trigger, ignoreCase = true)
                    } else {
                        incoming.contains(trigger, ignoreCase = true)
                    }
                }

                if (matchedRule == null) {
                    dao.insertHistory(
                        AutoReplyHistory(
                            contactName = contact,
                            incomingMessage = message,
                            replySent = "No match: Checked ${rules.size} trigger rules.",
                            status = "FAILED",
                            errorMessage = "No matching trigger rule found.",
                            sourceApp = sourceApp
                        )
                    )
                    return@launch
                }

                var finalReplyContent = matchedRule.replyContent
                if (currentSettings.appendSignature) {
                    finalReplyContent += "\n\nPowered by AutoLinkAI"
                }

                // Log success
                dao.insertHistory(
                    AutoReplyHistory(
                        contactName = contact,
                        incomingMessage = message,
                        replySent = finalReplyContent,
                        status = "SUCCESS",
                        sourceApp = sourceApp
                    )
                )

            } catch (e: Exception) {
                dao.insertHistory(
                    AutoReplyHistory(
                        contactName = contact,
                        incomingMessage = message,
                        replySent = "Simulation execution error",
                        status = "FAILED",
                        errorMessage = e.localizedMessage,
                        sourceApp = sourceApp
                    )
                )
            }
        }
    }
}
