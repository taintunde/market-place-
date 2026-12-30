package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.data.Dispute
import com.example.data.PlatformSettings
import com.example.data.UiState
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldGreen
import com.example.viewmodel.MarketplaceViewModel

@Composable
fun AdminScreen(viewModel: MarketplaceViewModel) {
    if (!viewModel.isAdminAccount) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(
                icon = Icons.Default.Lock,
                title = "Restricted Access",
                message = "Administrator tools are enforced server-side by Firestore security rules and verified email.",
            )
        }
        return
    }

    var tab by remember { mutableIntStateOf(0) }
    val usersState by viewModel.adminUsers.collectAsStateWithLifecycle()
    val bookingsState by viewModel.adminBookings.collectAsStateWithLifecycle()
    val disputesState by viewModel.adminDisputes.collectAsStateWithLifecycle()
    val paymentsState by viewModel.adminPayments.collectAsStateWithLifecycle()
    val auditState by viewModel.adminAuditLogs.collectAsStateWithLifecycle()
    val providersState by viewModel.providers.collectAsStateWithLifecycle()
    val settingsState by viewModel.platformSettings.collectAsStateWithLifecycle()

    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val bookings = (bookingsState as? UiState.Success)?.data ?: emptyList()
    val disputes = (disputesState as? UiState.Success)?.data ?: emptyList()
    val payments = (paymentsState as? UiState.Success)?.data ?: emptyList()
    val audits = (auditState as? UiState.Success)?.data ?: emptyList()
    val providers = (providersState as? UiState.Success)?.data ?: emptyList()
    val settings = (settingsState as? UiState.Success)?.data ?: PlatformSettings()

    var resolveTarget by remember { mutableStateOf<Dispute?>(null) }
    val totalVolume = payments.sumOf { it.amountNgn }
    val platformRevenue = payments.sumOf { it.commissionNgn }

    resolveTarget?.let { d ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resolveTarget = null },
            title = { Text("Resolve Dispute") },
            text = {
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Resolution notes") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.resolveDispute(d.id, "RESOLVED", note.ifBlank { "Reviewed and resolved by admin." })
                    resolveTarget = null
                }) { Text("Mark Resolved") }
            },
            dismissButton = { TextButton(onClick = { resolveTarget = null }) { Text("Cancel") } },
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Overview") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Verify (${providers.size})") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Disputes (${disputes.size})") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Settings") })
            Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("Audit Log") })
        }

        when (tab) {
            0 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Text("Admin Console", style = MaterialTheme.typography.headlineMedium) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatMetricCard("Users", "${users.size}", Icons.Default.People, modifier = Modifier.weight(1f), accent = ElectricBlue)
                        StatMetricCard("Providers", "${providers.size}", Icons.Default.Verified, modifier = Modifier.weight(1f), accent = EmeraldGreen)
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatMetricCard("Bookings", "${bookings.size}", Icons.Default.Event, modifier = Modifier.weight(1f), accent = ElectricBlue)
                        StatMetricCard("Disputes", "${disputes.count { it.status == "OPEN" }}", Icons.Default.ReportProblem, modifier = Modifier.weight(1f), accent = MaterialTheme.colorScheme.error)
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatMetricCard("GMV (Sandbox)", AppConfig.formatNgn(totalVolume), Icons.Default.Payments, modifier = Modifier.weight(1f), accent = EmeraldDark)
                        StatMetricCard("Revenue", AppConfig.formatNgn(platformRevenue), Icons.AutoMirrored.Filled.TrendingUp, modifier = Modifier.weight(1f), accent = EmeraldGreen)
                    }
                }
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Development Pilot Seed", style = MaterialTheme.typography.titleMedium)
                            Text("Explicitly load sample Abuja restaurant, menu items, launch promo, and default global settings into Firestore.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { viewModel.seedPilotData() }, modifier = Modifier.testTag("seed_pilot_button")) {
                                Text("Load Abuja Pilot Sample Data")
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(providers, key = { it.id }) { pro ->
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(pro.displayName, style = MaterialTheme.typography.titleSmall)
                                StatusPill(pro.verificationStatus)
                            }
                            Text("${pro.category} • ${pro.location}", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { viewModel.verifyProvider(pro.userId, "IDENTITY_VERIFIED") }) { Text("Approve ID") }
                                OutlinedButton(onClick = { viewModel.verifyProvider(pro.userId, "UNVERIFIED") }) { Text("Revoke") }
                            }
                        }
                    }
                }
            }
            2 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (disputes.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.CheckCircle, "No disputes", "All clear in Abuja.") }
                } else {
                    items(disputes, key = { it.id }) { d ->
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(d.reason, style = MaterialTheme.typography.titleSmall)
                                    StatusPill(d.status)
                                }
                                Text(d.details, style = MaterialTheme.typography.bodySmall)
                                if (d.status != "RESOLVED") {
                                    Button(onClick = { resolveTarget = d }) { Text("Resolve") }
                                }
                            }
                        }
                    }
                }
            }
            3 -> {
                var brand by remember(settings.brandName) { mutableStateOf(settings.brandName) }
                var city by remember(settings.city) { mutableStateOf(settings.city) }
                var comm by remember(settings.commissionPercent) { mutableStateOf(settings.commissionPercent.toString()) }
                var proPrice by remember(settings.proPlanNgn) { mutableStateOf(settings.proPlanNgn.toString()) }
                var bizPrice by remember(settings.businessPlanNgn) { mutableStateOf(settings.businessPlanNgn.toString()) }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item { Text("Global Configuration", style = MaterialTheme.typography.headlineMedium) }
                    item { OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand Name") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Launch City") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = comm, onValueChange = { comm = it.filter(Char::isDigit) }, label = { Text("Platform Commission (%)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = proPrice, onValueChange = { proPrice = it.filter(Char::isDigit) }, label = { Text("Professional Plan (₦/mo)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                    item { OutlinedTextField(value = bizPrice, onValueChange = { bizPrice = it.filter(Char::isDigit) }, label = { Text("Business Plan (₦/mo)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                    item {
                        Button(
                            onClick = {
                                viewModel.savePlatformSettings(
                                    brand, city,
                                    comm.toLongOrNull() ?: 12L,
                                    proPrice.toLongOrNull() ?: 8500L,
                                    bizPrice.toLongOrNull() ?: 25000L,
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Save Global Settings") }
                    }
                }
            }
            4 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(audits, key = { it.id }) { a ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${a.action} • ${a.targetType}", style = MaterialTheme.typography.labelLarge)
                            Text(a.summary, style = MaterialTheme.typography.bodySmall)
                            Text(a.actorEmail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
