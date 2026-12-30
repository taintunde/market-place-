package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String = "",
    val location: String = "Wuse II",
    val role: String = "CUSTOMER",
    val roles: List<String> = listOf("CUSTOMER"),
    val photoUrl: String = "",
    val emailVerifiedFlag: Boolean = false,
    val phoneVerifiedFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ProviderProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val headline: String = "",
    val category: String = "Home Services",
    val location: String = "Wuse II",
    val bio: String = "",
    val hourlyRateNgn: Long = 0L,
    val rating: Double = 0.0,
    val reviewCount: Long = 0L,
    val completedJobs: Long = 0L,
    val verificationStatus: String = "UNVERIFIED",
    val planTier: String = "FREE",
    val businessId: String = "",
    val available: Boolean = true,
    val portfolioLabels: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BusinessOrg(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val category: String = "Home Services",
    val location: String = "Wuse II",
    val description: String = "",
    val cacNumber: String = "",
    val verificationStatus: String = "BUSINESS_PENDING",
    val planTier: String = "BUSINESS",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BusinessEmployee(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val employeeEmail: String = "",
    val employeeName: String = "",
    val roleTitle: String = "Technician",
    val status: String = "INVITED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ServiceListing(
    @DocumentId val id: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val businessId: String = "",
    val title: String = "",
    val category: String = "Home Services",
    val subcategory: String = "Plumbing",
    val description: String = "",
    val pricingMethod: String = "FIXED",
    val priceNgn: Long = 0L,
    val location: String = "Wuse II",
    val availability: String = "Mon–Sat, 8:00 AM – 6:00 PM",
    val rating: Double = 0.0,
    val reviewCount: Long = 0L,
    val verificationStatus: String = "UNVERIFIED",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class JobRequest(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "Home Services",
    val location: String = "Wuse II",
    val budgetMinNgn: Long = 0L,
    val budgetMaxNgn: Long = 0L,
    val preferredDate: String = "",
    val preferredTime: String = "",
    val requirements: String = "",
    val status: String = "OPEN",
    val acceptedProposalId: String = "",
    val acceptedProviderId: String = "",
    val proposalCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Proposal(
    @DocumentId val id: String = "",
    val jobId: String = "",
    val customerId: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val proposedPriceNgn: Long = 0L,
    val estimatedTime: String = "",
    val solutionDescription: String = "",
    val rating: Double = 0.0,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Booking(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val providerId: String = "",
    val providerName: String = "",
    val serviceId: String = "",
    val serviceTitle: String = "",
    val pricingMethod: String = "FIXED",
    val amountNgn: Long = 0L,
    val commissionNgn: Long = 0L,
    val location: String = "Wuse II",
    val scheduledDate: String = "",
    val scheduledTime: String = "",
    val bookingType: String = "SCHEDULED",
    val notes: String = "",
    val status: String = "PENDING",
    val paymentStatus: String = "UNPAID",
    val paymentRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FoodRestaurant(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val cuisine: String = "Nigerian",
    val location: String = "Wuse II",
    val deliveryFeeNgn: Long = 1500L,
    val etaMinutes: Long = 35L,
    val rating: Double = 0.0,
    val openNow: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FoodMenuItem(
    @DocumentId val id: String = "",
    val restaurantId: String = "",
    val ownerId: String = "",
    val name: String = "",
    val category: String = "Mains",
    val description: String = "",
    val priceNgn: Long = 0L,
    val available: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FoodOrder(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val restaurantId: String = "",
    val restaurantName: String = "",
    val ownerId: String = "",
    val itemsSummary: String = "",
    val itemCount: Long = 1L,
    val subtotalNgn: Long = 0L,
    val deliveryFeeNgn: Long = 0L,
    val totalNgn: Long = 0L,
    val deliveryAddress: String = "",
    val status: String = "PENDING",
    val paymentStatus: String = "UNPAID",
    val paymentRef: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DeliveryRequest(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val riderId: String = "",
    val riderName: String = "",
    val pickupAddress: String = "",
    val dropoffAddress: String = "",
    val parcelDescription: String = "",
    val distanceZone: String = "Abuja Metro",
    val estimatedFeeNgn: Long = 1500L,
    val status: String = "PENDING",
    val paymentStatus: String = "UNPAID",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val subject: String = "",
    val relatedId: String = "",
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val participantIds: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val payeeId: String = "",
    val orderType: String = "BOOKING",
    val referenceId: String = "",
    val transactionRef: String = "",
    val gateway: String = "PAYSTACK",
    val amountNgn: Long = 0L,
    val commissionNgn: Long = 0L,
    val netAmountNgn: Long = 0L,
    val currency: String = "NGN",
    val mode: String = "SANDBOX",
    val status: String = "SANDBOX_COMPLETED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PayoutRecord(
    @DocumentId val id: String = "",
    val providerId: String = "",
    val amountNgn: Long = 0L,
    val bankLabel: String = "",
    val reference: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Review(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val providerId: String = "",
    val bookingId: String = "",
    val rating: Long = 5L,
    val comment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = "SYSTEM",
    val relatedId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Dispute(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val againstId: String = "",
    val relatedType: String = "BOOKING",
    val relatedId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "OPEN",
    val resolution: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SubscriptionRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planTier: String = "FREE",
    val priceNgn: Long = 0L,
    val status: String = "SANDBOX_ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Promotion(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val discountLabel: String = "",
    val category: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PlatformSettings(
    @DocumentId val id: String = "",
    val brandName: String = "Service Marketplace",
    val city: String = "Abuja, Nigeria",
    val commissionPercent: Long = 12L,
    val proPlanNgn: Long = 8500L,
    val businessPlanNgn: Long = 25000L,
    val paymentMode: String = "SANDBOX",
    val supportEmail: String = "support@servicemarketplace.ng",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
data class SmartDiscoveryResult(
    val interpretedSummary: String = "",
    val category: String = "Home Services",
    val subcategory: String = "",
    val location: String = "Abuja",
    val preferredDate: String = "",
    val requirements: String = "",
    val suggestedTitle: String = "",
    val suggestedBudgetMinNgn: Long = 0L,
    val suggestedBudgetMaxNgn: Long = 0L,
)
