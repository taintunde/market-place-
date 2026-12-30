package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.data.JobRequest
import com.example.data.UiState
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldGreen
import com.example.viewmodel.MarketplaceViewModel

@Composable
fun ProviderScreen(viewModel: MarketplaceViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    val providersState by viewModel.providers.collectAsStateWithLifecycle()
    val servicesState by viewModel.services.collectAsStateWithLifecycle()
    val openJobsState by viewModel.openJobs.collectAsStateWithLifecycle()
    val bookingsState by viewModel.providerBookings.collectAsStateWithLifecycle()
    val payoutsState by viewModel.myPayouts.collectAsStateWithLifecycle()
    val settingsState by viewModel.platformSettings.collectAsStateWithLifecycle()
    val district by viewModel.selectedDistrict.collectAsStateWithLifecycle()

    val myProfile = (providersState as? UiState.Success)?.data?.firstOrNull { it.userId == viewModel.currentUserId }
    val myServices = (servicesState as? UiState.Success)?.data?.filter { it.providerId == viewModel.currentUserId } ?: emptyList()
    val openJobs = (openJobsState as? UiState.Success)?.data ?: emptyList()
    val bookings = (bookingsState as? UiState.Success)?.data ?: emptyList()
    val payouts = (payoutsState as? UiState.Success)?.data ?: emptyList()
    val settings = (settingsState as? UiState.Success)?.data ?: com.example.data.PlatformSettings()

    val completedJobs = bookings.count { it.status == "COMPLETED" }
    val pendingBookings = bookings.count { it.status == "PENDING" || it.status == "CONFIRMED" }
    val grossRevenue = bookings.filter { it.status == "COMPLETED" || it.paymentStatus == "SANDBOX_PAID" }.sumOf { it.amountNgn - it.commissionNgn }

    var showCreateService by remember { mutableStateOf(false) }
    var quoteJob by remember { mutableStateOf<JobRequest?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showPayoutDialog by remember { mutableStateOf(false) }

    if (showCreateService) {
        CreateServiceDialog(
            defaultDistrict = district,
            onDismiss = { showCreateService = false },
            onSave = { title, cat, sub, desc, method, price, loc ->
                viewModel.createService(title, cat, sub, desc, method, price, loc, "Mon–Sat, 8:00 AM – 6:00 PM")
                showCreateService = false
            },
        )
    }

    quoteJob?.let { job ->
        var priceText by remember { mutableStateOf(job.budgetMinNgn.takeIf { it > 0 }?.toString() ?: "15000") }
        var eta by remember { mutableStateOf("Same day") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { quoteJob = null },
            title = { Text("Submit Quote") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(job.title, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter(Char::isDigit) }, label = { Text("Your Price (₦)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = eta, onValueChange = { eta = it }, label = { Text("Est. completion time") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Proposed solution") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitProposal(job, priceText.toLongOrNull() ?: 0L, eta, desc.ifBlank { "Ready to execute in ${job.location}." })
                        quoteJob = null
                    }
                ) { Text("Send Quote") }
            },
            dismissButton = { TextButton(onClick = { quoteJob = null }) { Text("Cancel") } },
        )
    }

    if (showProfileDialog) {
        var name by remember { mutableStateOf(myProfile?.displayName.orEmpty()) }
        var headline by remember { mutableStateOf(myProfile?.headline.orEmpty()) }
        var category by remember { mutableStateOf(myProfile?.category ?: "Home Services") }
        var location by remember { mutableStateOf(myProfile?.location ?: district) }
        var bio by remember { mutableStateOf(myProfile?.bio.orEmpty()) }
        var rate by remember { mutableStateOf(myProfile?.hourlyRateNgn?.toString() ?: "5000") }
        var available by remember { mutableStateOf(myProfile?.available ?: true) }
        var reqVerify by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Provider Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Business / Pro Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = headline, onValueChange = { headline = it }, label = { Text("Headline (e.g. Certified Electrician)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Nigeria Location (City / LGA / State)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = rate, onValueChange = { rate = it.filter(Char::isDigit) }, label = { Text("Hourly Rate (₦)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio & experience") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Available for jobs", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = available, onCheckedChange = { available = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Request Identity Verification", style = MaterialTheme.typography.bodySmall)
                        Checkbox(checked = reqVerify, onCheckedChange = { reqVerify = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveProviderProfile(name, headline, category, location, bio, rate.toLongOrNull() ?: 0L, available, reqVerify)
                    showProfileDialog = false
                }) { Text("Save Profile") }
            },
            dismissButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Cancel") } },
        )
    }

    if (showPayoutDialog) {
        var amount by remember { mutableStateOf(grossRevenue.coerceAtLeast(1000L).toString()) }
        var bank by remember { mutableStateOf("GTBank •••• 0421") }
        AlertDialog(
            onDismissRequest = { showPayoutDialog = false },
            title = { Text("Request Payout (Sandbox)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amount, onValueChange = { amount = it.filter(Char::isDigit) }, label = { Text("Amount (₦)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bank, onValueChange = { bank = it }, label = { Text("Bank Account Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.requestPayout(amount.toLongOrNull() ?: 1000L, bank)
                    showPayoutDialog = false
                }) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showPayoutDialog = false }) { Text("Cancel") } },
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Dashboard") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Jobs (${openJobs.size})") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Services (${myServices.size})") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Earnings") })
        }

        when (tab) {
            0 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Provider Dashboard", style = MaterialTheme.typography.headlineMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(myProfile?.displayName ?: "Set up your pro profile", style = MaterialTheme.typography.bodySmall)
                                StatusPill(myProfile?.verificationStatus ?: "UNVERIFIED")
                            }
                        }
                        FilledTonalButton(onClick = { showProfileDialog = true }) { Text("Edit") }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatMetricCard("Total Bookings", "${bookings.size}", Icons.Default.Work, modifier = Modifier.weight(1f), accent = ElectricBlue)
                        StatMetricCard("Completed", "$completedJobs", Icons.Default.CheckCircle, modifier = Modifier.weight(1f), accent = EmeraldGreen)
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatMetricCard("Pending", "$pendingBookings", Icons.Default.Schedule, modifier = Modifier.weight(1f), accent = MaterialTheme.colorScheme.primary)
                        StatMetricCard("Net Revenue", AppConfig.formatNgn(grossRevenue), Icons.Default.AccountBalanceWallet, modifier = Modifier.weight(1f), accent = EmeraldDark)
                    }
                }
                item { SectionHeader("Incoming Bookings") }
                if (bookings.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.CalendarToday,
                            title = "No incoming bookings",
                            message = "Publish services or submit quotes on open jobs to win customers across Nigeria.",
                        )
                    }
                } else {
                    items(bookings, key = { it.id }) { b ->
                        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(b.serviceTitle, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    StatusPill(b.status)
                                }
                                Text("${b.customerName} • ${b.location} • ${AppConfig.formatNgn(b.amountNgn)}", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (b.status == "PENDING") {
                                        Button(onClick = { viewModel.updateBookingStatus(b.id, "CONFIRMED") }) { Text("Accept") }
                                        OutlinedButton(onClick = { viewModel.updateBookingStatus(b.id, "CANCELLED") }) { Text("Decline") }
                                    } else if (b.status == "CONFIRMED") {
                                        Button(onClick = { viewModel.updateBookingStatus(b.id, "IN_PROGRESS") }) { Text("Start Job") }
                                    } else if (b.status == "IN_PROGRESS") {
                                        Button(onClick = { viewModel.updateBookingStatus(b.id, "COMPLETED") }) { Text("Mark Done") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (openJobs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.WorkOutline,
                            title = "No open job requests",
                            message = "When customers post jobs anywhere in Nigeria, they appear here for quotes.",
                        )
                    }
                } else {
                    items(openJobs, key = { it.id }) { job ->
                        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(job.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusPill(job.status)
                                }
                                Text("${job.category} • ${job.location}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text("Budget: ${AppConfig.formatNgn(job.budgetMinNgn)} – ${AppConfig.formatNgn(job.budgetMaxNgn)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                if (job.description.isNotBlank()) Text(job.description, style = MaterialTheme.typography.bodyMedium)
                                if (job.customerId != viewModel.currentUserId) {
                                    Button(onClick = { quoteJob = job }) { Text("Submit Quotation") }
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
                item {
                    Button(
                        onClick = { showCreateService = true },
                        modifier = Modifier.fillMaxWidth().testTag("add_service_button"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Publish New Service Listing")
                    }
                }
                items(myServices, key = { it.id }) { svc ->
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(svc.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Switch(checked = svc.active, onCheckedChange = { viewModel.toggleService(svc.id, it) })
                            }
                            Text("${svc.subcategory} • ${svc.location} • ${AppConfig.formatNgn(svc.priceNgn)}", style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = { viewModel.deleteService(svc.id) }) {
                                Text("Delete Listing", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            3 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SandboxPaymentBanner(settings.commissionPercent.toInt())
                }
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Estimated Net Earnings", style = MaterialTheme.typography.labelMedium)
                            Text(AppConfig.formatNgn(grossRevenue), style = MaterialTheme.typography.headlineLarge, color = EmeraldDark)
                            Text("After ${settings.commissionPercent}% platform commission", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Button(onClick = { showPayoutDialog = true }) { Text("Request Payout") }
                        }
                    }
                }
                item { SectionHeader("Subscription Plans") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlanCard("FREE", 0L, "Basic profile, standard listings & open job access") { viewModel.selectPlan("FREE", 0L) }
                        PlanCard("PROFESSIONAL", settings.proPlanNgn, "Enhanced profile, analytics & promotional placement") { viewModel.selectPlan("PROFESSIONAL", settings.proPlanNgn) }
                        PlanCard("BUSINESS", settings.businessPlanNgn, "Multi-staff team management & business analytics") { viewModel.selectPlan("BUSINESS", settings.businessPlanNgn) }
                    }
                }
                if (payouts.isNotEmpty()) {
                    item { SectionHeader("Payout History") }
                    items(payouts, key = { it.id }) { p ->
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(AppConfig.formatNgn(p.amountNgn), fontWeight = FontWeight.Bold)
                                    Text("${p.bankLabel} • ${p.reference}", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(p.status)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanCard(tier: String, priceNgn: Long, desc: String, onSelect: () -> Unit) {
    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tier, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = onSelect) {
                Text(if (priceNgn == 0L) "Free" else "${AppConfig.formatNgn(priceNgn)}/mo")
            }
        }
    }
}

@Composable
private fun CreateServiceDialog(
    defaultDistrict: String,
    onDismiss: () -> Unit,
    onSave: (title: String, category: String, subcategory: String, description: String, method: String, priceNgn: Long, location: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Home Services") }
    var subcategory by remember { mutableStateOf("Electrical repairs") }
    var description by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("FIXED") }
    var priceText by remember { mutableStateOf("15000") }
    var location by remember { mutableStateOf(defaultDistrict) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publish Service") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Service Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AppConfig.categoryGroups, key = { it.id }) { g ->
                        FilterChip(
                            selected = category == g.title,
                            onClick = {
                                category = g.title
                                subcategory = g.subcategories.first()
                            },
                            label = { Text(g.shortTitle) },
                        )
                    }
                }
                OutlinedTextField(value = subcategory, onValueChange = { subcategory = it }, label = { Text("Subcategory") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FIXED", "HOURLY", "QUOTE").forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = priceText, onValueChange = { priceText = it.filter(Char::isDigit) }, label = { Text("Price (₦)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("City / State") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, category, subcategory, description, method, priceText.toLongOrNull() ?: 0L, location) },
                enabled = title.trim().length >= 3,
            ) { Text("Publish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
