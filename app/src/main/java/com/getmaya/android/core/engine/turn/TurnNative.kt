package com.getmaya.android.core.engine.turn

import android.util.Log

object TurnNative {
    private const val TAG = "TurnNative"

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
            try {
                System.loadLibrary("onnxruntime")
            } catch (_: UnsatisfiedLinkError) {
                // Ignore
            }
            System.loadLibrary("turndetector_jni")
            available = true
            loadDetail = "Loaded libturndetector_jni.so"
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

    external fun nativeOpen(modelPath: String, threads: Int): Long
    external fun nativeClose(handle: Long)
    external fun nativeScore(handle: Long, tokens: LongArray): Float
}
