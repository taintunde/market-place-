package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.AppConfig
import com.example.data.UiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberOnContainer
import com.example.ui.theme.EmeraldDark
import com.example.viewmodel.MarketplaceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryScreen(
    viewModel: MarketplaceViewModel,
    onBack: () -> Unit,
    onOpenMap: () -> Unit = {},
) {
    BackHandler { onBack() }

    val context = androidx.compose.ui.platform.LocalContext.current
    val selectedState by viewModel.selectedState.collectAsStateWithLifecycle()
    val district by viewModel.selectedDistrict.collectAsStateWithLifecycle()
    val myDeliveriesState by viewModel.myDeliveries.collectAsStateWithLifecycle()
    val pendingState by viewModel.pendingDeliveries.collectAsStateWithLifecycle()

    val myDeliveries = (myDeliveriesState as? UiState.Success)?.data ?: emptyList()
    val pending = (pendingState as? UiState.Success)?.data ?: emptyList()
    val defaultPickup = remember(selectedState, district) {
        com.example.core.NigeriaLocations.formatLabel(district, selectedState)
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var pickup by remember(defaultPickup) { mutableStateOf(defaultPickup) }
    var dropoff by remember { mutableStateOf("") }
    var parcel by remember { mutableStateOf("") }
    val estFee = remember(pickup, dropoff) { AppConfig.estimateDeliveryFeeNgn(pickup, dropoff) }
    val zoneLabel = remember(pickup, dropoff) { AppConfig.deliveryZoneLabel(pickup, dropoff) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Delivery & Errands") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("delivery_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).background(MaterialTheme.colorScheme.background)) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Send Parcel") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("My Runs (${myDeliveries.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Rider Board (${pending.size})") })
            }

            when (selectedTab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        BannerImageCard(
                            drawableRes = R.drawable.img_delivery_banner,
                            badge = "NIGERIA DISPATCH",
                            title = "Send parcels & errands fast.",
                            subtitle = "Local, intra-state, and interstate estimates across all 36 states & FCT.",
                        )
                    }
                    item {
                        Surface(color = AmberContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Map, contentDescription = null, tint = AmberOnContainer)
                                Text(
                                    "Tap below to open the Nigeria map or launch turn-by-turn routes in Google Maps.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AmberOnContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onOpenMap) {
                                    Text("Map", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    item {
                        OutlinedTextField(value = pickup, onValueChange = { pickup = it }, label = { Text("Pickup address (City / LGA / State)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        OutlinedTextField(value = dropoff, onValueChange = { dropoff = it }, label = { Text("Delivery address (City / LGA / State)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        OutlinedTextField(value = parcel, onValueChange = { parcel = it }, label = { Text("Parcel description / instructions") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    }
                    item {
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Estimated Delivery Fee", style = MaterialTheme.typography.labelMedium)
                                    Text(zoneLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(AppConfig.formatNgn(estFee), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = EmeraldDark)
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = {
                                com.example.core.LocationHelper.openDirectionsInGoogleMaps(context, pickup, dropoff)
                            },
                            enabled = pickup.trim().length >= 3 && dropoff.trim().length >= 3,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) {
                            Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Preview Route in Google Maps")
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                viewModel.requestDelivery(pickup, dropoff, parcel)
                                dropoff = ""
                                parcel = ""
                                selectedTab = 1
                            },
                            enabled = pickup.trim().length >= 3 && dropoff.trim().length >= 3 && parcel.trim().length >= 2,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("request_rider_button"),
                        ) {
                            Text("Request Dispatch Rider")
                        }
                    }
                }
                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (myDeliveries.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.LocalShipping,
                                title = "No deliveries yet",
                                message = "Your parcel pickups and status updates appear here.",
                            )
                        }
                    } else {
                        items(myDeliveries, key = { it.id }) { d ->
                            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(d.parcelDescription, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        StatusPill(d.status)
                                    }
                                    Text("From: ${d.pickupAddress}", style = MaterialTheme.typography.bodySmall)
                                    Text("To: ${d.dropoffAddress}", style = MaterialTheme.typography.bodySmall)
                                    Text("${d.distanceZone} • ${AppConfig.formatNgn(d.estimatedFeeNgn)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                    if (d.riderName.isNotBlank()) {
                                        Text("Rider: ${d.riderName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                    if (d.status == "PENDING") {
                                        OutlinedButton(onClick = { viewModel.updateDeliveryStatus(d.id, "CANCELLED") }) {
                                            Text("Cancel Request")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (pending.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.TwoWheeler,
                                title = "No open dispatch requests",
                                message = "New Abuja delivery requests will appear here for riders to accept.",
                            )
                        }
                    } else {
                        items(pending, key = { it.id }) { d ->
                            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(d.parcelDescription, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        Text(AppConfig.formatNgn(d.estimatedFeeNgn), color = EmeraldDark, fontWeight = FontWeight.Bold)
                                    }
                                    Text("Pickup: ${d.pickupAddress}", style = MaterialTheme.typography.bodySmall)
                                    Text("Dropoff: ${d.dropoffAddress}", style = MaterialTheme.typography.bodySmall)
                                    Button(onClick = { viewModel.acceptDelivery(d.id) }) {
                                        Text("Accept Delivery")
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
