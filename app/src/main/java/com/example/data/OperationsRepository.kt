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

class OperationsRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")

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

    // --- BUSINESS PORTAL ---
    fun observeMyBusinesses(uid: String): Flow<List<BusinessOrg>> = flow {
        val path = "businesses"
        emitAll(
            db.collection(path).whereArrayContains("memberUids", uid).snapshots()
                .map { snap -> snap.toObjects(BusinessOrg::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun createBusiness(
        name: String,
        category: String,
        location: String,
        description: String,
        cacNumber: String,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("businesses").document()
        return try {
            docRef.set(
                mapOf(
                    "ownerId" to uid,
                    "name" to name.trim().take(120),
                    "category" to category.trim().take(80),
                    "location" to location.trim().take(80),
                    "description" to description.trim().take(800),
                    "cacNumber" to cacNumber.trim().take(40),
                    "verificationStatus" to "BUSINESS_PENDING",
                    "planTier" to "BUSINESS",
                    "memberUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    fun observeBusinessEmployees(uid: String): Flow<List<BusinessEmployee>> = flow {
        val path = "businessEmployees"
        emitAll(
            db.collection(path).whereEqualTo("ownerId", uid).snapshots()
                .map { snap -> snap.toObjects(BusinessEmployee::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun inviteEmployee(businessId: String, name: String, email: String, roleTitle: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("businessEmployees").document()
        return try {
            docRef.set(
                mapOf(
                    "businessId" to businessId,
                    "ownerId" to uid,
                    "employeeName" to name.trim().take(100),
                    "employeeEmail" to email.trim().take(160),
                    "roleTitle" to roleTitle.trim().take(60),
                    "status" to "INVITED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    // --- FOOD MODULE ---
    fun observeRestaurants(uid: String): Flow<List<FoodRestaurant>> = flow {
        val path = "foodRestaurants"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(FoodRestaurant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observeFoodMenus(uid: String): Flow<List<FoodMenuItem>> = flow {
        val path = "foodMenus"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(FoodMenuItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observeMyFoodOrders(uid: String): Flow<List<FoodOrder>> = flow {
        val path = "foodOrders"
        emitAll(
            db.collection(path).whereEqualTo("customerId", uid).snapshots()
                .map { snap -> snap.toObjects(FoodOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun placeFoodOrder(
        restaurant: FoodRestaurant,
        itemsSummary: String,
        itemCount: Int,
        subtotalNgn: Long,
        deliveryAddress: String,
        customerName: String,
        gateway: String,
        commissionPercent: Int,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("foodOrders").document()
        return try {
            val total = subtotalNgn + restaurant.deliveryFeeNgn
            val txRef = "SBX-FD-${UUID.randomUUID().toString().take(8).uppercase()}"
            docRef.set(
                mapOf(
                    "customerId" to uid,
                    "customerName" to customerName.take(100),
                    "restaurantId" to restaurant.id,
                    "restaurantName" to restaurant.name.take(120),
                    "ownerId" to restaurant.ownerId,
                    "itemsSummary" to itemsSummary.take(600),
                    "itemCount" to itemCount.coerceIn(1, 100).toLong(),
                    "subtotalNgn" to subtotalNgn,
                    "deliveryFeeNgn" to restaurant.deliveryFeeNgn,
                    "totalNgn" to total,
                    "deliveryAddress" to deliveryAddress.trim().take(200),
                    "status" to "PENDING",
                    "paymentStatus" to "SANDBOX_PAID",
                    "paymentRef" to txRef,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            val comm = AppConfig.calculateCommissionNgn(subtotalNgn, commissionPercent)
            db.collection("payments").document().set(
                mapOf(
                    "userId" to uid,
                    "payeeId" to restaurant.ownerId,
                    "orderType" to "FOOD_ORDER",
                    "referenceId" to docRef.id,
                    "transactionRef" to txRef,
                    "gateway" to if (gateway in listOf("PAYSTACK", "FLUTTERWAVE")) gateway else "PAYSTACK",
                    "amountNgn" to total,
                    "commissionNgn" to comm,
                    "netAmountNgn" to (total - comm).coerceAtLeast(0L),
                    "currency" to "NGN",
                    "mode" to "SANDBOX",
                    "status" to "SANDBOX_COMPLETED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- DELIVERY MODULE ---
    fun observeMyDeliveries(uid: String): Flow<List<DeliveryRequest>> = flow {
        val path = "deliveryRequests"
        emitAll(
            db.collection(path).whereEqualTo("customerId", uid).snapshots()
                .map { snap -> snap.toObjects(DeliveryRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observePendingDeliveries(uid: String): Flow<List<DeliveryRequest>> = flow {
        val path = "deliveryRequests"
        emitAll(
            db.collection(path).whereEqualTo("status", "PENDING").snapshots()
                .map { snap -> snap.toObjects(DeliveryRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun createDeliveryRequest(
        pickupAddress: String,
        dropoffAddress: String,
        parcelDescription: String,
        customerName: String,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("deliveryRequests").document()
        return try {
            val estFee = AppConfig.estimateDeliveryFeeNgn(pickupAddress, dropoffAddress)
            docRef.set(
                mapOf(
                    "customerId" to uid,
                    "customerName" to customerName.take(100),
                    "pickupAddress" to pickupAddress.trim().take(200),
                    "dropoffAddress" to dropoffAddress.trim().take(200),
                    "parcelDescription" to parcelDescription.trim().take(400),
                    "distanceZone" to if (estFee <= 1500L) "Same Abuja District" else "Cross-District Abuja",
                    "estimatedFeeNgn" to estFee,
                    "status" to "PENDING",
                    "paymentStatus" to "UNPAID",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun acceptDelivery(deliveryId: String, riderName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("deliveryRequests").document(deliveryId).update(
                mapOf(
                    "riderId" to uid,
                    "riderName" to riderName.take(100),
                    "status" to "ACCEPTED",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "deliveryRequests/$deliveryId")
            Result.failure(e)
        }
    }

    suspend fun updateDeliveryStatus(deliveryId: String, status: String): Result<Unit> = try {
        requireUserId()
        db.collection("deliveryRequests").document(deliveryId).update(
            mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "deliveryRequests/$deliveryId")
        Result.failure(e)
    }

    // --- CONVERSATIONS & MESSAGES ---
    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        val path = "conversations"
        emitAll(
            db.collection(path).whereArrayContains("participantIds", uid).snapshots()
                .map { snap -> snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observeMessages(uid: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun startConversation(
        otherUserId: String,
        otherUserName: String,
        myName: String,
        subject: String,
        initialText: String,
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val convRef = db.collection("conversations").document()
        return try {
            val participants = listOf(uid, otherUserId).distinct()
            val names = mapOf(uid to myName.take(80), otherUserId to otherUserName.take(80))
            convRef.set(
                mapOf(
                    "participantIds" to participants,
                    "participantNames" to names,
                    "subject" to subject.trim().take(140).ifBlank { "Service Inquiry" },
                    "lastMessage" to initialText.trim().take(500),
                    "lastSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (initialText.isNotBlank()) {
                convRef.collection("messages").document().set(
                    mapOf(
                        "conversationId" to convRef.id,
                        "participantIds" to participants,
                        "senderId" to uid,
                        "senderName" to myName.take(100),
                        "text" to initialText.trim().take(1500),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(convRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(conv: Conversation, senderName: String, text: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (text.isBlank()) return Result.success(Unit)
        val msgRef = db.collection("conversations").document(conv.id).collection("messages").document()
        return try {
            val clean = text.trim().take(1500)
            msgRef.set(
                mapOf(
                    "conversationId" to conv.id,
                    "participantIds" to conv.participantIds,
                    "senderId" to uid,
                    "senderName" to senderName.take(100),
                    "text" to clean,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            db.collection("conversations").document(conv.id).update(
                mapOf(
                    "lastMessage" to clean.take(500),
                    "lastSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    // --- PAYMENTS, PAYOUTS, NOTIFICATIONS, DISPUTES, SUBS, SETTINGS ---
    fun observeMyPayments(uid: String): Flow<List<PaymentRecord>> = flow {
        val path = "payments"
        emitAll(
            db.collection(path).whereEqualTo("userId", uid).snapshots()
                .map { snap -> snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observeMyPayouts(uid: String): Flow<List<PayoutRecord>> = flow {
        val path = "payouts"
        emitAll(
            db.collection(path).whereEqualTo("providerId", uid).snapshots()
                .map { snap -> snap.toObjects(PayoutRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun requestPayout(amountNgn: Long, bankLabel: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("payouts").document()
        return try {
            ref.set(
                mapOf(
                    "providerId" to uid,
                    "amountNgn" to amountNgn.coerceIn(100L, 100_000_000L),
                    "bankLabel" to bankLabel.trim().take(120),
                    "reference" to "PYT-${UUID.randomUUID().toString().take(8).uppercase()}",
                    "status" to "PENDING",
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> = flow {
        val path = "notifications"
        emitAll(
            db.collection(path).whereEqualTo("userId", uid).snapshots()
                .map { snap -> snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun markNotificationRead(id: String): Result<Unit> = try {
        requireUserId()
        db.collection("notifications").document(id).update(mapOf("read" to true)).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "notifications/$id")
        Result.failure(e)
    }

    suspend fun submitDispute(againstId: String, relatedType: String, relatedId: String, reason: String, details: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("disputes").document()
        return try {
            ref.set(
                mapOf(
                    "reporterId" to uid,
                    "againstId" to againstId.ifBlank { "platform" },
                    "relatedType" to relatedType.take(40),
                    "relatedId" to relatedId.take(128),
                    "reason" to reason.trim().take(120),
                    "details" to details.trim().take(1000),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    fun observeMyDisputes(uid: String): Flow<List<Dispute>> = flow {
        val path = "disputes"
        emitAll(
            db.collection(path).whereEqualTo("reporterId", uid).snapshots()
                .map { snap -> snap.toObjects(Dispute::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    suspend fun selectSubscriptionPlan(planTier: String, priceNgn: Long): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val safeTier = if (planTier in listOf("FREE", "PROFESSIONAL", "BUSINESS")) planTier else "FREE"
            db.collection("subscriptions").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "planTier" to safeTier,
                    "priceNgn" to priceNgn.coerceIn(0L, 5_000_000L),
                    "status" to if (safeTier == "FREE") "ACTIVE" else "SANDBOX_ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "subscriptions/$uid")
            Result.failure(e)
        }
    }

    fun observePromotions(uid: String): Flow<List<Promotion>> = flow {
        val path = "promotions"
        emitAll(
            db.collection(path).snapshots()
                .map { snap -> snap.toObjects(Promotion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logAndRethrow(uid, path, OperationType.LIST)
        )
    }

    fun observePlatformSettings(uid: String): Flow<PlatformSettings> = flow {
        val path = "platformSettings/global"
        emitAll(
            db.collection("platformSettings").document("global").snapshots()
                .map { snap ->
                    snap.toObject(PlatformSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: PlatformSettings()
                }
                .logAndRethrow(uid, path, OperationType.GET)
        )
    }

    suspend fun updatePlatformSettings(
        brandName: String,
        city: String,
        commissionPercent: Long,
        proPlanNgn: Long,
        businessPlanNgn: Long,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("platformSettings").document("global").set(
                mapOf(
                    "brandName" to brandName.trim().take(60),
                    "city" to city.trim().take(60),
                    "commissionPercent" to commissionPercent.coerceIn(0L, 50L),
                    "proPlanNgn" to proPlanNgn.coerceIn(0L, 5_000_000L),
                    "businessPlanNgn" to businessPlanNgn.coerceIn(0L, 10_000_000L),
                    "paymentMode" to "SANDBOX",
                    "supportEmail" to "support@servicemarketplace.ng",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            logAudit(uid, "UPDATE_SETTINGS", "platformSettings", "global", "Updated commission to $commissionPercent%")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "platformSettings/global")
            Result.failure(e)
        }
    }

    suspend fun verifyProviderAsAdmin(providerId: String, status: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("providerProfiles").document(providerId).update(
                mapOf("verificationStatus" to status, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logAudit(uid, "VERIFY_PROVIDER", "providerProfiles", providerId, "Set status to $status")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "providerProfiles/$providerId")
            Result.failure(e)
        }
    }

    suspend fun seedPilotAbujaData(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            // Explicitly labeled development/pilot seed invoked by Admin only.
            db.collection("platformSettings").document("global").set(
                mapOf(
                    "brandName" to AppConfig.DEFAULT_BRAND_NAME,
                    "city" to AppConfig.DEFAULT_CITY,
                    "commissionPercent" to AppConfig.DEFAULT_COMMISSION_PERCENT.toLong(),
                    "proPlanNgn" to AppConfig.DEFAULT_PRO_PLAN_NGN,
                    "businessPlanNgn" to AppConfig.DEFAULT_BUSINESS_PLAN_NGN,
                    "paymentMode" to "SANDBOX",
                    "supportEmail" to "support@servicemarketplace.ng",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val promoRef = db.collection("promotions").document("pilot_welcome")
            promoRef.set(
                mapOf(
                    "title" to "Abuja Pilot Launch Offer",
                    "description" to "Zero booking fee on your first home repair or dispatch delivery across Wuse II, Gwarinpa & Maitama.",
                    "discountLabel" to "PILOT",
                    "category" to "Home Services",
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val r1 = db.collection("foodRestaurants").document("pilot_bukka_wuse")
            r1.set(
                mapOf(
                    "ownerId" to uid,
                    "name" to "Zuma Grill & Kitchen (Pilot)",
                    "cuisine" to "Nigerian & Suya",
                    "location" to "Wuse II, Abuja",
                    "deliveryFeeNgn" to 1500L,
                    "etaMinutes" to 30L,
                    "rating" to 4.8,
                    "openNow" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            db.collection("foodMenus").document("pilot_jollof").set(
                mapOf(
                    "restaurantId" to r1.id,
                    "ownerId" to uid,
                    "name" to "Smoky Party Jollof & Beef Suya",
                    "category" to "Mains",
                    "description" to "Firewood-style jollof rice with spiced beef suya and sweet dodo.",
                    "priceNgn" to 6500L,
                    "available" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            db.collection("foodMenus").document("pilot_egusi").set(
                mapOf(
                    "restaurantId" to r1.id,
                    "ownerId" to uid,
                    "name" to "Egusi Soup & Pounded Yam",
                    "category" to "Local",
                    "description" to "Rich melon soup with assorted meat and fresh pounded yam.",
                    "priceNgn" to 7200L,
                    "available" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            logAudit(uid, "SEED_PILOT", "platform", "abuja", "Seeded pilot Abuja restaurant, menu, promo & settings")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "pilot_seed")
            Result.failure(e)
        }
    }

    private suspend fun logAudit(actorId: String, action: String, targetType: String, targetId: String, summary: String) {
        try {
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorId" to actorId,
                    "actorEmail" to auth.currentUser?.email.orEmpty().take(160),
                    "action" to action.take(80),
                    "targetType" to targetType.take(60),
                    "targetId" to targetId.take(128),
                    "summary" to summary.take(400),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-blocking audit failure
        }
    }
}
