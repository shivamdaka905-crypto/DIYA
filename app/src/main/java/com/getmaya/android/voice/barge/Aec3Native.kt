package com.getmaya.android.voice.barge

import android.util.Log

object Aec3Native {
    private const val TAG = "Aec3Native"

    @Volatile
    var available: Boolean = false
        private set

    @Volatile
    var loadDetail: String = "Not initialized"
        private set

    init {
        load()
    }

    @Synchronized
    fun load(): String {
        if (available) return loadDetail
        return try {
            System.loadLibrary("maya_aec3")
            available = true
            loadDetail = "Loaded libmaya_aec3.so"
            loadDetail
        } catch (e: UnsatisfiedLinkError) {
            available = false
            loadDetail = "Fallback active (${e.message ?: "ABI unavailable"})"
            Log.w(TAG, loadDetail)
            loadDetail
        } catch (t: Throwable) {
            available = false
            loadDetail = "Fallback active (${t.message ?: "Load failed"})"
            Log.w(TAG, loadDetail)
            loadDetail
        }
    }

    fun safeCreate(sampleRate: Int): Long {
        if (!available) return 0L
        return try {
            nativeCreate(sampleRate)
        } catch (t: Throwable) {
            Log.w(TAG, "Aec3 nativeCreate failed", t)
            0L
        }
    }

    external fun nativeCreate(sampleRate: Int): Long
    external fun nativeDestroy(handle: Long)
    external fun nativeMetrics(handle: Long, outMetrics: FloatArray): Int
    external fun nativeProcessCapture(handle: Long, nearEnd: ShortArray, out: ShortArray): Int
    external fun nativeProcessRender(handle: Long, farEnd: ShortArray): Int
    external fun nativeSetStreamDelayMs(handle: Long, delayMs: Int): Int
}
