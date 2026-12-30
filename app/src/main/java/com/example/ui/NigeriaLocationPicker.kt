package com.example.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.LocationHelper
import com.example.core.NigeriaLocations
import com.example.core.NigeriaState
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldGreen
import kotlinx.coroutines.launch

/**
 * Full-featured nationwide Nigeria location picker covering all 36 states + FCT (Abuja)
 * and all 774 LGAs + popular urban districts, with live GPS lookup & Google Maps launch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NigeriaLocationPickerDialog(
    currentState: String,
    currentArea: String,
    onSelect: (state: String, area: String, lat: Double, lng: Double, isGps: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allStates = remember(context) { NigeriaLocations.loadStates(context) }
    val totalLgas = remember(allStates) { NigeriaLocations.totalLgaCount(allStates) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedZone by remember { mutableStateOf("All") }
    var expandedState by remember { mutableStateOf<NigeriaState?>(NigeriaLocations.findState(currentState, allStates)) }
    var isLocating by remember { mutableStateOf(false) }
    var locationError by remember { mutableStateOf<String?>(null) }

    fun fetchGps() {
        locationError = null
        isLocating = true
        scope.launch {
            LocationHelper.getCurrentDeviceLocation(context, allStates)
                .onSuccess { resolved ->
                    isLocating = false
                    onSelect(resolved.state, resolved.area, resolved.latitude, resolved.longitude, true)
                    onDismiss()
                }
                .onFailure { err ->
                    isLocating = false
                    locationError = err.localizedMessage ?: "Unable to read GPS location."
                }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchGps()
        } else {
            locationError = "Location permission denied. You can still search all 36 states, FCT & 774 LGAs manually."
        }
    }

    val searchMatches = remember(searchQuery, allStates) {
        if (searchQuery.trim().length >= 2) NigeriaLocations.searchLocations(searchQuery, allStates, limit = 60)
        else emptyList()
    }

    val filteredStates = remember(allStates, selectedZone) {
        if (selectedZone == "All") allStates else allStates.filter { it.zone == selectedZone }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Select Nigeria Location", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "${allStates.size} States & FCT • $totalLgas LGAs & districts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_location_picker")) {
                        Icon(Icons.Default.Close, contentDescription = "Close location picker")
                    }
                }

                // GPS Current Location Button
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            if (LocationHelper.hasForegroundLocationPermission(context)) {
                                fetchGps()
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                    )
                                )
                            }
                        },
                        enabled = !isLocating,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("use_gps_button"),
                    ) {
                        if (isLocating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                            Text("Locating…")
                        } else {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Use Current GPS")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val st = expandedState ?: NigeriaLocations.findState(currentState, allStates) ?: allStates.first()
                            LocationHelper.openInGoogleMaps(
                                context,
                                st.latitude,
                                st.longitude,
                                NigeriaLocations.formatLabel(currentArea, st.name),
                            )
                        },
                        modifier = Modifier.height(48.dp).testTag("open_external_maps_btn"),
                    ) {
                        Icon(Icons.Default.Map, contentDescription = "Open Google Maps", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Maps")
                    }
                }

                locationError?.let { msg ->
                    Text(
                        text = msg,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                // Search bar for any state, capital, LGA, or district in Nigeria
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search Lagos, Lekki, Kano, Enugu, Wuse II, any LGA…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("nigeria_location_search_input"),
                )

                if (searchQuery.trim().length < 2) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        items(NigeriaLocations.geopoliticalZones) { zone ->
                            FilterChip(
                                selected = selectedZone == zone,
                                onClick = { selectedZone = zone },
                                label = { Text(zone, maxLines = 1) },
                            )
                        }
                    }
                }

                HorizontalDivider()

                if (searchQuery.trim().length >= 2) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (searchMatches.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.LocationOff,
                                    title = "No matching location",
                                    message = "Try searching by state name, capital city, or LGA across Nigeria.",
                                )
                            }
                        } else {
                            items(searchMatches, key = { "${it.first.name}_${it.second}" }) { (st, area) ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val coords = NigeriaLocations.coordinatesForText(
                                                NigeriaLocations.formatLabel(area, st.name),
                                                allStates,
                                            )
                                            onSelect(st.name, area, coords.first, coords.second, false)
                                            onDismiss()
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = EmeraldDark, modifier = Modifier.size(20.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(area, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${st.name} • ${st.zone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Browse by State -> expand to pick any LGA / popular district
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredStates, key = { it.name }) { st ->
                            val isExpanded = expandedState?.name == st.name
                            val isCurrent = currentState.equals(st.name, ignoreCase = true)
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.surface
                                ),
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { expandedState = if (isExpanded) null else st }
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(st.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                                if (isCurrent) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = EmeraldGreen, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Text(
                                                "Capital: ${st.capital} • ${st.zone} • ${st.lgas.size} LGAs",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Icon(
                                            if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse LGAs" else "Expand LGAs",
                                        )
                                    }

                                    if (isExpanded) {
                                        HorizontalDivider()
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                TextButton(
                                                    onClick = {
                                                        onSelect(st.name, st.capital, st.latitude, st.longitude, false)
                                                        onDismiss()
                                                    },
                                                ) {
                                                    Icon(Icons.Default.PinDrop, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Select ${st.capital} (Capital)")
                                                }
                                                TextButton(
                                                    onClick = {
                                                        LocationHelper.openInGoogleMaps(context, st.latitude, st.longitude, "${st.capital}, ${st.name}, Nigeria")
                                                    },
                                                ) {
                                                    Text("View Map")
                                                }
                                            }

                                            if (st.popularAreas.isNotEmpty()) {
                                                Text("Popular Districts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                                st.popularAreas.chunked(2).forEach { pair ->
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                        pair.forEach { area ->
                                                            FilterChip(
                                                                selected = isCurrent && area.equals(currentArea, ignoreCase = true),
                                                                onClick = {
                                                                    val c = NigeriaLocations.coordinatesForText(
                                                                        NigeriaLocations.formatLabel(area, st.name),
                                                                        allStates,
                                                                    )
                                                                    onSelect(st.name, area, c.first, c.second, false)
                                                                    onDismiss()
                                                                },
                                                                label = { Text(area, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                                modifier = Modifier.weight(1f),
                                                            )
                                                        }
                                                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                                                    }
                                                }
                                            }

                                            Text("Local Government Areas (${st.lgas.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            st.lgas.chunked(2).forEach { pair ->
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                    pair.forEach { lga ->
                                                        FilterChip(
                                                            selected = isCurrent && lga.equals(currentArea, ignoreCase = true),
                                                            onClick = {
                                                                val c = NigeriaLocations.coordinatesForText(
                                                                    NigeriaLocations.formatLabel(lga, st.name),
                                                                    allStates,
                                                                )
                                                                onSelect(st.name, lga, c.first, c.second, false)
                                                                onDismiss()
                                                            },
                                                            label = { Text(lga, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                            modifier = Modifier.weight(1f),
                                                        )
                                                    }
                                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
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
}
