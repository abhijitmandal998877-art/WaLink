package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.database.AutoLinkDatabase
import com.example.database.AppSettings
import com.example.database.AutoReplyHistory
import com.example.database.ReplyTemplate
import com.example.api.GeminiApiClient
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class AutoLinkViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AutoLinkDatabase.getDatabase(application)
    private val dao = db.dao()

    // Exposed Flows
    val templatesFlow: Flow<List<ReplyTemplate>> = dao.getAllTemplatesFlow()
    val historyFlow: Flow<List<AutoReplyHistory>> = dao.getHistoryFlow()
    val settingsFlow: Flow<AppSettings?> = dao.getSettingsFlow()

    // Loading flag to show visual transition feedback
    private val _isSettingsLoading = MutableStateFlow(true)
    val isSettingsLoading = _isSettingsLoading.asStateFlow()

    init {
        // Run database initialization tasks
        viewModelScope.launch {
            try {
                preseedDatabase()
            } finally {
                _isSettingsLoading.value = false
            }
        }
    }

    private suspend fun preseedDatabase() {
        val existingTemplates = dao.getAllTemplates()
        if (existingTemplates.isEmpty()) {
            val defaults = listOf(
                ReplyTemplate(
                    name = "💼 Professional",
                    description = "Polite, structured, customer-ready tone.",
                    promptInstructions = "Polite, helpful and conversational helper. Structure reply clearly and answer queries as a professional assistant.",
                    isDefault = true
                ),
                ReplyTemplate(
                    name = "⏳ Away Message",
                    description = "Quick auto reply saying you are currently busy.",
                    promptInstructions = "Politely inform that the user is away and will reply shortly, in a brief and conversational way.",
                    isDefault = true
                ),
                ReplyTemplate(
                    name = "☕ Casual & Friendly",
                    description = "Warm, relaxed with standard texting tones.",
                    promptInstructions = "Reply warmly and casually with standard friendly conversational responses, short and upbeat.",
                    isDefault = true
                ),
                ReplyTemplate(
                    name = "🏴‍☠️ Pirate Mode",
                    description = "A fun automated persona that responds in pirate style.",
                    promptInstructions = "Transform the response into an exciting, pirate-like helper with custom expressions like 'Ahoy', 'Matey', and 'Shiver me timbers'.",
                    isDefault = false
                )
            )
            for (tpl in defaults) {
                dao.insertTemplate(tpl)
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

    fun updateSelectedTemplate(templateId: Long) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(selectedTemplateId = templateId))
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

    fun updateCustomSystemInstruction(instruction: String) {
        viewModelScope.launch {
            val current = dao.getSettings() ?: AppSettings()
            dao.saveSettings(current.copy(customSystemInstruction = instruction))
        }
    }

    fun addNewCustomTemplate(name: String, description: String, prompt: String) {
        viewModelScope.launch {
            dao.insertTemplate(
                ReplyTemplate(
                    name = name,
                    description = description,
                    promptInstructions = prompt,
                    isDefault = false
                )
            )
        }
    }

    fun deleteCustomTemplate(id: Long) {
        viewModelScope.launch {
            val currentSettings = dao.getSettings()
            if (currentSettings?.selectedTemplateId == id) {
                // Return selected back to default first
                dao.saveSettings(currentSettings.copy(selectedTemplateId = 1))
            }
            dao.deleteTemplateById(id)
        }
    }

    fun clearLogHistory() {
        viewModelScope.launch {
            dao.clearHistory()
        }
    }

    // Helper to simulate a test message to prove model connectivity in UI
    fun simulateTestIncomingMessage(context: Context, contact: String, message: String) {
        viewModelScope.launch {
            try {
                val currentSettings = dao.getSettings() ?: AppSettings()
                val selectedTemplate = dao.getTemplateById(currentSettings.selectedTemplateId)
                val templateText = selectedTemplate?.promptInstructions ?: "Conversational."
                
                val aiResponse = GeminiApiClient.generateAutoReply(
                    incomingMessage = message,
                    contactName = contact,
                    templateInstruction = templateText,
                    customInstruction = currentSettings.customSystemInstruction
                )

                // Log to table
                dao.insertHistory(
                    AutoReplyHistory(
                        contactName = contact,
                        incomingMessage = message,
                        aiReply = aiResponse,
                        status = "SUCCESS"
                    )
                )
            } catch (e: Exception) {
                dao.insertHistory(
                    AutoReplyHistory(
                        contactName = contact,
                        incomingMessage = message,
                        aiReply = "Simulated Connection Error",
                        status = "FAILED",
                        errorMessage = e.localizedMessage
                    )
                )
            }
        }
    }
}
