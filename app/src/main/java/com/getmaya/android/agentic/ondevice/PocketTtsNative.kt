package com.getmaya.android.agentic.ondevice

import android.util.Log
import java.nio.ByteBuffer

interface PcmSink {
    fun onPcm(pcm: ByteArray, length: Int): Boolean
}

object PocketTtsNative {
    private const val TAG = "PocketTtsNative"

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
                // Ignore if already loaded or resolved dynamically
            }
            System.loadLibrary("pockettts_jni")
            available = true
            loadDetail = "Loaded libpockettts_jni.so"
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

    external fun nativeNew(threads: Int): Long
    external fun nativeClose(handle: Long)
    external fun nativeConfigure(
        handle: Long,
        speed: Float,
        temperature: Float,
        steps: Int,
        paramA: Int,
        paramB: Int,
        paramC: Int,
        flagA: Boolean,
        flagB: Boolean,
        paramD: Int,
    ): Int
    external fun nativeCut(handle: Long)
    external fun nativeGraphFromFile(handle: Long, index: Int, path: String): Int
    external fun nativeGraphFromStage(handle: Long, index: Int): Int
    external fun nativeInfo(handle: Long): String
    external fun nativeLastError(handle: Long): String
    external fun nativeLiveEngines(): Int
    external fun nativePrime(handle: Long): Int
    external fun nativePurge(): Int
    external fun nativeReady(handle: Long): Int
    external fun nativeRssKb(flag: Boolean): Long
    external fun nativeSetVoice(handle: Long, voice: String): Int
    external fun nativeSpeak(handle: Long, tokens: ByteArray, sink: PcmSink): Int
    external fun nativeStage(handle: Long, size: Long): ByteBuffer
    external fun nativeTokenizerFromFile(handle: Long, path: String): Int
    external fun nativeTokenizerFromStage(handle: Long): Int
    external fun nativeUnstage(handle: Long)
    external fun nativeVoiceFromFile(handle: Long, name: String, path: String): Int
    external fun nativeVoiceFromStage(handle: Long, name: String): Int
}
