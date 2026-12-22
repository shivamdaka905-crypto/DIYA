package com.example.voice

import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.util.Log
import com.example.MainActivity
import com.example.data.LocalServerPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Android System Default Digital Assistant service.
 * Lets the user set Diya as the main assistant (replacing Gemini/Google on Power Button & corner swipe)
 * and wake/launch directly even when the phone is locked or screen is off.
 */
class DiyaVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        Log.i(TAG, "DiyaVoiceInteractionService ready as system assistant")
        val appCtx = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val cfg = runCatching { LocalServerPreferences(appCtx).configFlow.firstOrNull() }.getOrNull()
            if (cfg?.wakeWordEnabled == true) {
                DiyaForegroundService.start(appCtx)
            }
        }
    }

    private companion object {
        const val TAG = "DiyaAssistantSvc"
    }
}

class DiyaVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return DiyaVoiceInteractionSession(this)
    }
}

class DiyaVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreateContentView(): android.view.View {
        val root = android.widget.FrameLayout(context).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
        val pill = android.widget.TextView(context).apply {
            text = "✦  Diya sun rahi hai…"
            setTextColor(android.graphics.Color.parseColor("#F5D07A"))
            textSize = 15f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(56, 32, 56, 32)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(android.graphics.Color.parseColor("#E6141418"))
                setStroke(3, android.graphics.Color.parseColor("#D4AF37"))
            }
        }
        val lp = android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT,
            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL,
        ).apply {
            bottomMargin = 140
        }
        root.addView(pill, lp)
        return root
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        DiyaAssistantHelper.wakeScreenBriefly(context, 10_000L)
        com.example.automation.DiyaGlowOverlayManager.showFromService(
            context = context,
            mode = com.example.automation.DiyaGlowMode.LISTENING,
            statusText = "Diya sun rahi hai...",
            autoHideMs = 0L,
        )
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            putExtra(DiyaAssistantHelper.EXTRA_ASSIST_TRIGGER, true)
        }
        // Keep the session briefly alive so Android 10-16 Background Activity Launch exemption stays active
        val started = runCatching {
            startVoiceActivity(launchIntent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(launchIntent)
                true
            }.getOrDefault(false)
        }
        if (!started) {
            runCatching {
                launchIntent.action = Intent.ACTION_MAIN
                context.startActivity(launchIntent)
            }
        }
        mainHandler.postDelayed({
            runCatching { hide() }
            runCatching { finish() }
        }, 420L)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

/**
 * Minimal RecognitionService declaration so OEM Default Assistant pickers (ColorOS, MIUI, OneUI, Pixel)
 * validate Diya cleanly as a full VoiceInteractionService provider.
 */
class DiyaRecognitionService : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        // Voice capture runs via the system Google/OEM Cloud RecognitionService; never hang callers silently.
        runCatching { listener?.error(android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY) }
    }

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) = Unit
}

fun resolveSystemRecognitionServiceComponent(context: Context): android.content.ComponentName? {
    return runCatching {
        val pm = context.packageManager
        val services = pm.queryIntentServices(Intent("android.speech.RecognitionService"), 0)
            .filter { it.serviceInfo != null && it.serviceInfo.packageName != context.packageName }
        if (services.isEmpty()) return@runCatching null
        val preferredOrder = listOf(
            "com.google.android.googlequicksearchbox",
            "com.google.android.as",
            "com.google.android.tts",
        )
        val picked = preferredOrder.firstNotNullOfOrNull { pkg ->
            services.firstOrNull { it.serviceInfo.packageName == pkg }
        } ?: services.first()
        android.content.ComponentName(picked.serviceInfo.packageName, picked.serviceInfo.name)
    }.getOrNull()
}

object DiyaAssistantHelper {
    const val EXTRA_ASSIST_TRIGGER = "diya_assist_trigger"
    const val EXTRA_AUTO_WEB_PROMPT = "diya_auto_web_prompt"
    const val EXTRA_AUTO_WEB_STACK = "diya_auto_web_stack"

    fun isDiyaDefaultAssistant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = runCatching { context.getSystemService(RoleManager::class.java) }.getOrNull()
            if (rm != null && rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)) return true
        }
        val pkg = context.packageName
        val assistSetting = runCatching {
            Settings.Secure.getString(context.contentResolver, "assistant")
        }.getOrNull().orEmpty()
        val voiceSetting = runCatching {
            Settings.Secure.getString(context.contentResolver, "voice_interaction_service")
        }.getOrNull().orEmpty()
        return pkg in assistSetting || pkg in voiceSetting
    }

    fun buildDefaultAssistantPickerIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = runCatching { context.getSystemService(RoleManager::class.java) }.getOrNull()
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT) && !rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
                return rm.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
            }
        }
        return Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
    }

    fun openAssistantSystemSettings(context: Context) {
        val intents = listOf(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (i in intents) {
            val ok = runCatching {
                context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (ok) return
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            pm.isIgnoringBatteryOptimizations(context.packageName)
        } else {
            true
        }
    }

    @SuppressLint("BatteryLife")
    fun openBatteryOptimizationSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val ok = runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    },
                )
                true
            }.getOrDefault(false)
            if (ok) return
        }
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    @Suppress("DEPRECATION")
    fun wakeScreenBriefly(context: Context, timeoutMs: Long = 4_500L) {
        runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isInteractive) {
                val wl = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "Diya::ScreenWake",
                )
                wl.setReferenceCounted(false)
                wl.acquire(timeoutMs)
            }
        }
    }

    fun isDeviceLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return km.isKeyguardLocked
    }

    fun requestKeyguardDismissIfAvailable(activity: Activity?, onUnlocked: () -> Unit = {}) {
        if (activity == null) return
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!km.isKeyguardLocked) {
            onUnlocked()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                activity,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        onUnlocked()
                    }
                },
            )
        }
    }
}
