package com.example.automation

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class DiyaScreenRecordService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var outputFilePath: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRecordingAndSelf()
            return START_NOT_STICKY
        }

        ensureChannel(this)
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, DiyaScreenRecordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val openIntent = PendingIntent.getActivity(
            this,
            3,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(this, CHANNEL_REC_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Diya Screen Recording Active")
            .setContentText("Screen record ho rahi hai — band karne ke liye tap karein")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop Recording", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_REC_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
            )
        } else {
            startForeground(NOTIF_REC_ID, notif)
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_DATA_INTENT, Intent::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_DATA_INTENT)
        }

        if (resultCode != Activity.RESULT_OK || dataIntent == null) {
            Log.w(TAG, "Missing MediaProjection permission result")
            stopSelf()
            return START_NOT_STICKY
        }

        startRecording(resultCode, dataIntent)
        return START_NOT_STICKY
    }

    private fun startRecording(resultCode: Int, dataIntent: Intent) {
        try {
            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mpm.getMediaProjection(resultCode, dataIntent)
            if (projection == null) {
                stopSelf()
                return
            }
            mediaProjection = projection
            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopRecordingAndSelf()
                }
            }, null)

            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            // Scale down cleanly to max 720p portrait/landscape even dimensions for universal MediaCodec support
            val scale = minOf(1f, 720f / minOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(1))
            val width = ((metrics.widthPixels * scale).toInt() / 2 * 2).coerceAtLeast(360)
            val height = ((metrics.heightPixels * scale).toInt() / 2 * 2).coerceAtLeast(640)
            val dpi = metrics.densityDpi

            @Suppress("DEPRECATION")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                MediaRecorder()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "Diya_Rec_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Diya")
                }
                val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                outputUri = uri
                if (uri != null) {
                    outputPfd = contentResolver.openFileDescriptor(uri, "w")
                }
            } else {
                val dir = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Diya").apply { mkdirs() }
                val file = File(dir, "Diya_Rec_${System.currentTimeMillis()}.mp4")
                outputFilePath = file.absolutePath
            }

            recorder.apply {
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setVideoEncodingBitRate(4_000_000)
                setVideoFrameRate(30)
                setVideoSize(width, height)
                val fd = outputPfd?.fileDescriptor
                if (fd != null) {
                    setOutputFile(fd)
                } else {
                    setOutputFile(outputFilePath)
                }
                prepare()
            }

            virtualDisplay = projection.createVirtualDisplay(
                "DiyaScreenRecord",
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null,
            )
            mediaRecorder = recorder
            recorder.start()
            _isRecording.value = true
            _lastRecordingNote.value = "Screen recording chalu ho gayi hai!"
        } catch (e: Exception) {
            Log.e(TAG, "Screen recording start failed", e)
            _lastRecordingNote.value = "Screen recording shuru nahi ho paayi: ${e.localizedMessage}"
            cleanupMedia()
            stopSelf()
        }
    }

    private fun stopRecordingAndSelf() {
        runCatching { mediaRecorder?.stop() }
        cleanupMedia()
        _isRecording.value = false
        _lastRecordingNote.value = "Screen recording Movies/Diya Gallery me save ho gayi!"
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cleanupMedia() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaRecorder?.reset(); mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { outputPfd?.close() }
        outputPfd = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    override fun onDestroy() {
        cleanupMedia()
        _isRecording.value = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "DiyaScreenRecord"
        const val CHANNEL_REC_ID = "diya_screen_record"
        const val NOTIF_REC_ID = 4202
        const val ACTION_START = "com.diya.android.START_SCREEN_RECORD"
        const val ACTION_STOP = "com.diya.android.STOP_SCREEN_RECORD"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA_INTENT = "data_intent"

        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

        private val _lastRecordingNote = MutableStateFlow<String?>(null)
        val lastRecordingNote: StateFlow<String?> = _lastRecordingNote.asStateFlow()

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_REC_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_REC_ID,
                            "Diya Screen Recording",
                            NotificationManager.IMPORTANCE_LOW,
                        ),
                    )
                }
            }
        }

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, DiyaScreenRecordService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_DATA_INTENT, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, DiyaScreenRecordService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
