package com.example.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log

/**
 * Listens for Android cellular phone state transitions (RINGING / OFFHOOK / IDLE)
 * and forwards them to [DiyaCallManager].
 */
class DiyaCallStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        @Suppress("DEPRECATION")
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        Log.d("DiyaCallStateReceiver", "Phone state=$state hasNumber=${!number.isNullOrBlank()}")
        DiyaCallManager.onPhoneStateChanged(context, state, number)
    }
}
