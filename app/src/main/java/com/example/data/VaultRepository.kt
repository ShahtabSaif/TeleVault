package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.FileCategory
import com.example.model.VaultFile
import com.example.model.VaultFolder
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

class VaultRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        appContext = context.applicationContext
    )

    private val _demoFolders = MutableStateFlow<List<VaultFolder>>(emptyList())
    private val _demoFiles = MutableStateFlow<List<VaultFile>>(emptyList())
    private var loadedDemoUid: String? = null

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing TeleVault.")
    }

    // --- FIRESTORE REAL-TIME STREAMS ---

    fun observeFolders(userId: String): Flow<List<VaultFolder>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Mismatched user session." }
        val path = "users/$uid/folders"
        emitAll(
            db.collection("users").document(uid).collection("folders")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VaultFolder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.name.lowercase() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFiles(userId: String): Flow<List<VaultFile>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Mismatched user session." }
        val path = "users/$uid/files"
        emitAll(
            db.collection("users").document(uid).collection("files")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VaultFile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- FIRESTORE FOLDER MUTATIONS ---

    suspend fun createFolder(name: String, colorHex: String = "#2563EB"): Result<VaultFolder> {
        val trimmed = name.trim().take(60)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/folders"
        return try {
            val uid = requireUserId()
            require(trimmed.isNotEmpty()) { "Folder name cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("folders").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to trimmed,
                "colorHex" to colorHex,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).awaitResult()
            Result.success(VaultFolder(id = docRef.id, userId = uid, name = trimmed, colorHex = colorHex))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameFolder(folderId: String, newName: String): Result<Unit> {
        val trimmed = newName.trim().take(60)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/folders/$folderId"
        return try {
            val uid = requireUserId()
            require(folderId.isNotBlank()) { "Folder ID cannot be blank." }
            require(trimmed.isNotEmpty()) { "Folder name cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("folders").document(folderId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFolder(folderId: String, filesInFolder: List<VaultFile>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/folders/$folderId"
        return try {
            val uid = requireUserId()
            require(folderId.isNotBlank()) { "Folder ID cannot be blank." }
            val batch = db.batch()
            filesInFolder.forEach { file ->
                val fRef = db.collection("users").document(uid).collection("files").document(file.id)
                batch.update(
                    fRef,
                    mapOf(
                        "folderId" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val folderRef = db.collection("users").document(uid).collection("folders").document(folderId)
            docPath = folderRef.path
            batch.delete(folderRef)
            batch.commit().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- FIRESTORE FILE MUTATIONS ---

    suspend fun addFileMetadata(
        name: String,
        size: Long,
        mimeType: String,
        folderId: String?,
        telegramFileId: String,
        telegramMessageId: Long,
        tags: List<String> = emptyList(),
        note: String = ""
    ): Result<String> {
        val cleanName = name.trim().take(180).ifBlank { "untitled" }
        val cleanMime = mimeType.trim().take(120).ifBlank { "application/octet-stream" }
        val category = FileCategory.inferFrom(cleanName, cleanMime).name
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("files").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "size" to size.coerceAtLeast(0L),
                "mimeType" to cleanMime,
                "category" to category,
                "folderId" to folderId?.takeIf { it.isNotBlank() },
                "tags" to cleanTags,
                "starred" to false,
                "trashed" to false,
                "telegramFileId" to telegramFileId.take(256),
                "telegramMessageId" to telegramMessageId.coerceAtLeast(0L),
                "note" to note.trim().take(1000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).awaitResult()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getExistingTelegramMessageIds(): Result<Set<Long>> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("files")
            docPath = colRef.path
            val snapshot = colRef.get().awaitResult()
            val ids = snapshot.documents
                .mapNotNull { it.getLong("telegramMessageId") }
                .filter { it > 0L }
                .toSet()
            Result.success(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateFileMetadata(
        fileId: String,
        name: String,
        folderId: String?,
        tags: List<String>,
        note: String
    ): Result<Unit> {
        val cleanName = name.trim().take(180)
        val cleanTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
        val cleanNote = note.trim().take(1000)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files/$fileId"
        return try {
            val uid = requireUserId()
            require(fileId.isNotBlank()) { "File ID cannot be blank." }
            require(cleanName.isNotEmpty()) { "File name cannot be empty." }
            val docRef = db.collection("users").document(uid).collection("files").document(fileId)
            docPath = docRef.path
            val folderVal: Any = folderId?.takeIf { it.isNotBlank() } ?: FieldValue.delete()
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "folderId" to folderVal,
                    "tags" to cleanTags,
                    "note" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleStar(fileId: String, starred: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files/$fileId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("files").document(fileId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "starred" to starred,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setTrashed(fileIds: List<String>, trashed: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            fileIds.forEach { fileId ->
                val ref = db.collection("users").document(uid).collection("files").document(fileId)
                docPath = ref.path
                batch.update(
                    ref,
                    mapOf(
                        "trashed" to trashed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun moveFilesToFolder(fileIds: List<String>, folderId: String?): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val folderVal: Any = folderId?.takeIf { it.isNotBlank() } ?: FieldValue.delete()
            fileIds.forEach { fileId ->
                val ref = db.collection("users").document(uid).collection("files").document(fileId)
                docPath = ref.path
                batch.update(
                    ref,
                    mapOf(
                        "folderId" to folderVal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addTagToFiles(files: List<VaultFile>, newTag: String): Result<Unit> {
        val cleanTag = newTag.trim().take(32)
        if (cleanTag.isBlank()) return Result.success(Unit)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            files.forEach { file ->
                val updatedTags = (file.tags + cleanTag).distinct().take(10)
                val ref = db.collection("users").document(uid).collection("files").document(file.id)
                docPath = ref.path
                batch.update(
                    ref,
                    mapOf(
                        "tags" to updatedTags,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFileMetadata(fileIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/files"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            fileIds.forEach { fileId ->
                val ref = db.collection("users").document(uid).collection("files").document(fileId)
                docPath = ref.path
                batch.delete(ref)
            }
            batch.commit().awaitResult()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- LOCAL DEMO & OFFLINE FALLBACK STORE ---

    fun observeDemoFolders(userId: String): Flow<List<VaultFolder>> {
        ensureDemoLoaded(userId)
        return _demoFolders.asStateFlow()
    }

    fun observeDemoFiles(userId: String): Flow<List<VaultFile>> {
        ensureDemoLoaded(userId)
        return _demoFiles.asStateFlow()
    }

    private fun ensureDemoLoaded(userId: String) {
        if (loadedDemoUid == userId && _demoFiles.value.isNotEmpty()) return
        loadedDemoUid = userId
        val cacheFile = demoCacheFile(userId)
        if (cacheFile.exists()) {
            runCatching {
                val root = JSONObject(cacheFile.readText())
                val folders = parseFoldersJson(root.optJSONArray("folders"), userId)
                val files = parseFilesJson(root.optJSONArray("files"), userId)
                if (files.isNotEmpty() || folders.isNotEmpty()) {
                    _demoFolders.value = folders
                    _demoFiles.value = files
                    return
                }
            }.onFailure { Log.w("VaultRepo", "Failed reading local fallback cache", it) }
        }
        _demoFolders.value = DemoDataProvider.defaultFolders(userId)
        _demoFiles.value = DemoDataProvider.defaultFiles(userId)
        persistDemoCache(userId)
    }

    suspend fun resetDemoWorkspace(userId: String) = withContext(Dispatchers.IO) {
        _demoFolders.value = DemoDataProvider.defaultFolders(userId)
        _demoFiles.value = DemoDataProvider.defaultFiles(userId)
        persistDemoCache(userId)
    }

    suspend fun createDemoFolder(userId: String, name: String, colorHex: String = "#2563EB") {
        val trimmed = name.trim().take(60)
        if (trimmed.isEmpty()) return
        val now = Timestamp.now()
        val folder = VaultFolder(
            id = "demo_folder_${UUID.randomUUID().toString().take(8)}",
            userId = userId,
            name = trimmed,
            colorHex = colorHex,
            createdAt = now,
            updatedAt = now
        )
        _demoFolders.value = (_demoFolders.value + folder).sortedBy { it.name.lowercase() }
        persistDemoCache(userId)
    }

    suspend fun renameDemoFolder(userId: String, folderId: String, newName: String) {
        val trimmed = newName.trim().take(60)
        if (trimmed.isEmpty()) return
        _demoFolders.value = _demoFolders.value.map {
            if (it.id == folderId) it.copy(name = trimmed, updatedAt = Timestamp.now()) else it
        }.sortedBy { it.name.lowercase() }
        persistDemoCache(userId)
    }

    suspend fun deleteDemoFolder(userId: String, folderId: String) {
        _demoFolders.value = _demoFolders.value.filterNot { it.id == folderId }
        _demoFiles.value = _demoFiles.value.map {
            if (it.folderId == folderId) it.copy(folderId = null, updatedAt = Timestamp.now()) else it
        }
        persistDemoCache(userId)
    }

    suspend fun addDemoFile(
        userId: String,
        name: String,
        size: Long,
        mimeType: String,
        folderId: String?
    ): VaultFile {
        val cleanName = name.trim().take(180).ifBlank { "uploaded-file.bin" }
        val cleanMime = mimeType.trim().take(120).ifBlank { "application/octet-stream" }
        val now = Timestamp.now()
        val newFile = VaultFile(
            id = "demo_file_${UUID.randomUUID().toString().take(8)}",
            userId = userId,
            name = cleanName,
            size = size.coerceAtLeast(1024L),
            mimeType = cleanMime,
            category = FileCategory.inferFrom(cleanName, cleanMime).name,
            folderId = folderId,
            tags = listOf("uploaded"),
            starred = false,
            trashed = false,
            telegramFileId = "BQACAgDemo_${UUID.randomUUID().toString().take(10)}",
            telegramMessageId = (1100L..9999L).random(),
            note = "Added in Demo Mode.",
            createdAt = now,
            updatedAt = now
        )
        _demoFiles.value = listOf(newFile) + _demoFiles.value
        persistDemoCache(userId)
        return newFile
    }

    suspend fun updateDemoFileMetadata(
        userId: String,
        fileId: String,
        name: String,
        folderId: String?,
        tags: List<String>,
        note: String
    ) {
        val cleanName = name.trim().take(180).ifBlank { return }
        _demoFiles.value = _demoFiles.value.map { file ->
            if (file.id == fileId) {
                file.copy(
                    name = cleanName,
                    folderId = folderId,
                    tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10),
                    note = note.trim().take(1000),
                    updatedAt = Timestamp.now()
                )
            } else file
        }
        persistDemoCache(userId)
    }

    suspend fun toggleDemoStar(userId: String, fileId: String, starred: Boolean) {
        _demoFiles.value = _demoFiles.value.map {
            if (it.id == fileId) it.copy(starred = starred, updatedAt = Timestamp.now()) else it
        }
        persistDemoCache(userId)
    }

    suspend fun setDemoTrashed(userId: String, fileIds: List<String>, trashed: Boolean) {
        val idSet = fileIds.toSet()
        _demoFiles.value = _demoFiles.value.map {
            if (it.id in idSet) it.copy(trashed = trashed, updatedAt = Timestamp.now()) else it
        }
        persistDemoCache(userId)
    }

    suspend fun moveDemoFiles(userId: String, fileIds: List<String>, folderId: String?) {
        val idSet = fileIds.toSet()
        _demoFiles.value = _demoFiles.value.map {
            if (it.id in idSet) it.copy(folderId = folderId, updatedAt = Timestamp.now()) else it
        }
        persistDemoCache(userId)
    }

    suspend fun addDemoTag(userId: String, fileIds: List<String>, tag: String) {
        val clean = tag.trim().take(32)
        if (clean.isBlank()) return
        val idSet = fileIds.toSet()
        _demoFiles.value = _demoFiles.value.map {
            if (it.id in idSet) {
                it.copy(tags = (it.tags + clean).distinct().take(10), updatedAt = Timestamp.now())
            } else it
        }
        persistDemoCache(userId)
    }

    suspend fun deleteDemoFilesPermanently(userId: String, fileIds: List<String>) {
        val idSet = fileIds.toSet()
        _demoFiles.value = _demoFiles.value.filterNot { it.id in idSet }
        persistDemoCache(userId)
    }

    private fun demoCacheFile(userId: String): File =
        File(appContext.filesDir, "televault_fallback_${userId.take(24)}.json")

    private fun persistDemoCache(userId: String) {
        runCatching {
            val root = JSONObject()
            val foldersArr = JSONArray()
            _demoFolders.value.forEach { folder ->
                foldersArr.put(JSONObject().apply {
                    put("id", folder.id)
                    put("name", folder.name)
                    put("colorHex", folder.colorHex)
                    put("createdAtMs", folder.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                })
            }
            val filesArr = JSONArray()
            _demoFiles.value.forEach { file ->
                filesArr.put(JSONObject().apply {
                    put("id", file.id)
                    put("name", file.name)
                    put("size", file.size)
                    put("mimeType", file.mimeType)
                    put("category", file.category)
                    put("folderId", file.folderId ?: JSONObject.NULL)
                    put("tags", JSONArray(file.tags))
                    put("starred", file.starred)
                    put("trashed", file.trashed)
                    put("telegramFileId", file.telegramFileId)
                    put("telegramMessageId", file.telegramMessageId)
                    put("note", file.note)
                    put("demoPreviewKey", file.demoPreviewKey ?: JSONObject.NULL)
                    put("createdAtMs", file.createdAt?.toDate()?.time ?: System.currentTimeMillis())
                })
            }
            root.put("folders", foldersArr)
            root.put("files", filesArr)
            demoCacheFile(userId).writeText(root.toString())
        }.onFailure { Log.w("VaultRepo", "Failed persisting local fallback cache", it) }
    }

    private fun parseFoldersJson(arr: JSONArray?, userId: String): List<VaultFolder> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ts = Timestamp(Date(obj.optLong("createdAtMs", System.currentTimeMillis())))
                add(
                    VaultFolder(
                        id = obj.optString("id"),
                        userId = userId,
                        name = obj.optString("name"),
                        colorHex = obj.optString("colorHex", "#2563EB"),
                        createdAt = ts,
                        updatedAt = ts
                    )
                )
            }
        }
    }

    private fun parseFilesJson(arr: JSONArray?, userId: String): List<VaultFile> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ts = Timestamp(Date(obj.optLong("createdAtMs", System.currentTimeMillis())))
                val tagsJson = obj.optJSONArray("tags")
                val tags = buildList {
                    if (tagsJson != null) {
                        for (t in 0 until tagsJson.length()) {
                            tagsJson.optString(t).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
                add(
                    VaultFile(
                        id = obj.optString("id"),
                        userId = userId,
                        name = obj.optString("name"),
                        size = obj.optLong("size", 0L),
                        mimeType = obj.optString("mimeType", "application/octet-stream"),
                        category = obj.optString("category", FileCategory.DOCUMENTS.name),
                        folderId = obj.optString("folderId").takeIf { it.isNotBlank() && it != "null" },
                        tags = tags,
                        starred = obj.optBoolean("starred", false),
                        trashed = obj.optBoolean("trashed", false),
                        telegramFileId = obj.optString("telegramFileId"),
                        telegramMessageId = obj.optLong("telegramMessageId", 0L),
                        note = obj.optString("note"),
                        demoPreviewKey = obj.optString("demoPreviewKey").takeIf { it.isNotBlank() && it != "null" },
                        createdAt = ts,
                        updatedAt = ts
                    )
                )
            }
        }
    }
}
