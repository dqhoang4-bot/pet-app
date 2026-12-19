package com.pethealth.passport.data.remote

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.tasks.await

data class RemoteDocument(
    val id: String,
    val data: Map<String, Any?>
)

data class RemoteFilter(
    val field: String,
    val value: Any
)

interface RemoteSyncApi {
    val isAvailable: Boolean
    val currentUid: String?

    suspend fun pushProfile(uid: String, displayName: String): Result<Unit>
    suspend fun setDocument(path: String, data: Map<String, Any?>): Result<Unit>
    suspend fun deleteDocument(path: String): Result<Unit>
    suspend fun getDocument(path: String): Result<RemoteDocument?>
    suspend fun queryCollection(
        collection: String,
        filters: List<RemoteFilter> = emptyList(),
        orderBy: String? = null,
        descending: Boolean = true,
        limit: Long = 100
    ): Result<List<RemoteDocument>>
    suspend fun getSubCollection(path: String, limit: Long = 100): Result<List<RemoteDocument>>
    suspend fun incrementPostCounter(postRemoteId: String, field: String, delta: Int): Result<Unit>
}

class FirebaseRemoteSyncApi(
    context: Context?
) : RemoteSyncApi {

    private val configured: Boolean by lazy {
        val ctx = context ?: return@lazy false
        runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false)
    }

    override val isAvailable: Boolean
        get() = configured && runCatching {
            val auth = FirebaseAuth.getInstance()
            auth.currentUser != null
        }.getOrDefault(false)

    override val currentUid: String?
        get() = if (!configured) null else runCatching {
            FirebaseAuth.getInstance().currentUser?.uid
        }.getOrNull()

    private fun firestoreOrNull(): FirebaseFirestore? = if (!configured) null else runCatching {
        FirebaseFirestore.getInstance()
    }.getOrNull()

    override suspend fun pushProfile(uid: String, displayName: String): Result<Unit> =
        write("users/$uid", mapOf(
            "displayName" to displayName.trim().ifEmpty { "Pet lover" },
            "updatedAt" to System.currentTimeMillis()
        ))

    override suspend fun setDocument(path: String, data: Map<String, Any?>): Result<Unit> =
        write(path, data)

    private suspend fun write(path: String, data: Map<String, Any?>): Result<Unit> {
        val db = firestoreOrNull() ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
        if (currentUid == null) return Result.failure(IllegalStateException("Chưa đăng nhập"))
        return runCatching {
            db.document(path).set(data, SetOptions.merge()).await()
        }
    }

    override suspend fun deleteDocument(path: String): Result<Unit> {
        val db = firestoreOrNull() ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
        if (currentUid == null) return Result.failure(IllegalStateException("Chưa đăng nhập"))
        return runCatching { db.document(path).delete().await() }
    }

    override suspend fun getDocument(path: String): Result<RemoteDocument?> {
        val db = firestoreOrNull() ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
        if (currentUid == null) return Result.failure(IllegalStateException("Chưa đăng nhập"))
        return runCatching {
            val snapshot = db.document(path).get().await()
            if (!snapshot.exists()) null else RemoteDocument(snapshot.id, snapshot.data.orEmpty())
        }
    }

    override suspend fun queryCollection(
        collection: String,
        filters: List<RemoteFilter>,
        orderBy: String?,
        descending: Boolean,
        limit: Long
    ): Result<List<RemoteDocument>> {
        val db = firestoreOrNull() ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
        if (currentUid == null) return Result.failure(IllegalStateException("Chưa đăng nhập"))
        return runCatching {
            var query: com.google.firebase.firestore.Query = db.collection(collection)
            filters.forEach { filter -> query = query.whereEqualTo(filter.field, filter.value) }
            if (orderBy != null) {
                query = query.orderBy(
                    orderBy,
                    if (descending) {
                        com.google.firebase.firestore.Query.Direction.DESCENDING
                    } else {
                        com.google.firebase.firestore.Query.Direction.ASCENDING
                    }
                )
            }
            query.limit(limit).get().await().documents.map { doc ->
                RemoteDocument(doc.id, doc.data.orEmpty())
            }
        }
    }

    override suspend fun getSubCollection(path: String, limit: Long): Result<List<RemoteDocument>> {
        val db = firestoreOrNull() ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
        if (currentUid == null) return Result.failure(IllegalStateException("Chưa đăng nhập"))
        return runCatching {
            val ref: CollectionReference = collectionRef(db, path)
            ref.limit(limit).get().await().documents.map { doc ->
                RemoteDocument(doc.id, doc.data.orEmpty())
            }
        }
    }

    override suspend fun incrementPostCounter(
        postRemoteId: String,
        field: String,
        delta: Int
    ): Result<Unit> {
        if (field != "likeCount" && field != "commentCount") {
            return Result.failure(IllegalArgumentException("Unsupported counter $field"))
        }
        val db = firestoreOrNull() ?: return Result.failure(IllegalStateException("Firebase chưa được cấu hình"))
        if (currentUid == null) return Result.failure(IllegalStateException("Chưa đăng nhập"))
        return runCatching {
            val ref = db.document("posts/$postRemoteId")
            db.runTransaction { transaction: Transaction ->
                val snapshot = transaction.get(ref)
                if (!snapshot.exists()) {
                    null
                } else if (snapshot.getString("visibility") != "public") {
                    null
                } else {
                    val current = snapshot.getLong(field)?.toInt() ?: 0
                    val next = (current + delta).coerceAtLeast(0)
                    transaction.update(ref, field, next)
                    null
                }
            }.await()
            Unit
        }
    }

    private fun collectionRef(db: FirebaseFirestore, path: String): CollectionReference {
        val parts = path.split("/").filter { it.isNotBlank() }
        require(parts.isNotEmpty()) { "Collection path is empty" }
        var ref: CollectionReference = db.collection(parts[0])
        var index = 1
        while (index + 1 < parts.size) {
            ref = ref.document(parts[index]).collection(parts[index + 1])
            index += 2
        }
        return ref
    }
}

fun Map<String, Any?>.remoteString(key: String, default: String = ""): String =
    (this[key] as? String) ?: default

fun Map<String, Any?>.remoteLong(key: String, default: Long = 0L): Long =
    when (val value = this[key]) {
        is Number -> value.toLong()
        is com.google.firebase.Timestamp -> value.toDate().time
        else -> default
    }

fun Map<String, Any?>.remoteBool(key: String, default: Boolean = false): Boolean =
    (this[key] as? Boolean) ?: default

fun Map<String, Any?>.remoteStringList(key: String): List<String> =
    (this[key] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
