package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.data.Dispute
import com.example.data.PlatformSettings
import com.example.data.UiState
import com.example.data.UserAccount
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldGreen
import com.example.viewmodel.MarketplaceViewModel
import java.text.SimpleDateFormat
import java.util.Locale

private val userRoleFilters = listOf("ALL", "CUSTOMER", "PROVIDER", "BUSINESS_OWNER")

@Composable
fun AdminScreen(viewModel: MarketplaceViewModel) {
    if (!viewModel.isAdminAccount) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(
                icon = Icons.Default.Lock,
                title = "Restricted Access",
                message = "Management tools are hidden from end users and enforced server-side by Firestore security rules.",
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
    var selectedUser by remember { mutableStateOf<UserAccount?>(null) }
    var userSearch by remember { mutableStateOf("") }
    var roleFilter by remember { mutableStateOf("ALL") }

    val totalVolume = payments.sumOf { it.amountNgn }
    val platformRevenue = payments.sumOf { it.commissionNgn }
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("en-NG")) }

    val filteredUsers = remember(users, userSearch, roleFilter) {
        val q = userSearch.trim().lowercase()
        users.filter { u ->
            val matchesRole = roleFilter == "ALL" || u.role == roleFilter || u.roles.contains(roleFilter)
            val matchesQuery = q.isEmpty() ||
                u.displayName.lowercase().contains(q) ||
                u.email.lowercase().contains(q) ||
                u.phone.lowercase().contains(q) ||
                u.location.lowercase().contains(q)
            matchesRole && matchesQuery
        }.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    val distinctLocations = remember(users, providers) {
        (users.map { it.location } + providers.map { it.location })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
    }

    selectedUser?.let { u ->
        val userBookingsCount = bookings.count { it.customerId == u.userId || it.providerId == u.userId }
        val userDisputesCount = disputes.count { it.reporterId == u.userId || it.againstId == u.userId }
        val joined = u.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Not recorded"
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            icon = { Icon(Icons.Default.Person, contentDescription = null) },
            title = { Text(u.displayName.ifBlank { "Unnamed User" }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminDetailRow("Email", u.email.ifBlank { "—" })
                    AdminDetailRow("Email Verified", if (u.emailVerifiedFlag) "Yes" else "No")
                    AdminDetailRow("Phone", u.phone.ifBlank { "Not provided" })
                    AdminDetailRow("Location", u.location.ifBlank { "—" })
                    AdminDetailRow("Primary Role", u.role)
                    AdminDetailRow("All Roles", u.roles.ifEmpty { listOf(u.role) }.joinToString(", "))
                    AdminDetailRow("Bookings", "$userBookingsCount")
                    AdminDetailRow("Disputes", "$userDisputesCount")
                    AdminDetailRow("Joined", joined)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedUser = null }) { Text("Close") }
            },
        )
    }

    resolveTarget?.let { d ->
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resolveTarget = null },
            title = { Text("Resolve Dispute") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Resolution notes") },
                    modifier = Modifier.fillMaxWidth(),
                )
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
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Overview") }, modifier = Modifier.testTag("admin_tab_overview"))
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Users (${users.size})") }, modifier = Modifier.testTag("admin_tab_users"))
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Verify (${providers.size})") }, modifier = Modifier.testTag("admin_tab_verify"))
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Disputes (${disputes.size})") }, modifier = Modifier.testTag("admin_tab_disputes"))
            Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("Payments (${payments.size})") }, modifier = Modifier.testTag("admin_tab_payments"))
            Tab(selected = tab == 5, onClick = { tab = 5 }, text = { Text("Settings") }, modifier = Modifier.testTag("admin_tab_settings"))
            Tab(selected = tab == 6, onClick = { tab = 6 }, text = { Text("Audit Log") }, modifier = Modifier.testTag("admin_tab_audit"))
        }

        when (tab) {
            0 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Management Console", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = "Authorized admin: ${viewModel.userEmail}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatMetricCard("Users", "${users.size}", Icons.Default.People, modifier = Modifier.weight(1f), accent = ElectricBlue)
                        StatMetricCard("Providers", "${providers.size}", Icons.Default.Verified, modifier = Modifier.weight(1f), accent = EmeraldGreen)
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StatMetricCard("Bookings", "${bookings.size}", Icons.Default.Event, modifier = Modifier.weight(1f), accent = ElectricBlue)
                        StatMetricCard("Open Disputes", "${disputes.count { it.status == "OPEN" }}", Icons.Default.ReportProblem, modifier = Modifier.weight(1f), accent = MaterialTheme.colorScheme.error)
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
                            Text("Account Breakdown", style = MaterialTheme.typography.titleMedium)
                            val customersCount = users.count { it.role == "CUSTOMER" || it.roles.contains("CUSTOMER") }
                            val providerUsersCount = users.count { it.role == "PROVIDER" || it.roles.contains("PROVIDER") }
                            val businessUsersCount = users.count { it.role == "BUSINESS_OWNER" || it.roles.contains("BUSINESS_OWNER") }
                            val verifiedPros = providers.count { it.verificationStatus == "IDENTITY_VERIFIED" || it.verificationStatus == "BUSINESS_VERIFIED" }
                            AdminDetailRow("Customers", "$customersCount")
                            AdminDetailRow("Provider Accounts", "$providerUsersCount")
                            AdminDetailRow("Business Owners", "$businessUsersCount")
                            AdminDetailRow("Verified Pros", "$verifiedPros")
                            AdminDetailRow("Active Areas Covered", "${distinctLocations.size}")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                OutlinedButton(onClick = { tab = 1 }, modifier = Modifier.weight(1f)) {
                                    Text("View Users", maxLines = 1)
                                }
                                OutlinedButton(onClick = { tab = 4 }, modifier = Modifier.weight(1f)) {
                                    Text("Payments", maxLines = 1)
                                }
                            }
                        }
                    }
                }
                item {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Development Pilot Seed", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Explicitly load sample Nigerian restaurant, menu items, launch promo, and default global settings into Firestore.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = { viewModel.seedPilotData() }, modifier = Modifier.testTag("seed_pilot_button")) {
                                Text("Load Pilot Sample Data")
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
                item {
                    OutlinedTextField(
                        value = userSearch,
                        onValueChange = { userSearch = it },
                        label = { Text("Search users by name, email, phone, or location") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = if (userSearch.isNotBlank()) {
                            {
                                IconButton(onClick = { userSearch = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_user_search"),
                    )
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(userRoleFilters) { role ->
                            val label = when (role) {
                                "ALL" -> "All (${users.size})"
                                "BUSINESS_OWNER" -> "Business"
                                else -> role.lowercase().replaceFirstChar { it.uppercase() }
                            }
                            FilterChip(
                                selected = roleFilter == role,
                                onClick = { roleFilter = role },
                                label = { Text(label) },
                            )
                        }
                    }
                }
                if (filteredUsers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.PeopleOutline,
                            title = "No matching users",
                            message = "Try adjusting your search or role filter.",
                        )
                    }
                } else {
                    items(filteredUsers, key = { it.userId.ifBlank { it.id } }) { u ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedUser = u },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = u.displayName.ifBlank { u.email }.take(1).uppercase().ifBlank { "?" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = u.displayName.ifBlank { "Unnamed User" },
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        StatusPill(u.role)
                                    }
                                    Text(
                                        text = u.email.ifBlank { "No email" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            u.phone.takeIf { it.isNotBlank() },
                                            u.location.takeIf { it.isNotBlank() },
                                        ).joinToString(" • ").ifBlank { "Location not set" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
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
                if (providers.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.VerifiedUser, "No providers yet", "Provider profiles submitted by users will appear here for review.") }
                } else {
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
            }

            3 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (disputes.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.CheckCircle, "No disputes", "All clear across Nigeria.") }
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

            4 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (payments.isEmpty()) {
                    item { EmptyStateCard(Icons.AutoMirrored.Filled.ReceiptLong, "No payments yet", "Transaction records across bookings, food, and deliveries will show here.") }
                } else {
                    items(payments.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { p ->
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${p.orderType} • ${p.gateway}", style = MaterialTheme.typography.titleSmall)
                                    StatusPill(p.status)
                                }
                                Text(p.transactionRef, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "Total ${AppConfig.formatNgn(p.amountNgn)} • Fee ${AppConfig.formatNgn(p.commissionNgn)} • Net ${AppConfig.formatNgn(p.netAmountNgn)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            5 -> {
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
                    item { OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("Operating Region") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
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

            6 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (audits.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.History, "No audit events", "Administrative changes will appear here.") }
                } else {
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
}

@Composable
private fun AdminDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
