package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.api.GeminiApiClient
import com.example.database.AutoLinkDatabase
import com.example.database.AutoReplyHistory
import kotlinx.coroutines.*
import java.util.*

class WhatsAppNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // Refractory period to prevent infinite feedback reply loops (30 seconds)
    private val lastRepliedTime = mutableMapOf<String, Long>()
    private val REFRACTORY_PERIOD_MS = 30000L

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        
        // Filter WhatsApp or WhatsApp Business messages
        if (packageName != "com.whatsapp" && packageName != "com.whatsapp.w4b") {
            return
        }

        val extras = sbn.notification.extras ?: return
        val sender = extras.getString(Notification.EXTRA_TITLE) ?: ""
        val message = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        // Filter system noise, empty messages, or group events
        if (sender.isEmpty() || message.isEmpty() || 
            sender == "WhatsApp" || 
            sender.contains("Unread messages") ||
            message.contains("Incoming voice call") ||
            message.contains("Incoming video call") ||
            message.contains("Missed voice call") ||
            message.contains("Missed video call")
        ) {
            return
        }

        // Avoid infinite reply loops by checking refractory period
        val now = System.currentTimeMillis()
        val lastTime = lastRepliedTime[sender] ?: 0L
        if (now - lastTime < REFRACTORY_PERIOD_MS) {
            Log.d("AutoLinkAI", "Skipping reply to $sender - currently in refractory period")
            return
        }

        serviceScope.launch {
            try {
                val db = AutoLinkDatabase.getDatabase(applicationContext)
                val dao = db.dao()
                val settings = dao.getSettings() ?: return@launch

                // 1. Check if auto responder is globally toggled on
                if (!settings.isAutoResponderActive) {
                    return@launch
                }

                // 2. Check if scheduling is active and we are within bounds
                if (settings.schedulingEnabled) {
                    if (!isWithinHours(
                            settings.startHour, settings.startMinute,
                            settings.endHour, settings.endMinute
                        )) {
                        Log.d("AutoLinkAI", "Outside scheduled active responder hours. Skipping reply.")
                        return@launch
                    }
                }

                // Find reply action containing RemoteInput
                val actions = sbn.notification.actions ?: return@launch
                val replyAction = actions.firstOrNull { action ->
                    action.remoteInputs != null && action.remoteInputs.any { it.resultKey != null }
                } ?: return@launch

                // Record this attempt so we don't spam while generating
                lastRepliedTime[sender] = now

                // Select current template instructions
                val template = dao.getTemplateById(settings.selectedTemplateId)
                val templatePrompt = template?.promptInstructions ?: "Be a helpful and warm personal responder assistant."

                // 3. User configured optional custom response delay
                if (settings.responseDelaySec > 0) {
                    delay(settings.responseDelaySec * 1000L)
                }

                // 4. Generate reply using Gemini AI
                val aiReplyContent = try {
                    GeminiApiClient.generateAutoReply(
                        incomingMessage = message,
                        contactName = sender,
                        templateInstruction = templatePrompt,
                        customInstruction = settings.customSystemInstruction
                    )
                } catch (e: Exception) {
                    "Error: Unable to generate AI reply (${e.localizedMessage})"
                }

                if (aiReplyContent.startsWith("Error:")) {
                    // Log failure to history
                    dao.insertHistory(
                        AutoReplyHistory(
                            contactName = sender,
                            incomingMessage = message,
                            aiReply = aiReplyContent,
                            status = "FAILED",
                            errorMessage = aiReplyContent
                        )
                    )
                    return@launch
                }

                // 5. Send programmatic direct reply back to WhatsApp notification
                val remoteInputs = replyAction.remoteInputs!!
                val resultKey = remoteInputs.first { it.resultKey != null }.resultKey
                
                val resultsBundle = Bundle().apply {
                    putCharSequence(resultKey, aiReplyContent)
                }
                
                val replyIntent = Intent()
                RemoteInput.addResultsToIntent(remoteInputs, replyIntent, resultsBundle)
                
                replyAction.actionIntent.send(applicationContext, 0, replyIntent)
                Log.d("AutoLinkAI", "Successfully dispatched auto reply to $sender: $aiReplyContent")

                // 6. Save log to history
                dao.insertHistory(
                    AutoReplyHistory(
                        contactName = sender,
                        incomingMessage = message,
                        aiReply = aiReplyContent,
                        status = "SUCCESS"
                    )
                )

            } catch (e: Exception) {
                Log.e("AutoLinkAI", "Failed to auto respond", e)
            }
        }
    }

    private fun isWithinHours(startH: Int, startM: Int, endH: Int, endM: Int): Boolean {
        val calendar = Calendar.getInstance()
        val currentH = calendar.get(Calendar.HOUR_OF_DAY)
        val currentM = calendar.get(Calendar.MINUTE)
        
        val currentMinutes = currentH * 60 + currentM
        val startMinutes = startH * 60 + startM
        val endMinutes = endH * 60 + endM
        
        return if (startMinutes <= endMinutes) {
            currentMinutes in startMinutes..endMinutes
        } else {
            // Over midnight (e.g. 21:00 to 07:00)
            currentMinutes >= startMinutes || currentMinutes <= endMinutes
        }
    }
}
