package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.database.AutoLinkDatabase
import com.example.database.AutoReplyHistory
import kotlinx.coroutines.*
import java.util.*

class WhatsAppNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // Refractory period to avoid feedback reply loops (30 seconds)
    private val lastRepliedTime = mutableMapOf<String, Long>()
    private val REFRACTORY_PERIOD_MS = 30000L

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName ?: return
        
        // Define support parameters for requested platforms
        val isWhatsApp = packageName == "com.whatsapp"
        val isWhatsAppBusiness = packageName == "com.whatsapp.w4b"
        val isTelegram = packageName == "org.telegram.messenger"

        if (!isWhatsApp && !isWhatsAppBusiness && !isTelegram) {
            return
        }

        val sourceApp = when {
            isWhatsApp -> "WhatsApp"
            isWhatsAppBusiness -> "WhatsApp Business"
            isTelegram -> "Telegram"
            else -> "WhatsApp"
        }

        val extras = sbn.notification.extras ?: return
        val sender = extras.getString(Notification.EXTRA_TITLE) ?: ""
        val message = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        // Filter system noise, empty messages, or active calls
        if (sender.isEmpty() || message.isEmpty() || 
            sender == "WhatsApp" || 
            sender == "Telegram" ||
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
            Log.d("AutoLinkAI", "Skipping reply to $sender on $sourceApp - currently in refractory period")
            return
        }

        serviceScope.launch {
            try {
                val db = AutoLinkDatabase.getDatabase(applicationContext)
                val dao = db.dao()
                val settings = dao.getSettings() ?: return@launch

                // 1. Is auto responder globally active?
                if (!settings.isAutoResponderActive) {
                    return@launch
                }

                // 2. Is this specific app enabled?
                val appEnabled = when (sourceApp) {
                    "WhatsApp" -> settings.appWhatsApp
                    "WhatsApp Business" -> settings.appWhatsAppBusiness
                    "Telegram" -> settings.appTelegram
                    else -> false
                }
                if (!appEnabled) {
                    return@launch
                }

                // 3. Is the recipient filter configured (Only Contacts, Only Groups, Both)?
                val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION) || 
                              extras.containsKey("android.isGroupConversation") ||
                              sender.contains(" @ ") // Simple backup heuristic for some old frameworks

                val audienceMatches = when (settings.targetAudience) {
                    "CONTACTS" -> !isGroup
                    "GROUPS" -> isGroup
                    "BOTH" -> true
                    else -> true
                }
                if (!audienceMatches) {
                    Log.d("AutoLinkAI", "Sender $sender is ${if (isGroup) "Group" else "Contact"}, ignored by role filter.")
                    return@launch
                }

                // 4. Scheduling active check
                if (settings.schedulingEnabled) {
                    if (!isWithinHours(
                            settings.startHour, settings.startMinute,
                            settings.endHour, settings.endMinute
                        )) {
                        Log.d("AutoLinkAI", "Skipping reply outside active hours.")
                        return@launch
                    }
                }

                // 5. Query matching message trigger rules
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

                // If no matching trigger rule exists, do NOT reply to arbitrary notifications
                if (matchedRule == null) {
                    return@launch
                }

                // Find action containing RemoteInput response intent
                val actions = sbn.notification.actions ?: return@launch
                val replyAction = actions.firstOrNull { action ->
                    action.remoteInputs != null && action.remoteInputs.any { it.resultKey != null }
                } ?: return@launch

                // Block further immediate reactions while dispatching
                lastRepliedTime[sender] = now

                // User configured response delay
                if (settings.responseDelaySec > 0) {
                    delay(settings.responseDelaySec * 1000L)
                }

                // Construct actual text payload
                var finalReply = matchedRule.replyContent
                if (settings.appendSignature) {
                    finalReply += "\n\nPowered by AutoLinkAI"
                }

                // Dispatch programmatic reply
                val remoteInputs = replyAction.remoteInputs!!
                val resultKey = remoteInputs.first { it.resultKey != null }.resultKey
                val resultsBundle = Bundle().apply {
                    putCharSequence(resultKey, finalReply)
                }
                val replyIntent = Intent()
                RemoteInput.addResultsToIntent(remoteInputs, replyIntent, resultsBundle)
                
                replyAction.actionIntent.send(applicationContext, 0, replyIntent)
                Log.d("AutoLinkAI", "Successfully responded: $finalReply")

                // Save to logs history
                dao.insertHistory(
                    AutoReplyHistory(
                        contactName = sender,
                        incomingMessage = message,
                        replySent = finalReply,
                        status = "SUCCESS",
                        sourceApp = sourceApp
                    )
                )

            } catch (e: Exception) {
                Log.e("AutoLinkAI", "Error processing notificaton auto-responder", e)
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
            currentMinutes >= startMinutes || currentMinutes <= endMinutes
        }
    }
}
