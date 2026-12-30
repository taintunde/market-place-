package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BusinessOrg
import com.example.data.UiState
import com.example.viewmodel.MarketplaceViewModel

@Composable
fun BusinessScreen(viewModel: MarketplaceViewModel) {
    val businessesState by viewModel.myBusinesses.collectAsStateWithLifecycle()
    val employeesState by viewModel.businessEmployees.collectAsStateWithLifecycle()
    val district by viewModel.selectedDistrict.collectAsStateWithLifecycle()

    val businesses = (businessesState as? UiState.Success)?.data ?: emptyList()
    val employees = (employeesState as? UiState.Success)?.data ?: emptyList()

    var showRegisterBiz by remember { mutableStateOf(false) }
    var inviteTarget by remember { mutableStateOf<BusinessOrg?>(null) }

    if (showRegisterBiz) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Home Services") }
        var location by remember { mutableStateOf(district) }
        var cac by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRegisterBiz = false },
            title = { Text("Register Business Organisation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Registered Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Primary Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("HQ Location (City / State)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cac, onValueChange = { cac = it }, label = { Text("CAC Number (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createBusiness(name, category, location, desc, cac)
                        showRegisterBiz = false
                    },
                    enabled = name.trim().length >= 2,
                ) { Text("Register") }
            },
            dismissButton = { TextButton(onClick = { showRegisterBiz = false }) { Text("Cancel") } },
        )
    }

    inviteTarget?.let { biz ->
        var empName by remember { mutableStateOf("") }
        var empEmail by remember { mutableStateOf("") }
        var roleTitle by remember { mutableStateOf("Technician") }
        AlertDialog(
            onDismissRequest = { inviteTarget = null },
            title = { Text("Invite Staff • ${biz.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = empName, onValueChange = { empName = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = empEmail, onValueChange = { empEmail = it }, label = { Text("Google Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = roleTitle, onValueChange = { roleTitle = it }, label = { Text("Role / Permission Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.inviteEmployee(biz.id, empName, empEmail, roleTitle)
                        inviteTarget = null
                    },
                    enabled = empName.isNotBlank() && empEmail.contains("@"),
                ) { Text("Send Invite") }
            },
            dismissButton = { TextButton(onClick = { inviteTarget = null }) { Text("Cancel") } },
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Business Portal", style = MaterialTheme.typography.headlineMedium)
                Button(onClick = { showRegisterBiz = true }, modifier = Modifier.testTag("register_business_button")) {
                    Icon(Icons.Default.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Register")
                }
            }
        }
        if (businesses.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Business,
                    title = "No business organisations yet",
                    message = "Register your Nigerian company to manage multiple employees, CAC verification, and team bookings.",
                    actionLabel = "Register Business",
                    onAction = { showRegisterBiz = true },
                )
            }
        } else {
            items(businesses, key = { it.id }) { biz ->
                val team = employees.filter { it.businessId == biz.id }
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(biz.name, style = MaterialTheme.typography.titleMedium)
                                Text("${biz.category} • ${biz.location}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(biz.verificationStatus)
                        }
                        if (biz.cacNumber.isNotBlank()) {
                            Text("CAC: ${biz.cacNumber}", style = MaterialTheme.typography.labelSmall)
                        }
                        if (biz.description.isNotBlank()) {
                            Text(biz.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        HorizontalDivider()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Team Members (${team.size})", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = { inviteTarget = biz }) { Text("Invite Staff") }
                        }
                        team.forEach { emp ->
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(emp.employeeName, style = MaterialTheme.typography.labelLarge)
                                        Text("${emp.roleTitle} • ${emp.employeeEmail}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    StatusPill(emp.status)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
