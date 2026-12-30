package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppConfig
import com.example.data.*
import com.example.ui.theme.*
import com.example.viewmodel.MarketplaceViewModel

@Composable
fun HomeScreen(
    viewModel: MarketplaceViewModel,
    onOpenExplore: (String?) -> Unit,
    onOpenFood: () -> Unit,
    onOpenDelivery: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenPostJob: (SmartDiscoveryResult?) -> Unit,
    onOpenMessages: () -> Unit,
    onOpenNotifications: () -> Unit,
) {
    val userState by viewModel.userAccount.collectAsStateWithLifecycle()
    val selectedState by viewModel.selectedState.collectAsStateWithLifecycle()
    val district by viewModel.selectedDistrict.collectAsStateWithLifecycle()
    val isGps by viewModel.isGpsLocation.collectAsStateWithLifecycle()
    val locationLabel = remember(selectedState, district) {
        com.example.core.NigeriaLocations.formatLabel(district, selectedState)
    }
    val servicesState by viewModel.services.collectAsStateWithLifecycle()
    val providersState by viewModel.providers.collectAsStateWithLifecycle()
    val bookingsState by viewModel.customerBookings.collectAsStateWithLifecycle()
    val promosState by viewModel.promotions.collectAsStateWithLifecycle()
    val notifsState by viewModel.notifications.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val settingsState by viewModel.platformSettings.collectAsStateWithLifecycle()

    val brandName = (settingsState as? UiState.Success)?.data?.brandName ?: AppConfig.DEFAULT_BRAND_NAME
    val displayName = (userState as? UiState.Success)?.data?.displayName?.substringBefore(" ")?.ifBlank { "there" } ?: "there"
    val unreadCount = (notifsState as? UiState.Success)?.data?.count { !it.read } ?: 0
    val services = (servicesState as? UiState.Success)?.data?.filter { it.active } ?: emptyList()
    val providers = (providersState as? UiState.Success)?.data ?: emptyList()
    val recentBookings = (bookingsState as? UiState.Success)?.data?.take(3) ?: emptyList()
    val promos = (promosState as? UiState.Success)?.data?.filter { it.active } ?: emptyList()

    var showDistrictPicker by remember { mutableStateOf(false) }
    var aiQuery by remember { mutableStateOf("") }
    var bookingService by remember { mutableStateOf<ServiceListing?>(null) }

    if (showDistrictPicker) {
        NigeriaLocationPickerDialog(
            currentState = selectedState,
            currentArea = district,
            onSelect = { st, area, lat, lng, gps ->
                viewModel.setNigeriaLocation(st, area, lat, lng, gps)
            },
            onDismiss = { showDistrictPicker = false },
        )
    }

    bookingService?.let { svc ->
        BookServiceDialog(
            service = svc,
            defaultDistrict = district,
            commissionPercent = (settingsState as? UiState.Success)?.data?.commissionPercent?.toInt()
                ?: AppConfig.DEFAULT_COMMISSION_PERCENT,
            onDismiss = { bookingService = null },
            onConfirm = { loc, date, time, type, notes, payNow, gateway ->
                viewModel.bookService(svc, loc, date, time, type, notes, payNow, gateway) {
                    bookingService = null
                }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // Header: Welcome + District + Notifications
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = brandName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Welcome, $displayName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { showDistrictPicker = true }
                            .padding(vertical = 2.dp)
                            .testTag("district_selector_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            if (isGps) Icons.Default.MyLocation else Icons.Default.LocationOn,
                            contentDescription = "Change Nigeria location",
                            tint = EmeraldGreen,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = locationLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenMap,
                        modifier = Modifier.testTag("home_open_map_button"),
                    ) {
                        Icon(Icons.Default.Map, contentDescription = "Open Nigeria Map", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("notifications_button"),
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge { Text(unreadCount.coerceAtMost(9).toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                        }
                    }
                }
            }
        }

        // Hero Banner
        item {
            BannerImageCard(
                drawableRes = R.drawable.img_hero_marketplace,
                badge = "NIGERIA • 36 STATES & FCT",
                title = "Everything you need, trusted pros.",
                subtitle = "Book verified services, post custom jobs, order meals, or send parcels across all 774 LGAs in Nigeria.",
                onClick = { onOpenExplore(null) },
            )
        }

        // AI-powered Request Anything
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = DeepNavy),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier.size(32.dp).clip(CircleShape).background(ElectricBlue.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EmeraldGreen, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text("Request Anything", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                            Text(
                                "Describe what you need in plain English for smart matching.",
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.72f),
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = aiQuery,
                        onValueChange = { aiQuery = it },
                        placeholder = {
                            Text(
                                "e.g. Electrician in Lekki Lagos or plumber in Wuse II Abuja",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ai_request_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = PureWhite,
                            unfocusedContainerColor = PureWhite,
                            focusedTextColor = DeepNavy,
                            unfocusedTextColor = DeepNavy,
                            focusedBorderColor = EmeraldGreen,
                            unfocusedBorderColor = Color.Transparent,
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = { viewModel.runSmartDiscovery(aiQuery) },
                                modifier = Modifier.testTag("ai_discover_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Analyze request", tint = ElectricBlue)
                            }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    AnimatedVisibility(visible = aiState is UiState.Loading || (aiState as? UiState.Success)?.data != null || aiState is UiState.Error) {
                        when (val s = aiState) {
                            is UiState.Loading -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = EmeraldGreen, strokeWidth = 2.dp)
                                    Text("Analyzing request with Gemini…", color = PureWhite, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            is UiState.Error -> {
                                Surface(
                                    color = RoseContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                ) {
                                    Text(s.message, color = RoseOnContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                                }
                            }
                            is UiState.Success -> {
                                s.data?.let { parsed ->
                                    val matchingPros = providers.filter {
                                        it.category.contains(parsed.category, ignoreCase = true) ||
                                            it.location.contains(parsed.location, ignoreCase = true)
                                    }.take(3)
                                    Surface(
                                        color = DeepNavyVariant,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(parsed.suggestedTitle.ifBlank { parsed.interpretedSummary }, color = PureWhite, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "${parsed.category} • ${parsed.location} • ${parsed.preferredDate}",
                                                color = EmeraldGreen,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                            if (parsed.requirements.isNotBlank()) {
                                                Text(parsed.requirements, color = PureWhite.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                                            }
                                            Text(
                                                text = if (matchingPros.isNotEmpty()) {
                                                    "Found ${matchingPros.size} matching provider(s) in our live directory."
                                                } else {
                                                    "No exact directory match yet — post as a job to receive quotes."
                                                },
                                                color = PureWhite.copy(alpha = 0.72f),
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        onOpenPostJob(parsed)
                                                        viewModel.clearSmartDiscovery()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen, contentColor = DeepNavy),
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Text("Confirm & Post Job", maxLines = 1)
                                                }
                                                TextButton(onClick = { viewModel.clearSmartDiscovery() }) {
                                                    Text("Dismiss", color = PureWhite.copy(alpha = 0.75f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Service Category Grid (6 categories)
        item {
            SectionHeader("Service Categories", actionLabel = "Explore all", onAction = { onOpenExplore(null) })
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppConfig.categoryGroups.chunked(3).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowItems.forEach { group ->
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        when (group.id) {
                                            "food" -> onOpenFood()
                                            "delivery" -> onOpenDelivery()
                                            else -> onOpenExplore(group.title)
                                        }
                                    }
                                    .testTag("category_${group.id}"),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        modifier = Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(categoryIcon(group.id), contentDescription = group.title, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = group.shortTitle,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Promotional Banners
        if (promos.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(promos, key = { it.id }) { promo ->
                        Card(
                            modifier = Modifier.width(280.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = ElectricBlueContainer),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                if (promo.discountLabel.isNotBlank()) {
                                    StatusPill(promo.discountLabel)
                                    Spacer(Modifier.height(6.dp))
                                }
                                Text(promo.title, style = MaterialTheme.typography.titleMedium, color = ElectricBlueOnContainer)
                                Spacer(Modifier.height(4.dp))
                                Text(promo.description, style = MaterialTheme.typography.bodySmall, color = ElectricBlueOnContainer.copy(alpha = 0.85f), maxLines = 2)
                            }
                        }
                    }
                }
            }
        }

        // Quick Modules: Food Ordering & Parcel Delivery
        item {
            SectionHeader("Quick Modules")
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickModuleCard(
                    title = "Food & Catering",
                    subtitle = "Local kitchens",
                    drawableRes = R.drawable.img_food_banner,
                    modifier = Modifier.weight(1f).testTag("open_food_card"),
                    onClick = onOpenFood,
                )
                QuickModuleCard(
                    title = "Dispatch & Errands",
                    subtitle = "Parcel delivery",
                    drawableRes = R.drawable.img_delivery_banner,
                    modifier = Modifier.weight(1f).testTag("open_delivery_card"),
                    onClick = onOpenDelivery,
                )
            }
        }

        // Popular Services from Live Firestore
        item {
            SectionHeader("Listed Services", actionLabel = "See all", onAction = { onOpenExplore(null) })
        }
        if (services.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Handyman,
                    title = "No live services published yet",
                    message = "Switch to Provider mode in Profile to publish your first service, or post a custom job request.",
                    actionLabel = "Post a Job",
                    onAction = { onOpenPostJob(null) },
                )
            }
        } else {
            items(services.take(5), key = { it.id }) { svc ->
                ServiceListingCard(
                    service = svc,
                    onBook = { bookingService = svc },
                    onMessage = {
                        viewModel.startConversation(
                            otherId = svc.providerId,
                            otherName = svc.providerName,
                            subject = svc.title,
                            text = "Hi, I'm interested in ${svc.title} in $district.",
                            onOpen = { onOpenMessages() },
                        )
                    },
                )
            }
        }

        // Recommended Professionals
        if (providers.isNotEmpty()) {
            item {
                SectionHeader("Recommended Professionals")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(providers.take(8), key = { it.id }) { pro ->
                        Card(
                            modifier = Modifier.width(220.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier.size(38.dp).clip(CircleShape).background(DeepNavy),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            pro.displayName.take(1).uppercase(),
                                            color = PureWhite,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pro.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        VerifiedBadge(pro.verificationStatus)
                                    }
                                }
                                Text(pro.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text(pro.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (pro.hourlyRateNgn > 0L) {
                                    Text("From ${AppConfig.formatNgn(pro.hourlyRateNgn)}/hr", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Bookings
        if (recentBookings.isNotEmpty()) {
            item {
                SectionHeader("Recent Bookings")
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    recentBookings.forEach { b ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(b.serviceTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${b.providerName} • ${b.scheduledDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(b.status)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickModuleCard(
    title: String,
    subtitle: String,
    drawableRes: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier.height(126.dp).clickable { onClick() },
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            coil.compose.AsyncImage(
                model = drawableRes,
                contentDescription = title,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.Transparent, DeepNavy.copy(alpha = 0.9f))
                        )
                    )
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = PureWhite, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PureWhite.copy(alpha = 0.8f), maxLines = 1)
            }
        }
    }
}
