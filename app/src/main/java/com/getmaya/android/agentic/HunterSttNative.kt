package com.getmaya.android.agentic

import android.util.Log

object HunterSttNative {
    private const val TAG = "HunterSttNative"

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
                // Continue; linker may resolve via app lib path
            }
            System.loadLibrary("hunterstt_jni")
            available = true
            loadDetail = "Loaded libhunterstt_jni.so"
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
    external fun nativeHasLogprobs(handle: Long): Boolean
    external fun nativeLastConfidence(handle: Long): Float
    external fun nativeRun(handle: Long, audio: FloatArray, sampleRate: Int): IntArray
    external fun nativeRunLogprobs(handle: Long, audio: FloatArray): FloatArray
}
