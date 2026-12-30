package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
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
import com.example.data.FoodRestaurant
import com.example.data.UiState
import com.example.ui.theme.EmeraldDark
import com.example.viewmodel.MarketplaceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodScreen(
    viewModel: MarketplaceViewModel,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val restaurantsState by viewModel.restaurants.collectAsStateWithLifecycle()
    val menusState by viewModel.foodMenus.collectAsStateWithLifecycle()
    val ordersState by viewModel.myFoodOrders.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val cartRestaurant by viewModel.cartRestaurant.collectAsStateWithLifecycle()
    val selectedState by viewModel.selectedState.collectAsStateWithLifecycle()
    val district by viewModel.selectedDistrict.collectAsStateWithLifecycle()
    val locationLabel = remember(selectedState, district) {
        com.example.core.NigeriaLocations.formatLabel(district, selectedState)
    }
    val settingsState by viewModel.platformSettings.collectAsStateWithLifecycle()

    val restaurants = (restaurantsState as? UiState.Success)?.data ?: emptyList()
    val menus = (menusState as? UiState.Success)?.data?.filter { it.available } ?: emptyList()
    val orders = (ordersState as? UiState.Success)?.data ?: emptyList()
    val commission = (settingsState as? UiState.Success)?.data?.commissionPercent?.toInt() ?: AppConfig.DEFAULT_COMMISSION_PERCENT

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedRestaurant by remember { mutableStateOf<FoodRestaurant?>(null) }
    var showCheckout by remember { mutableStateOf(false) }

    val subtotal = cart.values.sumOf { it.item.priceNgn * it.quantity }
    val itemCount = cart.values.sumOf { it.quantity }

    if (showCheckout && cartRestaurant != null) {
        var address by remember(locationLabel) { mutableStateOf(locationLabel) }
        var gateway by remember { mutableStateOf("PAYSTACK") }
        val rest = cartRestaurant!!
        AlertDialog(
            onDismissRequest = { showCheckout = false },
            title = { Text("Checkout • ${rest.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SandboxPaymentBanner(commission)
                    Text(cart.values.joinToString("\n") { "${it.quantity}x ${it.item.name} — ${AppConfig.formatNgn(it.item.priceNgn * it.quantity)}" }, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Delivery Address (City / LGA / State)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PAYSTACK", "FLUTTERWAVE").forEach { gw ->
                            FilterChip(selected = gateway == gw, onClick = { gateway = gw }, label = { Text(gw) })
                        }
                    }
                    Text(
                        "Total incl. delivery: ${AppConfig.formatNgn(subtotal + rest.deliveryFeeNgn)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.checkoutFood(address, gateway)
                        showCheckout = false
                        selectedTab = 1
                    },
                    enabled = address.trim().length >= 4,
                ) { Text("Place Order (Sandbox)") }
            },
            dismissButton = { TextButton(onClick = { showCheckout = false }) { Text("Cancel") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Food & Catering") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("food_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
        bottomBar = {
            if (itemCount > 0 && cartRestaurant != null) {
                Surface(shadowElevation = 6.dp, color = MaterialTheme.colorScheme.secondary) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("$itemCount item(s) • ${cartRestaurant!!.name}", color = MaterialTheme.colorScheme.onSecondary, style = MaterialTheme.typography.labelMedium)
                            Text(AppConfig.formatNgn(subtotal + cartRestaurant!!.deliveryFeeNgn), color = MaterialTheme.colorScheme.onSecondary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Button(onClick = { showCheckout = true }, modifier = Modifier.testTag("food_checkout_button")) {
                            Text("Checkout")
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).background(MaterialTheme.colorScheme.background)) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Restaurants") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Orders (${orders.size})") })
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        BannerImageCard(
                            drawableRes = R.drawable.img_food_banner,
                            badge = "NIGERIAN KITCHENS",
                            title = "Fresh Nigerian meals, delivered.",
                            subtitle = "Separate food ordering cart with live order tracking.",
                        )
                    }
                    if (restaurants.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Default.Restaurant,
                                title = "No restaurants listed yet",
                                message = "Ask an administrator to load the Abuja pilot kitchen from Admin Dashboard to test ordering.",
                            )
                        }
                    } else {
                        items(restaurants, key = { it.id }) { rest ->
                            val isExpanded = selectedRestaurant?.id == rest.id || restaurants.size == 1
                            val restMenus = menus.filter { it.restaurantId == rest.id }
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(rest.name, style = MaterialTheme.typography.titleMedium)
                                            Text("${rest.cuisine} • ${rest.location}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("Delivery ${AppConfig.formatNgn(rest.deliveryFeeNgn)} • ~${rest.etaMinutes} min", style = MaterialTheme.typography.labelSmall, color = EmeraldDark)
                                        }
                                        StatusPill(if (rest.openNow) "OPEN" else "CLOSED")
                                    }
                                    TextButton(onClick = { selectedRestaurant = if (isExpanded && restaurants.size > 1) null else rest }) {
                                        Text(if (isExpanded) "Hide menu (${restMenus.size})" else "View menu (${restMenus.size})")
                                    }
                                    if (isExpanded) {
                                        restMenus.forEach { item ->
                                            val qty = cart[item.id]?.quantity ?: 0
                                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                                                        if (item.description.isNotBlank()) {
                                                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                        }
                                                        Text(AppConfig.formatNgn(item.priceNgn), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                                    }
                                                    if (qty == 0) {
                                                        FilledTonalButton(onClick = { viewModel.addToCart(rest, item) }) {
                                                            Text("Add")
                                                        }
                                                    } else {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            IconButton(onClick = { viewModel.decrementCart(item.id) }) {
                                                                Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove one")
                                                            }
                                                            Text("$qty", style = MaterialTheme.typography.titleSmall)
                                                            IconButton(onClick = { viewModel.addToCart(rest, item) }) {
                                                                Icon(Icons.Default.AddCircleOutline, contentDescription = "Add one")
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
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (orders.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = "No food orders yet",
                                message = "Your food orders and status updates will appear here.",
                            )
                        }
                    } else {
                        items(orders, key = { it.id }) { o ->
                            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(o.restaurantName, style = MaterialTheme.typography.titleMedium)
                                        StatusPill(o.status)
                                    }
                                    Text(o.itemsSummary, style = MaterialTheme.typography.bodyMedium)
                                    Text("To: ${o.deliveryAddress}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(AppConfig.formatNgn(o.totalNgn), fontWeight = FontWeight.Bold, color = EmeraldDark)
                                        StatusPill(o.paymentStatus)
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
