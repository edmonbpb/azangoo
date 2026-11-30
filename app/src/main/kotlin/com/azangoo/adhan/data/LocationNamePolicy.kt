package com.azangoo.adhan.data

object LocationNamePolicy {
    fun cityName(
        locality: String?,
        subLocality: String?,
        adminArea: String?,
        featureName: String?
    ): String = listOf(locality, subLocality, adminArea, featureName)
        .firstOrNull { !it.isNullOrBlank() }
        ?.trim()
        .orEmpty()
}
