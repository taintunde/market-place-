package com.example.core

import android.content.Context
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class NigeriaState(
    val name: String,
    val capital: String,
    val zone: String,
    val latitude: Double,
    val longitude: Double,
    val lgas: List<String>,
    val popularAreas: List<String> = emptyList(),
) {
    /** Combined searchable list of popular districts + official LGAs. */
    val allLocations: List<String>
        get() = (popularAreas + lgas).distinct()
}

data class ResolvedLocation(
    val displayLabel: String,
    val area: String,
    val state: String,
    val latitude: Double,
    val longitude: Double,
    val isGpsResolved: Boolean = false,
)

/**
 * Offline registry of all 36 Nigerian states + FCT (Abuja) and all 774 LGAs
 * with capital GPS coordinates and popular urban districts.
 */
object NigeriaLocations {
    const val DEFAULT_STATE = "FCT (Abuja)"
    const val DEFAULT_AREA = "Wuse II"

    @Volatile
    private var cachedStates: List<NigeriaState>? = null

    val geopoliticalZones = listOf(
        "All",
        "North Central",
        "North East",
        "North West",
        "South East",
        "South South",
        "South West",
    )

    private val fallbackStates = listOf(
        NigeriaState("FCT (Abuja)", "Abuja", "North Central", 9.0765, 7.3986, listOf("Abaji", "Bwari", "Gwagwalada", "Kuje", "Kwali", "Municipal Area Council (AMAC)"), AppConfig.abujaDistricts),
        NigeriaState("Lagos", "Ikeja", "South West", 6.5244, 3.3792, listOf("Ikeja", "Eti-Osa", "Lagos Island", "Surulere", "Alimosho"), listOf("Victoria Island", "Lekki Phase 1", "Ikoyi", "Yaba")),
        NigeriaState("Rivers", "Port Harcourt", "South South", 4.8156, 7.0498, listOf("Port Harcourt", "Obio/Akpor", "Eleme"), listOf("GRA Phase 2", "Woji", "Rumuola")),
        NigeriaState("Kano", "Kano", "North West", 12.0022, 8.5920, listOf("Kano Municipal", "Nasarawa", "Fagge", "Tarauni")),
        NigeriaState("Oyo", "Ibadan", "South West", 7.3775, 3.9470, listOf("Ibadan North", "Ibadan South-West", "Oluyole"), listOf("Bodija", "Ring Road", "Akobo")),
        NigeriaState("Enugu", "Enugu", "South East", 6.4584, 7.5464, listOf("Enugu North", "Enugu South", "Enugu East", "Nsukka")),
    )

    /** Call once early (or lazily from any screen/ViewModel) to load all 37 states and 774 LGAs. */
    fun loadStates(context: Context): List<NigeriaState> {
        cachedStates?.let { return it }
        return synchronized(this) {
            cachedStates?.let { return it }
            val loaded = runCatching {
                val jsonText = context.assets.open("nigeria_locations.json")
                    .bufferedReader()
                    .use { it.readText() }
                val root = JSONObject(jsonText)
                val arr = root.getJSONArray("states")
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val lgasArr = obj.getJSONArray("lgas")
                        val lgas = buildList(lgasArr.length()) {
                            for (j in 0 until lgasArr.length()) add(lgasArr.getString(j))
                        }
                        val popularArr = obj.optJSONArray("popularAreas")
                        val popular = if (popularArr != null) {
                            buildList(popularArr.length()) {
                                for (j in 0 until popularArr.length()) add(popularArr.getString(j))
                            }
                        } else emptyList()
                        add(
                            NigeriaState(
                                name = obj.getString("name"),
                                capital = obj.getString("capital"),
                                zone = obj.getString("zone"),
                                latitude = obj.getDouble("latitude"),
                                longitude = obj.getDouble("longitude"),
                                lgas = lgas,
                                popularAreas = popular,
                            )
                        )
                    }
                }
            }.getOrElse { fallbackStates }
            cachedStates = loaded
            loaded
        }
    }

    fun getStates(): List<NigeriaState> = cachedStates ?: fallbackStates

    fun totalLgaCount(states: List<NigeriaState> = getStates()): Int =
        states.sumOf { it.lgas.size }

    fun findState(nameOrQuery: String, states: List<NigeriaState> = getStates()): NigeriaState? {
        val q = nameOrQuery.trim().lowercase()
        if (q.isEmpty()) return null
        return states.firstOrNull { st ->
            st.name.lowercase() == q ||
                st.capital.lowercase() == q ||
                (q.contains("abuja") && st.name.startsWith("FCT")) ||
                st.name.lowercase().contains(q)
        } ?: states.firstOrNull { st ->
            st.allLocations.any { it.lowercase() == q || q.contains(it.lowercase()) }
        }
    }

    /** Formats a clean "Area, State" label while avoiding duplicate state names. */
    fun formatLabel(area: String, state: String): String {
        val cleanArea = area.trim()
        val cleanState = state.trim()
        if (cleanArea.isBlank()) return cleanState.ifBlank { DEFAULT_STATE }
        if (cleanState.isBlank()) return cleanArea
        val shortState = if (cleanState.startsWith("FCT")) "Abuja" else cleanState
        return if (cleanArea.contains(shortState, ignoreCase = true) ||
            cleanArea.contains(cleanState, ignoreCase = true)
        ) {
            cleanArea
        } else {
            "$cleanArea, $shortState"
        }
    }

    /** Approximate coordinates for any free-text Nigerian address/state/LGA. */
    fun coordinatesForText(
        locationText: String,
        states: List<NigeriaState> = getStates(),
    ): Pair<Double, Double> {
        val state = findState(locationText, states) ?: states.firstOrNull { it.name == DEFAULT_STATE } ?: fallbackStates.first()
        // Add tiny deterministic offset for sub-areas so map pins in the same city do not stack directly on top of each other.
        val normalized = locationText.trim().lowercase()
        if (normalized.isEmpty() || normalized == state.name.lowercase() || normalized == state.capital.lowercase()) {
            return state.latitude to state.longitude
        }
        val hash = normalized.hashCode()
        val latOffset = ((hash and 0xFF) - 128) * 0.00025
        val lngOffset = (((hash shr 8) and 0xFF) - 128) * 0.00025
        return (state.latitude + latOffset) to (state.longitude + lngOffset)
    }

    /** Finds the nearest Nigerian state to a given GPS coordinate. */
    fun nearestState(
        latitude: Double,
        longitude: Double,
        states: List<NigeriaState> = getStates(),
    ): NigeriaState {
        return states.minByOrNull { st ->
            haversineKm(latitude, longitude, st.latitude, st.longitude)
        } ?: fallbackStates.first()
    }

    /** Great-circle distance in kilometers between two GPS points. */
    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt((1 - a).coerceAtLeast(0.0)))
        return earthRadiusKm * c
    }

    fun isWithinNigeria(latitude: Double, longitude: Double): Boolean =
        latitude in 4.0..14.1 && longitude in 2.5..14.8

    fun formatDistanceKm(km: Double): String = when {
        km < 1.0 -> "${(km * 1000).toInt().coerceAtLeast(50)} m away"
        km < 10.0 -> "${"%.1f".format(km)} km away"
        else -> "${km.toInt()} km away"
    }

    fun searchLocations(
        query: String,
        states: List<NigeriaState> = getStates(),
        limit: Int = 40,
    ): List<Pair<NigeriaState, String>> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val results = mutableListOf<Pair<NigeriaState, String>>()
        for (st in states) {
            if (st.name.lowercase().contains(q) || st.capital.lowercase().contains(q) || st.zone.lowercase().contains(q)) {
                results.add(st to st.capital)
                if (results.size >= limit) return results
            }
            for (area in st.allLocations) {
                if (area.lowercase().contains(q)) {
                    results.add(st to area)
                    if (results.size >= limit) return results
                }
            }
        }
        return results
    }
}
