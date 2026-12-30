package com.example.data

import com.example.core.AppConfig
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
import java.util.UUID

data class PendingSignupProfile(
    val fullName: String,
    val phone: String,
    val state: String,
    val area: String,
    val role: String,
    val category: String = "",
    val headline: String = "",
    val bio: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isGps: Boolean = false,
)

class MarketplaceRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

    private fun currentEmail(): String = auth.currentUser?.email.orEmpty()
    private fun currentDisplayName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: currentEmail().substringBefore("@").ifBlank { "Marketplace User" }

    private fun <T> Flow<T>.logAndRethrow(uid: String, path: String, op: OperationType): Flow<T> =
        catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val toLog = fsError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- USER ACCOUNT ---
    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap -> snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.GET)
        )
    }

    suspend fun ensureUserAccount(uid: String, signupProfile: PendingSignupProfile? = null): Result<Unit> {
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeRole = signupProfile?.role
                ?.takeIf { it in listOf("CUSTOMER", "PROVIDER", "BUSINESS_OWNER") }
                ?: "CUSTOMER"
            val roles = linkedSetOf("CUSTOMER", safeRole).toList()
            val chosenName = signupProfile?.fullName?.trim()?.take(100)?.takeIf { it.isNotBlank() }
                ?: currentDisplayName().take(100)
            val chosenPhone = signupProfile?.phone
                ?.let { AppConfig.formatNigerianPhone(it).take(30) }
                .orEmpty()
            val chosenLocation = signupProfile?.let {
                com.example.core.NigeriaLocations.formatLabel(it.area, it.state).trim().take(80)
            }?.takeIf { it.isNotBlank() } ?: AppConfig.abujaDistricts.first()

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to chosenName,
                    "email" to currentEmail().take(160),
                    "phone" to chosenPhone,
                    "location" to chosenLocation,
                    "role" to safeRole,
                    "roles" to roles,
                    "photoUrl" to auth.currentUser?.photoUrl?.toString().orEmpty().take(500),
                    "emailVerifiedFlag" to (auth.currentUser?.isEmailVerified == true),
                    "phoneVerifiedFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else if (signupProfile != null) {
                val existingRoles = (snap.get("roles") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.filter { it in listOf("CUSTOMER", "PROVIDER", "BUSINESS_OWNER") }
                    .orEmpty()
                val mergedRoles = (linkedSetOf("CUSTOMER") + existingRoles + safeRole).take(6).toList()
                val updatePayload = mutableMapOf<String, Any>(
                    "displayName" to chosenName,
                    "location" to chosenLocation,
                    "role" to safeRole,
                    "roles" to mergedRoles,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (chosenPhone.isNotBlank()) {
                    updatePayload["phone"] = chosenPhone
                }
                docRef.update(updatePayload).await()
            }

            // Automatically publish initial provider directory listing for Providers / Businesses
            if (signupProfile != null && safeRole in listOf("PROVIDER", "BUSINESS_OWNER") &&
                (signupProfile.headline.isNotBlank() || signupProfile.category.isNotBlank() || signupProfile.bio.isNotBlank())
            ) {
                val proRef = db.collection("providerProfiles").document(uid)
                val proSnap = proRef.get().await()
                val chosenCategory = signupProfile.category.trim().take(80).ifBlank { "Home Services" }
                val chosenHeadline = signupProfile.headline.trim().take(140)
                val chosenBio = signupProfile.bio.trim().take(600)
                val safeDisplayName = chosenName.let { if (it.length >= 2) it else "Marketplace Pro" }
                if (!proSnap.exists()) {
                    proRef.set(
                        mapOf(
                            "userId" to uid,
                            "displayName" to safeDisplayName,
                            "headline" to chosenHeadline,
                            "category" to chosenCategory,
                            "location" to chosenLocation.let { if (it.length >= 2) it else "Wuse II" },
                            "bio" to chosenBio,
                            "hourlyRateNgn" to 0L,
                            "rating" to 0.0,
                            "reviewCount" to 0L,
                            "completedJobs" to 0L,
                            "verificationStatus" to "UNVERIFIED",
                            "planTier" to "FREE",
                            "available" to true,
                            "portfolioLabels" to emptyList<String>(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        phone: String,
        location: String,
        activeRole: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val safeRole = if (activeRole in listOf("CUSTOMER", "PROVIDER", "BUSINESS_OWNER")) activeRole else "CUSTOMER"
            val formattedPhone = AppConfig.formatNigerianPhone(phone).take(30)
            val roles = mutableSetOf("CUSTOMER", safeRole).toList()
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to displayName.trim().take(100).ifBlank { currentDisplayName() },
                    "phone" to formattedPhone,
                    "location" to location.trim().take(80).ifBlank { "Wuse II" },
                    "role" to safeRole,
                    "roles" to roles,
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

    // --- PROVIDER PROFILES ---
    fun observeProviders(uid: String): Flow<List<ProviderProfile>> = flow {
        val path = "providerProfiles"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(ProviderProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun saveProviderProfile(
        displayName: String,
        headline: String,
        category: String,
        location: String,
        bio: String,
        hourlyRateNgn: Long,
        available: Boolean,
        requestVerification: Boolean,
        existing: ProviderProfile?,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "providerProfiles/$uid"
        return try {
            val docRef = db.collection("providerProfiles").document(uid)
            val safeRate = hourlyRateNgn.coerceIn(0L, 5_000_000L)
            if (existing == null || existing.createdAt == null) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName.trim().take(100).ifBlank { currentDisplayName() },
                    "headline" to headline.trim().take(140),
                    "category" to category.trim().take(80),
                    "location" to location.trim().take(80),
                    "bio" to bio.trim().take(600),
                    "hourlyRateNgn" to safeRate,
                    "rating" to 0.0,
                    "reviewCount" to 0L,
                    "completedJobs" to 0L,
                    "verificationStatus" to if (requestVerification) "IDENTITY_PENDING" else "UNVERIFIED",
                    "planTier" to "FREE",
                    "available" to available,
                    "portfolioLabels" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                val nextStatus = if (requestVerification && existing.verificationStatus == "UNVERIFIED") {
                    "IDENTITY_PENDING"
                } else {
                    existing.verificationStatus
                }
                docRef.update(
                    mapOf(
                        "displayName" to displayName.trim().take(100).ifBlank { existing.displayName },
                        "headline" to headline.trim().take(140),
                        "category" to category.trim().take(80),
                        "location" to location.trim().take(80),
                        "bio" to bio.trim().take(600),
                        "hourlyRateNgn" to safeRate,
                        "available" to available,
                        "verificationStatus" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- SERVICE LISTINGS ---
    fun observeServices(uid: String): Flow<List<ServiceListing>> = flow {
        val path = "services"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(ServiceListing::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun createService(
        title: String,
        category: String,
        subcategory: String,
        description: String,
        pricingMethod: String,
        priceNgn: Long,
        location: String,
        availability: String,
        providerName: String,
        verificationStatus: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("services").document()
        return try {
            val payload = mapOf(
                "providerId" to uid,
                "providerName" to providerName.trim().take(100).ifBlank { currentDisplayName() },
                "title" to title.trim().take(120),
                "category" to category.trim().take(80),
                "subcategory" to subcategory.trim().take(80),
                "description" to description.trim().take(1000),
                "pricingMethod" to if (pricingMethod in listOf("FIXED", "HOURLY", "QUOTE")) pricingMethod else "FIXED",
                "priceNgn" to priceNgn.coerceIn(0L, 50_000_000L),
                "location" to location.trim().take(80),
                "availability" to availability.trim().take(120).ifBlank { "Mon–Sat, 8:00 AM – 6:00 PM" },
                "rating" to 0.0,
                "reviewCount" to 0L,
                "verificationStatus" to verificationStatus.ifBlank { "UNVERIFIED" },
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleServiceActive(serviceId: String, active: Boolean): Result<Unit> {
        val path = "services/$serviceId"
        return try {
            requireUserId()
            db.collection("services").document(serviceId).update(
                mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteService(serviceId: String): Result<Unit> {
        val path = "services/$serviceId"
        return try {
            requireUserId()
            db.collection("services").document(serviceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- JOB REQUESTS ---
    fun observeMyJobs(uid: String): Flow<List<JobRequest>> = flow {
        val path = "jobRequests"
        emitAll(
            db.collection(path).whereEqualTo("customerId", uid).snapshots()
                .map { snap -> snap.toObjects(JobRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observeOpenJobs(uid: String): Flow<List<JobRequest>> = flow {
        val path = "jobRequests"
        emitAll(
            db.collection(path).whereIn("status", listOf("OPEN", "RECEIVING_OFFERS")).snapshots()
                .map { snap -> snap.toObjects(JobRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun createJobRequest(
        title: String,
        description: String,
        category: String,
        location: String,
        budgetMinNgn: Long,
        budgetMaxNgn: Long,
        preferredDate: String,
        preferredTime: String,
        requirements: String,
        saveAsDraft: Boolean,
        customerName: String,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("jobRequests").document()
        return try {
            val minB = budgetMinNgn.coerceIn(0L, 100_000_000L)
            val maxB = budgetMaxNgn.coerceAtLeast(minB).coerceIn(0L, 100_000_000L)
            val payload = mapOf(
                "customerId" to uid,
                "customerName" to customerName.trim().take(100).ifBlank { currentDisplayName() },
                "title" to title.trim().take(140),
                "description" to description.trim().take(1500),
                "category" to category.trim().take(80),
                "location" to location.trim().take(100),
                "budgetMinNgn" to minB,
                "budgetMaxNgn" to maxB,
                "preferredDate" to preferredDate.trim().take(40),
                "preferredTime" to preferredTime.trim().take(40),
                "requirements" to requirements.trim().take(600),
                "status" to if (saveAsDraft) "DRAFT" else "OPEN",
                "proposalCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- PROPOSALS ---
    fun observeCustomerProposals(uid: String): Flow<List<Proposal>> = flow {
        val path = "proposals"
        emitAll(
            db.collection(path).whereEqualTo("customerId", uid).snapshots()
                .map { snap -> snap.toObjects(Proposal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observeProviderProposals(uid: String): Flow<List<Proposal>> = flow {
        val path = "proposals"
        emitAll(
            db.collection(path).whereEqualTo("providerId", uid).snapshots()
                .map { snap -> snap.toObjects(Proposal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun submitProposal(
        job: JobRequest,
        providerName: String,
        proposedPriceNgn: Long,
        estimatedTime: String,
        solutionDescription: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val propRef = db.collection("proposals").document()
        return try {
            val payload = mapOf(
                "jobId" to job.id,
                "customerId" to job.customerId,
                "providerId" to uid,
                "providerName" to providerName.trim().take(100).ifBlank { currentDisplayName() },
                "proposedPriceNgn" to proposedPriceNgn.coerceIn(0L, 100_000_000L),
                "estimatedTime" to estimatedTime.trim().take(80).ifBlank { "1 day" },
                "solutionDescription" to solutionDescription.trim().take(1000),
                "rating" to 0.0,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            propRef.set(payload).await()
            db.collection("jobRequests").document(job.id).update(
                mapOf(
                    "status" to "RECEIVING_OFFERS",
                    "proposalCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("notifications").document().set(
                mapOf(
                    "userId" to job.customerId,
                    "title" to "New quote received",
                    "body" to "${providerName.ifBlank { "A provider" }} quoted ${AppConfig.formatNgn(proposedPriceNgn)} for ${job.title}.",
                    "type" to "PROPOSAL",
                    "relatedId" to job.id,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, propRef.path)
            Result.failure(e)
        }
    }

    suspend fun acceptProposal(
        proposal: Proposal,
        job: JobRequest,
        commissionPercent: Int,
        customerName: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("proposals").document(proposal.id).update(
                mapOf("status" to "ACCEPTED", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            db.collection("jobRequests").document(job.id).update(
                mapOf(
                    "status" to "ACCEPTED",
                    "acceptedProposalId" to proposal.id,
                    "acceptedProviderId" to proposal.providerId,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            val comm = AppConfig.calculateCommissionNgn(proposal.proposedPriceNgn, commissionPercent)
            db.collection("bookings").document().set(
                mapOf(
                    "customerId" to uid,
                    "customerName" to customerName.take(100),
                    "providerId" to proposal.providerId,
                    "providerName" to proposal.providerName.take(100),
                    "serviceTitle" to job.title.take(140),
                    "pricingMethod" to "QUOTE",
                    "amountNgn" to proposal.proposedPriceNgn,
                    "commissionNgn" to comm,
                    "location" to job.location.take(120),
                    "scheduledDate" to job.preferredDate.ifBlank { "Flexible" },
                    "scheduledTime" to job.preferredTime.ifBlank { "TBD" },
                    "bookingType" to "QUOTE",
                    "notes" to proposal.solutionDescription.take(600),
                    "status" to "PENDING",
                    "paymentStatus" to "UNPAID",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "proposals/${proposal.id}")
            Result.failure(e)
        }
    }

    suspend fun rejectProposal(proposalId: String): Result<Unit> = try {
        requireUserId()
        db.collection("proposals").document(proposalId).update(
            mapOf("status" to "REJECTED", "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "proposals/$proposalId")
        Result.failure(e)
    }

    // --- BOOKINGS ---
    fun observeCustomerBookings(uid: String): Flow<List<Booking>> = flow {
        val path = "bookings"
        emitAll(
            db.collection(path).whereEqualTo("customerId", uid).snapshots()
                .map { snap -> snap.toObjects(Booking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observeProviderBookings(uid: String): Flow<List<Booking>> = flow {
        val path = "bookings"
        emitAll(
            db.collection(path).whereEqualTo("providerId", uid).snapshots()
                .map { snap -> snap.toObjects(Booking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun createBooking(
        service: ServiceListing,
        customerName: String,
        location: String,
        scheduledDate: String,
        scheduledTime: String,
        bookingType: String,
        notes: String,
        commissionPercent: Int,
        payNowSandbox: Boolean,
        gateway: String,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("bookings").document()
        return try {
            val comm = AppConfig.calculateCommissionNgn(service.priceNgn, commissionPercent)
            val txRef = if (payNowSandbox) "SBX-${gateway.take(2)}-${UUID.randomUUID().toString().take(8).uppercase()}" else ""
            val payload = mutableMapOf<String, Any>(
                "customerId" to uid,
                "customerName" to customerName.take(100),
                "providerId" to service.providerId,
                "providerName" to service.providerName.take(100),
                "serviceId" to service.id,
                "serviceTitle" to service.title.take(140),
                "pricingMethod" to service.pricingMethod,
                "amountNgn" to service.priceNgn,
                "commissionNgn" to comm,
                "location" to location.trim().take(120),
                "scheduledDate" to scheduledDate.trim().take(40).ifBlank { "Today" },
                "scheduledTime" to scheduledTime.trim().take(40).ifBlank { "10:00 AM" },
                "bookingType" to if (bookingType in listOf("SCHEDULED", "IMMEDIATE", "QUOTE")) bookingType else "SCHEDULED",
                "notes" to notes.trim().take(600),
                "status" to "PENDING",
                "paymentStatus" to if (payNowSandbox) "SANDBOX_PAID" else "UNPAID",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (txRef.isNotBlank()) payload["paymentRef"] = txRef
            docRef.set(payload).await()

            if (payNowSandbox) {
                db.collection("payments").document().set(
                    mapOf(
                        "userId" to uid,
                        "payeeId" to service.providerId,
                        "orderType" to "BOOKING",
                        "referenceId" to docRef.id,
                        "transactionRef" to txRef,
                        "gateway" to if (gateway in listOf("PAYSTACK", "FLUTTERWAVE")) gateway else "PAYSTACK",
                        "amountNgn" to service.priceNgn,
                        "commissionNgn" to comm,
                        "netAmountNgn" to (service.priceNgn - comm).coerceAtLeast(0L),
                        "currency" to "NGN",
                        "mode" to "SANDBOX",
                        "status" to "SANDBOX_COMPLETED",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateBookingStatus(bookingId: String, status: String): Result<Unit> = try {
        requireUserId()
        db.collection("bookings").document(bookingId).update(
            mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "bookings/$bookingId")
        Result.failure(e)
    }

    // --- REVIEWS ---
    fun observeReviews(uid: String): Flow<List<Review>> = flow {
        val path = "reviews"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(Review::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun submitReview(providerId: String, bookingId: String, rating: Long, comment: String, customerName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("reviews").document()
        return try {
            docRef.set(
                mapOf(
                    "customerId" to uid,
                    "customerName" to customerName.take(100),
                    "providerId" to providerId,
                    "bookingId" to bookingId,
                    "rating" to rating.coerceIn(1L, 5L),
                    "comment" to comment.trim().take(800),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }
}
