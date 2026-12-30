package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppConfig
import com.example.core.NigeriaLocations
import com.example.data.*
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class WorkspaceMode { CUSTOMER, PROVIDER, BUSINESS, ADMIN }

data class CartEntry(val item: FoodMenuItem, val quantity: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class MarketplaceViewModel(
    val currentUserId: String,
    val userEmail: String,
    val isEmailVerified: Boolean,
    private val repo: MarketplaceRepository,
    private val opsRepo: OperationsRepository,
    private val adminRepo: AdminRepository,
    private val aiRepo: AiDiscoveryRepository,
    initialSignup: PendingSignupProfile? = null,
) : ViewModel() {

    val isAdminAccount: Boolean =
        isEmailVerified && AppConfig.isAdminEmail(userEmail)

    private val _workspaceMode = MutableStateFlow(WorkspaceMode.CUSTOMER)
    val workspaceMode: StateFlow<WorkspaceMode> = _workspaceMode.asStateFlow()

    private val _selectedState = MutableStateFlow(NigeriaLocations.DEFAULT_STATE)
    val selectedState: StateFlow<String> = _selectedState.asStateFlow()

    private val _selectedDistrict = MutableStateFlow(NigeriaLocations.DEFAULT_AREA)
    val selectedDistrict: StateFlow<String> = _selectedDistrict.asStateFlow()

    private val _selectedCoords = MutableStateFlow(9.0765 to 7.3986)
    val selectedCoords: StateFlow<Pair<Double, Double>> = _selectedCoords.asStateFlow()

    private val _isGpsLocation = MutableStateFlow(false)
    val isGpsLocation: StateFlow<Boolean> = _isGpsLocation.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<String?>(null)
    val selectedCategoryFilter: StateFlow<String?> = _selectedCategoryFilter.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _aiState = MutableStateFlow<UiState<SmartDiscoveryResult?>>(UiState.Success(null))
    val aiState: StateFlow<UiState<SmartDiscoveryResult?>> = _aiState.asStateFlow()

    private val _cart = MutableStateFlow<Map<String, CartEntry>>(emptyMap())
    val cart: StateFlow<Map<String, CartEntry>> = _cart.asStateFlow()

    private val _cartRestaurant = MutableStateFlow<FoodRestaurant?>(null)
    val cartRestaurant: StateFlow<FoodRestaurant?> = _cartRestaurant.asStateFlow()

    private val _activeConversation = MutableStateFlow<Conversation?>(null)
    val activeConversation: StateFlow<Conversation?> = _activeConversation.asStateFlow()

    init {
        if (initialSignup != null) {
            _selectedState.value = initialSignup.state
            _selectedDistrict.value = initialSignup.area
            _selectedCoords.value = if (initialSignup.latitude != null && initialSignup.longitude != null) {
                initialSignup.latitude to initialSignup.longitude
            } else {
                NigeriaLocations.coordinatesForText(NigeriaLocations.formatLabel(initialSignup.area, initialSignup.state))
            }
            _isGpsLocation.value = initialSignup.isGps
            _workspaceMode.value = when (initialSignup.role) {
                "PROVIDER" -> WorkspaceMode.PROVIDER
                "BUSINESS_OWNER" -> WorkspaceMode.BUSINESS
                else -> WorkspaceMode.CUSTOMER
            }
        }
        viewModelScope.launch {
            repo.ensureUserAccount(currentUserId, initialSignup)
                .onFailure { emitToast("Could not sync account: ${it.localizedMessage}") }
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(initial: UiState<T> = UiState.Loading, tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val root = fsError ?: error
                Log.w("MarketplaceVM", "Stream error [$tag]", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initial)

    val userAccount: StateFlow<UiState<UserAccount?>> =
        repo.observeUserAccount(currentUserId).toUiStateFlow(tag = "profile")

    val providers: StateFlow<UiState<List<ProviderProfile>>> =
        repo.observeProviders(currentUserId).toUiStateFlow(tag = "providers")

    val services: StateFlow<UiState<List<ServiceListing>>> =
        repo.observeServices(currentUserId).toUiStateFlow(tag = "services")

    val myJobs: StateFlow<UiState<List<JobRequest>>> =
        repo.observeMyJobs(currentUserId).toUiStateFlow(tag = "myJobs")

    val openJobs: StateFlow<UiState<List<JobRequest>>> =
        repo.observeOpenJobs(currentUserId).toUiStateFlow(tag = "openJobs")

    val customerProposals: StateFlow<UiState<List<Proposal>>> =
        repo.observeCustomerProposals(currentUserId).toUiStateFlow(tag = "customerProposals")

    val providerProposals: StateFlow<UiState<List<Proposal>>> =
        repo.observeProviderProposals(currentUserId).toUiStateFlow(tag = "providerProposals")

    val customerBookings: StateFlow<UiState<List<Booking>>> =
        repo.observeCustomerBookings(currentUserId).toUiStateFlow(tag = "customerBookings")

    val providerBookings: StateFlow<UiState<List<Booking>>> =
        repo.observeProviderBookings(currentUserId).toUiStateFlow(tag = "providerBookings")

    val reviews: StateFlow<UiState<List<Review>>> =
        repo.observeReviews(currentUserId).toUiStateFlow(tag = "reviews")

    val myBusinesses: StateFlow<UiState<List<BusinessOrg>>> =
        opsRepo.observeMyBusinesses(currentUserId).toUiStateFlow(tag = "businesses")

    val businessEmployees: StateFlow<UiState<List<BusinessEmployee>>> =
        opsRepo.observeBusinessEmployees(currentUserId).toUiStateFlow(tag = "employees")

    val restaurants: StateFlow<UiState<List<FoodRestaurant>>> =
        opsRepo.observeRestaurants(currentUserId).toUiStateFlow(tag = "restaurants")

    val foodMenus: StateFlow<UiState<List<FoodMenuItem>>> =
        opsRepo.observeFoodMenus(currentUserId).toUiStateFlow(tag = "foodMenus")

    val myFoodOrders: StateFlow<UiState<List<FoodOrder>>> =
        opsRepo.observeMyFoodOrders(currentUserId).toUiStateFlow(tag = "foodOrders")

    val myDeliveries: StateFlow<UiState<List<DeliveryRequest>>> =
        opsRepo.observeMyDeliveries(currentUserId).toUiStateFlow(tag = "myDeliveries")

    val pendingDeliveries: StateFlow<UiState<List<DeliveryRequest>>> =
        opsRepo.observePendingDeliveries(currentUserId).toUiStateFlow(tag = "pendingDeliveries")

    val conversations: StateFlow<UiState<List<Conversation>>> =
        opsRepo.observeConversations(currentUserId).toUiStateFlow(tag = "conversations")

    val activeMessages: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversation.flatMapLatest { conv ->
            if (conv == null) flowOf(emptyList())
            else opsRepo.observeMessages(currentUserId, conv.id)
        }.toUiStateFlow(UiState.Success(emptyList()), tag = "messages")

    val myPayments: StateFlow<UiState<List<PaymentRecord>>> =
        opsRepo.observeMyPayments(currentUserId).toUiStateFlow(tag = "payments")

    val myPayouts: StateFlow<UiState<List<PayoutRecord>>> =
        opsRepo.observeMyPayouts(currentUserId).toUiStateFlow(tag = "payouts")

    val notifications: StateFlow<UiState<List<AppNotification>>> =
        opsRepo.observeNotifications(currentUserId).toUiStateFlow(tag = "notifications")

    val myDisputes: StateFlow<UiState<List<Dispute>>> =
        opsRepo.observeMyDisputes(currentUserId).toUiStateFlow(tag = "disputes")

    val promotions: StateFlow<UiState<List<Promotion>>> =
        opsRepo.observePromotions(currentUserId).toUiStateFlow(tag = "promotions")

    val platformSettings: StateFlow<UiState<PlatformSettings>> =
        opsRepo.observePlatformSettings(currentUserId)
            .toUiStateFlow(UiState.Success(PlatformSettings()), tag = "settings")

    // Admin-only streams (empty unless verified admin account)
    val adminUsers: StateFlow<UiState<List<UserAccount>>> =
        if (isAdminAccount) adminRepo.observeAllUsers(currentUserId).toUiStateFlow(tag = "adminUsers")
        else MutableStateFlow(UiState.Success(emptyList()))

    val adminBookings: StateFlow<UiState<List<Booking>>> =
        if (isAdminAccount) adminRepo.observeAllBookings(currentUserId).toUiStateFlow(tag = "adminBookings")
        else MutableStateFlow(UiState.Success(emptyList()))

    val adminDisputes: StateFlow<UiState<List<Dispute>>> =
        if (isAdminAccount) adminRepo.observeAllDisputes(currentUserId).toUiStateFlow(tag = "adminDisputes")
        else MutableStateFlow(UiState.Success(emptyList()))

    val adminPayments: StateFlow<UiState<List<PaymentRecord>>> =
        if (isAdminAccount) adminRepo.observeAllPayments(currentUserId).toUiStateFlow(tag = "adminPayments")
        else MutableStateFlow(UiState.Success(emptyList()))

    val adminAuditLogs: StateFlow<UiState<List<AuditLog>>> =
        if (isAdminAccount) adminRepo.observeAuditLogs(currentUserId).toUiStateFlow(tag = "auditLogs")
        else MutableStateFlow(UiState.Success(emptyList()))

    private fun currentName(): String =
        (userAccount.value as? UiState.Success)?.data?.displayName?.takeIf { it.isNotBlank() }
            ?: userEmail.substringBefore("@").ifBlank { "Marketplace User" }

    private fun currentCommission(): Int =
        (platformSettings.value as? UiState.Success)?.data?.commissionPercent?.toInt()
            ?: AppConfig.DEFAULT_COMMISSION_PERCENT

    fun emitToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        if (mode == WorkspaceMode.ADMIN && !isAdminAccount) {
            emitToast("Administrator access requires an authorized admin account.")
            return
        }
        _workspaceMode.value = mode
    }

    fun setDistrict(district: String) {
        _selectedDistrict.value = district
        val matched = NigeriaLocations.findState(district)
        if (matched != null) {
            _selectedState.value = matched.name
            _selectedCoords.value = NigeriaLocations.coordinatesForText(district)
        }
        _isGpsLocation.value = false
    }

    fun setNigeriaLocation(
        state: String,
        area: String,
        latitude: Double? = null,
        longitude: Double? = null,
        isGps: Boolean = false,
    ) {
        _selectedState.value = state
        _selectedDistrict.value = area
        _selectedCoords.value = if (latitude != null && longitude != null) {
            latitude to longitude
        } else {
            NigeriaLocations.coordinatesForText(NigeriaLocations.formatLabel(area, state))
        }
        _isGpsLocation.value = isGps
    }

    fun currentLocationLabel(): String =
        NigeriaLocations.formatLabel(_selectedDistrict.value, _selectedState.value)

    fun setCategoryFilter(category: String?) {
        _selectedCategoryFilter.value = category
    }

    fun setActiveConversation(conv: Conversation?) {
        _activeConversation.value = conv
    }

    // --- AI DISCOVERY ---
    fun runSmartDiscovery(query: String) {
        if (query.trim().length < 4) {
            emitToast("Please describe what you need in a few words.")
            return
        }
        viewModelScope.launch {
            _aiState.value = UiState.Loading
            aiRepo.parseNaturalRequest(query.trim(), currentLocationLabel())
                .onSuccess { _aiState.value = UiState.Success(it) }
                .onFailure { _aiState.value = UiState.Error(it.localizedMessage ?: "AI discovery failed") }
        }
    }

    fun clearSmartDiscovery() {
        _aiState.value = UiState.Success(null)
    }

    // --- PROFILE & PROVIDER ---
    fun updateProfile(name: String, phone: String, location: String, role: String) = viewModelScope.launch {
        repo.updateUserProfile(name, phone, location, role)
            .onSuccess {
                _selectedDistrict.value = location.ifBlank { _selectedDistrict.value }
                emitToast("Profile saved.")
            }
            .onFailure { emitToast("Save failed: ${it.localizedMessage}") }
    }

    fun saveProviderProfile(
        displayName: String,
        headline: String,
        category: String,
        location: String,
        bio: String,
        hourlyRateNgn: Long,
        available: Boolean,
        requestVerification: Boolean,
    ) = viewModelScope.launch {
        val existing = (providers.value as? UiState.Success)?.data?.firstOrNull { it.userId == currentUserId }
        repo.saveProviderProfile(displayName, headline, category, location, bio, hourlyRateNgn, available, requestVerification, existing)
            .onSuccess { emitToast(if (requestVerification) "Provider profile saved & verification requested." else "Provider profile updated.") }
            .onFailure { emitToast("Failed: ${it.localizedMessage}") }
    }

    // --- SERVICES ---
    fun createService(
        title: String,
        category: String,
        subcategory: String,
        description: String,
        pricingMethod: String,
        priceNgn: Long,
        location: String,
        availability: String,
    ) = viewModelScope.launch {
        val myProvider = (providers.value as? UiState.Success)?.data?.firstOrNull { it.userId == currentUserId }
        repo.createService(
            title, category, subcategory, description, pricingMethod, priceNgn, location, availability,
            providerName = myProvider?.displayName ?: currentName(),
            verificationStatus = myProvider?.verificationStatus ?: "UNVERIFIED",
        )
            .onSuccess { emitToast("Service listing published.") }
            .onFailure { emitToast("Publish failed: ${it.localizedMessage}") }
    }

    fun toggleService(serviceId: String, active: Boolean) = viewModelScope.launch {
        repo.toggleServiceActive(serviceId, active)
            .onFailure { emitToast("Update failed: ${it.localizedMessage}") }
    }

    fun deleteService(serviceId: String) = viewModelScope.launch {
        repo.deleteService(serviceId)
            .onSuccess { emitToast("Listing deleted.") }
            .onFailure { emitToast("Delete failed: ${it.localizedMessage}") }
    }

    // --- JOBS & PROPOSALS ---
    fun postJob(
        title: String,
        description: String,
        category: String,
        location: String,
        minBudget: Long,
        maxBudget: Long,
        date: String,
        time: String,
        requirements: String,
        saveAsDraft: Boolean,
        onCreated: () -> Unit = {},
    ) = viewModelScope.launch {
        repo.createJobRequest(title, description, category, location, minBudget, maxBudget, date, time, requirements, saveAsDraft, currentName())
            .onSuccess {
                emitToast(if (saveAsDraft) "Saved as draft." else "Job posted! Providers can now send quotes.")
                onCreated()
            }
            .onFailure { emitToast("Post failed: ${it.localizedMessage}") }
    }

    fun submitProposal(job: JobRequest, priceNgn: Long, eta: String, solution: String) = viewModelScope.launch {
        repo.submitProposal(job, currentName(), priceNgn, eta, solution)
            .onSuccess { emitToast("Quote submitted to ${job.customerName}.") }
            .onFailure { emitToast("Quote failed: ${it.localizedMessage}") }
    }

    fun acceptProposal(proposal: Proposal, job: JobRequest) = viewModelScope.launch {
        repo.acceptProposal(proposal, job, currentCommission(), currentName())
            .onSuccess { emitToast("Proposal accepted! Booking created.") }
            .onFailure { emitToast("Accept failed: ${it.localizedMessage}") }
    }

    fun rejectProposal(proposalId: String) = viewModelScope.launch {
        repo.rejectProposal(proposalId)
            .onSuccess { emitToast("Proposal declined.") }
            .onFailure { emitToast("Decline failed: ${it.localizedMessage}") }
    }

    // --- BOOKINGS ---
    fun bookService(
        service: ServiceListing,
        location: String,
        date: String,
        time: String,
        bookingType: String,
        notes: String,
        payNowSandbox: Boolean,
        gateway: String,
        onDone: () -> Unit = {},
    ) = viewModelScope.launch {
        repo.createBooking(service, currentName(), location, date, time, bookingType, notes, currentCommission(), payNowSandbox, gateway)
            .onSuccess {
                emitToast(if (payNowSandbox) "Booked (Sandbox $gateway payment logged)." else "Booking request sent.")
                onDone()
            }
            .onFailure { emitToast("Booking failed: ${it.localizedMessage}") }
    }

    fun updateBookingStatus(bookingId: String, status: String) = viewModelScope.launch {
        repo.updateBookingStatus(bookingId, status)
            .onSuccess { emitToast("Booking updated to $status.") }
            .onFailure { emitToast("Update failed: ${it.localizedMessage}") }
    }

    fun submitReview(providerId: String, bookingId: String, rating: Long, comment: String) = viewModelScope.launch {
        repo.submitReview(providerId, bookingId, rating, comment, currentName())
            .onSuccess { emitToast("Review submitted. Thank you!") }
            .onFailure { emitToast("Review failed: ${it.localizedMessage}") }
    }

    // --- BUSINESS ---
    fun createBusiness(name: String, category: String, location: String, description: String, cac: String) = viewModelScope.launch {
        opsRepo.createBusiness(name, category, location, description, cac)
            .onSuccess { emitToast("Business registered! Verification pending.") }
            .onFailure { emitToast("Failed: ${it.localizedMessage}") }
    }

    fun inviteEmployee(businessId: String, name: String, email: String, roleTitle: String) = viewModelScope.launch {
        opsRepo.inviteEmployee(businessId, name, email, roleTitle)
            .onSuccess { emitToast("Staff invite saved for $name.") }
            .onFailure { emitToast("Invite failed: ${it.localizedMessage}") }
    }

    // --- FOOD CART & ORDERING ---
    fun addToCart(restaurant: FoodRestaurant, item: FoodMenuItem) {
        if (_cartRestaurant.value?.id != restaurant.id) {
            _cart.value = emptyMap()
            _cartRestaurant.value = restaurant
        }
        val curr = _cart.value.toMutableMap()
        val existing = curr[item.id]
        curr[item.id] = CartEntry(item, (existing?.quantity ?: 0) + 1)
        _cart.value = curr
    }

    fun decrementCart(itemId: String) {
        val curr = _cart.value.toMutableMap()
        val existing = curr[itemId] ?: return
        if (existing.quantity <= 1) curr.remove(itemId) else curr[itemId] = existing.copy(quantity = existing.quantity - 1)
        _cart.value = curr
        if (curr.isEmpty()) _cartRestaurant.value = null
    }

    fun checkoutFood(address: String, gateway: String) = viewModelScope.launch {
        val rest = _cartRestaurant.value ?: return@launch
        val entries = _cart.value.values.toList()
        if (entries.isEmpty()) return@launch
        val summary = entries.joinToString(", ") { "${it.quantity}x ${it.item.name}" }
        val subtotal = entries.sumOf { it.item.priceNgn * it.quantity }
        val count = entries.sumOf { it.quantity }
        opsRepo.placeFoodOrder(rest, summary, count, subtotal, address, currentName(), gateway, currentCommission())
            .onSuccess {
                _cart.value = emptyMap()
                _cartRestaurant.value = null
                emitToast("Food order placed (Sandbox $gateway).")
            }
            .onFailure { emitToast("Order failed: ${it.localizedMessage}") }
    }

    // --- DELIVERY ---
    fun requestDelivery(pickup: String, dropoff: String, description: String) = viewModelScope.launch {
        opsRepo.createDeliveryRequest(pickup, dropoff, description, currentName())
            .onSuccess { emitToast("Delivery requested! Riders notified.") }
            .onFailure { emitToast("Request failed: ${it.localizedMessage}") }
    }

    fun acceptDelivery(deliveryId: String) = viewModelScope.launch {
        opsRepo.acceptDelivery(deliveryId, currentName())
            .onSuccess { emitToast("Delivery accepted!") }
            .onFailure { emitToast("Could not accept: ${it.localizedMessage}") }
    }

    fun updateDeliveryStatus(deliveryId: String, status: String) = viewModelScope.launch {
        opsRepo.updateDeliveryStatus(deliveryId, status)
            .onSuccess { emitToast("Delivery status: $status") }
            .onFailure { emitToast("Update failed: ${it.localizedMessage}") }
    }

    // --- MESSAGING ---
    fun startConversation(otherId: String, otherName: String, subject: String, text: String, onOpen: (Conversation) -> Unit = {}) = viewModelScope.launch {
        opsRepo.startConversation(otherId, otherName, currentName(), subject, text)
            .onSuccess { id ->
                val conv = Conversation(
                    id = id,
                    participantIds = listOf(currentUserId, otherId).distinct(),
                    participantNames = mapOf(currentUserId to currentName(), otherId to otherName),
                    subject = subject,
                    lastMessage = text,
                    lastSenderId = currentUserId,
                )
                _activeConversation.value = conv
                onOpen(conv)
            }
            .onFailure { emitToast("Message failed: ${it.localizedMessage}") }
    }

    fun sendMessage(conv: Conversation, text: String) = viewModelScope.launch {
        opsRepo.sendMessage(conv, currentName(), text)
            .onFailure { emitToast("Send failed: ${it.localizedMessage}") }
    }

    // --- PAYOUTS, DISPUTES, SUBS, NOTIFS ---
    fun requestPayout(amount: Long, bankLabel: String) = viewModelScope.launch {
        opsRepo.requestPayout(amount, bankLabel)
            .onSuccess { emitToast("Payout request submitted.") }
            .onFailure { emitToast("Payout failed: ${it.localizedMessage}") }
    }

    fun submitDispute(againstId: String, relatedType: String, relatedId: String, reason: String, details: String) = viewModelScope.launch {
        opsRepo.submitDispute(againstId, relatedType, relatedId, reason, details)
            .onSuccess { emitToast("Report submitted for review.") }
            .onFailure { emitToast("Submit failed: ${it.localizedMessage}") }
    }

    fun markNotificationRead(id: String) = viewModelScope.launch {
        opsRepo.markNotificationRead(id)
    }

    fun selectPlan(tier: String, priceNgn: Long) = viewModelScope.launch {
        opsRepo.selectSubscriptionPlan(tier, priceNgn)
            .onSuccess { emitToast("Plan updated to $tier${if (priceNgn > 0) " (Sandbox)" else ""}.") }
            .onFailure { emitToast("Failed: ${it.localizedMessage}") }
    }

    // --- ADMIN ---
    fun savePlatformSettings(brand: String, city: String, commission: Long, proNgn: Long, bizNgn: Long) = viewModelScope.launch {
        opsRepo.updatePlatformSettings(brand, city, commission, proNgn, bizNgn)
            .onSuccess { emitToast("Platform settings saved.") }
            .onFailure { emitToast("Save failed: ${it.localizedMessage}") }
    }

    fun verifyProvider(providerId: String, status: String) = viewModelScope.launch {
        opsRepo.verifyProviderAsAdmin(providerId, status)
            .onSuccess { emitToast("Provider status set to $status.") }
            .onFailure { emitToast("Update failed: ${it.localizedMessage}") }
    }

    fun resolveDispute(disputeId: String, status: String, resolution: String) = viewModelScope.launch {
        adminRepo.resolveDispute(disputeId, status, resolution)
            .onSuccess { emitToast("Dispute updated to $status.") }
            .onFailure { emitToast("Update failed: ${it.localizedMessage}") }
    }

    fun seedPilotData() = viewModelScope.launch {
        opsRepo.seedPilotAbujaData()
            .onSuccess { emitToast("Pilot Abuja sample restaurant, menu, promo & settings loaded.") }
            .onFailure { emitToast("Seed failed: ${it.localizedMessage}") }
    }
}
