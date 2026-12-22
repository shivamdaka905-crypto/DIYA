package com.example.automation

import android.app.KeyguardManager
import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.voice.DiyaWakeSleepHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val canReply: Boolean,
)

class DiyaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshActive()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshActive()
        if (sbn != null) {
            cacheReplyAction(sbn)
            cacheCallActions(sbn, notifyIncoming = true)
            maybeEmitIncomingMessage(sbn)
            maybeAutoReplyWhatsApp(sbn)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val removedKey = sbn?.key
        var wasTrackedCall = false
        if (removedKey != null) {
            replyActions.remove(removedKey)
            val ans = callAnswerActions.remove(removedKey)
            val dec = callDeclineActions.remove(removedKey)
            val ringRemoved = ringingCallKeys.remove(removedKey)
            val ongoingRemoved = ongoingCallKeys.remove(removedKey)
            wasTrackedCall = ans != null || dec != null || ringRemoved || ongoingRemoved
        }
        refreshActive()
        if (wasTrackedCall && ringingCallKeys.isEmpty() && ongoingCallKeys.isEmpty()) {
            DiyaCallManager.onVoipCallEnded()
        }
    }

    private fun cacheCallActions(sbn: StatusBarNotification, notifyIncoming: Boolean) {
        if (sbn.packageName == packageName) return
        val notif = sbn.notification ?: return
        val actions = notif.actions ?: return
        val extras = notif.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (extras?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras?.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty().trim()
        val lowerAll = "${title.lowercase()} ${text.lowercase()}"
        val looksLikeCall = notif.category == Notification.CATEGORY_CALL ||
            sbn.packageName in CALL_OR_DIALER_PACKAGES ||
            "incoming voice call" in lowerAll ||
            "incoming video call" in lowerAll ||
            "incoming call" in lowerAll ||
            "ongoing voice call" in lowerAll ||
            "ongoing video call" in lowerAll ||
            "ongoing call" in lowerAll ||
            "आने वाली कॉल" in lowerAll ||
            "वॉइस कॉल" in lowerAll
        if (!looksLikeCall) return

        val ans = actions.firstOrNull { a ->
            val lbl = a.title?.toString()?.trim()?.lowercase().orEmpty()
            a.actionIntent != null && isAnswerActionLabel(lbl)
        }
        val dec = actions.firstOrNull { a ->
            val lbl = a.title?.toString()?.trim()?.lowercase().orEmpty()
            a.actionIntent != null && isDeclineActionLabel(lbl)
        }
        if (ans != null) {
            callAnswerActions[sbn.key] = ans
            ringingCallKeys.add(sbn.key)
            ongoingCallKeys.remove(sbn.key)
            if (notifyIncoming && announcedCallKeys.add("${sbn.key}|${sbn.postTime / 2500L}")) {
                if (announcedCallKeys.size > 40) announcedCallKeys.clear()
                val caller = title.substringBefore("•").trim().ifBlank { "Unknown caller" }
                DiyaCallManager.onIncomingVoipCall(caller, sbn.packageName)
            }
        } else if (dec != null) {
            callAnswerActions.remove(sbn.key)
            ringingCallKeys.remove(sbn.key)
            ongoingCallKeys.add(sbn.key)
            DiyaCallManager.onVoipCallConnected(sbn.packageName)
        }
        if (dec != null) {
            callDeclineActions[sbn.key] = dec
        }
    }

    private fun cacheReplyAction(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val replyAction = sbn.notification?.actions?.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true && action.actionIntent != null
        } ?: return
        if (replyActions.size > 40) {
            replyActions.keys.take(10).forEach { replyActions.remove(it) }
        }
        replyActions[sbn.key] = replyAction
    }

    private fun maybeEmitIncomingMessage(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if (sbn.isOngoing) return

        val category = notif.category.orEmpty()
        val pkg = sbn.packageName
        if (category == Notification.CATEGORY_CALL || pkg in CALL_OR_DIALER_PACKAGES) return
        val isMessagingPkg = pkg in MESSAGING_PACKAGES || category == Notification.CATEGORY_MESSAGE || category == Notification.CATEGORY_EMAIL
        val hasReply = notif.actions?.any { it.remoteInputs?.isNotEmpty() == true && it.actionIntent != null } == true
        if (!isMessagingPkg && !hasReply) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty().trim()
        if (title.isEmpty() && text.isEmpty()) return

        // Skip generic WhatsApp / call summary noise like "Checking for new messages" / "Incoming call"
        val lowerText = text.lowercase()
        val lowerTitle = title.lowercase()
        if ("checking for new messages" in lowerText ||
            "backup in progress" in lowerText ||
            "calling…" in lowerText ||
            "incoming voice call" in lowerText ||
            "incoming video call" in lowerText ||
            "missed call" in lowerText ||
            "ongoing call" in lowerText ||
            "missed voice call" in lowerText ||
            "missed video call" in lowerText ||
            "incoming call" in lowerTitle
        ) {
            return
        }

        val dedupKey = "${sbn.key}|$title|$text|${sbn.postTime / 1500L}"
        if (!announcedKeys.add(dedupKey)) return
        if (announcedKeys.size > 150) {
            announcedKeys.clear()
            announcedKeys.add(dedupKey)
        }

        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg)

        val item = CapturedNotification(
            key = sbn.key,
            packageName = pkg,
            appName = appLabel,
            title = title.ifBlank { appLabel },
            text = text,
            postedAt = sbn.postTime,
            canReply = hasReply,
        )
        _latestIncoming.value = item
        _incomingMessages.tryEmit(item)
    }

    private fun maybeAutoReplyWhatsApp(sbn: StatusBarNotification) {
        if (!autoReplyEnabled && !drivingModeEnabled) return
        val pkg = sbn.packageName
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return

        val extras = sbn.notification?.extras ?: return
        val isGroupSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (isGroupSummary) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        if (title.isEmpty() || text.isEmpty()) return
        if (DiyaWakeSleepHelper.isOtpMessage(text)) return

        val key = "${sbn.key}_${sbn.postTime}"
        if (repliedKeys.contains(key)) return

        val replyAction = sbn.notification.actions?.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true && action.actionIntent != null
        } ?: return

        val replyMessage = if (drivingModeEnabled) {
            "Abhi drive kar raha hoon, thodi der me call/message karta hoon. — Diya"
        } else {
            "Abhi thoda busy hoon, Diya ne message note kar liya hai. Jaldi reply karta hoon!"
        }

        val sent = sendRemoteInputReply(this, replyAction, replyMessage)
        if (sent) {
            repliedKeys.add(key)
            if (repliedKeys.size > 100) repliedKeys.clear()
            Log.i(TAG, "Auto-replied on WhatsApp to $title")
        }
    }

    private fun refreshActive() {
        val list = runCatching { activeNotifications?.toList().orEmpty() }.getOrElse { emptyList() }
        val activeKeys = list.mapTo(HashSet()) { it.key }
        ringingCallKeys.retainAll(activeKeys)
        ongoingCallKeys.retainAll(activeKeys)
        callAnswerActions.keys.retainAll(activeKeys)
        callDeclineActions.keys.retainAll(activeKeys)
        val mapped = list.mapNotNull { sbn ->
            if (sbn.packageName == packageName) return@mapNotNull null
            if ((sbn.notification?.flags ?: 0) and Notification.FLAG_GROUP_SUMMARY != 0) return@mapNotNull null
            cacheReplyAction(sbn)
            cacheCallActions(sbn, notifyIncoming = false)
            val extras = sbn.notification?.extras ?: return@mapNotNull null
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
            val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
                ?.toString().orEmpty().trim()
            if (title.isEmpty() && text.isEmpty()) return@mapNotNull null
            val appLabel = runCatching {
                val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
                packageManager.getApplicationLabel(ai).toString()
            }.getOrDefault(sbn.packageName)
            val canReply = sbn.notification.actions?.any { it.remoteInputs?.isNotEmpty() == true && it.actionIntent != null } == true
            CapturedNotification(
                key = sbn.key,
                packageName = sbn.packageName,
                appName = appLabel,
                title = title,
                text = text,
                postedAt = sbn.postTime,
                canReply = canReply,
            )
        }.sortedByDescending { it.postedAt }.take(25)
        _notifications.value = mapped
    }

    companion object {
        private const val TAG = "DiyaNotifListener"
        private val MESSAGING_PACKAGES = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.imo.android.imoim",
            "com.imo.android.imoimbeta",
            "com.imo.android.imoimhd",
            "com.imo.android.imoimlite",
            "org.telegram.messenger",
            "com.instagram.android",
            "com.facebook.orca",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.samsung.android.messaging",
            "com.snapchat.android",
            "com.discord",
        )

        /**
         * Strict allow-list for spoken incoming notifications: ONLY WhatsApp, WhatsApp Business, and IMO.
         * Blocks Instagram, Telegram, Facebook, SMS, Gmail, Snapchat, Discord, Payment apps, etc.
         */
        fun isAllowedSpokenNotificationApp(packageName: String, appName: String = ""): Boolean {
            val pkg = packageName.trim().lowercase()
            val app = appName.trim().lowercase()
            if (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b" || pkg.startsWith("com.whatsapp.")) {
                return true
            }
            if (pkg in setOf(
                    "com.imo.android.imoim",
                    "com.imo.android.imoimbeta",
                    "com.imo.android.imoimhd",
                    "com.imo.android.imoimlite",
                ) || "imoim" in pkg || pkg.startsWith("com.imo.")
            ) {
                return true
            }
            return app == "whatsapp" || app == "whatsapp business" || app == "imo" || app.startsWith("imo ")
        }

        fun isPhoneOffOrLocked(context: Context): Boolean {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            return (pm != null && !pm.isInteractive) || (km != null && km.isKeyguardLocked)
        }

        fun shouldSpeakIncomingNotification(context: Context, notif: CapturedNotification): Boolean {
            if (!isAllowedSpokenNotificationApp(notif.packageName, notif.appName)) return false
            return isPhoneOffOrLocked(context)
        }
        private val CALL_OR_DIALER_PACKAGES = setOf(
            "com.google.android.dialer",
            "com.android.dialer",
            "com.android.phone",
            "com.android.server.telecom",
            "com.samsung.android.incallui",
            "com.samsung.android.dialer",
            "com.oneplus.dialer",
            "com.miui.phone",
            "com.coloros.incallui",
        )

        @Volatile
        var autoReplyEnabled: Boolean = false

        @Volatile
        var drivingModeEnabled: Boolean = false

        private val repliedKeys = HashSet<String>()
        private val announcedKeys = LinkedHashSet<String>()
        private val announcedCallKeys = LinkedHashSet<String>()
        private val replyActions = ConcurrentHashMap<String, Notification.Action>()
        private val callAnswerActions = ConcurrentHashMap<String, Notification.Action>()
        private val callDeclineActions = ConcurrentHashMap<String, Notification.Action>()
        private val ringingCallKeys = ConcurrentHashMap.newKeySet<String>()
        private val ongoingCallKeys = ConcurrentHashMap.newKeySet<String>()

        fun hasRingingCallNotification(): Boolean = ringingCallKeys.isNotEmpty() || callAnswerActions.isNotEmpty()

        fun hasOngoingCallNotification(): Boolean = ongoingCallKeys.isNotEmpty()

        internal fun isAnswerActionLabel(rawLabel: String): Boolean {
            val l = rawLabel.trim().lowercase()
            return l in setOf("answer", "accept", "pick up", "receive", "reply with call", "उठाएं", "उठाउ", "जवाब दें", "स्वीकार करें", "स्वीकार गर्नुहोस्") ||
                l.startsWith("answer") || l.startsWith("accept")
        }

        internal fun isDeclineActionLabel(rawLabel: String): Boolean {
            val l = rawLabel.trim().lowercase()
            return l in setOf("decline", "reject", "hang up", "end", "end call", "dismiss", "अस्वीकार", "काटें", "काट") ||
                l.startsWith("decline") || l.startsWith("reject")
        }

        fun answerIncomingCallNotification(context: Context): Boolean {
            val entry = callAnswerActions.entries.firstOrNull() ?: return false
            return runCatching {
                entry.value.actionIntent.send()
                Log.i(TAG, "Answered incoming call via notification PendingIntent key=${entry.key}")
                callAnswerActions.remove(entry.key)
                ringingCallKeys.remove(entry.key)
                true
            }.onFailure {
                Log.w(TAG, "answerIncomingCallNotification failed", it)
            }.getOrDefault(false)
        }

        fun declineIncomingCallNotification(context: Context): Boolean {
            val entry = callDeclineActions.entries.firstOrNull() ?: return false
            return runCatching {
                entry.value.actionIntent.send()
                Log.i(TAG, "Declined incoming call via notification PendingIntent key=${entry.key}")
                callDeclineActions.remove(entry.key)
                callAnswerActions.remove(entry.key)
                ringingCallKeys.remove(entry.key)
                ongoingCallKeys.remove(entry.key)
                true
            }.onFailure {
                Log.w(TAG, "declineIncomingCallNotification failed", it)
            }.getOrDefault(false)
        }

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

        private val _latestIncoming = MutableStateFlow<CapturedNotification?>(null)
        val latestIncoming: StateFlow<CapturedNotification?> = _latestIncoming.asStateFlow()

        private val _incomingMessages = MutableSharedFlow<CapturedNotification>(extraBufferCapacity = 16)
        val incomingMessages: SharedFlow<CapturedNotification> = _incomingMessages.asSharedFlow()

        private fun sendRemoteInputReply(
            context: Context,
            replyAction: Notification.Action,
            replyText: String,
        ): Boolean {
            return try {
                val remoteInputs = replyAction.remoteInputs ?: return false
                val remoteInput = remoteInputs.firstOrNull() ?: return false
                val intent = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(remoteInput.resultKey, replyText.trim())
                }
                RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
                replyAction.actionIntent.send(context, 0, intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "RemoteInput reply failed", e)
                false
            }
        }

        fun findLatestReplyable(senderHint: String? = null): CapturedNotification? {
            val hint = senderHint?.trim()?.lowercase().orEmpty()
            val replyable = _notifications.value.filter { it.canReply && replyActions.containsKey(it.key) }
            if (hint.isNotBlank()) {
                replyable.firstOrNull {
                    hint in it.title.lowercase() || it.title.lowercase() in hint || hint in it.appName.lowercase()
                }?.let { return it }
            }
            val latest = _latestIncoming.value
            if (latest != null && latest.canReply && replyActions.containsKey(latest.key)) {
                if (hint.isBlank() || hint in latest.title.lowercase()) return latest
            }
            return replyable.firstOrNull()
        }

        fun replyToNotification(
            context: Context,
            notifKey: String,
            replyText: String,
        ): Boolean {
            val clean = replyText.trim()
            if (clean.isEmpty()) return false
            val action = replyActions[notifKey] ?: return false
            return sendRemoteInputReply(context, action, clean)
        }

        fun summarizeLatest(): String {
            val items = _notifications.value
            if (!_isConnected.value) {
                return "Notification access abhi band hai. Settings me jakar Notification Reader chalu kar do."
            }
            if (items.isEmpty()) {
                return "Abhi koi nayi notification nahi hai."
            }
            return items.take(5).joinToString(". ") { n ->
                if (DiyaWakeSleepHelper.isOtpMessage(n.text)) {
                    "${n.appName} se ${n.title} ka OTP message aaya hai"
                } else {
                    "${n.appName} se ${n.title}: ${n.text}"
                }
            }
        }

        fun summarizeWhatsApp(): String {
            if (!_isConnected.value) {
                return "WhatsApp messages padhne ke liye Settings me Notification Reader allow karo."
            }
            val waItems = _notifications.value.filter {
                it.packageName == "com.whatsapp" || it.packageName == "com.whatsapp.w4b"
            }
            if (waItems.isEmpty()) {
                return "Abhi WhatsApp par koi naya unread message nahi hai."
            }
            return waItems.take(5).joinToString(". ") { n ->
                if (DiyaWakeSleepHelper.isOtpMessage(n.text)) {
                    "${n.title} ka OTP message aaya hai"
                } else {
                    "${n.title} ka message: ${n.text}"
                }
            }
        }
    }
}
