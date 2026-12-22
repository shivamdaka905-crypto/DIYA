package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

class DiyaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    val firestoreDb: FirebaseFirestore
        get() = db

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> handleStreamError(error: Throwable, op: OperationType, path: String, uid: String): Flow<T> {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/memories"
        emitAll(
            db.collection("users").document(uid).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(MemoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { err -> emitAll(handleStreamError(err, OperationType.LIST, path, uid)) }
        )
    }

    fun observeMacros(userId: String): Flow<List<VoiceMacro>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/macros"
        emitAll(
            db.collection("users").document(uid).collection("macros")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(VoiceMacro::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { err -> emitAll(handleStreamError(err, OperationType.LIST, path, uid)) }
        )
    }

    fun observeReminders(userId: String): Flow<List<ReminderItem>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/reminders"
        emitAll(
            db.collection("users").document(uid).collection("reminders")
                .orderBy("dueAtMillis", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ReminderItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { err -> emitAll(handleStreamError(err, OperationType.LIST, path, uid)) }
        )
    }

    fun observeMessages(userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(80)
                .snapshots()
                .map { snap -> snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { err -> emitAll(handleStreamError(err, OperationType.LIST, path, uid)) }
        )
    }

    suspend fun ensureUserSeeded(context: Context, userId: String, displayName: String, email: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val userDoc = db.collection("users").document(uid)
            val snapshot = userDoc.get().await()
            if (!snapshot.exists()) {
                val safeName = displayName.trim().ifBlank { "Diya User" }.take(80)
                val safeEmail = email?.trim()?.take(160)?.takeIf { it.isNotBlank() }
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "personaVoice" to "maya_Sulafat",
                    "aiRouteMode" to AiRouteMode.GEMINI.name,
                    "customServerPath" to "/v1/chat",
                    "customServerFormat" to CustomServerFormat.GENERIC.name,
                    "ttsEngine" to TtsEngineMode.POCKET_TTS.name,
                    "preferredLanguage" to "Auto",
                    "wakeWordEnabled" to false,
                    "bargeInEnabled" to true,
                    "turnDetectionEnabled" to true,
                    "autoReadNotifications" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                userDoc.set(payload).await()
            }

            // Seed built-in macros once if empty
            val macroCol = userDoc.collection("macros")
            val existingMacros = macroCol.limit(1).get().await()
            if (existingMacros.isEmpty) {
                seedBuiltinMacros(context, uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun seedBuiltinMacros(context: Context, uid: String) {
        val raw = runCatching {
            context.assets.open("macros/builtin_macros.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return
        val root = JSONObject(raw)
        val arr = root.optJSONArray("macros") ?: return
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val name = item.optString("name").trim().take(80)
            val intent = item.optString("intent").trim().take(300)
            val steps = item.optJSONArray("steps")?.toString() ?: "[]"
            val paramsArr = item.optJSONArray("params")
            val paramsCsv = if (paramsArr != null && paramsArr.length() > 0) {
                (0 until paramsArr.length()).joinToString(",") { paramsArr.optString(it) }.take(300)
            } else null
            if (name.isBlank() || intent.isBlank()) continue
            val docId = "builtin_${i}_${name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(40)}"
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "name" to name,
                "intent" to intent,
                "triggerPhrase" to name.take(120),
                "stepsJson" to steps.take(15000),
                "paramsCsv" to paramsCsv,
                "builtin" to true,
                "enabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            db.collection("users").document(uid).collection("macros").document(docId).set(payload).await()
        }
    }

    suspend fun updateProfile(
        personaVoice: String? = null,
        aiRouteMode: AiRouteMode? = null,
        customServerUrl: String? = null,
        customServerPath: String? = null,
        customServerFormat: CustomServerFormat? = null,
        ttsEngine: TtsEngineMode? = null,
        preferredLanguage: String? = null,
        wakeWordEnabled: Boolean? = null,
        bargeInEnabled: Boolean? = null,
        turnDetectionEnabled: Boolean? = null,
        autoReadNotifications: Boolean? = null,
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            personaVoice?.takeIf { it.isNotBlank() }?.let { updates["personaVoice"] = it.take(60) }
            aiRouteMode?.let { updates["aiRouteMode"] = it.name }
            customServerUrl?.let { updates["customServerUrl"] = it.trim().take(500) }
            customServerPath?.let { updates["customServerPath"] = it.trim().take(200) }
            customServerFormat?.let { updates["customServerFormat"] = it.name }
            ttsEngine?.let { updates["ttsEngine"] = it.name }
            preferredLanguage?.takeIf { it.isNotBlank() }?.let { updates["preferredLanguage"] = it.take(20) }
            wakeWordEnabled?.let { updates["wakeWordEnabled"] = it }
            bargeInEnabled?.let { updates["bargeInEnabled"] = it }
            turnDetectionEnabled?.let { updates["turnDetectionEnabled"] = it }
            autoReadNotifications?.let { updates["autoReadNotifications"] = it }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMemory(title: String, content: String, category: String, importance: Int, source: String = "MANUAL"): Result<Unit> {
        var path = "users/unknown/memories"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanContent = content.trim().take(2000)
            val cleanCategory = category.trim().ifBlank { "Personal" }.take(40)
            require(cleanTitle.isNotEmpty() && cleanContent.isNotEmpty()) { "Memory title and content are required." }
            val safeImportance = importance.coerceIn(1, 5)
            val docRef = db.collection("users").document(uid).collection("memories").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "content" to cleanContent,
                "category" to cleanCategory,
                "importance" to safeImportance,
                "source" to source.take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var path = "users/unknown/memories/$memoryId"
        return try {
            val uid = requireUserId()
            require(memoryId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("memories").document(memoryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMacro(name: String, intent: String, triggerPhrase: String, stepsJson: String): Result<Unit> {
        var path = "users/unknown/macros"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            val cleanIntent = intent.trim().take(300)
            val cleanTrigger = triggerPhrase.trim().ifBlank { cleanName }.take(120)
            val cleanSteps = stepsJson.trim().ifBlank { "[]" }.take(15000)
            require(cleanName.isNotEmpty() && cleanIntent.isNotEmpty() && cleanSteps.length >= 2) {
                "Macro name, intent, and valid JSON steps are required."
            }
            val docRef = db.collection("users").document(uid).collection("macros").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "intent" to cleanIntent,
                "triggerPhrase" to cleanTrigger,
                "stepsJson" to cleanSteps,
                "builtin" to false,
                "enabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMacro(macroId: String, enabled: Boolean): Result<Unit> {
        var path = "users/unknown/macros/$macroId"
        return try {
            val uid = requireUserId()
            require(macroId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("macros").document(macroId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMacro(macroId: String): Result<Unit> {
        var path = "users/unknown/macros/$macroId"
        return try {
            val uid = requireUserId()
            require(macroId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("macros").document(macroId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addReminder(title: String, dueAtMillis: Long, repeatType: ReminderRepeat, notes: String? = null): Result<String> {
        var path = "users/unknown/reminders"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(160)
            require(cleanTitle.isNotEmpty()) { "Reminder title is required." }
            val safeDue = dueAtMillis.coerceAtLeast(0L)
            val docRef = db.collection("users").document(uid).collection("reminders").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to cleanTitle,
                "dueAtMillis" to safeDue,
                "repeatType" to repeatType.name,
                "completed" to false,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReminderCompleted(reminderId: String, completed: Boolean): Result<Unit> {
        var path = "users/unknown/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            require(reminderId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("reminders").document(reminderId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(reminderId: String): Result<Unit> {
        var path = "users/unknown/reminders/$reminderId"
        return try {
            val uid = requireUserId()
            require(reminderId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("reminders").document(reminderId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(role: String, text: String, engineUsed: String, actionSummary: String? = null): Result<Unit> {
        var path = "users/unknown/conversations"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(8000)
            if (cleanText.isEmpty()) return Result.success(Unit)
            val safeRole = if (role == "USER") "USER" else "ASSISTANT"
            val docRef = db.collection("users").document(uid).collection("conversations").document()
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "role" to safeRole,
                "text" to cleanText,
                "engineUsed" to engineUsed.trim().ifBlank { "Diya" }.take(60),
                "actionSummary" to actionSummary?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearConversation(messages: List<ChatMessage>): Result<Unit> {
        var path = "users/unknown/conversations"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("conversations")
            path = col.path
            val batch = db.batch()
            messages.filter { it.id.isNotBlank() }.take(400).forEach { msg ->
                batch.delete(col.document(msg.id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
