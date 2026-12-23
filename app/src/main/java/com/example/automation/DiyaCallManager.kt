package com.example.automation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CallPhase { IDLE, RINGING, OFFHOOK }

data class CallSnapshot(
    val phase: CallPhase = CallPhase.IDLE,
    val number: String = "",
    val displayName: String = "",
    val isSpeakerOn: Boolean = false,
    val isMuted: Boolean = false,
    val autoAnswered: Boolean = false,
    val isVoip: Boolean = false,
    val updatedAtMs: Long = 0L,
)

data class IncomingCallEvent(
    val number: String,
    val displayName: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Tracks cellular call state and exposes real call controls (answer, reject/end, speakerphone, mute)
 * using Android TelecomManager / AudioManager with AccessibilityService fallback for WhatsApp VoIP
 * or OEM call screens.
 */
object DiyaCallManager {
    private const val TAG = "DiyaCallManager"

    private val _callState = MutableStateFlow(CallSnapshot())
    val callState: StateFlow<CallSnapshot> = _callState.asStateFlow()

    private val _incomingCallEvents = MutableSharedFlow<IncomingCallEvent>(extraBufferCapacity = 8)
    val incomingCallEvents: SharedFlow<IncomingCallEvent> = _incomingCallEvents.asSharedFlow()

    @Volatile
    private var lastAnnouncedAtMs: Long = 0L

    fun onPhoneStateChanged(context: Context, stateExtra: String?, incomingNumber: String?) {
        val appCtx = context.applicationContext
        val previous = _callState.value
        val newPhase = when (stateExtra) {
            TelephonyManager.EXTRA_STATE_RINGING -> CallPhase.RINGING
            TelephonyManager.EXTRA_STATE_OFFHOOK -> CallPhase.OFFHOOK
            TelephonyManager.EXTRA_STATE_IDLE -> CallPhase.IDLE
            else -> return
        }
        val cleanNumber = incomingNumber?.trim().orEmpty().ifBlank {
            if (newPhase == CallPhase.IDLE) "" else previous.number
        }
        val resolvedName = if (cleanNumber.isNotBlank()) {
            resolveCallerName(appCtx, cleanNumber).ifBlank { cleanNumber }
        } else if (newPhase != CallPhase.IDLE) {
            previous.displayName.ifBlank { "Unknown caller" }
        } else {
            ""
        }

        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val speakerNow = if (newPhase == CallPhase.IDLE) false else isSpeakerCurrentlyOn(am)
        val mutedNow = if (newPhase == CallPhase.IDLE) false else (runCatching { am?.isMicrophoneMute }.getOrNull() ?: false)

        _callState.value = CallSnapshot(
            phase = newPhase,
            number = cleanNumber,
            displayName = resolvedName,
            isSpeakerOn = speakerNow,
            isMuted = mutedNow,
            autoAnswered = if (newPhase == CallPhase.IDLE) false else previous.autoAnswered,
            isVoip = false,
            updatedAtMs = System.currentTimeMillis(),
        )

        if (newPhase == CallPhase.RINGING) {
            val now = System.currentTimeMillis()
            // Avoid duplicate ring broadcasts fired twice on some OEMs (one without number, one with number)
            if (previous.phase != CallPhase.RINGING || (now - lastAnnouncedAtMs > 1_200L && resolvedName != previous.displayName)) {
                lastAnnouncedAtMs = now
                _incomingCallEvents.tryEmit(
                    IncomingCallEvent(
                        number = cleanNumber,
                        displayName = resolvedName,
                        timestampMs = now,
                    ),
                )
            }
        }
    }

    fun onIncomingVoipCall(callerName: String, sourcePackage: String) {
        val cleanName = callerName.trim().ifBlank { "Unknown caller" }
        val now = System.currentTimeMillis()
        val prev = _callState.value
        if (prev.phase == CallPhase.RINGING && now - lastAnnouncedAtMs < 2_500L && prev.displayName.equals(cleanName, true)) {
            return
        }
        lastAnnouncedAtMs = now
        val appHint = when (sourcePackage) {
            "com.whatsapp.w4b" -> "WhatsApp Business"
            "com.whatsapp" -> "WhatsApp"
            "org.telegram.messenger" -> "Telegram"
            else -> if ("imo" in sourcePackage.lowercase()) "IMO" else ""
        }
        val label = if (appHint.isNotBlank()) "$cleanName ($appHint)" else cleanName
        _callState.value = CallSnapshot(
            phase = CallPhase.RINGING,
            number = "",
            displayName = label,
            isVoip = true,
            updatedAtMs = now,
        )
        _incomingCallEvents.tryEmit(
            IncomingCallEvent(
                number = "",
                displayName = label,
                timestampMs = now,
            ),
        )
    }

    fun onVoipCallConnected(sourcePackage: String = "") {
        val prev = _callState.value
        if (prev.phase == CallPhase.RINGING || (prev.isVoip && prev.phase == CallPhase.OFFHOOK)) {
            _callState.value = prev.copy(
                phase = CallPhase.OFFHOOK,
                isVoip = true,
                updatedAtMs = System.currentTimeMillis(),
            )
        }
    }

    fun onVoipCallEnded() {
        val prev = _callState.value
        if (prev.isVoip && prev.phase != CallPhase.IDLE) {
            clearCallState()
        }
    }

    fun clearCallState() {
        _callState.value = CallSnapshot()
    }

    fun markAutoAnswered() {
        _callState.value = _callState.value.copy(autoAnswered = true, updatedAtMs = System.currentTimeMillis())
    }

    fun resolveCallerName(context: Context, number: String): String {
        val clean = number.trim()
        if (clean.isEmpty()) return ""
        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContacts) return ""

        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(clean))
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0)?.trim().orEmpty() else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    fun hasAnswerPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ANSWER_PHONE_CALLS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun hasCallPhonePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    fun hasReadContactsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasReadPhoneStatePermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    @Suppress("DEPRECATION")
    fun answerCall(context: Context, turnOnSpeaker: Boolean = false): String {
        val appCtx = context.applicationContext
        var answered = false

        // 1) Instant VoIP / Heads-up notification ANSWER action (works for WhatsApp Business, WhatsApp, Telegram & Phone!)
        answered = DiyaNotificationListener.answerIncomingCallNotification(appCtx)

        // 2) Cellular TelecomManager answer
        if (!answered && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasAnswerPermission(appCtx)) {
            answered = runCatching {
                val tm = appCtx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return@runCatching false
                tm.acceptRingingCall()
                true
            }.onFailure {
                Log.w(TAG, "TelecomManager.acceptRingingCall failed: ${it.localizedMessage}")
            }.getOrDefault(false)
        }

        // 3) Accessibility screen + notification shade scan (now includes com.android.systemui!)
        if (!answered && DiyaAccessibilityService.instance != null) {
            answered = DiyaAccessibilityService.instance?.answerIncomingCallOnScreen() == true
            if (!answered) {
                DiyaAccessibilityService.scheduleIncomingCallAutoAnswer(timeoutMs = 12_000L)
                return "Screen monitor active — trying to answer the incoming call."
            }
        }

        if (answered) {
            val label = _callState.value.displayName.ifBlank { "incoming call" }
            if (turnOnSpeaker) {
                setSpeakerphone(appCtx, true)
            }
            if (_callState.value.phase == CallPhase.RINGING) {
                _callState.value = _callState.value.copy(
                    phase = CallPhase.OFFHOOK,
                    isSpeakerOn = turnOnSpeaker || _callState.value.isSpeakerOn,
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
            return if (turnOnSpeaker) {
                "Answered call from $label and turned speaker ON!"
            } else {
                "Answered call from $label!"
            }
        }

        return if (!hasAnswerPermission(appCtx)) {
            "Allow 'Answer / End Call' or Accessibility permission in Settings to answer calls."
        } else {
            "No incoming call is ringing right now (enable Accessibility for WhatsApp calls)."
        }
    }

    fun wasLastAnswerSuccessful(resultMessage: String): Boolean =
        resultMessage.contains("utha liya", ignoreCase = true) ||
            resultMessage.contains("koshish jaari", ignoreCase = true) ||
            resultMessage.contains("answered call", ignoreCase = true) ||
            resultMessage.contains("trying to answer", ignoreCase = true)

    @Suppress("DEPRECATION")
    fun endOrRejectCall(context: Context): String {
        val appCtx = context.applicationContext
        val snapBefore = _callState.value
        var ended = false

        // 1) Instant notification DECLINE / END action (WhatsApp Business / WhatsApp / IMO / Telegram)
        ended = DiyaNotificationListener.declineIncomingCallNotification(appCtx)

        // 2) Cellular TelecomManager end call
        if (!ended && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasAnswerPermission(appCtx)) {
            ended = runCatching {
                val tm = appCtx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return@runCatching false
                tm.endCall()
            }.onFailure {
                Log.w(TAG, "TelecomManager.endCall failed: ${it.localizedMessage}")
            }.getOrDefault(false)
        }

        // 3) Accessibility fallback (scans app + com.android.systemui notification shade)
        if (!ended && DiyaAccessibilityService.instance?.endOrRejectCallOnScreen() == true) {
            ended = true
        }

        val cellularStillActive = isCellularCallActuallyActive(appCtx)
        if (ended || snapBefore.isVoip || !cellularStillActive) {
            clearCallState()
            return if (ended || snapBefore.phase != CallPhase.IDLE) {
                "Call ended!"
            } else {
                "No active call right now."
            }
        }

        return if (!hasAnswerPermission(appCtx)) {
            "Allow 'Answer / End Call' permission in Settings to end calls."
        } else {
            clearCallState()
            "Could not end the call — call bar cleared."
        }
    }

    fun syncWithSystemState(context: Context) {
        val snap = _callState.value
        if (snap.phase == CallPhase.IDLE) return
        val appCtx = context.applicationContext
        val now = System.currentTimeMillis()
        val elapsedMs = now - snap.updatedAtMs
        if (elapsedMs < 1_100L) return

        if (!snap.isVoip) {
            if (!isCellularCallActuallyActive(appCtx) &&
                (!hasReadPhoneStatePermission(appCtx) && elapsedMs > 45_000L || hasReadPhoneStatePermission(appCtx))
            ) {
                clearCallState()
            }
            return
        }

        val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val audioInComm = runCatching {
            val mode = am?.mode ?: AudioManager.MODE_NORMAL
            mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_IN_CALL
        }.getOrDefault(false)
        val notifConnected = DiyaNotificationListener.isConnected.value
        val hasRinging = notifConnected && DiyaNotificationListener.hasRingingCallNotification()
        val hasOngoing = notifConnected && DiyaNotificationListener.hasOngoingCallNotification()

        if (snap.phase == CallPhase.RINGING) {
            if (notifConnected && !hasRinging) {
                if (hasOngoing || audioInComm) {
                    _callState.value = snap.copy(phase = CallPhase.OFFHOOK, updatedAtMs = now)
                } else {
                    clearCallState()
                }
            } else if (elapsedMs > 65_000L) {
                clearCallState()
            }
        } else if (snap.phase == CallPhase.OFFHOOK) {
            val noActiveVoipSignals = if (notifConnected) {
                !hasOngoing && !hasRinging && !audioInComm
            } else {
                !audioInComm && elapsedMs > 4_000L
            }
            if (noActiveVoipSignals || elapsedMs > 4 * 3600_000L) {
                clearCallState()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun isCellularCallActuallyActive(context: Context): Boolean {
        if (!hasReadPhoneStatePermission(context)) return false
        val telecomInCall = runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            tm?.isInCall == true
        }.getOrDefault(false)
        if (telecomInCall) return true
        val phoneState = runCatching {
            val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            telephony?.callState ?: TelephonyManager.CALL_STATE_IDLE
        }.getOrDefault(TelephonyManager.CALL_STATE_IDLE)
        return phoneState != TelephonyManager.CALL_STATE_IDLE
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphone(context: Context, enabled: Boolean): String {
        val appCtx = context.applicationContext
        return runCatching {
            val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    val speaker = am.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) am.setCommunicationDevice(speaker)
                } else {
                    am.clearCommunicationDevice()
                }
            }
            am.isSpeakerphoneOn = enabled
            _callState.value = _callState.value.copy(isSpeakerOn = enabled, updatedAtMs = System.currentTimeMillis())
            if (enabled) "Speakerphone ON!" else "Speakerphone OFF!"
        }.getOrElse {
            "Could not toggle speakerphone."
        }
    }

    fun setCallMute(context: Context, muted: Boolean): String {
        val appCtx = context.applicationContext
        return runCatching {
            val am = appCtx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.isMicrophoneMute = muted
            _callState.value = _callState.value.copy(isMuted = muted, updatedAtMs = System.currentTimeMillis())
            if (muted) "Call mic muted!" else "Call mic unmuted!"
        }.getOrElse {
            "Could not toggle mic mute."
        }
    }

    @Suppress("DEPRECATION")
    private fun isSpeakerCurrentlyOn(am: AudioManager?): Boolean {
        if (am == null) return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || am.isSpeakerphoneOn
            } else {
                am.isSpeakerphoneOn
            }
        }.getOrDefault(false)
    }
}
