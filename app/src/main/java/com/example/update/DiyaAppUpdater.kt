package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String = "",
    val sha256: String = "",
    val forceUpdate: Boolean = false,
    val source: String = "cloud",
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val checkedAtMs: Long) : UpdateStatus
    data class Available(val info: AppUpdateInfo) : UpdateStatus
    data class Downloading(
        val info: AppUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progress: Float,
    ) : UpdateStatus
    data class ReadyToInstall(val info: AppUpdateInfo, val apkFile: File) : UpdateStatus
    data class NeedsInstallPermission(val info: AppUpdateInfo, val apkFile: File) : UpdateStatus
    data class Error(val message: String) : UpdateStatus
}

class DiyaAppUpdater(
    context: Context,
    private val db: FirebaseFirestore,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _status = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)
    val status: StateFlow<UpdateStatus> = _status.asStateFlow()

    private var downloadJob: Job? = null
    private var cloudListener: ListenerRegistration? = null
    @Volatile
    private var pendingInstall: Pair<AppUpdateInfo, File>? = null

    fun currentVersionCode(): Int = BuildConfig.VERSION_CODE
    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    fun startRealtimeCloudListener(onNewUpdateAvailable: (AppUpdateInfo) -> Unit) {
        if (cloudListener != null) return
        runCatching {
            cloudListener = db.collection("app_config").document("latest_release")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        Log.d(TAG, "Realtime update listener skipped: ${err.localizedMessage}")
                        return@addSnapshotListener
                    }
                    val info = parseFirestoreSnapshot(snap) ?: return@addSnapshotListener
                    if (info.versionCode <= currentVersionCode() || !isValidUpdateUrl(info.apkUrl)) {
                        return@addSnapshotListener
                    }
                    val cur = _status.value
                    val isBusySameVersion = (cur is UpdateStatus.Downloading && cur.info.versionCode >= info.versionCode) ||
                        (cur is UpdateStatus.ReadyToInstall && cur.info.versionCode >= info.versionCode) ||
                        (cur is UpdateStatus.NeedsInstallPermission && cur.info.versionCode >= info.versionCode)
                    if (!isBusySameVersion) {
                        _status.value = UpdateStatus.Available(info)
                        onNewUpdateAvailable(info)
                    }
                }
        }.onFailure {
            Log.d(TAG, "Failed to attach realtime update listener: ${it.localizedMessage}")
        }
    }

    fun stopRealtimeCloudListener() {
        runCatching { cloudListener?.remove() }
        cloudListener = null
    }

    suspend fun checkForUpdates(
        configuredSource: String,
        manual: Boolean = false,
    ): UpdateStatus {
        val current = _status.value
        if (current is UpdateStatus.Downloading) return current
        _status.value = UpdateStatus.Checking

        val candidates = mutableListOf<AppUpdateInfo>()
        var lastError: String? = null

        // 1. Check Firebase Firestore app_config/latest_release (zero-config cloud update channel)
        val cloudInfo = fetchFromFirestore()
        if (cloudInfo != null) {
            candidates.add(cloudInfo)
        }

        // 2. Check configured or built-in default GitHub Repo (zero-link permanent releases)
        val cleanSource = effectiveUpdateSource(configuredSource)
        if (cleanSource.isNotEmpty()) {
            val customResult = fetchFromConfiguredSource(cleanSource)
            customResult.onSuccess { info ->
                if (info != null) candidates.add(info)
            }.onFailure { err ->
                lastError = err.localizedMessage ?: "Failed to check update source"
            }
        }

        val bestUpdate = candidates
            .filter { it.versionCode > currentVersionCode() && isValidUpdateUrl(it.apkUrl) }
            .maxByOrNull { it.versionCode }

        return if (bestUpdate != null) {
            val state = UpdateStatus.Available(bestUpdate)
            _status.value = state
            state
        } else if (manual && lastError != null && candidates.isEmpty()) {
            val state = UpdateStatus.Error("Could not check for updates: $lastError")
            _status.value = state
            state
        } else {
            cleanupOldApkCache()
            val state = UpdateStatus.UpToDate(System.currentTimeMillis())
            _status.value = state
            state
        }
    }

    fun startDownloadAndInstall(info: AppUpdateInfo) {
        if (!isValidUpdateUrl(info.apkUrl)) {
            _status.value = UpdateStatus.Error("Invalid HTTPS update link.")
            return
        }
        downloadJob?.cancel()
        downloadJob = scope.launch {
            try {
                _status.value = UpdateStatus.Downloading(info, 0L, -1L, 0f)
                val resolvedUrl = resolveDownloadUrl(info.apkUrl)
                if (!isValidUpdateUrl(resolvedUrl)) {
                    _status.value = UpdateStatus.Error("Direct APK download link expired or is invalid.")
                    return@launch
                }

                val updateDir = File(appContext.cacheDir, "updates").apply { mkdirs() }
                val partFile = File(updateDir, "diya_update.apk.part")
                val finalApk = File(updateDir, "diya_update.apk")
                if (partFile.exists()) partFile.delete()

                val req = Request.Builder()
                    .url(resolvedUrl)
                    .header("User-Agent", "DiyaAndroidUpdater/${BuildConfig.VERSION_NAME}")
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        _status.value = UpdateStatus.Error(
                            if (resp.code == 404 || resp.code == 410) {
                                "Update link expired (${resp.code}). Please enter a new link."
                            } else {
                                "Download failed (HTTP ${resp.code})."
                            },
                        )
                        return@launch
                    }
                    val body = resp.body ?: run {
                        _status.value = UpdateStatus.Error("Server returned an empty response.")
                        return@launch
                    }
                    val contentType = resp.header("Content-Type").orEmpty().lowercase()
                    if ("text/html" in contentType) {
                        _status.value = UpdateStatus.Error("Not a direct APK file — the link may have expired.")
                        return@launch
                    }

                    val totalBytes = body.contentLength()
                    var downloaded = 0L
                    var lastEmitMs = 0L
                    val digest = if (info.sha256.isNotBlank()) MessageDigest.getInstance("SHA-256") else null
                    val headerBuf = ByteArray(4)
                    var headerRead = 0

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                if (headerRead < 4) {
                                    val copyLen = minOf(4 - headerRead, read)
                                    System.arraycopy(buf, 0, headerBuf, headerRead, copyLen)
                                    headerRead += copyLen
                                }
                                output.write(buf, 0, read)
                                digest?.update(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 120L || (totalBytes > 0 && downloaded >= totalBytes)) {
                                    lastEmitMs = now
                                    val pct = if (totalBytes > 0L) {
                                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        -1f
                                    }
                                    _status.value = UpdateStatus.Downloading(info, downloaded, totalBytes, pct)
                                }
                            }
                        }
                    }

                    if (headerRead < 4 || !isValidApkMagicHeader(headerBuf)) {
                        partFile.delete()
                        _status.value = UpdateStatus.Error("Downloaded file is not a valid APK. Check the link.")
                        return@launch
                    }

                    if (digest != null) {
                        val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                        if (!actualHash.equals(info.sha256.trim(), ignoreCase = true)) {
                            partFile.delete()
                            _status.value = UpdateStatus.Error("APK security hash mismatch — update canceled.")
                            return@launch
                        }
                    }
                }

                if (finalApk.exists()) finalApk.delete()
                if (!partFile.renameTo(finalApk)) {
                    partFile.copyTo(finalApk, overwrite = true)
                    partFile.delete()
                }

                withContext(Dispatchers.Main) {
                    attemptInstall(info, finalApk)
                }
            } catch (ce: CancellationException) {
                cleanupPartFile()
                _status.value = UpdateStatus.Available(info)
                throw ce
            } catch (t: Throwable) {
                cleanupPartFile()
                Log.w(TAG, "APK download failed", t)
                _status.value = UpdateStatus.Error("Download error: ${t.localizedMessage ?: "Check your internet connection"}")
            }
        }
    }

    fun installFromDirectLink(rawInput: String) {
        val clean = rawInput.trim()
        if (!isValidUpdateUrl(clean)) {
            _status.value = UpdateStatus.Error("Enter a valid https:// APK link or JSON manifest URL.")
            return
        }
        scope.launch {
            _status.value = UpdateStatus.Checking
            val lower = clean.lowercase()
            if (lower.endsWith(".json") || "api.github.com" in lower || "github.com/" in lower && "/releases" in lower) {
                val res = fetchFromConfiguredSource(clean)
                val info = res.getOrNull()
                if (info != null && isValidUpdateUrl(info.apkUrl)) {
                    if (info.versionCode > currentVersionCode()) {
                        startDownloadAndInstall(info)
                    } else {
                        _status.value = UpdateStatus.UpToDate(System.currentTimeMillis())
                    }
                } else {
                    _status.value = UpdateStatus.Error(
                        res.exceptionOrNull()?.localizedMessage ?: "No valid update found in manifest.",
                    )
                }
            } else {
                val info = AppUpdateInfo(
                    versionCode = currentVersionCode() + 1,
                    versionName = "Direct Update",
                    apkUrl = clean,
                    changelog = "Downloading and installing from direct link.",
                    source = "direct",
                )
                startDownloadAndInstall(info)
            }
        }
    }

    fun cancelDownload() {
        val current = _status.value
        downloadJob?.cancel()
        downloadJob = null
        cleanupPartFile()
        if (current is UpdateStatus.Downloading) {
            _status.value = UpdateStatus.Available(current.info)
        } else {
            _status.value = UpdateStatus.Idle
        }
    }

    fun dismissErrorOrNotice() {
        val cur = _status.value
        if (cur is UpdateStatus.Error || cur is UpdateStatus.UpToDate) {
            _status.value = UpdateStatus.Idle
        }
    }

    fun triggerPendingOrReadyInstall() {
        val cur = _status.value
        val pair = when (cur) {
            is UpdateStatus.ReadyToInstall -> cur.info to cur.apkFile
            is UpdateStatus.NeedsInstallPermission -> cur.info to cur.apkFile
            else -> pendingInstall
        } ?: return
        attemptInstall(pair.first, pair.second)
    }

    fun onAppResumed() {
        val pair = pendingInstall ?: return
        if (canInstallPackages(appContext) && pair.second.exists() && pair.second.length() > 100_000L) {
            attemptInstall(pair.first, pair.second)
        }
    }

    fun openInstallPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${appContext.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
            }
        }
    }

    suspend fun publishReleaseMetadata(
        versionCode: Int,
        versionName: String,
        apkUrl: String,
        changelog: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (versionCode <= 0) return@withContext Result.failure(IllegalArgumentException("Version code must be positive."))
        if (!isValidUpdateUrl(apkUrl)) return@withContext Result.failure(IllegalArgumentException("Enter a valid https:// APK URL."))
        runCatching {
            val payload = hashMapOf<String, Any>(
                "versionCode" to versionCode,
                "versionName" to versionName.trim().take(32),
                "apkUrl" to apkUrl.trim().take(1000),
                "changelog" to changelog.trim().take(2000),
                "forceUpdate" to false,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("app_config").document("latest_release").set(payload).await()
            Unit
        }
    }

    private fun attemptInstall(info: AppUpdateInfo, apkFile: File) {
        if (!apkFile.exists() || apkFile.length() < 100_000L) {
            pendingInstall = null
            _status.value = UpdateStatus.Error("Update file is missing. Please download again.")
            return
        }
        if (!isApkSignatureCompatibleWithInstalled(apkFile)) {
            pendingInstall = null
            apkFile.delete()
            _status.value = UpdateStatus.Error(
                "This APK was built with a different signing certificate than your installed app. Install the latest AI Studio build once or push the updated workflow to GitHub first.",
            )
            return
        }
        pendingInstall = info to apkFile
        if (!canInstallPackages(appContext)) {
            _status.value = UpdateStatus.NeedsInstallPermission(info, apkFile)
            return
        }
        _status.value = UpdateStatus.ReadyToInstall(info, apkFile)
        val launched = runCatching {
            val apkUri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
            true
        }.onFailure {
            Log.e(TAG, "Failed to launch APK installer", it)
        }.getOrDefault(false)
        if (!launched) {
            _status.value = UpdateStatus.Error("Could not open installer — check 'Install unknown apps' in Settings.")
        } else {
            pendingInstall = null
        }
    }

    @Suppress("DEPRECATION")
    private fun isApkSignatureCompatibleWithInstalled(apkFile: File): Boolean {
        return runCatching {
            val pm = appContext.packageManager
            val installedSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pi = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                extractSignatureHashes(pi)
            } else {
                val pi = pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
                extractSignatureHashes(pi)
            }
            val archiveSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pi = pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                pi?.let { extractSignatureHashes(it) }.orEmpty()
            } else {
                val pi = pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
                pi?.let { extractSignatureHashes(it) }.orEmpty()
            }
            if (installedSigs.isEmpty() || archiveSigs.isEmpty()) return@runCatching true
            installedSigs.any { it in archiveSigs }
        }.getOrDefault(true)
    }

    @Suppress("DEPRECATION")
    private fun extractSignatureHashes(pi: PackageInfo): Set<String> {
        val rawSigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val si = pi.signingInfo ?: return emptySet()
            if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
        } else {
            pi.signatures
        } ?: return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return rawSigs.map { sig ->
            digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private suspend fun fetchFromFirestore(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val snap = db.collection("app_config").document("latest_release").get().await()
            parseFirestoreSnapshot(snap)
        }.onFailure {
            Log.d(TAG, "Firestore update check skipped/unavailable: ${it.localizedMessage}")
        }.getOrNull()
    }

    private fun parseFirestoreSnapshot(snap: DocumentSnapshot?): AppUpdateInfo? {
        if (snap == null || !snap.exists()) return null
        val vCode = snap.getLong("versionCode")?.toInt() ?: return null
        val vName = snap.getString("versionName").orEmpty().ifBlank { "v$vCode" }
        val url = snap.getString("apkUrl").orEmpty().trim()
        if (!isValidUpdateUrl(url)) return null
        return AppUpdateInfo(
            versionCode = vCode,
            versionName = vName,
            apkUrl = url,
            changelog = snap.getString("changelog").orEmpty(),
            sha256 = snap.getString("sha256").orEmpty(),
            forceUpdate = snap.getBoolean("forceUpdate") ?: false,
            source = "cloud",
        )
    }

    private suspend fun fetchFromConfiguredSource(rawInput: String): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val ghManifestUrl = resolveGitHubManifestUrl(rawInput)
            if (ghManifestUrl != null) {
                // 1) Rate-limit-free CDN manifest (zero api.github.com 60/hr IP limit on mobile carriers!)
                val manifestResult = runCatching {
                    val freshUrl = if ('?' in ghManifestUrl) {
                        "$ghManifestUrl&ts=${System.currentTimeMillis()}"
                    } else {
                        "$ghManifestUrl?ts=${System.currentTimeMillis()}"
                    }
                    val mReq = Request.Builder()
                        .url(freshUrl)
                        .header("Accept", "application/json")
                        .header("Cache-Control", "no-cache, no-store")
                        .header("User-Agent", "DiyaAndroidUpdater/${BuildConfig.VERSION_NAME}")
                        .build()
                    httpClient.newCall(mReq).execute().use { resp ->
                        if (resp.code == 404) return@use null
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val body = resp.body?.string().orEmpty()
                        parseUpdateManifestJson(body, source = "github")
                    }
                }.getOrNull()
                if (manifestResult != null) {
                    return@runCatching manifestResult
                }

                // 2) Fallback to GitHub Releases REST API (in case a repo publishes APKs without update.json)
                val ghApiUrl = resolveGitHubApiUrl(rawInput)
                if (ghApiUrl != null) {
                    val req = Request.Builder()
                        .url(ghApiUrl)
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "DiyaAndroidUpdater/${BuildConfig.VERSION_NAME}")
                        .build()
                    val apiInfo = runCatching {
                        httpClient.newCall(req).execute().use { resp ->
                            if (resp.code == 404 || resp.code == 403) return@use null
                            if (!resp.isSuccessful) error("GitHub HTTP ${resp.code}")
                            val body = resp.body?.string().orEmpty()
                            parseGitHubReleaseJson(body, currentVersionCode(), currentVersionName())
                        }
                    }.getOrNull()
                    return@runCatching apiInfo
                }
                return@runCatching null
            }

            if (!isValidUpdateUrl(rawInput)) error("Invalid URL")
            val lower = rawInput.lowercase()
            if (lower.endsWith(".apk") || "tmpfiles.org/" in lower) {
                return@runCatching null
            }
            val req = Request.Builder()
                .url(rawInput)
                .header("Accept", "application/json")
                .header("User-Agent", "DiyaAndroidUpdater/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                parseUpdateManifestJson(body, source = "manifest")
            }
        }
    }

    private fun resolveDownloadUrl(rawUrl: String): String {
        val clean = rawUrl.trim()
        if (!clean.contains("tmpfiles.org/", ignoreCase = true) || clean.contains("/dl/", ignoreCase = true)) {
            return clean
        }
        return runCatching {
            val req = Request.Builder()
                .url(clean)
                .header("User-Agent", "Mozilla/5.0 DiyaAndroidUpdater")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use clean
                val html = resp.body?.string().orEmpty()
                extractTmpfilesDirectUrl(html) ?: clean
            }
        }.getOrDefault(clean)
    }

    private fun cleanupPartFile() {
        runCatching {
            File(appContext.cacheDir, "updates/diya_update.apk.part").delete()
        }
    }

    private fun cleanupOldApkCache() {
        runCatching {
            val dir = File(appContext.cacheDir, "updates")
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    companion object {
        private const val TAG = "DiyaAppUpdater"
        const val DEFAULT_GITHUB_REPO = "shivamdaka905-crypto/DIYA"

        fun effectiveUpdateSource(configuredSource: String): String =
            configuredSource.trim().ifBlank { DEFAULT_GITHUB_REPO }

        fun canInstallPackages(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

        fun shouldAutoShowUpdateDialog(
            candidateVersionCode: Int,
            currentVersionCode: Int,
            lastPromptedVersionCode: Int,
            forceUpdate: Boolean = false,
        ): Boolean {
            if (candidateVersionCode <= currentVersionCode) return false
            if (forceUpdate) return true
            return candidateVersionCode > lastPromptedVersionCode
        }

        fun isValidUpdateUrl(url: String): Boolean {
            val clean = url.trim()
            return clean.startsWith("https://", ignoreCase = true) && clean.length >= 12 && !clean.contains(" ")
        }

        fun isValidApkMagicHeader(header: ByteArray): Boolean =
            header.size >= 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                (header[2] == 0x03.toByte() || header[2] == 0x05.toByte()) &&
                (header[3] == 0x04.toByte() || header[3] == 0x06.toByte())

        fun extractTmpfilesDirectUrl(html: String): String? {
            val match = Regex("""https://tmpfiles\.org/dl/[^\s"'<>]+""").find(html)
            return match?.value
        }

        fun resolveGitHubManifestUrl(input: String): String? {
            val clean = input.trim().removeSuffix("/")
            val apiMatch = Regex("""^https://api\.github\.com/repos/([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+)(?:/.*)?$""", RegexOption.IGNORE_CASE).find(clean)
            if (apiMatch != null) {
                return "https://github.com/${apiMatch.groupValues[1]}/${apiMatch.groupValues[2]}/releases/latest/download/update.json"
            }
            val ghWebMatch = Regex("""^https?://github\.com/([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+)(?:/.*)?$""", RegexOption.IGNORE_CASE).find(clean)
            if (ghWebMatch != null) {
                val owner = ghWebMatch.groupValues[1]
                val repo = ghWebMatch.groupValues[2].removeSuffix(".git")
                return "https://github.com/$owner/$repo/releases/latest/download/update.json"
            }
            val shorthandMatch = Regex("""^([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+)$""").find(clean)
            if (shorthandMatch != null) {
                return "https://github.com/${shorthandMatch.groupValues[1]}/${shorthandMatch.groupValues[2]}/releases/latest/download/update.json"
            }
            return null
        }

        fun resolveGitHubApiUrl(input: String): String? {
            val clean = input.trim().removeSuffix("/")
            if (clean.startsWith("https://api.github.com/repos/", ignoreCase = true)) {
                return if (clean.endsWith("/releases/latest")) clean else "$clean/releases/latest"
            }
            val ghWebMatch = Regex("""^https?://github\.com/([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+)(?:/.*)?$""").find(clean)
            if (ghWebMatch != null) {
                val owner = ghWebMatch.groupValues[1]
                val repo = ghWebMatch.groupValues[2].removeSuffix(".git")
                return "https://api.github.com/repos/$owner/$repo/releases/latest"
            }
            val shorthandMatch = Regex("""^([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+)$""").find(clean)
            if (shorthandMatch != null) {
                return "https://api.github.com/repos/${shorthandMatch.groupValues[1]}/${shorthandMatch.groupValues[2]}/releases/latest"
            }
            return null
        }

        fun parseUpdateManifestJson(rawJson: String, source: String = "manifest"): AppUpdateInfo? {
            return runCatching {
                val obj = JSONObject(rawJson)
                val vCode = obj.optInt("versionCode", obj.optInt("version_code", 0))
                val vName = obj.optString("versionName", obj.optString("version_name", "")).trim()
                    .ifBlank { if (vCode > 0) "v$vCode" else "" }
                val url = obj.optString("apkUrl", obj.optString("apk_url", obj.optString("url", ""))).trim()
                if (vCode <= 0 || !isValidUpdateUrl(url)) return@runCatching null
                AppUpdateInfo(
                    versionCode = vCode,
                    versionName = vName,
                    apkUrl = url,
                    changelog = obj.optString("changelog", obj.optString("notes", "")).trim(),
                    sha256 = obj.optString("sha256", "").trim(),
                    forceUpdate = obj.optBoolean("forceUpdate", false),
                    source = source,
                )
            }.getOrNull()
        }

        fun parseGitHubReleaseJson(
            rawJson: String,
            currentVersionCode: Int,
            currentVersionName: String,
        ): AppUpdateInfo? {
            return runCatching {
                val obj = JSONObject(rawJson)
                val tag = obj.optString("tag_name", "").trim()
                val body = obj.optString("body", "").trim()
                val assets = obj.optJSONArray("assets") ?: return@runCatching null
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "").lowercase()
                    val dlUrl = asset.optString("browser_download_url", "").trim()
                    if (name.endsWith(".apk") && isValidUpdateUrl(dlUrl)) {
                        apkUrl = dlUrl
                        break
                    }
                }
                if (apkUrl.isEmpty()) return@runCatching null
                val cleanTag = tag.removePrefix("v").removePrefix("V").trim()
                val explicitBuild = Regex("""(?:build|b|code|\+)[\s_\-]?(\d+)""", RegexOption.IGNORE_CASE)
                    .find(tag)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val inferredCode = when {
                    explicitBuild != null && explicitBuild > 0 -> explicitBuild
                    compareSemver(cleanTag, currentVersionName) > 0 -> currentVersionCode + 1
                    else -> currentVersionCode
                }
                AppUpdateInfo(
                    versionCode = inferredCode,
                    versionName = cleanTag.ifBlank { tag },
                    apkUrl = apkUrl,
                    changelog = body.take(1500),
                    source = "github",
                )
            }.getOrNull()
        }

        fun compareSemver(a: String, b: String): Int {
            val aParts = a.removePrefix("v").removePrefix("V").substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val bParts = b.removePrefix("v").removePrefix("V").substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(aParts.size, bParts.size)
            for (i in 0 until maxLen) {
                val av = aParts.getOrElse(i) { 0 }
                val bv = bParts.getOrElse(i) { 0 }
                if (av != bv) return av.compareTo(bv)
            }
            return 0
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 0L) return "…"
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) String.format("%.1f MB", mb) else "${bytes / 1024L} KB"
        }
    }
}
