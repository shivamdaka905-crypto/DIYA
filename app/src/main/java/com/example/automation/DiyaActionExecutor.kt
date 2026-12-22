package com.example.automation

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.ai.DiyaAiEngine
import com.example.data.DiyaActionPlan
import com.example.data.LocalAppConfig
import com.example.engines.NativeEngineHub
import com.example.voice.DiyaAssistantHelper
import com.example.voice.ReminderReceiver
import kotlinx.coroutines.delay
import java.lang.ref.WeakReference

class DiyaActionExecutor(
    private val context: Context,
    private val engineHub: NativeEngineHub,
) {
    private val appContext = context.applicationContext

    private fun prepareScreenForExternalLaunch() {
        DiyaAssistantHelper.wakeScreenBriefly(appContext, 5_000L)
        if (DiyaAssistantHelper.isDeviceLocked(appContext)) {
            val act = activeActivityRef?.get()
            if (act != null) {
                Handler(Looper.getMainLooper()).post {
                    DiyaAssistantHelper.requestKeyguardDismissIfAvailable(act)
                }
            }
        }
    }

    suspend fun execute(
        plan: DiyaActionPlan,
        config: LocalAppConfig,
        onOpenInAppBrowser: (String) -> Unit,
    ): String? {
        return when (plan.actionType) {
            "WHATSAPP_SEND_VOICE_NOTE" -> sendWhatsAppVoiceNote(
                contactOrNumber = plan.actionTarget,
                spokenText = plan.actionValue.ifBlank { plan.reply },
                config = config,
            )
            "WHATSAPP_SEND_MESSAGE" -> sendWhatsAppMessage(
                contactOrNumber = plan.actionTarget,
                messageText = plan.actionValue,
            )
            "WHATSAPP_CALL" -> callOnWhatsApp(plan.actionTarget)
            "WHATSAPP_READ_MESSAGES" -> DiyaNotificationListener.summarizeWhatsApp()
            "PLAY_MUSIC" -> playMusic(plan.actionTarget.ifBlank { config.favouriteSong })
            "TORCH_ON" -> setFlashlight(true)
            "TORCH_OFF" -> setFlashlight(false)
            "OPEN_APP" -> if (openAppByName(plan.actionTarget)) {
                "Opened ${plan.actionTarget}"
            } else {
                "'${plan.actionTarget}' app is phone par nahi mila."
            }
            "SEARCH_YOUTUBE" -> searchYouTube(plan.actionTarget)
            "OPEN_URL" -> {
                val raw = plan.actionTarget.trim()
                val url = if (raw.startsWith("http://") || raw.startsWith("https://")) {
                    raw
                } else if (raw.contains(".") && !raw.contains(" ")) {
                    "https://$raw"
                } else {
                    "https://www.google.com/search?q=${Uri.encode(raw)}"
                }
                onOpenInAppBrowser(url)
                "Diya Browser me khol diya: $url"
            }
            "SET_TIMER" -> setTimer(parseTimerSeconds(plan.actionValue.ifBlank { plan.actionTarget }), plan.actionTarget)
            "SET_ALARM" -> setAlarm(plan.actionTarget.ifBlank { plan.actionValue }, plan.actionValue)
            "VOLUME_UP" -> adjustVolume(AudioManager.ADJUST_RAISE, "Volume badha diya")
            "VOLUME_DOWN" -> adjustVolume(AudioManager.ADJUST_LOWER, "Volume kam kar diya")
            "VOLUME_MUTE" -> adjustVolume(AudioManager.ADJUST_MUTE, "Audio mute kar diya")
            "VOLUME_MAX" -> setMaxVolume()
            "SET_RINGER_MODE" -> setRingerMode(plan.actionTarget.ifBlank { plan.actionValue })
            "OPEN_CAMERA" -> openCamera()
            "OPEN_CALCULATOR" -> openCalculator()
            "OPEN_CALENDAR" -> openCalendar()
            "OPEN_WIFI_SETTINGS" -> openWifiSettings()
            "OPEN_BLUETOOTH_SETTINGS" -> openBluetoothSettings()
            "OPEN_DISPLAY_SETTINGS" -> openSettingsScreen(Settings.ACTION_DISPLAY_SETTINGS, "Display & Brightness settings khol di")
            "OPEN_SOUND_SETTINGS" -> openSettingsScreen(Settings.ACTION_SOUND_SETTINGS, "Sound settings khol di")
            "OPEN_BATTERY_SETTINGS" -> openSettingsScreen(Intent.ACTION_POWER_USAGE_SUMMARY, "Battery settings khol di")
            "OPEN_LOCATION_SETTINGS" -> openSettingsScreen(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location GPS settings khol di")
            "OPEN_HOTSPOT_SETTINGS" -> openHotspotSettings()
            "OPEN_AIRPLANE_SETTINGS" -> openSettingsScreen(Settings.ACTION_AIRPLANE_MODE_SETTINGS, "Airplane mode settings khol di")
            "NAVIGATE_MAPS" -> openMapsNavigation(plan.actionTarget.ifBlank { plan.actionValue })
            "SEND_EMAIL" -> composeEmail(plan.actionTarget, plan.actionValue)
            "COPY_CLIPBOARD" -> copyToClipboard(plan.actionValue.ifBlank { plan.actionTarget })
            "DIAL_NUMBER" -> {
                val cleaned = cleanContactQuery(plan.actionTarget.ifBlank { plan.actionValue })
                val resolved = resolvePhoneContact(cleaned)
                dialPhone(resolved?.first ?: cleaned, resolved?.second ?: cleaned)
            }
            "ANSWER_CALL" -> DiyaCallManager.answerCall(appContext, turnOnSpeaker = false)
            "END_CALL" -> DiyaCallManager.endOrRejectCall(appContext)
            "CALL_SPEAKER_ON" -> DiyaCallManager.setSpeakerphone(appContext, true)
            "CALL_SPEAKER_OFF" -> DiyaCallManager.setSpeakerphone(appContext, false)
            "CALL_MUTE" -> DiyaCallManager.setCallMute(appContext, true)
            "CALL_UNMUTE" -> DiyaCallManager.setCallMute(appContext, false)
            "SEND_SMS" -> {
                val cleaned = cleanContactQuery(plan.actionTarget)
                composeSms(resolvePhoneNumber(cleaned) ?: cleaned, plan.actionValue)
            }
            "READ_SCREEN" -> DiyaAccessibilityService.instance?.readScreenText()
                ?: "Screen padhne ke liye Settings me Accessibility chalu karo."
            "READ_NOTIFICATIONS" -> DiyaNotificationListener.summarizeLatest()
            "STOP_SCREEN_RECORDING" -> {
                DiyaScreenRecordService.stop(appContext)
                "Screen recording band kar di aur Gallery me save ho rahi hai."
            }
            "PHONE_UI_ACTION" -> executePhoneUiAction(plan.actionTarget, plan.actionValue)
            else -> null
        }
    }

    fun executePhoneUiAction(command: String, targetOrText: String): String {
        val svc = DiyaAccessibilityService.instance
            ?: return "Phone chalane ke liye Settings me Diya Accessibility Service ON karein."
        val cmd = command.trim().lowercase()
        return when (cmd) {
            "tap", "click" -> if (svc.tapByText(targetOrText)) "Tapped '$targetOrText'" else "'$targetOrText' screen par nahi mila."
            "type", "input" -> if (svc.typeTextIntoFocused(targetOrText)) "Typed '$targetOrText'" else "Koi text box nahi mila."
            "scroll_down", "scroll", "down" -> {
                svc.scrollForward()
                "Neeche scroll kar diya"
            }
            "scroll_up", "up" -> {
                svc.scrollBackward()
                "Upar scroll kar diya"
            }
            "back" -> {
                svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                "Back kar diya"
            }
            "home" -> {
                svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
                "Home screen par aa gaye"
            }
            "recents" -> {
                svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)
                "Recent apps khol diye"
            }
            "notifications" -> {
                svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                "Notification panel khol diya"
            }
            else -> if (targetOrText.isNotBlank() && svc.tapByText(targetOrText)) {
                "Tapped '$targetOrText'"
            } else {
                "UI action '$command' samajh nahi aaya."
            }
        }
    }

    /**
     * Universal screen clicker:
     * 1) Instant (<50ms) Accessibility match across all non-Diya windows (with Hindi/English aliases + direct pill-bounds tap).
     * 2) If Accessibility misses (custom overlays like TikTok's top "Save draft" / "Edit" banner, WebViews, canvas buttons),
     *    briefly hides Diya's top status pill, captures a live screenshot, asks Gemini Vision for exact (x, y) coords, and taps directly.
     */
    suspend fun smartTapOnScreen(
        targetOrText: String,
        config: LocalAppConfig,
        aiEngine: DiyaAiEngine,
    ): String {
        val cleanTarget = targetOrText.trim()
        if (cleanTarget.isEmpty()) return "Kis button par click karna hai, wo bataye."
        val svc = DiyaAccessibilityService.instance
            ?: return "Screen par click karne ke liye Settings me Diya Accessibility Service ON karein."

        DiyaGlowOverlayManager.setPinnedTask(true)
        DiyaGlowOverlayManager.show(DiyaGlowMode.WORKING, "'$cleanTarget' dhoondh kar click kar rahi hoon...")
        try {
            // Pass 1: fast Accessibility node + Hindi/English synonym + direct pill-bounds tap
            if (svc.tapByText(cleanTarget)) {
                DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "'$cleanTarget' par click kar diya!")
                delay(320L)
                return "'$cleanTarget' par click kar diya!"
            }

            // Pass 2: temporarily hide Diya's top status pill so top banners (e.g. TikTok "Save draft"/"Edit") are 100% visible
            DiyaGlowOverlayManager.hide(force = true)
            delay(110L)
            val screenshot = svc.takeScreenshotBitmap()
            DiyaGlowOverlayManager.setPinnedTask(true)
            DiyaGlowOverlayManager.show(DiyaGlowMode.WORKING, "Poori screen scan karke '$cleanTarget' tap kar rahi hoon...")

            if (screenshot != null) {
                val metrics = svc.resources.displayMetrics
                val screenW = if (metrics.widthPixels > 0) metrics.widthPixels else screenshot.width
                val screenH = if (metrics.heightPixels > 0) metrics.heightPixels else screenshot.height
                val tree = runCatching { svc.readScreenTreeStructured() }.getOrDefault("")
                val point = runCatching {
                    aiEngine.locateScreenTargetByVision(
                        targetDescription = cleanTarget,
                        screenshot = screenshot,
                        screenWidth = screenW,
                        screenHeight = screenH,
                        screenTree = tree,
                        config = config,
                    )
                }.getOrNull()
                runCatching { screenshot.recycle() }

                if (point != null) {
                    val tapped = svc.tapAt(point.first, point.second)
                    if (tapped) {
                        DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "'$cleanTarget' tap kar diya!")
                        delay(360L)
                        return "Screen scan karke '$cleanTarget' tap kar diya!"
                    }
                }
            }

            return "Screen par '$cleanTarget' button nahi mila — jab screen par dikhe tab dubara bolo."
        } finally {
            DiyaGlowOverlayManager.setPinnedTask(false)
            if (!DiyaAccessibilityService.hasActiveWatcher()) {
                DiyaGlowOverlayManager.hide(force = true)
            }
        }
    }

    suspend fun sendWhatsAppVoiceNote(
        contactOrNumber: String,
        spokenText: String,
        config: LocalAppConfig,
    ): String {
        val waPkg = findInstalledWhatsAppPackage()
            ?: return "Is phone par WhatsApp install nahi mila."

        val (cleanTarget, cleanSpoken) = cleanWhatsAppMessageParts(contactOrNumber, spokenText)
        val resolved = resolveWhatsAppContact(cleanTarget)
        val audioFile = engineHub.synthesizeVoiceNoteFile(
            text = cleanSpoken.ifBlank { spokenText },
            voiceId = config.personaVoice,
            preferredLanguage = config.preferredLanguage,
        ) ?: return "Voice note audio ban nahi paaya — TTS check karein."

        return try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                audioFile,
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/*"
                setPackage(waPkg)
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("voice_note", uri)
                if (resolved != null) {
                    // Direct JID redirects WhatsApp straight to the contact's chat (skips Search bar!)
                    putExtra("jid", resolved.jid)
                    putExtra("phone", resolved.digits)
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val displayTarget = resolved?.displayName?.ifBlank { contactOrNumber } ?: contactOrNumber
            val fallbackSearch = resolved?.displayName ?: transliterateDevanagariToLatin(contactOrNumber)
            if ((displayTarget.isNotBlank() || resolved != null) && DiyaAccessibilityService.instance != null) {
                DiyaAccessibilityService.scheduleWhatsAppAutoSend(
                    contactQuery = contactOrNumber,
                    resolvedDisplayName = fallbackSearch,
                    hasDirectJid = resolved != null,
                    isVoiceNote = true,
                )
            }
            prepareScreenForExternalLaunch()
            appContext.startActivity(shareIntent)
            val lockNote = if (DiyaAssistantHelper.isDeviceLocked(appContext)) " (Phone unlock hote hi chala jayega)" else ""
            if (resolved != null) {
                "Direct ${resolved.displayName} ke WhatsApp par voice note bhej rahi hoon.$lockNote"
            } else if (DiyaAccessibilityService.instance != null && contactOrNumber.isNotBlank()) {
                "Voice note bana kar WhatsApp pe '$contactOrNumber' ko bhej rahi hoon.$lockNote"
            } else {
                "Voice note taiyaar hai — WhatsApp me contact chuno aur Send dabao.$lockNote"
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp voice note send failed", e)
            "WhatsApp voice note kholne me dikkat aayi: ${e.localizedMessage ?: "error"}"
        }
    }

    internal fun cleanWhatsAppMessageParts(rawContact: String, rawMessage: String): Pair<String, String> {
        var cleanContact = rawContact.trim()
        var cleanMessage = rawMessage.trim()

        val cuePatterns = listOf(
            Regex("""^(.+?)\s+(?:ko|ke|lai|को|के|लाई|लै)\s+(?:whatsapp\s+(?:par|pe|ma|me)\s+|व्हाट्सएप\s+(?:पर|पे|मा|मे)\s+)?(?:voice\s+note|message|msg|text|whatsapp|मैसेज|मेसेज|म्यासेज|संदेश)\s+(?:bhej\s+do|bhejo|bhej\s+de|bhej|bhejna|send\s+karo|send\s+kar|karo|kardo|kar\s+do|kar|likho|likh\s+do|pathau|patha\s+de|patha|भेज\s+दो|भेजो|भेज\s+दे|भेज\s+दिअ|भेज|करो|लिखो|पठाउ|पठाउनुहोस्|पठाउनुस्|पठा)\s*(?:ki|that|कि|[,:\-])*\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(.+?)\s+(?:ko|ke|lai|को|के|लाई|लै)\s+(?:whatsapp\s+karo|whatsapp\s+kar|msg\s+karo|text\s+karo|bol\s+do|bolo|likho|लिखो|बोल\s+दो|बोलो|म्यासेज\s+पठाउ|मैसेज\s+भेज)\s*(?:ki|that|कि|[,:\-])*\s*(.+)$""", RegexOption.IGNORE_CASE),
            Regex("""^(?:send\s+(?:a\s+)?(?:whatsapp\s+)?(?:message|msg|text|voice\s+note)\s+to|message\s+to|text\s+to|msg\s+to|whatsapp\s+to)\s+(.+?)\s*(?:,\s*|:\s*|\s+saying\s+|\s+that\s+|\s+ki\s+)(.+)$""", RegexOption.IGNORE_CASE),
        )

        fun applyPatterns(source: String, replaceContactIfPresent: Boolean, replaceMessageAlways: Boolean) {
            for (rx in cuePatterns) {
                val m = rx.find(source.trim()) ?: continue
                val namePart = m.groupValues[1].trim().trim('"', '\'', '“', '”', '‘', '’', ',')
                val msgPart = m.groupValues[2].trim().trim('"', '\'', '“', '”', '‘', '’')
                if (namePart.isNotEmpty() && (replaceContactIfPresent || cleanContact.isBlank())) {
                    cleanContact = namePart
                }
                if (msgPart.isNotEmpty() && (replaceMessageAlways || cleanMessage.isBlank())) {
                    cleanMessage = msgPart
                }
                break
            }
        }

        // First clean if the message itself echoed the full spoken command
        // e.g. contact="Vishal Yadav", message="Vishal Yadav ko message bhej hi bro"
        applyPatterns(cleanMessage, replaceContactIfPresent = cleanContact.isBlank(), replaceMessageAlways = true)
        // Next clean if the contact field holds the full spoken command
        // e.g. contact="Vishal Yadav ko message bhej hi bro", message=""
        applyPatterns(cleanContact, replaceContactIfPresent = true, replaceMessageAlways = cleanMessage.isBlank())

        // Also strip a repeated leading "<contact> ko ..." prefix if AI left it in message
        if (cleanContact.isNotBlank() && cleanMessage.isNotBlank()) {
            val escapedName = Regex.escape(cleanContact)
            val dupPrefix = Regex(
                """^$escapedName\s+(?:ko|ke|lai|को|के|लाई|लै)\s+(?:message|msg|text|whatsapp|मैसेज|मेसेज|म्यासेज|संदेश)?\s*(?:bhej\s+do|bhejo|bhej|karo|bolo|pathau|patha|भेजो|भेज|पठाउ|पठा)?\s*[,:\-]*\s*""",
                RegexOption.IGNORE_CASE,
            )
            cleanMessage = cleanMessage.replace(dupPrefix, "").trim()
        }

        cleanContact = cleanContact.trim('"', '\'', '“', '”', '‘', '’', ',', ' ')
        cleanMessage = cleanMessage.trim('"', '\'', '“', '”', '‘', '’', ' ')
        return cleanContact to cleanMessage
    }

    fun sendWhatsAppMessage(contactOrNumber: String, messageText: String): String {
        val waPkg = findInstalledWhatsAppPackage()
            ?: return "Is phone par WhatsApp install nahi mila."

        val (cleanContact, cleanMessage) = cleanWhatsAppMessageParts(contactOrNumber, messageText)
        val text = cleanMessage.trim()
        if (text.isEmpty()) return "Message khaali hai — kya bhejna hai wo batao."

        val resolved = resolveWhatsAppContact(cleanContact)
        val phoneDigits = resolved?.digits ?: resolveWhatsAppDigits(cleanContact)
        return try {
            if (!phoneDigits.isNullOrBlank()) {
                val url = "https://api.whatsapp.com/send?phone=$phoneDigits&text=${Uri.encode(text)}"
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    setPackage(waPkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val displayLabel = resolved?.displayName?.ifBlank { cleanContact } ?: cleanContact
                if (DiyaAccessibilityService.instance != null) {
                    DiyaAccessibilityService.scheduleWhatsAppAutoSend(
                        contactQuery = cleanContact,
                        resolvedDisplayName = displayLabel,
                        hasDirectJid = true,
                        isVoiceNote = false,
                    )
                }
                prepareScreenForExternalLaunch()
                appContext.startActivity(intent)
                val lockNote = if (DiyaAssistantHelper.isDeviceLocked(appContext)) " (Unlock karte hi bhej degi)" else ""
                if (DiyaAccessibilityService.instance != null) {
                    "Direct WhatsApp par '$displayLabel' ko message bhej rahi hoon.$lockNote"
                } else {
                    "'$displayLabel' ki WhatsApp chat khol di — Send dabao.$lockNote"
                }
            } else {
                val transliterated = transliterateDevanagariToLatin(cleanContact)
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    setPackage(waPkg)
                    putExtra(Intent.EXTRA_TEXT, text)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (cleanContact.isNotBlank() && DiyaAccessibilityService.instance != null) {
                    DiyaAccessibilityService.scheduleWhatsAppAutoSend(
                        contactQuery = cleanContact,
                        resolvedDisplayName = transliterated,
                        hasDirectJid = false,
                        isVoiceNote = false,
                    )
                }
                prepareScreenForExternalLaunch()
                appContext.startActivity(share)
                val lockNote = if (DiyaAssistantHelper.isDeviceLocked(appContext)) " (Unlock karte hi bhej degi)" else ""
                val hasContacts = DiyaCallManager.hasReadContactsPermission(appContext)
                if (!hasContacts && cleanContact.isNotBlank()) {
                    "Contacts permission allow nahi hai — Settings me Contacts ON karein ya number bolein. WhatsApp khol diya hai.$lockNote"
                } else if (DiyaAccessibilityService.instance != null && cleanContact.isNotBlank()) {
                    "WhatsApp me '$cleanContact' ko message bhej rahi hoon.$lockNote"
                } else {
                    "WhatsApp khol diya — contact chun kar bhejo.$lockNote"
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "WhatsApp message send failed", e)
            "WhatsApp message nahi khul paaya: ${e.localizedMessage}"
        }
    }

    private fun callOnWhatsApp(target: String): String {
        val waPkg = findInstalledWhatsAppPackage()
        val isVideo = target.contains("video", ignoreCase = true) || target.contains("वीडियो")
        val cleaned = cleanContactQuery(target)
        if (cleaned.isBlank()) {
            return "WhatsApp par kis contact ko call lagani hai?"
        }
        val resolved = resolveWhatsAppContact(cleaned)
        val phone = resolved?.digits ?: resolvePhoneNumber(cleaned) ?: cleaned.filter { it.isDigit() || it == '+' }
        if (waPkg == null || phone.isBlank()) {
            return dialPhone(phone, resolved?.displayName ?: cleaned)
        }
        val digits = normalizeDigitsForWhatsApp(phone) ?: phone.filter { it.isDigit() }
        val displayLabel = resolved?.displayName ?: cleaned.ifBlank { digits }
        val voipDataMatch = findWhatsAppVoipCallDataRow(digits, displayLabel, isVideo)

        return try {
            prepareScreenForExternalLaunch()
            if (DiyaAccessibilityService.instance != null) {
                DiyaAccessibilityService.scheduleWhatsAppAutoCall(
                    contactLabel = displayLabel,
                    isVideo = isVideo,
                )
            }
            if (voipDataMatch != null) {
                val (dataId, mimeType) = voipDataMatch
                val voipIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(Uri.parse("content://com.android.contacts/data/$dataId"), mimeType)
                    setPackage(waPkg)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (voipIntent.resolveActivity(appContext.packageManager) != null) {
                    appContext.startActivity(voipIntent)
                    return "WhatsApp ${if (isVideo) "video " else ""}call laga rahi hoon: $displayLabel"
                }
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).apply {
                setPackage(waPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "WhatsApp call laga rahi hoon: $displayLabel"
        } catch (e: Exception) {
            Log.w(TAG, "WhatsApp call failed, falling back to phone call", e)
            dialPhone(phone, displayLabel)
        }
    }

    private fun findWhatsAppVoipCallDataRow(
        digits: String,
        displayName: String,
        isVideo: Boolean,
    ): Pair<Long, String>? {
        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null
        val targetMime = if (isVideo) {
            "vnd.android.cursor.item/vnd.com.whatsapp.video.call"
        } else {
            "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
        }
        val tail10 = digits.takeLast(10)
        var bestMatch: Pair<Double, Long>? = null
        runCatching {
            appContext.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data._ID,
                    ContactsContract.Data.DISPLAY_NAME,
                    ContactsContract.Data.DATA1,
                ),
                "${ContactsContract.Data.MIMETYPE} = ?",
                arrayOf(targetMime),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val rowId = cursor.getLong(0)
                    val dName = cursor.getString(1)?.trim().orEmpty()
                    val data1 = cursor.getString(2)?.trim().orEmpty()
                    val rowDigits = data1.substringBefore("@").filter { it.isDigit() }
                    if (tail10.length >= 7 && rowDigits.endsWith(tail10)) {
                        return rowId to targetMime
                    }
                    if (displayName.isNotBlank() && dName.isNotBlank()) {
                        val s = scoreContactNameMatch(displayName, dName)
                        if (s >= 0.62 && (bestMatch == null || s > bestMatch!!.first)) {
                            bestMatch = s to rowId
                        }
                    }
                }
            }
        }
        return bestMatch?.second?.let { it to targetMime }
    }

    private fun playMusic(songQuery: String): String {
        val clean = songQuery.trim().ifBlank { "Kesariya" }
        return try {
            val mediaIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(SearchManager.QUERY, clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mediaIntent.resolveActivity(appContext.packageManager) != null) {
                appContext.startActivity(mediaIntent)
                "Gaana chala rahi hoon: $clean"
            } else {
                searchYouTube(clean)
            }
        } catch (e: Exception) {
            searchYouTube(clean)
        }
    }

    private fun findInstalledWhatsAppPackage(): String? {
        val pm = appContext.packageManager
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val ok = runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
            if (ok) return pkg
        }
        return null
    }

    private data class ResolvedWhatsAppContact(
        val displayName: String,
        val digits: String,
        val jid: String,
    )

    private fun normalizeDigitsForWhatsApp(rawNumber: String): String? {
        val stripped = rawNumber.filter { it.isDigit() || it == '+' }
        val digitsOnly = stripped.filter { it.isDigit() }
        if (digitsOnly.length < 7) return null
        return if (stripped.startsWith("+")) {
            digitsOnly
        } else if (digitsOnly.length == 10) {
            "91$digitsOnly"
        } else {
            digitsOnly
        }
    }

    private fun resolveWhatsAppDigits(query: String): String? {
        val resolved = resolveWhatsAppContact(query)
        if (resolved != null) return resolved.digits
        val raw = resolvePhoneNumber(query) ?: query
        return normalizeDigitsForWhatsApp(raw)
    }

    private fun resolveWhatsAppContact(nameOrNumber: String): ResolvedWhatsAppContact? {
        val trimmed = nameOrNumber.trim()
        if (trimmed.isEmpty()) return null
        val directDigits = normalizeDigitsForWhatsApp(trimmed)
        if (trimmed.count { it.isDigit() } >= 7 && directDigits != null) {
            return ResolvedWhatsAppContact(
                displayName = trimmed,
                digits = directDigits,
                jid = "$directDigits@s.whatsapp.net",
            )
        }

        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        val candidates = mutableListOf<Pair<Double, ResolvedWhatsAppContact>>()

        // 1) Query WhatsApp's own synced Contact JIDs directly (gives exact <digits>@s.whatsapp.net!)
        runCatching {
            appContext.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.DISPLAY_NAME,
                    ContactsContract.Data.DATA1,
                    ContactsContract.Data.MIMETYPE,
                ),
                "${ContactsContract.Data.MIMETYPE} IN (?, ?)",
                arrayOf(
                    "vnd.android.cursor.item/vnd.com.whatsapp.profile",
                    "vnd.android.cursor.item/vnd.com.whatsapp.voip.call",
                ),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val dName = cursor.getString(0)?.trim().orEmpty()
                    val data1 = cursor.getString(1)?.trim().orEmpty()
                    if (dName.isBlank() || data1.isBlank()) continue
                    val jidPart = if ("@" in data1) data1 else "${normalizeDigitsForWhatsApp(data1) ?: continue}@s.whatsapp.net"
                    val digits = jidPart.substringBefore("@").filter { it.isDigit() }
                    if (digits.length < 7) continue
                    val score = scoreContactNameMatch(trimmed, dName)
                    if (score >= 0.56) {
                        candidates += (score + 0.05) to ResolvedWhatsAppContact(dName, digits, jidPart)
                    }
                }
            }
        }

        // 2) Also query Android Phone Contacts for fuzzy / Devanagari-to-Latin matching
        runCatching {
            appContext.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val dName = cursor.getString(0)?.trim().orEmpty()
                    val num = cursor.getString(1)?.trim().orEmpty()
                    if (dName.isBlank() || num.isBlank()) continue
                    val digits = normalizeDigitsForWhatsApp(num) ?: continue
                    val score = scoreContactNameMatch(trimmed, dName)
                    if (score >= 0.56) {
                        candidates += score to ResolvedWhatsAppContact(dName, digits, "$digits@s.whatsapp.net")
                    }
                }
            }
        }

        return candidates.maxByOrNull { it.first }?.second
    }

    private fun resolvePhoneNumber(nameOrNumber: String): String? =
        resolvePhoneContact(nameOrNumber)?.first

    private fun resolvePhoneContact(nameOrNumber: String): Pair<String, String>? {
        val trimmed = cleanContactQuery(nameOrNumber)
        if (trimmed.isEmpty()) return null
        if (trimmed.count { it.isDigit() } >= 5) return trimmed to trimmed

        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        var bestPhone: Pair<Double, Pair<String, String>>? = null
        runCatching {
            appContext.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val dName = cursor.getString(0)?.trim().orEmpty()
                    val num = cursor.getString(1)?.trim().orEmpty()
                    if (dName.isBlank() || num.isBlank()) continue
                    val score = scoreContactNameMatch(trimmed, dName)
                    if (score >= 0.56 && (bestPhone == null || score > bestPhone!!.first)) {
                        bestPhone = score to (num to dName)
                    }
                }
            }
        }
        if (bestPhone != null) return bestPhone!!.second

        val waResolved = resolveWhatsAppContact(trimmed)
        if (waResolved != null) return "+${waResolved.digits}" to waResolved.displayName
        return null
    }

    internal fun cleanContactQuery(raw: String): String {
        val stopWords = setOf(
            "call", "calling", "phone", "dial", "ring", "lagao", "laga", "lagau", "lagaao", "lagana", "lagade", "lagado", "lagaaide", "lagwana",
            "karo", "kardo", "karde", "kar", "karna", "kr", "krdo", "gar", "garnu", "garnuhos", "garnus", "do", "de", "milao", "mila", "milaao",
            "number", "numbar", "nambar", "isko", "usko", "use", "unhe", "unhein", "unko", "lai",
            "whatsapp", "whats", "app", "wa", "video", "voice", "audio", "par", "pe", "me", "ko", "se", "ka", "ke", "ki", "to", "for",
            "please", "pls", "diya", "hey", "hi", "hello", "abhi", "jaldi", "zara", "ek", "bhai", "bro", "yaar", "are", "arrey", "suno",
            "कॉल", "कल", "फोन", "फ़ोन", "डायल", "लगाओ", "लगाऊ", "लगाउ", "लगा", "लगाना", "लगादे", "लगादो", "लगाइदे", "लगाइदेउ", "मिलाइदेउ",
            "करो", "करदो", "करदे", "कर", "करना", "दो", "दे", "दिअ", "मिलाओ", "मिला", "मिलाना", "गर", "गर्नु", "गर्नुहोस्", "गर्नुस्", "लाई", "लै", "नंबर",
            "इसको", "उसको", "उसे", "उन्हें", "उनको",
            "व्हाट्सएप", "वाट्सएप", "वीडियो", "वॉइस", "ऑडियो", "पे", "पर", "में", "को", "से", "का", "के", "की", "दिया", "भाई", "अरे",
        )
        val tokens = raw.trim()
            .replace(Regex("[,?!.|]+"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        val filtered = tokens.filter { tok -> tok.lowercase() !in stopWords }
        return if (filtered.isNotEmpty()) filtered.joinToString(" ") else ""
    }

    internal fun scoreContactNameMatch(queryRaw: String, contactNameRaw: String): Double {
        val qLatin = transliterateDevanagariToLatin(queryRaw)
        val cLatin = transliterateDevanagariToLatin(contactNameRaw)
        if (qLatin.isEmpty() || cLatin.isEmpty()) return 0.0
        if (qLatin == cLatin) return 1.0

        val qCore = stripHonorifics(qLatin)
        val cCore = stripHonorifics(cLatin)
        if (qCore.isNotEmpty() && qCore == cCore) return 0.96
        if (cLatin.contains(qLatin) || qLatin.contains(cLatin)) return 0.92
        if (qCore.length >= 3 && (cCore.contains(qCore) || qCore.contains(cCore))) return 0.89

        val qPhonetic = phoneticSkeleton(qCore.ifEmpty { qLatin })
        val cPhonetic = phoneticSkeleton(cCore.ifEmpty { cLatin })
        if (qPhonetic.isNotEmpty() && qPhonetic == cPhonetic) return 0.90

        val qTokens = (qCore.ifEmpty { qLatin }).split(" ").filter { it.length >= 2 }
        val cTokens = (cCore.ifEmpty { cLatin }).split(" ").filter { it.length >= 2 }
        if (qTokens.isEmpty() || cTokens.isEmpty()) {
            return similarityRatio(qPhonetic, cPhonetic)
        }

        // For multi-word queries (e.g., "Vishal Yadav"), require EVERY significant token —
        // especially the first/given name — to match reasonably well. This prevents
        // "Kamlesh Yadav" from matching "Vishal Yadav" just because the surname matches!
        fun tokenSim(qt: String, ct: String): Double {
            if (qt == ct) return 1.0
            val qp = phoneticSkeleton(qt)
            val cp = phoneticSkeleton(ct)
            if (qp.isNotEmpty() && qp == cp && qp.length >= 3) return 0.95
            return similarityRatio(qp, cp)
        }

        val perQueryTokenBest = qTokens.map { qt ->
            cTokens.maxOf { ct -> tokenSim(qt, ct) }
        }

        if (qTokens.size >= 2) {
            val firstTokenBest = perQueryTokenBest.first()
            val allTokensMin = perQueryTokenBest.minOrNull() ?: 0.0
            val avgScore = perQueryTokenBest.average()
            // Reject surname-only or partial-name collisions (e.g. Vishal Yadav vs Kamlesh Yadav)
            if (firstTokenBest < 0.72) {
                return minOf(avgScore * 0.45, 0.35)
            }
            if (allTokensMin < 0.55) {
                // Given name matched, last name differed (e.g. "Vishal friend" vs "Vishal Sharma"):
                // still strongly prefer exact multi-token matches over single-token ones.
                return avgScore * 0.65
            }
            return (avgScore * 0.94).coerceIn(0.0, 0.95)
        }

        // Single-word query (e.g., "Vishal"): match against the contact's first token with high priority
        val firstNameSim = tokenSim(qTokens[0], cTokens[0])
        if (firstNameSim >= 0.75) {
            return (firstNameSim * 0.92).coerceIn(0.0, 0.92)
        }
        val anyTokenSim = perQueryTokenBest[0]
        return if (anyTokenSim >= 0.85) {
            // Matching only a surname (e.g., querying "Yadav") is lower confidence than first name
            anyTokenSim * 0.68
        } else {
            similarityRatio(qPhonetic, cPhonetic) * 0.8
        }
    }

    private fun stripHonorifics(latinLower: String): String {
        val honorifics = setOf(
            "bhai", "bhaiya", "bhaya", "bro", "brother", "ji", "sir",
            "didi", "di", "mam", "maam", "madam", "uncle", "aunty",
            "mama", "chacha", "bhabhi", "ko", "se",
        )
        return latinLower.split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in honorifics }
            .joinToString(" ")
            .trim()
    }

    private fun phoneticSkeleton(s: String): String {
        return s.lowercase()
            .replace("ph", "f")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("aa", "a")
            .replace("w", "v")
            .replace("b", "v")
            .replace("z", "j")
            .replace("sh", "s")
            .replace(Regex("(.)\\1+"), "$1")
            .replace(" ", "")
    }

    private fun similarityRatio(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val maxLen = maxOf(a.length, b.length)
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val temp = dp[j]
                dp[j] = if (a[i - 1] == b[j - 1]) prev
                else 1 + minOf(dp[j], dp[j - 1], prev)
                prev = temp
            }
        }
        return 1.0 - (dp[b.length].toDouble() / maxLen.toDouble())
    }

    private fun transliterateDevanagariToLatin(input: String): String {
        val sb = StringBuilder()
        val len = input.length
        var i = 0
        while (i < len) {
            val ch = input[i]
            if (ch !in '\u0900'..'\u097F') {
                sb.append(if (ch.isLetterOrDigit() || ch == ' ') ch.lowercaseChar() else ' ')
                i++
                continue
            }
            val indVowel = DEVANAGARI_INDEPENDENT_VOWELS[ch]
            if (indVowel != null) {
                sb.append(indVowel)
                i++
                continue
            }
            val cons = DEVANAGARI_CONSONANTS[ch]
            if (cons != null) {
                // Handle conjuncts क्ष, त्र, ज्ञ, श्र
                val next1 = input.getOrNull(i + 1)
                val next2 = input.getOrNull(i + 2)
                if (next1 == '\u094D' && next2 != null) {
                    val combo = when {
                        ch == 'क' && next2 == 'ष' -> "ksh"
                        ch == 'त' && next2 == 'र' -> "tr"
                        ch == 'ज' && next2 == 'ञ' -> "gy"
                        ch == 'श' && next2 == 'र' -> "shr"
                        else -> null
                    }
                    if (combo != null) {
                        sb.append(combo)
                        val afterCombo = input.getOrNull(i + 3)
                        val matraAfter = afterCombo?.let { DEVANAGARI_MATRAS[it] }
                        if (matraAfter != null) {
                            sb.append(matraAfter)
                            i += 4
                        } else {
                            if (afterCombo in '\u0900'..'\u097F') sb.append('a')
                            i += 3
                        }
                        continue
                    }
                }
                var step = 1
                val hasNukta = input.getOrNull(i + step) == '\u093C'
                if (hasNukta) step++
                val resolvedCons = if (hasNukta) {
                    when (ch) {
                        'ज' -> "z"
                        'फ' -> "f"
                        else -> cons
                    }
                } else {
                    cons
                }
                sb.append(resolvedCons)
                val after = input.getOrNull(i + step)
                when {
                    after == '\u094D' -> {
                        step++ // Virama suppresses inherent 'a'
                    }
                    after != null && DEVANAGARI_MATRAS.containsKey(after) -> {
                        sb.append(DEVANAGARI_MATRAS[after])
                        step++
                    }
                    after == null || after == ' ' || after !in '\u0900'..'\u097F' -> {
                        // Word-final Hindi schwa deletion (e.g. राहुल -> rahul)
                    }
                    else -> {
                        sb.append('a')
                    }
                }
                i += step
                continue
            }
            val matra = DEVANAGARI_MATRAS[ch]
            if (matra != null) {
                sb.append(matra)
            } else if (ch == '\u0902' || ch == '\u0901') {
                sb.append('n')
            }
            i++
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    fun setFlashlight(enable: Boolean): String {
        return try {
            val cm = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "Is phone me flashlight nahi mili."
            cm.setTorchMode(cameraId, enable)
            if (enable) "Flashlight ON kar di" else "Flashlight OFF kar di"
        } catch (e: Exception) {
            Log.e(TAG, "Torch toggle failed", e)
            "Flashlight unavailable: ${e.localizedMessage ?: "error"}"
        }
    }

    fun openAppByName(name: String): Boolean {
        val query = name.trim().lowercase()
        if (query.isEmpty()) return false
        val aliasPackages = mapOf(
            "chatgpt" to listOf("com.openai.chatgpt"),
            "chat gpt" to listOf("com.openai.chatgpt"),
            "चैटजीपीटी" to listOf("com.openai.chatgpt"),
            "claude" to listOf("com.anthropic.claude"),
            "क्लॉड" to listOf("com.anthropic.claude"),
            "perplexity" to listOf("ai.perplexity.app.android"),
            "gemini" to listOf("com.google.android.apps.bard"),
            "जेमिनी" to listOf("com.google.android.apps.bard"),
            "gmail" to listOf("com.google.android.gm"),
            "email" to listOf("com.google.android.gm", "com.microsoft.office.outlook"),
            "mail" to listOf("com.google.android.gm", "com.microsoft.office.outlook"),
            "ईमेल" to listOf("com.google.android.gm"),
            "जीमेल" to listOf("com.google.android.gm"),
            "chrome" to listOf("com.android.chrome"),
            "क्रोम" to listOf("com.android.chrome"),
            "telegram" to listOf("org.telegram.messenger"),
            "टेलीग्राम" to listOf("org.telegram.messenger"),
            "instagram" to listOf("com.instagram.android"),
            "इंस्टाग्राम" to listOf("com.instagram.android"),
            "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
            "youtube" to listOf("com.google.android.youtube"),
            "play store" to listOf("com.android.vending"),
            "प्ले स्टोर" to listOf("com.android.vending"),
        )
        return try {
            val pm = appContext.packageManager
            val aliasMatch = aliasPackages.entries
                .firstOrNull { (k, _) -> query == k || query.contains(k) }
                ?.value
                ?.firstNotNullOfOrNull { pkg -> pm.getLaunchIntentForPackage(pkg) }
            if (aliasMatch != null) {
                aliasMatch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                prepareScreenForExternalLaunch()
                appContext.startActivity(aliasMatch)
                return true
            }

            val mainIntent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(mainIntent, 0)
            val match = apps.firstOrNull { info ->
                val label = info.loadLabel(pm).toString().lowercase()
                label == query || label.contains(query) || info.activityInfo.packageName.lowercase().contains(query)
            } ?: return false
            val launchIntent = pm.getLaunchIntentForPackage(match.activityInfo.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            } ?: return false
            prepareScreenForExternalLaunch()
            appContext.startActivity(launchIntent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "openAppByName failed for $name", e)
            false
        }
    }

    private fun searchYouTube(query: String): String {
        return try {
            val clean = query.trim().ifBlank { "trending" }
            val intent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra(SearchManager.QUERY, clean)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (intent.resolveActivity(appContext.packageManager) != null) {
                appContext.startActivity(intent)
            } else {
                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(clean)}")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(web)
            }
            "YouTube par search kar diya: \"$clean\""
        } catch (e: Exception) {
            "YouTube nahi khul paaya: ${e.localizedMessage}"
        }
    }

    fun parseTimerSeconds(raw: String): Int {
        val clean = raw.trim().lowercase()
        clean.toIntOrNull()?.let { return it.coerceIn(5, 86400) }
        val num = Regex("(\\d+)").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 60
        return when {
            "hour" in clean || "ghant" in clean || "hr" in clean -> (num * 3600).coerceIn(5, 86400)
            "min" in clean -> (num * 60).coerceIn(5, 86400)
            else -> num.coerceIn(5, 86400)
        }
    }

    fun parseAlarmHourMinute(raw: String): Pair<Int, Int> {
        val lower = raw.trim().lowercase()
        val match = Regex("(\\d{1,2})(?::(\\d{1,2}))?").find(lower)
        var hour = match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
        val minute = match?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val isPm = "pm" in lower || "shaam" in lower || "sham" in lower || "raat" in lower || "dopahar" in lower
        val isAm = "am" in lower || "subah" in lower || "morning" in lower
        if (isPm && hour in 1..11) hour += 12
        if (isAm && hour == 12) hour = 0
        return hour.coerceIn(0, 23) to minute
    }

    private fun setTimer(seconds: Int, label: String): String {
        val safeSeconds = seconds.coerceIn(5, 86400)
        val cleanLabel = label.ifBlank { "Diya Timer" }
        // Guaranteed alarm-backed timer so it fires reliably even if phone screen stays OFF/locked
        ReminderReceiver.schedule(
            context = appContext,
            reminderId = "timer_${System.currentTimeMillis()}",
            title = "Timer Done • $cleanLabel",
            dueAtMillis = System.currentTimeMillis() + safeSeconds * 1000L,
            notes = "${safeSeconds}s ka timer poora ho gaya!",
        )
        val sysOk = runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
                putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
                true
            }.getOrDefault(false)
        }
        return if (sysOk) "${safeSeconds}s ka timer laga diya" else "${safeSeconds}s ka background timer laga diya"
    }

    private fun setAlarm(timeStr: String, label: String): String {
        val (hour, minute) = parseAlarmHourMinute(timeStr)
        val cleanLabel = label.ifBlank { "Diya Alarm" }
        // Always schedule guaranteed internal exact alarm backup
        ReminderReceiver.scheduleExactAlarm(appContext, hour, minute, cleanLabel)
        // Also register inside system Clock app
        runCatching {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            runCatching {
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, cleanLabel)
                    putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
            }
        }
        return "%02d:%02d ka alarm set kar diya!".format(hour, minute)
    }

    private fun adjustVolume(direction: Int, successMsg: String): String {
        return try {
            val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            successMsg
        } catch (e: Exception) {
            "Volume change blocked by system policy."
        }
    }

    private fun setMaxVolume(): String {
        return runCatching {
            val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
            "Volume full kar diya!"
        }.getOrElse { "Volume change unavailable." }
    }

    private fun setRingerMode(modeRaw: String): String {
        val clean = modeRaw.trim().lowercase()
        val audio = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val target = when {
            "silent" in clean || "dnd" in clean -> AudioManager.RINGER_MODE_SILENT
            "vibrate" in clean || "vib" in clean -> AudioManager.RINGER_MODE_VIBRATE
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return if (target == AudioManager.RINGER_MODE_SILENT && !nm.isNotificationPolicyAccessGranted) {
            openSettingsScreen(Settings.ACTION_SOUND_SETTINGS, "Silent mode ke liye Sound settings khol di")
        } else {
            runCatching {
                audio.ringerMode = target
                when (target) {
                    AudioManager.RINGER_MODE_SILENT -> "Phone silent mode par kar diya"
                    AudioManager.RINGER_MODE_VIBRATE -> "Phone vibrate mode par kar diya"
                    else -> "Phone normal ring mode par kar diya"
                }
            }.getOrElse {
                openSettingsScreen(Settings.ACTION_SOUND_SETTINGS, "Sound settings khol di")
            }
        }
    }

    private fun openCamera(): String {
        return runCatching {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "Camera khol diya!"
        }.getOrElse {
            if (openAppByName("Camera")) "Camera khol diya!" else "Camera app nahi mila."
        }
    }

    private fun openCalculator(): String {
        return runCatching {
            val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "Calculator khol diya!"
        }.getOrElse {
            if (openAppByName("Calculator")) "Calculator khol diya!" else "Calculator app nahi mila."
        }
    }

    private fun openCalendar(): String {
        return runCatching {
            val intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "Calendar khol diya!"
        }.getOrElse {
            if (openAppByName("Calendar")) "Calendar khol diya!" else "Calendar app nahi mila."
        }
    }

    private fun openSettingsScreen(action: String, msg: String): String {
        return runCatching {
            appContext.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            msg
        }.getOrElse {
            runCatching {
                appContext.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Phone Settings khol di"
            }.getOrElse { "Settings nahi khul paayi." }
        }
    }

    private fun openHotspotSettings(): String {
        return runCatching {
            val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            "Hotspot & Network settings khol di"
        }.getOrElse { openWifiSettings() }
    }

    private fun openMapsNavigation(destination: String): String {
        val clean = destination.trim().ifBlank { "nearby" }
        return runCatching {
            val uri = Uri.parse("google.navigation:q=${Uri.encode(clean)}")
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "Maps navigation shuru kar diya: $clean"
        }.getOrElse {
            val webUri = Uri.parse("https://maps.google.com/?q=${Uri.encode(clean)}")
            runCatching {
                appContext.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Google Maps khol diya: $clean"
            }.getOrElse { "Maps nahi khul paaya." }
        }
    }

    private fun composeEmail(recipient: String, subjectAndBody: String): String {
        val parts = subjectAndBody.split("|", limit = 2)
        val subject = if (parts.size == 2) parts[0].trim() else "Message from Diya"
        val body = if (parts.size == 2) parts[1].trim() else parts[0].trim()
        val cleanRecipient = recipient.trim()
        if (cleanRecipient.contains("@")) {
            com.example.data.DiyaSessionMemory.recordEmail(cleanRecipient)
        } else if (cleanRecipient.isNotBlank()) {
            com.example.data.DiyaSessionMemory.recordContact(cleanRecipient)
        }
        com.example.data.DiyaSessionMemory.recordApp("Gmail")
        if (body.isNotBlank()) com.example.data.DiyaSessionMemory.recordMessage(body)

        return runCatching {
            prepareScreenForExternalLaunch()
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:${Uri.encode(if (cleanRecipient.contains("@")) cleanRecipient else "")}")
                if (cleanRecipient.contains("@")) putExtra(Intent.EXTRA_EMAIL, arrayOf(cleanRecipient))
                if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
                if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val gmailIntent = Intent(intent).apply { setPackage("com.google.android.gm") }
            val chosen = if (gmailIntent.resolveActivity(appContext.packageManager) != null) gmailIntent else intent
            DiyaAccessibilityService.scheduleEmailAutoSend(cleanRecipient, body)
            appContext.startActivity(chosen)
            if (DiyaAccessibilityService.isConnected.value) {
                if (cleanRecipient.contains("@")) {
                    "Email compose khol diya ($cleanRecipient) — Send button khud click kar rahi hoon!"
                } else {
                    "Gmail khol diya — receiver '$cleanRecipient' select karein, main Send kar dungi!"
                }
            } else {
                "Email app khol diya! Auto-send ke liye Settings me Accessibility ON karein."
            }
        }.getOrElse { "Email app nahi mila." }
    }

    private fun copyToClipboard(text: String): String {
        if (text.isBlank()) return "Copy karne ke liye text khaali hai."
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Diya", text))
        return "Clipboard par copy kar diya!"
    }

    private fun openWifiSettings(): String {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else {
                Intent(Settings.ACTION_WIFI_SETTINGS)
            }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            appContext.startActivity(intent)
            "Wi-Fi settings khol di"
        } catch (e: Exception) {
            "Wi-Fi settings nahi khul paayi."
        }
    }

    private fun openBluetoothSettings(): String {
        return try {
            val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "Bluetooth settings khol di"
        } catch (e: Exception) {
            "Bluetooth settings nahi khul paayi."
        }
    }

    private fun dialPhone(target: String, displayLabel: String = target): String {
        val digits = target.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (digits.length < 3) {
            return if (target.isNotBlank()) {
                if (!DiyaCallManager.hasReadContactsPermission(appContext)) {
                    "Contacts permission allow nahi hai — Settings me Contacts ON karein ya seedha number bolein."
                } else {
                    "'$displayLabel' naam ka contact phonebook me nahi mila — dusra naam ya number bolein."
                }
            } else {
                "Kis contact ya number par call lagani hai?"
            }
        }
        val canDirectCall = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CALL_PHONE,
        ) == PackageManager.PERMISSION_GRANTED

        return try {
            prepareScreenForExternalLaunch()
            if (DiyaAccessibilityService.instance != null) {
                DiyaAccessibilityService.scheduleDialerAutoCall(displayLabel.ifBlank { digits })
            }
            if (canDirectCall) {
                val callIntent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$digits")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(callIntent)
                "Direct call laga rahi hoon: ${displayLabel.ifBlank { digits }}"
            } else {
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(dialIntent)
                if (DiyaAccessibilityService.instance != null) {
                    "Dialer khol diya — Diya khud Call button daba kar ${displayLabel.ifBlank { digits }} ko call laga rahi hai!"
                } else {
                    "Dialer khol diya (${displayLabel.ifBlank { digits }}) — direct call ke liye Phone Call ya Accessibility permission ON karein."
                }
            }
        } catch (e: Exception) {
            runCatching {
                if (DiyaAccessibilityService.instance != null) {
                    DiyaAccessibilityService.scheduleDialerAutoCall(displayLabel.ifBlank { digits })
                }
                appContext.startActivity(
                    Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                "Dialer khol diya: ${displayLabel.ifBlank { digits }}"
            }.getOrElse {
                "Call app nahi khul paaya."
            }
        }
    }

    private fun composeSms(number: String, body: String): String {
        return try {
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${number.trim()}")).apply {
                putExtra("sms_body", body)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            "SMS composer khol diya"
        } catch (e: Exception) {
            "Messaging app nahi mila."
        }
    }

    companion object {
        private const val TAG = "DiyaActionExecutor"
        var activeActivityRef: WeakReference<Activity>? = null
        val DEVANAGARI_INDEPENDENT_VOWELS = mapOf(
            'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i",
            'उ' to "u", 'ऊ' to "u", 'ऋ' to "ri", 'ए' to "e",
            'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o",
        )
        val DEVANAGARI_MATRAS = mapOf(
            'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u",
            'ू' to "u", 'ृ' to "ri", 'े' to "e", 'ै' to "ai",
            'ो' to "o", 'ौ' to "au", 'ॉ' to "o",
        )
        val DEVANAGARI_CONSONANTS = mapOf(
            'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
            'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
            'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
            'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
            'प' to "p", 'फ' to "f", 'ब' to "b", 'भ' to "bh", 'म' to "m",
            'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
            'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
            'ळ' to "l", '\u095B' to "z", '\u095E' to "f",
        )
    }
}
