package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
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
import com.example.data.*
import com.example.ui.theme.EmeraldDark
import com.example.viewmodel.MarketplaceViewModel

@Composable
fun RequestsScreen(
    viewModel: MarketplaceViewModel,
    prefillDiscovery: SmartDiscoveryResult?,
    onClearPrefill: () -> Unit,
) {
    var selectedTab by remember { mutableIntStateOf(if (prefillDiscovery != null) 0 else 1) }
    val district by viewModel.selectedDistrict.collectAsStateWithLifecycle()
    val myJobsState by viewModel.myJobs.collectAsStateWithLifecycle()
    val proposalsState by viewModel.customerProposals.collectAsStateWithLifecycle()
    val bookingsState by viewModel.customerBookings.collectAsStateWithLifecycle()

    val myJobs = (myJobsState as? UiState.Success)?.data ?: emptyList()
    val proposals = (proposalsState as? UiState.Success)?.data ?: emptyList()
    val bookings = (bookingsState as? UiState.Success)?.data ?: emptyList()

    var reviewTarget by remember { mutableStateOf<Booking?>(null) }
    var disputeTarget by remember { mutableStateOf<Booking?>(null) }

    reviewTarget?.let { b ->
        var rating by remember { mutableIntStateOf(5) }
        var comment by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reviewTarget = null },
            title = { Text("Rate ${b.providerName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        (1..5).forEach { star ->
                            IconButton(onClick = { rating = star }) {
                                Icon(
                                    if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "$star stars",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = comment, onValueChange = { comment = it }, label = { Text("Share your feedback") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitReview(b.providerId, b.id, rating.toLong(), comment.ifBlank { "Great service!" })
                        reviewTarget = null
                    }
                ) { Text("Submit Review") }
            },
            dismissButton = { TextButton(onClick = { reviewTarget = null }) { Text("Cancel") } },
        )
    }

    disputeTarget?.let { b ->
        var reason by remember { mutableStateOf("Quality or delay issue") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { disputeTarget = null },
            title = { Text("Report Issue") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("Details & evidence notes") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitDispute(b.providerId, "BOOKING", b.id, reason, details)
                        disputeTarget = null
                    },
                    enabled = details.trim().length >= 5,
                ) { Text("Submit Report") }
            },
            dismissButton = { TextButton(onClick = { disputeTarget = null }) { Text("Cancel") } },
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PrimaryTabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Post Job") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("My Jobs (${myJobs.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Bookings (${bookings.size})") })
        }

        when (selectedTab) {
            0 -> PostJobForm(
                defaultDistrict = district,
                prefill = prefillDiscovery,
                onSubmit = { title, desc, cat, loc, minB, maxB, date, time, req, draft ->
                    viewModel.postJob(title, desc, cat, loc, minB, maxB, date, time, req, draft) {
                        onClearPrefill()
                        selectedTab = 1
                    }
                },
            )
            1 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (myJobs.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.Assignment,
                            title = "No custom jobs yet",
                            message = "Post what you need and compare quotations from providers across Nigeria.",
                            actionLabel = "Post a Job",
                            onAction = { selectedTab = 0 },
                        )
                    }
                } else {
                    items(myJobs, key = { it.id }) { job ->
                        val jobProposals = proposals.filter { it.jobId == job.id }
                        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(job.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusPill(job.status)
                                }
                                Text("${job.category} • ${job.location}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    "Budget: ${AppConfig.formatNgn(job.budgetMinNgn)} – ${AppConfig.formatNgn(job.budgetMaxNgn)} • ${job.preferredDate}",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                if (job.description.isNotBlank()) {
                                    Text(job.description, style = MaterialTheme.typography.bodyMedium)
                                }
                                if (jobProposals.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Text("Offers (${jobProposals.size})", style = MaterialTheme.typography.titleSmall)
                                    jobProposals.forEach { prop ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(prop.providerName, style = MaterialTheme.typography.titleSmall)
                                                    Text(AppConfig.formatNgn(prop.proposedPriceNgn), color = EmeraldDark, fontWeight = FontWeight.Bold)
                                                }
                                                Text("Est. ${prop.estimatedTime} • ${prop.solutionDescription}", style = MaterialTheme.typography.bodySmall)
                                                if (prop.status == "PENDING" && job.status in listOf("OPEN", "RECEIVING_OFFERS")) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(onClick = { viewModel.acceptProposal(prop, job) }, modifier = Modifier.weight(1f)) {
                                                            Text("Accept Offer")
                                                        }
                                                        OutlinedButton(onClick = { viewModel.rejectProposal(prop.id) }, modifier = Modifier.weight(1f)) {
                                                            Text("Decline")
                                                        }
                                                    }
                                                } else {
                                                    StatusPill(prop.status)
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
            2 -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (bookings.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.EventAvailable,
                            title = "No bookings yet",
                            message = "Direct bookings and accepted job quotes appear here.",
                        )
                    }
                } else {
                    items(bookings, key = { it.id }) { b ->
                        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(b.serviceTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    StatusPill(b.status)
                                }
                                Text("${b.providerName} • ${b.location}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${b.scheduledDate} at ${b.scheduledTime} • ${AppConfig.formatNgn(b.amountNgn)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    StatusPill(b.paymentStatus)
                                    if (b.paymentRef.isNotBlank()) {
                                        Text(b.paymentRef, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    if (b.status == "PENDING" || b.status == "CONFIRMED") {
                                        OutlinedButton(onClick = { viewModel.updateBookingStatus(b.id, "CANCELLED") }) { Text("Cancel") }
                                    }
                                    if (b.status == "COMPLETED") {
                                        FilledTonalButton(onClick = { reviewTarget = b }) { Text("Leave Review") }
                                    }
                                    TextButton(onClick = { disputeTarget = b }) { Text("Report Issue") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PostJobForm(
    defaultDistrict: String,
    prefill: SmartDiscoveryResult?,
    onSubmit: (title: String, desc: String, cat: String, loc: String, minB: Long, maxB: Long, date: String, time: String, req: String, draft: Boolean) -> Unit,
) {
    var title by remember(prefill) { mutableStateOf(prefill?.suggestedTitle.orEmpty()) }
    var description by remember(prefill) { mutableStateOf(prefill?.interpretedSummary.orEmpty()) }
    var category by remember(prefill) { mutableStateOf(prefill?.category?.ifBlank { "Home Services" } ?: "Home Services") }
    var location by remember(prefill) { mutableStateOf(prefill?.location?.ifBlank { defaultDistrict } ?: defaultDistrict) }
    var minBudgetText by remember(prefill) { mutableStateOf(prefill?.suggestedBudgetMinNgn?.takeIf { it > 0 }?.toString() ?: "10000") }
    var maxBudgetText by remember(prefill) { mutableStateOf(prefill?.suggestedBudgetMaxNgn?.takeIf { it > 0 }?.toString() ?: "35000") }
    var date by remember(prefill) { mutableStateOf(prefill?.preferredDate?.ifBlank { "Tomorrow" } ?: "Tomorrow") }
    var time by remember { mutableStateOf("10:00 AM") }
    var requirements by remember(prefill) { mutableStateOf(prefill?.requirements.orEmpty()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Post a Custom Job", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Describe your task and receive competitive quotes from verified professionals across Nigeria.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Job title") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("job_title_input"))
        }
        item {
            Text("Category", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AppConfig.categoryGroups, key = { it.id }) { g ->
                    FilterChip(selected = category == g.title, onClick = { category = g.title }, label = { Text(g.shortTitle) })
                }
            }
        }
        item {
            OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Job description") }, minLines = 3, modifier = Modifier.fillMaxWidth())
        }
        item {
            OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location (City / LGA / State in Nigeria)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = minBudgetText, onValueChange = { minBudgetText = it.filter(Char::isDigit) }, label = { Text("Min Budget (₦)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = maxBudgetText, onValueChange = { maxBudgetText = it.filter(Char::isDigit) }, label = { Text("Max Budget (₦)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Preferred Date") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = time, onValueChange = { time = it }, label = { Text("Preferred Time") }, singleLine = true, modifier = Modifier.weight(1f))
            }
        }
        item {
            OutlinedTextField(value = requirements, onValueChange = { requirements = it }, label = { Text("Additional requirements") }, modifier = Modifier.fillMaxWidth())
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        onSubmit(title, description, category, location, minBudgetText.toLongOrNull() ?: 0L, maxBudgetText.toLongOrNull() ?: 0L, date, time, requirements, true)
                    },
                    enabled = title.trim().length >= 3,
                    modifier = Modifier.weight(1f),
                ) { Text("Save Draft") }
                Button(
                    onClick = {
                        onSubmit(title, description, category, location, minBudgetText.toLongOrNull() ?: 0L, maxBudgetText.toLongOrNull() ?: 0L, date, time, requirements, false)
                    },
                    enabled = title.trim().length >= 3 && location.isNotBlank(),
                    modifier = Modifier.weight(1f).testTag("publish_job_button"),
                ) { Text("Publish Job") }
            }
        }
    }
}
