package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private fun <T> Flow<T>.guard(uid: String, path: String): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val toLog = fsError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, OperationType.LIST, path)
            }
            throw error
        }

    fun observeAllUsers(uid: String): Flow<List<UserAccount>> = flow {
        emitAll(
            db.collection("users").snapshots()
                .map { it.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guard(uid, "users")
        )
    }

    fun observeAllBookings(uid: String): Flow<List<Booking>> = flow {
        emitAll(
            db.collection("bookings").snapshots()
                .map { it.toObjects(Booking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guard(uid, "bookings")
        )
    }

    fun observeAllDisputes(uid: String): Flow<List<Dispute>> = flow {
        emitAll(
            db.collection("disputes").snapshots()
                .map { it.toObjects(Dispute::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guard(uid, "disputes")
        )
    }

    fun observeAllPayments(uid: String): Flow<List<PaymentRecord>> = flow {
        emitAll(
            db.collection("payments").snapshots()
                .map { it.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .guard(uid, "payments")
        )
    }

    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> = flow {
        emitAll(
            db.collection("auditLogs").snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .guard(uid, "auditLogs")
        )
    }

    suspend fun resolveDispute(disputeId: String, status: String, resolution: String): Result<Unit> = try {
        db.collection("disputes").document(disputeId).update(
            mapOf(
                "status" to status,
                "resolution" to resolution.trim().take(600),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "disputes/$disputeId")
        Result.failure(e)
    }
}
