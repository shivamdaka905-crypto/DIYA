package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

class DiyaAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var autoSendJob: Job? = null
    private var autoCallJob: Job? = null

    private var autoAnswerScreenJob: Job? = null
    private var autoEmailJob: Job? = null
    private var autoAppPromptJob: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.i(TAG, "DiyaAccessibilityService connected")
    }

    private fun cancelAllAutomationJobs() {
        autoSendJob?.cancel()
        autoSendJob = null
        autoCallJob?.cancel()
        autoCallJob = null
        autoAnswerScreenJob?.cancel()
        autoAnswerScreenJob = null
        autoEmailJob?.cancel()
        autoEmailJob = null
        autoAppPromptJob?.cancel()
        autoAppPromptJob = null
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (isAutomationAborted()) return
        val pkg = event?.packageName?.toString().orEmpty().lowercase()
        if ((pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b") && pendingWhatsAppContact != null) {
            triggerAutoSendWatcher()
        }
        if (pendingCallExpiresAt > System.currentTimeMillis() &&
            (pendingWhatsAppCallTarget != null || pendingDialerCallTarget != null) &&
            isCallRelatedPackage(pkg)
        ) {
            triggerAutoCallWatcher()
        }
        if (pendingAutoAnswerExpiresAt > System.currentTimeMillis() &&
            (isCallRelatedPackage(pkg) || pkg == "com.android.systemui" || pkg.isEmpty())
        ) {
            triggerIncomingAnswerWatcher()
        }
        if (pendingEmailExpiresAt > System.currentTimeMillis() &&
            pendingEmailRecipient != null &&
            (pkg.contains("gm") || pkg.contains("mail") || pkg.contains("outlook") || pkg.contains("email") || pkg.isEmpty())
        ) {
            triggerEmailAutoSendWatcher()
        }
        if (pendingAppPromptExpiresAt > System.currentTimeMillis() &&
            pendingAppPromptText != null &&
            !pkg.contains("com.diya.android")
        ) {
            triggerAppPromptWatcher()
        }
    }

    private fun triggerEmailAutoSendWatcher() {
        if (autoEmailJob?.isActive == true) return
        autoEmailJob = serviceScope.launch {
            var bodyFilled = false
            var sent = false
            DiyaGlowOverlayManager.setPinnedTask(true)
            DiyaGlowOverlayManager.show(DiyaGlowMode.WORKING, "Writing and sending email...")
            while (System.currentTimeMillis() < pendingEmailExpiresAt && pendingEmailRecipient != null && !sent) {
                val roots = getAllAppWindowRoots()
                val recipient = pendingEmailRecipient.orEmpty()
                val body = pendingEmailBody.orEmpty()
                for (root in roots) {
                    val pkg = root.packageName?.toString().orEmpty().lowercase()
                    if (pkg.contains("com.diya.android")) continue
                    if (body.isNotBlank() && !bodyFilled) {
                        val filled = typeTextIntoFocused(body, fieldHint = "compose", submitEnter = false) ||
                            typeTextIntoFocused(body, fieldHint = "body", submitEnter = false)
                        if (filled) {
                            bodyFilled = true
                            delay(220L)
                        }
                    }
                    // Only click Send immediately when recipient is already a valid email address
                    if (recipient.contains("@")) {
                        if (tapBestSendButton(root)) {
                            sent = true
                            Log.i(TAG, "Email auto-send clicked Send in $pkg")
                            pendingEmailRecipient = null
                            pendingEmailBody = null
                            DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "Email sent!")
                            delay(900L)
                            DiyaGlowOverlayManager.setPinnedTask(false)
                            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
                            return@launch
                        }
                    }
                }
                delay(220L)
            }
            pendingEmailRecipient = null
            pendingEmailBody = null
            DiyaGlowOverlayManager.setPinnedTask(false)
            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
        }
    }

    private fun triggerAppPromptWatcher() {
        if (autoAppPromptJob?.isActive == true) return
        autoAppPromptJob = serviceScope.launch {
            var typed = false
            var sent = false
            var downloaded = false
            val targetApp = pendingAppPromptTarget.orEmpty().lowercase()
            val promptText = pendingAppPromptText.orEmpty()
            val wantDownload = pendingAppPromptDownload
            DiyaGlowOverlayManager.setPinnedTask(true)
            DiyaGlowOverlayManager.show(DiyaGlowMode.WORKING, "Opening $targetApp and entering prompt...")

            while (System.currentTimeMillis() < pendingAppPromptExpiresAt && pendingAppPromptText != null) {
                val roots = getAllAppWindowRoots(preferPackageSubstring = targetApp)
                for (root in roots) {
                    val pkg = root.packageName?.toString().orEmpty().lowercase()
                    if (pkg.contains("com.diya.android")) continue

                    if (!typed && promptText.isNotBlank()) {
                        val okType = typeTextIntoFocused(promptText, fieldHint = "message", submitEnter = false) ||
                            typeTextIntoFocused(promptText, fieldHint = "ask", submitEnter = false) ||
                            typeTextIntoFocused(promptText, fieldHint = "prompt", submitEnter = false) ||
                            typeTextIntoFocused(promptText, fieldHint = "search", submitEnter = false) ||
                            typeTextIntoFocused(promptText, fieldHint = "", submitEnter = false)
                        if (okType) {
                            typed = true
                            DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "Prompt entered — sending now!")
                            delay(320L)
                            break
                        }
                    }

                    if (typed && !sent) {
                        val okSend = tapBestSendButton(root) ||
                            (pkg.contains("chrome") && typeTextIntoFocused(promptText, submitEnter = true))
                        if (okSend) {
                            sent = true
                            DiyaGlowOverlayManager.updateStatus(
                                DiyaGlowMode.WORKING,
                                if (wantDownload) "Sent — looking for Download button..." else "Prompt sent!",
                            )
                            if (!wantDownload) {
                                pendingAppPromptText = null
                                pendingAppPromptTarget = null
                                delay(1_100L)
                                DiyaGlowOverlayManager.setPinnedTask(false)
                                if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
                                return@launch
                            }
                            delay(1_200L)
                            break
                        }
                    }

                    if (sent && wantDownload && !downloaded) {
                        if (tapBestDownloadButton(root)) {
                            downloaded = true
                            DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "Download start kar diya!")
                            pendingAppPromptText = null
                            pendingAppPromptTarget = null
                            delay(1_200L)
                            DiyaGlowOverlayManager.setPinnedTask(false)
                            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
                            return@launch
                        }
                    }
                }
                delay(240L)
            }
            pendingAppPromptText = null
            pendingAppPromptTarget = null
            DiyaGlowOverlayManager.setPinnedTask(false)
            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
        }
    }

    fun tapBestSendButton(root: AccessibilityNodeInfo): Boolean {
        val candidates = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        fun scan(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 28) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val idShort = node.viewIdResourceName?.substringAfterLast("/")?.lowercase().orEmpty()
            val sc = scoreSendButton(
                text = node.text?.toString().orEmpty(),
                contentDesc = node.contentDescription?.toString().orEmpty(),
                viewIdShort = idShort,
                isClickable = node.isClickable || node.parent?.isClickable == true,
                isEditable = node.isEditable,
                isEnabled = node.isEnabled,
                centerX = rect.centerX(),
                centerY = rect.centerY(),
                screenWidth = screenW,
                screenHeight = screenH,
            )
            if (sc >= 70) {
                candidates += sc to node
            }
            for (i in 0 until node.childCount) scan(node.getChild(i), depth + 1)
        }
        scan(root, 0)
        val best = candidates.maxByOrNull { it.first }?.second ?: return false
        return clickNodeOrAncestor(best)
    }

    fun tapBestDownloadButton(root: AccessibilityNodeInfo): Boolean {
        val candidates = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
        fun scan(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 28) return
            val idShort = node.viewIdResourceName?.substringAfterLast("/")?.lowercase().orEmpty()
            val sc = scoreDownloadButton(
                text = node.text?.toString().orEmpty(),
                contentDesc = node.contentDescription?.toString().orEmpty(),
                viewIdShort = idShort,
                isClickable = node.isClickable || node.parent?.isClickable == true,
                isEditable = node.isEditable,
                isEnabled = node.isEnabled,
            )
            if (sc >= 70) {
                candidates += sc to node
            }
            for (i in 0 until node.childCount) scan(node.getChild(i), depth + 1)
        }
        scan(root, 0)
        val best = candidates.maxByOrNull { it.first }?.second ?: return false
        return clickNodeOrAncestor(best)
    }

    private fun clickNodeOrAncestor(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 4) {
            if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            cur = cur.parent
            hops++
        }
        val r = Rect()
        node.getBoundsInScreen(r)
        return if (!r.isEmpty) tapAt(r.centerX().toFloat(), r.centerY().toFloat()) else false
    }

    private fun isCallRelatedPackage(pkgLower: String): Boolean {
        if (pkgLower.isEmpty()) return true
        return pkgLower.contains("dialer") ||
            pkgLower.contains("incallui") ||
            pkgLower.contains("telecom") ||
            pkgLower.contains("contacts") ||
            pkgLower.contains("phone") ||
            pkgLower.contains("truecaller") ||
            pkgLower == "com.whatsapp" ||
            pkgLower == "com.whatsapp.w4b" ||
            pkgLower == "org.telegram.messenger" ||
            pkgLower == "android"
    }

    private fun isOngoingCallScreen(roots: List<AccessibilityNodeInfo>): Boolean {
        if (DiyaCallManager.callState.value.phase == CallPhase.OFFHOOK) return true
        val activeMarkers = listOf("dialing", "ringing", "calling…", "calling...", "on hold", "end call", "hang up", "कॉल हो रही है")
        for (root in roots) {
            val txt = mutableListOf<String>().also { collectText(root, it, 0) }.joinToString(" ").lowercase()
            if (activeMarkers.any { it in txt } && ("mute" in txt || "speaker" in txt || "keypad" in txt || "end" in txt || "स्पीकर" in txt)) {
                return true
            }
        }
        return false
    }

    private fun triggerAutoCallWatcher() {
        if (autoCallJob?.isActive == true) return
        autoCallJob = serviceScope.launch {
            var tappedWaHeader = false
            var tappedDialerCall = false
            var tappedSim = false
            var lastTapAtMs = 0L

            DiyaGlowOverlayManager.setPinnedTask(true)
            DiyaGlowOverlayManager.show(DiyaGlowMode.WORKING, "Placing call — tapping call button...")
            while (System.currentTimeMillis() < pendingCallExpiresAt &&
                (pendingWhatsAppCallTarget != null || pendingDialerCallTarget != null)
            ) {
                val roots = getAllAppWindowRoots()
                if (isOngoingCallScreen(roots)) {
                    Log.i(TAG, "Auto-call watcher confirmed active/ringing call screen")
                    pendingWhatsAppCallTarget = null
                    pendingDialerCallTarget = null
                    DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "Call connected!")
                    delay(700L)
                    DiyaGlowOverlayManager.setPinnedTask(false)
                    if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
                    return@launch
                }

                val now = System.currentTimeMillis()
                val wantWa = pendingWhatsAppCallTarget != null
                val wantDialer = pendingDialerCallTarget != null
                val isVideo = pendingWhatsAppCallIsVideo

                var didTap = false
                for (root in roots) {
                    val pkg = root.packageName?.toString().orEmpty().lowercase()

                    // 1) Dual-SIM chooser dialog ("Choose SIM", "SIM 1", "Jio", "Airtel", etc.)
                    if (!tappedSim && tapSimPickerIfVisible(root)) {
                        tappedSim = true
                        didTap = true
                        lastTapAtMs = now
                        delay(300L)
                        break
                    }

                    // 2) WhatsApp call confirmation dialog OR chat header call icon
                    if (wantWa && (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b" || pkg == "android")) {
                        if (tapWhatsAppConfirmCallButton(root, isVideo)) {
                            didTap = true
                            lastTapAtMs = now
                            delay(350L)
                            break
                        }
                        if (!tappedWaHeader && (now - lastTapAtMs > 250L) && tapWhatsAppChatCallIcon(root, isVideo)) {
                            tappedWaHeader = true
                            didTap = true
                            lastTapAtMs = now
                            delay(320L)
                            break
                        }
                    }

                    // 3) Cellular Dialer / Contact card final "Call" button (handles Google/Samsung/MIUI/Vivo/Oppo/Truecaller!)
                    if (wantDialer && isCallRelatedPackage(pkg) && pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") {
                        // Allow re-tap every 1.4s if the call hasn't connected yet (e.g. contact card -> dialer -> Call FAB)
                        if ((!tappedDialerCall || now - lastTapAtMs > 1_400L) && tapDialerCallButton(root, pkg)) {
                            tappedDialerCall = true
                            didTap = true
                            lastTapAtMs = now
                            delay(350L)
                            break
                        }
                    }
                }
                if (!didTap) {
                    delay(120L)
                }
            }
            pendingWhatsAppCallTarget = null
            pendingDialerCallTarget = null
            DiyaGlowOverlayManager.setPinnedTask(false)
            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
        }
    }

    private fun tapSimPickerIfVisible(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val allText = mutableListOf<String>().also { collectText(root, it, 0) }.joinToString(" ").lowercase()
        val isSimDialog = "choose sim" in allText ||
            "select sim" in allText ||
            "call with" in allText ||
            "sim card" in allText ||
            "सिम चुनें" in allText ||
            ("sim 1" in allText && "sim 2" in allText) ||
            ("sim1" in allText && "sim2" in allText)
        if (!isSimDialog) return false

        val simLabels = listOf("SIM 1", "SIM1", "Sim 1", "सिम 1")
        for (lbl in simLabels) {
            val matches = root.findAccessibilityNodeInfosByText(lbl)
            for (n in matches) {
                if (n.isVisibleToUser && clickSelfOrParentOrBounds(n)) return true
            }
        }
        val listNodes = root.findAccessibilityNodeInfosByViewId("android:id/list")
        if (!listNodes.isNullOrEmpty() && listNodes[0].childCount > 0) {
            if (clickSelfOrParentOrBounds(listNodes[0].getChild(0))) return true
        }
        return false
    }

    private fun tapDialerCallButton(root: AccessibilityNodeInfo?, pkgLower: String): Boolean {
        if (root == null) return false
        val callIdSuffixes = listOf(
            ":id/dialpad_floating_action_button",
            ":id/floating_action_button_call",
            ":id/dial_button",
            ":id/dialbutton",
            ":id/btn_call",
            ":id/call_button",
            ":id/call_btn",
            ":id/fab_call",
            ":id/action_call",
            ":id/single_call",
            ":id/phone_call",
            ":id/btn_dial",
            ":id/voip_call_button",
            ":id/call_action_button",
        )
        for (suffix in callIdSuffixes) {
            val node = findNodeByViewIdSuffix(root, suffix, 0)
            if (node != null && node.isEnabled && clickSelfOrParentOrBounds(node)) {
                Log.i(TAG, "Tapped dialer call button by id=$suffix on $pkgLower")
                return true
            }
        }

        val scored = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
        collectDialerCallButtonCandidates(root, scored, 0)
        val best = scored.maxByOrNull { it.first }
        if (best != null && best.first >= 70 && clickSelfOrParentOrBounds(best.second)) {
            Log.i(TAG, "Tapped dialer call button by score=${best.first} on $pkgLower")
            return true
        }

        // Last-resort: bottom-center circular FAB on a known dialer screen when digits are visible
        if (pkgLower.contains("dialer") || pkgLower.contains("contacts") || pkgLower.contains("phone")) {
            val metrics = resources.displayMetrics
            val w = metrics.widthPixels.toFloat().coerceAtLeast(1f)
            val h = metrics.heightPixels.toFloat().coerceAtLeast(1f)
            val screenText = mutableListOf<String>().also { collectText(root, it, 0) }.joinToString(" ")
            val hasPhoneDigits = screenText.count { it.isDigit() } >= 7
            if (hasPhoneDigits) {
                val fab = findBottomCenterClickableButton(root, w, h, 0)
                if (fab != null && clickSelfOrParentOrBounds(fab)) {
                    Log.i(TAG, "Tapped bottom-center dialer FAB fallback on $pkgLower")
                    return true
                }
            }
        }
        return false
    }

    private fun collectDialerCallButtonCandidates(
        node: AccessibilityNodeInfo?,
        out: MutableList<Pair<Int, AccessibilityNodeInfo>>,
        depth: Int,
    ) {
        if (node == null || depth > 28) return
        if (node.isVisibleToUser && node.isEnabled) {
            val txt = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val vidShort = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val score = scoreDialCallButton(
                text = txt,
                contentDesc = desc,
                viewIdShort = vidShort,
                isClickable = node.isClickable,
                isEditable = node.isEditable,
                isSelected = node.isSelected,
                boundsHeight = rect.height(),
                screenHeight = resources.displayMetrics.heightPixels,
                centerY = rect.centerY(),
            )
            if (score > 0) {
                out += score to node
            }
        }
        for (i in 0 until node.childCount) {
            collectDialerCallButtonCandidates(node.getChild(i), out, depth + 1)
        }
    }

    private fun findBottomCenterClickableButton(
        node: AccessibilityNodeInfo?,
        screenW: Float,
        screenH: Float,
        depth: Int,
    ): AccessibilityNodeInfo? {
        if (node == null || depth > 24) return null
        if (node.isVisibleToUser && node.isClickable && !node.isEditable && node.isEnabled) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val cx = rect.centerX() / screenW
            val cy = rect.centerY() / screenH
            val isCircularish = rect.width() in 80..360 && rect.height() in 80..360
            val inFabZone = cx in 0.30f..0.70f && cy in 0.68f..0.95f
            val txtLower = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val notDigitKey = txtLower.isEmpty() || txtLower.none { it.isDigit() }
            if (isCircularish && inFabZone && notDigitKey) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val found = findBottomCenterClickableButton(node.getChild(i), screenW, screenH, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun tapWhatsAppConfirmCallButton(root: AccessibilityNodeInfo?, isVideo: Boolean): Boolean {
        if (root == null) return false
        val confirmTexts = buildList {
            add("Start call")
            add("Start Call")
            add("Start voice call")
            if (isVideo) add("Start video call")
            add("Call")
            add("Start")
            add("Continue")
            add("शुरू करें")
            add("कॉल करें")
            add("कॉल")
            if (isVideo) add("Video call") else add("Voice call")
        }
        for (lbl in confirmTexts) {
            val byText = root.findAccessibilityNodeInfosByText(lbl)
            for (node in byText) {
                val txt = node.text?.toString()?.trim().orEmpty()
                val low = txt.lowercase()
                val forbidden = low == "chats" || low == "calls" || low == "call log" ||
                    low == "call history" || low == "voice calls" || low == "missed" || low == "cancel"
                if (!forbidden && (txt.equals(lbl, true) || (lbl.length > 4 && lbl.lowercase() in low)) &&
                    !node.isEditable && node.isVisibleToUser && clickSelfOrParentOrBounds(node)
                ) {
                    return true
                }
            }
            val byDesc = findByContentDescExact(root, lbl, 0)
            if (byDesc != null && clickSelfOrParentOrBounds(byDesc)) return true
        }
        val confirmViewIds = listOf(
            ":id/call_confirmation_dialog_call",
            ":id/start_call_btn",
            ":id/confirm_call_button",
        )
        for (vid in confirmViewIds) {
            val found = findNodeByViewIdSuffix(root, vid, 0)
            if (found != null && clickSelfOrParentOrBounds(found)) return true
        }
        // Check standard AlertDialog positive button (android:id/button1) ONLY when dialog contains call prompt text
        val screenTxt = mutableListOf<String>().also { collectText(root, it, 0) }.joinToString(" ").lowercase()
        if ("call" in screenTxt || "कॉल" in screenTxt || "whatsapp" in screenTxt) {
            val btn1 = findNodeByViewIdSuffix(root, "android:id/button1", 0)
            if (btn1 != null) {
                val btnTxt = btn1.text?.toString()?.lowercase().orEmpty()
                if ("start" in btnTxt || "call" in btnTxt || "ok" in btnTxt || "yes" in btnTxt || "कॉल" in btnTxt || "continue" in btnTxt) {
                    if (clickSelfOrParentOrBounds(btn1)) return true
                }
            }
        }
        return false
    }

    private fun tapWhatsAppChatCallIcon(root: AccessibilityNodeInfo?, isVideo: Boolean): Boolean {
        if (root == null) return false
        val vidCandidates = if (isVideo) {
            listOf(":id/menuitem_video_call", ":id/video_call_btn", ":id/call_btn")
        } else {
            listOf(":id/menuitem_call", ":id/voice_call_btn", ":id/audio_call_btn", ":id/call_btn")
        }
        for (vid in vidCandidates) {
            val node = findNodeByViewIdSuffix(root, vid, 0)
            if (node != null && clickSelfOrParentOrBounds(node)) return true
        }
        val descCandidates = if (isVideo) {
            listOf("Video call", "video call", "वीडियो कॉल")
        } else {
            listOf("Voice call", "Audio call", "Call", "वॉइस कॉल")
        }
        for (d in descCandidates) {
            val node = findByContentDesc(root, d, 0)
            if (node != null && clickSelfOrParentOrBounds(node)) return true
        }
        return false
    }

    private fun findNodeByViewIdSuffix(node: AccessibilityNodeInfo?, suffix: String, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 24) return null
        val vid = node.viewIdResourceName.orEmpty().lowercase()
        if (vid.endsWith(suffix.lowercase()) && node.isVisibleToUser) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByViewIdSuffix(node.getChild(i), suffix, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun triggerAutoSendWatcher() {
        if (autoSendJob?.isActive == true) return
        autoSendJob = serviceScope.launch {
            val rawQuery = pendingWhatsAppContact ?: return@launch
            val displayTarget = pendingResolvedDisplayName?.takeIf { it.isNotBlank() } ?: rawQuery
            val hasDirectJid = pendingHasDirectJid
            val expiry = pendingExpiresAt
            var typedSearch = false
            var tappedContact = false
            var sentOnce = false
            var pollCount = 0

            DiyaGlowOverlayManager.setPinnedTask(true)
            DiyaGlowOverlayManager.show(DiyaGlowMode.WORKING, "Sending message to $displayTarget...")

            while (System.currentTimeMillis() < expiry && pendingWhatsAppContact != null) {
                pollCount++
                val waRoots = getAllAppWindowRoots("com.whatsapp").filter {
                    val p = it.packageName?.toString().orEmpty()
                    p == "com.whatsapp" || p == "com.whatsapp.w4b" || p == "android"
                }
                for (root in waRoots) {
                    val pkg = root.packageName?.toString().orEmpty()
                    if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") {
                        // Interstitial chooser/confirmation dialog (including "Share with Ravi? [Cancel] [OK]")
                        if (tapWhatsAppShareConfirmDialog(root) || tapContinueInterstitial(root)) {
                            delay(240L)
                            break
                        }
                        continue
                    }

                    // 0a) Handle "Share with Ravi? [Cancel] [OK]" confirmation popup IMMEDIATELY!
                    if (tapWhatsAppShareConfirmDialog(root)) {
                        Log.i(TAG, "Auto-clicked WhatsApp Share confirm OK dialog")
                        delay(320L)
                        break
                    }

                    // 0b) Handle "Continue to chat" / "Continue" / "Open" interstitials
                    if (tapContinueInterstitial(root)) {
                        delay(260L)
                        break
                    }

                    // 1) Direct Send! ONLY tap Send if we jumped via direct JID OR explicitly tapped the matching contact row.
                    // Never blindly tap Send inside a random chat or picker screen!
                    val isVoiceNote = pendingIsVoiceNote
                    val safeToSend = hasDirectJid || tappedContact
                    val onPicker = isWhatsAppPickerScreen(root)
                    if (safeToSend && !onPicker) {
                        if (isVoiceNote) {
                            // Give WhatsApp a moment to finish attaching/rendering the audio waveform preview.
                            delay(380L)
                        }
                        if (tapSendButton(root)) {
                            if (!sentOnce) {
                                sentOnce = true
                                delay(if (isVoiceNote) 450L else 320L)
                                getAllAppWindowRoots("com.whatsapp").forEach { r2 ->
                                    val p2 = r2.packageName?.toString().orEmpty()
                                    if (p2.startsWith("com.whatsapp")) {
                                        tapWhatsAppShareConfirmDialog(r2)
                                        tapSendButton(r2)
                                    }
                                }
                            }
                            pendingWhatsAppContact = null
                            DiyaGlowOverlayManager.updateStatus(
                                DiyaGlowMode.WORKING,
                                if (isVoiceNote) "Voice note sent!" else "Message sent!",
                            )
                            delay(700L)
                            DiyaGlowOverlayManager.setPinnedTask(false)
                            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
                            return@launch
                        }
                    }

                    // 2) If WhatsApp landed on "Send to..." contact picker, tap visible matching contact row first!
                    if (!tappedContact && (onPicker || (!hasDirectJid && pollCount >= 2))) {
                        val candidateNames = buildList {
                            if (displayTarget.isNotBlank()) add(displayTarget)
                            if (rawQuery.isNotBlank() && !rawQuery.equals(displayTarget, true)) add(rawQuery)
                            val firstWord = displayTarget.substringBefore(" ").trim()
                            // Only fall back to first word when it is specific enough (>= 4 chars) to avoid collisions
                            if (firstWord.length >= 4 && !firstWord.equals(displayTarget, true)) add(firstWord)
                        }
                        var directlyPicked = false
                        for (name in candidateNames) {
                            if (tapVisibleContactNode(root, name)) {
                                directlyPicked = true
                                break
                            }
                        }
                        if (directlyPicked) {
                            tappedContact = true
                            delay(340L)
                            break
                        }
                    }

                    // 3) Picker search fallback when contact isn't visible yet
                    val allowSearchFallback = !typedSearch && displayTarget.isNotBlank() &&
                        (!hasDirectJid || pollCount >= 5) && onPicker
                    if (allowSearchFallback) {
                        val searchTapped = tapByContentDescExact(root, "Search") ||
                            findNodeByViewIdSuffix(root, ":id/menuitem_search", 0)?.let { clickSelfOrParentOrBounds(it) } == true ||
                            tapByText("Search")
                        if (searchTapped) {
                            delay(240L)
                            if (typeTextIntoFocused(displayTarget)) {
                                typedSearch = true
                                delay(420L)
                                break
                            }
                        } else if (typeTextIntoFocused(displayTarget)) {
                            typedSearch = true
                            delay(420L)
                            break
                        }
                    }
                }
                delay(180L)
            }
            pendingWhatsAppContact = null
            DiyaGlowOverlayManager.setPinnedTask(false)
            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
        }
    }

    private fun tapWhatsAppShareConfirmDialog(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val allText = mutableListOf<String>().also { collectText(root, it, 0) }.joinToString(" ")
        if (!isShareConfirmDialogText(allText)) return false

        // 1) Standard Android AlertDialog positive button (android:id/button1)
        val positiveId = findNodeByViewIdSuffix(root, "android:id/button1", 0)
        if (positiveId != null && positiveId.isEnabled && clickSelfOrParentOrBounds(positiveId)) {
            return true
        }
        // 2) Exact positive confirmation label ("OK", "Send", "Continue", "ठीक है")
        val okLabels = listOf("OK", "Ok", "ok", "SEND", "Send", "Continue", "Share", "ठीक है", "भेजें")
        for (lbl in okLabels) {
            val matches = root.findAccessibilityNodeInfosByText(lbl)
            for (n in matches) {
                val txt = n.text?.toString()?.trim().orEmpty()
                val desc = n.contentDescription?.toString()?.trim().orEmpty()
                val isExact = txt.equals(lbl, true) || desc.equals(lbl, true)
                val isHeader = txt.contains("send to", true) || desc.contains("send to", true)
                if (isExact && !isHeader && !n.isEditable && n.isVisibleToUser && n.isEnabled && clickSelfOrParentOrBounds(n)) {
                    return true
                }
            }
        }
        return false
    }

    private fun tapContinueInterstitial(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val labels = listOf("Continue to chat", "CONTINUE TO CHAT", "Continue", "Open WhatsApp", "Open")
        for (lbl in labels) {
            val matches = root.findAccessibilityNodeInfosByText(lbl)
            for (node in matches) {
                val txt = node.text?.toString()?.trim().orEmpty()
                if ((txt.equals(lbl, true) || (lbl.contains("chat", true) && txt.contains("continue", true))) &&
                    !node.isEditable && node.isVisibleToUser && clickSelfOrParentOrBounds(node)
                ) {
                    return true
                }
            }
        }
        return false
    }

    private fun isWhatsAppPickerScreen(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val markers = listOf("Send to", "Forward to", "Frequently contacted", "Recent chats")
        return markers.any { m ->
            root.findAccessibilityNodeInfosByText(m).isNotEmpty()
        }
    }

    private fun tapVisibleContactNode(root: AccessibilityNodeInfo?, query: String): Boolean {
        if (root == null || query.isBlank()) return false
        val clean = query.trim()
        val matches = root.findAccessibilityNodeInfosByText(clean)
        val blockedHeaders = setOf("send to", "forward to", "frequently contacted", "recent chats", "other contacts", "search")
        val wordBoundary = Regex("""(?:^|\s)${Regex.escape(clean)}(?:\s|$)""", RegexOption.IGNORE_CASE)

        // Pass 1: Strict exact contact display-name match only (prevents "Ram" -> "Ramesh" or preview text clicks)
        for (node in matches) {
            val txt = node.text?.toString()?.trim().orEmpty()
            if (node.isEditable || !node.isVisibleToUser || txt.lowercase() in blockedHeaders) continue
            if (txt.equals(clean, ignoreCase = true) && clickSelfOrParentOrBounds(node)) {
                return true
            }
        }
        // Pass 2: Full word-boundary match on short contact-title-like nodes (never long message previews)
        for (node in matches) {
            val txt = node.text?.toString()?.trim().orEmpty()
            if (node.isEditable || !node.isVisibleToUser || txt.lowercase() in blockedHeaders) continue
            if (txt.length <= clean.length + 18 && wordBoundary.containsMatchIn(txt) && clickSelfOrParentOrBounds(node)) {
                return true
            }
        }
        return false
    }

    private fun tapSendButton(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        // 1) View IDs are the most reliable across languages & themes
        val byId = findSendButtonByViewId(root, 0)
        if (byId != null && clickSelfOrParentOrBounds(byId)) return true

        // 2) Exact contentDescription match (never match "Send to" picker header!)
        val exactLabels = listOf("Send", "SEND", "भेजें", "पठाउनुहोस्", "पठाउ", "Send message", "Send button")
        for (lbl in exactLabels) {
            val byDesc = findByContentDescExact(root, lbl, 0)
            if (byDesc != null && clickSelfOrParentOrBounds(byDesc)) return true
        }

        // 3) Exact text on clickable send pill (skip "Send to" / "Send feedback")
        for (lbl in listOf("Send", "SEND", "भेजें", "पठाउनुहोस्", "पठाउ")) {
            val nodes = root.findAccessibilityNodeInfosByText(lbl)
            for (n in nodes) {
                val txt = n.text?.toString()?.trim().orEmpty()
                val desc = n.contentDescription?.toString()?.trim().orEmpty()
                val isExact = txt.equals(lbl, true) || desc.equals(lbl, true)
                val isBadHeader = txt.contains("send to", true) || desc.contains("send to", true)
                if (isExact && !isBadHeader && !n.isEditable && n.isVisibleToUser && clickSelfOrParentOrBounds(n)) {
                    return true
                }
            }
        }
        return false
    }

    private fun triggerIncomingAnswerWatcher() {
        if (autoAnswerScreenJob?.isActive == true) return
        autoAnswerScreenJob = serviceScope.launch {
            var swipeAttempted = false
            DiyaGlowOverlayManager.setPinnedTask(true)
            DiyaGlowOverlayManager.show(DiyaGlowMode.WORKING, "Answering call...")
            while (System.currentTimeMillis() < pendingAutoAnswerExpiresAt) {
                if (DiyaCallManager.callState.value.phase == CallPhase.OFFHOOK) {
                    pendingAutoAnswerExpiresAt = 0L
                    DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "Call answered!")
                    delay(700L)
                    DiyaGlowOverlayManager.setPinnedTask(false)
                    if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
                    return@launch
                }
                if (answerIncomingCallOnScreen(trySwipeFallback = !swipeAttempted)) {
                    delay(350L)
                    if (DiyaCallManager.callState.value.phase == CallPhase.OFFHOOK) {
                        pendingAutoAnswerExpiresAt = 0L
                        DiyaGlowOverlayManager.updateStatus(DiyaGlowMode.WORKING, "Call utha liya!")
                        delay(700L)
                        DiyaGlowOverlayManager.setPinnedTask(false)
                        if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
                        return@launch
                    }
                    swipeAttempted = true
                }
                delay(140L)
            }
            pendingAutoAnswerExpiresAt = 0L
            DiyaGlowOverlayManager.setPinnedTask(false)
            if (!hasActiveWatcher()) DiyaGlowOverlayManager.hide(force = true)
        }
    }

    fun answerIncomingCallOnScreen(trySwipeFallback: Boolean = true): Boolean {
        // Also try instant notification PendingIntent action before UI tapping
        if (DiyaNotificationListener.answerIncomingCallNotification(this)) {
            return true
        }
        val roots = getAllAppWindowRoots("", includeSystemUi = true)
        val idSuffixes = listOf(
            ":id/accept_call", ":id/answer_button", ":id/answer", ":id/btn_answer",
            ":id/incall_answer_button", ":id/voip_answer_button", ":id/call_answer",
            ":id/answer_view", ":id/incoming_call_answer",
        )
        val labels = listOf(
            "Answer", "Accept", "Pick up", "Reply with call",
            "जवाब दें", "उठाएं", "उठाउ", "स्वीकार करें", "स्वीकार गर्नुहोस्",
        )
        for (root in roots) {
            for (suffix in idSuffixes) {
                val node = findNodeByViewIdSuffix(root, suffix, 0)
                if (node != null && clickSelfOrParentOrBounds(node)) return true
            }
            for (lbl in labels) {
                val byDesc = findByContentDescExact(root, lbl, 0)
                if (byDesc != null && clickSelfOrParentOrBounds(byDesc)) return true
                val matches = root.findAccessibilityNodeInfosByText(lbl)
                for (n in matches) {
                    val txt = n.text?.toString()?.trim().orEmpty()
                    val desc = n.contentDescription?.toString()?.trim().orEmpty()
                    if ((txt.equals(lbl, true) || desc.equals(lbl, true)) &&
                        !n.isEditable && n.isVisibleToUser && clickSelfOrParentOrBounds(n)
                    ) {
                        return true
                    }
                }
            }
        }
        // Fallback: swipe-to-answer gesture for MIUI/Samsung/Google Dialer incoming screens
        if (trySwipeFallback) {
            val incomingLooksVisible = roots.any { r ->
                val pkg = r.packageName?.toString().orEmpty().lowercase()
                val txt = mutableListOf<String>().also { collectText(r, it, 0) }.joinToString(" ").lowercase()
                (pkg.contains("incall") || pkg.contains("dialer") || pkg.contains("phone")) &&
                    ("incoming" in txt || "swipe" in txt || "answer" in txt || "decline" in txt || "reject" in txt)
            }
            if (incomingLooksVisible) {
                val dm = resources.displayMetrics
                val midX = dm.widthPixels * 0.5f
                val startY = dm.heightPixels * 0.78f
                val endY = dm.heightPixels * 0.44f
                return swipe(midX, startY, midX, endY, 280L)
            }
        }
        return false
    }

    fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 280L): Boolean {
        if (isAutomationAborted()) return false
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(100L, 1000L)))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun endOrRejectCallOnScreen(): Boolean {
        if (DiyaNotificationListener.declineIncomingCallNotification(this)) {
            return true
        }
        val roots = getAllAppWindowRoots("", includeSystemUi = true)
        val idSuffixes = listOf(
            ":id/end_call", ":id/decline_call", ":id/reject_button", ":id/decline_button",
            ":id/hangup", ":id/incall_end_call", ":id/end_call_button", ":id/voip_decline_button",
            ":id/call_end_button",
        )
        val labels = listOf(
            "Decline", "Reject", "End call", "Hang up", "Dismiss", "End",
            "काटें", "कॉल काटें", "अस्वीकार", "अस्वीकार करें", "अस्वीकार गर्नुहोस्", "कट",
        )
        for (root in roots) {
            for (suffix in idSuffixes) {
                val node = findNodeByViewIdSuffix(root, suffix, 0)
                if (node != null && clickSelfOrParentOrBounds(node)) return true
            }
            for (lbl in labels) {
                val byDesc = findByContentDescExact(root, lbl, 0)
                if (byDesc != null && clickSelfOrParentOrBounds(byDesc)) return true
                val matches = root.findAccessibilityNodeInfosByText(lbl)
                for (n in matches) {
                    val txt = n.text?.toString()?.trim().orEmpty()
                    val desc = n.contentDescription?.toString()?.trim().orEmpty()
                    if ((txt.equals(lbl, true) || desc.equals(lbl, true)) &&
                        !n.isEditable && n.isVisibleToUser && clickSelfOrParentOrBounds(n)
                    ) {
                        return true
                    }
                }
            }
        }
        return false
    }

    private fun findByContentDescExact(node: AccessibilityNodeInfo?, target: String, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 24) return null
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        if (desc.equals(target, ignoreCase = true) && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val found = findByContentDescExact(node.getChild(i), target, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun findSendButtonByViewId(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 24) return null
        val vid = node.viewIdResourceName.orEmpty().lowercase()
        val isSendId = vid.endsWith(":id/send") ||
            vid.endsWith(":id/send_btn") ||
            vid.endsWith(":id/conversation_send_button") ||
            vid.endsWith(":id/send_container") ||
            vid.endsWith(":id/send_button")
        if (isSendId && node.isVisibleToUser && node.isEnabled) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findSendButtonByViewId(node.getChild(i), depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun tapByContentDescExact(root: AccessibilityNodeInfo?, target: String): Boolean {
        val node = findByContentDesc(root, target, 0) ?: return false
        return clickSelfOrParentOrBounds(node)
    }

    private fun clickSelfOrParentOrBounds(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        var current: AccessibilityNodeInfo? = node
        var hops = 0
        while (current != null && hops < 5) {
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
            hops++
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty && rect.centerX() > 0 && rect.centerY() > 0) {
            return tapAt(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        return false
    }

    fun tapAt(x: Float, y: Float): Boolean {
        if (isAutomationAborted()) return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    override fun onInterrupt() {
        Log.w(TAG, "DiyaAccessibilityService interrupted")
    }

    /**
     * Ultra-fast (<150ms) deterministic click pass run BEFORE calling cloud AI in the autonomous loop.
     * Immediately handles incoming call Answer buttons, WhatsApp "Share with ...? [OK]" dialogs,
     * "Continue to chat" interstitials, Dual-SIM choosers, and obvious Send buttons.
     */
    fun tryFastDeterministicStep(goal: String): String? {
        if (isAutomationAborted()) return null
        val g = goal.lowercase()
        val isAnswerGoal = "answer" in g || "utha" in g || "pick up" in g || "accept" in g || "उठा" in g
        val isCallGoal = "call" in g || "dial" in g || "कॉल" in g || "phone" in g || "फोन" in g
        val isMsgGoal = "send" in g || "msg" in g || "message" in g || "bhej" in g || "भेज" in g || "मैसेज" in g || "likh" in g

        if (isAnswerGoal) {
            if (answerIncomingCallOnScreen(trySwipeFallback = false)) {
                return "Tapped incoming call Answer button"
            }
        }
        val roots = getAllAppWindowRoots(includeSystemUi = isAnswerGoal)
        for (root in roots) {
            val pkg = root.packageName?.toString().orEmpty().lowercase()
            if (pkg.contains("com.diya.android")) continue
            if (tapWhatsAppShareConfirmDialog(root)) {
                return "Auto-clicked Share confirmation OK"
            }
            if (tapContinueInterstitial(root)) {
                return "Auto-clicked Continue"
            }
            if (isCallGoal && tapSimPickerIfVisible(root)) {
                return "Auto-selected SIM 1"
            }
            if (isMsgGoal && (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b") && tapSendButton(root)) {
                return "Auto-clicked WhatsApp Send"
            }
        }
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        autoSendJob?.cancel()
        autoCallJob?.cancel()
        autoAnswerScreenJob?.cancel()
        autoEmailJob?.cancel()
        autoAppPromptJob?.cancel()
        DiyaGlowOverlayManager.hide(force = true)
        if (instance === this) instance = null
        _isConnected.value = false
    }

    private fun getAllAppWindowRoots(
        preferPackageSubstring: String = "",
        includeSystemUi: Boolean = false,
    ): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        runCatching {
            windows?.sortedWith(
                compareByDescending<android.view.accessibility.AccessibilityWindowInfo> {
                    val pkg = it.root?.packageName?.toString().orEmpty()
                    preferPackageSubstring.isNotBlank() && pkg.contains(preferPackageSubstring, ignoreCase = true)
                }.thenByDescending { it.isActive }
                    .thenByDescending { it.isFocused }
                    .thenByDescending { it.layer },
            )?.forEach { win ->
                if (win.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD) return@forEach
                if (win.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) return@forEach
                val r = win.root ?: return@forEach
                val pkg = r.packageName?.toString().orEmpty()
                if (pkg.contains("com.diya.android", ignoreCase = true)) return@forEach
                if (!includeSystemUi && pkg == "com.android.systemui" && list.isNotEmpty()) return@forEach
                list += r
            }
        }
        rootInActiveWindow?.let { active ->
            val activePkg = active.packageName?.toString().orEmpty()
            if (!activePkg.contains("com.diya.android", ignoreCase = true) && list.none { it === active }) {
                list.add(0, active)
            }
        }
        return list.distinctBy { "${it.windowId}:${it.packageName}" }
    }

    fun getCurrentPackageName(): String =
        getAllAppWindowRoots()
            .firstOrNull {
                val p = it.packageName?.toString().orEmpty()
                p.isNotBlank() && p != "com.diya.android" && p != "com.example"
            }?.packageName?.toString()
            ?: rootInActiveWindow?.packageName?.toString().orEmpty()

    fun readScreenText(): String {
        val roots = getAllAppWindowRoots()
        if (roots.isEmpty()) return "Screen is not readable right now."
        val lines = mutableListOf<String>()
        roots.forEach { r -> collectText(r, lines, depth = 0) }
        val pkg = roots.firstOrNull()?.packageName?.toString().orEmpty()
        return if (lines.isEmpty()) {
            "No visible text found on screen."
        } else {
            val joined = lines.distinct().take(65).joinToString("\n")
            if (!pkg.contains("com.diya.android")) {
                com.example.data.DiyaSessionMemory.recordScreenObservation(pkg, joined)
            }
            joined
        }
    }

    /**
     * Structured UI tree snapshot used by Diya's Autonomous Phone Agent.
     */
    fun readScreenTreeStructured(): String {
        val roots = getAllAppWindowRoots()
        if (roots.isEmpty()) return "No active window"
        val items = mutableListOf<String>()
        for (root in roots.take(3)) {
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg.isNotBlank()) items += "WINDOW: $pkg"
            collectStructuredNodes(root, items, depth = 0)
            if (items.size >= 115) break
        }
        return if (items.isEmpty()) "No UI elements found"
        else items.take(120).joinToString("\n")
    }

    private fun extractFirstDescendantLabel(node: AccessibilityNodeInfo?, depth: Int): String {
        if (node == null || depth > 3) return ""
        val t = node.text?.toString()?.trim().orEmpty()
        if (t.isNotEmpty()) return t
        val d = node.contentDescription?.toString()?.trim().orEmpty()
        if (d.isNotEmpty()) return d
        for (i in 0 until node.childCount) {
            val sub = extractFirstDescendantLabel(node.getChild(i), depth + 1)
            if (sub.isNotEmpty()) return sub
        }
        return ""
    }

    private fun collectStructuredNodes(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 28 || out.size >= 120) return
        val txt = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim().orEmpty() else ""
        val vidShort = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
        val childFallback = if (txt.isEmpty() && desc.isEmpty() && node.isClickable) {
            extractFirstDescendantLabel(node, 0)
        } else {
            ""
        }

        if (txt.isNotEmpty() || desc.isNotEmpty() || childFallback.isNotEmpty() || node.isEditable || node.isClickable) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0 && node.isVisibleToUser) {
                val flags = buildList {
                    if (node.isClickable) add("tap")
                    if (node.isEditable) add("edit")
                    if (node.isScrollable) add("scroll")
                    if (node.isChecked) add("checked")
                    if (node.isSelected) add("selected")
                }.joinToString(",")
                val label = buildString {
                    if (txt.isNotEmpty()) append("t=\"${txt.take(64)}\" ")
                    else if (childFallback.isNotEmpty()) append("t=\"${childFallback.take(64)}\" ")
                    if (desc.isNotEmpty() && desc != txt) append("d=\"${desc.take(64)}\" ")
                    if (hint.isNotEmpty() && hint != txt) append("h=\"${hint.take(44)}\" ")
                    if (vidShort.isNotEmpty() && (node.isClickable || node.isEditable)) append("id=\"$vidShort\" ")
                }.trim()
                if (label.isNotEmpty() || node.isEditable) {
                    out += "[${flags.ifEmpty { "view" }}] $label @(${rect.centerX()},${rect.centerY()})"
                }
            }
        }
        for (i in 0 until node.childCount) {
            collectStructuredNodes(node.getChild(i), out, depth + 1)
        }
    }

    private fun collectText(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 26) return
        val txt = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        if (!txt.isNullOrEmpty()) out += txt
        if (!desc.isNullOrEmpty() && desc != txt) out += desc
        for (i in 0 until node.childCount) {
            collectText(node.getChild(i), out, depth + 1)
        }
    }

    fun tapByText(target: String): Boolean {
        if (isAutomationAborted()) return false
        val cleanTarget = target.trim()
        if (cleanTarget.isEmpty()) return false
        val isIdQuery = cleanTarget.contains(":id/", ignoreCase = true) || cleanTarget.startsWith("id=")
        val idSuffix = if (isIdQuery) cleanTarget.removePrefix("id=").trim('"') else ""
        val aliases = if (isIdQuery) listOf(cleanTarget) else expandTargetAliases(cleanTarget)

        for (includeSys in listOf(false, true)) {
            val roots = getAllAppWindowRoots(includeSystemUi = includeSys)
            if (roots.isEmpty()) continue
            val scored = mutableListOf<Pair<Int, AccessibilityNodeInfo>>()
            for (root in roots) {
                val pkg = root.packageName?.toString().orEmpty()
                if (pkg.contains("com.diya.android", ignoreCase = true)) continue
                if (isIdQuery) {
                    val idNode = findNodeByViewIdSuffix(root, idSuffix, 0)
                    if (idNode != null) scored += 130 to idNode
                }
                collectScoredTapCandidates(root, aliases, scored, 0)
            }
            val ordered = scored.sortedByDescending { it.first }.map { it.second }.distinct()
            for (node in ordered) {
                if (clickExactNodeOrBounds(node)) return true
            }
        }
        return false
    }

    /**
     * Prefers direct ACTION_CLICK when the matched node itself is clickable; otherwise taps the
     * exact screen center of the node bounds FIRST so multi-button banners (e.g. TikTok's
     * "Continue editing this post? [Save draft] [Edit]") never accidentally trigger the parent row.
     */
    private fun clickExactNodeOrBounds(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty && rect.centerX() > 0 && rect.centerY() > 0 && rect.width() >= 8 && rect.height() >= 8) {
            if (tapAt(rect.centerX().toFloat(), rect.centerY().toFloat())) return true
        }
        return clickSelfOrParentOrBounds(node)
    }

    private fun collectScoredTapCandidates(
        node: AccessibilityNodeInfo?,
        aliases: List<String>,
        out: MutableList<Pair<Int, AccessibilityNodeInfo>>,
        depth: Int,
    ) {
        if (node == null || depth > 30) return
        if (node.isVisibleToUser) {
            val txt = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim().orEmpty() else ""
            val vidShort = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()
            val normTxt = txt.lowercase().replace(Regex("\\s+"), " ").trim()
            val normDesc = desc.lowercase().replace(Regex("\\s+"), " ").trim()
            val normHint = hint.lowercase().replace(Regex("\\s+"), " ").trim()
            val clickBonus = if (node.isClickable) 14 else 0
            val editablePenalty = if (node.isEditable) -25 else 0

            var bestScore = 0
            for ((idx, rawAlias) in aliases.withIndex()) {
                val alias = rawAlias.lowercase().replace(Regex("\\s+"), " ").trim()
                if (alias.isEmpty()) continue
                val primaryBonus = if (idx == 0) 6 else 0
                val aliasTokens = alias.split(" ").filter { it.length >= 2 }
                val score = when {
                    vidShort.equals(alias, ignoreCase = true) -> 105 + clickBonus + primaryBonus
                    normTxt == alias -> 102 + clickBonus + editablePenalty + primaryBonus
                    normDesc == alias -> 100 + clickBonus + editablePenalty + primaryBonus
                    normHint == alias -> 82 + clickBonus + primaryBonus
                    normTxt.contains(alias) -> 66 + clickBonus + editablePenalty + primaryBonus - (normTxt.length - alias.length).coerceAtMost(24)
                    normDesc.contains(alias) -> 62 + clickBonus + editablePenalty + primaryBonus - (normDesc.length - alias.length).coerceAtMost(24)
                    aliasTokens.size >= 2 && normTxt.isNotEmpty() && normTxt.length <= alias.length + 22 && aliasTokens.all { it in normTxt } ->
                        58 + clickBonus + editablePenalty + primaryBonus
                    aliasTokens.size >= 2 && normDesc.isNotEmpty() && normDesc.length <= alias.length + 22 && aliasTokens.all { it in normDesc } ->
                        55 + clickBonus + editablePenalty + primaryBonus
                    normHint.contains(alias) -> 45 + clickBonus + primaryBonus
                    else -> 0
                }
                if (score > bestScore) bestScore = score
            }
            if (bestScore > 0) {
                out += bestScore to node
            }
        }
        for (i in 0 until node.childCount) {
            collectScoredTapCandidates(node.getChild(i), aliases, out, depth + 1)
        }
    }

    private fun findByContentDesc(node: AccessibilityNodeInfo?, target: String, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 26) return null
        val desc = node.contentDescription?.toString().orEmpty()
        if (desc.contains(target, ignoreCase = true)) return node
        for (i in 0 until node.childCount) {
            val found = findByContentDesc(node.getChild(i), target, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun findByHintText(node: AccessibilityNodeInfo?, target: String, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 26) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val hint = node.hintText?.toString().orEmpty()
            if (hint.contains(target, ignoreCase = true)) return node
        }
        for (i in 0 until node.childCount) {
            val found = findByHintText(node.getChild(i), target, depth + 1)
            if (found != null) return found
        }
        return null
    }

    fun typeTextIntoFocused(text: String, fieldHint: String = "", submitEnter: Boolean = false): Boolean {
        val roots = getAllAppWindowRoots()
        if (roots.isEmpty()) return false
        var targetNode: AccessibilityNodeInfo? = null
        for (root in roots) {
            targetNode = if (fieldHint.isNotBlank()) {
                findEditableMatching(root, fieldHint, 0)
                    ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                    ?: findFirstEditable(root, 0)
            } else {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findFirstEditable(root, 0)
            }
            if (targetNode != null) break
        }
        if (targetNode == null) return false

        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val rect = Rect()
        targetNode.getBoundsInScreen(rect)
        if (!targetNode.isFocused && !rect.isEmpty) {
            tapAt(rect.centerX().toFloat(), rect.centerY().toFloat())
        }
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        var ok = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!ok) {
            // Clipboard paste fallback for stubborn Compose/WebView editors (e.g. ChatGPT, Chrome, Claude)
            runCatching {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Diya", text))
                targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                ok = targetNode.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            }
        }
        if (ok && submitEnter && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            targetNode.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }
        return ok
    }

    private fun findEditableMatching(node: AccessibilityNodeInfo?, hint: String, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 26) return null
        if (node.isEditable) {
            val t = node.text?.toString().orEmpty()
            val d = node.contentDescription?.toString().orEmpty()
            val h = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString().orEmpty() else ""
            val v = node.viewIdResourceName.orEmpty()
            if (t.contains(hint, true) || d.contains(hint, true) || h.contains(hint, true) || v.contains(hint, true)) return node
        }
        for (i in 0 until node.childCount) {
            val found = findEditableMatching(node.getChild(i), hint, depth + 1)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
        if (node == null || depth > 20) return null
        if (node.isEditable) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i), depth + 1)
            if (found != null) return found
        }
        return null
    }

    fun scrollForward(): Boolean {
        if (isAutomationAborted()) return false
        val dm = resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val startY = dm.heightPixels * 0.78f
        val endY = dm.heightPixels * 0.25f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()
        if (dispatchGesture(gesture, null, null)) return true

        val root = rootInActiveWindow ?: return false
        val scrollable = findLargestVerticalScrollable(root, dm.heightPixels)
        return scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true
    }

    fun scrollBackward(): Boolean {
        if (isAutomationAborted()) return false
        val dm = resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val startY = dm.heightPixels * 0.28f
        val endY = dm.heightPixels * 0.80f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()
        if (dispatchGesture(gesture, null, null)) return true

        val root = rootInActiveWindow ?: return false
        val scrollable = findLargestVerticalScrollable(root, dm.heightPixels)
        return scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) == true
    }

    suspend fun executeScrollSequence(steps: List<String>): String {
        var done = 0
        for ((idx, dir) in steps.withIndex()) {
            val ok = if (dir.equals("UP", true)) scrollBackward() else scrollForward()
            if (ok) done++
            if (idx < steps.lastIndex) delay(300L)
        }
        return if (done > 0) "Scroll complete ($done/${steps.size})" else "Could not scroll"
    }

    private fun findLargestVerticalScrollable(root: AccessibilityNodeInfo, screenHeight: Int): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestHeight = 0
        fun scan(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 20) return
            if (node.isScrollable) {
                val r = Rect()
                node.getBoundsInScreen(r)
                val isVertical = r.height() >= r.width() && r.height() > (screenHeight / 4)
                if (isVertical && r.height() > bestHeight) {
                    best = node
                    bestHeight = r.height()
                }
            }
            for (i in 0 until node.childCount) scan(node.getChild(i), depth + 1)
        }
        scan(root, 0)
        return best
    }

    suspend fun takeScreenshotBitmap(): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val firstTry = takeScreenshotOnce()
            if (firstTry != null) return firstTry
            delay(480L)
            return takeScreenshotOnce()
        }
        return null
    }

    private suspend fun takeScreenshotOnce(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return withTimeoutOrNull(4_000L) {
            suspendCancellableCoroutine { cont ->
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            val bmp = runCatching {
                                val hw = screenshot.hardwareBuffer
                                val wrapped = Bitmap.wrapHardwareBuffer(hw, screenshot.colorSpace)
                                val copy = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                                wrapped?.recycle()
                                hw.close()
                                copy
                            }.getOrNull()
                            if (cont.isActive) cont.resume(bmp)
                        }

                        override fun onFailure(errorCode: Int) {
                            Log.w(TAG, "takeScreenshot failed code=$errorCode")
                            if (cont.isActive) cont.resume(null)
                        }
                    },
                )
            }
        }
    }

    companion object {
        private const val TAG = "DiyaAccessibility"

        private val UI_SYNONYM_GROUPS: List<List<String>> = listOf(
            listOf("save draft", "save as draft", "draft save", "सेव ड्राफ्ट", "ड्राफ्ट सेव", "ड्राफ्ट में सेव"),
            listOf("drafts", "draft", "ड्राफ्ट्स", "ड्राफ्ट"),
            listOf("post", "publish", "पोस्ट", "पब्लिश"),
            listOf("edit", "modify", "एडिट", "संपादित"),
            listOf("save", "सेव", "सहेजें"),
            listOf("discard", "डिस्कार्ड"),
            listOf("upload", "अपलोड"),
            listOf("share", "शेयर"),
            listOf("send", "सेंड", "भेजें", "भेजो", "भेज"),
            listOf("download", "डाउनलोड"),
            listOf("cancel", "कैंसल", "रद्द"),
            listOf("ok", "okay", "ओके", "ठीक है", "ठीक"),
            listOf("yes", "haan", "हाँ", "हां"),
            listOf("no", "nahi", "नहीं"),
            listOf("allow", "permit", "अलाउ", "अनुमति"),
            listOf("continue", "कंटिन्यू", "जारी रखें"),
            listOf("next", "नेक्स्ट", "आगे"),
            listOf("back", "बैक", "पीछे"),
            listOf("done", "डन", "हो गया"),
            listOf("close", "क्लोज", "बंद"),
            listOf("skip", "स्किप"),
            listOf("follow", "फॉलो"),
            listOf("like", "लाइक"),
            listOf("comment", "कमेंट"),
            listOf("reply", "रिप्लाई", "जवाब"),
            listOf("search", "सर्च", "खोजें"),
            listOf("delete", "remove", "डिलीट", "हटाएं"),
            listOf("retry", "try again", "रीट्राई"),
            listOf("submit", "सबमिट"),
            listOf("confirm", "कन्फर्म"),
            listOf("accept", "एक्सेप्ट"),
            listOf("decline", "reject", "डिक्लाइन", "रिजेक्ट"),
            listOf("answer", "pick up", "आंसर", "उठाएं"),
            listOf("open", "ओपन", "खोलें"),
            listOf("start", "स्टार्ट", "शुरू"),
            listOf("stop", "स्टॉप"),
            listOf("copy", "कॉपी"),
            listOf("paste", "पेस्ट"),
            listOf("settings", "setting", "सेटिंग्स", "सेटिंग"),
            listOf("profile", "प्रोफाइल"),
            listOf("home", "होम"),
            listOf("inbox", "इनबॉक्स"),
            listOf("notifications", "notification", "नोटिफिकेशन"),
            listOf("camera", "कैमरा"),
            listOf("gallery", "photos", "गैलरी", "फोटो"),
            listOf("story", "स्टोरी"),
            listOf("reels", "reel", "रील्स", "रील"),
            listOf("create", "plus", "क्रिएट", "प्लस"),
        )

        /**
         * Expands a spoken button label (Hindi/Devanagari/Hinglish/English) into normalized
         * candidate aliases so "सेव ड्राफ्ट" matches TikTok's "Save draft", "पोस्ट" matches "Post", etc.
         */
        internal fun expandTargetAliases(rawTarget: String): List<String> {
            val clean = rawTarget.trim().replace(Regex("\\s+"), " ")
            if (clean.isEmpty()) return emptyList()
            val norm = clean.lowercase()
            val out = linkedSetOf(clean, norm)
            for (group in UI_SYNONYM_GROUPS) {
                val exactMatch = group.any { it.equals(norm, ignoreCase = true) }
                if (exactMatch) {
                    out.addAll(group)
                }
            }
            if (out.size <= 2) {
                for (group in UI_SYNONYM_GROUPS) {
                    val partial = group.any { norm.contains(it, ignoreCase = true) || (norm.length >= 3 && it.contains(norm, ignoreCase = true)) }
                    if (partial) {
                        out.addAll(group)
                    }
                }
            }
            return out.toList()
        }

        @Volatile
        var instance: DiyaAccessibilityService? = null
            private set

        @Volatile
        var automationAbortFlag: Boolean = false
            private set

        @Volatile
        private var automationStopCooldownUntilMs: Long = 0L

        fun isAutomationAborted(): Boolean =
            automationAbortFlag || System.currentTimeMillis() < automationStopCooldownUntilMs

        fun clearAutomationAbort() {
            automationAbortFlag = false
            automationStopCooldownUntilMs = 0L
        }

        @Volatile
        private var pendingWhatsAppContact: String? = null
        @Volatile
        private var pendingResolvedDisplayName: String? = null
        @Volatile
        private var pendingHasDirectJid: Boolean = false
        @Volatile
        private var pendingIsVoiceNote: Boolean = false
        @Volatile
        private var pendingExpiresAt: Long = 0L

        @Volatile
        private var pendingWhatsAppCallTarget: String? = null
        @Volatile
        private var pendingDialerCallTarget: String? = null
        @Volatile
        private var pendingWhatsAppCallIsVideo: Boolean = false
        @Volatile
        private var pendingCallExpiresAt: Long = 0L
        @Volatile
        private var pendingAutoAnswerExpiresAt: Long = 0L

        @Volatile
        private var pendingEmailRecipient: String? = null
        @Volatile
        private var pendingEmailBody: String? = null
        @Volatile
        private var pendingEmailExpiresAt: Long = 0L

        @Volatile
        private var pendingAppPromptTarget: String? = null
        @Volatile
        private var pendingAppPromptText: String? = null
        @Volatile
        private var pendingAppPromptDownload: Boolean = false
        @Volatile
        private var pendingAppPromptExpiresAt: Long = 0L

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        internal fun isShareConfirmDialogText(screenText: String): Boolean {
            val low = screenText.lowercase()
            val hasPrompt = "share with" in low ||
                "send to " in low && "ok" in low ||
                "send message to" in low ||
                "forward to" in low && "ok" in low ||
                "साझा करें" in low ||
                "भेजना चाहते हैं" in low
            val hasConfirmChoice = "ok" in low || "cancel" in low || "ठीक है" in low || "रद्द" in low
            return hasPrompt && hasConfirmChoice
        }

        internal fun scoreDialCallButton(
            text: String,
            contentDesc: String,
            viewIdShort: String,
            isClickable: Boolean,
            isEditable: Boolean,
            isSelected: Boolean,
            boundsHeight: Int,
            screenHeight: Int,
            centerY: Int,
        ): Int {
            if (isEditable) return 0
            val tLow = text.trim().lowercase()
            val dLow = contentDesc.trim().lowercase()
            val vLow = viewIdShort.trim().lowercase()
            val forbidden = listOf(
                "calls", "call log", "call history", "missed", "recents",
                "voicemail", "favorites", "favourites", "contacts", "keypad",
                "block", "spam", "delete", "edit", "cancel", "decline", "reject",
                "end call", "hang up", "record", "mute", "speaker", "hold",
            )
            if (forbidden.any { tLow == it || dLow == it }) return 0
            if (tLow.contains("call log") || tLow.contains("call history") || dLow.contains("tab")) return 0

            val idExact = setOf(
                "dialpad_floating_action_button", "floating_action_button_call",
                "dial_button", "dialbutton", "btn_call", "call_button", "call_btn",
                "fab_call", "action_call", "single_call", "phone_call", "btn_dial",
                "voip_call_button", "call_action_button",
            )
            var score = when {
                vLow in idExact -> 115
                tLow in setOf("call", "dial", "voice call", "audio call", "कॉल", "कॉल करें", "फ़ोन", "फोन") -> 95
                dLow in setOf("call", "dial", "voice call", "audio call", "place call", "make call", "कॉल", "कॉल करें") -> 95
                dLow.startsWith("call ") && !dLow.contains("history") && !dLow.contains("log") -> 82
                vLow.contains("call") && vLow.contains("btn") -> 78
                else -> 0
            }
            if (score == 0) return 0
            if (isClickable) score += 12
            if (isSelected) score -= 20
            if (screenHeight > 0 && centerY > (screenHeight * 0.90f) && boundsHeight < 110) {
                // Likely bottom navigation tab bar item, not the Call FAB
                score -= 40
            }
            return score.coerceAtLeast(0)
        }

        fun scheduleWhatsAppAutoCall(
            contactLabel: String,
            isVideo: Boolean = false,
        ) {
            clearAutomationAbort()
            pendingWhatsAppCallTarget = contactLabel.trim().ifBlank { "WhatsApp" }
            pendingWhatsAppCallIsVideo = isVideo
            pendingCallExpiresAt = System.currentTimeMillis() + 45_000L
            instance?.triggerAutoCallWatcher()
        }

        fun scheduleDialerAutoCall(
            contactOrDigits: String,
        ) {
            clearAutomationAbort()
            pendingDialerCallTarget = contactOrDigits.trim().ifBlank { "Call" }
            pendingCallExpiresAt = System.currentTimeMillis() + 45_000L
            instance?.triggerAutoCallWatcher()
        }

        fun scheduleIncomingCallAutoAnswer(timeoutMs: Long = 20_000L) {
            clearAutomationAbort()
            pendingAutoAnswerExpiresAt = System.currentTimeMillis() + timeoutMs.coerceIn(4_000L, 45_000L)
            instance?.triggerIncomingAnswerWatcher()
        }

        fun hasActiveWatcher(): Boolean {
            if (isAutomationAborted()) return false
            val now = System.currentTimeMillis()
            return (pendingWhatsAppContact != null && now < pendingExpiresAt) ||
                ((pendingWhatsAppCallTarget != null || pendingDialerCallTarget != null) && now < pendingCallExpiresAt) ||
                (now < pendingAutoAnswerExpiresAt) ||
                (pendingEmailRecipient != null && now < pendingEmailExpiresAt) ||
                (pendingAppPromptText != null && now < pendingAppPromptExpiresAt)
        }

        internal fun scoreSendButton(
            text: String,
            contentDesc: String,
            viewIdShort: String,
            isClickable: Boolean,
            isEditable: Boolean,
            isEnabled: Boolean,
            centerX: Int,
            centerY: Int,
            screenWidth: Int,
            screenHeight: Int,
        ): Int {
            if (isEditable || !isEnabled) return 0
            val tLow = text.trim().lowercase()
            val dLow = contentDesc.trim().lowercase()
            val vLow = viewIdShort.trim().lowercase()
            val forbidden = listOf("cancel", "delete", "trash", "discard", "close", "back", "voice", "mic", "dictate", "attach", "camera", "gallery", "stop")
            if (forbidden.any { tLow == it || dLow == it || dLow.contains("stop generating") || dLow.contains("voice mode") }) return 0

            var score = when {
                vLow in setOf("send", "send_button", "btn_send", "send_btn", "send_message", "submit", "prompt_send", "compose_send") -> 110
                dLow in setOf("send", "send message", "send prompt", "send email", "submit", "भेजें", "सेंड") -> 100
                tLow in setOf("send", "submit", "भेजें", "सेंड") -> 95
                dLow.startsWith("send ") && !dLow.contains("later") -> 82
                vLow.contains("send") && !vLow.contains("later") -> 76
                else -> 0
            }
            if (score == 0) return 0
            if (isClickable) score += 12
            if (screenWidth > 0 && centerX > (screenWidth * 0.55f)) score += 6
            if (screenHeight > 0 && centerY > (screenHeight * 0.50f)) score += 4
            return score
        }

        internal fun scoreDownloadButton(
            text: String,
            contentDesc: String,
            viewIdShort: String,
            isClickable: Boolean,
            isEditable: Boolean,
            isEnabled: Boolean,
        ): Int {
            if (isEditable || !isEnabled) return 0
            val tLow = text.trim().lowercase()
            val dLow = contentDesc.trim().lowercase()
            val vLow = viewIdShort.trim().lowercase()
            val forbidden = listOf("cancel", "delete", "remove", "share", "copy")
            if (forbidden.any { tLow == it || dLow == it }) return 0
            var score = when {
                vLow in setOf("download", "btn_download", "download_button", "save_button", "btn_save") -> 105
                tLow in setOf("download", "save image", "save", "डाउनलोड", "सेव करें") -> 95
                dLow in setOf("download", "download image", "save image", "save", "डाउनलोड", "सेव करें") -> 95
                tLow.contains("download") || dLow.contains("download") -> 82
                else -> 0
            }
            if (score == 0) return 0
            if (isClickable) score += 12
            return score
        }

        fun scheduleEmailAutoSend(recipient: String, body: String) {
            clearAutomationAbort()
            pendingEmailRecipient = recipient.trim()
            pendingEmailBody = body.trim()
            pendingEmailExpiresAt = System.currentTimeMillis() + 60_000L
            instance?.triggerEmailAutoSendWatcher()
        }

        fun scheduleAppPromptAutoSend(
            targetApp: String,
            promptText: String,
            shouldDownload: Boolean = false,
        ) {
            clearAutomationAbort()
            pendingAppPromptTarget = targetApp.trim()
            pendingAppPromptText = promptText.trim()
            pendingAppPromptDownload = shouldDownload
            pendingAppPromptExpiresAt = System.currentTimeMillis() + 75_000L
            instance?.triggerAppPromptWatcher()
        }

        fun cancelPendingAutomationWatchers() {
            automationAbortFlag = true
            automationStopCooldownUntilMs = System.currentTimeMillis() + 2_000L
            pendingWhatsAppCallTarget = null
            pendingDialerCallTarget = null
            pendingCallExpiresAt = 0L
            pendingWhatsAppContact = null
            pendingExpiresAt = 0L
            pendingAutoAnswerExpiresAt = 0L
            pendingEmailRecipient = null
            pendingEmailBody = null
            pendingEmailExpiresAt = 0L
            pendingAppPromptTarget = null
            pendingAppPromptText = null
            pendingAppPromptExpiresAt = 0L
            instance?.cancelAllAutomationJobs()
            DiyaGlowOverlayManager.setPinnedTask(false)
            DiyaGlowOverlayManager.hide(force = true)
        }

        fun cancelAllAndGoBack(): Boolean {
            cancelPendingAutomationWatchers()
            return instance?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false
        }

        fun scheduleWhatsAppAutoSend(
            contactQuery: String,
            resolvedDisplayName: String = contactQuery,
            hasDirectJid: Boolean = false,
            isVoiceNote: Boolean,
        ) {
            clearAutomationAbort()
            pendingWhatsAppContact = contactQuery.trim()
            pendingResolvedDisplayName = resolvedDisplayName.trim()
            pendingHasDirectJid = hasDirectJid
            pendingIsVoiceNote = isVoiceNote
            pendingExpiresAt = System.currentTimeMillis() + 60_000L
            instance?.triggerAutoSendWatcher()
        }

        fun saveBitmapToGallery(context: Context, bitmap: Bitmap, prefix: String = "Diya"): String? {
            return runCatching {
                val fileName = "${prefix}_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Diya")
                    }
                    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: return null
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                } else {
                    val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Diya").apply { mkdirs() }
                    val file = File(dir, fileName)
                    FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 95, out) }
                }
                // Also save cache copy for quick chat preview
                val cacheDir = File(context.cacheDir, "diya_images").apply { mkdirs() }
                val cacheFile = File(cacheDir, fileName)
                FileOutputStream(cacheFile).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 92, out) }
                cacheFile.absolutePath
            }.getOrNull()
        }

        suspend fun takeScreenshotAndSave(context: Context): Pair<Bitmap?, String> {
            val service = instance
                ?: return null to "Enable Diya Accessibility Service in Settings to take screenshots."
            val bmp = service.takeScreenshotBitmap()
            if (bmp != null) {
                val savedPath = saveBitmapToGallery(context, bmp, "Diya_Screenshot")
                return bmp to if (savedPath != null) "Screenshot saved to Pictures/Diya in Gallery!" else "Screenshot captured!"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val ok = service.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                if (ok) return null to "System screenshot captured!"
            }
            return null to "Could not capture screenshot — check Accessibility permission."
        }

        suspend fun runMacroSteps(
            stepsJson: String,
            paramValue: String,
            openAppByName: (String) -> Boolean,
        ): String {
            val service = instance
            val arr = runCatching { JSONArray(stepsJson) }.getOrNull()
                ?: return "Invalid macro steps JSON."
            var executed = 0
            val logs = mutableListOf<String>()
            var lastReadText = ""

            for (i in 0 until arr.length()) {
                val step = arr.optJSONObject(i) ?: continue
                val tool = step.optString("tool")
                val args = step.optJSONObject("args")
                val optional = args?.optBoolean("_optional", false) == true

                when (tool) {
                    "open_app_by_name" -> {
                        val appName = args?.optString("name").orEmpty()
                        val ok = openAppByName(appName)
                        logs += if (ok) "Opened $appName" else "App $appName not installed"
                        if (!ok && !optional) break
                        executed++
                    }
                    "wait" -> {
                        val secs = (args?.optInt("seconds", 1) ?: 1).coerceIn(1, 30)
                        delay(secs * 1000L)
                        executed++
                    }
                    "tap_text" -> {
                        val target = args?.optString("text").orEmpty()
                        val altText = args?.optString("alt_text").orEmpty()
                        if (service == null) {
                            logs += "Enable Diya Accessibility Service to tap \"$target\""
                            if (!optional) break
                        } else {
                            var ok = false
                            val maxRetries = if (optional) 2 else 6
                            for (attempt in 0 until maxRetries) {
                                ok = service.tapByText(target) || (altText.isNotBlank() && service.tapByText(altText))
                                if (ok) break
                                delay(700L)
                            }
                            logs += if (ok) "Tapped \"$target\"" else if (optional) "Skipped \"$target\"" else "Could not find \"$target\""
                            if (!ok && !optional) break
                            executed++
                        }
                    }
                    "tap_xy" -> {
                        val x = args?.optDouble("x", 0.0)?.toFloat() ?: 0f
                        val y = args?.optDouble("y", 0.0)?.toFloat() ?: 0f
                        if (service != null && x > 0f && y > 0f) {
                            service.tapAt(x, y)
                            executed++
                        }
                    }
                    "type_text" -> {
                        val rawText = args?.optString("text").orEmpty()
                        val resolved = rawText
                            .replace("{image_prompt}", paramValue)
                            .replace("{video_prompt}", paramValue)
                            .replace("{sawaal}", paramValue)
                            .replace("{prompt}", paramValue)
                        val hint = args?.optString("hint").orEmpty()
                        if (service == null) {
                            logs += "Enable Diya Accessibility Service to type text"
                            if (!optional) break
                        } else {
                            var ok = false
                            for (attempt in 0 until 5) {
                                ok = service.typeTextIntoFocused(resolved, hint)
                                if (ok) break
                                delay(650L)
                            }
                            logs += if (ok) "Typed prompt" else "No input field focused"
                            if (!ok && !optional) break
                            executed++
                        }
                    }
                    "wait_for_screen_text" -> {
                        val target = args?.optString("text").orEmpty()
                        val mode = args?.optString("mode", "appear") ?: "appear"
                        val timeoutSecs = (args?.optInt("timeout_seconds", 45) ?: 45).coerceIn(5, 180)
                        if (service != null) {
                            val deadline = System.currentTimeMillis() + timeoutSecs * 1000L
                            while (System.currentTimeMillis() < deadline) {
                                val screen = service.readScreenText()
                                val present = screen.contains(target, ignoreCase = true)
                                if ((mode == "appear" && present) || (mode == "disappear" && !present)) {
                                    break
                                }
                                delay(1500L)
                            }
                        }
                        executed++
                    }
                    "read_screen_text" -> {
                        lastReadText = service?.readScreenText() ?: "Accessibility Service not enabled."
                        logs += lastReadText.take(600)
                        executed++
                    }
                    "scroll_down" -> {
                        service?.scrollForward()
                        executed++
                    }
                    "scroll_up" -> {
                        service?.scrollBackward()
                        executed++
                    }
                    "go_back" -> {
                        service?.performGlobalAction(GLOBAL_ACTION_BACK)
                        executed++
                    }
                    "go_home" -> {
                        service?.performGlobalAction(GLOBAL_ACTION_HOME)
                        executed++
                    }
                }
            }
            if (lastReadText.isNotBlank()) return lastReadText
            return if (logs.isEmpty()) "Executed $executed steps." else logs.joinToString(" • ")
        }
    }
}
