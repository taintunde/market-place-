package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.AppConfig
import com.example.ui.theme.*

fun categoryIcon(idOrName: String): ImageVector = when (idOrName.lowercase()) {
    "home", "home services", "plumbing", "electrical repairs", "cleaning", "carpentry", "painting", "laundry", "appliance repairs" -> Icons.Default.HomeRepairService
    "food", "food & catering", "restaurants", "food vendors", "private chefs", "catering", "meal preparation" -> Icons.Default.Restaurant
    "delivery", "delivery & errands", "dispatch riders", "parcel delivery", "shopping assistance", "personal errands", "moving services" -> Icons.Default.LocalShipping
    "digital", "digital & creative", "graphic design", "web development", "software development", "video editing", "photography", "digital marketing" -> Icons.Default.LaptopMac
    "education", "personal", "education & personal", "private tutoring", "personal training", "babysitting", "administrative assistance" -> Icons.Default.School
    "automotive", "auto", "mechanics", "car washing", "vehicle maintenance", "roadside assistance" -> Icons.Default.DirectionsCar
    else -> Icons.Default.Category
}

@Composable
fun BannerImageCard(
    drawableRes: Int,
    badge: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(drawableRes) else null
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(172.dp)
            .let { if (onClick != null) it.clickable { onClick() } else it },
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = drawableRes,
                contentDescription = title,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(DeepNavy.copy(alpha = 0.92f), DeepNavy.copy(alpha = 0.45f), Color.Transparent)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.75f)
                    .padding(18.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    color = EmeraldGreen.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepNavy,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = PureWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StatusPill(status: String, modifier: Modifier = Modifier) {
    val normalized = status.uppercase()
    val (bg, fg) = when (normalized) {
        "VERIFIED", "IDENTITY_VERIFIED", "BUSINESS_VERIFIED", "COMPLETED", "DELIVERED", "ACCEPTED", "CONFIRMED", "PAID", "SANDBOX_PAID", "SANDBOX_COMPLETED", "ACTIVE", "SANDBOX_ACTIVE" ->
            EmeraldContainer to EmeraldOnContainer
        "OPEN", "RECEIVING_OFFERS", "IN_PROGRESS", "OUT_FOR_DELIVERY", "PREPARING", "READY_FOR_PICKUP", "PICKED_UP", "IN_TRANSIT" ->
            ElectricBlueContainer to ElectricBlueOnContainer
        "PENDING", "IDENTITY_PENDING", "BUSINESS_PENDING", "DRAFT", "UNDER_REVIEW", "INVITED", "UNPAID" ->
            AmberContainer to AmberOnContainer
        "CANCELLED", "DISPUTED", "REJECTED", "FAILED", "SUSPENDED" ->
            RoseContainer to RoseOnContainer
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp), modifier = modifier) {
        Text(
            text = status.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun VerifiedBadge(verificationStatus: String) {
    val isVerified = verificationStatus in listOf("IDENTITY_VERIFIED", "BUSINESS_VERIFIED")
    if (isVerified) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(Icons.Default.Verified, contentDescription = "Verified", tint = EmeraldGreen, modifier = Modifier.size(16.dp))
            Text(
                text = if (verificationStatus == "BUSINESS_VERIFIED") "Verified Biz" else "Verified",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldDark,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                FilledTonalButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun StatMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(10.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun DistrictPickerDialog(
    current: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Abuja District") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AppConfig.abujaDistricts.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { d ->
                            FilterChip(
                                selected = d == current,
                                onClick = { onSelect(d); onDismiss() },
                                label = { Text(d, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SandboxPaymentBanner(commissionPercent: Int) {
    Surface(
        color = AmberContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Default.Info, contentDescription = null, tint = AmberOnContainer, modifier = Modifier.size(18.dp))
            Text(
                text = "Sandbox payment mode ($commissionPercent% platform commission). Live Paystack / Flutterwave charges require server webhook keys.",
                style = MaterialTheme.typography.bodySmall,
                color = AmberOnContainer,
            )
        }
    }
}
