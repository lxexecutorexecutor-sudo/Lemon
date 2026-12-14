package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class MemberStats(
    val totalMembers: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class MembersRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing Firestore."
        }
        return uid
    }

    fun observeTotalMembers(): Flow<Long> = flow {
        val uid = requireUserId()
        val path = "$COLLECTION_STATS/$DOC_MEMBERS"
        emitAll(
            db.collection(COLLECTION_STATS)
                .document(DOC_MEMBERS)
                .snapshots()
                .map { snapshot ->
                    val stats = snapshot.toObject(
                        MemberStats::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    snapshot.getLong("totalMembers") ?: stats?.totalMembers ?: 0L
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

    suspend fun recordMemberEntry(): Result<Unit> {
        var currentPath = COLLECTION_MEMBERS
        return try {
            val uid = requireUserId()
            require(uid.length in 1..128 && ID_REGEX.matches(uid)) {
                "Invalid member UID format"
            }
            val memberRef = db.collection(COLLECTION_MEMBERS).document(uid)
            val statsRef = db.collection(COLLECTION_STATS).document(DOC_MEMBERS)
            currentPath = memberRef.path

            db.runTransaction { transaction ->
                val memberSnap = transaction.get(memberRef)
                val statsSnap = transaction.get(statsRef)
                if (!memberSnap.exists()) {
                    transaction.set(
                        memberRef,
                        mapOf(
                            "userId" to uid,
                            "joinedAt" to FieldValue.serverTimestamp(),
                            "lastSeenAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (!statsSnap.exists()) {
                        transaction.set(
                            statsRef,
                            mapOf(
                                "totalMembers" to 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        val existingTotal = statsSnap.getLong("totalMembers") ?: 0L
                        transaction.update(
                            statsRef,
                            mapOf(
                                "totalMembers" to (existingTotal + 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else {
                    transaction.update(
                        memberRef,
                        mapOf("lastSeenAt" to FieldValue.serverTimestamp())
                    )
                }
                Unit
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    companion object {
        const val COLLECTION_MEMBERS = "members"
        const val COLLECTION_STATS = "app_stats"
        const val DOC_MEMBERS = "members"
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
