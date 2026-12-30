package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.data.ServiceListing
import com.example.data.UiState
import com.example.ui.theme.EmeraldDark
import com.example.viewmodel.MarketplaceViewModel

@Composable
fun ExploreScreen(
    viewModel: MarketplaceViewModel,
    onOpenMessages: () -> Unit,
    onOpenFood: () -> Unit,
    onOpenDelivery: () -> Unit,
    onOpenMap: () -> Unit = {},
) {
    val selectedCategory by viewModel.selectedCategoryFilter.collectAsStateWithLifecycle()
    val selectedState by viewModel.selectedState.collectAsStateWithLifecycle()
    val district by viewModel.selectedDistrict.collectAsStateWithLifecycle()
    val coords by viewModel.selectedCoords.collectAsStateWithLifecycle()
    val servicesState by viewModel.services.collectAsStateWithLifecycle()
    val settingsState by viewModel.platformSettings.collectAsStateWithLifecycle()
    val commission = (settingsState as? UiState.Success)?.data?.commissionPercent?.toInt()
        ?: AppConfig.DEFAULT_COMMISSION_PERCENT
    val locationLabel = remember(selectedState, district) {
        com.example.core.NigeriaLocations.formatLabel(district, selectedState)
    }

    var searchQuery by remember { mutableStateOf("") }
    var nearMeOnly by remember { mutableStateOf(false) }
    var bookingTarget by remember { mutableStateOf<ServiceListing?>(null) }

    val allServices = (servicesState as? UiState.Success)?.data?.filter { it.active } ?: emptyList()
    val filtered = remember(allServices, selectedCategory, searchQuery, nearMeOnly, selectedState) {
        val stateMatch = selectedState.removePrefix("FCT (").removeSuffix(")")
        allServices.filter { svc ->
            val catOk = selectedCategory == null ||
                svc.category.equals(selectedCategory, ignoreCase = true) ||
                svc.subcategory.equals(selectedCategory, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val queryOk = q.isEmpty() ||
                svc.title.lowercase().contains(q) ||
                svc.description.lowercase().contains(q) ||
                svc.location.lowercase().contains(q) ||
                svc.subcategory.lowercase().contains(q)
            val locOk = !nearMeOnly ||
                svc.location.contains(stateMatch, ignoreCase = true) ||
                svc.location.contains(district, ignoreCase = true)
            catOk && queryOk && locOk
        }
    }

    bookingTarget?.let { svc ->
        BookServiceDialog(
            service = svc,
            defaultDistrict = district,
            commissionPercent = commission,
            onDismiss = { bookingTarget = null },
            onConfirm = { loc, date, time, type, notes, payNow, gateway ->
                viewModel.bookService(svc, loc, date, time, type, notes, payNow, gateway) {
                    bookingTarget = null
                }
            },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Explore Services", style = MaterialTheme.typography.headlineMedium)
                FilledTonalButton(
                    onClick = onOpenMap,
                    modifier = Modifier.testTag("explore_open_map_btn"),
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Map")
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search plumbing, design, Lagos, Abuja, Kano…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("explore_search_input"),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !nearMeOnly,
                    onClick = { nearMeOnly = false },
                    label = { Text("All Nigeria") },
                )
                FilterChip(
                    selected = nearMeOnly,
                    onClick = { nearMeOnly = true },
                    label = { Text("Near $locationLabel", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { viewModel.setCategoryFilter(null) },
                        label = { Text("All") },
                    )
                }
                items(AppConfig.categoryGroups, key = { it.id }) { group ->
                    FilterChip(
                        selected = selectedCategory == group.title,
                        onClick = {
                            when (group.id) {
                                "food" -> onOpenFood()
                                "delivery" -> onOpenDelivery()
                                else -> viewModel.setCategoryFilter(group.title)
                            }
                        },
                        label = { Text(group.shortTitle) },
                        leadingIcon = { Icon(categoryIcon(group.id), contentDescription = null, modifier = Modifier.size(16.dp)) },
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${filtered.size} service(s) available",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (selectedCategory != null) {
                    TextButton(onClick = { viewModel.setCategoryFilter(null) }) { Text("Clear filter") }
                }
            }
        }

        when (servicesState) {
            is UiState.Loading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> item {
                EmptyStateCard(
                    icon = Icons.Default.ErrorOutline,
                    title = "Could not load services",
                    message = (servicesState as UiState.Error).message,
                )
            }
            is UiState.Success -> {
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.SearchOff,
                            title = "No matching services",
                            message = "Try clearing your filter or publish a listing from Provider Dashboard.",
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { svc ->
                        val svcCoords = com.example.core.NigeriaLocations.coordinatesForText(svc.location)
                        val km = com.example.core.NigeriaLocations.haversineKm(coords.first, coords.second, svcCoords.first, svcCoords.second)
                        ServiceListingCard(
                            service = svc,
                            distanceLabel = com.example.core.NigeriaLocations.formatDistanceKm(km),
                            onBook = { bookingTarget = svc },
                            onMessage = {
                                viewModel.startConversation(
                                    otherId = svc.providerId,
                                    otherName = svc.providerName,
                                    subject = svc.title,
                                    text = "Hello! Is ${svc.title} available in $locationLabel?",
                                    onOpen = { onOpenMessages() },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ServiceListingCard(
    service: ServiceListing,
    onBook: () -> Unit,
    onMessage: () -> Unit,
    distanceLabel: String? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(service.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        buildString {
                            append(service.subcategory.ifBlank { service.category })
                            append(" • ")
                            append(service.location)
                            if (!distanceLabel.isNullOrBlank()) {
                                append(" • ")
                                append(distanceLabel)
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (service.pricingMethod == "QUOTE") "Custom Quote" else AppConfig.formatNgn(service.priceNgn),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark,
                    )
                    Text(
                        text = service.pricingMethod.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (service.description.isNotBlank()) {
                Text(service.description, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("by ${service.providerName}", style = MaterialTheme.typography.labelMedium)
                VerifiedBadge(service.verificationStatus)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onBook, modifier = Modifier.weight(1f).testTag("book_service_btn")) {
                    Text("Book Now")
                }
                OutlinedButton(onClick = onMessage, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Message")
                }
            }
        }
    }
}

@Composable
fun BookServiceDialog(
    service: ServiceListing,
    defaultDistrict: String,
    commissionPercent: Int,
    onDismiss: () -> Unit,
    onConfirm: (location: String, date: String, time: String, type: String, notes: String, payNowSandbox: Boolean, gateway: String) -> Unit,
) {
    var location by remember { mutableStateOf(defaultDistrict) }
    var date by remember { mutableStateOf("Tomorrow") }
    var time by remember { mutableStateOf("10:00 AM") }
    var bookingType by remember { mutableStateOf("SCHEDULED") }
    var notes by remember { mutableStateOf("") }
    var paySandbox by remember { mutableStateOf(true) }
    var gateway by remember { mutableStateOf("PAYSTACK") }
    val comm = AppConfig.calculateCommissionNgn(service.priceNgn, commissionPercent)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Book ${service.title}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SandboxPaymentBanner(commissionPercent)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Nigeria Location / Street / LGA") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Time") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("SCHEDULED", "IMMEDIATE").forEach { t ->
                        FilterChip(selected = bookingType == t, onClick = { bookingType = t }, label = { Text(t.lowercase().replaceFirstChar { it.uppercase() }) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / requirements") }, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Pay via Sandbox Gateway", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = paySandbox, onCheckedChange = { paySandbox = it })
                }
                if (paySandbox) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PAYSTACK", "FLUTTERWAVE").forEach { gw ->
                            FilterChip(selected = gateway == gw, onClick = { gateway = gw }, label = { Text(gw) })
                        }
                    }
                }
                Text(
                    "Total: ${AppConfig.formatNgn(service.priceNgn)} (incl. ${AppConfig.formatNgn(comm)} platform fee)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(location, date, time, bookingType, notes, paySandbox, gateway) },
                enabled = location.isNotBlank() && date.isNotBlank(),
            ) {
                Text(if (paySandbox) "Confirm (Sandbox)" else "Request Booking")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
