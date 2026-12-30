package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.data.UiState
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.PureWhite
import com.example.viewmodel.MarketplaceViewModel
import com.example.viewmodel.WorkspaceMode

@Composable
fun ProfileScreen(
    viewModel: MarketplaceViewModel,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val userState by viewModel.userAccount.collectAsStateWithLifecycle()
    val workspaceMode by viewModel.workspaceMode.collectAsStateWithLifecycle()
    val paymentsState by viewModel.myPayments.collectAsStateWithLifecycle()
    val notifsState by viewModel.notifications.collectAsStateWithLifecycle()

    val account = (userState as? UiState.Success)?.data
    val payments = (paymentsState as? UiState.Success)?.data ?: emptyList()
    val notifs = (notifsState as? UiState.Success)?.data ?: emptyList()

    val selectedState by viewModel.selectedState.collectAsStateWithLifecycle()
    var name by remember(account?.displayName) { mutableStateOf(account?.displayName.orEmpty()) }
    var phone by remember(account?.phone) { mutableStateOf(account?.phone.orEmpty()) }
    var location by remember(account?.location) { mutableStateOf(account?.location ?: AppConfig.abujaDistricts.first()) }
    var chosenState by remember(selectedState) { mutableStateOf(selectedState) }
    var showDistrictPicker by remember { mutableStateOf(false) }

    if (showDistrictPicker) {
        NigeriaLocationPickerDialog(
            currentState = chosenState,
            currentArea = location,
            onSelect = { st, area, lat, lng, gps ->
                chosenState = st
                location = com.example.core.NigeriaLocations.formatLabel(area, st)
                viewModel.setNigeriaLocation(st, area, lat, lng, gps)
            },
            onDismiss = { showDistrictPicker = false },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = DeepNavy)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (account?.displayName?.takeIf { it.isNotBlank() } ?: viewModel.userEmail).take(1).uppercase(),
                            color = PureWhite,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(account?.displayName?.ifBlank { "Marketplace User" } ?: "Marketplace User", color = PureWhite, style = MaterialTheme.typography.titleLarge)
                        Text(viewModel.userEmail, color = PureWhite.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        StatusPill(workspaceMode.name)
                    }
                }
            }
        }

        // Workspace Role Switcher
        item {
            SectionHeader("Switch Workspace Role")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = workspaceMode == WorkspaceMode.CUSTOMER,
                    onClick = { viewModel.setWorkspaceMode(WorkspaceMode.CUSTOMER) },
                    label = { Text("Customer") },
                    modifier = Modifier.weight(1f).testTag("role_customer"),
                )
                FilterChip(
                    selected = workspaceMode == WorkspaceMode.PROVIDER,
                    onClick = { viewModel.setWorkspaceMode(WorkspaceMode.PROVIDER) },
                    label = { Text("Provider") },
                    modifier = Modifier.weight(1f).testTag("role_provider"),
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = workspaceMode == WorkspaceMode.BUSINESS,
                    onClick = { viewModel.setWorkspaceMode(WorkspaceMode.BUSINESS) },
                    label = { Text("Business Portal") },
                    modifier = Modifier.weight(1f).testTag("role_business"),
                )
                if (viewModel.isAdminAccount) {
                    FilterChip(
                        selected = workspaceMode == WorkspaceMode.ADMIN,
                        onClick = { viewModel.setWorkspaceMode(WorkspaceMode.ADMIN) },
                        label = { Text("Admin") },
                        modifier = Modifier.weight(1f).testTag("role_admin"),
                    )
                }
            }
        }

        // Profile Details Form
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Account Details", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone Number (Nigeria +234)") },
                        placeholder = { Text("0803 123 4567") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(onClick = { showDistrictPicker = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Location: ${com.example.core.NigeriaLocations.formatLabel(location, chosenState)}")
                    }
                    Button(
                        onClick = {
                            val roleStr = when (workspaceMode) {
                                WorkspaceMode.PROVIDER -> "PROVIDER"
                                WorkspaceMode.BUSINESS -> "BUSINESS_OWNER"
                                else -> "CUSTOMER"
                            }
                            viewModel.updateProfile(name, phone, location, roleStr)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_profile_button"),
                    ) { Text("Save Profile") }
                }
            }
        }

        // Transaction History
        item { SectionHeader("Transactions (Sandbox)") }
        if (payments.isEmpty()) {
            item {
                Text("No payment records yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(payments, key = { it.id }) { p ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("${p.orderType} • ${p.gateway}", style = MaterialTheme.typography.labelLarge)
                            Text(p.transactionRef, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(AppConfig.formatNgn(p.amountNgn), fontWeight = FontWeight.Bold)
                            StatusPill(p.status)
                        }
                    }
                }
            }
        }

        // Notifications
        if (notifs.isNotEmpty()) {
            item { SectionHeader("Notifications") }
            items(notifs.take(5), key = { it.id }) { n ->
                Card(
                    onClick = { if (!n.read) viewModel.markNotificationRead(n.id) },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(n.title, style = MaterialTheme.typography.titleSmall)
                        Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = { performSignOut(credentialManager, scope, onSignedOut) },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
