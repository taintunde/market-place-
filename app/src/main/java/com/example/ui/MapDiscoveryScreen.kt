package com.example.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppConfig
import com.example.core.LocationHelper
import com.example.core.NigeriaLocations
import com.example.data.UiState
import com.example.ui.theme.*
import com.example.viewmodel.MarketplaceViewModel
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.launch

/**
 * Interactive nationwide Google Maps explorer for Nigeria.
 * Uses embedded GoogleMap Compose SDK when GOOGLE_MAPS_API_KEY is configured in Secrets,
 * and gracefully falls back to GPS + Nigeria state/LGA directory + native Google Maps app intents otherwise.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapDiscoveryScreen(
    viewModel: MarketplaceViewModel,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allStates = remember(context) { NigeriaLocations.loadStates(context) }
    val mapsConfigured = remember { LocationHelper.isMapsApiKeyConfigured() }

    val selectedState by viewModel.selectedState.collectAsStateWithLifecycle()
    val selectedArea by viewModel.selectedDistrict.collectAsStateWithLifecycle()
    val selectedCoords by viewModel.selectedCoords.collectAsStateWithLifecycle()
    val isGps by viewModel.isGpsLocation.collectAsStateWithLifecycle()
    val servicesState by viewModel.services.collectAsStateWithLifecycle()
    val providersState by viewModel.providers.collectAsStateWithLifecycle()
    val restaurantsState by viewModel.restaurants.collectAsStateWithLifecycle()

    val services = (servicesState as? UiState.Success)?.data?.filter { it.active } ?: emptyList()
    val providers = (providersState as? UiState.Success)?.data ?: emptyList()
    val restaurants = (restaurantsState as? UiState.Success)?.data ?: emptyList()

    var hasLocationPermission by remember { mutableStateOf(LocationHelper.hasForegroundLocationPermission(context)) }
    var isLocating by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var showStatesLayer by remember { mutableStateOf(true) }
    var selectedZone by remember { mutableStateOf("All") }

    val currentLatLng = remember(selectedCoords) { LatLng(selectedCoords.first, selectedCoords.second) }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(currentLatLng, 10.5f)
    }

    LaunchedEffect(selectedCoords) {
        if (mapsConfigured) {
            cameraPositionState.animate(
                CameraUpdateFactory.newLatLngZoom(LatLng(selectedCoords.first, selectedCoords.second), 10.5f)
            )
        }
    }

    fun requestGpsFix() {
        isLocating = true
        scope.launch {
            LocationHelper.getCurrentDeviceLocation(context, allStates)
                .onSuccess { resolved ->
                    isLocating = false
                    viewModel.setNigeriaLocation(resolved.state, resolved.area, resolved.latitude, resolved.longitude, true)
                    viewModel.emitToast("Located: ${resolved.displayLabel}")
                }
                .onFailure { err ->
                    isLocating = false
                    viewModel.emitToast(err.localizedMessage ?: "Could not fetch GPS position.")
                }
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) requestGpsFix()
        else viewModel.emitToast("Location permission denied — pick any state or LGA below.")
    }

    if (showPicker) {
        NigeriaLocationPickerDialog(
            currentState = selectedState,
            currentArea = selectedArea,
            onSelect = { st, area, lat, lng, gps ->
                viewModel.setNigeriaLocation(st, area, lat, lng, gps)
            },
            onDismiss = { showPicker = false },
        )
    }

    val sortedStates = remember(allStates, selectedCoords, selectedZone) {
        val base = if (selectedZone == "All") allStates else allStates.filter { it.zone == selectedZone }
        base.sortedBy { NigeriaLocations.haversineKm(selectedCoords.first, selectedCoords.second, it.latitude, it.longitude) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Nigeria Map", maxLines = 1)
                        Text(
                            NigeriaLocations.formatLabel(selectedArea, selectedState) + if (isGps) " (GPS)" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("map_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showPicker = true },
                        modifier = Modifier.testTag("map_search_location_btn"),
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search Nigerian states and LGAs")
                    }
                    IconButton(
                        onClick = {
                            if (hasLocationPermission) requestGpsFix()
                            else permLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                            )
                        },
                        modifier = Modifier.testTag("map_my_location_btn"),
                    ) {
                        if (isLocating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.MyLocation, contentDescription = "Locate me")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    LocationHelper.openInGoogleMaps(
                        context,
                        selectedCoords.first,
                        selectedCoords.second,
                        NigeriaLocations.formatLabel(selectedArea, selectedState),
                    )
                },
                icon = { Icon(Icons.Default.Directions, contentDescription = null) },
                text = { Text("Open Google Maps") },
                modifier = Modifier.testTag("open_google_maps_fab"),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (mapsConfigured) {
                // Live embedded Google Map SDK
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                ) {
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraPositionState,
                        properties = MapProperties(isMyLocationEnabled = hasLocationPermission),
                        uiSettings = MapUiSettings(
                            zoomControlsEnabled = true,
                            myLocationButtonEnabled = false,
                            mapToolbarEnabled = true,
                        ),
                        onMapClick = { latLng ->
                            val nearest = NigeriaLocations.nearestState(latLng.latitude, latLng.longitude, allStates)
                            viewModel.setNigeriaLocation(
                                state = nearest.name,
                                area = nearest.capital,
                                latitude = latLng.latitude,
                                longitude = latLng.longitude,
                                isGps = false,
                            )
                        },
                    ) {
                        // Selected pin
                        key(selectedCoords) {
                            Marker(
                                state = remember(selectedCoords) { MarkerState(position = currentLatLng) },
                                title = NigeriaLocations.formatLabel(selectedArea, selectedState),
                                snippet = "Selected service location",
                                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE),
                            )
                        }

                        // All 37 Nigerian states/FCT capitals
                        if (showStatesLayer) {
                            allStates.forEach { st ->
                                val pos = LatLng(st.latitude, st.longitude)
                                Marker(
                                    state = remember(st.name) { MarkerState(position = pos) },
                                    title = "${st.capital}, ${st.name}",
                                    snippet = "${st.zone} • ${st.lgas.size} LGAs",
                                    onClick = {
                                        viewModel.setNigeriaLocation(st.name, st.capital, st.latitude, st.longitude, false)
                                        false
                                    },
                                )
                            }
                        }

                        // Live services
                        services.forEach { svc ->
                            val c = NigeriaLocations.coordinatesForText(svc.location, allStates)
                            val pos = LatLng(c.first, c.second)
                            Marker(
                                state = remember(svc.id, svc.location) { MarkerState(position = pos) },
                                title = svc.title,
                                snippet = "${AppConfig.formatNgn(svc.priceNgn)} • ${svc.location}",
                                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN),
                            )
                        }

                        // Live restaurants
                        restaurants.forEach { rest ->
                            val c = NigeriaLocations.coordinatesForText(rest.location, allStates)
                            val pos = LatLng(c.first, c.second)
                            Marker(
                                state = remember(rest.id, rest.location) { MarkerState(position = pos) },
                                title = rest.name,
                                snippet = "${rest.cuisine} • ${rest.location}",
                                icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE),
                            )
                        }
                    }

                    // Layer toggle chip
                    FilterChip(
                        selected = showStatesLayer,
                        onClick = { showStatesLayer = !showStatesLayer },
                        label = { Text("37 States") },
                        leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        ),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                    )
                }
            } else {
                // Graceful fallback banner when GOOGLE_MAPS_API_KEY is not configured
                Surface(
                    color = DeepNavy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Map, contentDescription = null, tint = EmeraldGreen)
                            Text("Google Maps Access Ready", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        }
                        Text(
                            "Add your GOOGLE_MAPS_API_KEY in the AI Studio Secrets panel to enable the embedded live map. You can still browse all 36 states, FCT & 774 LGAs, detect GPS, and open pins directly in Google Maps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.8f),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showPicker = true },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldGreen, contentColor = DeepNavy),
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("All 774 LGAs")
                            }
                            OutlinedButton(
                                onClick = {
                                    LocationHelper.openInGoogleMaps(
                                        context,
                                        selectedCoords.first,
                                        selectedCoords.second,
                                        NigeriaLocations.formatLabel(selectedArea, selectedState),
                                    )
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                            ) {
                                Text("Launch Maps App")
                            }
                        }
                    }
                }
            }

            // Zone filter strip
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(NigeriaLocations.geopoliticalZones) { zone ->
                    FilterChip(
                        selected = selectedZone == zone,
                        onClick = { selectedZone = zone },
                        label = { Text(zone, maxLines = 1) },
                    )
                }
            }

            // Nearby States & Live Marketplace Counts sorted by distance from selected/GPS coordinates
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    val nearbyCount = providers.size + services.size + restaurants.size
                    Text(
                        "${sortedStates.size} States & FCT • $nearbyCount live marketplace pin(s) • sorted by distance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                items(sortedStates, key = { it.name }) { st ->
                    val km = NigeriaLocations.haversineKm(selectedCoords.first, selectedCoords.second, st.latitude, st.longitude)
                    val isSelected = st.name.equals(selectedState, ignoreCase = true)
                    val countInState = services.count { it.location.contains(st.name, true) || it.location.contains(st.capital, true) } +
                        providers.count { it.location.contains(st.name, true) || it.location.contains(st.capital, true) } +
                        restaurants.count { it.location.contains(st.name, true) || it.location.contains(st.capital, true) }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setNigeriaLocation(st.name, st.capital, st.latitude, st.longitude, false)
                            },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${st.name} (${st.capital})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "${st.zone} • ${st.lgas.size} LGAs • ${if (km < 5) "Selected" else NigeriaLocations.formatDistanceKm(km)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (countInState > 0) {
                                    Text(
                                        "$countInState active listing(s)/pro(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldDark,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    LocationHelper.openInGoogleMaps(
                                        context,
                                        st.latitude,
                                        st.longitude,
                                        "${st.capital}, ${st.name}, Nigeria",
                                    )
                                },
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open ${st.name} in Google Maps", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
