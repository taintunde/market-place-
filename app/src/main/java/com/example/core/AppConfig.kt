package com.example.core

import java.text.NumberFormat
import java.util.Locale

/**
 * Global brand & market configuration.
 * Change company name, target city, or defaults here without rewriting screens.
 */
object AppConfig {
    const val DEFAULT_BRAND_NAME = "Service Marketplace"
    const val DEFAULT_CITY = "Nigeria (All 36 States & FCT)"
    const val DEFAULT_COMMISSION_PERCENT = 12
    const val DEFAULT_PRO_PLAN_NGN = 8500L
    const val DEFAULT_BUSINESS_PLAN_NGN = 25000L
    const val ADMIN_EMAIL = "taintunde@gmail.com"
    val ADMIN_EMAILS = setOf(
        "taintunde@gmail.com",
        "jaysungzofficial@gmail.com",
    )

    fun isAdminEmail(email: String): Boolean =
        ADMIN_EMAILS.any { it.equals(email.trim(), ignoreCase = true) }
    const val PAYMENT_MODE_SANDBOX = "SANDBOX"

    val abujaDistricts = listOf(
        "Wuse II",
        "Gwarinpa",
        "Maitama",
        "Garki",
        "Asokoro",
        "Central Business District",
        "Jabi",
        "Utako",
        "Karu",
        "Lugbe",
        "Kubwa",
        "Guzape",
        "Life Camp",
        "Apo",
        "Dawaki",
    )

    data class CategoryGroup(
        val id: String,
        val title: String,
        val shortTitle: String,
        val description: String,
        val subcategories: List<String>,
    )

    val categoryGroups = listOf(
        CategoryGroup(
            id = "home",
            title = "Home Services",
            shortTitle = "Home",
            description = "Trusted artisans for repairs, cleaning, laundry & installations.",
            subcategories = listOf(
                "Plumbing",
                "Electrical repairs",
                "Cleaning",
                "Carpentry",
                "Painting",
                "Laundry",
                "Appliance repairs",
            ),
        ),
        CategoryGroup(
            id = "food",
            title = "Food & Catering",
            shortTitle = "Food",
            description = "Abuja restaurants, private chefs, meal prep & event catering.",
            subcategories = listOf(
                "Restaurants",
                "Food vendors",
                "Private chefs",
                "Catering",
                "Meal preparation",
            ),
        ),
        CategoryGroup(
            id = "delivery",
            title = "Delivery & Errands",
            shortTitle = "Delivery",
            description = "Dispatch riders, parcel pickups, shopping & moving help.",
            subcategories = listOf(
                "Dispatch riders",
                "Parcel delivery",
                "Shopping assistance",
                "Personal errands",
                "Moving services",
            ),
        ),
        CategoryGroup(
            id = "digital",
            title = "Digital & Creative",
            shortTitle = "Digital",
            description = "Designers, developers, video editors, photographers & marketers.",
            subcategories = listOf(
                "Graphic design",
                "Web development",
                "Software development",
                "Video editing",
                "Photography",
                "Digital marketing",
            ),
        ),
        CategoryGroup(
            id = "education",
            title = "Education & Personal",
            shortTitle = "Personal",
            description = "Tutors, fitness coaches, childcare & virtual assistance.",
            subcategories = listOf(
                "Private tutoring",
                "Personal training",
                "Babysitting",
                "Administrative assistance",
            ),
        ),
        CategoryGroup(
            id = "automotive",
            title = "Automotive",
            shortTitle = "Auto",
            description = "Mechanics, mobile car wash, maintenance & roadside help.",
            subcategories = listOf(
                "Mechanics",
                "Car washing",
                "Vehicle maintenance",
                "Roadside assistance",
            ),
        ),
    )

    val allSubcategories: List<String> = categoryGroups.flatMap { it.subcategories }

    fun findGroupByNameOrSub(name: String): CategoryGroup? {
        val lower = name.trim().lowercase()
        return categoryGroups.firstOrNull { g ->
            g.title.lowercase() == lower ||
                g.id.lowercase() == lower ||
                g.subcategories.any { it.lowercase() == lower }
        }
    }

    fun formatNgn(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-NG"))
        return "₦${formatter.format(amount)}"
    }

    fun formatNigerianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.isEmpty() -> ""
            digits.startsWith("234") && digits.length >= 13 -> "+$digits".take(14)
            digits.startsWith("0") && digits.length >= 11 -> "+234${digits.drop(1)}".take(14)
            digits.length == 10 -> "+234$digits"
            raw.startsWith("+234") -> "+${digits.take(13)}"
            else -> raw.trim().take(18)
        }
    }

    fun estimateDeliveryFeeNgn(pickup: String, dropoff: String): Long {
        val states = NigeriaLocations.getStates()
        val pState = NigeriaLocations.findState(pickup, states)
        val dState = NigeriaLocations.findState(dropoff, states)
        val sameDistrict = abujaDistricts.any {
            pickup.contains(it, ignoreCase = true) && dropoff.contains(it, ignoreCase = true)
        }
        return when {
            sameDistrict || (pickup.isNotBlank() && pickup.trim().equals(dropoff.trim(), ignoreCase = true)) -> 1500L
            pState != null && dState != null && pState.name != dState.name -> {
                val km = NigeriaLocations.haversineKm(pState.latitude, pState.longitude, dState.latitude, dState.longitude)
                (3500L + (km * 12).toLong()).coerceAtMost(25000L)
            }
            else -> 2800L
        }
    }

    fun deliveryZoneLabel(pickup: String, dropoff: String): String {
        val states = NigeriaLocations.getStates()
        val pState = NigeriaLocations.findState(pickup, states)
        val dState = NigeriaLocations.findState(dropoff, states)
        return when {
            pState != null && dState != null && pState.name != dState.name -> "Interstate (${pState.name} → ${dState.name})"
            estimateDeliveryFeeNgn(pickup, dropoff) <= 1500L -> "Same Local Area"
            pState != null -> "Intra-State (${pState.name})"
            else -> "Cross-District Nigeria"
        }
    }

    fun calculateCommissionNgn(amountNgn: Long, commissionPercent: Int): Long =
        ((amountNgn * commissionPercent) / 100L).coerceAtLeast(0L)
}
